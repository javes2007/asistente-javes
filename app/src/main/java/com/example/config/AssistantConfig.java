package com.example.config;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;

import java.io.File;
import java.util.Arrays;

/**
 * Configuración central del asistente offline Black Voice.
 */
public final class AssistantConfig {

    private AssistantConfig() {
    }

    public static final String DEFAULT_PICOVOICE_ACCESS_KEY = "PEGA_AQUI_TU_PICOVOICE_ACCESS_KEY";

    private static final String PREFS_NAME = "black_voice_prefs";
    private static final String KEY_PICOVOICE_ACCESS_KEY = "picovoice_access_key";

    // El modelo Vosk se instala automáticamente en el almacenamiento privado de la app.
    public static final String VOSK_MODEL_DIR = "vosk-model-small-es";
    public static final String PORCUPINE_DIR = "porcupine";
    public static final String PORCUPINE_KEYWORD_ASSET = "porcupine/oye_black_es_android.ppn";
    public static final String PORCUPINE_MODEL_ASSET = "porcupine/porcupine_params_es.pv";

    public static final float SAMPLE_RATE = 16000.0f;
    public static final long COMMAND_LISTEN_DURATION_MS = 5000L;
    public static final float PORCUPINE_SENSITIVITY = 0.65f;

    public static final String WAKE_GRAMMAR_JSON = "[\"oye black\", \"[unk]\"]";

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
        return key != null && !key.isEmpty()
                && !DEFAULT_PICOVOICE_ACCESS_KEY.equals(key);
    }

    public static boolean hasVoskModelAvailable(Context context) {
        File model = new File(context.getFilesDir(), VOSK_MODEL_DIR);
        return model.isDirectory()
                && new File(model, "am/final.mdl").isFile()
                && new File(model, "conf/model.conf").isFile()
                && new File(model, "conf/mfcc.conf").isFile()
                && new File(model, "graph/HCLr.fst").isFile()
                && new File(model, "graph/Gr.fst").isFile()
                && new File(model, "ivector/final.ie").isFile();
    }

    public static boolean hasPorcupineKeywordAsset(Context context) {
        return hasAssetFile(context.getAssets(), PORCUPINE_DIR, "oye_black_es_android.ppn");
    }

    public static boolean hasPorcupineSpanishParams(Context context) {
        return hasAssetFile(context.getAssets(), PORCUPINE_DIR, "porcupine_params_es.pv");
    }

    private static boolean hasAssetFile(AssetManager assets, String dirName, String fileName) {
        try {
            String[] list = assets.list(dirName);
            return list != null && Arrays.asList(list).contains(fileName);
        } catch (Exception e) {
            return false;
        }
    }
}
