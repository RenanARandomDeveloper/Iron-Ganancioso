package net.renan.ironganancioso.core;

import java.util.ArrayList;
import java.util.List;

public final class TimeFormatUtil {
    private TimeFormatUtil() {
    }

    public static String format(int totalSeconds) {
        if (totalSeconds <= 0)
            return "0 segundos";

        List<String> parts = new ArrayList<>(3);
        addPart(parts, totalSeconds / 3600, "hora", "horas");
        addPart(parts, totalSeconds % 3600 / 60, "minuto", "minutos");
        addPart(parts, totalSeconds % 60, "segundo", "segundos");

        int last = parts.size() - 1;
        return last == 0 ? parts.get(0) : String.join(", ", parts.subList(0, last)) + " e " + parts.get(last);
    }

    private static void addPart(List<String> parts, int value, String singular, String plural) {
        if (value > 0)
            parts.add(value + " " + (value == 1 ? singular : plural));
    }

    public static String compact(int seconds) {
        if (seconds > 0 && seconds % 3600 == 0)
            return seconds / 3600 + "h";
        if (seconds > 0 && seconds % 60 == 0)
            return seconds / 60 + "m";
        return seconds == 0 ? "0" : seconds + "s";
    }
}
