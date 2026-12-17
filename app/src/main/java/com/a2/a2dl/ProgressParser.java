package com.a2.a2dl;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pulls the numbers out of a yt-dlp progress line, e.g.
 * "[download]  45.3% of  123.45MiB at    2.34MiB/s ETA 00:35 (frag 12/34)".
 */
public final class ProgressParser {

    private static final Pattern PERCENT = Pattern.compile("(\\d+(?:\\.\\d+)?)%");
    private static final Pattern TOTAL = Pattern.compile("of\\s+~?\\s*([\\d.]+)\\s*([KMGTP]?i?B)");
    private static final Pattern SPEED = Pattern.compile("at\\s+~?\\s*([\\d.]+)\\s*([KMGTP]?i?B/s)");
    private static final Pattern ETA = Pattern.compile("ETA\\s+(\\d+(?::\\d+)+)");
    private static final Pattern FRAG = Pattern.compile("\\(frag\\s+(\\d+)/(\\d+)\\)");

    public static final class Snapshot {
        public int percent = -1;
        public float percentExact = -1f;
        public String total = "";
        public String speed = "";
        public String eta = "";
        public String frag = "";
        public String downloaded = "";
    }

    private ProgressParser() {
    }

    public static Snapshot parse(String line) {
        Snapshot snapshot = new Snapshot();
        if (line == null) return snapshot;

        Matcher percent = PERCENT.matcher(line);
        if (percent.find()) {
            try {
                snapshot.percentExact = Float.parseFloat(percent.group(1));
                snapshot.percent = Math.round(snapshot.percentExact);
            } catch (NumberFormatException ignored) {
            }
        }

        Matcher total = TOTAL.matcher(line);
        if (total.find()) {
            snapshot.total = total.group(1) + " " + total.group(2);
            try {
                double size = Double.parseDouble(total.group(1));
                if (snapshot.percentExact > 0) {
                    double done = size * snapshot.percentExact / 100.0;
                    snapshot.downloaded = String.format(java.util.Locale.US, "%.1f %s",
                            done, total.group(2));
                }
            } catch (Throwable ignored) {
            }
        }

        Matcher speed = SPEED.matcher(line);
        if (speed.find()) {
            snapshot.speed = speed.group(1) + " " + speed.group(2);
        }

        Matcher eta = ETA.matcher(line);
        if (eta.find()) {
            snapshot.eta = eta.group(1);
        }

        Matcher frag = FRAG.matcher(line);
        if (frag.find()) {
            snapshot.frag = frag.group(1) + "/" + frag.group(2);
        }

        return snapshot;
    }
}
