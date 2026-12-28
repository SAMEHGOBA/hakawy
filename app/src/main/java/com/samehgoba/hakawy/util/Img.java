package com.samehgoba.hakawy.util;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import com.samehgoba.hakawy.net.Http;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Img {

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Img() {
    }

    public static void load(final ImageView view, final String url) {
        if (view == null) {
            return;
        }
        if (url == null || url.isEmpty()) {
            view.setImageDrawable(null);
            return;
        }
        Bitmap cached = CACHE.get(url);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setTag(url);
        view.setImageDrawable(null);
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    byte[] bytes = Http.getBytes(url, 6 * 1024 * 1024);
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
                    int scale = 1;
                    while (o.outWidth / scale > 700) {
                        scale *= 2;
                    }
                    BitmapFactory.Options o2 = new BitmapFactory.Options();
                    o2.inSampleSize = scale;
                    final Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o2);
                    if (bmp != null) {
                        CACHE.put(url, bmp);
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                if (url.equals(view.getTag())) {
                                    view.setImageBitmap(bmp);
                                }
                            }
                        });
                    }
                } catch (Exception ignored) {
                }
            }
        });
    }
}
