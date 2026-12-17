package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class LimitsTest {

    @Test
    public void unlimitedHasNoValue() {
        assertNull(Limits.ytdlpValue(0));
        assertEquals("بلا حدود", Limits.label(0));
    }

    @Test
    public void megabytesUseM() {
        assertEquals("1M", Limits.ytdlpValue(1024));
        assertEquals("10M", Limits.ytdlpValue(10240));
        assertEquals("1 م.ب/ث", Limits.label(1024));
    }

    @Test
    public void kilobytesKeepK() {
        assertEquals("512K", Limits.ytdlpValue(512));
    }
}
