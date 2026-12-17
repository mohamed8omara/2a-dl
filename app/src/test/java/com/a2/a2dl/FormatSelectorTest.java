package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class FormatSelectorTest {

    @Test
    public void everyStandardHeightIsOffered() {
        List<String> heights = Arrays.asList(FormatSelector.VIDEO_HEIGHTS);
        for (String height : new String[]{"144", "240", "360", "480", "720", "1080"}) {
            assertTrue("missing " + height + "p", heights.contains(height));
        }
        assertTrue(heights.contains("best"));
    }

    @Test
    public void lowHeightUsesAnAtMostFilter() {
        assertEquals("[height<=144]", FormatSelector.videoHeightFilter("144"));
        assertEquals("[height<=360]", FormatSelector.videoHeightFilter("360"));
        assertEquals("", FormatSelector.videoHeightFilter("best"));
    }

    @Test
    public void videoFormatKeepsAudioAndFallbacks() {
        String format = FormatSelector.videoFormat("240", "auto", "auto");
        assertTrue(format.contains("bv*[height<=240]+ba"));
        assertTrue("must still fall back to a single file", format.endsWith("/b"));
    }

    @Test
    public void audioFormatUntouched() {
        assertEquals("ba[ext=m4a]/ba/b", FormatSelector.audioFormat("m4a"));
    }
}
