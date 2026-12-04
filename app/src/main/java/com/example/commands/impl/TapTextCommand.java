package com.example.commands.impl;

import android.content.Context;

import com.example.accessibility.BlackAccessibilityService;
import com.example.commands.Command;

import java.util.Arrays;
import java.util.List;

/**
 * Comando "toca [texto]" buscando nodos por texto en BlackAccessibilityService.
 */
public class TapTextCommand implements Command {

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList(
                "haz clic en",
                "clic en",
                "toca en",
                "toca el",
                "toca la",
                "pulsa en",
                "presiona",
                "pulsa",
                "toca"
        );
    }

    @Override
    public boolean acceptsArgument() {
        return true;
    }

    @Override
    public String execute(Context context, String argument) {
        BlackAccessibilityService service = BlackAccessibilityService.getInstance();
        if (service == null) {
            return "Activa el servicio de accesibilidad";
        }
        String target = argument == null ? "" : argument.trim();
        if (target.isEmpty()) {
            return "Dime qué texto quieres tocar.";
        }
        return service.tapByText(target)
                ? "Tocando " + target + "."
                : "No encontré " + target + " en pantalla.";
    }
}
