package com.example.audio;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import java.util.Locale;
import java.util.UUID;

/**
 * Sintetizador de voz offline usando TextToSpeech de Android en espanol.
 * Notifica cuando termina de hablar para reactivar el microfono sin eco.
 */
public class TtsSpeaker {

    private static final String TAG = "TtsSpeaker";
    private static final long SPEAK_WATCHDOG_MS = 7000L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private TextToSpeech tts;
    private boolean isReady = false;
    private Runnable pendingCallback;
    private final Runnable watchdogRunnable = this::finishPendingCallback;

    public TtsSpeaker(Context context) {
        Context appContext = context.getApplicationContext();
        tts = new TextToSpeech(appContext, status -> {
            if (status == TextToSpeech.SUCCESS && tts != null) {
                int res = tts.setLanguage(new Locale("es", "ES"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    res = tts.setLanguage(new Locale("es"));
                }
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.w(TAG, "Idioma espanol no disponible completamente en TTS");
                }
                tts.setSpeechRate(1.05f);
                tts.setPitch(1.0f);
                tts.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build());
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String utteranceId) {
                    }

                    @Override
                    public void onDone(String utteranceId) {
                        mainHandler.post(() -> finishPendingCallback());
                    }

                    @Override
                    public void onError(String utteranceId) {
                        mainHandler.post(() -> finishPendingCallback());
                    }
                });
                isReady = true;
            } else {
                Log.e(TAG, "Fallo inicializando TextToSpeech: " + status);
                isReady = false;
            }
        });
    }

    public void speak(String text, Runnable onComplete) {
        mainHandler.removeCallbacks(watchdogRunnable);
        if (!isReady || tts == null || text == null || text.trim().isEmpty()) {
            if (onComplete != null) {
                mainHandler.post(onComplete);
            }
            return;
        }

        pendingCallback = onComplete;
        String utteranceId = UUID.randomUUID().toString();
        mainHandler.postDelayed(watchdogRunnable, SPEAK_WATCHDOG_MS);

        int result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId);
        if (result == TextToSpeech.ERROR) {
            finishPendingCallback();
        }
    }

    private void finishPendingCallback() {
        mainHandler.removeCallbacks(watchdogRunnable);
        Runnable cb = pendingCallback;
        pendingCallback = null;
        if (cb != null) {
            cb.run();
        }
    }

    public void shutdown() {
        mainHandler.removeCallbacksAndMessages(null);
        pendingCallback = null;
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception ignored) {
            }
            tts = null;
        }
        isReady = false;
    }
}
