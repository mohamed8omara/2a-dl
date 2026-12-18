package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

/** Playlist links are recognised, and the flat engine output becomes one item per video. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PlaylistsTest {

    @Test
    public void recognisesPlaylistLinks() {
        assertTrue(Playlists.isPlaylist("https://www.youtube.com/playlist?list=PL123"));
        assertTrue(Playlists.isPlaylist("https://www.youtube.com/watch?v=abc&list=PL123"));
        assertTrue(Playlists.isPlaylist("https://soundcloud.com/artist/sets/album"));
        assertFalse(Playlists.isPlaylist("https://www.youtube.com/watch?v=abc"));
        assertFalse(Playlists.isPlaylist("https://example.com/file.mp4"));
        assertFalse(Playlists.isPlaylist(null));
    }

    @Test
    public void parsesFlatPlaylistJson() throws Exception {
        String json = "{\"title\":\"List\",\"entries\":["
                + "{\"id\":\"a1\",\"title\":\"First\",\"url\":\"https://www.youtube.com/watch?v=a1\"},"
                + "{\"id\":\"b2\",\"title\":\"Second\"},"
                + "{\"id\":\"\",\"title\":\"No link\"}"
                + "]}";
        List<QueueItem> items = Engine.parsePlaylist(json);
        assertEquals(2, items.size());
        assertEquals("https://www.youtube.com/watch?v=a1", items.get(0).url);
        assertEquals("First", items.get(0).title);
        assertEquals("https://www.youtube.com/watch?v=b2", items.get(1).url);
        assertEquals("Second", items.get(1).title);
        assertEquals(FormatSelector.KIND_VIDEO, items.get(0).kind);
    }

    @Test
    public void toleratesEmptyOrOddOutput() throws Exception {
        assertTrue(Engine.parsePlaylist("").isEmpty());
        assertTrue(Engine.parsePlaylist("{\"title\":\"x\"}").isEmpty());
    }
}
