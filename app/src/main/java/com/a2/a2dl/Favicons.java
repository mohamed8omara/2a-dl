package com.a2.a2dl;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Each site's own icon, read once from its own domain and kept in memory. Nothing is sent to a
 * third party: the request goes to the site the shortcut points at.
 */
public final class Favicons {

    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(64);
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Favicons() {
    }

    /** Loads the icon into the view; when the site has none the globe stays in place. */
    public static void load(final Context context, final String url, final ImageView view) {
        if (view == null || url == null) return;
        String host = Cookies.hostOf(url);
        if (host == null) {
            placeholder(view);
            return;
        }
        Bitmap cached = CACHE.get(host);
        if (cached != null) {
            show(view, cached);
            return;
        }
        placeholder(view);
        view.setTag(host);
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                Bitmap bitmap = fetch(url, host);
                if (bitmap == null) {
                    // One more try before settling: a slow host should not leave an empty tile.
                    try {
                        Thread.sleep(600);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                    bitmap = fetch(url, host);
                }
                final Bitmap result = bitmap;
                if (result != null) CACHE.put(host, result);
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!host.equals(view.getTag())) return;
                        if (result != null) show(view, result);
                        else placeholder(view);
                    }
                });
            }
        });
    }

    /**
     * Draws a site's own icon. The tint that colours the globe would turn a real icon into a
     * grey silhouette, so it is dropped here and put back by {@link #placeholder} when needed.
     */
    private static void show(ImageView view, Bitmap bitmap) {
        view.setImageTintList(null);
        view.setImageBitmap(bitmap);
    }

    /** The globe every tile starts from, and the one it settles on when a site has no icon. */
    public static void placeholder(ImageView view) {
        view.setImageResource(R.drawable.ic_nav_browse);
        view.setImageTintList(android.content.res.ColorStateList.valueOf(
                view.getContext().getColor(R.color.text_muted)));
    }

    private static Bitmap fetch(String url, String host) {
        try {
            String scheme = url.startsWith("http://") ? "http" : "https";
            URL icon = new URL(scheme + "://" + host + "/favicon.ico");
            java.net.HttpURLConnection connection =
                    (java.net.HttpURLConnection) icon.openConnection();
            connection.setConnectTimeout(4000);
            connection.setReadTimeout(4000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (2A DL)");
            Bitmap raw = BitmapFactory.decodeStream(connection.getInputStream());
            connection.disconnect();
            if (raw == null) return null;
            return Bitmap.createScaledBitmap(raw, 96, 96, true);
        } catch (Throwable tr) {
            return null;
        }
    }
}
