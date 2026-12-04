package com.example.commands;

import android.content.Context;
import android.util.Log;

import com.example.commands.impl.BatteryStatusCommand;
import com.example.commands.impl.CancelCommand;
import com.example.commands.impl.FlashlightOffCommand;
import com.example.commands.impl.FlashlightOnCommand;
import com.example.commands.impl.GreetingCommand;
import com.example.commands.impl.NavigateBackCommand;
import com.example.commands.impl.NavigateHomeCommand;
import com.example.commands.impl.OpenAppCommand;
import com.example.commands.impl.OpenNotificationsCommand;
import com.example.commands.impl.TapTextCommand;
import com.example.commands.impl.TellTimeCommand;
import com.example.commands.impl.VolumeDownCommand;
import com.example.commands.impl.VolumeUpCommand;
import com.example.commands.impl.WakeScreenCommand;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Registro central de comandos offline y sus sinonimos en espanol.
 * Ordena sinonimos por longitud descendente para priorizar frases especificas
 * (ej. "abre notificaciones" antes que "abre [app]").
 */
public class CommandRegistry {

    private static final String TAG = "CommandRegistry";

    public static final class MatchResult {
        public final Command command;
        public final String matchedSynonym;
        public final String argument;

        public MatchResult(Command command, String matchedSynonym, String argument) {
            this.command = command;
            this.matchedSynonym = matchedSynonym;
            this.argument = argument;
        }
    }

    private static final class SynonymEntry {
        final String synonym;
        final Command command;

        SynonymEntry(String synonym, Command command) {
            this.synonym = synonym;
            this.command = command;
        }
    }

    private final List<Command> commands = new ArrayList<>();
    private final List<SynonymEntry> sortedEntries = new ArrayList<>();

    public CommandRegistry(HardwareController hardwareController) {
        registerDefaults(hardwareController);
    }

    private void registerDefaults(HardwareController hardwareController) {
        // Comandos de hardware y utilidades
        if (hardwareController != null) {
            register(new WakeScreenCommand(hardwareController));
            register(new FlashlightOnCommand(hardwareController));
            register(new FlashlightOffCommand(hardwareController));
        }
        register(new TellTimeCommand());
        register(new BatteryStatusCommand());

        // Nuevos comandos: Apps, AudioManager y Accesibilidad
        register(new OpenNotificationsCommand());
        register(new OpenAppCommand());
        register(new VolumeUpCommand());
        register(new VolumeDownCommand());
        register(new NavigateBackCommand());
        register(new NavigateHomeCommand());
        register(new TapTextCommand());

        // Conversacionales / control
        register(new GreetingCommand());
        register(new CancelCommand());
    }

    public final void register(Command command) {
        if (command == null || command.getSynonyms() == null) return;
        commands.add(command);
        for (String synonym : command.getSynonyms()) {
            String normalized = normalize(synonym);
            if (!normalized.isEmpty()) {
                sortedEntries.add(new SynonymEntry(normalized, command));
            }
        }
        sortedEntries.sort((a, b) -> Integer.compare(b.synonym.length(), a.synonym.length()));
    }

    public List<Command> getRegisteredCommands() {
        return Collections.unmodifiableList(commands);
    }

    public MatchResult resolve(String rawTranscript) {
        String norm = stripPolitePrefixes(normalize(rawTranscript));
        if (norm.isEmpty()) {
            return null;
        }

        // 1. Coincidencia exacta para comandos sin argumento
        for (SynonymEntry entry : sortedEntries) {
            if (!entry.command.acceptsArgument() && norm.equals(entry.synonym)) {
                return new MatchResult(entry.command, entry.synonym, "");
            }
        }

        // 2. Coincidencia por prefijo (sinonimo mas largo primero)
        for (SynonymEntry entry : sortedEntries) {
            if (norm.equals(entry.synonym)) {
                return new MatchResult(entry.command, entry.synonym, "");
            }
            if (norm.startsWith(entry.synonym + " ")) {
                String arg = entry.command.acceptsArgument()
                        ? norm.substring(entry.synonym.length()).trim()
                        : "";
                return new MatchResult(entry.command, entry.synonym, arg);
            }
        }

        // 3. Coincidencia contenida para comandos sin argumento
        for (SynonymEntry entry : sortedEntries) {
            if (!entry.command.acceptsArgument() && norm.contains(entry.synonym)) {
                return new MatchResult(entry.command, entry.synonym, "");
            }
        }

        // 4. Coincidencia contenida para comandos con argumento (ej. "quiero abre whatsapp")
        for (SynonymEntry entry : sortedEntries) {
            if (entry.command.acceptsArgument()) {
                String token = " " + entry.synonym + " ";
                int idx = norm.indexOf(token);
                if (idx >= 0) {
                    String arg = norm.substring(idx + token.length()).trim();
                    return new MatchResult(entry.command, entry.synonym, arg);
                }
            }
        }

        return null;
    }

    public String executeTranscript(Context context, String rawTranscript) {
        MatchResult match = resolve(rawTranscript);
        if (match == null) {
            return "No entendí el comando. Puedes decir abre ajustes, sube el volumen o ve atrás.";
        }
        try {
            return match.command.execute(context, match.argument);
        } catch (Exception e) {
            Log.e(TAG, "Error ejecutando comando: " + match.matchedSynonym, e);
            return "Ocurrió un error al ejecutar el comando.";
        }
    }

    private static String stripPolitePrefixes(String normalized) {
        String s = normalized;
        String[] prefixes = {"por favor ", "oye black ", "black "};
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String prefix : prefixes) {
                if (s.startsWith(prefix)) {
                    s = s.substring(prefix.length()).trim();
                    changed = true;
                }
            }
        }
        return s;
    }

    public static String normalize(String input) {
        if (input == null) return "";
        String lower = input.toLowerCase(Locale.ROOT).trim();
        String decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
