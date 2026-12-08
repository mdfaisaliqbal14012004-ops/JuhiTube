package com.faisal.downkit;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Validates Moj app video and post links. */
public final class MojLink {
    private MojLink() {}

    public static boolean isSupported(String raw) {
        if (raw == null || raw.trim().isEmpty()) return false;
        try {
            URI uri = new URI(raw.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return false;
            if (!scheme.equalsIgnoreCase("https") && !scheme.equalsIgnoreCase("http")) return false;
            String normalizedHost = host.toLowerCase(Locale.ROOT);
            return normalizedHost.equals("mojapp.in") || normalizedHost.endsWith(".mojapp.in")
                    || normalizedHost.equals("moj.app") || normalizedHost.endsWith(".moj.app")
                    || normalizedHost.equals("moj.onelink.me") || normalizedHost.endsWith(".moj.onelink.me");
        } catch (URISyntaxException ex) {
            return false;
        }
    }
}