package com.example.config;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;

/**
 * Configuracion central del asistente offline Black Voice.
 * Optimizado para dispositivos de gama media-baja (MediaTek Helio G37, 4 GB RAM, Android 13).
 */
public final class AssistantConfig {

    private AssistantConfig() {
    }

    /**
     * CAMPO PARA PEGAR TU PICOVOICE ACCESSKEY GRATUITO (https://console.picovoice.ai/).
     * Tambien puedes pegarlo directamente desde la pantalla principal de la app.
     */
    public static final String DEFAULT_PICOVOICE_ACCESS_KEY = "PEGA_AQUI_TU_PICOVOICE_ACCESS_KEY";

    private static final String PREFS_NAME = "black_voice_prefs";
    private static final String KEY_PICOVOICE_ACCESS_KEY = "picovoice_access_key";

    // Rutas dentro de app/src/main/assets/
    public static final String VOSK_MODEL_ASSET_DIR = "vosk-model-small-es";
    public static final String PORCUPINE_DIR = "porcupine";
    public static final String PORCUPINE_KEYWORD_ASSET = "porcupine/oye_black_es_android.ppn";
    public static final String PORCUPINE_MODEL_ASSET = "porcupine/porcupine_params_es.pv";

    // Audio y tiempos de escucha
    public static final float SAMPLE_RATE = 16000.0f;
    public static final long COMMAND_LISTEN_DURATION_MS = 5000L;
    public static final float PORCUPINE_SENSITIVITY = 0.65f;

    // Palabra de activacion alternativa usando Vosk con gramatica limitada (muy bajo CPU/RAM)
    public static final String WAKE_GRAMMAR_JSON = "[\"oye black\", \"[unk]\"]";

    // Gramatica enfocada en comandos en espanol para maxima velocidad y precision offline
    public static final String COMMAND_GRAMMAR_JSON = "["
            + "\"enciende la pantalla\", "
            + "\"prende la pantalla\", "
            + "\"despierta la pantalla\", "
            + "\"activa la pantalla\", "
            + "\"linterna on\", "
            + "\"linterna off\", "
            + "\"enciende la linterna\", "
            + "\"prende la linterna\", "
            + "\"activa la linterna\", "
            + "\"apaga la linterna\", "
            + "\"desactiva la linterna\", "
            + "\"que hora es\", "
            + "\"dime la hora\", "
            + "\"nivel de bateria\", "
            + "\"cuanta bateria tengo\", "
            + "\"bateria\", "
            + "\"hola black\", "
            + "\"cancela\", "
            + "\"nada\", "
            + "\"[unk]\""
            + "]";

    public static String getPicovoiceAccessKey(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String saved = prefs.getString(KEY_PICOVOICE_ACCESS_KEY, "");
        if (saved != null && !saved.trim().isEmpty()) {
            return saved.trim();
        }
        return DEFAULT_PICOVOICE_ACCESS_KEY;
    }

    public static void savePicovoiceAccessKey(Context context, String key) {
        String clean = key == null ? "" : key.trim();
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PICOVOICE_ACCESS_KEY, clean)
                .apply();
    }

    public static boolean hasValidPicovoiceKey(Context context) {
        String key = getPicovoiceAccessKey(context);
        return key != null
                && !key.isEmpty()
                && !DEFAULT_PICOVOICE_ACCESS_KEY.equals(key);
    }

    public static boolean hasVoskModelAvailable(Context context) {
        File unpacked = new File(context.getFilesDir(), VOSK_MODEL_ASSET_DIR);
        if (unpacked.isDirectory() && new File(unpacked, "conf").isDirectory()) {
            return true;
        }
        return hasAssetDirectory(context.getAssets(), VOSK_MODEL_ASSET_DIR);
    }

    public static boolean hasPorcupineKeywordAsset(Context context) {
        return hasAssetFile(context.getAssets(), PORCUPINE_DIR, "oye_black_es_android.ppn");
    }

    public static boolean hasPorcupineSpanishParams(Context context) {
        return hasAssetFile(context.getAssets(), PORCUPINE_DIR, "porcupine_params_es.pv");
    }

    private static boolean hasAssetDirectory(AssetManager assets, String dirName) {
        try {
            String[] list = assets.list(dirName);
            return list != null && list.length > 0;
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean hasAssetFile(AssetManager assets, String dirName, String fileName) {
        try {
            String[] list = assets.list(dirName);
            return list != null && Arrays.asList(list).contains(fileName);
        } catch (IOException e) {
            return false;
        }
    }
}
