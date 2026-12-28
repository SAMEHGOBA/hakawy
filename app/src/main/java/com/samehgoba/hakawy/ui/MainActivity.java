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

        PlayerCtl.get().connect(this);
        PlayerCtl.get().addListener(this);
        setupMiniPlayer();
        askForNotifications();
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
