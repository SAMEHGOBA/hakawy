package com.samehgoba.hakawy.net;

import org.json.JSONObject;

import java.net.URLEncoder;

/** Titles and thumbnails for YouTube links through the public oEmbed endpoint. No API key, no player. */
public final class YouTube {

    private YouTube() {
    }

    public static boolean isYouTube(String url) {
        String u = url.toLowerCase();
        return u.contains("youtube.com") || u.contains("youtu.be");
    }

    public static class Info {
        public String title;
        public String thumb;
    }

    public static Info info(String url) {
        Info i = new Info();
        try {
            String api = "https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode(url, "UTF-8");
            JSONObject o = new JSONObject(Http.getString(api, 512 * 1024));
            i.title = o.optString("title", null);
            i.thumb = o.optString("thumbnail_url", null);
        } catch (Exception ignored) {
        }
        if (i.title == null) {
            i.title = url;
        }
        return i;
    }
}
