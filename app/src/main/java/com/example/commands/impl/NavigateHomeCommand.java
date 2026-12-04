package com.example.commands.impl;

import android.content.Context;

import com.example.accessibility.BlackAccessibilityService;
import com.example.commands.Command;

import java.util.Arrays;
import java.util.List;

/**
 * Comando "ve a inicio" usando BlackAccessibilityService.performGlobalAction.
 */
public class NavigateHomeCommand implements Command {

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList(
                "ve a inicio",
                "ir a inicio",
                "ve al inicio",
                "pantalla de inicio",
                "inicio"
        );
    }

    @Override
    public String execute(Context context, String argument) {
        BlackAccessibilityService service = BlackAccessibilityService.getInstance();
        if (service == null) {
            return "Activa el servicio de accesibilidad";
        }
        return service.navigateHome()
                ? "Yendo al inicio."
                : "No pude ir a la pantalla de inicio.";
    }
}
