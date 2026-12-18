package com.a2.a2dl;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Renders the real screens to PNG with Robolectric's native graphics so the interface can be
 * checked as an image instead of a description. Not part of the app; it only writes files.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "ar-rEG-w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenshotTest {

    /** A2DL_THEME=dark renders the same screens with the dark configuration. */
    @org.junit.Before
    public void theme() {
        if ("dark".equals(System.getenv("A2DL_THEME"))) {
            org.robolectric.RuntimeEnvironment.setQualifiers("+night");
        }
    }

    private static File outDir() {
        File dir = new File("dark".equals(System.getenv("A2DL_THEME")) ? "/tmp/shots-dark" : "/tmp/shots");
        dir.mkdirs();
        return dir;
    }


    private static final int W = 1080;
    private static final int H = 2340;

    private void seed() {
        QueueDb db = new QueueDb(androidx.test.core.app.ApplicationProvider.getApplicationContext());
        long now = System.currentTimeMillis();

        QueueItem active = new QueueItem();
        active.url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ";
        active.title = "Rick Astley - Never Gonna Give You Up";
        active.label = "1080p · mp4";
        active.status = QueueItem.STATUS_ACTIVE;
        active.progress = 42;
        active.totalText = "48.2 MB";
        active.speedText = "1.8 MB/s";
        active.etaText = "00:21";
        active.fragText = "1/1";
        active.createdAt = now;
        db.insert(active);

        QueueItem queued = new QueueItem();
        queued.url = "https://example.com/lecture-3.mp4";
        queued.title = "محاضرة الفيزياء — الحلقة الثالثة";
        queued.label = "720p · mp4";
        queued.status = QueueItem.STATUS_QUEUED;
        queued.createdAt = now - 60000;
        db.insert(queued);

        QueueItem scheduled = new QueueItem();
        scheduled.url = "https://example.com/podcast.mp3";
        scheduled.title = "بودكاست الأسبوع — حلقة 12";
        scheduled.kind = FormatSelector.KIND_AUDIO;
        scheduled.label = "زي الأصلي · flac";
        scheduled.status = QueueItem.STATUS_QUEUED;
        scheduled.scheduledAt = now + 3L * 60 * 60 * 1000;
        scheduled.createdAt = now - 120000;
        db.insert(scheduled);

        QueueItem heldForWifi = new QueueItem();
        heldForWifi.url = "https://example.com/playlist-video.mp4";
        heldForWifi.title = "دورة الأردوينو — الدرس الرابع";
        heldForWifi.label = "1080p · mp4";
        heldForWifi.status = QueueItem.STATUS_WAITING_NETWORK;
        heldForWifi.createdAt = now - 30000;
        db.insert(heldForWifi);

        QueueItem done = new QueueItem();
        done.url = "https://example.com/wedding.mp4";
        done.title = "Wedding highlights — final cut";
        done.label = "2160p · mp4";
        done.status = QueueItem.STATUS_DONE;
        done.totalText = "212 MB";
        done.fileUri = "content://media/external/video/media/1";
        done.createdAt = now - 3L * 60 * 60 * 1000;
        done.finishedAt = now - 3L * 60 * 60 * 1000;
        db.insert(done);

        NetRules.setWifiOnly(androidx.test.core.app.ApplicationProvider.getApplicationContext(), true);
        BrowserStore.addShortcut(androidx.test.core.app.ApplicationProvider.getApplicationContext(),
                "يوتيوب", "https://www.youtube.com");
        BrowserStore.addShortcut(androidx.test.core.app.ApplicationProvider.getApplicationContext(),
                "تويتر", "https://x.com");
        BrowserStore.addShortcut(androidx.test.core.app.ApplicationProvider.getApplicationContext(),
                "فيسبوك", "https://www.facebook.com");
        BrowserStore.addShortcut(androidx.test.core.app.ApplicationProvider.getApplicationContext(),
                "انستجرام", "https://www.instagram.com");
        BrowserStore.visited(androidx.test.core.app.ApplicationProvider.getApplicationContext(),
                "Rick Astley - Never Gonna Give You Up", "https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        BrowserStore.visited(androidx.test.core.app.ApplicationProvider.getApplicationContext(),
                "موسوعة", "https://ar.wikipedia.org");

        QueueItem failed = new QueueItem();
        failed.url = "https://example.com/archive.zip";
        failed.title = "archive.zip";
        failed.status = QueueItem.STATUS_ERROR;
        failed.error = "ERROR: HTTP Error 403: Forbidden";
        failed.createdAt = now - 26L * 60 * 60 * 1000;
        failed.finishedAt = now - 26L * 60 * 60 * 1000;
        db.insert(failed);
    }

    private void capture(Activity activity, String name) throws Exception {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        View root = activity.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        Bitmap bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(androidx.core.content.ContextCompat.getColor(activity, R.color.bg));
        root.draw(canvas);
        File dir = outDir();
        FileOutputStream out = new FileOutputStream(new File(dir, name));
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }

    /** The "لينك جديد" sheet content, rendered on its own so it can be reviewed as an image. */
    @Test
    public void captureSheets() throws Exception {
        android.content.Context themed = new android.view.ContextThemeWrapper(
                androidx.test.core.app.ApplicationProvider.getApplicationContext(), R.style.Theme_A2DL);
        View sheet = android.view.LayoutInflater.from(themed)
                .inflate(R.layout.sheet_new_link, new android.widget.FrameLayout(themed), false);
        sheet.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        sheet.layout(0, 0, W, sheet.getMeasuredHeight());
        Bitmap bitmap = Bitmap.createBitmap(W, Math.max(sheet.getMeasuredHeight(), 1),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(androidx.core.content.ContextCompat.getColor(themed, R.color.bg));
        sheet.draw(canvas);
        File dir = outDir();
        FileOutputStream out = new FileOutputStream(new File(dir, "06-new-link.png"));
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }

    @Test
    public void captureDetail() throws Exception {
        seed();
        QueueDb db = new QueueDb(androidx.test.core.app.ApplicationProvider.getApplicationContext());
        long id = db.all().get(0).id;
        android.content.Intent intent = new android.content.Intent(
                androidx.test.core.app.ApplicationProvider.getApplicationContext(),
                ItemDetailActivity.class).putExtra("id", id);
        ActivityController<ItemDetailActivity> controller =
                Robolectric.buildActivity(ItemDetailActivity.class, intent).setup();
        capture(controller.get(), "07-detail.png");
    }

    @Test
    public void captureFormatSheet() throws Exception {
        android.content.Intent intent = new android.content.Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        ActivityController<FormatSheetActivity> controller =
                Robolectric.buildActivity(FormatSheetActivity.class, intent).setup();
        capture(controller.get(), "08-format-sheet.png");
    }

    /** Selection mode: a long-press on the first download, then one more row added. */
    @Test
    public void captureSelection() throws Exception {
        seed();
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        View root = activity.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        androidx.recyclerview.widget.RecyclerView list =
                activity.findViewById(R.id.list);
        if (list != null && list.getChildCount() > 0) {
            list.getChildAt(0).performLongClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if (list.getChildCount() > 1) {
                list.getChildAt(1).performClick();
                Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
        }
        capture(activity, "09-selection.png");
    }

    @Test
    public void captureMainScreens() throws Exception {
        seed();
        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();

        capture(activity, "01-downloads.png");

        activity.findViewById(R.id.nav_queues).performClick();
        capture(activity, "02-queues.png");

        activity.findViewById(R.id.nav_browse).performClick();
        capture(activity, "03-browse.png");

        activity.findViewById(R.id.nav_settings).performClick();
        capture(activity, "04-settings.png");

        activity.findViewById(R.id.nav_downloads).performClick();
        activity.findViewById(R.id.chip_done).performClick();
        capture(activity, "05-downloads-done.png");
    }
}
