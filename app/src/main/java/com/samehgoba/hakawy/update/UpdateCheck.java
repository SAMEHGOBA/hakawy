package com.samehgoba.hakawy.update;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.samehgoba.hakawy.util.Prefs;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** At most one check an hour, always off the main thread, and a failed check says nothing. */
public final class UpdateCheck {

    public interface Cb {
        void onResult(Updater.Release release);
    }

    private static final long MIN_GAP_MS = 60L * 60L * 1000L;
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean running;

    private UpdateCheck() {
    }

    public static void run(Context context, final Cb cb) {
        run(context, false, cb);
    }

    public static void run(Context context, boolean force, final Cb cb) {
        final Context app = context.getApplicationContext();
        if (running) {
            return;
        }
        if (!force && System.currentTimeMillis() - Prefs.lastUpdateCheck() < MIN_GAP_MS) {
            return;
        }
        running = true;
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                Updater.Release release = null;
                try {
                    release = Updater.check();
                } catch (Exception ignored) {
                    // Silence on failure. It will try again next launch.
                }
                Prefs.setLastUpdateCheck(System.currentTimeMillis());
                Prefs.setLastUpdateResult(release == null ? "" : release.versionName);
                final Updater.Release r = release;
                running = false;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        if (cb != null) {
                            cb.onResult(r);
                        }
                    }
                });
            }
        });
    }
}
