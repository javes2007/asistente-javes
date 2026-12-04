package com.example.voice;

import android.content.Context;
import android.util.Log;

import org.vosk.Model;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Descarga, valida y carga el modelo oficial Vosk pequeño en español.
 * El modelo se guarda en el almacenamiento privado de la aplicación y se comparte
 * entre todas las solicitudes de carga.
 */
public class VoskModelManager {

    private static final String TAG = "VoskModelManager";
    private static final String MODEL_NAME = "vosk-model-small-es";
    private static final String ARCHIVE_NAME = "vosk-model-small-es-0.42.zip";
    private static final String MODEL_URL =
            "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip";
    private static final String MODEL_SHA256 =
            "09b239888f633ef2f0b4e09736e3d9936acfd810bc65d53fad45261762c6511f";
    private static final long MAX_ARCHIVE_BYTES = 100L * 1024L * 1024L;
    private static final long MAX_EXTRACTED_BYTES = 160L * 1024L * 1024L;
    private static final int MAX_ZIP_ENTRIES = 1000;

    public interface LoadCallback {
        void onModelReady(Model model);
        void onModelMissingOrError(String reason);
        default void onDownloadProgress(long downloadedBytes, long totalBytes) { }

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
                if (!isLoading) {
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
        if (appContext == null) {
            appContext = context;
        }
        final Context safeContext = appContext;

        try {
            loaderExecutor.execute(() -> {
                try {
                    File modelDirectory = ensureModelInstalled(safeContext);
                    Model model = new Model(modelDirectory.getAbsolutePath());
                    completeSuccessfully(model);
                } catch (Exception e) {
                    Log.e(TAG, "No fue posible instalar o cargar el modelo Vosk en español", e);
                    completeWithError(buildUserMessage(e));
                }
            });
        } catch (RuntimeException e) {
            Log.e(TAG, "No se pudo iniciar el hilo de carga de Vosk", e);
            completeWithError(e.getMessage());
        }
    }

    private File ensureModelInstalled(Context context) throws Exception {
        File modelDirectory = new File(context.getFilesDir(), MODEL_NAME);
        if (isValidModel(modelDirectory)) {
            return modelDirectory;
        }

        File archive = new File(context.getCacheDir(), ARCHIVE_NAME);
        if (!archive.isFile() || !MODEL_SHA256.equalsIgnoreCase(sha256(archive))) {
            if (archive.exists() && !archive.delete()) {
                throw new IOException("No se pudo limpiar una descarga anterior del modelo.");
            }
            downloadModel(archive, this::notifyDownloadProgress);
        }

        File stagingDirectory = new File(context.getFilesDir(), MODEL_NAME + ".installing");
        deleteRecursively(stagingDirectory);
        if (!stagingDirectory.mkdirs() && !stagingDirectory.isDirectory()) {
            throw new IOException("No se pudo preparar el espacio para instalar el modelo.");
        }

        try {
            unzipSafely(archive, stagingDirectory);
            File extractedModel = new File(stagingDirectory, "vosk-model-small-es-0.42");
            if (!isValidModel(extractedModel)) {
                throw new IOException("El ZIP descargado no contiene la estructura esperada del modelo español.");
            }

            deleteRecursively(modelDirectory);
            if (!extractedModel.renameTo(modelDirectory)) {
                throw new IOException("No se pudo finalizar la instalación del modelo de voz.");
            }
        } finally {
            deleteRecursively(stagingDirectory);
        }

        if (!isValidModel(modelDirectory)) {
            throw new IOException("La instalación del modelo quedó incompleta.");
        }
        return modelDirectory;
    }

    private interface ProgressListener {
        void onProgress(long downloadedBytes, long totalBytes);
    }

    private void notifyDownloadProgress(long downloadedBytes, long totalBytes) {
        List<LoadCallback> callbacks;
        synchronized (this) {
            callbacks = new ArrayList<>(pendingCallbacks);
        }
        for (LoadCallback callback : callbacks) {
            try {
                callback.onDownloadProgress(downloadedBytes, totalBytes);
            } catch (RuntimeException e) {
                Log.w(TAG, "No se pudo notificar el progreso de descarga", e);
            }
        }
    }

    private void downloadModel(File destination, ProgressListener progressListener) throws Exception {
        File partial = new File(destination.getParentFile(), destination.getName() + ".part");
        HttpURLConnection connection = null;
        try {
            URL url = new URL(MODEL_URL);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "BlackVoice-Android/1.0");
            connection.connect();

            int responseCode = connection.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw new IOException("El servidor del modelo respondió HTTP " + responseCode + ".");
            }

            long contentLength = connection.getContentLengthLong();
            if (contentLength > MAX_ARCHIVE_BYTES) {
                throw new IOException("El archivo del modelo supera el tamaño permitido.");
            }

            long total = 0L;
            long lastReported = 0L;
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(partial))) {
                byte[] buffer = new byte[16 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_ARCHIVE_BYTES) {
                        throw new IOException("La descarga del modelo superó el tamaño permitido.");
                    }
                    output.write(buffer, 0, count);
                    if (total - lastReported >= 1024L * 1024L) {
                        progressListener.onProgress(total, contentLength);
                        lastReported = total;
                    }
                }
                output.flush();
                progressListener.onProgress(total, contentLength);
            }

            if (total < 1024L * 1024L) {
                throw new IOException("La descarga del modelo está incompleta.");
            }
            String downloadedHash = sha256(partial);
            if (!MODEL_SHA256.equalsIgnoreCase(downloadedHash)) {
                throw new IOException("La verificación SHA-256 del modelo falló. Vuelve a intentarlo.");
            }

            if (destination.exists() && !destination.delete()) {
                throw new IOException("No se pudo reemplazar el archivo del modelo.");
            }
            if (!partial.renameTo(destination)) {
                throw new IOException("No se pudo guardar el archivo descargado del modelo.");
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
            if (partial.exists()) {
                partial.delete();
            }
        }
    }

    private void unzipSafely(File archive, File destination) throws Exception {
        String destinationPath = destination.getCanonicalPath() + File.separator;
        long extractedBytes = 0L;
        int entries = 0;

        try (ZipInputStream input = new ZipInputStream(
                new BufferedInputStream(new FileInputStream(archive)))) {
            ZipEntry entry;
            byte[] buffer = new byte[16 * 1024];

            while ((entry = input.getNextEntry()) != null) {
                entries++;
                if (entries > MAX_ZIP_ENTRIES) {
                    throw new IOException("El ZIP del modelo contiene demasiados archivos.");
                }

                File outputFile = new File(destination, entry.getName());
                String outputPath = outputFile.getCanonicalPath();
                if (!outputPath.startsWith(destinationPath)) {
                    throw new IOException("El ZIP contiene una ruta no permitida.");
                }

                if (entry.isDirectory()) {
                    if (!outputFile.mkdirs() && !outputFile.isDirectory()) {
                        throw new IOException("No se pudo crear una carpeta del modelo.");
                    }
                } else {
                    File parent = outputFile.getParentFile();
                    if (parent != null && !parent.mkdirs() && !parent.isDirectory()) {
                        throw new IOException("No se pudo crear una carpeta del modelo.");
                    }
                    try (BufferedOutputStream output =
                                 new BufferedOutputStream(new FileOutputStream(outputFile))) {
                        int count;
                        while ((count = input.read(buffer)) != -1) {
                            extractedBytes += count;
                            if (extractedBytes > MAX_EXTRACTED_BYTES) {
                                throw new IOException("El modelo descomprimido supera el tamaño permitido.");
                            }
                            output.write(buffer, 0, count);
                        }
                        output.flush();
                    }
                }
                input.closeEntry();
            }
        }
    }

    private static boolean isValidModel(File directory) {
        return directory != null
                && directory.isDirectory()
                && new File(directory, "am/final.mdl").isFile()
                && new File(directory, "conf/model.conf").isFile()
                && new File(directory, "conf/mfcc.conf").isFile()
                && new File(directory, "graph/HCLr.fst").isFile()
                && new File(directory, "graph/Gr.fst").isFile()
                && new File(directory, "ivector/final.ie").isFile();
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            byte[] buffer = new byte[16 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                digest.update(buffer, 0, count);
            }
        }

        StringBuilder result = new StringBuilder();
        for (byte value : digest.digest()) {
            result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        }
        return result.toString();
    }

    private static String buildUserMessage(Exception error) {
        String detail = error.getMessage();
        if (detail == null || detail.trim().isEmpty()) {
            detail = error.getClass().getSimpleName();
        }
        return "No se pudo instalar el modelo de voz en español. Comprueba tu conexión a internet y vuelve a iniciar el asistente. Detalle: "
                + detail;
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
            Log.e(TAG, "Error notificando que el modelo está listo", e);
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

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteRecursively(child);
            }
        }
        if (!file.delete()) {
            Log.w(TAG, "No se pudo eliminar el archivo temporal: " + file.getAbsolutePath());
        }
    }
}
