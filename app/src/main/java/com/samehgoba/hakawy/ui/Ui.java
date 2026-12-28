package com.samehgoba.hakawy.ui;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.Toast;

import com.google.android.material.snackbar.Snackbar;
import com.samehgoba.hakawy.R;
import com.samehgoba.hakawy.net.FeedResolver;

public final class Ui {

    private Ui() {
    }

    public static void toast(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }

    public static void snack(View v, String msg) {
        Snackbar.make(v, msg, Snackbar.LENGTH_LONG).show();
    }

    public static String messageFor(Context c, Exception e) {
        if (e instanceof FeedResolver.ResolveError) {
            switch (((FeedResolver.ResolveError) e).kind) {
                case SPOTIFY:
                    return c.getString(R.string.spotify_shared);
                case YOUTUBE:
                    return c.getString(R.string.youtube_shared);
                case NO_FEED:
                    return c.getString(R.string.resolve_no_feed);
                case BAD_LINK:
                    return c.getString(R.string.resolve_bad_link);
                case NETWORK:
                default:
                    return c.getString(R.string.resolve_network);
            }
        }
        return c.getString(R.string.error_generic);
    }

    public static void openYoutube(Context c, String url) {
        Intent app = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        app.setPackage("com.google.android.youtube");
        app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(app);
        } catch (Exception e) {
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                c.startActivity(web);
            } catch (Exception ignored) {
            }
        }
    }

    public static void openUrl(Context c, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            toast(c, c.getString(R.string.error_generic));
        }
    }
}
