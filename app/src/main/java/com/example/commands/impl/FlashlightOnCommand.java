package com.example.commands.impl;

import android.content.Context;

import com.example.commands.Command;
import com.example.commands.HardwareController;

import java.util.Arrays;
import java.util.List;

public class FlashlightOnCommand implements Command {

    private final HardwareController hardwareController;

    public FlashlightOnCommand(HardwareController hardwareController) {
        this.hardwareController = hardwareController;
    }

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList(
                "linterna on",
                "enciende la linterna",
                "prende la linterna",
                "activa la linterna",
                "pon la linterna"
        );
    }

    @Override
    public String execute(Context context, String argument) {
        return hardwareController.setFlashlight(true);
    }
}
