package com.a2.a2dl;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/**
 * Fetches the blocklists the app ships and replaces the bundled copy with the newer one.
 *
 * <p>Sources, all public and free to redistribute, checked 18 December 2026:
 * <ul>
 *   <li>Ads and trackers: OISD big, Adblock Plus syntax, ~4.9 MB.</li>
 *   <li>Malware: the URLhaus filter mirror, Adblock Plus syntax. abuse.ch itself stopped
 *       serving file exports to anonymous clients in October 2026, so its own URL is not used.</li>
 *   <li>Phishing: Phishing Army, one host per line.</li>
 * </ul>
 *
 * <p>Every list is replaced only after it parses to a non-trivial number of hosts, and each
 * list is written separately, so one endpoint failing leaves the other two — and the bundled
 * copy underneath — untouched. A refresh never empties a list.
 */
public final class ListUpdater {

    public static final String ADS_URL =
            "https://raw.githubusercontent.com/sjhgvr/oisd/main/oisd_big.txt";
    public static final String MALWARE_URL =
            "https://malware-filter.gitlab.io/malware-filter/urlhaus-filter-online.txt";
    public static final String PHISHING_URL =
            "https://phishing.army/download/phishing_army_blocklist_extended.txt";

    /** A list smaller than this is treated as a broken download, not as a new copy. */
    private static final int MIN_HOSTS = 500;
    private static final long WEEK = 7L * 24 * 60 * 60 * 1000;
    private static final int MAX_BYTES = 60 * 1024 * 1024;

    /** What one refresh did, so the sheet can say it plainly. */
    public static final class Result {
        public final boolean ok;
        public final int ads;
        public final int malware;
        public final int phishing;
        public final String error;

        Result(boolean ok, int ads, int malware, int phishing, String error) {
            this.ok = ok;
            this.ads = ads;
            this.malware = malware;
            this.phishing = phishing;
            this.error = error;
        }

        public int total() {
            return ads + malware + phishing;
        }
    }

    private ListUpdater() {
    }

    /** Runs the weekly refresh when it is due and the phone is on Wi-Fi. Never blocks the caller. */
    public static void maybeRefresh(final Context context) {
        final Context app = context.getApplicationContext();
        long last = Blocking.lastUpdate(app);
        if (last != 0L && System.currentTimeMillis() - last < WEEK) return;
        if (!onWifi(app)) {
            Diag.log(app, "lists: refresh due, waiting for Wi-Fi");
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                refresh(app);
            }
        }, "list-update").start();
    }

    /** Downloads all three lists. Keeps whatever is there for any list that fails. */
    public static Result refresh(Context context) {
        Context app = context.getApplicationContext();
        int ads = 0;
        int malware = 0;
        int phishing = 0;
        StringBuilder failed = new StringBuilder();
        try {
            ads = replace(app, Blocking.Kind.ADS, ADS_URL);
        } catch (Throwable tr) {
            failed.append("الاعلانات");
            Diag.log(app, "lists: ads failed " + tr.getClass().getSimpleName());
        }
        // Malware and phishing are one switch in the app, so they are one list on disk: the
        // URLhaus filter and Phishing Army are merged, and either one alone is enough.
        BlockLists.Parsed malwareList = null;
        try {
            malwareList = parse(MALWARE_URL);
            malware = malwareList.size();
        } catch (Throwable tr) {
            Diag.log(app, "lists: malware failed " + tr.getClass().getSimpleName());
        }
        try {
            BlockLists.Parsed phish = parse(PHISHING_URL);
            phishing = phish.size();
            malwareList = merge(malwareList, phish);
        } catch (Throwable tr) {
            if (failed.length() > 0) failed.append("، ");
            failed.append("التصيد");
            Diag.log(app, "lists: phishing failed " + tr.getClass().getSimpleName());
        }
        if (malwareList != null && malwareList.size() >= MIN_HOSTS) {
            try {
                Blocking.setDownloaded(app, Blocking.Kind.MALWARE, malwareList);
            } catch (Throwable tr) {
                if (failed.length() > 0) failed.append("، ");
                failed.append("المواقع الضارة");
                Diag.log(app, "lists: malware store failed " + tr.getClass().getSimpleName());
            }
        } else if (malware == 0) {
            if (failed.length() > 0) failed.append("، ");
            failed.append("المواقع الضارة");
        }
        boolean any = ads + malware + phishing > 0;
        if (any) Blocking.stampUpdate(app, System.currentTimeMillis());
        Diag.log(app, "lists: " + ads + " ads, " + malware + " malware, " + phishing
                + " phishing" + (failed.length() > 0 ? ", failed: " + failed : ""));
        return new Result(any, ads, malware, phishing,
                failed.length() == 0 ? null : failed.toString());
    }

    private static int replace(Context context, Blocking.Kind kind, String url) throws Exception {
        BlockLists.Parsed parsed = parse(url);
        Blocking.setDownloaded(context, kind, parsed);
        return parsed.size();
    }

    private static BlockLists.Parsed parse(String url) throws Exception {
        BlockLists.Parsed parsed = BlockLists.parse(fetch(url));
        if (parsed.size() < MIN_HOSTS) {
            throw new IllegalStateException("only " + parsed.size() + " hosts");
        }
        return parsed;
    }

    private static BlockLists.Parsed merge(BlockLists.Parsed a, BlockLists.Parsed b) {
        if (a == null) return b;
        if (b == null) return a;
        java.util.LinkedHashSet<String> blocked = new java.util.LinkedHashSet<>(a.blocked);
        blocked.addAll(b.blocked);
        java.util.LinkedHashSet<String> kept = new java.util.LinkedHashSet<>(a.kept);
        kept.addAll(b.kept);
        return BlockLists.of(new java.util.ArrayList<>(blocked), new java.util.ArrayList<>(kept));
    }

    static String fetch(String url) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(60000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "2A-DL");
            connection.setRequestProperty("Accept-Encoding", "gzip");
            int code = connection.getResponseCode();
            if (code != 200) throw new IllegalStateException("HTTP " + code);
            InputStream raw = connection.getInputStream();
            String encoding = connection.getContentEncoding();
            if (encoding != null && encoding.toLowerCase(Locale.US).contains("gzip")) {
                raw = new GZIPInputStream(raw);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int read;
            while ((read = raw.read(buffer)) > 0) {
                out.write(buffer, 0, read);
                if (out.size() > MAX_BYTES) throw new IllegalStateException("too large");
            }
            raw.close();
            return out.toString("UTF-8");
        } finally {
            connection.disconnect();
        }
    }

    private static boolean onWifi(Context context) {
        try {
            ConnectivityManager manager = (ConnectivityManager)
                    context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) return false;
            NetworkInfo info = manager.getActiveNetworkInfo();
            return info != null && info.isConnected()
                    && info.getType() == ConnectivityManager.TYPE_WIFI;
        } catch (Throwable tr) {
            return false;
        }
    }
}
