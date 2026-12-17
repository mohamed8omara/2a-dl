package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 33, 35})
public class DetailScreenTest {

    private Context context() {
        return ApplicationProvider.getApplicationContext();
    }

    private long insert(String url) {
        QueueDb db = new QueueDb(context());
        QueueItem item = new QueueItem();
        item.url = url;
        item.title = "test";
        item.kind = FormatSelector.KIND_VIDEO;
        item.quality = "720";
        item.status = QueueItem.STATUS_QUEUED;
        item.createdAt = System.currentTimeMillis();
        return db.insert(item);
    }

    @Test
    public void detailScreenOpens() {
        long id = insert("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        Intent intent = new Intent(context(), ItemDetailActivity.class)
                .putExtra(ItemDetailActivity.EXTRA_ID, id);
        ActivityController<ItemDetailActivity> controller =
                Robolectric.buildActivity(ItemDetailActivity.class, intent).setup();
        assertNotNull(controller.get());
    }

    @Test
    public void scheduleIsStoredAndCleared() {
        long id = insert("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        QueueDb db = new QueueDb(context());
        long when = System.currentTimeMillis() + 3600_000L;
        db.setScheduledAt(id, when);

        QueueItem saved = db.get(id);
        assertEquals(when, saved.scheduledAt);
        assertTrue(saved.isWaitingForSchedule());
        assertEquals(when, db.nextScheduledAt(System.currentTimeMillis()));
        // Not due yet, so the queue must not pick it up.
        assertEquals(null, db.nextDue(System.currentTimeMillis()));
        assertNotNull(db.nextDue(when + 1000L));

        db.setScheduledAt(id, 0L);
        assertEquals(0L, db.nextScheduledAt(System.currentTimeMillis()));
    }

    @Test
    public void mediaUrlIsStored() {
        long id = insert("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        QueueDb db = new QueueDb(context());
        db.setMediaUrl(id, "https://rr1---sn.googlevideo.com/videoplayback?x=1");
        assertEquals("https://rr1---sn.googlevideo.com/videoplayback?x=1", db.get(id).mediaUrl);
    }
}
