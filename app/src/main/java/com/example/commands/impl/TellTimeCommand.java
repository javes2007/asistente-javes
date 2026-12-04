package com.example.commands.impl;

import android.content.Context;

import com.example.commands.Command;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

public class TellTimeCommand implements Command {

    @Override
    public List<String> getSynonyms() {
        return Arrays.asList(
                "que hora es",
                "dime la hora",
                "hora actual",
                "la hora"
        );
    }

    @Override
    public String execute(Context context, String argument) {
        Calendar now = Calendar.getInstance();
        int hour24 = now.get(Calendar.HOUR_OF_DAY);
        int minute = now.get(Calendar.MINUTE);
        int hour12 = now.get(Calendar.HOUR);
        if (hour12 == 0) hour12 = 12;

        String period;
        if (hour24 < 6) {
            period = "de la madrugada";
        } else if (hour24 < 12) {
            period = "de la mañana";
        } else if (hour24 < 20) {
            period = "de la tarde";
        } else {
            period = "de la noche";
        }

        if (minute == 0) {
            return "Son las " + hour12 + " en punto " + period + ".";
        }
        return "Son las " + hour12 + " y " + minute + " " + period + ".";
    }
}
