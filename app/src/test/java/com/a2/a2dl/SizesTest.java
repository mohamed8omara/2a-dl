package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Map;

/** Sizes per quality, and the best quality that fits a size cap. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SizesTest {

    private JSONArray videoFormats() throws Exception {
        return new JSONArray("["
                + "{\"height\":1080,\"vcodec\":\"avc1\",\"acodec\":\"none\",\"filesize\":90000000},"
                + "{\"height\":720,\"vcodec\":\"avc1\",\"acodec\":\"none\",\"filesize\":40000000},"
                + "{\"height\":480,\"vcodec\":\"avc1\",\"acodec\":\"none\",\"filesize_approx\":12000000},"
                + "{\"height\":720,\"vcodec\":\"vp9\",\"acodec\":\"none\",\"filesize\":35000000},"
                + "{\"vcodec\":\"none\",\"acodec\":\"mp4a\",\"abr\":128,\"filesize\":4000000}"
                + "]");
    }

    @Test
    public void keepsTheSmallestSizePerQuality() throws Exception {
        Map<String, Long> sizes = Sizes.byQuality(videoFormats(), false);
        assertEquals(Long.valueOf(35000000L), sizes.get("720"));
        assertEquals(Long.valueOf(90000000L), sizes.get("1080"));
        assertEquals(Long.valueOf(12000000L), sizes.get("480"));
        assertNull(sizes.get("128"));
    }

    @Test
    public void audioUsesBitrateKeys() throws Exception {
        Map<String, Long> sizes = Sizes.byQuality(videoFormats(), true);
        assertEquals(Long.valueOf(4000000L), sizes.get("128"));
        assertNull(sizes.get("720"));
    }

    @Test
    public void picksTheBestQualityUnderTheCap() throws Exception {
        Map<String, Long> sizes = Sizes.byQuality(videoFormats(), false);
        assertEquals("720", Sizes.bestUnder(sizes, 50L * 1024 * 1024));
        assertEquals("1080", Sizes.bestUnder(sizes, 200L * 1024 * 1024));
        assertEquals("480", Sizes.bestUnder(sizes, 20L * 1024 * 1024));
        assertNull(Sizes.bestUnder(sizes, 1024));
        assertNull(Sizes.bestUnder(sizes, 0));
    }
}
