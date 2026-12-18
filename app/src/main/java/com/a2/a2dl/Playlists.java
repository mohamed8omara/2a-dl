package com.a2.a2dl;

/** A link that points at a playlist rather than one video. */
public final class Playlists {

    private Playlists() {
    }

    /** True for the URLs where the engine would hand back a list instead of one video. */
    public static boolean isPlaylist(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(java.util.Locale.US);
        if (lower.contains("list=")) return true;
        if (lower.contains("/playlist")) return true;
        return lower.contains("/sets/") || lower.contains("/album/");
    }
}
