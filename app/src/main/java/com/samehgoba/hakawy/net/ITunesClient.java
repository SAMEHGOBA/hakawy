package com.samehgoba.hakawy.net;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** The public iTunes Search API: Apple's whole public podcast catalogue, each with its RSS feed. */
public final class ITunesClient {

    public static class Result {
        public String title;
        public String author;
        public String image;
        public String feedUrl;
        public String genre;
        public int episodes;
    }

    private ITunesClient() {
    }

    public static List<Result> search(String term) throws Exception {
        String q = enc(term);
        String url = "https://itunes.apple.com/search?media=podcast&entity=podcast&limit=30&country=eg&term=" + q;
        return parse(Http.getString(url));
    }

    public static List<Result> searchWorldwide(String term) throws Exception {
        String q = enc(term);
        String url = "https://itunes.apple.com/search?media=podcast&entity=podcast&limit=30&term=" + q;
        return parse(Http.getString(url));
    }

    public static String feedUrlForId(String collectionId) throws Exception {
        String url = "https://itunes.apple.com/lookup?id=" + enc(collectionId) + "&entity=podcast";
        List<Result> r = parse(Http.getString(url));
        for (Result x : r) {
            if (x.feedUrl != null && !x.feedUrl.isEmpty()) {
                return x.feedUrl;
            }
        }
        return null;
    }

    public static Result lookupFeed(String feedUrl) throws Exception {
        String url = "https://itunes.apple.com/lookup?entity=podcast&feedUrl=" + enc(feedUrl);
        List<Result> r = parse(Http.getString(url));
        return r.isEmpty() ? null : r.get(0);
    }

    private static List<Result> parse(String json) throws Exception {
        List<Result> out = new ArrayList<>();
        JSONObject root = new JSONObject(json);
        JSONArray arr = root.optJSONArray("results");
        if (arr == null) {
            return out;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            Result r = new Result();
            r.title = first(o, "collectionName", "trackName");
            r.author = first(o, "artistName", "collectionCensoredName");
            r.image = first(o, "artworkUrl600", "artworkUrl100", "artworkUrl60");
            r.feedUrl = o.optString("feedUrl", null);
            r.genre = o.optString("primaryGenreName", null);
            r.episodes = o.optInt("trackCount", 0);
            if (r.title != null) {
                out.add(r);
            }
        }
        return out;
    }

    private static String first(JSONObject o, String... keys) {
        for (String k : keys) {
            String v = o.optString(k, null);
            if (v != null && !v.isEmpty()) {
                return v;
            }
        }
        return null;
    }

    private static String enc(String s) throws UnsupportedEncodingException {
        return URLEncoder.encode(s, "UTF-8");
    }
}
