package com.a2.a2dl;

import java.util.Locale;

/** Turns the long English yt-dlp failures into one Arabic line plus what to do next. */
public final class ErrorTranslator {

    public static final class Message {
        public final String title;
        public final String action;

        Message(String title, String action) {
            this.title = title;
            this.action = action;
        }

        public String text() {
            return title + "\n" + action;
        }
    }

    private ErrorTranslator() {
    }

    public static String format(String raw) {
        return translate(raw).text();
    }

    /** True when the failure is the site asking for a signed-in session. */
    public static boolean needsLogin(String raw) {
        String text = raw == null ? "" : raw.toLowerCase(Locale.US);
        return contains(text, "--cookies", "cookies for the authentication", "login required",
                "requires authentication", "sign in to", "please log in", "login_required",
                "http error 403", "forbidden", "confirm you're not a bot", "confirm you are not a bot",
                "not a bot");
    }

    public static Message translate(String raw) {
        String text = raw == null ? "" : raw.toLowerCase(Locale.US);

        if (contains(text, "confirm you're not a bot", "confirm you are not a bot", "not a bot")) {
            return new Message("يوتيوب طلب تأكيد إنك مش بوت.",
                    "استنى دقيقة وجرّب تاني. لو كرر، استورد كوكيز من متصفح داخل عليه من الإعدادات.");
        }
        if (contains(text, "--cookies", "cookies for the authentication", "login required",
                "requires authentication", "sign in to", "please log in", "private video",
                "this video is private", "login_required", "authentication")) {
            return new Message("الموقع ده محتاج تسجيل دخول.",
                    "الإعدادات ← كوكيز المواقع ← استيراد cookies.txt من متصفح داخل عليه.");
        }
        if (contains(text, "unsupported url", "is not a valid url", "no suitable infox", "no video formats")) {
            return new Message("اللينك ده مش مدعوم.",
                    "اتأكد إنه لينك فيديو مباشر، مش صفحة رئيسية أو لينك مش كامل.");
        }
        if (contains(text, "requested format is not available", "requested format not available")) {
            return new Message("الجودة اللي اخترتها مش متاحة للفيديو ده.",
                    "جرّب «أفضل جودة» أو جودة أقل، أو غيّر الحاوية.");
        }
        if (contains(text, "no supported javascript runtime", "nsig", "signature extraction failed",
                "unable to extract", "some formats may be missing", "ejs")) {
            return new Message("المحرك محتاج تحديث.",
                    "الإعدادات ← تحديث المحرك، وبعدها جرّب تاني.");
        }
        if (contains(text, "http error 403", "forbidden")) {
            return new Message("الموقع رفض الطلب (403).",
                    "استورد كوكيز من متصفح داخل عليه، أو استنى شوية وجرّب تاني.");
        }
        if (contains(text, "video unavailable", "removed by the uploader", "http error 404",
                "does not exist", "not available")) {
            return new Message("المحتوى مش متاح (اتشال أو مش موجود).",
                    "جرّب لينك تاني.");
        }
        if (contains(text, "not available in your country", "geo restriction", "geo-restricted")) {
            return new Message("المحتوى محجوب في بلدك.",
                    "مفيش حل من جوه التطبيق لده.");
        }
        if (contains(text, "no space left", "enospc")) {
            return new Message("المساحة على الجهاز خلصت.",
                    "فضّي مساحة وجرّب تاني.");
        }
        if (contains(text, "timed out", "connection", "unable to download webpage", "network",
                "temporary failure in name resolution", "ssl")) {
            return new Message("مشكلة في الاتصال بالموقع.",
                    "اتأكد من النت وجرّب تاني.");
        }
        if (contains(text, "ffmpeg", "postprocessing", "post-processing", "conversion failed")) {
            return new Message("فشل في دمج الصوت مع الفيديو.",
                    "جرّب جودة أقل، أو صيغة تانية.");
        }

        return new Message("التنزيل فشل.",
                "جرّب تحديث المحرك من الإعدادات. لو كرر، ابعت سجل التشخيص من الإعدادات.");
    }

    private static boolean contains(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(needle)) return true;
        }
        return false;
    }
}
