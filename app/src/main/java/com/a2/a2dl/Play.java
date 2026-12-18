package com.a2.a2dl;

/** Whether a finished download can be played inside the app, and how to start it. */
public final class Play {

    private Play() {
    }

    public static boolean canPlay(QueueItem item) {
        if (item == null || !QueueItem.STATUS_DONE.equals(item.status)) return false;
        if (item.fileUri == null || item.fileUri.isEmpty()) return false;
        String mime = Media.mimeOf(item.title == null ? "" : item.title);
        if (!mime.startsWith("audio/") && !mime.startsWith("video/")) {
            mime = Media.mimeOf(item.fileUri);
        }
        return mime.startsWith("audio/") || mime.startsWith("video/");
    }

    public static void open(android.app.Activity activity, QueueItem item) {
        if (!canPlay(item)) return;
        try {
            PlayerActivity.open(activity, item);
        } catch (Throwable tr) {
            Diag.log(activity, "play failed: " + tr.getClass().getSimpleName());
        }
    }
}
