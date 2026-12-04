package com.example.voice;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.config.AssistantConfig;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.RecognitionListener;
import org.vosk.android.SpeechService;

import java.io.IOException;
import java.util.Locale;

/**
 * Escucha un comando en espanol durante exactamente 5 segundos con Vosk offline.
 */
public class VoskCommandListener {

    private static final String TAG = "VoskCommandListener";

    public interface CommandResultCallback {
        void onPartialTranscript(String partialText);
        void onCommandCaptured(String finalTranscript);
        void onCaptureError(String error);
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private SpeechService speechService;
    private Recognizer recognizer;
    private volatile boolean isListening = false;
    private String latestPartial = "";
    private String bestCompletedText = "";
    private CommandResultCallback activeCallback;

    private final Runnable timeoutRunnable = this::finishListeningNow;

    public synchronized void listenFor5Seconds(Model model, CommandResultCallback callback) {
        stopAndRelease();

        if (model == null) {
            callback.onCaptureError("Modelo Vosk no cargado.");
            return;
        }

        try {
            latestPartial = "";
            bestCompletedText = "";
            activeCallback = callback;

            recognizer = new Recognizer(
                    model,
                    AssistantConfig.SAMPLE_RATE
            );
            speechService = new SpeechService(recognizer, AssistantConfig.SAMPLE_RATE);
            isListening = true;

            mainHandler.postDelayed(timeoutRunnable, AssistantConfig.COMMAND_LISTEN_DURATION_MS);

            speechService.startListening(new RecognitionListener() {
                @Override
                public void onPartialResult(String hypothesis) {
                    if (!isListening) return;
                    String partial = extractJsonField(hypothesis, "partial");
                    if (!partial.isEmpty() && !"[unk]".equals(partial)) {
                        latestPartial = partial;
                        if (activeCallback != null) {
                            mainHandler.post(() -> {
                                if (activeCallback != null) {
                                    activeCallback.onPartialTranscript(partial);
                                }
                            });
                        }
                    }
                }

                @Override
                public void onResult(String hypothesis) {
                    if (!isListening) return;
                    String text = cleanTranscript(extractJsonField(hypothesis, "text"));
                    if (!text.isEmpty()) {
                        bestCompletedText = text;
                        finishListeningNow();
                    }
                }

                @Override
                public void onFinalResult(String hypothesis) {
                    String text = cleanTranscript(extractJsonField(hypothesis, "text"));
                    if (!text.isEmpty()) {
                        bestCompletedText = text;
                    }
                }

                @Override
                public void onError(Exception exception) {
                    Log.e(TAG, "Error capturando comando de voz", exception);
                    CommandResultCallback cb = activeCallback;
                    stopAndRelease();
                    if (cb != null) {
                        mainHandler.post(() -> cb.onCaptureError(exception.getMessage()));
                    }
                }

                @Override
                public void onTimeout() {
                    finishListeningNow();
                }
            });
        } catch (IOException e) {
            Log.e(TAG, "No se pudo iniciar SpeechService para comandos", e);
            stopAndRelease();
            callback.onCaptureError(e.getMessage());
        }
    }

    private synchronized void finishListeningNow() {
        if (!isListening) {
            return;
        }
        isListening = false;
        mainHandler.removeCallbacks(timeoutRunnable);

        if (speechService != null) {
            try {
                speechService.stop();
            } catch (Exception ignored) {
            }
        }

        String result = !bestCompletedText.isEmpty()
                ? bestCompletedText
                : cleanTranscript(latestPartial);

        CommandResultCallback cb = activeCallback;
        stopAndRelease();

        if (cb != null) {
            mainHandler.post(() -> cb.onCommandCaptured(result));
        }
    }

    public synchronized void stopAndRelease() {
        isListening = false;
        mainHandler.removeCallbacks(timeoutRunnable);
        activeCallback = null;

        if (speechService != null) {
            try {
                speechService.stop();
            } catch (Exception ignored) {
            }
            try {
                speechService.shutdown();
            } catch (Exception ignored) {
            }
            speechService = null;
        }
        if (recognizer != null) {
            try {
                recognizer.close();
            } catch (Exception ignored) {
            }
            recognizer = null;
        }
    }

    private static String extractJsonField(String jsonText, String field) {
        if (jsonText == null || jsonText.isEmpty()) return "";
        try {
            JSONObject obj = new JSONObject(jsonText);
            return obj.optString(field, "").trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static String cleanTranscript(String raw) {
        if (raw == null) return "";
        String cleaned = raw.replace("[unk]", "").trim().toLowerCase(Locale.ROOT);
        return cleaned.replaceAll("\\s+", " ");
    }
}
