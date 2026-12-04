package com.example.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.example.MainActivity;
import com.example.R;
import com.example.audio.ToneFeedback;
import com.example.audio.TtsSpeaker;
import com.example.commands.CommandExecutor;
import com.example.voice.VoskCommandListener;
import com.example.voice.VoskModelManager;
import com.example.voice.WakeWordEngine;

/**
 * Foreground Service optimizado para escucha continua offline en Android 13 (API 33).
 * Flujo: Wake Word ("Oye Black") -> Pitido corto -> 5s Vosk -> Ejecutar comando -> TTS espanol.
 */
public class VoiceAssistantService extends Service {

    private static final String TAG = "VoiceAssistantService";
    private static final String CHANNEL_ID = "black_voice_foreground_channel";
    private static final int NOTIFICATION_ID = 1001;

    public static final String ACTION_START_LISTENING = "com.example.action.START_LISTENING";
    public static final String ACTION_TRIGGER_COMMAND = "com.example.action.TRIGGER_COMMAND";
    public static final String ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE";

    public enum AssistantState {
        IDLE,
        LOADING_MODEL,
        LISTENING_WAKE,
        LISTENING_COMMAND,
        EXECUTING,
        MODEL_MISSING
    }

    public interface AssistantStateListener {
        void onStateUpdated(
                AssistantState state,
                WakeWordEngine.EngineMode engineMode,
                String lastTranscript,
                String lastResponse,
                boolean torchOn,
                String statusDetail
        );
    }

    public class LocalBinder extends Binder {
        public VoiceAssistantService getService() {
            return VoiceAssistantService.this;
        }
    }

    private final IBinder binder = new LocalBinder();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private VoskModelManager modelManager;
    private WakeWordEngine wakeWordEngine;
    private VoskCommandListener commandListener;
    private ToneFeedback toneFeedback;
    private TtsSpeaker ttsSpeaker;
    private CommandExecutor commandExecutor;

    private AssistantStateListener stateListener;
    private AssistantState currentState = AssistantState.IDLE;
    private WakeWordEngine.EngineMode currentEngineMode = WakeWordEngine.EngineMode.UNAVAILABLE;
    private String lastTranscript = "";
    private String lastResponse = "";
    private String statusDetail = "";

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        modelManager = new VoskModelManager();
        wakeWordEngine = new WakeWordEngine();
        commandListener = new VoskCommandListener();
        toneFeedback = new ToneFeedback();
        ttsSpeaker = new TtsSpeaker(this);
        commandExecutor = new CommandExecutor(this, enabled -> notifyUi());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START_LISTENING;

        if (ACTION_STOP_SERVICE.equals(action)) {
            stopAssistantAndSelf();
            return START_NOT_STICKY;
        }

        startAsForeground(getString(R.string.notif_body_wake));

        if (ACTION_TRIGGER_COMMAND.equals(action)) {
            triggerCommandCaptureManually();
            return START_STICKY;
        }

        if (currentState == AssistantState.IDLE || currentState == AssistantState.MODEL_MISSING) {
            loadModelAndBeginWakeListening();
        }
        return START_STICKY;
    }

    private void startAsForeground(String contentText) {
        Notification notification = buildNotification(contentText);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            );
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void loadModelAndBeginWakeListening() {
        updateState(AssistantState.LOADING_MODEL, "");
        modelManager.loadModelAsync(this, new VoskModelManager.LoadCallback() {
            @Override
            public void onDownloadProgress(long downloadedBytes, long totalBytes) {
                long downloadedMb = downloadedBytes / (1024L * 1024L);
                String progressText;
                if (totalBytes > 0L) {
                    int percent = (int) Math.min(100L, (downloadedBytes * 100L) / totalBytes);
                    progressText = "Descargando modelo de voz en español: " + percent + "% (" + downloadedMb + " MB)";
                } else {
                    progressText = "Descargando modelo de voz en español: " + downloadedMb + " MB";
                }
                mainHandler.post(() -> {
                    if (currentState == AssistantState.LOADING_MODEL) {
                        updateState(AssistantState.LOADING_MODEL, progressText);
                        updateNotification(progressText);
                    }
                });
            }

            @Override
            public void onModelReady(org.vosk.Model model) {
                mainHandler.post(() -> startWakeWordListening());
            }

            @Override
            public void onModelMissingOrError(String reason) {
                mainHandler.post(() -> {
                    currentEngineMode = WakeWordEngine.EngineMode.UNAVAILABLE;
                    updateState(AssistantState.MODEL_MISSING, reason);
                    updateNotification(getString(R.string.status_model_missing));
                });
            }
        });
    }

    public void reloadEngines() {
        if (currentState == AssistantState.IDLE) {
            return;
        }
        wakeWordEngine.stop();
        commandListener.stopAndRelease();
        loadModelAndBeginWakeListening();
    }

    private void startWakeWordListening() {
        WakeWordEngine.EngineMode mode = wakeWordEngine.start(
                this,
                modelManager.getLoadedModel(),
                new WakeWordEngine.WakeCallback() {
                    @Override
                    public void onWakeWordDetected(WakeWordEngine.EngineMode activeMode) {
                        mainHandler.post(() -> onWakeWordTriggered());
                    }

                    @Override
                    public void onEngineError(String error) {
                        mainHandler.post(() -> {
                            statusDetail = error;
                            notifyUi();
                        });
                    }
                }
        );

        currentEngineMode = mode;
        if (mode == WakeWordEngine.EngineMode.UNAVAILABLE) {
            updateState(AssistantState.MODEL_MISSING, getString(R.string.status_model_missing));
            updateNotification(getString(R.string.status_model_missing));
        } else {
            updateState(AssistantState.LISTENING_WAKE, "");
            updateNotification(getString(R.string.notif_body_wake));
        }
    }

    public void triggerCommandCaptureManually() {
        if (modelManager.getLoadedModel() == null) {
            modelManager.loadModelAsync(this, new VoskModelManager.LoadCallback() {
                @Override
                public void onModelReady(org.vosk.Model model) {
                    mainHandler.post(() -> onWakeWordTriggered());
                }

                @Override
                public void onModelMissingOrError(String reason) {
                    mainHandler.post(() -> {
                        currentEngineMode = WakeWordEngine.EngineMode.UNAVAILABLE;
                        updateState(AssistantState.MODEL_MISSING, reason);
                    });
                }
            });
            return;
        }
        onWakeWordTriggered();
    }

    private void onWakeWordTriggered() {
        if (currentState == AssistantState.LISTENING_COMMAND || currentState == AssistantState.EXECUTING) {
            return;
        }

        wakeWordEngine.stop();
        updateState(AssistantState.LISTENING_COMMAND, "");
        updateNotification(getString(R.string.notif_body_command));

        toneFeedback.playWakeBeepAndThen(() -> {
            commandListener.listenFor5Seconds(
                    modelManager.getLoadedModel(),
                    new VoskCommandListener.CommandResultCallback() {
                        @Override
                        public void onPartialTranscript(String partialText) {
                            lastTranscript = partialText;
                            notifyUi();
                        }

                        @Override
                        public void onCommandCaptured(String finalTranscript) {
                            handleCapturedCommand(finalTranscript);
                        }

                        @Override
                        public void onCaptureError(String error) {
                            Log.e(TAG, "Error capturando comando: " + error);
                            lastResponse = "Error de micrófono.";
                            startWakeWordListening();
                        }
                    }
            );
        });
    }

    private void handleCapturedCommand(String transcript) {
        updateState(AssistantState.EXECUTING, "");
        lastTranscript = (transcript == null || transcript.isEmpty()) ? "(sin voz detectada)" : transcript;

        String reply = commandExecutor.executeTranscript(transcript);
        lastResponse = reply;
        notifyUi();

        ttsSpeaker.speak(reply, () -> {
            if (currentState != AssistantState.IDLE) {
                startWakeWordListening();
            }
        });
    }

    public String toggleFlashlightFromUi() {
        String reply = commandExecutor.toggleFlashlight();
        lastResponse = reply;
        notifyUi();
        return reply;
    }

    public String wakeScreenFromUi() {
        String reply = commandExecutor.wakeScreen();
        lastResponse = reply;
        notifyUi();
        return reply;
    }

    public void stopAssistantAndSelf() {
        wakeWordEngine.stop();
        commandListener.stopAndRelease();
        currentState = AssistantState.IDLE;
        notifyUi();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    public void setStateListener(@Nullable AssistantStateListener listener) {
        this.stateListener = listener;
        notifyUi();
    }

    private void updateState(AssistantState newState, String detail) {
        this.currentState = newState;
        this.statusDetail = detail == null ? "" : detail;
        notifyUi();
    }

    private void notifyUi() {
        if (stateListener != null) {
            stateListener.onStateUpdated(
                    currentState,
                    currentEngineMode,
                    lastTranscript,
                    lastResponse,
                    commandExecutor != null && commandExecutor.isTorchOn(),
                    statusDetail
            );
        }
    }

    private void updateNotification(String contentText) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.notify(NOTIFICATION_ID, buildNotification(contentText));
        }
    }

    private Notification buildNotification(String contentText) {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentPendingIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent listenIntent = new Intent(this, VoiceAssistantService.class);
        listenIntent.setAction(ACTION_TRIGGER_COMMAND);
        PendingIntent listenPendingIntent = PendingIntent.getService(
                this,
                1,
                listenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent stopIntent = new Intent(this, VoiceAssistantService.class);
        stopIntent.setAction(ACTION_STOP_SERVICE);
        PendingIntent stopPendingIntent = PendingIntent.getService(
                this,
                2,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.notif_title))
                .setContentText(contentText)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentIntent(contentPendingIntent)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(
                        android.R.drawable.ic_btn_speak_now,
                        getString(R.string.notif_action_listen),
                        listenPendingIntent
                )
                .addAction(
                        android.R.drawable.ic_menu_close_clear_cancel,
                        getString(R.string.notif_action_stop),
                        stopPendingIntent
                )
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription(getString(R.string.notif_channel_desc));
            channel.setShowBadge(false);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        if (wakeWordEngine != null) wakeWordEngine.stop();
        if (commandListener != null) commandListener.stopAndRelease();
        if (toneFeedback != null) toneFeedback.release();
        if (ttsSpeaker != null) ttsSpeaker.shutdown();
        if (commandExecutor != null) commandExecutor.release();
        if (modelManager != null) modelManager.release();
        super.onDestroy();
    }
}
