package com.samehgoba.hakawy.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.data.Repo;
import com.samehgoba.hakawy.data.Show;
import com.samehgoba.hakawy.net.FeedResolver;

/** Receives a link shared from any other app and offers to subscribe. */
public class ShareActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle b) {
        super.onCreate(b);
        Intent intent = getIntent();
        String text = intent == null ? null : intent.getStringExtra(Intent.EXTRA_TEXT);
        if (text == null && intent != null && intent.getData() != null) {
            text = intent.getData().toString();
        }
        if (text == null || text.trim().isEmpty()) {
            Ui.toast(this, getString(R.string.share_nothing));
            finish();
            return;
        }
        final String link = text.trim();
        if (isHost(link, "spotify.") || isHost(link, "spotify.link")) {
            plainDialog(getString(R.string.spotify_shared));
            return;
        }
        if (isHost(link, "youtube.") || isHost(link, "youtu.be")) {
            saveYouTube(link);
            return;
        }
        resolve(link);
    }

    private boolean isHost(String url, String needle) {
        String u = url.toLowerCase();
        return u.contains("//" + needle) || u.contains("." + needle) || u.contains(needle);
    }

    /** A shared YouTube link becomes a library row, then opens in the YouTube app. */
    private void saveYouTube(final String link) {
        Repo.get().saveYoutubeLink(link, new Repo.Cb<com.samehgoba.hakawy.data.Link>() {
            @Override
            public void ok(com.samehgoba.hakawy.data.Link l) {
                Ui.toast(ShareActivity.this, getString(R.string.youtube_saved));
                Ui.openYoutube(ShareActivity.this, link);
                finish();
            }

            @Override
            public void fail(Exception e) {
                Ui.openYoutube(ShareActivity.this, link);
                finish();
            }
        });
    }

    private void plainDialog(String message) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.share_title)
                .setMessage(message)
                .setPositiveButton(R.string.close, (d, w) -> finish())
                .setOnDismissListener(d -> finish())
                .show();
    }

    private void resolve(final String link) {
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_progress, null);
        ((TextView) content.findViewById(R.id.progress_text)).setText(R.string.resolving);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(content)
                .setCancelable(false)
                .show();
        Repo.get().subscribe(link, new Repo.Cb<Show>() {
            @Override
            public void ok(Show show) {
                dlg.dismiss();
                Ui.toast(ShareActivity.this, getString(R.string.subscribed_toast, show.title));
                startActivity(ShowActivity.intent(ShareActivity.this, show.id));
                finish();
            }

            @Override
            public void fail(Exception e) {
                dlg.dismiss();
                if (e instanceof FeedResolver.ResolveError
                        && ((FeedResolver.ResolveError) e).kind == FeedResolver.Kind.YOUTUBE) {
                    Ui.openYoutube(ShareActivity.this, link);
                    finish();
                    return;
                }
                plainDialog(Ui.messageFor(ShareActivity.this, e));
            }
        });
    }
}
