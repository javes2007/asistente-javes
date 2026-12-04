package com.example.voice;

import android.content.Context;
import android.util.Log;

import com.example.config.AssistantConfig;

import org.vosk.Model;
import org.vosk.android.StorageService;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Administra una unica instancia compartida del modelo Vosk.
 * Las solicitudes que llegan durante la carga quedan en cola y reciben el mismo resultado.
 */
public class VoskModelManager {

    private static final String TAG = "VoskModelManager";

    public interface LoadCallback {
        void onModelReady(Model model);
        void onModelMissingOrError(String reason);
    }

    private final ExecutorService loaderExecutor = Executors.newSingleThreadExecutor();
    private final List<LoadCallback> pendingCallbacks = new ArrayList<>();

    private Model sharedModel;
    private boolean isLoading;
    private boolean released;

    public void loadModelAsync(Context context, LoadCallback callback) {
        if (context == null || callback == null) {
            return;
        }

        Model readyModel = null;
        String immediateError = null;
        boolean shouldStartLoading = false;

        synchronized (this) {
            if (released) {
                immediateError = "El administrador del modelo ya fue liberado.";
            } else if (sharedModel != null) {
                readyModel = sharedModel;
            } else {
                pendingCallbacks.add(callback);
                if (isLoading) {
                    return;
                }
                if (!AssistantConfig.hasVoskModelAvailable(context)) {
                    pendingCallbacks.remove(callback);
                    immediateError = "No se encontro la carpeta assets/"
                            + AssistantConfig.VOSK_MODEL_ASSET_DIR;
                } else {
                    isLoading = true;
                    shouldStartLoading = true;
                }
            }
        }

        if (readyModel != null) {
            notifyReady(callback, readyModel);
            return;
        }
        if (immediateError != null) {
            notifyError(callback, immediateError);
            return;
        }
        if (!shouldStartLoading) {
            return;
        }

        Context appContext = context.getApplicationContext();
        File unpackedDir = new File(
                appContext.getFilesDir(),
                AssistantConfig.VOSK_MODEL_ASSET_DIR
        );

        if (unpackedDir.isDirectory() && new File(unpackedDir, "conf").isDirectory()) {
            try {
                loaderExecutor.execute(() -> {
                    try {
                        completeSuccessfully(new Model(unpackedDir.getAbsolutePath()));
                    } catch (IOException e) {
                        Log.e(TAG, "Error cargando modelo Vosk desde filesDir", e);
                        completeWithError(e.getMessage());
                    }
                });
            } catch (RuntimeException e) {
                Log.e(TAG, "No se pudo iniciar el hilo de carga de Vosk", e);
                completeWithError(e.getMessage());
            }
            return;
        }

        try {
            StorageService.unpack(
                    appContext,
                    AssistantConfig.VOSK_MODEL_ASSET_DIR,
                    AssistantConfig.VOSK_MODEL_ASSET_DIR,
                    this::completeSuccessfully,
                    exception -> {
                        Log.e(TAG, "Error desempaquetando el modelo Vosk", exception);
                        completeWithError(exception.getMessage());
                    }
            );
        } catch (RuntimeException e) {
            Log.e(TAG, "No se pudo iniciar la extraccion del modelo Vosk", e);
            completeWithError(e.getMessage());
        }
    }

    private void completeSuccessfully(Model model) {
        List<LoadCallback> callbacks;
        boolean closeModel;

        synchronized (this) {
            closeModel = released;
            if (!closeModel) {
                sharedModel = model;
            }
            isLoading = false;
            callbacks = new ArrayList<>(pendingCallbacks);
            pendingCallbacks.clear();
        }

        if (closeModel) {
            closeQuietly(model);
            return;
        }

        for (LoadCallback callback : callbacks) {
            notifyReady(callback, model);
        }
    }

    private void completeWithError(String reason) {
        List<LoadCallback> callbacks;

        synchronized (this) {
            isLoading = false;
            callbacks = new ArrayList<>(pendingCallbacks);
            pendingCallbacks.clear();
        }

        String message = (reason == null || reason.trim().isEmpty())
                ? "No fue posible cargar el modelo de voz."
                : reason;
        for (LoadCallback callback : callbacks) {
            notifyError(callback, message);
        }
    }

    private void notifyReady(LoadCallback callback, Model model) {
        try {
            callback.onModelReady(model);
        } catch (RuntimeException e) {
            Log.e(TAG, "Error notificando que el modelo esta listo", e);
        }
    }

    private void notifyError(LoadCallback callback, String reason) {
        try {
            callback.onModelMissingOrError(reason);
        } catch (RuntimeException e) {
            Log.e(TAG, "Error notificando fallo de carga del modelo", e);
        }
    }

    public synchronized Model getLoadedModel() {
        return sharedModel;
    }

    public void release() {
        Model modelToClose;

        synchronized (this) {
            if (released) {
                return;
            }
            released = true;
            isLoading = false;
            pendingCallbacks.clear();
            modelToClose = sharedModel;
            sharedModel = null;
        }

        closeQuietly(modelToClose);
        loaderExecutor.shutdownNow();
    }

    private static void closeQuietly(Model model) {
        if (model != null) {
            try {
                model.close();
            } catch (Exception ignored) {
            }
        }
    }
}
