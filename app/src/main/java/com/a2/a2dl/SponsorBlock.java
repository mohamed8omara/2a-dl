package com.a2.a2dl;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * SponsorBlock: the community's marked sponsor and promo segments for a YouTube video.
 *
 * <p>Public API, no key and no account: {@code GET https://sponsor.ajay.app/api/skipSegments}
 * with {@code videoID} and a JSON {@code categories} list. A 404 is the API's way of saying
 * "nothing marked for this video" and is stored as an empty list, not as a failure.
 *
 * <p>Answers are cached per video for a day. A refresh that fails keeps the copy already on
 * the phone, so playback never loses skips because the network hiccuped, and a video that was
 * never fetched simply plays untouched.
 */
public final class SponsorBlock {

    public static final String BASE = "https://sponsor.ajay.app";

    /** The three the app turns on by default: the ad itself, the creator's own promo, the ask. */
    public static final String[] DEFAULT_CATEGORIES = {"sponsor", "selfpromo", "interaction"};

    public static final String[] ALL_CATEGORIES = {
            "sponsor", "selfpromo", "interaction", "intro", "outro", "preview", "hook",
            "filler", "music_offtopic", "poi_highlight", "exclusive_access", "chapter"};

    private static final String PREF = "a2dl_sponsor";
    private static final String KEY_ON = "sb_on";
    private static final String KEY_CATEGORIES = "sb_categories";
    private static final long DAY = 24L * 60 * 60 * 1000;
    private static final long KEEP = 7L * DAY;
    private static final int MAX_CACHED = 200;

    /** One marked stretch of a video, in seconds. */
    public static final class Segment {
        public final double start;
        public final double end;
        public final String category;
        public final String action;

        public Segment(double start, double end, String category, String action) {
            this.start = start;
            this.end = end;
            this.category = category;
            this.action = action;
        }
    }

    private SponsorBlock() {
    }

    public static boolean isOn(Context context) {
        return prefs(context).getBoolean(KEY_ON, false);
    }

    public static void setOn(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_ON, on).apply();
        Diag.log(context, "sponsorblock: " + (on ? "on" : "off"));
    }

    public static List<String> categories(Context context) {
        String stored = prefs(context).getString(KEY_CATEGORIES, null);
        List<String> out = new ArrayList<>();
        if (stored == null) {
            Collections.addAll(out, DEFAULT_CATEGORIES);
            return out;
        }
        for (String part : stored.split(",")) {
            if (!part.trim().isEmpty()) out.add(part.trim());
        }
        return out;
    }

    public static void setCategories(Context context, List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (builder.length() > 0) builder.append(',');
            builder.append(value);
        }
        prefs(context).edit().putString(KEY_CATEGORIES, builder.toString()).apply();
    }

    /** The Arabic name of a category. */
    public static int labelRes(String category) {
        if (category == null) return R.string.sb_cat_sponsor;
        switch (category) {
            case "selfpromo": return R.string.sb_cat_selfpromo;
            case "interaction": return R.string.sb_cat_interaction;
            case "intro": return R.string.sb_cat_intro;
            case "outro": return R.string.sb_cat_outro;
            case "preview": return R.string.sb_cat_preview;
            case "hook": return R.string.sb_cat_hook;
            case "filler": return R.string.sb_cat_filler;
            case "music_offtopic": return R.string.sb_cat_music_offtopic;
            case "poi_highlight": return R.string.sb_cat_poi_highlight;
            case "exclusive_access": return R.string.sb_cat_exclusive_access;
            case "chapter": return R.string.sb_cat_chapter;
            default: return R.string.sb_cat_sponsor;
        }
    }

    /** How much is cached, for the settings row. */
    public static String cacheSummary(Context context) {
        SharedPreferences store = prefs(context);
        int videos = 0;
        long newest = 0L;
        for (String key : store.getAll().keySet()) {
            if (!key.startsWith("at_")) continue;
            videos++;
            long at = store.getLong(key, 0L);
            if (at > newest) newest = at;
        }
        if (videos == 0) return context.getString(R.string.sb_cache_empty);
        String when = new java.text.SimpleDateFormat("d MMM", new java.util.Locale("ar"))
                .format(new java.util.Date(newest));
        return context.getString(R.string.sb_cache, videos, when);
    }

    /** When this video's answer was last fetched, or 0 when it has never been fetched. */
    public static long fetchedAt(Context context, String videoId) {
        return prefs(context).getLong("at_" + videoId, 0L);
    }

    /**
     * The segments for a video: the cached copy while it is under a day old, otherwise a fresh
     * fetch. A failed fetch returns whatever was cached, and nothing at all when there was none.
     */
    public static List<Segment> segments(Context context, String videoId, boolean force) {
        if (videoId == null || videoId.isEmpty()) return new ArrayList<>();
        Context app = context.getApplicationContext();
        long at = fetchedAt(app, videoId);
        boolean fresh = at != 0L && System.currentTimeMillis() - at < DAY;
        if (fresh && !force) return read(app, videoId);
        try {
            List<Segment> fetched = fetch(videoId, categories(app));
            write(app, videoId, fetched);
            prune(app);
            return fetched;
        } catch (Throwable tr) {
            Diag.log(app, "sponsorblock fetch failed: " + tr.getClass().getSimpleName());
            return read(app, videoId);
        }
    }

    static List<Segment> fetch(String videoId, List<String> categories) throws Exception {
        StringBuilder url = new StringBuilder(BASE)
                .append("/api/skipSegments?videoID=")
                .append(URLEncoder.encode(videoId, "UTF-8"));
        StringBuilder cats = new StringBuilder("[");
        for (String category : categories) {
            if (cats.length() > 1) cats.append(',');
            cats.append('"').append(category).append('"');
        }
        cats.append(']');
        url.append("&categories=").append(URLEncoder.encode(cats.toString(), "UTF-8"));

        HttpURLConnection connection = (HttpURLConnection) new URL(url.toString()).openConnection();
        try {
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("User-Agent", "2A-DL");
            int code = connection.getResponseCode();
            if (code == 404) return new ArrayList<>();
            if (code != 200) throw new IllegalStateException("HTTP " + code);
            InputStream raw = connection.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = raw.read(buffer)) > 0) out.write(buffer, 0, read);
            raw.close();
            return parse(out.toString("UTF-8"));
        } finally {
            connection.disconnect();
        }
    }

    static List<Segment> parse(String body) {
        List<Segment> segments = new ArrayList<>();
        if (body == null || body.trim().isEmpty()) return segments;
        try {
            JSONArray array = new JSONArray(body);
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.getJSONObject(i);
                JSONArray range = object.optJSONArray("segment");
                if (range == null || range.length() < 2) continue;
                double start = range.getDouble(0);
                double end = range.getDouble(1);
                if (end <= start) continue;
                segments.add(new Segment(start, end,
                        object.optString("category", "sponsor"),
                        object.optString("actionType", "skip")));
            }
        } catch (Throwable ignored) {
        }
        Collections.sort(segments, new Comparator<Segment>() {
            @Override
            public int compare(Segment a, Segment b) {
                return Double.compare(a.start, b.start);
            }
        });
        return segments;
    }

    /** The YouTube id in a link, or null when the link is not a YouTube video. */
    public static String videoIdOf(String url) {
        if (url == null) return null;
        String value = url.trim();
        if (value.isEmpty()) return null;
        String host = hostOf(value);
        if (host == null) return null;
        String id = null;
        if (host.endsWith("youtu.be")) {
            id = pathPart(value, 0);
        } else if (host.endsWith("youtube.com") || host.endsWith("youtube-nocookie.com")) {
            String path = pathOf(value);
            if (path.startsWith("/watch")) {
                id = queryParam(value, "v");
            } else if (path.startsWith("/shorts/") || path.startsWith("/embed/")
                    || path.startsWith("/live/") || path.startsWith("/v/")) {
                String[] parts = path.split("/");
                if (parts.length > 2) id = parts[2];
            }
        }
        return validId(id) ? id : null;
    }

    private static boolean validId(String id) {
        if (id == null || id.length() != 11) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_';
            if (!ok) return false;
        }
        return true;
    }

    private static String hostOf(String url) {
        String value = url;
        int scheme = value.indexOf("://");
        if (scheme >= 0) value = value.substring(scheme + 3);
        int slash = value.indexOf('/');
        if (slash >= 0) value = value.substring(0, slash);
        int at = value.indexOf('@');
        if (at >= 0) value = value.substring(at + 1);
        int colon = value.indexOf(':');
        if (colon >= 0) value = value.substring(0, colon);
        value = value.toLowerCase(Locale.US);
        if (value.startsWith("www.")) value = value.substring(4);
        if (value.startsWith("m.")) value = value.substring(2);
        return value.isEmpty() ? null : value;
    }

    private static String pathOf(String url) {
        int scheme = url.indexOf("://");
        String value = scheme >= 0 ? url.substring(scheme + 3) : url;
        int slash = value.indexOf('/');
        if (slash < 0) return "/";
        value = value.substring(slash);
        int query = value.indexOf('?');
        if (query >= 0) value = value.substring(0, query);
        return value;
    }

    private static String pathPart(String url, int index) {
        String path = pathOf(url);
        String[] parts = path.split("/");
        int seen = 0;
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (seen == index) return part;
            seen++;
        }
        return null;
    }

    private static String queryParam(String url, String name) {
        int query = url.indexOf('?');
        if (query < 0) return null;
        String tail = url.substring(query + 1);
        int hash = tail.indexOf('#');
        if (hash >= 0) tail = tail.substring(0, hash);
        for (String pair : tail.split("&")) {
            int eq = pair.indexOf('=');
            if (eq < 0) continue;
            if (pair.substring(0, eq).equals(name)) return pair.substring(eq + 1);
        }
        return null;
    }

    private static void write(Context context, String videoId, List<Segment> segments) {
        JSONArray array = new JSONArray();
        for (Segment segment : segments) {
            JSONObject object = new JSONObject();
            try {
                object.put("start", segment.start);
                object.put("end", segment.end);
                object.put("category", segment.category);
                object.put("action", segment.action);
            } catch (Throwable ignored) {
            }
            array.put(object);
        }
        prefs(context).edit()
                .putString("seg_" + videoId, array.toString())
                .putLong("at_" + videoId, System.currentTimeMillis())
                .apply();
    }

    private static List<Segment> read(Context context, String videoId) {
        List<Segment> segments = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs(context).getString("seg_" + videoId, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.getJSONObject(i);
                segments.add(new Segment(object.getDouble("start"), object.getDouble("end"),
                        object.optString("category", "sponsor"),
                        object.optString("action", "skip")));
            }
        } catch (Throwable ignored) {
        }
        return segments;
    }

    /** Drops answers older than a week and keeps the cache under its cap. */
    private static void prune(Context context) {
        final SharedPreferences store = prefs(context);
        SharedPreferences.Editor editor = store.edit();
        long now = System.currentTimeMillis();
        List<String> stale = new ArrayList<>();
        int live = 0;
        for (String key : store.getAll().keySet()) {
            if (!key.startsWith("at_")) continue;
            long at = store.getLong(key, 0L);
            if (now - at > KEEP) stale.add(key.substring(3));
            else live++;
        }
        for (String videoId : stale) {
            editor.remove("at_" + videoId).remove("seg_" + videoId);
            live--;
        }
        if (live > MAX_CACHED) {
            List<String> ids = new ArrayList<>();
            for (String key : store.getAll().keySet()) {
                if (key.startsWith("at_")) ids.add(key.substring(3));
            }
            Collections.sort(ids, new Comparator<String>() {
                @Override
                public int compare(String a, String b) {
                    return Long.compare(store.getLong("at_" + a, 0L),
                            store.getLong("at_" + b, 0L));
                }
            });
            for (int i = 0; i < ids.size() - MAX_CACHED; i++) {
                editor.remove("at_" + ids.get(i)).remove("seg_" + ids.get(i));
            }
        }
        editor.apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }
}
