package com.samehgoba.hakawy.data;

import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tracks episode downloads: what is running, how far along, and who wants to hear about it. */
public final class Downloads {

    public interface Listener {
        void onDownloadChanged(long episodeId, int percent, boolean done, boolean failed);
    }

    private static final List<Listener> LISTENERS = new ArrayList<>();
    private static final Map<Long, Integer> PROGRESS = new HashMap<>();
    private static final Map<Long, Boolean> ACTIVE = new HashMap<>();

    private Downloads() {
    }

    public static void addListener(Listener l) {
        if (!LISTENERS.contains(l)) {
            LISTENERS.add(l);
        }
    }

    public static void removeListener(Listener l) {
        LISTENERS.remove(l);
    }

    public static void start(Context c, Episode e) {
        Intent i = new Intent(c, com.samehgoba.hakawy.playback.DownloadService.class);
        i.putExtra("episode_id", e.id);
        i.putExtra("url", e.audioUrl);
        i.putExtra("title", e.title);
        i.putExtra("show", e.showTitle);
        if (Build.VERSION.SDK_INT >= 26) {
            c.startForegroundService(i);
        } else {
            c.startService(i);
        }
        ACTIVE.put(e.id, true);
        PROGRESS.put(e.id, 0);
        notifyAll(e.id, 0, false, false);
    }

    public static int percent(long episodeId) {
        Integer p = PROGRESS.get(episodeId);
        return p == null ? -1 : p;
    }

    public static boolean active(long episodeId) {
        Boolean b = ACTIVE.get(episodeId);
        return b != null && b;
    }

    public static void update(long episodeId, int pct, boolean done, boolean failed) {
        if (done || failed) {
            ACTIVE.remove(episodeId);
            PROGRESS.remove(episodeId);
        } else {
            PROGRESS.put(episodeId, pct);
        }
        notifyAll(episodeId, pct, done, failed);
    }

    private static void notifyAll(long id, int pct, boolean done, boolean failed) {
        for (Listener l : new ArrayList<>(LISTENERS)) {
            l.onDownloadChanged(id, pct, done, failed);
        }
    }
}
