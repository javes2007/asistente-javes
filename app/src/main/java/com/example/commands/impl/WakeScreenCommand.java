package com.example.commands.impl;

import android.content.Context;

import com.example.commands.Command;
import com.example.commands.HardwareController;

import java.util.Arrays;
import java.util.List;

public class WakeScreenCommand implements Command {

    private final HardwareController hardwareController;

    public WakeScreenCommand(HardwareController hardwareController) {
        this.hardwareController = hardwareController;
    }

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList(
                "enciende la pantalla",
                "prende la pantalla",
                "despierta la pantalla",
                "activa la pantalla",
                "ilumina la pantalla"
        );
    }

    @Override
    public String execute(Context context, String argument) {
        return hardwareController.wakeScreen();
    }
}
