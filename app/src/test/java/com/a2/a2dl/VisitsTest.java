package com.a2.a2dl;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Recent visits: duplicates collapse, the newest stays on top, and the time reads in Arabic. */
public class VisitsTest {

    private BrowserStore.Entry entry(String title, String url, long at) throws Exception {
        java.lang.reflect.Constructor<BrowserStore.Entry> c =
                BrowserStore.Entry.class.getDeclaredConstructor(String.class, String.class, long.class);
        c.setAccessible(true);
        return c.newInstance(title, url, at);
    }

    @Test
    public void collapsesRepeatsKeepingTheNewest() throws Exception {
        List<BrowserStore.Entry> in = new ArrayList<>();
        in.add(entry("Google", "https://google.com/search?q=x", 300L));
        in.add(entry("YouTube", "https://youtube.com", 200L));
        in.add(entry("Google", "https://google.com/search?q=x", 100L));
        List<Visits.Row> rows = Visits.collapse(in);
        assertEquals(2, rows.size());
        assertEquals("https://google.com/search?q=x", rows.get(0).url);
        assertEquals(2, rows.get(0).count);
        assertEquals(300L, rows.get(0).at);
        assertEquals(1, rows.get(1).count);
    }

    @Test
    public void hostStripsTheWww() throws Exception {
        List<BrowserStore.Entry> in = new ArrayList<>();
        in.add(entry("YouTube", "https://www.youtube.com/watch?v=1", 1L));
        assertEquals("youtube.com", Visits.collapse(in).get(0).host());
    }

    @Test
    public void timeReadsInArabic() {
        long now = 1000000000L;
        assertEquals("دلوقتي", Visits.ago(now - 30000L, now));
        assertEquals("منذ ٥ دقيقة", Visits.ago(now - 5 * 60000L, now));
        assertEquals("منذ ٣ ساعة", Visits.ago(now - 3 * 3600000L, now));
        assertEquals("منذ يوم", Visits.ago(now - 30 * 3600000L, now));
    }

    @Test
    public void countsReadAsWords() {
        assertEquals("", Visits.visits(1));
        assertEquals("٤ زيارات", Visits.visits(4));
    }
}
