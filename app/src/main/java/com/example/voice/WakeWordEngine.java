package com.example.voice;

import android.content.Context;
import android.util.Log;

import com.example.config.AssistantConfig;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.RecognitionListener;
import org.vosk.android.SpeechService;

import java.io.IOException;
import java.util.Locale;

import ai.picovoice.porcupine.PorcupineException;
import ai.picovoice.porcupine.PorcupineManager;

/**
 * Motor hibrido de palabra de activacion ("Oye Black"):
 * 1) Intenta Picovoice Porcupine (ultra bajo consumo CPU/RAM en MediaTek Helio G37).
 * 2) Si falta AccessKey o archivo .ppn, usa Vosk con gramatica limitada ["oye black", "[unk]"].
 */
public class WakeWordEngine {

    private static final String TAG = "WakeWordEngine";

    public enum EngineMode {
        PORCUPINE,
        VOSK_GRAMMAR,
        UNAVAILABLE
    }

    public interface WakeCallback {
        void onWakeWordDetected(EngineMode activeMode);
        void onEngineError(String error);
    }

    private PorcupineManager porcupineManager;
    private SpeechService voskWakeService;
    private Recognizer voskWakeRecognizer;
    private EngineMode currentMode = EngineMode.UNAVAILABLE;
    private volatile boolean isRunning = false;

    public EngineMode getCurrentMode() {
        return currentMode;
    }

    public synchronized EngineMode start(Context context, Model voskModel, WakeCallback callback) {
        stop();

        if (tryStartPorcupine(context, callback)) {
            currentMode = EngineMode.PORCUPINE;
            isRunning = true;
            return currentMode;
        }

        if (voskModel != null && tryStartVoskGrammar(voskModel, callback)) {
            currentMode = EngineMode.VOSK_GRAMMAR;
            isRunning = true;
            return currentMode;
        }

        currentMode = EngineMode.UNAVAILABLE;
        isRunning = false;
        return currentMode;
    }

    private boolean tryStartPorcupine(Context context, WakeCallback callback) {
        if (!AssistantConfig.hasValidPicovoiceKey(context)
                || !AssistantConfig.hasPorcupineKeywordAsset(context)) {
            Log.i(TAG, "Porcupine no configurado (AccessKey o .ppn faltante); usando fallback Vosk.");
            return false;
        }

        try {
            PorcupineManager.Builder builder = new PorcupineManager.Builder()
                    .setAccessKey(AssistantConfig.getPicovoiceAccessKey(context))
                    .setKeywordPath(AssistantConfig.PORCUPINE_KEYWORD_ASSET)
                    .setSensitivity(AssistantConfig.PORCUPINE_SENSITIVITY);

            if (AssistantConfig.hasPorcupineSpanishParams(context)) {
                builder.setModelPath(AssistantConfig.PORCUPINE_MODEL_ASSET);
            }

            porcupineManager = builder.build(context.getApplicationContext(), keywordIndex -> {
                if (keywordIndex >= 0 && isRunning) {
                    Log.i(TAG, "Wake word detectada por Porcupine!");
                    stop();
                    callback.onWakeWordDetected(EngineMode.PORCUPINE);
                }
            });
            porcupineManager.start();
            Log.i(TAG, "Porcupine escuchando 'Oye Black' en segundo plano.");
            return true;
        } catch (PorcupineException e) {
            Log.w(TAG, "No se pudo iniciar Porcupine, activando fallback Vosk: " + e.getMessage());
            releasePorcupine();
            return false;
        }
    }

    private boolean tryStartVoskGrammar(Model voskModel, WakeCallback callback) {
        try {
            voskWakeRecognizer = new Recognizer(
                    voskModel,
                    AssistantConfig.SAMPLE_RATE,
                    AssistantConfig.WAKE_GRAMMAR_JSON
            );
            voskWakeService = new SpeechService(voskWakeRecognizer, AssistantConfig.SAMPLE_RATE);
            voskWakeService.startListening(new RecognitionListener() {
                @Override
                public void onPartialResult(String hypothesis) {
                    checkWakePhrase(hypothesis, "partial", callback);
                }

                @Override
                public void onResult(String hypothesis) {
                    checkWakePhrase(hypothesis, "text", callback);
                }

                @Override
                public void onFinalResult(String hypothesis) {
                    checkWakePhrase(hypothesis, "text", callback);
                }

                @Override
                public void onError(Exception exception) {
                    Log.e(TAG, "Error en Vosk wake grammar", exception);
                    if (isRunning) {
                        callback.onEngineError("Error microfono Vosk: " + exception.getMessage());
                    }
                }

                @Override
                public void onTimeout() {
                }
            });
            Log.i(TAG, "Vosk con gramatica limitada escuchando 'Oye Black'.");
            return true;
        } catch (IOException e) {
            Log.e(TAG, "Error iniciando Vosk wake grammar", e);
            releaseVoskWake();
            return false;
        }
    }

    private void checkWakePhrase(String jsonHypothesis, String field, WakeCallback callback) {
        if (!isRunning || jsonHypothesis == null) {
            return;
        }
        try {
            JSONObject json = new JSONObject(jsonHypothesis);
            String heard = json.optString(field, "").toLowerCase(Locale.ROOT).trim();
            if (heard.contains("oye black")) {
                Log.i(TAG, "Wake word detectada por Vosk gramatica limitada!");
                stop();
                callback.onWakeWordDetected(EngineMode.VOSK_GRAMMAR);
            }
        } catch (Exception ignored) {
        }
    }

    public synchronized void stop() {
        isRunning = false;
        releasePorcupine();
        releaseVoskWake();
    }

    private void releasePorcupine() {
        if (porcupineManager != null) {
            try {
                porcupineManager.stop();
            } catch (PorcupineException ignored) {
            }
            try {
                porcupineManager.delete();
            } catch (Exception ignored) {
            }
            porcupineManager = null;
        }
    }

    private void releaseVoskWake() {
        if (voskWakeService != null) {
            try {
                voskWakeService.stop();
            } catch (Exception ignored) {
            }
            try {
                voskWakeService.shutdown();
            } catch (Exception ignored) {
            }
            voskWakeService = null;
        }
        if (voskWakeRecognizer != null) {
            try {
                voskWakeRecognizer.close();
            } catch (Exception ignored) {
            }
            voskWakeRecognizer = null;
        }
    }
}
