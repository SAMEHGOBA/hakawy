package com.samehgoba.hakawy.data;

import android.os.Handler;
import android.os.Looper;

import com.samehgoba.hakawy.App;
import com.samehgoba.hakawy.net.FeedParser;
import com.samehgoba.hakawy.net.FeedResolver;
import com.samehgoba.hakawy.net.Http;
import com.samehgoba.hakawy.net.ITunesClient;
import com.samehgoba.hakawy.net.YouTube;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Repo {

    public interface Cb<T> {
        void ok(T value);

        void fail(Exception e);
    }

    private static Repo instance;

    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final Handler main = new Handler(Looper.getMainLooper());

    public static synchronized Repo get() {
        if (instance == null) {
            instance = new Repo();
        }
        return instance;
    }

    private Db db() {
        return App.get().db();
    }

    public <T> void bg(final Callable<T> work, final Cb<T> cb) {
        pool.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final T v = work.call();
                    if (cb != null) {
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                cb.ok(v);
                            }
                        });
                    }
                } catch (final Exception e) {
                    if (cb != null) {
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                cb.fail(e);
                            }
                        });
                    }
                }
            }
        });
    }

    public void search(final String term, Cb<List<ITunesClient.Result>> cb) {
        bg(new Callable<List<ITunesClient.Result>>() {
            @Override
            public List<ITunesClient.Result> call() throws Exception {
                try {
                    List<ITunesClient.Result> r = ITunesClient.search(term);
                    if (r.isEmpty()) {
                        r = ITunesClient.searchWorldwide(term);
                    }
                    return r;
                } catch (Exception e) {
                    return ITunesClient.searchWorldwide(term);
                }
            }
        }, cb);
    }

    /** Resolves a link and subscribes, storing the show and its episodes. */
    public void subscribe(final String link, Cb<Show> cb) {
        bg(new Callable<Show>() {
            @Override
            public Show call() throws Exception {
                FeedResolver.Resolved res = FeedResolver.resolve(link);
                return store(res.feedUrl, res.feed);
            }
        }, cb);
    }

    public void subscribeFeed(final String feedUrl, Cb<Show> cb) {
        bg(new Callable<Show>() {
            @Override
            public Show call() throws Exception {
                String body = Http.getString(feedUrl, 8 * 1024 * 1024);
                FeedParser.Feed f = FeedParser.parse(body);
                return store(feedUrl, f);
            }
        }, cb);
    }

    private Show store(String feedUrl, FeedParser.Feed f) {
        Show existing = db().showByFeed(feedUrl);
        Show s = new Show();
        s.feedUrl = feedUrl;
        s.title = f.title;
        s.author = f.author;
        s.image = f.image;
        s.description = f.description;
        s.link = f.link;
        s.lastFetch = System.currentTimeMillis();
        long id = db().upsertShow(s);
        if (!f.episodes.isEmpty()) {
            db().upsertEpisodes(id, f.episodes);
        }
        Show stored = db().show(id);
        stored.unplayed = db().unplayedCount(id);
        stored.episodeCount = db().episodeCount(id);
        if (existing != null) {
            stored.alreadyThere = true;
        }
        return stored;
    }

    /** A YouTube link is saved as a row in the library; tapping it hands off to the YouTube app. */
    public void saveYoutubeLink(final String url, Cb<Link> cb) {
        bg(new Callable<Link>() {
            @Override
            public Link call() {
                YouTube.Info info = YouTube.info(url);
                Link l = new Link();
                l.url = url;
                l.title = info.title;
                l.thumb = info.thumb;
                l.kind = "youtube";
                Link existing = db().linkByUrl(url);
                if (existing != null) {
                    existing.alreadyThere = true;
                    return existing;
                }
                l.id = db().addLink(l);
                return l;
            }
        }, cb);
    }

    public void refreshShow(final long showId, Cb<Integer> cb) {
        bg(new Callable<Integer>() {
            @Override
            public Integer call() throws Exception {
                Show s = db().show(showId);
                if (s == null) {
                    return 0;
                }
                String body = Http.getString(s.feedUrl, 8 * 1024 * 1024);
                FeedParser.Feed f = FeedParser.parse(body);
                int added = db().upsertEpisodes(showId, f.episodes);
                Show upd = new Show();
                upd.feedUrl = s.feedUrl;
                upd.title = f.title != null ? f.title : s.title;
                upd.author = f.author != null ? f.author : s.author;
                upd.image = f.image != null ? f.image : s.image;
                upd.description = f.description != null ? f.description : s.description;
                upd.link = f.link != null ? f.link : s.link;
                upd.lastFetch = System.currentTimeMillis();
                db().upsertShow(upd);
                return added;
            }
        }, cb);
    }

    public void refreshAll(Cb<Integer> cb) {
        bg(new Callable<Integer>() {
            @Override
            public Integer call() {
                int added = 0;
                for (Show s : db().shows()) {
                    try {
                        String body = Http.getString(s.feedUrl, 8 * 1024 * 1024);
                        FeedParser.Feed f = FeedParser.parse(body);
                        added += db().upsertEpisodes(s.id, f.episodes);
                        db().touchShow(s.id, System.currentTimeMillis());
                    } catch (Exception ignored) {
                        // One dead feed does not stop the rest of the library.
                    }
                }
                return added;
            }
        }, cb);
    }

    public void unsubscribe(final long showId, final Runnable done) {
        bg(new Callable<Void>() {
            @Override
            public Void call() {
                db().deleteShow(showId);
                return null;
            }
        }, new Cb<Void>() {
            @Override
            public void ok(Void value) {
                if (done != null) {
                    done.run();
                }
            }

            @Override
            public void fail(Exception e) {
                if (done != null) {
                    done.run();
                }
            }
        });
    }

    public List<Show> shows() {
        return db().shows();
    }

    public List<Episode> queueEpisodes() {
        return db().queue();
    }

    public static List<Episode> emptyEpisodes() {
        return new ArrayList<>();
    }
}
