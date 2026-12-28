package com.samehgoba.hakawy.net;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns whatever he pasted or shared into a feed URL: a direct RSS URL, an Apple Podcasts
 * show page, or a website that has a feed behind it. Spotify and YouTube are reported as
 * what they are instead of failing quietly.
 */
public final class FeedResolver {

    public enum Kind {SPOTIFY, YOUTUBE, NO_FEED, BAD_LINK, NETWORK}

    public static class ResolveError extends Exception {
        public final Kind kind;

        public ResolveError(Kind k, String msg) {
            super(msg);
            this.kind = k;
        }
    }

    public static class Resolved {
        public String feedUrl;
        public FeedParser.Feed feed;
    }

    private static final Pattern LINK_TAG = Pattern.compile(
            "<link\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern HREF = Pattern.compile(
            "href\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern TYPE = Pattern.compile(
            "type\\s*=\\s*[\"'](application/(rss|atom)\\+xml)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern APPLE_ID = Pattern.compile("/id(\\d+)");

    private FeedResolver() {
    }

    public static Resolved resolve(String raw) throws ResolveError {
        String input = raw == null ? "" : raw.trim();
        // Shared text often arrives with a title or extra words around the link.
        Matcher m = Pattern.compile("https?://\\S+").matcher(input);
        if (m.find()) {
            input = m.group();
        }
        if (input.isEmpty()) {
            throw new ResolveError(Kind.BAD_LINK, "empty");
        }
        if (!input.startsWith("http://") && !input.startsWith("https://")) {
            input = "https://" + input;
        }
        String host;
        try {
            host = new URI(input).getHost();
        } catch (Exception e) {
            throw new ResolveError(Kind.BAD_LINK, "bad uri");
        }
        if (host == null) {
            throw new ResolveError(Kind.BAD_LINK, "no host");
        }
        host = host.toLowerCase();

        if (host.contains("spotify.com") || host.contains("spotify.link")) {
            throw new ResolveError(Kind.SPOTIFY, "spotify");
        }
        if (host.contains("youtube.com") || host.contains("youtu.be")) {
            throw new ResolveError(Kind.YOUTUBE, "youtube");
        }

        if (host.contains("podcasts.apple.com")) {
            Matcher id = APPLE_ID.matcher(input);
            if (id.find()) {
                String feed = lookupApple(id.group(1));
                if (feed == null) {
                    throw new ResolveError(Kind.NO_FEED, "apple no feed");
                }
                return fromFeedUrl(feed);
            }
            throw new ResolveError(Kind.NO_FEED, "apple no id");
        }

        // A direct feed URL, or a web page that may point at one.
        String body;
        try {
            body = Http.getString(input, 3 * 1024 * 1024);
        } catch (Exception e) {
            throw new ResolveError(Kind.NETWORK, "fetch failed");
        }
        String head = body.substring(0, Math.min(body.length(), 400)).trim().toLowerCase();
        if (head.startsWith("<?xml") || head.startsWith("<rss") || head.startsWith("<feed")
                || head.contains("<rss") || head.contains("<channel")) {
            return fromFeedUrl(input, body);
        }
        String discovered = findFeedLink(body, input);
        if (discovered != null) {
            return fromFeedUrl(discovered);
        }
        for (String guess : guesses(input)) {
            try {
                String g = Http.getString(guess, 512 * 1024);
                String gh = g.substring(0, Math.min(g.length(), 400)).toLowerCase();
                if (gh.contains("<rss") || gh.contains("<feed")) {
                    return fromFeedUrl(guess, g);
                }
            } catch (Exception ignored) {
            }
        }
        throw new ResolveError(Kind.NO_FEED, "no feed on page");
    }

    private static String lookupApple(String id) {
        try {
            return ITunesClient.feedUrlForId(id);
        } catch (Exception e) {
            return null;
        }
    }

    private static Resolved fromFeedUrl(String feedUrl) throws ResolveError {
        try {
            return fromFeedUrl(feedUrl, Http.getString(feedUrl, 6 * 1024 * 1024));
        } catch (ResolveError e) {
            throw e;
        } catch (Exception e) {
            throw new ResolveError(Kind.NETWORK, "feed fetch failed");
        }
    }

    private static Resolved fromFeedUrl(String feedUrl, String body) throws ResolveError {
        try {
            FeedParser.Feed f = FeedParser.parse(body);
            Resolved r = new Resolved();
            r.feedUrl = feedUrl;
            r.feed = f;
            return r;
        } catch (Exception e) {
            throw new ResolveError(Kind.NO_FEED, "feed unreadable");
        }
    }

    private static String findFeedLink(String html, String base) {
        Matcher tags = LINK_TAG.matcher(html);
        while (tags.find()) {
            String tag = tags.group();
            Matcher type = TYPE.matcher(tag);
            if (!type.find()) {
                continue;
            }
            Matcher href = HREF.matcher(tag);
            if (href.find()) {
                return absolute(base, href.group(1));
            }
        }
        // Last resort: an anchor that names a feed.
        Matcher a = Pattern.compile("<a\\b[^>]*href\\s*=\\s*[\"']([^\"']*(feed|rss)[^\"']*)[\"']", Pattern.CASE_INSENSITIVE).matcher(html);
        if (a.find()) {
            return absolute(base, a.group(1));
        }
        return null;
    }

    private static List<String> guesses(String base) {
        List<String> out = new ArrayList<>();
        String root = base;
        int schemeEnd = base.indexOf("://");
        if (schemeEnd > 0) {
            int pathStart = base.indexOf('/', schemeEnd + 3);
            if (pathStart > 0) {
                root = base.substring(0, pathStart);
            }
        }
        for (String p : new String[]{"/feed", "/rss", "/feed.xml", "/rss.xml", "/podcast.xml", "/index.xml", "/atom.xml", "/feed/podcast"}) {
            out.add(root + p);
        }
        return out;
    }

    private static String absolute(String base, String href) {
        try {
            return new URI(base).resolve(href).toString();
        } catch (Exception e) {
            return href;
        }
    }
}
