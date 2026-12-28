package com.samehgoba.hakawy;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import com.samehgoba.hakawy.data.Episode;
import com.samehgoba.hakawy.data.Show;
import com.samehgoba.hakawy.ui.MainActivity;
import com.samehgoba.hakawy.ui.ShowActivity;
import com.samehgoba.hakawy.ui.PlayerActivity;
import com.samehgoba.hakawy.playback.PlaybackService;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ShellTest {

    @Before
    public void setUp() {
        com.samehgoba.hakawy.playback.PlayerCtl.setTestMode(true);
    }

    @Test
    public void mainActivityOpensOnTheLibrary() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertNotNull(a.findViewById(R.id.bottom_nav));
        assertNotNull(a.findViewById(R.id.container));
        assertNotNull(a.findViewById(R.id.fab_add));
        assertNotNull(a.findViewById(R.id.empty));
    }

    @Test
    public void everyTabInflates() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.showTab(R.id.tab_search);
        a.showTab(R.id.tab_queue);
        a.showTab(R.id.tab_settings);
        a.showTab(R.id.tab_library);
        assertNotNull(a.findViewById(R.id.bottom_nav));
    }

    @Test
    public void playbackServiceBuildsASession() {
        PlaybackService svc = Robolectric.buildService(PlaybackService.class).create().get();
        assertNotNull(svc);
        svc.onDestroy();
    }

    @Test
    public void playerScreenInflates() {
        // Inflated directly: binding the media controller needs a real service connection,
        // which Robolectric's shadow does not provide. The layout is what this checks.
        android.content.Context themed = new android.view.ContextThemeWrapper(
                ApplicationProvider.getApplicationContext(), R.style.Theme_Hakawy);
        android.view.View v = android.view.LayoutInflater.from(themed)
                .inflate(R.layout.activity_player, null);
        assertNotNull(v.findViewById(R.id.player_seek));
        assertNotNull(v.findViewById(R.id.player_speed));
        assertNotNull(v.findViewById(R.id.player_sleep));
        assertNotNull(v.findViewById(R.id.player_play));
        assertNotNull(v.findViewById(R.id.player_image));
    }

    @Test
    public void downloadedEpisodePlaysFromTheFileNotTheUrl() {
        Episode e = new Episode();
        e.audioUrl = "https://example.com/stream.mp3";
        e.localPath = "/storage/emulated/0/Android/data/com.samehgoba.hakawy/files/downloads/x.mp3";
        assertEquals(e.localPath, com.samehgoba.hakawy.playback.PlayerCtl.uriFor(e));

        Episode streamed = new Episode();
        streamed.audioUrl = "https://example.com/stream.mp3";
        assertEquals(streamed.audioUrl, com.samehgoba.hakawy.playback.PlayerCtl.uriFor(streamed));
    }

    @Test
    public void settingsScreenShowsBothDownloadDestinations() {
        android.content.Context themed = new android.view.ContextThemeWrapper(
                ApplicationProvider.getApplicationContext(), R.style.Theme_Hakawy);
        android.view.View v = android.view.LayoutInflater.from(themed)
                .inflate(R.layout.fragment_settings, null);
        assertNotNull(v.findViewById(R.id.dl_app));
        assertNotNull(v.findViewById(R.id.dl_folder));
        assertNotNull(v.findViewById(R.id.dl_pick));
        assertNotNull(v.findViewById(R.id.dl_wifi));
    }

    @Test
    public void updaterReadsTheReleaseBodyItIsGiven() {
        String body = "versionCode: 10007\nSHA-256: "
                + "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
                + "\n\nإصلاحات صغيرة.";
        assertEquals(10007, com.samehgoba.hakawy.update.Updater.readVersionCode(body));
        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                com.samehgoba.hakawy.update.Updater.readSha256(body));
        // Uppercase hex is accepted; the parsed value is normalised to lowercase.
        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                com.samehgoba.hakawy.update.Updater.readSha256(
                        "SHA-256: 0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF"));
        // A body with no hash line must read as null so the updater refuses.
        assertEquals(null, com.samehgoba.hakawy.update.Updater.readSha256("versionCode: 3"));
    }

    @Test
    public void importRefusesWhatItCannotUnderstandAndChangesNothing() {
        com.samehgoba.hakawy.util.Prefs.setTheme(com.samehgoba.hakawy.util.Prefs.THEME_DARK);
        try {
            com.samehgoba.hakawy.data.Backup.apply("{ not json");
            fail("truncated file must be refused");
        } catch (com.samehgoba.hakawy.data.Backup.ImportError expected) {
        }
        try {
            com.samehgoba.hakawy.data.Backup.apply("{\"settings\":{\"something_else\":1}}");
            fail("a file with no allow-listed key must be refused");
        } catch (com.samehgoba.hakawy.data.Backup.ImportError expected) {
        }
        assertEquals(com.samehgoba.hakawy.util.Prefs.THEME_DARK, com.samehgoba.hakawy.util.Prefs.theme());
    }

    @Test
    public void importAppliesAllowListedKeysAndCountsTheRest() throws Exception {
        com.samehgoba.hakawy.util.Prefs.setTheme(com.samehgoba.hakawy.util.Prefs.THEME_DARK);
        String json = "{\"app\":\"hakawy\",\"settings\":{\"theme\":2,\"wifi_only\":false,\"unknown_key\":7}}";
        com.samehgoba.hakawy.data.Backup.ImportResult r = com.samehgoba.hakawy.data.Backup.apply(json);
        assertEquals(2, r.applied);
        assertEquals(1, r.unknown);
        assertEquals(com.samehgoba.hakawy.util.Prefs.THEME_LIGHT, com.samehgoba.hakawy.util.Prefs.theme());
        assertEquals(false, com.samehgoba.hakawy.util.Prefs.wifiOnly());
    }

    @Test
    public void showActivityRendersEpisodes() {
        Show s = new Show();
        s.feedUrl = "https://example.com/feed.xml";
        s.title = "بودكاست تجريبي";
        s.author = "حد";
        s.image = "https://example.com/a.jpg";
        s.description = "وصف";
        s.lastFetch = System.currentTimeMillis();
        long id = App.get().db().upsertShow(s);
        List<Episode> eps = new ArrayList<>();
        Episode e = new Episode();
        e.guid = "g1";
        e.title = "حلقة أولى";
        e.audioUrl = "https://example.com/a.mp3";
        e.pubDate = System.currentTimeMillis();
        e.durationMs = 1800000;
        eps.add(e);
        App.get().db().upsertEpisodes(id, eps);
        assertTrue(App.get().db().episodes(id, null).size() == 1);

        android.content.Intent i = ShowActivity.intent(ApplicationProvider.getApplicationContext(), id);
        ShowActivity a = Robolectric.buildActivity(ShowActivity.class, i).setup().get();
        TextView title = a.findViewById(R.id.show_title);
        assertTrue(title.getText().toString().contains("بودكاست تجريبي"));
        assertNotNull(a.findViewById(R.id.episode_list));
    }
}
