package com.example.commands;

import android.content.Context;

/**
 * Fachada ligera que coordina HardwareController y CommandRegistry para VoiceAssistantService.
 */
public class CommandExecutor {

    private final Context appContext;
    private final HardwareController hardwareController;
    private final CommandRegistry commandRegistry;

    public CommandExecutor(Context context, HardwareController.TorchStateListener listener) {
        this.appContext = context.getApplicationContext();
        this.hardwareController = new HardwareController(appContext, listener);
        this.commandRegistry = new CommandRegistry(hardwareController);
    }

    public boolean isTorchOn() {
        return hardwareController.isTorchOn();
    }

    public String executeTranscript(String transcript) {
        return commandRegistry.executeTranscript(appContext, transcript);
    }

    public String wakeScreen() {
        return hardwareController.wakeScreen();
    }

    public String toggleFlashlight() {
        return hardwareController.toggleFlashlight();
    }

    public void release() {
        hardwareController.release();
    }
}
