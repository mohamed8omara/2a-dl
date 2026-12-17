package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 33, 35})
public class BrowserTest {

    private Context context() {
        return ApplicationProvider.getApplicationContext();
    }

    @Test
    public void blocklistsLoadAndMatch() {
        Context context = context();
        Blocking.load(context);
        // A host every ad list carries, and one that must never be listed.
        assertNotNull("an ad host must be blocked", Blocking.kindOf(context, "doubleclick.net"));
        assertNull("a normal site must not be blocked", Blocking.kindOf(context, "wikipedia.org"));
    }

    @Test
    public void protectionCanBeTurnedOffPerSite() {
        Context context = context();
        String url = "https://www.youtube.com/watch?v=1";
        assertFalse(Blocking.isOffFor(context, url));
        Blocking.setOffFor(context, url, true);
        assertTrue(Blocking.isOffFor(context, url));
        assertFalse("another site stays protected", Blocking.isOffFor(context, "https://vimeo.com/1"));
        Blocking.setOffFor(context, url, false);
        assertFalse(Blocking.isOffFor(context, url));
    }

    @Test
    public void visitsAndBookmarksRoundTrip() {
        Context context = context();
        BrowserStore.visited(context, "Video", "https://example.com/a");
        BrowserStore.visited(context, "Other", "https://example.com/b");
        assertEquals(2, BrowserStore.history(context).size());
        assertEquals(2, BrowserStore.recent(context).size());
        // Visiting the same page again does not duplicate it.
        BrowserStore.visited(context, "Video", "https://example.com/a");
        assertEquals(2, BrowserStore.recent(context).size());

        assertFalse(BrowserStore.isBookmarked(context, "https://example.com/a"));
        BrowserStore.toggleBookmark(context, "Video", "https://example.com/a");
        assertTrue(BrowserStore.isBookmarked(context, "https://example.com/a"));
        BrowserStore.toggleBookmark(context, "Video", "https://example.com/a");
        assertFalse(BrowserStore.isBookmarked(context, "https://example.com/a"));

        BrowserStore.clearHistory(context);
        assertEquals(0, BrowserStore.history(context).size());
    }

    @Test
    public void shortcutsStayUnique() {
        Context context = context();
        BrowserStore.addShortcut(context, "A", "https://a.example");
        BrowserStore.addShortcut(context, "A again", "https://a.example");
        assertEquals(1, BrowserStore.shortcuts(context).size());
        BrowserStore.removeShortcut(context, "https://a.example");
        assertEquals(0, BrowserStore.shortcuts(context).size());
    }

    @Test
    public void typedAddressBecomesUrlOrSearch() {
        assertEquals("https://example.com", MainActivity.addressOf("example.com"));
        assertEquals("https://example.com/x", MainActivity.addressOf("https://example.com/x"));
        assertTrue(MainActivity.addressOf("كورة اليوم").startsWith("https://www.google.com/search"));
    }
}
