package com.samehgoba.hakawy.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class Db extends SQLiteOpenHelper {

    private static final String NAME = "hakawy.db";
    private static final int VERSION = 2;

    public Db(Context c) {
        super(c.getApplicationContext(), NAME, null, VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE shows(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "feed_url TEXT NOT NULL UNIQUE," +
                "title TEXT, author TEXT, image TEXT, description TEXT, link TEXT," +
                "last_fetch INTEGER NOT NULL DEFAULT 0)");
        d.execSQL("CREATE TABLE episodes(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "show_id INTEGER NOT NULL," +
                "guid TEXT NOT NULL," +
                "title TEXT, description TEXT," +
                "pub_date INTEGER NOT NULL DEFAULT 0," +
                "audio_url TEXT, duration_ms INTEGER NOT NULL DEFAULT 0," +
                "played INTEGER NOT NULL DEFAULT 0," +
                "position_ms INTEGER NOT NULL DEFAULT 0," +
                "downloaded INTEGER NOT NULL DEFAULT 0," +
                "local_path TEXT, size_bytes INTEGER NOT NULL DEFAULT 0," +
                "UNIQUE(show_id, guid))");
        d.execSQL("CREATE INDEX idx_ep_show ON episodes(show_id, pub_date DESC)");
        d.execSQL("CREATE TABLE queue(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "episode_id INTEGER NOT NULL UNIQUE," +
                "position INTEGER NOT NULL DEFAULT 0)");
        d.execSQL("CREATE TABLE links(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "url TEXT NOT NULL UNIQUE," +
                "title TEXT, thumb TEXT, kind TEXT NOT NULL DEFAULT 'youtube'," +
                "added INTEGER NOT NULL DEFAULT 0)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase d, int oldVersion, int newVersion) {
        // Later stages add columns; never drop what he already has.
        if (oldVersion < 2) {
            try {
                d.execSQL("CREATE TABLE IF NOT EXISTS links(" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "url TEXT NOT NULL UNIQUE," +
                        "title TEXT, thumb TEXT, kind TEXT NOT NULL DEFAULT 'youtube'," +
                        "added INTEGER NOT NULL DEFAULT 0)");
            } catch (Exception ignored) { }
        }
        if (oldVersion < 3) {
            try { d.execSQL("ALTER TABLE shows ADD COLUMN category TEXT"); } catch (Exception ignored) { }
        }
    }

    // ---------- shows ----------

    public Show showByFeed(String feedUrl) {
        Cursor c = getReadableDatabase().query("shows", null, "feed_url=?", new String[]{feedUrl}, null, null, null, "1");
        try {
            return c.moveToFirst() ? readShow(c) : null;
        } finally {
            c.close();
        }
    }

    public Show show(long id) {
        Cursor c = getReadableDatabase().query("shows", null, "id=?", new String[]{String.valueOf(id)}, null, null, null, "1");
        try {
            return c.moveToFirst() ? readShow(c) : null;
        } finally {
            c.close();
        }
    }

    public List<Show> shows() {
        List<Show> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query("shows", null, null, null, null, null, "title COLLATE NOCASE ASC");
        try {
            while (c.moveToNext()) {
                Show s = readShow(c);
                s.unplayed = unplayedCount(s.id);
                s.episodeCount = episodeCount(s.id);
                out.add(s);
            }
        } finally {
            c.close();
        }
        return out;
    }

    public long upsertShow(Show s) {
        SQLiteDatabase d = getWritableDatabase();
        Show existing = showByFeed(s.feedUrl);
        ContentValues v = new ContentValues();
        v.put("feed_url", s.feedUrl);
        v.put("title", s.title);
        v.put("author", s.author);
        v.put("image", s.image);
        v.put("description", s.description);
        v.put("link", s.link);
        v.put("last_fetch", s.lastFetch);
        if (existing == null) {
            return d.insert("shows", null, v);
        }
        d.update("shows", v, "id=?", new String[]{String.valueOf(existing.id)});
        return existing.id;
    }

    public void touchShow(long id, long when) {
        ContentValues v = new ContentValues();
        v.put("last_fetch", when);
        getWritableDatabase().update("shows", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void deleteShow(long id) {
        SQLiteDatabase d = getWritableDatabase();
        d.delete("queue", "episode_id IN (SELECT id FROM episodes WHERE show_id=?)", new String[]{String.valueOf(id)});
        d.delete("episodes", "show_id=?", new String[]{String.valueOf(id)});
        d.delete("shows", "id=?", new String[]{String.valueOf(id)});
    }

    public int unplayedCount(long showId) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM episodes WHERE show_id=? AND played=0 AND audio_url IS NOT NULL", new String[]{String.valueOf(showId)});
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    public int episodeCount(long showId) {
        Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM episodes WHERE show_id=?", new String[]{String.valueOf(showId)});
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    private Show readShow(Cursor c) {
        Show s = new Show();
        s.id = c.getLong(c.getColumnIndexOrThrow("id"));
        s.feedUrl = c.getString(c.getColumnIndexOrThrow("feed_url"));
        s.title = c.getString(c.getColumnIndexOrThrow("title"));
        s.author = c.getString(c.getColumnIndexOrThrow("author"));
        s.image = c.getString(c.getColumnIndexOrThrow("image"));
        s.description = c.getString(c.getColumnIndexOrThrow("description"));
        s.link = c.getString(c.getColumnIndexOrThrow("link"));
        s.lastFetch = c.getLong(c.getColumnIndexOrThrow("last_fetch"));
        return s;
    }

    // ---------- episodes ----------

    /**
     * Inserts new episodes and refreshes titles/audio for known ones.
     * Played state and local downloads are never overwritten by a feed refresh.
     */
    public int upsertEpisodes(long showId, List<Episode> eps) {
        SQLiteDatabase d = getWritableDatabase();
        int added = 0;
        d.beginTransaction();
        try {
            for (Episode e : eps) {
                if (e.guid == null || e.guid.isEmpty()) {
                    e.guid = e.audioUrl != null ? e.audioUrl : String.valueOf(e.title);
                }
                Cursor c = d.query("episodes", new String[]{"id"}, "show_id=? AND guid=?",
                        new String[]{String.valueOf(showId), e.guid}, null, null, null, "1");
                boolean exists = c.moveToFirst();
                c.close();
                ContentValues v = new ContentValues();
                v.put("show_id", showId);
                v.put("guid", e.guid);
                v.put("title", e.title);
                v.put("description", e.description);
                v.put("pub_date", e.pubDate);
                v.put("audio_url", e.audioUrl);
                v.put("duration_ms", e.durationMs);
                if (exists) {
                    d.update("episodes", v, "show_id=? AND guid=?", new String[]{String.valueOf(showId), e.guid});
                } else {
                    d.insert("episodes", null, v);
                    added++;
                }
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return added;
    }

    public List<Episode> episodes(long showId, String query) {
        List<Episode> out = new ArrayList<>();
        String where = "e.show_id=?";
        List<String> args = new ArrayList<>();
        args.add(String.valueOf(showId));
        if (query != null && !query.trim().isEmpty()) {
            where += " AND (e.title LIKE ? OR e.description LIKE ?)";
            String like = "%" + query.trim() + "%";
            args.add(like);
            args.add(like);
        }
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT e.*, s.title AS show_title, s.image AS show_image FROM episodes e JOIN shows s ON s.id=e.show_id" +
                        " WHERE " + where + " ORDER BY e.pub_date DESC, e.id DESC", args.toArray(new String[0]));
        try {
            while (c.moveToNext()) {
                out.add(readEpisode(c));
            }
        } finally {
            c.close();
        }
        return out;
    }

    public Episode episode(long id) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT e.*, s.title AS show_title, s.image AS show_image FROM episodes e JOIN shows s ON s.id=e.show_id WHERE e.id=?",
                new String[]{String.valueOf(id)});
        try {
            return c.moveToFirst() ? readEpisode(c) : null;
        } finally {
            c.close();
        }
    }

    public void setPlayed(long id, boolean played) {
        ContentValues v = new ContentValues();
        v.put("played", played ? 1 : 0);
        if (played) {
            v.put("position_ms", 0);
        }
        getWritableDatabase().update("episodes", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setPosition(long id, long ms) {
        ContentValues v = new ContentValues();
        v.put("position_ms", ms);
        getWritableDatabase().update("episodes", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setDownload(long id, int state, String path, long size) {
        ContentValues v = new ContentValues();
        v.put("downloaded", state);
        v.put("local_path", path);
        v.put("size_bytes", size);
        getWritableDatabase().update("episodes", v, "id=?", new String[]{String.valueOf(id)});
    }

    public Episode continueListening() {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT e.*, s.title AS show_title, s.image AS show_image FROM episodes e JOIN shows s ON s.id=e.show_id" +
                        " WHERE e.position_ms > 15000 AND e.played=0 ORDER BY e.id DESC LIMIT 1", null);
        try {
            return c.moveToFirst() ? readEpisode(c) : null;
        } finally {
            c.close();
        }
    }

    public List<Episode> downloadedEpisodes() {
        List<Episode> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT e.*, s.title AS show_title, s.image AS show_image FROM episodes e JOIN shows s ON s.id=e.show_id" +
                        " WHERE e.downloaded=1 ORDER BY e.pub_date DESC", null);
        try {
            while (c.moveToNext()) {
                out.add(readEpisode(c));
            }
        } finally {
            c.close();
        }
        return out;
    }

    private Episode readEpisode(Cursor c) {
        Episode e = new Episode();
        e.id = c.getLong(c.getColumnIndexOrThrow("id"));
        e.showId = c.getLong(c.getColumnIndexOrThrow("show_id"));
        e.guid = c.getString(c.getColumnIndexOrThrow("guid"));
        e.title = c.getString(c.getColumnIndexOrThrow("title"));
        e.description = c.getString(c.getColumnIndexOrThrow("description"));
        e.pubDate = c.getLong(c.getColumnIndexOrThrow("pub_date"));
        e.audioUrl = c.getString(c.getColumnIndexOrThrow("audio_url"));
        e.durationMs = c.getLong(c.getColumnIndexOrThrow("duration_ms"));
        e.played = c.getInt(c.getColumnIndexOrThrow("played"));
        e.positionMs = c.getLong(c.getColumnIndexOrThrow("position_ms"));
        e.downloaded = c.getInt(c.getColumnIndexOrThrow("downloaded"));
        e.localPath = c.getString(c.getColumnIndexOrThrow("local_path"));
        e.sizeBytes = c.getLong(c.getColumnIndexOrThrow("size_bytes"));
        int st = c.getColumnIndex("show_title");
        if (st >= 0) {
            e.showTitle = c.getString(st);
        }
        int si = c.getColumnIndex("show_image");
        if (si >= 0) {
            e.showImage = c.getString(si);
        }
        return e;
    }

    // ---------- hand-off links (YouTube) ----------

    public List<Link> links() {
        List<Link> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query("links", null, null, null, null, null, "added DESC, id DESC");
        try {
            while (c.moveToNext()) {
                Link l = new Link();
                l.id = c.getLong(c.getColumnIndexOrThrow("id"));
                l.url = c.getString(c.getColumnIndexOrThrow("url"));
                l.title = c.getString(c.getColumnIndexOrThrow("title"));
                l.thumb = c.getString(c.getColumnIndexOrThrow("thumb"));
                l.kind = c.getString(c.getColumnIndexOrThrow("kind"));
                out.add(l);
            }
        } finally {
            c.close();
        }
        return out;
    }

    public Link linkByUrl(String url) {
        Cursor c = getReadableDatabase().query("links", null, "url=?", new String[]{url}, null, null, null, "1");
        try {
            if (!c.moveToFirst()) {
                return null;
            }
            Link l = new Link();
            l.id = c.getLong(c.getColumnIndexOrThrow("id"));
            l.url = c.getString(c.getColumnIndexOrThrow("url"));
            l.title = c.getString(c.getColumnIndexOrThrow("title"));
            l.thumb = c.getString(c.getColumnIndexOrThrow("thumb"));
            l.kind = c.getString(c.getColumnIndexOrThrow("kind"));
            return l;
        } finally {
            c.close();
        }
    }

    public long addLink(Link l) {
        ContentValues v = new ContentValues();
        v.put("url", l.url);
        v.put("title", l.title);
        v.put("thumb", l.thumb);
        v.put("kind", l.kind == null ? "youtube" : l.kind);
        v.put("added", System.currentTimeMillis());
        return getWritableDatabase().insertWithOnConflict("links", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public void deleteLink(long id) {
        getWritableDatabase().delete("links", "id=?", new String[]{String.valueOf(id)});
    }

    // ---------- queue ----------

    public List<Episode> queue() {
        List<Episode> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT e.*, s.title AS show_title, s.image AS show_image FROM queue q" +
                        " JOIN episodes e ON e.id=q.episode_id JOIN shows s ON s.id=e.show_id" +
                        " ORDER BY q.position ASC, q.id ASC", null);
        try {
            while (c.moveToNext()) {
                out.add(readEpisode(c));
            }
        } finally {
            c.close();
        }
        return out;
    }

    public boolean inQueue(long episodeId) {
        Cursor c = getReadableDatabase().rawQuery("SELECT 1 FROM queue WHERE episode_id=?", new String[]{String.valueOf(episodeId)});
        try {
            return c.moveToFirst();
        } finally {
            c.close();
        }
    }

    public void addToQueue(long episodeId) {
        Cursor c = getReadableDatabase().rawQuery("SELECT COALESCE(MAX(position),0)+1 FROM queue", null);
        int pos = 1;
        try {
            if (c.moveToFirst()) {
                pos = c.getInt(0);
            }
        } finally {
            c.close();
        }
        ContentValues v = new ContentValues();
        v.put("episode_id", episodeId);
        v.put("position", pos);
        getWritableDatabase().insertWithOnConflict("queue", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public void removeFromQueue(long episodeId) {
        getWritableDatabase().delete("queue", "episode_id=?", new String[]{String.valueOf(episodeId)});
    }

    public void clearQueue() {
        getWritableDatabase().delete("queue", null, null);
    }

    public int queueSize() {
        Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM queue", null);
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }
}
