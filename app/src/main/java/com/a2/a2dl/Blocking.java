package com.a2.a2dl;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * Host-based blocking of ads, trackers and malware for the in-app browser.
 *
 * <p>The three lists are compiled host lists taken from Zajil for Android
 * (https://github.com/motalim-ai/zajil-download-manager, GPL-3.0), which builds them from
 * EasyList, EasyPrivacy and the URLhaus filter with its own tools/blocklists/compile.py.
 * Each list keeps its own terms in the header lines of the file; all three allow
 * redistribution here. This class is part of 2A DL, distributed under GPL-3.0.
 *
 * <p>Hosts are kept as sorted 64-bit FNV-1a hashes and searched in halves, so the ~96,000
 * entries stay small and a lookup is a couple of binary searches. Nothing leaves the phone
 * and no page content is inspected: only the host of each request is matched.
 */
public final class Blocking {

    public enum Kind { ADS, TRACKERS, MALWARE }

    private static final String[] FILES = {"ads.hosts", "trackers.hosts", "malware.hosts"};
    private static final String PREF = "a2dl";
    private static final String KEY_OFF = "protect_off_sites";
    private static final String KEY_DAY = "protect_day";
    private static final String KEY_ADS = "protect_ads";
    private static final String KEY_TRACKERS = "protect_trackers";
    private static final String KEY_MALWARE = "protect_malware";
    private static final String KEY_UPDATED = "lists_updated_at";
    private static final String KEY_ON_ADS = "protect_on_ads";
    private static final String KEY_ON_TRACKERS = "protect_on_trackers";
    private static final String KEY_ON_MALWARE = "protect_on_malware";

    private static long[] adsBlocked;
    private static long[] adsKept;
    private static long[] trackersBlocked;
    private static long[] trackersKept;
    private static long[] malwareBlocked;
    private static long[] malwareKept;
    private static boolean loaded = false;

    private Blocking() {
    }

    public static synchronized void load(Context context) {
        if (loaded) return;
        loaded = true;
        try {
            long[][] ads = read(context, FILES[0]);
            adsBlocked = ads[0];
            adsKept = ads[1];
            long[][] trackers = read(context, FILES[1]);
            trackersBlocked = trackers[0];
            trackersKept = trackers[1];
            long[][] malware = read(context, FILES[2]);
            malwareBlocked = malware[0];
            malwareKept = malware[1];
            Diag.log(context, "blocking: " + adsBlocked.length + " ads, "
                    + trackersBlocked.length + " trackers, " + malwareBlocked.length + " malware");
        } catch (Throwable tr) {
            Diag.log(context, "blocking lists failed: " + tr.getClass().getSimpleName());
        }
    }

    /** Which list a host belongs to, or null when it is not listed or its switch is off. */
    public static Kind kindOf(Context context, String rawHost) {
        load(context);
        if (rawHost == null || rawHost.isEmpty()) return null;
        if (isOn(context, Kind.MALWARE) && listed(malwareBlocked, malwareKept, rawHost)) {
            return Kind.MALWARE;
        }
        if (isOn(context, Kind.TRACKERS) && listed(trackersBlocked, trackersKept, rawHost)) {
            return Kind.TRACKERS;
        }
        if (isOn(context, Kind.ADS) && listed(adsBlocked, adsKept, rawHost)) return Kind.ADS;
        return null;
    }

    /** Each of the three switches in the protection sheet is a real gate, on by default. */
    public static boolean isOn(Context context, Kind kind) {
        return prefs(context).getBoolean(keyOn(kind), true);
    }

    public static void setOn(Context context, Kind kind, boolean on) {
        prefs(context).edit().putBoolean(keyOn(kind), on).apply();
        Diag.log(context, "protection " + kind + ": " + (on ? "on" : "off"));
    }

    private static String keyOn(Kind kind) {
        switch (kind) {
            case TRACKERS: return KEY_ON_TRACKERS;
            case MALWARE: return KEY_ON_MALWARE;
            default: return KEY_ON_ADS;
        }
    }

    /** How many hosts are loaded for a list right now. */
    public static int entries(Context context, Kind kind) {
        load(context);
        long[] blocked;
        switch (kind) {
            case TRACKERS: blocked = trackersBlocked; break;
            case MALWARE: blocked = malwareBlocked; break;
            default: blocked = adsBlocked; break;
        }
        return blocked == null ? 0 : blocked.length;
    }

    /** When the lists were last replaced from the network, or 0 when they are still the bundled ones. */
    public static long lastUpdate(Context context) {
        return prefs(context).getLong(KEY_UPDATED, 0L);
    }

    /**
     * Replaces one list with a downloaded copy and keeps it across restarts. The bundled file
     * stays untouched underneath, so a bad download can always be undone by clearing it.
     */
    public static synchronized void setDownloaded(Context context, Kind kind,
                                                  BlockLists.Parsed parsed) throws Exception {
        if (parsed == null || parsed.blocked.isEmpty()) {
            throw new IllegalArgumentException("empty list");
        }
        java.io.File dir = new java.io.File(context.getFilesDir(), "blocklists");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new java.io.IOException("no dir");
        java.io.File target = new java.io.File(dir, FILES[index(kind)] + ".gz");
        java.io.File temp = new java.io.File(dir, FILES[index(kind)] + ".tmp");
        java.io.Writer writer = new java.io.BufferedWriter(new java.io.OutputStreamWriter(
                new java.util.zip.GZIPOutputStream(new java.io.FileOutputStream(temp)), "UTF-8"));
        try {
            for (String host : parsed.blocked) writer.write(host + "\n");
            for (String host : parsed.kept) writer.write("@@" + host + "\n");
        } finally {
            writer.close();
        }
        if (!temp.renameTo(target)) throw new java.io.IOException("rename failed");
        loaded = false;
        Diag.log(context, "list " + kind + " replaced: " + parsed.blocked.size() + " hosts");
    }

    /** Called once all three lists landed, so the UI can show the date of the copy. */
    public static void stampUpdate(Context context, long when) {
        prefs(context).edit().putLong(KEY_UPDATED, when).apply();
    }

    /** Drops the downloaded copies and goes back to the lists shipped in the APK. */
    public static synchronized void useBundled(Context context) {
        java.io.File dir = new java.io.File(context.getFilesDir(), "blocklists");
        for (String name : FILES) {
            java.io.File file = new java.io.File(dir, name + ".gz");
            if (file.exists()) file.delete();
        }
        prefs(context).edit().remove(KEY_UPDATED).apply();
        loaded = false;
        Diag.log(context, "lists: back to the bundled copy");
    }

    private static int index(Kind kind) {
        switch (kind) {
            case TRACKERS: return 1;
            case MALWARE: return 2;
            default: return 0;
        }
    }

    /** True when this site has its own protection switched off. */
    public static boolean isOffFor(Context context, String url) {
        String site = Cookies.siteOf(url);
        if (site == null) return false;
        return prefs(context).getStringSet(KEY_OFF, new HashSet<String>()).contains(site);
    }

    public static void setOffFor(Context context, String url, boolean off) {
        String site = Cookies.siteOf(url);
        if (site == null) return;
        Set<String> current = new HashSet<>(
                prefs(context).getStringSet(KEY_OFF, new HashSet<String>()));
        if (off) current.add(site);
        else current.remove(site);
        prefs(context).edit().putStringSet(KEY_OFF, current).apply();
        Diag.log(context, "protection for " + site + ": " + (off ? "off" : "on"));
    }

    public static void count(Context context, Kind kind) {
        String today = today();
        android.content.SharedPreferences p = prefs(context);
        String day = p.getString(KEY_DAY, "");
        int ads = 0;
        int trackers = 0;
        int malware = 0;
        if (today.equals(day)) {
            ads = p.getInt(KEY_ADS, 0);
            trackers = p.getInt(KEY_TRACKERS, 0);
            malware = p.getInt(KEY_MALWARE, 0);
        }
        if (kind == Kind.ADS) ads++;
        if (kind == Kind.TRACKERS) trackers++;
        if (kind == Kind.MALWARE) malware++;
        p.edit().putString(KEY_DAY, today)
                .putInt(KEY_ADS, ads)
                .putInt(KEY_TRACKERS, trackers)
                .putInt(KEY_MALWARE, malware)
                .apply();
    }

    /** Blocked today: ads, trackers, malware. */
    public static int[] today(Context context) {
        android.content.SharedPreferences p = prefs(context);
        if (!today().equals(p.getString(KEY_DAY, ""))) return new int[]{0, 0, 0};
        return new int[]{p.getInt(KEY_ADS, 0), p.getInt(KEY_TRACKERS, 0), p.getInt(KEY_MALWARE, 0)};
    }

    public static int total(Context context) {
        int[] counts = today(context);
        return counts[0] + counts[1] + counts[2];
    }

    private static String today() {
        return new java.text.SimpleDateFormat("yyyyMMdd", Locale.US)
                .format(new java.util.Date());
    }

    private static android.content.SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private static boolean listed(long[] blocked, long[] kept, String rawHost) {
        if (blocked == null || blocked.length == 0) return false;
        String host = rawHost.toLowerCase(Locale.US).trim();
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        if (host.isEmpty()) return false;
        boolean found = false;
        int at = 0;
        while (true) {
            String part = host.substring(at);
            long hash = fnv(part);
            if (kept != null && Arrays.binarySearch(kept, hash) >= 0) return false;
            if (!found && Arrays.binarySearch(blocked, hash) >= 0) found = true;
            int dot = host.indexOf('.', at);
            if (dot < 0 || host.indexOf('.', dot + 1) < 0) return found;
            at = dot + 1;
        }
    }

    static long fnv(String value) {
        long hash = 0xcbf29ce484222325L;
        for (int i = 0; i < value.length(); i++) {
            hash ^= value.charAt(i);
            hash *= 0x100000001b3L;
        }
        return hash;
    }

    /** Reads one gzip list: [0] is blocked, [1] is the kept (hand-written exception) hosts. */
    private static long[][] read(Context context, String name) throws Exception {
        List<Long> blocked = new ArrayList<>();
        List<Long> kept = new ArrayList<>();
        java.io.File downloaded = new java.io.File(
                new java.io.File(context.getFilesDir(), "blocklists"), name + ".gz");
        InputStream raw = downloaded.isFile()
                ? new java.io.FileInputStream(downloaded)
                : context.getAssets().open("blocklists/" + name);
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(new GZIPInputStream(raw), "UTF-8"));
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                String value = line.trim();
                if (value.isEmpty() || value.startsWith("#")) continue;
                if (value.startsWith("@@")) {
                    kept.add(fnv(value.substring(2)));
                } else {
                    blocked.add(fnv(value));
                }
            }
        } finally {
            reader.close();
        }
        return new long[][]{toArray(blocked), toArray(kept)};
    }

    private static long[] toArray(List<Long> values) {
        long[] out = new long[values.size()];
        for (int i = 0; i < out.length; i++) out[i] = values.get(i);
        Arrays.sort(out);
        return out;
    }
}
