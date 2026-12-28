package com.samehgoba.hakawy.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.playback.PlayerCtl;
import com.samehgoba.hakawy.util.Fmt;
import com.samehgoba.hakawy.util.Img;
import com.samehgoba.hakawy.util.Prefs;

public class PlayerActivity extends AppCompatActivity implements PlayerCtl.Listener {

    private ShapeableImageView image;
    private TextView title;
    private TextView sub;
    private TextView position;
    private TextView duration;
    private SeekBar seek;
    private FloatingActionButton play;
    private MaterialButton speedBtn;
    private MaterialButton sleepBtn;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean dragging;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            update();
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_player);
        image = findViewById(R.id.player_image);
        title = findViewById(R.id.player_title);
        sub = findViewById(R.id.player_sub);
        position = findViewById(R.id.player_position);
        duration = findViewById(R.id.player_duration);
        seek = findViewById(R.id.player_seek);
        play = findViewById(R.id.player_play);
        speedBtn = findViewById(R.id.player_speed);
        sleepBtn = findViewById(R.id.player_sleep);

        MaterialToolbar tb = findViewById(R.id.player_toolbar);
        tb.setNavigationOnClickListener(v -> finish());

        PlayerCtl.get().connect(this);
        PlayerCtl.get().addListener(this);

        play.setOnClickListener(v -> PlayerCtl.get().toggle());
        findViewById(R.id.player_back).setOnClickListener(v -> PlayerCtl.get().seekBy(-Prefs.skipBack() * 1000L));
        findViewById(R.id.player_forward).setOnClickListener(v -> PlayerCtl.get().seekBy(Prefs.skipForward() * 1000L));

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) {
                    position.setText(Fmt.duration(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
                dragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                dragging = false;
                PlayerCtl.get().seekTo(sb.getProgress());
            }
        });

        speedBtn.setOnClickListener(this::showSpeedMenu);
        sleepBtn.setOnClickListener(this::showSleepMenu);
        update();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    @Override
    protected void onDestroy() {
        PlayerCtl.get().removeListener(this);
        super.onDestroy();
    }

    @Override
    public void onPlayerChanged() {
        update();
    }

    private void update() {
        PlayerCtl c = PlayerCtl.get();
        title.setText(c.title());
        sub.setText(c.subtitle());
        Img.load(image, c.artwork());
        play.setImageResource(c.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
        speedBtn.setText(Fmt.speedLabel(c.speed()));
        int left = c.sleepMinutesLeft();
        sleepBtn.setText(left > 0 ? getString(R.string.sleep_timer) + " · " + left + " د" : getString(R.string.sleep_timer));
        long dur = c.duration();
        long pos = c.position();
        duration.setText(Fmt.duration(dur));
        if (!dragging) {
            position.setText(Fmt.duration(pos));
            seek.setMax((int) Math.max(1, dur));
            seek.setProgress((int) Math.min(dur, pos));
        }
        if (c.hasError()) {
            showPlaybackError();
        }
        if (!c.hasMedia()) {
            finish();
        }
    }

    private boolean errorShown;

    /** A dead stream says why and offers a retry instead of spinning. */
    private void showPlaybackError() {
        if (errorShown) {
            return;
        }
        errorShown = true;
        com.google.android.material.snackbar.Snackbar.make(findViewById(R.id.player_seek),
                        R.string.playback_failed, com.google.android.material.snackbar.Snackbar.LENGTH_INDEFINITE)
                .setAction(R.string.retry, v -> {
                    errorShown = false;
                    PlayerCtl.get().retry();
                })
                .show();
    }

    private void showSpeedMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        float[] speeds = {0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f};
        for (int i = 0; i < speeds.length; i++) {
            m.getMenu().add(0, i, i, Fmt.speedLabel(speeds[i]));
        }
        m.setOnMenuItemClickListener(item -> {
            PlayerCtl.get().setSpeed(speeds[item.getItemId()]);
            return true;
        });
        m.show();
    }

    private void showSleepMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        int[] minutes = {5, 10, 15, 30, 45, 60};
        for (int i = 0; i < minutes.length; i++) {
            m.getMenu().add(0, i, i, minutes[i] + " دقيقة");
        }
        m.getMenu().add(0, 99, 99, R.string.sleep_off);
        m.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 99) {
                PlayerCtl.get().startSleepTimer(0);
            } else {
                PlayerCtl.get().startSleepTimer(minutes[item.getItemId()]);
            }
            return true;
        });
        m.show();
    }
}
