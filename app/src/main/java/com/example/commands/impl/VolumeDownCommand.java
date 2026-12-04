package com.example.commands.impl;

import android.content.Context;
import android.media.AudioManager;

import com.example.commands.Command;

import java.util.Arrays;
import java.util.List;

/**
 * Comando "baja el volumen" usando AudioManager.
 */
public class VolumeDownCommand implements Command {

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList(
                "baja el volumen",
                "bajar el volumen",
                "disminuye el volumen",
                "menos volumen",
                "baja volumen"
        );
    }

    @Override
    public String execute(Context context, String argument) {
        AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audioManager == null) {
            return "No pude acceder al control de volumen.";
        }
        int current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (current <= 0) {
            audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_SAME,
                    AudioManager.FLAG_SHOW_UI
            );
            return "El volumen ya está al mínimo.";
        }
        audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_LOWER,
                0
        );
        audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_LOWER,
                AudioManager.FLAG_SHOW_UI
        );
        return "Volumen bajado.";
    }
}
