package com.example.commands.impl;

import android.content.Context;
import android.os.BatteryManager;

import com.example.commands.Command;

import java.util.Arrays;
import java.util.List;

public class BatteryStatusCommand implements Command {

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList(
                "nivel de bateria",
                "cuanta bateria tengo",
                "estado de la bateria",
                "bateria"
        );
    }

    @Override
    public String execute(Context context, String argument) {
        BatteryManager batteryManager =
                (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        if (batteryManager == null) {
            return "No pude leer el nivel de batería.";
        }
        int level = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        if (level < 0 || level > 100) {
            return "Nivel de batería no disponible.";
        }
        return "La batería está al " + level + " por ciento.";
    }
}
