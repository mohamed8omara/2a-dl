package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ErrorTranslatorTest {

    @Test
    public void facebookCookiesError() {
        String raw = "ERROR: [facebook] Cannot download this video, use --cookies for the "
                + "authentication. See https://github.com/yt-dlp/yt-dlp/wiki/FAQ#how-do-i-pass-cookies-to-yt-dlp";
        String text = ErrorTranslator.format(raw);
        assertTrue(text.contains("تسجيل دخول"));
        assertTrue(text.contains("cookies.txt"));
    }

    @Test
    public void botCheck() {
        String raw = "ERROR: [youtube] Sign in to confirm you're not a bot. Use --cookies-from-browser or --cookies";
        assertTrue(ErrorTranslator.format(raw).contains("بوت"));
    }

    @Test
    public void unsupportedUrl() {
        assertTrue(ErrorTranslator.format("ERROR: Unsupported URL: https://example.com/x").contains("مش مدعوم"));
    }

    @Test
    public void formatNotAvailable() {
        assertTrue(ErrorTranslator.format("ERROR: Requested format is not available").contains("الجودة"));
    }

    @Test
    public void unknownFallsBackToAdvice() {
        String text = ErrorTranslator.format("ERROR: something nobody has seen before");
        assertTrue(text.contains("تحديث المحرك"));
    }

    @Test
    public void messageHasTwoLines() {
        String text = ErrorTranslator.format("ERROR: Unsupported URL");
        assertEquals(2, text.split("\n").length);
    }
}
