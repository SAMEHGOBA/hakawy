package com.samehgoba.hakawy.ui;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.imageview.ShapeableImageView;
import com.samehgoba.hakawy.playback.PlayerCtl;
import com.samehgoba.hakawy.util.Img;
import com.samehgoba.hakawy.util.Prefs;
import com.samehgoba.hakawy.update.Updater;
import com.samehgoba.hakawy.update.UpdateCheck;

import android.app.AlertDialog;
import android.view.LayoutInflater;
import android.widget.TextView;

import java.io.File;
import com.google.android.material.navigation.NavigationBarView;
import com.samehgoba.hakawy.R;

public class MainActivity extends AppCompatActivity implements PlayerCtl.Listener {

    private BottomNavigationView nav;
    private int currentTab = R.id.tab_library;
    private boolean switching;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        nav = findViewById(R.id.bottom_nav);
        nav.setOnItemSelectedListener(new NavigationBarView.OnItemSelectedListener() {
            @Override
            public boolean onNavigationItemSelected(@NonNull android.view.MenuItem item) {
                if (switching) {
                    return true;
                }
                showTab(item.getItemId());
                return true;
            }
        });

        View root = findViewById(R.id.container);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, bars.top, 0, 0);
            nav.setPadding(0, 0, 0, bars.bottom);
            return insets;
        });

        if (savedInstanceState == null) {
            showTab(R.id.tab_library);
        }

        checkForUpdates();

        PlayerCtl.get().connect(this);
        PlayerCtl.get().addListener(this);
        setupMiniPlayer();
        askForNotifications();
    }

    private void checkForUpdates() {
        UpdateCheck.run(this, new UpdateCheck.Cb() {
            @Override
            public void onResult(Updater.Release release) {
                if (release == null || isFinishing()) {
                    return;
                }
                if (release.versionName != null && release.versionName.equals(Prefs.dismissedUpdate())) {
                    return;
                }
                showUpdateCard(release);
            }
        });
    }

    public void showUpdateFromSettings(Updater.Release release) {
        showUpdateCard(release);
    }

    private void showUpdateCard(final Updater.Release release) {
        View card = findViewById(R.id.update_card);
        if (card == null) {
            return;
        }
        card.setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.update_title))
                .setText(getString(R.string.update_available, release.versionName));
        String body = release.body == null ? "" : release.body.trim();
        // The body's first lines are the versionCode and hash lines; show what changed, not those.
        StringBuilder shown = new StringBuilder();
        for (String line : body.split("\n")) {
            String t = line.trim();
            if (t.isEmpty() || Updater.VERSION_CODE.matcher(t).find() || Updater.SHA256.matcher(t).find()) {
                continue;
            }
            if (shown.length() > 0) {
                shown.append('\n');
            }
            shown.append(t);
            if (shown.length() > 400) {
                break;
            }
        }
        ((TextView) findViewById(R.id.update_body)).setText(shown.toString());
        findViewById(R.id.update_later).setOnClickListener(v -> {
            Prefs.setDismissedUpdate(release.versionName == null ? "" : release.versionName);
            card.setVisibility(View.GONE);
        });
        findViewById(R.id.update_download).setOnClickListener(v -> downloadUpdate(release));
    }

    private void downloadUpdate(final Updater.Release release) {
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_progress, null);
        ((TextView) content.findViewById(R.id.progress_text)).setText(R.string.update_verifying);
        final AlertDialog dlg = new AlertDialog.Builder(this).setView(content).setCancelable(false).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Updater.DownloadResult r = Updater.download(MainActivity.this, release);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        dlg.dismiss();
                        if (r.failure == Updater.Failure.NO_HASH) {
                            Ui.toast(MainActivity.this, getString(R.string.update_no_hash));
                        } else if (r.failure == Updater.Failure.MISMATCH) {
                            Ui.toast(MainActivity.this, getString(R.string.update_hash_mismatch));
                        } else if (r.failure == Updater.Failure.DOWNLOAD) {
                            Ui.toast(MainActivity.this, getString(R.string.update_download_failed));
                        } else if (r.file != null) {
                            try {
                                Updater.install(MainActivity.this, r.file);
                            } catch (Exception e) {
                                Ui.toast(MainActivity.this, getString(R.string.update_install_failed));
                            }
                        }
                    }
                });
            }
        }).start();
    }

    private void askForNotifications() {
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 11);
        }
    }

    private void setupMiniPlayer() {
        View mini = findViewById(R.id.mini_player);
        mini.setOnClickListener(v -> startActivity(new Intent(this, PlayerActivity.class)));
        findViewById(R.id.mini_play).setOnClickListener(v -> PlayerCtl.get().toggle());
        findViewById(R.id.mini_forward).setOnClickListener(v ->
                PlayerCtl.get().seekBy(com.samehgoba.hakawy.util.Prefs.skipForward() * 1000L));
        updateMiniPlayer();
    }

    private void updateMiniPlayer() {
        View mini = findViewById(R.id.mini_player);
        if (mini == null) {
            return;
        }
        PlayerCtl c = PlayerCtl.get();
        if (!c.hasMedia()) {
            mini.setVisibility(View.GONE);
            return;
        }
        mini.setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.mini_title)).setText(c.title());
        ((TextView) findViewById(R.id.mini_sub)).setText(c.subtitle());
        Img.load((ShapeableImageView) findViewById(R.id.mini_image), c.artwork());
        ((ImageButton) findViewById(R.id.mini_play))
                .setImageResource(c.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
    }

    @Override
    public void onPlayerChanged() {
        updateMiniPlayer();
    }

    @Override
    protected void onDestroy() {
        PlayerCtl.get().removeListener(this);
        super.onDestroy();
    }

    public void showTab(int id) {
        currentTab = id;
        Fragment f;
        if (id == R.id.tab_search) {
            f = new SearchFragment();
        } else if (id == R.id.tab_queue) {
            f = new QueueFragment();
        } else if (id == R.id.tab_settings) {
            f = new SettingsFragment();
        } else {
            f = new LibraryFragment();
        }
        getSupportFragmentManager().beginTransaction()
                .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
                .replace(R.id.container, f)
                .commit();
        if (nav.getSelectedItemId() != id) {
            switching = true;
            nav.setSelectedItemId(id);
            switching = false;
        }
    }

    public void goToSearch() {
        showTab(R.id.tab_search);
    }
}
