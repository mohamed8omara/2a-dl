package com.a2.a2dl;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What each quality would cost in bytes, taken from the metadata the sheet already fetched, and
 * the best quality that fits under a size cap the user chooses.
 */
public final class Sizes {

    private Sizes() {
    }

    /** Height (or audio bitrate) to the smallest size that can deliver it, in bytes. */
    public static Map<String, Long> byQuality(JSONArray formats, boolean audio) {
        Map<String, Long> out = new LinkedHashMap<>();
        if (formats == null) return out;
        for (int i = 0; i < formats.length(); i++) {
            JSONObject format = formats.optJSONObject(i);
            if (format == null) continue;
            String vcodec = format.optString("vcodec", "");
            String acodec = format.optString("acodec", "");
            boolean hasVideo = !vcodec.isEmpty() && !"none".equals(vcodec);
            boolean hasAudio = !acodec.isEmpty() && !"none".equals(acodec);
            if (audio ? !hasAudio : !hasVideo) continue;
            long size = format.optLong("filesize", 0);
            if (size <= 0) size = format.optLong("filesize_approx", 0);
            if (size <= 0) continue;
            String key;
            if (audio) {
                int abr = format.optInt("abr", 0);
                if (abr <= 0) continue;
                key = String.valueOf(abr);
            } else {
                int height = format.optInt("height", 0);
                if (height <= 0) continue;
                key = String.valueOf(height);
            }
            Long known = out.get(key);
            if (known == null || size < known) out.put(key, size);
        }
        return out;
    }

    /**
     * The best quality whose size fits the cap, or null when the cap allows nothing: the caller
     * then keeps the user's own choice.
     */
    public static String bestUnder(Map<String, Long> sizes, long capBytes) {
        if (sizes == null || sizes.isEmpty() || capBytes <= 0) return null;
        String best = null;
        int bestKey = -1;
        for (Map.Entry<String, Long> entry : sizes.entrySet()) {
            if (entry.getValue() == null || entry.getValue() <= 0) continue;
            if (entry.getValue() > capBytes) continue;
            int key;
            try {
                key = Integer.parseInt(entry.getKey());
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (key > bestKey) {
                bestKey = key;
                best = entry.getKey();
            }
        }
        return best;
    }
}
