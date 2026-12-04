package com.example.commands.impl;

import android.content.Context;

import com.example.accessibility.BlackAccessibilityService;
import com.example.commands.Command;

import java.util.Arrays;
import java.util.List;

/**
 * Comando "ve atras" usando BlackAccessibilityService.performGlobalAction.
 */
public class NavigateBackCommand implements Command {

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList(
                "ve atras",
                "ir atras",
                "regresa",
                "volver",
                "atras"
        );
    }

    @Override
    public String execute(Context context, String argument) {
        BlackAccessibilityService service = BlackAccessibilityService.getInstance();
        if (service == null) {
            return "Activa el servicio de accesibilidad";
        }
        return service.navigateBack()
                ? "Volviendo atrás."
                : "No pude retroceder en esta pantalla.";
    }
}
