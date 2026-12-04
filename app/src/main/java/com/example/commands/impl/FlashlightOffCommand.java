package com.example.commands.impl;

import android.content.Context;

import com.example.commands.Command;
import com.example.commands.HardwareController;

import java.util.Arrays;
import java.util.List;

public class FlashlightOffCommand implements Command {

    private final HardwareController hardwareController;

    public FlashlightOffCommand(HardwareController hardwareController) {
        this.hardwareController = hardwareController;
    }

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList(
                "linterna off",
                "apaga la linterna",
                "desactiva la linterna",
                "quita la linterna"
        );
    }

    @Override
    public String execute(Context context, String argument) {
        return hardwareController.setFlashlight(false);
    }
}
