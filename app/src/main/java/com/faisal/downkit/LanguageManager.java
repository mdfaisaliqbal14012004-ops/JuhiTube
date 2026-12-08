package com.faisal.downkit;

import java.util.HashMap;
import java.util.Map;

/** Manages multi-language translation dictionary and app component labels. */
public final class LanguageManager {
    public static final String LANG_EN = "en";
    public static final String LANG_HI = "hi";
    public static final String LANG_BN = "bn";
    public static final String LANG_ES = "es";
    public static final String LANG_ID = "id";

    public static final String KEY_HEADER_SUBTITLE = "header_subtitle";
    public static final String KEY_TITLE = "title";
    public static final String KEY_SUBTITLE = "subtitle";
    public static final String KEY_BADGE = "badge";
    public static final String KEY_PASTE_TITLE = "paste_title";
    public static final String KEY_PASTE_SUBTITLE = "paste_subtitle";
    public static final String KEY_INPUT_HINT = "input_hint";
    public static final String KEY_PASTE_BTN = "paste_btn";
    public static final String KEY_CLEAR_BTN = "clear_btn";
    public static final String KEY_DOWNLOAD_BTN = "download_btn";
    public static final String KEY_STATUS_READY = "status_ready";
    public static final String KEY_NAV_HOME = "nav_home";
    public static final String KEY_NAV_DOWNLOADS = "nav_downloads";
    public static final String KEY_NAV_SETTINGS = "nav_settings";

    private static final Map<String, Map<String, String>> TRANSLATIONS = new HashMap<>();

    static {
        // 1. English
        Map<String, String> en = new HashMap<>();
        en.put(KEY_HEADER_SUBTITLE, "All-in-one media downloader");
        en.put(KEY_TITLE, "Social Media Downloader");
        en.put(KEY_SUBTITLE, "Download Videos, Photos, Reels, Shorts & Carousel");
        en.put(KEY_BADGE, "📰 Public media content saver");
        en.put(KEY_PASTE_TITLE, "Paste media link");
        en.put(KEY_PASTE_SUBTITLE, "Instagram, YouTube, Snapchat, Pinterest, Facebook & more");
        en.put(KEY_INPUT_HINT, "Paste link here...");
        en.put(KEY_PASTE_BTN, "Paste");
        en.put(KEY_CLEAR_BTN, "✕  Clear");
        en.put(KEY_DOWNLOAD_BTN, "Download");
        en.put(KEY_STATUS_READY, "Ready. Share a post or paste its link here.");
        en.put(KEY_NAV_HOME, "Home");
        en.put(KEY_NAV_DOWNLOADS, "Downloads");
        en.put(KEY_NAV_SETTINGS, "Settings");
        TRANSLATIONS.put(LANG_EN, en);

        // 2. Hindi
        Map<String, String> hi = new HashMap<>();
        hi.put(KEY_HEADER_SUBTITLE, "ऑल-इन-वन मीडिया डाउनलोडर");
        hi.put(KEY_TITLE, "सोशल मीडिया डाउनलोडर");
        hi.put(KEY_SUBTITLE, "वीडियो, फोटो, रील्स, शॉट्स और हिंडोला डाउनलोड करें");
        hi.put(KEY_BADGE, "📰 सार्वजनिक मीडिया कंटेंट सेवर");
        hi.put(KEY_PASTE_TITLE, "मीडिया लिंक पेस्ट करें");
        hi.put(KEY_PASTE_SUBTITLE, "इंस्टाग्राम, यूट्यूब, स्नैपचैट, पिंटरेस्ट, फेसबुक और अधिक");
        hi.put(KEY_INPUT_HINT, "लिंक यहाँ पेस्ट करें...");
        hi.put(KEY_PASTE_BTN, "पेस्ट");
        hi.put(KEY_CLEAR_BTN, "✕  साफ करें");
        hi.put(KEY_DOWNLOAD_BTN, "डाउनलोड");
        hi.put(KEY_STATUS_READY, "तैयार है। एक पोस्ट शेयर करें या उसका लिंक यहाँ पेस्ट करें।");
        hi.put(KEY_NAV_HOME, "होम");
        hi.put(KEY_NAV_DOWNLOADS, "डाउनलोड");
        hi.put(KEY_NAV_SETTINGS, "सेटिंग्स");
        TRANSLATIONS.put(LANG_HI, hi);

        // 3. Bengali
        Map<String, String> bn = new HashMap<>();
        bn.put(KEY_HEADER_SUBTITLE, "অল-ইন-ওয়ান মিডিয়া ডাউনলোডার");
        bn.put(KEY_TITLE, "সোশ্যাল মিডিয়া ডাউনলোডার");
        bn.put(KEY_SUBTITLE, "ভিডিও, ছবি, রিলস, শর্টস এবং ক্যারোসেল ডাউনলোড করুন");
        bn.put(KEY_BADGE, "📰 পাবলিক মিডিয়া সেভার");
        bn.put(KEY_PASTE_TITLE, "মিডিয়া লিঙ্ক পেস্ট করুন");
        bn.put(KEY_PASTE_SUBTITLE, "ইনস্টাগ্রাম, ইউটিউব, স্ন্যাপচ্যাট, পিন্টারেস্ট, ফেসবুক এবং আরও অনেক");
        bn.put(KEY_INPUT_HINT, "এখানে লিঙ্ক পেস্ট করুন...");
        bn.put(KEY_PASTE_BTN, "পেস্ট");
        bn.put(KEY_CLEAR_BTN, "✕  মুছুন");
        bn.put(KEY_DOWNLOAD_BTN, "ডাউনলোড");
        bn.put(KEY_STATUS_READY, "প্রস্তুত। একটি পোস্ট শেয়ার করুন বা লিঙ্কটি এখানে পেস্ট করুন।");
        bn.put(KEY_NAV_HOME, "হোম");
        bn.put(KEY_NAV_DOWNLOADS, "ডাউনলোড");
        bn.put(KEY_NAV_SETTINGS, "সেটিংস");
        TRANSLATIONS.put(LANG_BN, bn);

        // 4. Spanish
        Map<String, String> es = new HashMap<>();
        es.put(KEY_HEADER_SUBTITLE, "Descargador de medios todo en uno");
        es.put(KEY_TITLE, "Descargador de Redes Sociales");
        es.put(KEY_SUBTITLE, "Descarga Videos, Fotos, Reels, Shorts y Carrusel");
        es.put(KEY_BADGE, "📰 Guardador de contenido público");
        es.put(KEY_PASTE_TITLE, "Pegar enlace de medios");
        es.put(KEY_PASTE_SUBTITLE, "Instagram, YouTube, Snapchat, Pinterest, Facebook y más");
        es.put(KEY_INPUT_HINT, "Pega el enlace aquí...");
        es.put(KEY_PASTE_BTN, "Pegar");
        es.put(KEY_CLEAR_BTN, "✕  Limpiar");
        es.put(KEY_DOWNLOAD_BTN, "Descargar");
        es.put(KEY_STATUS_READY, "Listo. Comparte una publicación o pega su enlace aquí.");
        es.put(KEY_NAV_HOME, "Inicio");
        es.put(KEY_NAV_DOWNLOADS, "Descargas");
        es.put(KEY_NAV_SETTINGS, "Ajustes");
        TRANSLATIONS.put(LANG_ES, es);

        // 5. Indonesian
        Map<String, String> id = new HashMap<>();
        id.put(KEY_HEADER_SUBTITLE, "Pengunduh media serba ada");
        id.put(KEY_TITLE, "Pengunduh Media Sosial");
        id.put(KEY_SUBTITLE, "Unduh Video, Foto, Reels, Shorts & Karosel");
        id.put(KEY_BADGE, "📰 Penghemat konten media publik");
        id.put(KEY_PASTE_TITLE, "Tempel tautan media");
        id.put(KEY_PASTE_SUBTITLE, "Instagram, YouTube, Snapchat, Pinterest, Facebook & lainnya");
        id.put(KEY_INPUT_HINT, "Tempel tautan di sini...");
        id.put(KEY_PASTE_BTN, "Tempel");
        id.put(KEY_CLEAR_BTN, "✕  Hapus");
        id.put(KEY_DOWNLOAD_BTN, "Unduh");
        id.put(KEY_STATUS_READY, "Siap. Bagikan postingan atau tempel tautannya di sini.");
        id.put(KEY_NAV_HOME, "Beranda");
        id.put(KEY_NAV_DOWNLOADS, "Unduhan");
        id.put(KEY_NAV_SETTINGS, "Pengaturan");
        TRANSLATIONS.put(LANG_ID, id);
    }

    private LanguageManager() {}

    public static String get(String lang, String key) {
        if (lang == null) lang = LANG_EN;
        Map<String, String> dict = TRANSLATIONS.get(lang.toLowerCase());
        if (dict == null) dict = TRANSLATIONS.get(LANG_EN);
        String val = dict.get(key);
        if (val == null) {
            Map<String, String> fallback = TRANSLATIONS.get(LANG_EN);
            return fallback != null ? fallback.get(key) : "";
        }
        return val;
    }

    public static String getMenuLabel(String lang) {
        if (lang == null) return "EN ▾";
        switch (lang.toLowerCase()) {
            case LANG_HI: return "HI ▾";
            case LANG_BN: return "BN ▾";
            case LANG_ES: return "ES ▾";
            case LANG_ID: return "ID ▾";
            default: return "EN ▾";
        }
    }
}