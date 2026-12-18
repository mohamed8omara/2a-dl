package com.a2.a2dl;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;

/** "Wi-Fi only": hold downloads on mobile data and let them go when Wi-Fi is back. */
public final class NetRules {

    private static final String PREF = "a2dl";
    private static final String KEY_WIFI_ONLY = "wifi_only";

    private NetRules() {
    }

    public static boolean wifiOnly(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY_WIFI_ONLY, false);
    }

    public static void setWifiOnly(Context context, boolean value) {
        context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_WIFI_ONLY, value).apply();
    }

    /** True when downloads may run now: either the rule is off, or we are on Wi-Fi. */
    public static boolean allowed(Context context) {
        return !wifiOnly(context) || onWifi(context);
    }

    public static boolean onWifi(Context context) {
        try {
            ConnectivityManager cm =
                    (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                Network active = cm.getActiveNetwork();
                if (active == null) return false;
                NetworkCapabilities caps = cm.getNetworkCapabilities(active);
                if (caps == null) return false;
                return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
            }
            NetworkInfo info = cm.getActiveNetworkInfo();
            if (info == null || !info.isConnected()) return false;
            return info.getType() == ConnectivityManager.TYPE_WIFI
                    || info.getType() == ConnectivityManager.TYPE_ETHERNET;
        } catch (Throwable tr) {
            // If we cannot tell, do not hold the user's downloads.
            return true;
        }
    }
}
