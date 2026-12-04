package com.example.commands.impl;

import android.content.Context;

import com.example.commands.Command;

import java.util.Arrays;
import java.util.List;

public class CancelCommand implements Command {

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList("cancela", "cancelar", "nada", "detente");
    }

    @Override
    public String execute(Context context, String argument) {
        return "Entendido, cancelado.";
    }
}
