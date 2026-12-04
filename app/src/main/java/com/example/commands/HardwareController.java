package com.example.commands;

import android.content.Context;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import androidx.annotation.NonNull;

/**
 * Controlador de hardware local (linterna CameraManager y WakeLock de pantalla).
 */
public class HardwareController {

    private static final String TAG = "HardwareController";
    private static final long SCREEN_WAKE_TIMEOUT_MS = 5000L;

    public interface TorchStateListener {
        void onTorchStateChanged(boolean enabled);
    }

    private final PowerManager powerManager;
    private final CameraManager cameraManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private String torchCameraId;
    private boolean isTorchOn = false;
    private TorchStateListener torchStateListener;
    private CameraManager.TorchCallback torchCallback;

    public HardwareController(Context context, TorchStateListener listener) {
        Context appContext = context.getApplicationContext();
        this.torchStateListener = listener;
        this.powerManager = (PowerManager) appContext.getSystemService(Context.POWER_SERVICE);
        this.cameraManager = (CameraManager) appContext.getSystemService(Context.CAMERA_SERVICE);
        initTorchCamera();
    }

    private void initTorchCamera() {
        if (cameraManager == null) return;
        try {
            for (String id : cameraManager.getCameraIdList()) {
                CameraCharacteristics chars = cameraManager.getCameraCharacteristics(id);
                Boolean hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer lensFacing = chars.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(hasFlash)) {
                    torchCameraId = id;
                    if (lensFacing != null && lensFacing == CameraCharacteristics.LENS_FACING_BACK) {
                        break;
                    }
                }
            }
            if (torchCameraId != null) {
                torchCallback = new CameraManager.TorchCallback() {
                    @Override
                    public void onTorchModeChanged(@NonNull String cameraId, boolean enabled) {
                        if (cameraId.equals(torchCameraId)) {
                            isTorchOn = enabled;
                            if (torchStateListener != null) {
                                mainHandler.post(() -> {
                                    if (torchStateListener != null) {
                                        torchStateListener.onTorchStateChanged(enabled);
                                    }
                                });
                            }
                        }
                    }
                };
                cameraManager.registerTorchCallback(torchCallback, mainHandler);
            }
        } catch (CameraAccessException e) {
            Log.w(TAG, "No se pudo consultar camaras con flash", e);
        }
    }

    public boolean isTorchOn() {
        return isTorchOn;
    }

    @SuppressWarnings("deprecation")
    public String wakeScreen() {
        if (powerManager == null) {
            return "No pude acceder al controlador de pantalla.";
        }
        try {
            PowerManager.WakeLock screenWakeLock = powerManager.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "BlackVoice:ScreenWakeLock"
            );
            screenWakeLock.setReferenceCounted(false);
            screenWakeLock.acquire(SCREEN_WAKE_TIMEOUT_MS);
            return "Pantalla encendida.";
        } catch (Exception e) {
            Log.e(TAG, "Error encendiendo pantalla con WakeLock", e);
            return "No fue posible despertar la pantalla.";
        }
    }

    public String setFlashlight(boolean enable) {
        if (cameraManager == null || torchCameraId == null) {
            return "Este dispositivo no tiene flash disponible.";
        }
        try {
            cameraManager.setTorchMode(torchCameraId, enable);
            isTorchOn = enable;
            return enable ? "Linterna encendida." : "Linterna apagada.";
        } catch (CameraAccessException | SecurityException e) {
            Log.e(TAG, "Error cambiando estado de la linterna", e);
            return "No pude controlar la linterna en este momento.";
        }
    }

    public String toggleFlashlight() {
        return setFlashlight(!isTorchOn);
    }

    public void release() {
        mainHandler.removeCallbacksAndMessages(null);
        torchStateListener = null;
        if (cameraManager != null && torchCallback != null) {
            try {
                cameraManager.unregisterTorchCallback(torchCallback);
            } catch (Exception ignored) {
            }
            torchCallback = null;
        }
    }
}
