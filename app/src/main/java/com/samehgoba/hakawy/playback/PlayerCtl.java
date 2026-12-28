package com.samehgoba.hakawy.playback;

import android.content.ComponentName;
import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.ContextCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import com.google.common.util.concurrent.ListenableFuture;
import com.samehgoba.hakawy.App;
import com.samehgoba.hakawy.data.Episode;
import com.samehgoba.hakawy.util.Prefs;

import java.util.ArrayList;
import java.util.List;

/** One place the whole UI talks to: play this episode, skip, speed, sleep timer, what is playing. */
public final class PlayerCtl {

    public interface Listener {
        void onPlayerChanged();
    }

    private static final PlayerCtl I = new PlayerCtl();

    private static boolean testMode;
    private MediaController controller;
    private boolean connecting;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();
    private int sleepMinutes;
    private long sleepEndsAt;
    private long lastSaved;
    private androidx.media3.common.PlaybackException lastError;

    private PlayerCtl() {
    }

    public static PlayerCtl get() {
        return I;
    }

    public void addListener(Listener l) {
        if (!listeners.contains(l)) {
            listeners.add(l);
        }
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    private void notifyChanged() {
        for (Listener l : new ArrayList<>(listeners)) {
            l.onPlayerChanged();
        }
    }

    /**
     * Unit tests only. Robolectric cannot bind a media session service, so tests skip the
     * controller. Guarded by BuildConfig.DEBUG: a release build cannot turn this on.
     */
    public static void setTestMode(boolean on) {
        if (!com.samehgoba.hakawy.BuildConfig.DEBUG) {
            return;
        }
        testMode = on;
    }

    public void connect(Context context) {
        if (testMode || controller != null || connecting) {
            return;
        }
        connecting = true;
        SessionToken token = new SessionToken(context.getApplicationContext(),
                new ComponentName(context.getApplicationContext(), PlaybackService.class));
        ListenableFuture<MediaController> future = new MediaController.Builder(context.getApplicationContext(), token).buildAsync();
        future.addListener(() -> {
            try {
                controller = future.get();
                controller.setPlaybackParameters(new PlaybackParameters(Prefs.speed()));
                controller.addListener(new Player.Listener() {
                    @Override
                    public void onEvents(Player player, Player.Events events) {
                        savePositionSoon();
                        notifyChanged();
                    }

                    @Override
                    public void onPlaybackStateChanged(int state) {
                        if (state == Player.STATE_ENDED) {
                            markCurrentPlayed();
                        }
                        notifyChanged();
                    }

                    @Override
                    public void onIsPlayingChanged(boolean isPlaying) {
                        notifyChanged();
                    }

                    @Override
                    public void onPlayerError(androidx.media3.common.PlaybackException error) {
                        lastError = error;
                        notifyChanged();
                    }
                });
                notifyChanged();
            } catch (Exception ignored) {
            } finally {
                connecting = false;
            }
        }, ContextCompat.getMainExecutor(context.getApplicationContext()));
    }

    public boolean ready() {
        return controller != null;
    }

    public void play(Context context, final Episode e) {
        connect(context);
        if (controller == null) {
            handler.postDelayed(() -> play(context, e), 300);
            return;
        }
        String uri = resolvePlayUri(context, e);
        if (uri == null || uri.isEmpty()) {
            return;
        }
        MediaMetadata.Builder md = new MediaMetadata.Builder()
                .setTitle(e.title)
                .setArtist(e.showTitle)
                .setAlbumTitle(e.showTitle);
        if (e.showImage != null && !e.showImage.isEmpty()) {
            md.setArtworkUri(Uri.parse(e.showImage));
        }
        MediaItem item = new MediaItem.Builder()
                .setUri(uri)
                .setMediaId(String.valueOf(e.id))
                .setMediaMetadata(md.build())
                .build();
        controller.setMediaItem(item, Math.max(0, e.positionMs));
        controller.setPlaybackParameters(new PlaybackParameters(Prefs.speed()));
        controller.prepare();
        controller.play();
        notifyChanged();
    }

    public boolean hasError() {
        return lastError != null;
    }

    public void clearError() {
        lastError = null;
        notifyChanged();
    }

    /** Retries the same item after a network or stream failure. */
    public void retry() {
        lastError = null;
        if (controller != null) {
            controller.prepare();
            controller.play();
        }
        notifyChanged();
    }

    /** A downloaded episode plays from the device; anything else streams. */
    public static String uriFor(Episode e) {
        if (e == null) {
            return null;
        }
        return e.localPath != null && !e.localPath.isEmpty() ? e.localPath : e.audioUrl;
    }

    /**
     * The file can disappear: the folder grant is revoked, the tree moves, the provider changes.
     * When the local file no longer resolves, the row is marked for re-download and the stream is
     * used instead of failing.
     */
    public static String resolvePlayUri(Context context, Episode e) {
        if (e == null) {
            return null;
        }
        if (e.localPath == null || e.localPath.isEmpty()) {
            return e.audioUrl;
        }
        boolean ok;
        if (e.localPath.startsWith("content://")) {
            ok = false;
            try (android.content.res.AssetFileDescriptor fd =
                         context.getContentResolver().openAssetFileDescriptor(android.net.Uri.parse(e.localPath), "r")) {
                ok = fd != null;
            } catch (Exception ignored) {
            }
        } else {
            ok = new java.io.File(e.localPath).isFile();
        }
        if (ok) {
            return e.localPath;
        }
        App.get().db().setDownload(e.id, 0, null, 0);
        return e.audioUrl;
    }

    public void toggle() {
        if (controller == null) {
            return;
        }
        if (controller.isPlaying()) {
            controller.pause();
            savePositionNow();
        } else {
            if (controller.getPlaybackState() == Player.STATE_IDLE) {
                controller.prepare();
            }
            controller.play();
        }
        notifyChanged();
    }

    public void seekBy(long deltaMs) {
        if (controller == null) {
            return;
        }
        long pos = controller.getCurrentPosition() + deltaMs;
        long dur = controller.getDuration();
        if (dur > 0) {
            pos = Math.max(0, Math.min(dur - 1000, pos));
        } else {
            pos = Math.max(0, pos);
        }
        controller.seekTo(pos);
        notifyChanged();
    }

    public void seekTo(long ms) {
        if (controller != null) {
            controller.seekTo(Math.max(0, ms));
            notifyChanged();
        }
    }

    public void setSpeed(float speed) {
        Prefs.setSpeed(speed);
        if (controller != null) {
            controller.setPlaybackParameters(new PlaybackParameters(speed));
        }
        notifyChanged();
    }

    public float speed() {
        return Prefs.speed();
    }

    public void startSleepTimer(int minutes) {
        sleepMinutes = minutes;
        handler.removeCallbacks(sleepRunnable);
        if (minutes <= 0) {
            sleepEndsAt = 0;
            notifyChanged();
            return;
        }
        sleepEndsAt = System.currentTimeMillis() + minutes * 60_000L;
        handler.postDelayed(sleepRunnable, minutes * 60_000L);
        notifyChanged();
    }

    private final Runnable sleepRunnable = new Runnable() {
        @Override
        public void run() {
            fadeOutThenPause(10);
        }
    };

    /** Winds the volume down over about five seconds, then pauses, then puts the volume back. */
    private void fadeOutThenPause(final int stepsLeft) {
        if (controller == null) {
            finishSleep();
            return;
        }
        if (stepsLeft <= 0) {
            controller.pause();
            controller.setVolume(1f);
            finishSleep();
            return;
        }
        controller.setVolume(stepsLeft / 10f);
        handler.postDelayed(() -> fadeOutThenPause(stepsLeft - 1), 500);
    }

    private void finishSleep() {
        savePositionNow();
        sleepMinutes = 0;
        sleepEndsAt = 0;
        notifyChanged();
    }

    public int sleepMinutesLeft() {
        if (sleepEndsAt == 0) {
            return 0;
        }
        long left = sleepEndsAt - System.currentTimeMillis();
        return left <= 0 ? 0 : (int) Math.ceil(left / 60000.0);
    }

    private void savePositionSoon() {
        long now = System.currentTimeMillis();
        if (now - lastSaved < 5000) {
            return;
        }
        lastSaved = now;
        savePositionNow();
    }

    private void savePositionNow() {
        if (controller == null) {
            return;
        }
        String id = controller.getCurrentMediaItem() == null ? null : controller.getCurrentMediaItem().mediaId;
        if (id == null) {
            return;
        }
        try {
            long episodeId = Long.parseLong(id);
            long pos = controller.getCurrentPosition();
            if (pos > 3000) {
                App.get().db().setPosition(episodeId, pos);
            }
        } catch (Exception ignored) {
        }
    }

    private void markCurrentPlayed() {
        if (controller == null || controller.getCurrentMediaItem() == null) {
            return;
        }
        try {
            long id = Long.parseLong(controller.getCurrentMediaItem().mediaId);
            App.get().db().setPlayed(id, true);
        } catch (Exception ignored) {
        }
    }

    // ---- what the UI needs to draw ----

    public boolean hasMedia() {
        return controller != null && controller.getCurrentMediaItem() != null;
    }

    public boolean isPlaying() {
        return controller != null && controller.isPlaying();
    }

    public String title() {
        if (!hasMedia() || controller.getMediaMetadata() == null) {
            return "";
        }
        CharSequence t = controller.getMediaMetadata().title;
        return t == null ? "" : t.toString();
    }

    public String subtitle() {
        if (!hasMedia() || controller.getMediaMetadata() == null) {
            return "";
        }
        CharSequence a = controller.getMediaMetadata().artist;
        return a == null ? "" : a.toString();
    }

    public String artwork() {
        if (!hasMedia() || controller.getMediaMetadata() == null || controller.getMediaMetadata().artworkUri == null) {
            return null;
        }
        return controller.getMediaMetadata().artworkUri.toString();
    }

    public long position() {
        return controller == null ? 0 : controller.getCurrentPosition();
    }

    public long duration() {
        if (controller == null) {
            return 0;
        }
        long d = controller.getDuration();
        return d < 0 ? 0 : d;
    }
}
