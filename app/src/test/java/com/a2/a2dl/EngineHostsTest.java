package com.a2.a2dl;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Pages where sniffing cannot work are recognised before the media button gives up. */
public class EngineHostsTest {

    @Test
    public void recognisesEnginePages() {
        assertTrue(EngineHosts.isHandled("https://m.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertTrue(EngineHosts.isHandled("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertTrue(EngineHosts.isHandled("https://youtu.be/dQw4w9WgXcQ"));
        assertTrue(EngineHosts.isHandled("https://music.youtube.com/watch?v=x"));
        assertTrue(EngineHosts.isHandled("https://www.instagram.com/reel/abc/"));
        assertTrue(EngineHosts.isHandled("https://x.com/user/status/1"));
    }

    @Test
    public void leavesDirectPagesAlone() {
        assertFalse(EngineHosts.isHandled("https://cdn.example.com/clip.mp4"));
        assertFalse(EngineHosts.isHandled("https://example.com/page"));
        assertFalse(EngineHosts.isHandled(""));
        assertFalse(EngineHosts.isHandled(null));
        // A host that merely contains the name must not match.
        assertFalse(EngineHosts.isHandled("https://notyoutube.com/watch?v=1"));
    }
}
