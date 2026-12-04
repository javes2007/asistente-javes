package com.example.audio;

import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * Reproduce un pitido corto de confirmacion estilo Siri tras detectar "Oye Black".
 * Mantiene una unica instancia ligera de ToneGenerator para ahorrar memoria.
 */
public class ToneFeedback {

    private static final String TAG = "ToneFeedback";
    private static final int BEEP_DURATION_MS = 140;
    private static final long POST_BEEP_DELAY_MS = 220L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ToneGenerator toneGenerator;

    public ToneFeedback() {
        try {
            toneGenerator = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85);
        } catch (RuntimeException e) {
            Log.w(TAG, "No se pudo inicializar ToneGenerator", e);
            toneGenerator = null;
        }
    }

    public void playWakeBeepAndThen(Runnable onAfterBeep) {
        if (toneGenerator != null) {
            try {
                toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, BEEP_DURATION_MS);
            } catch (RuntimeException e) {
                Log.w(TAG, "Error reproduciendo pitido", e);
            }
        }
        mainHandler.postDelayed(onAfterBeep, POST_BEEP_DELAY_MS);
    }

    public void release() {
        mainHandler.removeCallbacksAndMessages(null);
        if (toneGenerator != null) {
            try {
                toneGenerator.release();
            } catch (RuntimeException ignored) {
            }
            toneGenerator = null;
        }
    }
}
