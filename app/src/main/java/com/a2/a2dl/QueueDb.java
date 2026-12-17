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
    private static final int DB_VERSION = 2;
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
                + "created_at INTEGER,"
                + "finished_at INTEGER)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN total_text TEXT");
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN speed_text TEXT");
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN eta_text TEXT");
            db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN frag_text TEXT");
        }
    }

    public long insert(QueueItem item) {
        ContentValues v = new ContentValues();
        v.put("url", item.url);
        v.put("title", item.title);
        v.put("kind", item.kind);
        v.put("quality", item.quality);
        v.put("container", item.container);
        v.put("codec", item.codec);
        v.put("label", item.label);
        v.put("status", item.status);
        v.put("progress", item.progress);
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

    public QueueItem nextQueued() {
        Cursor c = getReadableDatabase().query(TABLE, null, "status=?",
                new String[]{QueueItem.STATUS_QUEUED}, null, null, "id ASC", "1");
        try {
            if (c.moveToFirst()) return read(c);
        } finally {
            c.close();
        }
        return null;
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
                "status IN (?,?,?,?)",
                new String[]{QueueItem.STATUS_ACTIVE, QueueItem.STATUS_QUEUED,
                        QueueItem.STATUS_PAUSED, QueueItem.STATUS_INTERRUPTED},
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
        item.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        item.finishedAt = c.getLong(c.getColumnIndexOrThrow("finished_at"));
        return item;
    }

    private String safe(Cursor c, String column) {
        int index = c.getColumnIndex(column);
        if (index < 0 || c.isNull(index)) return "";
        return c.getString(index);
    }
}
