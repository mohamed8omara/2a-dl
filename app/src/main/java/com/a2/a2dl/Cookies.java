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
     * Adds the cookies of one site to the existing file, replacing that site's old lines.
     * {@code cookieHeader} is what CookieManager.getCookie() returns: "a=1; b=2".
     */
    public static boolean mergeFromHeader(Context context, String url, String cookieHeader)
            throws Exception {
        String host = hostOf(url);
        if (host == null || cookieHeader == null || cookieHeader.trim().isEmpty()) return false;
        String domain = host.startsWith("www.") ? host.substring(4) : host;

        List<String> lines = readLines(context);
        List<String> kept = new ArrayList<>();
        for (String line : lines) {
            if (line.startsWith("#") || line.trim().isEmpty()) continue;
            String[] parts = line.split("\t");
            if (parts.length < 7) continue;
            String lineDomain = parts[0].startsWith(".") ? parts[0].substring(1) : parts[0];
            if (lineDomain.equalsIgnoreCase(domain) || lineDomain.endsWith("." + domain)) continue;
            kept.add(line);
        }

        long expiry = System.currentTimeMillis() / 1000L + ONE_YEAR;
        int added = 0;
        for (String pair : cookieHeader.split(";")) {
            String trimmed = pair.trim();
            int eq = trimmed.indexOf('=');
            if (eq <= 0) continue;
            String name = trimmed.substring(0, eq).trim();
            String value = trimmed.substring(eq + 1).trim();
            if (name.isEmpty()) continue;
            kept.add("." + domain + "\tTRUE\t/\tTRUE\t" + expiry + "\t" + name + "\t" + value);
            added++;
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

    /** Sites present in the cookies file, for the settings screen. */
    public static List<String> domains(Context context) {
        Set<String> domains = new LinkedHashSet<>();
        for (String line : readLines(context)) {
            if (line.startsWith("#") || line.trim().isEmpty()) continue;
            String[] parts = line.split("\t");
            if (parts.length < 1) continue;
            String domain = parts[0].startsWith(".") ? parts[0].substring(1) : parts[0];
            if (!domain.isEmpty()) domains.add(domain);
        }
        return new ArrayList<>(domains);
    }

    public static int cookieCount(Context context) {
        int count = 0;
        for (String line : readLines(context)) {
            if (line.startsWith("#") || line.trim().isEmpty()) continue;
            if (line.split("\t").length >= 7) count++;
        }
        return count;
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
