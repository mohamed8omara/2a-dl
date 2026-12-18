package com.a2.a2dl;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds yt-dlp format selection arguments from the choices made in the format sheet.
 *
 * <p>The ordering and fallback rules here are adapted from YTDLnis
 * (https://github.com/deniscerri/ytdlnis, GPL-3.0), mainly
 * {@code app/src/main/java/com/deniscerri/ytdl/util/FormatUtil.kt} at version 1.9.1.1:
 * resolution, codec and container importance, plus the fallback chain so a download still
 * succeeds when the exact combination is not offered. Ported to Java for this project.
 *
 * <p>This file is part of 2A DL, distributed under GPL-3.0.
 */
public final class FormatSelector {

    public static final String KIND_VIDEO = "video";
    public static final String KIND_AUDIO = "audio";

    /** Highest first, as in YTDLnis' video format presets. */
    public static final String[] VIDEO_HEIGHTS =
            {"best", "2160", "1440", "1080", "720", "480", "360", "240", "144"};
    public static final String[] VIDEO_CONTAINERS = {"auto", "mp4", "mkv", "webm"};
    public static final String[] VIDEO_CODECS = {"auto", "h264", "vp9", "av1"};
    /** "keep" means: no re-encode. A lossless source (FLAC/ALAC/WAV) stays as it is. */
    public static final String AUDIO_KEEP = "keep";
    /** The audio target when nobody picked one: mp3, so the file plays anywhere. */
    public static final String AUDIO_DEFAULT = "mp3";
    /**
     * The file exactly as the site served it: no extraction, no conversion. Used when the mp3
     * conversion itself fails, so the item still lands instead of dying.
     */
    public static final String AUDIO_RAW = "raw";
    public static final String[] AUDIO_FORMATS = {AUDIO_DEFAULT, "m4a", "opus", "flac", AUDIO_KEEP};
    public static final String[] AUDIO_QUALITIES = {"best", "320", "192", "128"};

    private FormatSelector() {
    }

    public static String videoHeightFilter(String height) {
        if (height == null || height.isEmpty() || "best".equals(height)) return "";
        return "[height<=" + height + "]";
    }

    public static String videoCodecFilter(String codec) {
        if (codec == null) return "";
        switch (codec) {
            case "h264":
                return "[vcodec^=avc]";
            case "vp9":
                return "[vcodec^=vp9]";
            case "av1":
                return "[vcodec^=av01]";
            default:
                return "";
        }
    }

    /**
     * yt-dlp {@code -f} value for a video download: best video matching the filters plus the best
     * audio, then progressively looser fallbacks (container, then any codec, then a single file).
     */
    public static String videoFormat(String height, String container, String codec) {
        String h = videoHeightFilter(height);
        String c = videoCodecFilter(codec);
        String containerFilter = "";
        if ("mp4".equals(container)) {
            containerFilter = "[ext=mp4]";
        } else if ("webm".equals(container)) {
            containerFilter = "[ext=webm]";
        }

        List<String> candidates = new ArrayList<>();
        if (!containerFilter.isEmpty()) {
            candidates.add("bv*" + containerFilter + h + c + "+ba" + containerFilter);
        }
        candidates.add("bv*" + h + c + "+ba");
        candidates.add("bv*" + h + "+ba");
        candidates.add("b" + h);
        candidates.add("b");
        return join(candidates);
    }

    /**
     * yt-dlp {@code -f} value for an audio-only download.
     *
     * <p>mp3 is a target, not a source: no site serves mp3 streams, so asking for
     * {@code ext=mp3} would only ever fall through. The best audio is taken as it comes and
     * {@code --audio-format mp3} converts it. m4a and opus do exist as sources, so there the
     * filter is worth keeping.
     */
    public static String audioFormat(String container) {
        if ("m4a".equals(container) || "opus".equals(container)) {
            return "ba[ext=" + container + "]/ba/b";
        }
        return "ba/b";
    }

    /** True for the audio codecs that carry no quality loss, so they are never re-encoded. */
    public static boolean isLossless(String codec) {
        if (codec == null) return false;
        String value = codec.toLowerCase(java.util.Locale.US);
        return value.startsWith("flac") || value.startsWith("alac")
                || value.startsWith("pcm") || value.startsWith("wav")
                || value.startsWith("aiff");
    }

    /**
     * The audio format to hand yt-dlp. No choice means mp3. "keep" never triggers a re-encode of
     * a lossless file: it stays FLAC/ALAC/WAV, and anything else goes to m4a.
     */
    public static String resolveAudioFormat(String container, String sourceCodec) {
        if (container == null || container.isEmpty()) return AUDIO_DEFAULT;
        if (AUDIO_KEEP.equals(container)) {
            if (isLossless(sourceCodec)) {
                String value = sourceCodec.toLowerCase(java.util.Locale.US);
                if (value.startsWith("flac")) return "flac";
                if (value.startsWith("alac")) return "m4a";
                return "wav";
            }
            return "m4a";
        }
        return container;
    }

    public static String mergeContainer(String container) {
        if ("mkv".equals(container) || "webm".equals(container)) return container;
        return "mp4";
    }

    /** Extra post-processing arguments, appended after the format selection. */
    public static List<String> extraArgs(String kind, String container, String quality) {
        List<String> args = new ArrayList<>();
        if (KIND_AUDIO.equals(kind)) {
            if (AUDIO_RAW.equals(container)) return args;
            String format = resolveAudioFormat(container, null);
            args.add("--extract-audio");
            args.add("--audio-format");
            args.add(format);
            boolean lossless = isLossless(format);
            if (!lossless && quality != null && !quality.isEmpty() && !"best".equals(quality)) {
                args.add("--audio-quality");
                args.add(quality + "K");
            }
        } else {
            args.add("--merge-output-format");
            args.add(mergeContainer(container));
        }
        return args;
    }

    public static String label(String kind, String container, String quality, String codec) {
        if (KIND_AUDIO.equals(kind)) {
            if (container == null || container.isEmpty()) return AUDIO_DEFAULT;
            if (AUDIO_KEEP.equals(container) || AUDIO_RAW.equals(container)) return "زي الأصلي";
            StringBuilder sb = new StringBuilder(container);
            if (quality != null && !"best".equals(quality)) sb.append(" · ").append(quality).append("k");
            return sb.toString();
        }
        StringBuilder sb = new StringBuilder();
        sb.append(quality == null || "best".equals(quality) ? "أفضل جودة" : quality + "p");
        if (container != null && !"auto".equals(container)) sb.append(" · ").append(container);
        if (codec != null && !"auto".equals(codec)) sb.append(" · ").append(codec);
        return sb.toString();
    }

    private static String join(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append('/');
            sb.append(values.get(i));
        }
        return sb.toString();
    }
}
