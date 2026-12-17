package com.a2.a2dl;

/**
 * One row of the download queue.
 *
 * <p>Status values follow YTDLnis (deniscerri/ytdlnis, GPL-3.0), whose queue distinguishes
 * queued, active, paused, completed, error and cancelled items.
 */
public class QueueItem {

    public static final String STATUS_QUEUED = "queued";
    public static final String STATUS_ACTIVE = "active";
    public static final String STATUS_PAUSED = "paused";
    public static final String STATUS_INTERRUPTED = "interrupted";
    public static final String STATUS_DONE = "done";
    public static final String STATUS_ERROR = "error";
    public static final String STATUS_CANCELED = "canceled";

    public long id;
    public String url = "";
    public String title = "";
    public String kind = FormatSelector.KIND_VIDEO;
    public String quality = "best";
    public String container = "auto";
    public String codec = "auto";
    public String label = "";
    public String status = STATUS_QUEUED;
    public int progress = -1;
    public String totalText = "";
    public String speedText = "";
    public String etaText = "";
    public String fragText = "";
    public long sizeBytes = 0L;
    public String fileUri = "";
    public String error = "";
    public long createdAt = 0L;
    public long finishedAt = 0L;

    public boolean isFinished() {
        return STATUS_DONE.equals(status) || STATUS_ERROR.equals(status) || STATUS_CANCELED.equals(status);
    }

    /** Downloaded so far, derived from the total size yt-dlp reported. */
    public String downloadedText() {
        if (progress <= 0 || totalText == null || totalText.trim().isEmpty()) return "";
        try {
            String[] parts = totalText.trim().split(" ");
            double size = Double.parseDouble(parts[0]);
            String unit = parts.length > 1 ? parts[1] : "";
            return String.format(java.util.Locale.US, "%.1f %s", size * progress / 100.0, unit);
        } catch (Throwable ignored) {
            return "";
        }
    }

    public String formatArgs() {
        if (FormatSelector.KIND_AUDIO.equals(kind)) {
            return FormatSelector.audioFormat(container);
        }
        return FormatSelector.videoFormat(quality, container, codec);
    }
}
