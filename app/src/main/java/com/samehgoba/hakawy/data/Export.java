package com.samehgoba.hakawy.data;

import android.content.Context;
import android.content.pm.PackageManager;

import com.samehgoba.hakawy.App;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The full export: the app's own APK, the allow-listed settings, and his data - subscriptions,
 * queue and play positions. Downloaded audio stays out; it is media and can be fetched again.
 */
public final class Export {

    private Export() {
    }

    public static void writeZip(Context context, OutputStream out) throws Exception {
        ZipOutputStream zip = new ZipOutputStream(out);
        File apk = new File(context.getApplicationInfo().publicSourceDir);
        if (apk.isFile()) {
            zip.putNextEntry(new ZipEntry("hakawy-" + com.samehgoba.hakawy.BuildConfig.VERSION_NAME + ".apk"));
            try (InputStream in = new FileInputStream(apk)) {
                copy(in, zip);
            }
            zip.closeEntry();
        }

        zip.putNextEntry(new ZipEntry("settings.json"));
        zip.write(Backup.document().toString(2).getBytes("UTF-8"));
        zip.closeEntry();

        zip.putNextEntry(new ZipEntry("library.json"));
        zip.write(libraryJson().toString(2).getBytes("UTF-8"));
        zip.closeEntry();

        zip.finish();
        zip.flush();
    }

    public static JSONObject libraryJson() {
        JSONObject root = new JSONObject();
        Db db = App.get().db();
        try {
            JSONArray subs = new JSONArray();
            for (Show s : db.shows()) {
                JSONObject o = new JSONObject();
                o.put("feedUrl", s.feedUrl);
                o.put("title", s.title);
                o.put("author", s.author);
                o.put("image", s.image);
                subs.put(o);
            }
            root.put("subscriptions", subs);

            JSONArray queue = new JSONArray();
            for (Episode e : db.queue()) {
                JSONObject o = new JSONObject();
                o.put("title", e.title);
                o.put("audioUrl", e.audioUrl);
                o.put("show", e.showTitle);
                queue.put(o);
            }
            root.put("queue", queue);

            JSONArray positions = new JSONArray();
            for (Show s : db.shows()) {
                for (Episode e : db.episodes(s.id, null)) {
                    if (e.positionMs > 0 || e.played == 1) {
                        JSONObject o = new JSONObject();
                        o.put("feedUrl", s.feedUrl);
                        o.put("guid", e.guid);
                        o.put("title", e.title);
                        o.put("positionMs", e.positionMs);
                        o.put("played", e.played == 1);
                        positions.put(o);
                    }
                }
            }
            root.put("positions", positions);
        } catch (Exception ignored) {
        }
        return root;
    }

    private static void copy(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
    }

    public static boolean apkInstalled(Context c) {
        try {
            c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
