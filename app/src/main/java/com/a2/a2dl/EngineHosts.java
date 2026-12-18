package com.a2.a2dl;

import java.util.Locale;

/**
 * Pages where network sniffing can never produce a media URL, because the site hands the player a
 * manifest over an API rather than a plain media request. For these the media button goes straight
 * to the engine, which resolves the stream itself.
 */
public final class EngineHosts {

    private static final String[] HOSTS = new String[]{
            "youtube.com", "youtu.be", "youtube-nocookie.com",
            "facebook.com", "fb.watch", "instagram.com",
            "tiktok.com", "twitter.com", "x.com",
            "vimeo.com", "dailymotion.com", "dai.ly",
            "soundcloud.com", "bandcamp.com", "twitch.tv",
            "reddit.com", "redd.it", "pinterest.com",
            "snapchat.com", "t.me", "telegram.me",
            "streamable.com", "ok.ru", "vk.com",
            "bilibili.com", "rumble.com", "odysee.com",
            "archive.org", "mixcloud.com", "audiomack.com"
    };

    private EngineHosts() {
    }

    /** True when the page is one the engine resolves itself, so sniffing is pointless. */
    public static boolean isHandled(String url) {
        String host = Cookies.hostOf(url);
        if (host == null) return false;
        host = host.toLowerCase(Locale.US);
        for (String known : HOSTS) {
            if (host.equals(known) || host.endsWith("." + known)) return true;
        }
        return false;
    }
}
