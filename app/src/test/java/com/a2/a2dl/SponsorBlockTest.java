package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

/** Reading YouTube links and the skipSegments answer. Robolectric supplies the real org.json. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SponsorBlockTest {

    @Test
    public void readsVideoIdsFromEveryLinkShape() {
        assertEquals("dQw4w9WgXcQ", SponsorBlock.videoIdOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertEquals("dQw4w9WgXcQ", SponsorBlock.videoIdOf("https://youtube.com/watch?v=dQw4w9WgXcQ&t=30"));
        assertEquals("dQw4w9WgXcQ", SponsorBlock.videoIdOf("https://youtu.be/dQw4w9WgXcQ"));
        assertEquals("dQw4w9WgXcQ", SponsorBlock.videoIdOf("https://youtu.be/dQw4w9WgXcQ?si=abc"));
        assertEquals("dQw4w9WgXcQ", SponsorBlock.videoIdOf("https://www.youtube.com/shorts/dQw4w9WgXcQ"));
        assertEquals("dQw4w9WgXcQ", SponsorBlock.videoIdOf("https://www.youtube.com/embed/dQw4w9WgXcQ"));
        assertEquals("dQw4w9WgXcQ", SponsorBlock.videoIdOf("https://m.youtube.com/live/dQw4w9WgXcQ"));
    }

    @Test
    public void ignoresLinksThatAreNotAVideo() {
        assertNull(SponsorBlock.videoIdOf("https://www.youtube.com/"));
        assertNull(SponsorBlock.videoIdOf("https://www.youtube.com/@channel"));
        assertNull(SponsorBlock.videoIdOf("https://vimeo.com/12345"));
        assertNull(SponsorBlock.videoIdOf("https://www.youtube.com/watch?v=short"));
        assertNull(SponsorBlock.videoIdOf(null));
        assertNull(SponsorBlock.videoIdOf(""));
    }

    @Test
    public void readsSegmentsInOrderAndSkipsEmptyOnes() {
        String body = "[{\"segment\":[10.5,20.0],\"category\":\"sponsor\",\"actionType\":\"skip\"},"
                + "{\"segment\":[2.0,5.0],\"category\":\"intro\",\"actionType\":\"skip\"},"
                + "{\"segment\":[30.0,30.0],\"category\":\"outro\"}]";
        List<SponsorBlock.Segment> segments = SponsorBlock.parse(body);
        assertEquals(2, segments.size());
        assertEquals(2.0, segments.get(0).start, 0.001);
        assertEquals("intro", segments.get(0).category);
        assertEquals(20.0, segments.get(1).end, 0.001);
    }

    @Test
    public void anEmptyAnswerIsAnEmptyList() {
        assertTrue(SponsorBlock.parse("[]").isEmpty());
        assertTrue(SponsorBlock.parse("").isEmpty());
        assertTrue(SponsorBlock.parse("not json").isEmpty());
    }

    @Test
    public void defaultCategoriesAreTheThreeHePicked() {
        assertEquals(Arrays.asList("sponsor", "selfpromo", "interaction"),
                Arrays.asList(SponsorBlock.DEFAULT_CATEGORIES));
    }
}
