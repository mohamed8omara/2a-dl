package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 33, 35})
public class CookiesTest {

    private Context context() {
        return ApplicationProvider.getApplicationContext();
    }

    private void write(String body) throws Exception {
        File file = Cookies.file(context());
        FileOutputStream out = new FileOutputStream(file, false);
        try {
            out.write(body.getBytes("UTF-8"));
        } finally {
            out.close();
        }
    }

    private String read() throws Exception {
        java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(new java.io.FileInputStream(Cookies.file(context())), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) sb.append(line).append('\n');
        reader.close();
        return sb.toString();
    }

    @Test
    public void siteOfStripsSubdomains() {
        assertEquals("youtube.com", Cookies.siteOf("https://m.youtube.com/watch?v=1"));
        assertEquals("youtube.com", Cookies.siteOf("https://www.youtube.com/"));
        assertEquals("facebook.com", Cookies.siteOf("https://web.facebook.com/reel/2"));
        assertEquals("bbc.co.uk", Cookies.siteOf("https://www.bbc.co.uk/news"));
        assertEquals("example.com", Cookies.siteOf("https://example.com"));
    }

    @Test
    public void originKeepsSchemeAndHost() {
        assertEquals("https://www.instagram.com/",
                Cookies.originOf("https://www.instagram.com/reel/abc?x=1"));
    }

    @Test
    public void mergeKeepsOtherSitesAndHttpOnlyLines() throws Exception {
        write("# Netscape HTTP Cookie File\n"
                + "#HttpOnly_.tiktok.com\tTRUE\t/\tTRUE\t1999999999\tsid\tabc\n"
                + ".youtube.com\tTRUE\t/\tTRUE\t1999999999\told\t1\n");
        boolean saved = Cookies.mergeFromHeader(context(),
                "https://m.youtube.com/watch?v=1", "new=2; VISITOR=xyz");
        assertTrue(saved);

        String file = read();
        assertTrue("HttpOnly line for another site must survive", file.contains("#HttpOnly_.tiktok.com"));
        assertFalse("old cookies of the same site are replaced", file.contains("\told\t1"));
        assertTrue(file.contains("\tnew\t2"));
        assertTrue(file.contains("\tVISITOR\txyz"));
    }

    @Test
    public void hasSiteOnlyForStoredSites() throws Exception {
        write("# Netscape HTTP Cookie File\n.youtube.com\tTRUE\t/\tTRUE\t1999999999\tsid\tabc\n");
        assertTrue(Cookies.hasSite(context(), "https://m.youtube.com/watch?v=1"));
        assertFalse(Cookies.hasSite(context(), "https://www.facebook.com/reel/2"));
    }

    @Test
    public void emptyHeaderIsNotSaved() throws Exception {
        write("# Netscape HTTP Cookie File\n");
        assertFalse(Cookies.mergeFromHeader(context(), "https://example.com/x", (String) null));
        assertFalse(Cookies.mergeFromHeader(context(), "https://example.com/x", "  "));
    }
}
