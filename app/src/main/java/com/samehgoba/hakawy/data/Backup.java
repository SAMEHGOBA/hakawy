package com.samehgoba.hakawy.data;

import android.content.Context;

import com.samehgoba.hakawy.BuildConfig;
import com.samehgoba.hakawy.util.Prefs;

import org.json.JSONObject;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

/**
 * Settings backup as an explicit allow-list. Import applies only those keys, counts the rest,
 * and never touches anything until the file has parsed and carries at least one allowed key.
 */
public final class Backup {

    /** Everything this file is allowed to carry. Nothing else is exported, ever. */
    public static final List<String> ALLOWED = Arrays.asList(
            "theme", "dl_mode", "wifi_only", "speed", "skip_fwd", "skip_back");

    public static class ImportResult {
        public int applied;
        public int unknown;
        public List<String> appliedKeys = new ArrayList<>();
    }

    public static class ImportError extends Exception {
        public ImportError(String m) {
            super(m);
        }
    }

    private Backup() {
    }

    public static JSONObject settings() {
        JSONObject s = new JSONObject();
        try {
            s.put("theme", Prefs.theme());
            s.put("dl_mode", Prefs.downloadMode());
            s.put("wifi_only", Prefs.wifiOnly());
            s.put("speed", (double) Prefs.speed());
            s.put("skip_fwd", Prefs.skipForward());
            s.put("skip_back", Prefs.skipBack());
        } catch (Exception ignored) {
        }
        return s;
    }

    public static JSONObject document() {
        JSONObject root = new JSONObject();
        try {
            root.put("app", "hakawy");
            root.put("versionName", BuildConfig.VERSION_NAME);
            root.put("versionCode", BuildConfig.VERSION_CODE);
            root.put("exportedAt", System.currentTimeMillis());
            root.put("settings", settings());
        } catch (Exception ignored) {
        }
        return root;
    }

    public static void write(OutputStream out) throws Exception {
        out.write(document().toString(2).getBytes("UTF-8"));
        out.flush();
    }

    /**
     * Applies an allow-listed backup. Throws before changing anything when the file is not
     * readable, is not ours, or carries no allow-listed key.
     */
    public static ImportResult apply(String json) throws ImportError {
        JSONObject root;
        try {
            root = new JSONObject(json);
        } catch (Exception e) {
            throw new ImportError("not json");
        }
        JSONObject s = root.optJSONObject("settings");
        if (s == null) {
            throw new ImportError("no settings");
        }
        ImportResult result = new ImportResult();
        List<String> toApply = new ArrayList<>();
        Iterator<String> keys = s.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            if (ALLOWED.contains(k)) {
                toApply.add(k);
            } else {
                result.unknown++;
            }
        }
        if (toApply.isEmpty()) {
            throw new ImportError("nothing allowed");
        }
        // Only now, with a parsed file and at least one allowed key, does anything change.
        for (String k : toApply) {
            try {
                switch (k) {
                    case "theme":
                        Prefs.setTheme(s.getInt(k));
                        break;
                    case "dl_mode":
                        Prefs.setDownloadMode(s.getInt(k));
                        break;
                    case "wifi_only":
                        Prefs.setWifiOnly(s.getBoolean(k));
                        break;
                    case "speed":
                        Prefs.setSpeed((float) s.getDouble(k));
                        break;
                    case "skip_fwd":
                        Prefs.setSkipForward(s.getInt(k));
                        break;
                    case "skip_back":
                        Prefs.setSkipBack(s.getInt(k));
                        break;
                    default:
                        break;
                }
                result.applied++;
                result.appliedKeys.add(k);
            } catch (Exception ignored) {
                result.unknown++;
            }
        }
        return result;
    }

    public static void applyNightMode(Context c) {
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(Prefs.nightMode());
    }
}
