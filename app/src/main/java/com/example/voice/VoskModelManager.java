package com.example.voice;

import android.content.Context;
import android.util.Log;

import com.example.config.AssistantConfig;

import org.vosk.Model;
import org.vosk.android.StorageService;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Administra la carga unica del modelo vosk-model-small-es en memoria.
 * Evita duplicar ~45 MB de RAM entre el modo wake-word y el modo comando.
 */
public class VoskModelManager {

    private static final String TAG = "VoskModelManager";

    public interface LoadCallback {
        void onModelReady(Model model);
        void onModelMissingOrError(String reason);
    }

    private Model sharedModel;
    private boolean isLoading = false;
    private final ExecutorService loaderExecutor = Executors.newSingleThreadExecutor();

    public synchronized void loadModelAsync(Context context, LoadCallback callback) {
        if (sharedModel != null) {
            callback.onModelReady(sharedModel);
            return;
        }
        if (isLoading) {
            return;
        }
        if (!AssistantConfig.hasVoskModelAvailable(context)) {
            callback.onModelMissingOrError(
                    "No se encontro la carpeta assets/" + AssistantConfig.VOSK_MODEL_ASSET_DIR);
            return;
        }

        isLoading = true;
        Context appContext = context.getApplicationContext();

        File unpackedDir = new File(appContext.getFilesDir(), AssistantConfig.VOSK_MODEL_ASSET_DIR);
        if (unpackedDir.isDirectory() && new File(unpackedDir, "conf").isDirectory()) {
            loaderExecutor.execute(() -> {
                try {
                    Model model = new Model(unpackedDir.getAbsolutePath());
                    synchronized (VoskModelManager.this) {
                        sharedModel = model;
                        isLoading = false;
                    }
                    callback.onModelReady(model);
                } catch (IOException e) {
                    Log.e(TAG, "Error cargando modelo Vosk desde filesDir", e);
                    synchronized (VoskModelManager.this) {
                        isLoading = false;
                    }
                    callback.onModelMissingOrError(e.getMessage());
                }
            });
            return;
        }

        StorageService.unpack(
                appContext,
                AssistantConfig.VOSK_MODEL_ASSET_DIR,
                AssistantConfig.VOSK_MODEL_ASSET_DIR,
                model -> {
                    synchronized (VoskModelManager.this) {
                        sharedModel = model;
                        isLoading = false;
                    }
                    callback.onModelReady(model);
                },
                exception -> {
                    Log.e(TAG, "Error desempaquetando vosk-model-small-es", exception);
                    synchronized (VoskModelManager.this) {
                        isLoading = false;
                    }
                    callback.onModelMissingOrError(exception.getMessage());
                }
        );
    }

    public synchronized Model getLoadedModel() {
        return sharedModel;
    }

    public synchronized void release() {
        if (sharedModel != null) {
            try {
                sharedModel.close();
            } catch (Exception ignored) {
            }
            sharedModel = null;
        }
        isLoading = false;
        loaderExecutor.shutdownNow();
    }
}
