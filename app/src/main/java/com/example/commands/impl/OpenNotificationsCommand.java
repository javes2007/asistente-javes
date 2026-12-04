package com.example.commands.impl;

import android.content.Context;

import com.example.accessibility.BlackAccessibilityService;
import com.example.commands.Command;

import java.util.Arrays;
import java.util.List;

/**
 * Comando "abre notificaciones" usando BlackAccessibilityService.performGlobalAction.
 */
public class OpenNotificationsCommand implements Command {

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList(
                "abre las notificaciones",
                "abre notificaciones",
                "ver notificaciones",
                "mostrar notificaciones",
                "baja notificaciones"
        );
    }

    @Override
    public String execute(Context context, String argument) {
        BlackAccessibilityService service = BlackAccessibilityService.getInstance();
        if (service == null) {
            return "Activa el servicio de accesibilidad";
        }
        return service.openNotifications()
                ? "Abriendo notificaciones."
                : "No pude abrir el panel de notificaciones.";
    }
}
