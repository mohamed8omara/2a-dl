package com.a2.a2dl;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Turns a downloaded blocklist into the plain host names {@link Blocking} hashes.
 *
 * <p>The public lists do not share a format, so this reads the three shapes that are actually
 * served today:
 * <ul>
 *   <li>Adblock Plus syntax (OISD, the URLhaus filter): {@code ||example.com^}, comments
 *       starting with {@code !}, and {@code @@||example.com^} for an allowed host.</li>
 *   <li>Plain host per line (Phishing Army): one domain, comments starting with {@code #}.</li>
 *   <li>Hosts file (StevenBlack): {@code 0.0.0.0 example.com} or {@code 127.0.0.1 example.com},
 *       comments starting with {@code #}.</li>
 * </ul>
 *
 * <p>Anything that is not a bare host is dropped rather than guessed at: entries carrying a
 * path, a wildcard or a port would otherwise quietly widen what the app blocks.
 */
public final class BlockLists {

    /** Blocked hosts and the hand-written exceptions, both in file order, de-duplicated. */
    public static final class Parsed {
        public final List<String> blocked;
        public final List<String> kept;

        Parsed(List<String> blocked, List<String> kept) {
            this.blocked = blocked;
            this.kept = kept;
        }

        public int size() {
            return blocked.size();
        }
    }

    private BlockLists() {
    }

    /** Builds a parsed list from host names that are already clean. */
    public static Parsed of(List<String> blocked, List<String> kept) {
        return new Parsed(new ArrayList<>(blocked), new ArrayList<>(kept));
    }

    public static Parsed parse(String body) {
        Set<String> blocked = new LinkedHashSet<>();
        Set<String> kept = new LinkedHashSet<>();
        if (body == null) return new Parsed(new ArrayList<String>(), new ArrayList<String>());
        String[] lines = body.split("\r?\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("!") || line.startsWith("[") || line.startsWith("#")) continue;
            boolean allow = false;
            if (line.startsWith("@@")) {
                allow = true;
                line = line.substring(2).trim();
            }
            String host = hostOf(line);
            if (host == null) continue;
            if (allow) kept.add(host);
            else blocked.add(host);
        }
        return new Parsed(new ArrayList<>(blocked), new ArrayList<>(kept));
    }

    /** The host a single list line names, or null when the line is not a plain host rule. */
    static String hostOf(String line) {
        String value = line;
        if (value.startsWith("||")) value = value.substring(2);
        else if (value.startsWith("|") || value.startsWith(".")) value = value.substring(1);
        // A hosts line keeps the address first; the host is the field after it.
        for (String address : new String[]{"0.0.0.0", "127.0.0.1", "::1"}) {
            if (value.startsWith(address)) {
                value = value.substring(address.length()).trim();
                break;
            }
        }
        int end = value.length();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '^' || c == '$' || c == ' ' || c == '\t') {
                end = i;
                break;
            }
        }
        value = value.substring(0, end).trim();
        // A rule that names a path or a wildcard would block far more than its author meant.
        if (value.isEmpty() || value.indexOf('/') >= 0) return null;
        if (value.indexOf('.') < 0) return null;
        if (value.indexOf('*') >= 0 || value.indexOf('~') >= 0) return null;
        if (value.startsWith("-") || value.endsWith("-")) return null;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '_';
            if (!ok) return null;
        }
        value = value.toLowerCase(Locale.US);
        while (value.endsWith(".")) value = value.substring(0, value.length() - 1);
        return value.isEmpty() ? null : value;
    }
}
