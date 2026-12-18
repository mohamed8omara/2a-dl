package com.a2.a2dl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The recent-visits list: one row per address, newest first, with how often it was visited. */
public final class Visits {

    /** One row of the list. */
    public static final class Row {
        public final String title;
        public final String url;
        public final long at;
        public final int count;

        Row(String title, String url, long at, int count) {
            this.title = title;
            this.url = url;
            this.at = at;
            this.count = count;
        }

        public String host() {
            String host = Cookies.hostOf(url);
            if (host == null) return url;
            return host.startsWith("www.") ? host.substring(4) : host;
        }
    }

    private Visits() {
    }

    /** Collapses repeated addresses, keeping the newest visit of each and counting the repeats. */
    public static List<Row> collapse(List<BrowserStore.Entry> entries) {
        List<Row> out = new ArrayList<>();
        if (entries == null) return out;
        Map<String, Integer> seen = new LinkedHashMap<>();
        for (BrowserStore.Entry entry : entries) {
            if (entry == null || entry.url == null || entry.url.isEmpty()) continue;
            Integer index = seen.get(entry.url);
            if (index != null) {
                Row previous = out.get(index);
                out.set(index, new Row(previous.title, previous.url, previous.at,
                        previous.count + 1));
                continue;
            }
            seen.put(entry.url, out.size());
            out.add(new Row(entry.title, entry.url, entry.at, 1));
        }
        return out;
    }

    /** «منذ ٥ دقايق» and the like, in the app's own voice. */
    public static String ago(long then, long now) {
        if (then <= 0) return "";
        long seconds = Math.max(0, (now - then) / 1000);
        if (seconds < 60) return "دلوقتي";
        long minutes = seconds / 60;
        if (minutes < 60) return "منذ " + arabic(minutes) + " دقيقة";
        long hours = minutes / 60;
        if (hours < 24) return "منذ " + arabic(hours) + " ساعة";
        long days = hours / 24;
        if (days == 1) return "منذ يوم";
        if (days < 30) return "منذ " + arabic(days) + " يوم";
        long months = days / 30;
        return "منذ " + arabic(months) + " شهر";
    }

    /** Latin digits are fine in Arabic text, but the list reads better with Arabic ones. */
    static String arabic(long value) {
        String digits = String.valueOf(value);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            char c = digits.charAt(i);
            if (c >= '0' && c <= '9') out.append((char) ('٠' + (c - '0')));
            else out.append(c);
        }
        return out.toString();
    }

    /** «٤ زيارات» for the row's meta line. */
    public static String visits(int count) {
        if (count <= 1) return "";
        return arabic(count) + " زيارات";
    }

    static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.US);
    }
}
