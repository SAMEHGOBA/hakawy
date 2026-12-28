package com.samehgoba.hakawy.util;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class Fmt {

    private static final Locale AR = new Locale("ar", "EG");

    private Fmt() {
    }

    public static String duration(long ms) {
        if (ms <= 0) {
            return "";
        }
        long total = ms / 1000;
        long h = total / 3600;
        long m = (total % 3600) / 60;
        long s = total % 60;
        if (h > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    public static String date(long ms) {
        if (ms <= 0) {
            return "";
        }
        long days = (System.currentTimeMillis() - ms) / (24L * 3600L * 1000L);
        if (days <= 0) {
            return "النهاردة";
        }
        if (days == 1) {
            return "امبارح";
        }
        if (days < 7) {
            return "من " + days + " أيام";
        }
        return new SimpleDateFormat("d MMM yyyy", AR).format(new Date(ms));
    }

    public static String size(long bytes) {
        if (bytes <= 0) {
            return "";
        }
        if (bytes < 1024 * 1024) {
            return (bytes / 1024) + " كيلو";
        }
        return String.format(Locale.US, "%.1f ميجا", bytes / (1024.0 * 1024.0));
    }

    public static String speedLabel(float s) {
        if (s == Math.round(s)) {
            return ((int) s) + "×";
        }
        return String.format(Locale.US, "%.1f×", s);
    }
}
