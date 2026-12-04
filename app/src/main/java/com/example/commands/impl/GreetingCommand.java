package com.example.commands.impl;

import android.content.Context;

import com.example.commands.Command;

import java.util.Arrays;
import java.util.List;

public class GreetingCommand implements Command {

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList("hola black", "hola", "buenos dias", "buenas tardes", "buenas noches");
    }

    @Override
    public String execute(Context context, String argument) {
        return "Hola, estoy listo para ayudarte sin conexión.";
    }
}
