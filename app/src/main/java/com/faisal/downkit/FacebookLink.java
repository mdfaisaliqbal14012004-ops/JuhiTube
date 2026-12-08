package com.faisal.downkit;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Validates Facebook post, reel, and video links. */
public final class FacebookLink {
    private FacebookLink() {}

    public static boolean isSupported(String raw) {
        if (raw == null || raw.trim().isEmpty()) return false;
        try {
            URI uri = new URI(raw.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return false;
            if (!scheme.equalsIgnoreCase("https") && !scheme.equalsIgnoreCase("http")) return false;
            String normalizedHost = host.toLowerCase(Locale.ROOT);
            return normalizedHost.equals("facebook.com") || normalizedHost.endsWith(".facebook.com")
                    || normalizedHost.equals("fb.watch") || normalizedHost.endsWith(".fb.watch")
                    || normalizedHost.equals("fb.gg") || normalizedHost.endsWith(".fb.gg");
        } catch (URISyntaxException ex) {
            return false;
        }
    }
}