package com.samehgoba.hakawy.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.textfield.TextInputEditText;
import com.samehgoba.hakawy.App;
import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.data.Episode;
import com.samehgoba.hakawy.data.Repo;
import com.samehgoba.hakawy.data.Show;
import com.samehgoba.hakawy.util.Img;

import java.util.List;

public class ShowActivity extends AppCompatActivity {

    private static final String EXTRA_SHOW = "show_id";

    private long showId;
    private Show show;
    private EpisodeAdapter adapter;
    private RecyclerView list;
    private ProgressBar progress;
    private TextView empty;
    private TextView meta;
    private String query = "";

    public static Intent intent(Context c, long showId) {
        Intent i = new Intent(c, ShowActivity.class);
        i.putExtra(EXTRA_SHOW, showId);
        return i;
    }

    @Override
    protected void onCreate(@Nullable Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_show);
        showId = getIntent().getLongExtra(EXTRA_SHOW, 0);
        show = App.get().db().show(showId);
        if (show == null) {
            finish();
            return;
        }

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.inflateMenu(R.menu.menu_show);
        toolbar.setOnMenuItemClickListener(this::onMenu);

        ((TextView) findViewById(R.id.show_title)).setText(show.title);
        ((TextView) findViewById(R.id.show_author)).setText(show.author == null ? "" : show.author);
        ((TextView) findViewById(R.id.show_desc)).setText(show.description == null ? "" : show.description);
        meta = findViewById(R.id.show_meta);
        Img.load((ShapeableImageView) findViewById(R.id.show_image), show.image);

        list = findViewById(R.id.episode_list);
        progress = findViewById(R.id.show_progress);
        empty = findViewById(R.id.show_empty);
        adapter = new EpisodeAdapter(new EpisodeAdapter.Listener() {
            @Override
            public void onPlay(Episode e) {
                if (e.audioUrl == null || e.audioUrl.isEmpty()) {
                    Ui.toast(ShowActivity.this, getString(R.string.no_audio));
                    return;
                }
                com.samehgoba.hakawy.playback.PlayerCtl.get().play(ShowActivity.this, e);
                startActivity(new Intent(ShowActivity.this, PlayerActivity.class));
            }

            @Override
            public void onMore(Episode e, View anchor) {
                showEpisodeMenu(e, anchor);
            }
        });
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        TextInputEditText search = findViewById(R.id.episode_search_input);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s == null ? "" : s.toString().trim();
                loadEpisodes();
            }
        });

        loadEpisodes();
        if (System.currentTimeMillis() - show.lastFetch > 30L * 60L * 1000L) {
            refresh();
        }
    }

    private void loadEpisodes() {
        List<Episode> eps = App.get().db().episodes(showId, query);
        adapter.setItems(eps);
        int count = App.get().db().episodeCount(showId);
        meta.setText(getString(R.string.episodes_count, count));
        if (eps.isEmpty() && count > 0) {
            empty.setText(R.string.show_empty);
            empty.setVisibility(View.VISIBLE);
        } else if (eps.isEmpty()) {
            empty.setText(R.string.show_empty);
            empty.setVisibility(View.VISIBLE);
        } else {
            empty.setVisibility(View.GONE);
        }
    }

    private boolean onMenu(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_refresh) {
            refresh();
            return true;
        }
        if (id == R.id.action_feed) {
            Ui.openUrl(this, show.feedUrl);
            return true;
        }
        if (id == R.id.action_unsubscribe) {
            new AlertDialog.Builder(this)
                    .setMessage(getString(R.string.unsubscribe_confirm, show.title))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.menu_unsubscribe, (d, w) -> {
                        Repo.get().unsubscribe(showId, new Runnable() {
                            @Override
                            public void run() {
                                Ui.toast(ShowActivity.this, getString(R.string.unsubscribed, show.title));
                                finish();
                            }
                        });
                    })
                    .show();
            return true;
        }
        return false;
    }

    private void refresh() {
        progress.setVisibility(View.VISIBLE);
        Repo.get().refreshShow(showId, new Repo.Cb<Integer>() {
            @Override
            public void ok(Integer added) {
                progress.setVisibility(View.GONE);
                show = App.get().db().show(showId);
                if (show != null) {
                    Img.load((ShapeableImageView) findViewById(R.id.show_image), show.image);
                }
                loadEpisodes();
            }

            @Override
            public void fail(Exception e) {
                progress.setVisibility(View.GONE);
                Ui.toast(ShowActivity.this, getString(R.string.show_failed));
            }
        });
    }

    private void deleteDownload(Episode e) {
        try {
            if (e.localPath != null && e.localPath.startsWith("content://")) {
                getContentResolver().delete(android.net.Uri.parse(e.localPath), null, null);
            } else if (e.localPath != null) {
                new java.io.File(e.localPath).delete();
            }
        } catch (Exception ignored) {
        }
        App.get().db().setDownload(e.id, 0, null, 0);
        Ui.toast(this, getString(R.string.delete_download));
    }

    private void showEpisodeMenu(final Episode e, View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, e.played == 1 ? R.string.mark_unplayed : R.string.mark_played);
        boolean queued = App.get().db().inQueue(e.id);
        m.getMenu().add(0, 2, 1, queued ? R.string.remove_from_queue : R.string.add_to_queue);
        if (e.audioUrl != null && !e.audioUrl.isEmpty()) {
            m.getMenu().add(0, 3, 2, R.string.play);
            if (e.downloaded == 1) {
                m.getMenu().add(0, 5, 3, R.string.delete_download);
            } else if (!com.samehgoba.hakawy.data.Downloads.active(e.id)) {
                m.getMenu().add(0, 4, 3, R.string.download);
            }
        }
        m.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                App.get().db().setPlayed(e.id, e.played != 1);
                loadEpisodes();
            } else if (item.getItemId() == 2) {
                if (queued) {
                    App.get().db().removeFromQueue(e.id);
                } else {
                    App.get().db().addToQueue(e.id);
                    Ui.toast(this, getString(R.string.added_to_queue));
                }
            } else if (item.getItemId() == 4) {
                com.samehgoba.hakawy.data.Downloads.start(this, e);
                loadEpisodes();
            } else if (item.getItemId() == 5) {
                deleteDownload(e);
                loadEpisodes();
            } else if (item.getItemId() == 3) {
                if (TextUtils.isEmpty(e.audioUrl)) {
                    Ui.toast(this, getString(R.string.no_audio));
                } else {
                    com.samehgoba.hakawy.playback.PlayerCtl.get().play(this, e);
                    startActivity(new Intent(this, PlayerActivity.class));
                }
            }
            return true;
        });
        m.show();
    }
}
