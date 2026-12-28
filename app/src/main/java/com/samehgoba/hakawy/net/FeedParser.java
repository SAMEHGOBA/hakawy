package com.samehgoba.hakawy.net;

import android.text.Html;

import com.samehgoba.hakawy.data.Episode;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.InputStream;
import java.io.StringReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Reads RSS 2.0 podcast feeds (with the iTunes namespace) and plain Atom feeds. */
public final class FeedParser {

    public static class Feed {
        public String title;
        public String author;
        public String image;
        public String description;
        public String link;
        public final List<Episode> episodes = new ArrayList<>();
    }

    private FeedParser() {
    }

    public static Feed parse(String xml) throws Exception {
        XmlPullParserFactory f = XmlPullParserFactory.newInstance();
        f.setNamespaceAware(false);
        XmlPullParser p = f.newPullParser();
        p.setInput(new StringReader(xml));

        Feed feed = new Feed();
        Episode cur = null;
        boolean inImage = false;
        String tag = null;

        int ev = p.getEventType();
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                tag = p.getName() == null ? "" : p.getName();
                if (tag.equals("item") || tag.equals("entry")) {
                    cur = new Episode();
                } else if (cur == null && tag.equals("image")) {
                    inImage = true;
                } else if (cur == null && tag.equals("itunes:image")) {
                    String href = attr(p, "href");
                    if (href != null) {
                        feed.image = href;
                    }
                } else if (cur != null && tag.equals("enclosure")) {
                    String u = attr(p, "url");
                    if (u != null) {
                        cur.audioUrl = u;
                        String len = attr(p, "length");
                        if (len != null) {
                            try {
                                cur.sizeBytes = Long.parseLong(len.trim());
                            } catch (Exception ignored) {
                            }
                        }
                    }
                } else if (cur != null && tag.equals("link")) {
                    String rel = attr(p, "rel");
                    String href = attr(p, "href");
                    if (href != null && (rel == null || rel.equals("enclosure"))) {
                        if (cur.audioUrl == null || "enclosure".equals(rel)) {
                            cur.audioUrl = href;
                        }
                    }
                }
            } else if (ev == XmlPullParser.TEXT || ev == 5 /* CDSECT */) {
                String text = p.getText();
                String t = text == null ? "" : text.trim();
                if (!t.isEmpty() && tag != null) {
                    if (cur == null) {
                        if (tag.equals("title") && feed.title == null) {
                            feed.title = strip(t);
                        } else if ((tag.equals("itunes:author") || tag.equals("managingEditor") || tag.equals("author"))
                                && feed.author == null) {
                            feed.author = strip(t);
                        } else if ((tag.equals("description") || tag.equals("itunes:summary") || tag.equals("itunes:subtitle") || tag.equals("subtitle"))
                                && feed.description == null) {
                            feed.description = strip(t);
                        } else if (tag.equals("link") && feed.link == null) {
                            feed.link = t;
                        } else if (inImage && tag.equals("url")) {
                            feed.image = t;
                        }
                    } else {
                        if (tag.equals("title") && cur.title == null) {
                            cur.title = strip(t);
                        } else if ((tag.equals("description") || tag.equals("itunes:summary") || tag.equals("content:encoded") || tag.equals("summary") || tag.equals("content"))
                                && cur.description == null) {
                            cur.description = strip(t);
                        } else if ((tag.equals("guid") || tag.equals("id")) && cur.guid == null) {
                            cur.guid = t;
                        } else if (tag.equals("pubDate") || tag.equals("published") || tag.equals("updated")) {
                            if (cur.pubDate == 0) {
                                cur.pubDate = parseDate(t);
                            }
                        } else if (tag.equals("itunes:duration") && cur.durationMs == 0) {
                            cur.durationMs = parseDuration(t);
                        }
                    }
                }
            } else if (ev == XmlPullParser.END_TAG) {
                String n = p.getName() == null ? "" : p.getName();
                if (n.equals("item") || n.equals("entry")) {
                    if (cur != null) {
                        if (cur.title == null || cur.title.isEmpty()) {
                            cur.title = "(بدون عنوان)";
                        }
                        feed.episodes.add(cur);
                        cur = null;
                    }
                } else if (n.equals("image")) {
                    inImage = false;
                }
                tag = null;
            }
            ev = p.next();
        }
        if (feed.title == null || feed.title.isEmpty()) {
            feed.title = "(بودكاست بدون اسم)";
        }
        return feed;
    }

    private static String attr(XmlPullParser p, String name) {
        for (int i = 0; i < p.getAttributeCount(); i++) {
            if (name.equals(p.getAttributeName(i))) {
                return p.getAttributeValue(i);
            }
        }
        return null;
    }

    private static String strip(String s) {
        if (s == null) {
            return null;
        }
        String plain = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString();
        return plain.replace('\u00a0', ' ').trim();
    }

    private static final String[] DATE_PATTERNS = {
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, d MMM yyyy HH:mm:ss Z",
            "dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm Z",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd"
    };

    static long parseDate(String s) {
        if (s == null) {
            return 0;
        }
        String v = s.trim().replaceAll("\\s+", " ");
        for (String pat : DATE_PATTERNS) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(pat, Locale.ENGLISH);
                f.setLenient(true);
                Date d = f.parse(v);
                if (d != null) {
                    return d.getTime();
                }
            } catch (Exception ignored) {
            }
        }
        return 0;
    }

    static long parseDuration(String s) {
        if (s == null) {
            return 0;
        }
        String v = s.trim();
        try {
            if (v.contains(":")) {
                String[] parts = v.split(":");
                long sec = 0;
                for (String part : parts) {
                    sec = sec * 60 + Long.parseLong(part.trim());
                }
                return sec * 1000;
            }
            return (long) (Double.parseDouble(v) * 1000);
        } catch (Exception e) {
            return 0;
        }
    }
}
