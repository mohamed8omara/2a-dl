package com.a2.a2dl;

import android.content.Context;
import android.net.Uri;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The cookies.txt file shared with yt-dlp. Netscape format, either imported from a browser
 * export or built from the cookies of the in-app sign-in browser.
 */
public final class Cookies {

    public static final String FILE_NAME = "cookies.txt";
    private static final String HEADER = "# Netscape HTTP Cookie File";
    private static final String HTTP_ONLY = "#HttpOnly_";
    private static final String UA_PREFIX = "cookie_ua_";
    private static final String[] TWO_PART_SUFFIXES = {
            "co.uk", "org.uk", "ac.uk", "co.jp", "ne.jp", "or.jp", "co.in", "co.eg", "com.eg",
            "com.au", "net.au", "org.au", "co.nz", "com.br", "com.mx", "com.tr", "com.sa",
            "com.kw", "com.qa", "co.za", "com.ua", "co.kr", "com.sg", "com.my", "com.hk", "com.tw"};
    private static final long ONE_YEAR = 365L * 24 * 60 * 60;

    private Cookies() {
    }

    public static File file(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }

    public static boolean exists(Context context) {
        File file = file(context);
        return file.isFile() && file.length() > 0;
    }

    public static long size(Context context) {
        File file = file(context);
        return file.isFile() ? file.length() : 0L;
    }

    /** Copies a picked document into app storage. Returns true when a usable file landed. */
    public static boolean importFrom(Context context, Uri uri) throws Exception {
        InputStream in = context.getContentResolver().openInputStream(uri);
        if (in == null) return false;
        File target = file(context);
        File temp = new File(target.getAbsolutePath() + ".tmp");
        try {
            OutputStream out = new FileOutputStream(temp);
            try {
                byte[] buffer = new byte[32 * 1024];
                int read;
                long total = 0;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    total += read;
                    if (total > 8L * 1024 * 1024) throw new IllegalStateException("file too large");
                }
                out.flush();
            } finally {
                out.close();
            }
        } finally {
            try {
                in.close();
            } catch (Exception ignored) {
            }
        }
        if (temp.length() == 0) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return false;
        }
        //noinspection ResultOfMethodCallIgnored
        target.delete();
        return temp.renameTo(target);
    }

    /**
     * Adds the cookies of one site to the existing file, replacing that site's old lines and
     * keeping every other site's lines untouched (including {@code #HttpOnly_} cookies imported
     * from a browser export).
     *
     * <p>Each header is what {@code CookieManager.getCookie()} returns for a URL on that site:
     * "a=1; b=2". Only the site's own cookies are ever passed in, so nothing from a third-party
     * domain ends up in the file.
     */
    public static boolean mergeFromHeader(Context context, String url, String... headers)
            throws Exception {
        String host = hostOf(url);
        if (host == null) return false;
        String domain = siteOf(url);
        if (domain == null) return false;

        List<String> kept = new ArrayList<>();
        for (String line : readLines(context)) {
            String data = dataLine(line);
            if (data == null) continue;
            String[] parts = data.split("\t");
            if (parts.length < 7) continue;
            String lineDomain = parts[0].startsWith(".") ? parts[0].substring(1) : parts[0];
            if (sameSite(lineDomain, domain)) continue;
            kept.add(line);
        }

        long expiry = System.currentTimeMillis() / 1000L + ONE_YEAR;
        Set<String> seen = new LinkedHashSet<>();
        int added = 0;
        if (headers != null) {
            for (String header : headers) {
                if (header == null) continue;
                for (String pair : header.split(";")) {
                    String trimmed = pair.trim();
                    int eq = trimmed.indexOf('=');
                    if (eq <= 0) continue;
                    String name = trimmed.substring(0, eq).trim();
                    String value = trimmed.substring(eq + 1).trim();
                    if (name.isEmpty() || !seen.add(name)) continue;
                    kept.add("." + domain + "\tTRUE\t/\tTRUE\t" + expiry + "\t" + name + "\t" + value);
                    added++;
                }
            }
        }
        if (added == 0) return false;

        StringBuilder out = new StringBuilder(HEADER).append('\n');
        for (String line : kept) out.append(line).append('\n');
        File target = file(context);
        FileOutputStream stream = new FileOutputStream(target, false);
        try {
            stream.write(out.toString().getBytes("UTF-8"));
            stream.flush();
        } finally {
            stream.close();
        }
        return true;
    }

    /** A cookie line, with the {@code #HttpOnly_} prefix removed; null for comments and blanks. */
    private static String dataLine(String line) {
        if (line == null) return null;
        if (line.trim().isEmpty()) return null;
        String data = line.startsWith(HTTP_ONLY) ? line.substring(HTTP_ONLY.length()) : line;
        if (data.startsWith("#")) return null;
        return data;
    }

    /** The registrable site of a URL: "m.youtube.com" -> "youtube.com". */
    public static String siteOf(String url) {
        String host = hostOf(url);
        if (host == null || host.isEmpty()) return null;
        for (String prefix : new String[]{"www.", "m.", "mobile.", "web."}) {
            if (host.startsWith(prefix) && host.length() > prefix.length()) {
                host = host.substring(prefix.length());
                break;
            }
        }
        String[] labels = host.split("\\.");
        if (labels.length <= 2) return host;
        String lastTwo = labels[labels.length - 2] + "." + labels[labels.length - 1];
        for (String twoPart : TWO_PART_SUFFIXES) {
            if (lastTwo.equals(twoPart)) {
                return labels[labels.length - 3] + "." + lastTwo;
            }
        }
        return lastTwo;
    }

    private static boolean sameSite(String a, String b) {
        if (a == null || b == null) return false;
        String left = a.toLowerCase(Locale.US);
        String right = b.toLowerCase(Locale.US);
        return left.equals(right) || left.endsWith("." + right);
    }

    /** True when the cookies file holds cookies for this URL's site. */
    public static boolean hasSite(Context context, String url) {
        String site = siteOf(url);
        if (site == null || !exists(context)) return false;
        for (String line : readLines(context)) {
            String data = dataLine(line);
            if (data == null) continue;
            String[] parts = data.split("\t");
            if (parts.length < 7) continue;
            String lineDomain = parts[0].startsWith(".") ? parts[0].substring(1) : parts[0];
            if (sameSite(lineDomain, site)) return true;
        }
        return false;
    }

    /** The user agent the sign-in browser used, kept per site so the download matches it. */
    public static void saveUserAgent(Context context, String url, String userAgent) {
        String site = siteOf(url);
        if (site == null || userAgent == null || userAgent.isEmpty()) return;
        prefs(context).edit().putString(UA_PREFIX + site, userAgent).apply();
    }

    public static String userAgent(Context context, String url) {
        String site = siteOf(url);
        if (site == null) return null;
        return prefs(context).getString(UA_PREFIX + site, null);
    }

    /** Scheme and host of a URL, for the Referer header: "https://www.site.com/". */
    public static String originOf(String url) {
        try {
            URL parsed = new URL(url);
            String host = parsed.getHost();
            if (host == null) return null;
            String scheme = parsed.getProtocol() == null ? "https" : parsed.getProtocol();
            return scheme + "://" + host + "/";
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static android.content.SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences("a2dl", Context.MODE_PRIVATE);
    }

    /** Sites present in the cookies file, for the settings screen. */
    public static List<String> domains(Context context) {
        Set<String> domains = new LinkedHashSet<>();
        for (String line : readLines(context)) {
            String data = dataLine(line);
            if (data == null) continue;
            String[] parts = data.split("\t");
            if (parts.length < 1) continue;
            String domain = parts[0].startsWith(".") ? parts[0].substring(1) : parts[0];
            if (!domain.isEmpty()) domains.add(domain);
        }
        return new ArrayList<>(domains);
    }

    public static int cookieCount(Context context) {
        int count = 0;
        for (String line : readLines(context)) {
            String data = dataLine(line);
            if (data == null) continue;
            if (data.split("\t").length >= 7) count++;
        }
        return count;
    }

    /** Drops every cookie line of one site, and its stored user agent. */
    public static int removeSite(Context context, String site) {
        if (site == null || site.isEmpty()) return 0;
        List<String> kept = new ArrayList<>();
        int removed = 0;
        for (String line : readLines(context)) {
            String data = dataLine(line);
            if (data == null) continue;
            String[] parts = data.split("\t");
            if (parts.length < 7) continue;
            String lineDomain = parts[0].startsWith(".") ? parts[0].substring(1) : parts[0];
            if (sameSite(lineDomain, site)) {
                removed++;
            } else {
                kept.add(line);
            }
        }
        if (removed == 0) return 0;
        StringBuilder out = new StringBuilder(HEADER).append('\n');
        for (String line : kept) out.append(line).append('\n');
        try {
            FileOutputStream stream = new FileOutputStream(file(context), false);
            try {
                stream.write(out.toString().getBytes("UTF-8"));
                stream.flush();
            } finally {
                stream.close();
            }
            prefs(context).edit().remove(UA_PREFIX + site).apply();
        } catch (Throwable ignored) {
        }
        return removed;
    }

    public static void clear(Context context) {
        //noinspection ResultOfMethodCallIgnored
        file(context).delete();
    }

    private static List<String> readLines(Context context) {
        List<String> lines = new ArrayList<>();
        File file = file(context);
        if (!file.isFile()) return lines;
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
            String line;
            while ((line = reader.readLine()) != null) lines.add(line);
        } catch (Throwable ignored) {
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (Exception ignored) {
                }
            }
        }
        return lines;
    }

    public static String hostOf(String url) {
        try {
            URL parsed = new URL(url);
            String host = parsed.getHost();
            return host == null ? null : host.toLowerCase(Locale.US);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Maps "a=1; b=2" into an ordered map, for display only. */
    public static Map<String, String> parseHeader(String header) {
        Map<String, String> map = new LinkedHashMap<>();
        if (header == null) return map;
        for (String pair : header.split(";")) {
            String trimmed = pair.trim();
            int eq = trimmed.indexOf('=');
            if (eq > 0) map.put(trimmed.substring(0, eq), trimmed.substring(eq + 1));
        }
        return map;
    }
}
