package com.example.commands.impl;

import android.content.Context;
import android.media.AudioManager;

import com.example.commands.Command;

import java.util.Arrays;
import java.util.List;

/**
 * Comando "sube el volumen" usando AudioManager.
 */
public class VolumeUpCommand implements Command {

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList(
                "sube el volumen",
                "subir el volumen",
                "aumenta el volumen",
                "mas volumen",
                "sube volumen"
        );
    }

    @Override
    public String execute(Context context, String argument) {
        AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audioManager == null) {
            return "No pude acceder al control de volumen.";
        }
        int current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (current >= max) {
            audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_SAME,
                    AudioManager.FLAG_SHOW_UI
            );
            return "El volumen ya está al máximo.";
        }
        audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_RAISE,
                0
        );
        audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_RAISE,
                AudioManager.FLAG_SHOW_UI
        );
        return "Volumen subido.";
    }
}
