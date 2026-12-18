package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

/** Named queues: a default one, per-queue counts, and nothing lost when a queue is deleted. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class QueuesTest {

    private QueueDb db() {
        return new QueueDb(ApplicationProvider.getApplicationContext());
    }

    private QueueItem item(QueueDb db, long queueId, String status) {
        QueueItem item = new QueueItem();
        item.url = "https://example.com/x" + System.nanoTime() + ".mp4";
        item.title = "x";
        item.status = status;
        item.queueId = queueId;
        item.createdAt = System.currentTimeMillis();
        db.insert(item);
        return item;
    }

    @Test
    public void startsWithOneMainQueue() {
        List<Queues> queues = db().queues();
        assertEquals(1, queues.size());
        assertEquals(1L, queues.get(0).id);
        assertTrue(queues.get(0).startsNow());
        assertEquals(1, queues.get(0).concurrency);
    }

    @Test
    public void countsArePerQueue() {
        QueueDb db = db();
        long second = db.createQueue("طابور الليل");
        item(db, 1, QueueItem.STATUS_QUEUED);
        item(db, second, QueueItem.STATUS_QUEUED);
        item(db, second, QueueItem.STATUS_ACTIVE);
        assertEquals(1, db.pendingCount(1));
        assertEquals(2, db.pendingCount(second));
    }

    @Test
    public void deletingAQueueReturnsItsItemsToTheMainOne() {
        QueueDb db = db();
        long second = db.createQueue("مؤقت");
        QueueItem moved = item(db, second, QueueItem.STATUS_QUEUED);
        db.deleteQueue(second);
        assertEquals(1, db.queues().size());
        assertEquals(1L, db.get(moved.id).queueId);
    }

    @Test
    public void settingsAreRemembered() {
        QueueDb db = db();
        long id = db.createQueue("بطيء");
        Queues queue = db.queue(id);
        queue.concurrency = 3;
        queue.wifiOnly = true;
        queue.startAt = System.currentTimeMillis() + 60000L;
        db.updateQueue(queue);
        Queues read = db.queue(id);
        assertEquals(3, read.concurrency);
        assertTrue(read.wifiOnly);
        assertTrue(!read.startsNow());
    }

    @Test
    public void itemsCanBeMovedBetweenQueues() {
        QueueDb db = db();
        long second = db.createQueue("تاني");
        QueueItem item = item(db, 1, QueueItem.STATUS_QUEUED);
        db.setQueue(item.id, second);
        assertEquals(second, db.get(item.id).queueId);
        assertEquals(1, db.pendingCount(second));
    }
}
