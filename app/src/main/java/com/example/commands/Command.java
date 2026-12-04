package com.example.commands;

import android.content.Context;

import java.util.List;

/**
 * Contrato base para todos los comandos de voz offline de Black Voice.
 */
public interface Command {

    /**
     * Lista de frases o prefijos sinonimos normalizados (minusculas y sin tildes).
     */
    List<String> getSynonyms();

    /**
     * Indica si el comando recibe un parametro despues del prefijo (ej. "abre [app]").
     */
    default boolean acceptsArgument() {
        return false;
    }

    /**
     * Ejecuta el comando y devuelve la respuesta hablada para TextToSpeech en espanol.
     */
    String execute(Context context, String argument);
}
