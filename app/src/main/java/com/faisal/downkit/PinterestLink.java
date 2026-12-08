package com.faisal.downkit;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Validates Pinterest pin, video, and image links. */
public final class PinterestLink {
    private PinterestLink() {}

    public static boolean isSupported(String raw) {
        if (raw == null || raw.trim().isEmpty()) return false;
        try {
            URI uri = new URI(raw.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return false;
            if (!scheme.equalsIgnoreCase("https") && !scheme.equalsIgnoreCase("http")) return false;
            String normalizedHost = host.toLowerCase(Locale.ROOT);
            return normalizedHost.equals("pinterest.com") || normalizedHost.endsWith(".pinterest.com")
                    || normalizedHost.equals("pin.it") || normalizedHost.endsWith(".pin.it");
        } catch (URISyntaxException ex) {
            return false;
        }
    }
}