package com.a2.a2dl;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Small SQLite-backed download queue. */
public class QueueDb extends SQLiteOpenHelper {

    private static final String DB_NAME = "queue.db";
    private static final int DB_VERSION = 5;
    static final String QUEUES = "queues";
    private static final String TABLE = "queue";

    public QueueDb(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "url TEXT NOT NULL,"
                + "title TEXT,"
                + "kind TEXT,"
                + "quality TEXT,"
                + "container TEXT,"
                + "codec TEXT,"
                + "label TEXT,"
                + "status TEXT,"
                + "progress INTEGER DEFAULT -1,"
                + "total_text TEXT,"
                + "speed_text TEXT,"
                + "eta_text TEXT,"
                + "frag_text TEXT,"
                + "size_bytes INTEGER DEFAULT 0,"
                + "file_uri TEXT,"
                + "error TEXT,"
                + "media_url TEXT,"
                + "scheduled_at INTEGER DEFAULT 0,"
                + "created_at INTEGER,"
                + "finished_at INTEGER,"
                + "queue_id INTEGER DEFAULT 1)");
        createQueues(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN total_text TEXT");
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN speed_text TEXT");
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN eta_text TEXT");
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN frag_text TEXT");
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN scheduled_at INTEGER DEFAULT 0");
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN media_url TEXT");
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN queue_id INTEGER DEFAULT 1");
            createQueues(db);
        }
    }

    /** The queues themselves: name, how many run at once, whether Wi-Fi only, and when it starts. */
    private static void createQueues(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + QUEUES + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT,"
                + "concurrency INTEGER DEFAULT 1,"
                + "wifi_only INTEGER DEFAULT 0,"
                + "start_at INTEGER DEFAULT 0,"
                + "position INTEGER DEFAULT 0)");
        Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + QUEUES, null);
        int count = 0;
        try {
            if (c.moveToFirst()) count = c.getInt(0);
        } finally {
            c.close();
        }
        if (count == 0) {
            ContentValues v = new ContentValues();
            v.put("id", 1);
            v.put("name", "الطابور الرئيسي");
            v.put("concurrency", 1);
            v.put("wifi_only", 0);
            v.put("start_at", 0);
            v.put("position", 0);
            db.insert(QUEUES, null, v);
        }
    }

    public long insert(QueueItem item) {
        ContentValues v = new ContentValues();
        v.put("url", item.url);
        v.put("queue_id", item.queueId <= 0 ? 1 : item.queueId);
        v.put("title", item.title);
        v.put("kind", item.kind);
        v.put("quality", item.quality);
        v.put("container", item.container);
        v.put("codec", item.codec);
        v.put("label", item.label);
        v.put("status", item.status);
        v.put("progress", item.progress);
        v.put("media_url", item.mediaUrl == null ? "" : item.mediaUrl);
        v.put("scheduled_at", item.scheduledAt);
        v.put("created_at", item.createdAt == 0 ? System.currentTimeMillis() : item.createdAt);
        long id = getWritableDatabase().insert(TABLE, null, v);
        item.id = id;
        return id;
    }

    public void setStatus(long id, String status) {
        ContentValues v = new ContentValues();
        v.put("status", status);
        if (QueueItem.STATUS_DONE.equals(status)
                || QueueItem.STATUS_ERROR.equals(status)
                || QueueItem.STATUS_CANCELED.equals(status)) {
            v.put("finished_at", System.currentTimeMillis());
        }
        getWritableDatabase().update(TABLE, v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setProgress(long id, int progress, long sizeBytes) {
        ContentValues v = new ContentValues();
        v.put("progress", progress);
        if (sizeBytes > 0) v.put("size_bytes", sizeBytes);
        getWritableDatabase().update(TABLE, v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setProgressDetail(long id, int progress, String total, String speed,
                                  String eta, String frag) {
        ContentValues v = new ContentValues();
        v.put("progress", progress);
        v.put("total_text", total);
        v.put("speed_text", speed);
        v.put("eta_text", eta);
        v.put("frag_text", frag);
        getWritableDatabase().update(TABLE, v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setDone(long id, String title, String uri, long sizeBytes) {
        ContentValues v = new ContentValues();
        v.put("status", QueueItem.STATUS_DONE);
        v.put("progress", 100);
        if (title != null && !title.isEmpty()) v.put("title", title);
        v.put("file_uri", uri == null ? "" : uri);
        if (sizeBytes > 0) v.put("size_bytes", sizeBytes);
        v.put("finished_at", System.currentTimeMillis());
        getWritableDatabase().update(TABLE, v, "id=?", new String[]{String.valueOf(id)});
    }

    /** Keeps the current status (used when an interrupted item also has a message). */
    public void setErrorText(long id, String error) {
        ContentValues v = new ContentValues();
        v.put("error", error == null ? "" : error);
        getWritableDatabase().update(TABLE, v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setError(long id, String error) {
        ContentValues v = new ContentValues();
        v.put("status", QueueItem.STATUS_ERROR);
        v.put("error", error == null ? "" : error);
        v.put("finished_at", System.currentTimeMillis());
        getWritableDatabase().update(TABLE, v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setFormat(long id, String container, String label) {
        ContentValues v = new ContentValues();
        v.put("container", container);
        if (label != null && !label.isEmpty()) v.put("label", label);
        getWritableDatabase().update(TABLE, v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setMediaUrl(long id, String mediaUrl) {
        if (mediaUrl == null || mediaUrl.isEmpty()) return;
        ContentValues v = new ContentValues();
        v.put("media_url", mediaUrl);
        getWritableDatabase().update(TABLE, v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setTitle(long id, String title) {
        ContentValues v = new ContentValues();
        v.put("title", title);
        getWritableDatabase().update(TABLE, v, "id=?", new String[]{String.valueOf(id)});
    }

    public QueueItem get(long id) {
        Cursor c = getReadableDatabase().query(TABLE, null, "id=?",
                new String[]{String.valueOf(id)}, null, null, null);
        try {
            if (c.moveToFirst()) return read(c);
        } finally {
            c.close();
        }
        return null;
    }

    /** The oldest queued item that is due now: unscheduled, or scheduled for the past. */
    public QueueItem nextDue(long now) {
        Cursor c = getReadableDatabase().query(TABLE, null,
                "status=? AND (scheduled_at IS NULL OR scheduled_at<=?)",
                new String[]{QueueItem.STATUS_QUEUED, String.valueOf(now)},
                null, null, "id ASC", "1");
        try {
            if (c.moveToFirst()) return read(c);
        } finally {
            c.close();
        }
        return null;
    }

    /** The oldest due item of one queue. */
    public QueueItem nextDue(long now, long queueId) {
        Cursor c = getReadableDatabase().query(TABLE, null,
                "status=? AND (scheduled_at IS NULL OR scheduled_at<=?) AND queue_id=?",
                new String[]{QueueItem.STATUS_QUEUED, String.valueOf(now), String.valueOf(queueId)},
                null, null, "id ASC", "1");
        try {
            if (c.moveToFirst()) return read(c);
        } finally {
            c.close();
        }
        return null;
    }

    public List<Queues> queues() {
        List<Queues> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query(QUEUES, null, null, null, null, null,
                "position ASC, id ASC");
        try {
            while (c.moveToNext()) {
                Queues q = new Queues();
                q.id = c.getLong(c.getColumnIndexOrThrow("id"));
                q.name = safe(c, "name");
                q.concurrency = Math.max(1, Math.min(c.getInt(c.getColumnIndexOrThrow("concurrency")), 3));
                q.wifiOnly = c.getInt(c.getColumnIndexOrThrow("wifi_only")) == 1;
                q.startAt = c.getLong(c.getColumnIndexOrThrow("start_at"));
                q.position = c.getInt(c.getColumnIndexOrThrow("position"));
                out.add(q);
            }
        } finally {
            c.close();
        }
        if (out.isEmpty()) {
            Queues main = new Queues();
            main.id = 1;
            main.name = "الطابور الرئيسي";
            out.add(main);
        }
        return out;
    }

    public Queues queue(long id) {
        for (Queues q : queues()) {
            if (q.id == id) return q;
        }
        return queues().get(0);
    }

    public long createQueue(String name) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("concurrency", 1);
        v.put("wifi_only", 0);
        v.put("start_at", 0);
        v.put("position", queues().size());
        return getWritableDatabase().insert(QUEUES, null, v);
    }

    public void updateQueue(Queues queue) {
        ContentValues v = new ContentValues();
        v.put("name", queue.name);
        v.put("concurrency", Math.max(1, Math.min(queue.concurrency, 3)));
        v.put("wifi_only", queue.wifiOnly ? 1 : 0);
        v.put("start_at", queue.startAt);
        getWritableDatabase().update(QUEUES, v, "id=?", new String[]{String.valueOf(queue.id)});
    }

    /** Deleting a queue moves whatever is still in it to the main queue; nothing is lost. */
    public void deleteQueue(long id) {
        if (id == 1) return;
        ContentValues v = new ContentValues();
        v.put("queue_id", 1);
        getWritableDatabase().update(TABLE, v, "queue_id=?", new String[]{String.valueOf(id)});
        getWritableDatabase().delete(QUEUES, "id=?", new String[]{String.valueOf(id)});
    }

    public void setQueue(long itemId, long queueId) {
        ContentValues v = new ContentValues();
        v.put("queue_id", queueId);
        getWritableDatabase().update(TABLE, v, "id=?", new String[]{String.valueOf(itemId)});
    }

    public int pendingCount(long queueId) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM " + TABLE + " WHERE queue_id=? AND status IN (?,?,?,?,?)",
                new String[]{String.valueOf(queueId), QueueItem.STATUS_ACTIVE, QueueItem.STATUS_QUEUED,
                        QueueItem.STATUS_PAUSED, QueueItem.STATUS_INTERRUPTED,
                        QueueItem.STATUS_WAITING_NETWORK});
        try {
            if (c.moveToFirst()) return c.getInt(0);
        } finally {
            c.close();
        }
        return 0;
    }

    /** When the next queued item becomes due, or 0 when nothing is scheduled ahead. */
    public long nextScheduledAt(long now) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT MIN(scheduled_at) FROM " + TABLE + " WHERE status=? AND scheduled_at>?",
                new String[]{QueueItem.STATUS_QUEUED, String.valueOf(now)});
        try {
            if (c.moveToFirst() && !c.isNull(0)) return c.getLong(0);
        } finally {
            c.close();
        }
        return 0L;
    }

    public void setScheduledAt(long id, long when) {
        ContentValues v = new ContentValues();
        v.put("scheduled_at", when);
        getWritableDatabase().update(TABLE, v, "id=?", new String[]{String.valueOf(id)});
    }

    public int countByStatus(String status) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM " + TABLE + " WHERE status=?", new String[]{status});
        try {
            if (c.moveToFirst()) return c.getInt(0);
        } finally {
            c.close();
        }
        return 0;
    }

    public List<QueueItem> pending() {
        Cursor c = getReadableDatabase().query(TABLE, null,
                "status IN (?,?,?,?,?)",
                new String[]{QueueItem.STATUS_ACTIVE, QueueItem.STATUS_QUEUED,
                        QueueItem.STATUS_PAUSED, QueueItem.STATUS_INTERRUPTED,
                        QueueItem.STATUS_WAITING_NETWORK},
                null, null, "id ASC");
        return readAll(c);
    }

    public List<QueueItem> finished() {
        Cursor c = getReadableDatabase().query(TABLE, null,
                "status IN (?,?,?)",
                new String[]{QueueItem.STATUS_DONE, QueueItem.STATUS_ERROR, QueueItem.STATUS_CANCELED},
                null, null, "COALESCE(finished_at, created_at) DESC", "200");
        return readAll(c);
    }

    /** Every row, newest first: the التنزيلات screen shows finished and running items together. */
    public List<QueueItem> all() {
        Cursor c = getReadableDatabase().query(TABLE, null, null, null, null, null,
                "COALESCE(finished_at, created_at) DESC", "400");
        return readAll(c);
    }

    public void clearFinished() {
        getWritableDatabase().delete(TABLE, "status IN (?,?,?)",
                new String[]{QueueItem.STATUS_DONE, QueueItem.STATUS_ERROR, QueueItem.STATUS_CANCELED});
    }

    public void delete(long id) {
        getWritableDatabase().delete(TABLE, "id=?", new String[]{String.valueOf(id)});
    }

    /** Anything left "active" from a previous run was interrupted; it can resume. */
    public void markStaleInterrupted() {
        ContentValues v = new ContentValues();
        v.put("status", QueueItem.STATUS_INTERRUPTED);
        getWritableDatabase().update(TABLE, v, "status=?", new String[]{QueueItem.STATUS_ACTIVE});
    }

    /** «واي فاي بس»: everything due is held, visibly, instead of starting on mobile data. */
    public int markWaitingNetwork(long queueId) {
        ContentValues v = new ContentValues();
        v.put("status", QueueItem.STATUS_WAITING_NETWORK);
        return getWritableDatabase().update(TABLE, v,
                "status=? AND scheduled_at<=? AND queue_id=?",
                new String[]{QueueItem.STATUS_QUEUED, String.valueOf(System.currentTimeMillis()),
                        String.valueOf(queueId)});
    }

    public int markWaitingNetwork() {
        int total = 0;
        for (Queues q : queues()) total += markWaitingNetwork(q.id);
        return total;
    }

    /** Wi-Fi is back: the held items rejoin the queue. */
    public int requeueWaitingNetwork() {
        ContentValues v = new ContentValues();
        v.put("status", QueueItem.STATUS_QUEUED);
        return getWritableDatabase().update(TABLE, v, "status=?",
                new String[]{QueueItem.STATUS_WAITING_NETWORK});
    }

    /** Interrupted items go back to the queue, keeping their partial files. */
    public int requeueInterrupted() {
        ContentValues v = new ContentValues();
        v.put("status", QueueItem.STATUS_QUEUED);
        return getWritableDatabase().update(TABLE, v, "status=?",
                new String[]{QueueItem.STATUS_INTERRUPTED});
    }

    private List<QueueItem> readAll(Cursor c) {
        List<QueueItem> items = new ArrayList<>();
        try {
            while (c.moveToNext()) items.add(read(c));
        } finally {
            c.close();
        }
        return items;
    }

    private QueueItem read(Cursor c) {
        QueueItem item = new QueueItem();
        item.id = c.getLong(c.getColumnIndexOrThrow("id"));
        item.url = safe(c, "url");
        item.title = safe(c, "title");
        item.kind = safe(c, "kind");
        item.quality = safe(c, "quality");
        item.container = safe(c, "container");
        item.codec = safe(c, "codec");
        item.label = safe(c, "label");
        item.status = safe(c, "status");
        item.progress = c.getInt(c.getColumnIndexOrThrow("progress"));
        item.totalText = safe(c, "total_text");
        item.speedText = safe(c, "speed_text");
        item.etaText = safe(c, "eta_text");
        item.fragText = safe(c, "frag_text");
        item.sizeBytes = c.getLong(c.getColumnIndexOrThrow("size_bytes"));
        item.fileUri = safe(c, "file_uri");
        item.error = safe(c, "error");
        item.mediaUrl = safe(c, "media_url");
        int scheduledIndex = c.getColumnIndex("scheduled_at");
        item.scheduledAt = scheduledIndex < 0 || c.isNull(scheduledIndex) ? 0L : c.getLong(scheduledIndex);
        item.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        item.finishedAt = c.getLong(c.getColumnIndexOrThrow("finished_at"));
        int queueIndex = c.getColumnIndex("queue_id");
        item.queueId = queueIndex < 0 || c.isNull(queueIndex) ? 1L : c.getLong(queueIndex);
        return item;
    }

    private String safe(Cursor c, String column) {
        int index = c.getColumnIndex(column);
        if (index < 0 || c.isNull(index)) return "";
        return c.getString(index);
    }
}
