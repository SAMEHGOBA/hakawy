package com.samehgoba.hakawy.playback;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.documentfile.provider.DocumentFile;

import com.samehgoba.hakawy.App;
import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.data.Downloads;
import com.samehgoba.hakawy.util.Prefs;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Downloads episodes to app storage or to a folder he picked, with a progress notification. */
public class DownloadService extends Service {

    private static final String CHANNEL = "downloads";
    private static final int NOTIF_ID = 42;

    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final AtomicInteger running = new AtomicInteger();

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(final Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        final long episodeId = intent.getLongExtra("episode_id", 0);
        final String url = intent.getStringExtra("url");
        final String title = intent.getStringExtra("title");
        final String show = intent.getStringExtra("show");
        if (episodeId == 0 || url == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        createChannel();
        startForeground(NOTIF_ID, notification(title, show, 0, true));
        running.incrementAndGet();

        pool.execute(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    ok = download(episodeId, url, title, show);
                } catch (Exception ignored) {
                } finally {
                    Downloads.update(episodeId, ok ? 100 : 0, ok, !ok);
                    if (running.decrementAndGet() <= 0) {
                        stopForeground(true);
                        stopSelf();
                    }
                }
            }
        });
        return START_NOT_STICKY;
    }

    private boolean download(long episodeId, String url, String title, String show) {
        if (Prefs.wifiOnly() && !onWifi()) {
            return false;
        }
        File tmp = new File(getCacheDir(), "dl-" + episodeId + ".part");
        String storedUri = null;
        long total = 0;
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(20000);
            c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", "Hakawy/1.0");
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) {
                return false;
            }
            long len = c.getContentLength();
            InputStream in = c.getInputStream();
            FileOutputStream fos = new FileOutputStream(tmp);
            byte[] buf = new byte[32768];
            int n;
            long done = 0;
            long lastNotif = 0;
            while ((n = in.read(buf)) > 0) {
                fos.write(buf, 0, n);
                done += n;
                total = done;
                long now = System.currentTimeMillis();
                if (now - lastNotif > 900) {
                    lastNotif = now;
                    int pct = len > 0 ? (int) (done * 100 / len) : 0;
                    Downloads.update(episodeId, pct, false, false);
                    NotificationManager nm = getSystemService(NotificationManager.class);
                    if (nm != null) {
                        nm.notify(NOTIF_ID, notification(title, show, pct, false));
                    }
                }
            }
            fos.close();
            in.close();

            String name = safeName(title, episodeId) + ".mp3";
            if (Prefs.downloadMode() == Prefs.DL_FOLDER && Prefs.downloadTree() != null) {
                storedUri = copyToTree(Uri.parse(Prefs.downloadTree()), tmp, name);
                if (storedUri == null) {
                    return false;
                }
            } else {
                File dir = new File(getExternalFilesDir(null), "downloads");
                if (!dir.exists() && !dir.mkdirs()) {
                    return false;
                }
                File dest = new File(dir, safeName(show, 0) + " - " + name);
                if (dest.exists() && !dest.delete()) {
                    return false;
                }
                copy(tmp, dest);
                storedUri = dest.getAbsolutePath();
            }
            App.get().db().setDownload(episodeId, 1, storedUri, total);
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) {
                c.disconnect();
            }
            if (tmp.exists()) {
                tmp.delete();
            }
        }
    }

    private String copyToTree(Uri tree, File tmp, String name) {
        try {
            DocumentFile dir = DocumentFile.fromTreeUri(this, tree);
            if (dir == null || !dir.canWrite()) {
                return null;
            }
            DocumentFile existing = dir.findFile(name);
            if (existing != null) {
                existing.delete();
            }
            DocumentFile out = dir.createFile("audio/mpeg", name);
            if (out == null) {
                return null;
            }
            ContentResolver cr = getContentResolver();
            OutputStream os = cr.openOutputStream(out.getUri(), "w");
            if (os == null) {
                return null;
            }
            copy(new java.io.FileInputStream(tmp), os);
            return out.getUri().toString();
        } catch (Exception e) {
            return null;
        }
    }

    private void copy(File from, File to) throws Exception {
        try (InputStream in = new java.io.FileInputStream(from);
             OutputStream out = new FileOutputStream(to)) {
            copy(in, out);
        }
    }

    private void copy(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[32768];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        out.flush();
        out.close();
        in.close();
    }

    private boolean onWifi() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return true;
        }
        NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }

    /**
     * Filenames stay short and boring: no separators, no control characters, no bidi marks,
     * and a stable suffix so two episodes never collide and the name never has to be guessed.
     */
    private static String safeName(String s, long suffix) {
        if (s == null || s.trim().isEmpty()) {
            return suffix > 0 ? "episode-" + suffix : "episode";
        }
        String clean = s
                .replaceAll("[\\u0000-\\u001f\\u007f]", "")
                .replaceAll("[\\u200e\\u200f\\u061c\\u202a-\\u202e\\u2066-\\u2069]", "")
                .replaceAll("[\\\\/:*?\"<>|]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (clean.length() > 60) {
            clean = clean.substring(0, 60).trim();
        }
        if (clean.isEmpty()) {
            return suffix > 0 ? "episode-" + suffix : "episode";
        }
        return suffix > 0 ? clean + "-" + suffix : clean;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL,
                        getString(R.string.downloads_title), NotificationManager.IMPORTANCE_LOW);
                nm.createNotificationChannel(ch);
            }
        }
    }

    private Notification notification(String title, String show, int pct, boolean indeterminate) {
        NotificationCompat.Builder b = new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title == null ? getString(R.string.downloads_title) : title)
                .setContentText(show == null ? "" : show)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, pct, indeterminate);
        return b.build();
    }
}
