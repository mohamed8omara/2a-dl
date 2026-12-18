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

    /** Loads the icon into the view, or leaves the placeholder when the site has none. */
    public static void load(final Context context, final String url, final ImageView view) {
        if (view == null || url == null) return;
        String host = Cookies.hostOf(url);
        if (host == null) return;
        Bitmap cached = CACHE.get(host);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setTag(host);
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bitmap = fetch(context, url, host);
                if (bitmap == null) return;
                CACHE.put(host, bitmap);
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        if (host.equals(view.getTag())) view.setImageBitmap(bitmap);
                    }
                });
            }
        });
    }

    private static Bitmap fetch(Context context, String url, String host) {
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
