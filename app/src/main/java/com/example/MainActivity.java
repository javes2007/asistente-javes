package com.example;

import android.Manifest;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.provider.Settings;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.accessibility.BlackAccessibilityService;
import com.example.commands.CommandExecutor;
import com.example.config.AssistantConfig;
import com.example.databinding.ActivityMainBinding;
import com.example.service.VoiceAssistantService;
import com.example.voice.WakeWordEngine;

import java.util.ArrayList;
import java.util.List;

/**
 * Pantalla principal de Black Voice en Java puro (sin Kotlin).
 * Conecta con VoiceAssistantService mediante LocalBinder y maneja permisos Android 13.
 */
public class MainActivity extends AppCompatActivity
        implements VoiceAssistantService.AssistantStateListener {

    private ActivityMainBinding binding;
    private VoiceAssistantService voiceService;
    private boolean isBound = false;
    private VoiceAssistantService.AssistantState lastState = VoiceAssistantService.AssistantState.IDLE;
    private CommandExecutor localFallbackExecutor;
    private AnimatorSet orbPulseAnimator;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestMultiplePermissions(),
                    result -> {
                        updatePermissionBanner();
                        if (hasRequiredPermissions()) {
                            startAndBindAssistantService();
                        }
                    }
            );

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            VoiceAssistantService.LocalBinder binder = (VoiceAssistantService.LocalBinder) service;
            voiceService = binder.getService();
            isBound = true;
            voiceService.setStateListener(MainActivity.this);
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            isBound = false;
            voiceService = null;
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyEdgeToEdgeInsets();
        localFallbackExecutor = new CommandExecutor(this, null);
        setupInitialUi();
        updatePermissionBanner();
        updateAccessibilityStatus();

        if (hasRequiredPermissions()) {
            bindIfRunning();
        } else {
            requestMissingPermissions();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateAccessibilityStatus();
    }

    private void applyEdgeToEdgeInsets() {
        final int baseHorizontal = binding.mainContainer.getPaddingLeft();
        final int baseTop = binding.mainContainer.getPaddingTop();
        final int baseBottom = binding.mainContainer.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootScroll, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            binding.mainContainer.setPadding(
                    baseHorizontal + insets.left,
                    baseTop + insets.top,
                    baseHorizontal + insets.right,
                    baseBottom + insets.bottom
            );
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void setupInitialUi() {
        String currentKey = AssistantConfig.getPicovoiceAccessKey(this);
        if (!AssistantConfig.DEFAULT_PICOVOICE_ACCESS_KEY.equals(currentKey)) {
            binding.etAccessKey.setText(currentKey);
        }

        binding.btnGrantPermissions.setOnClickListener(v -> requestMissingPermissions());

        binding.btnToggleService.setOnClickListener(v -> {
            if (!hasRequiredPermissions()) {
                requestMissingPermissions();
                return;
            }
            if (lastState == VoiceAssistantService.AssistantState.IDLE) {
                startAndBindAssistantService();
            } else if (voiceService != null) {
                voiceService.stopAssistantAndSelf();
            } else {
                Intent stopIntent = new Intent(this, VoiceAssistantService.class);
                stopIntent.setAction(VoiceAssistantService.ACTION_STOP_SERVICE);
                startService(stopIntent);
            }
        });

        binding.btnSimulateWake.setOnClickListener(v -> {
            if (!hasRequiredPermissions()) {
                requestMissingPermissions();
                return;
            }
            if (isBound && voiceService != null) {
                voiceService.triggerCommandCaptureManually();
            } else {
                Intent intent = new Intent(this, VoiceAssistantService.class);
                intent.setAction(VoiceAssistantService.ACTION_TRIGGER_COMMAND);
                ContextCompat.startForegroundService(this, intent);
                bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE);
            }
        });

        binding.btnToggleFlashlight.setOnClickListener(v -> {
            String reply = (voiceService != null)
                    ? voiceService.toggleFlashlightFromUi()
                    : localFallbackExecutor.toggleFlashlight();
            Toast.makeText(this, reply, Toast.LENGTH_SHORT).show();
        });

        binding.btnWakeScreen.setOnClickListener(v -> {
            String reply = (voiceService != null)
                    ? voiceService.wakeScreenFromUi()
                    : localFallbackExecutor.wakeScreen();
            Toast.makeText(this, reply, Toast.LENGTH_SHORT).show();
        });

        binding.btnSaveKey.setOnClickListener(v -> {
            CharSequence text = binding.etAccessKey.getText();
            String newKey = text == null ? "" : text.toString().trim();
            AssistantConfig.savePicovoiceAccessKey(this, newKey);
            Toast.makeText(this, "AccessKey guardada", Toast.LENGTH_SHORT).show();
            if (voiceService != null && lastState != VoiceAssistantService.AssistantState.IDLE) {
                voiceService.reloadEngines();
            }
        });

        binding.btnAccessibilitySettings.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        });
    }

    private void updateAccessibilityStatus() {
        boolean active = BlackAccessibilityService.isServiceActive(this);
        if (active) {
            binding.tvAccessibilityStatus.setText(R.string.accessibility_status_active);
            binding.tvAccessibilityStatus.setTextColor(getColor(R.color.bv_emerald_active));
        } else {
            binding.tvAccessibilityStatus.setText(R.string.accessibility_status_inactive);
            binding.tvAccessibilityStatus.setTextColor(getColor(R.color.bv_amber_warning));
        }
    }

    private void startAndBindAssistantService() {
        Intent intent = new Intent(this, VoiceAssistantService.class);
        intent.setAction(VoiceAssistantService.ACTION_START_LISTENING);
        ContextCompat.startForegroundService(this, intent);
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE);
    }

    private void bindIfRunning() {
        Intent intent = new Intent(this, VoiceAssistantService.class);
        bindService(intent, serviceConnection, 0);
    }

    private boolean hasRequiredPermissions() {
        boolean micGranted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        boolean notifGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        return micGranted && notifGranted;
    }

    private void requestMissingPermissions() {
        List<String> needed = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!needed.isEmpty()) {
            permissionLauncher.launch(needed.toArray(new String[0]));
        }
    }

    private void updatePermissionBanner() {
        binding.cardPermissions.setVisibility(hasRequiredPermissions() ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onStateUpdated(
            VoiceAssistantService.AssistantState state,
            WakeWordEngine.EngineMode engineMode,
            String lastTranscript,
            String lastResponse,
            boolean torchOn,
            String statusDetail
    ) {
        runOnUiThread(() -> renderState(
                state, engineMode, lastTranscript, lastResponse, torchOn, statusDetail));
    }

    private void renderState(
            VoiceAssistantService.AssistantState state,
            WakeWordEngine.EngineMode engineMode,
            String lastTranscript,
            String lastResponse,
            boolean torchOn,
            String statusDetail
    ) {
        lastState = state;

        switch (state) {
            case LOADING_MODEL:
                binding.tvStatus.setText(R.string.status_loading_model);
                binding.statusDot.setBackgroundColor(getColor(R.color.bv_amber_warning));
                binding.btnToggleService.setText(R.string.btn_stop_service);
                setOrbPulse(false);
                break;
            case LISTENING_WAKE:
                binding.tvStatus.setText(R.string.status_listening_wake);
                binding.statusDot.setBackgroundColor(getColor(R.color.bv_emerald_active));
                binding.btnToggleService.setText(R.string.btn_stop_service);
                setOrbPulse(true);
                break;
            case LISTENING_COMMAND:
                binding.tvStatus.setText(R.string.status_listening_command);
                binding.statusDot.setBackgroundColor(getColor(R.color.bv_cyan_primary));
                binding.btnToggleService.setText(R.string.btn_stop_service);
                setOrbPulse(true);
                break;
            case EXECUTING:
                binding.tvStatus.setText(R.string.status_executing);
                binding.statusDot.setBackgroundColor(getColor(R.color.bv_indigo_secondary));
                binding.btnToggleService.setText(R.string.btn_stop_service);
                setOrbPulse(false);
                break;
            case MODEL_MISSING:
                binding.tvStatus.setText(R.string.status_model_missing);
                binding.statusDot.setBackgroundColor(getColor(R.color.bv_red_error));
                binding.btnToggleService.setText(R.string.btn_stop_service);
                setOrbPulse(false);
                break;
            case IDLE:
            default:
                binding.tvStatus.setText(R.string.status_idle);
                binding.statusDot.setBackgroundColor(getColor(R.color.bv_text_secondary));
                binding.btnToggleService.setText(R.string.btn_start_service);
                setOrbPulse(false);
                break;
        }

        if (statusDetail != null && !statusDetail.isEmpty()) {
            binding.tvStatusDetail.setText(statusDetail);
            binding.tvStatusDetail.setVisibility(View.VISIBLE);
        } else {
            binding.tvStatusDetail.setVisibility(View.GONE);
        }

        String enginePrefix = getString(R.string.label_engine_mode) + " ";
        switch (engineMode) {
            case PORCUPINE:
                binding.tvEngineMode.setText(enginePrefix + getString(R.string.engine_porcupine));
                break;
            case VOSK_GRAMMAR:
                binding.tvEngineMode.setText(enginePrefix + getString(R.string.engine_vosk_grammar));
                break;
            case UNAVAILABLE:
            default:
                binding.tvEngineMode.setText(enginePrefix + getString(R.string.engine_none));
                break;
        }

        if (lastTranscript != null && !lastTranscript.isEmpty()) {
            binding.tvTranscript.setText(lastTranscript);
        } else {
            binding.tvTranscript.setText(R.string.last_transcript_empty);
        }

        if (lastResponse != null && !lastResponse.isEmpty()) {
            binding.tvResponse.setText(lastResponse);
            binding.tvResponse.setVisibility(View.VISIBLE);
        } else {
            binding.tvResponse.setVisibility(View.GONE);
        }

        binding.btnToggleFlashlight.setText(
                torchOn ? "Linterna: ON" : getString(R.string.btn_flashlight_toggle));
    }

    private void setOrbPulse(boolean active) {
        if (active) {
            if (orbPulseAnimator == null) {
                ObjectAnimator scaleX = ObjectAnimator.ofFloat(binding.orbGlowRing, View.SCALE_X, 0.92f, 1.15f);
                scaleX.setRepeatCount(ValueAnimator.INFINITE);
                scaleX.setRepeatMode(ValueAnimator.REVERSE);

                ObjectAnimator scaleY = ObjectAnimator.ofFloat(binding.orbGlowRing, View.SCALE_Y, 0.92f, 1.15f);
                scaleY.setRepeatCount(ValueAnimator.INFINITE);
                scaleY.setRepeatMode(ValueAnimator.REVERSE);

                ObjectAnimator alpha = ObjectAnimator.ofFloat(binding.orbGlowRing, View.ALPHA, 0.25f, 0.85f);
                alpha.setRepeatCount(ValueAnimator.INFINITE);
                alpha.setRepeatMode(ValueAnimator.REVERSE);

                orbPulseAnimator = new AnimatorSet();
                orbPulseAnimator.playTogether(scaleX, scaleY, alpha);
                orbPulseAnimator.setDuration(1100L);
                orbPulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
            }
            if (!orbPulseAnimator.isStarted()) {
                orbPulseAnimator.start();
            }
        } else if (orbPulseAnimator != null) {
            orbPulseAnimator.cancel();
            binding.orbGlowRing.setScaleX(1f);
            binding.orbGlowRing.setScaleY(1f);
            binding.orbGlowRing.setAlpha(0.30f);
        }
    }

    @Override
    protected void onDestroy() {
        if (orbPulseAnimator != null) {
            orbPulseAnimator.cancel();
        }
        if (isBound) {
            if (voiceService != null) {
                voiceService.setStateListener(null);
            }
            unbindService(serviceConnection);
            isBound = false;
        }
        if (localFallbackExecutor != null) {
            localFallbackExecutor.release();
        }
        super.onDestroy();
    }
}
