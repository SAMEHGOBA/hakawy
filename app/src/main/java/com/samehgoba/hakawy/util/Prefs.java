package com.samehgoba.hakawy.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

public final class Prefs {

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_DARK = 1;
    public static final int THEME_LIGHT = 2;

    public static final int DL_APP = 0;
    public static final int DL_FOLDER = 1;

    private static SharedPreferences sp;

    private Prefs() {
    }

    public static void init(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("hakawy", Context.MODE_PRIVATE);
    }

    private static SharedPreferences p() {
        return sp;
    }

    public static int theme() {
        return p().getInt("theme", THEME_SYSTEM);
    }

    public static void setTheme(int v) {
        p().edit().putInt("theme", v).apply();
    }

    public static int nightMode() {
        switch (theme()) {
            case THEME_DARK:
                return AppCompatDelegate.MODE_NIGHT_YES;
            case THEME_LIGHT:
                return AppCompatDelegate.MODE_NIGHT_NO;
            default:
                return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        }
    }

    public static int downloadMode() {
        return p().getInt("dl_mode", DL_APP);
    }

    public static void setDownloadMode(int v) {
        p().edit().putInt("dl_mode", v).apply();
    }

    public static String downloadTree() {
        return p().getString("dl_tree", null);
    }

    public static void setDownloadTree(String uri) {
        p().edit().putString("dl_tree", uri).apply();
    }

    public static boolean wifiOnly() {
        return p().getBoolean("wifi_only", true);
    }

    public static void setWifiOnly(boolean v) {
        p().edit().putBoolean("wifi_only", v).apply();
    }

    public static float speed() {
        return p().getFloat("speed", 1f);
    }

    public static void setSpeed(float v) {
        p().edit().putFloat("speed", v).apply();
    }

    public static int skipForward() {
        return p().getInt("skip_fwd", 30);
    }

    public static int skipBack() {
        return p().getInt("skip_back", 15);
    }

    public static void setSkipForward(int v) {
        p().edit().putInt("skip_fwd", v).apply();
    }

    public static void setSkipBack(int v) {
        p().edit().putInt("skip_back", v).apply();
    }

    public static long lastUpdateCheck() {
        return p().getLong("last_update_check", 0L);
    }

    public static void setLastUpdateCheck(long v) {
        p().edit().putLong("last_update_check", v).apply();
    }

    public static String lastUpdateResult() {
        return p().getString("last_update_result", null);
    }

    public static void setLastUpdateResult(String v) {
        p().edit().putString("last_update_result", v).apply();
    }

    public static String dismissedUpdate() {
        return p().getString("dismissed_update", "");
    }

    public static void setDismissedUpdate(String v) {
        p().edit().putString("dismissed_update", v).apply();
    }
}
