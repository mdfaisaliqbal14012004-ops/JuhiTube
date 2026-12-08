package com.faisal.downkit;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Validates ShareChat video and post links. */
public final class ShareChatLink {
    private ShareChatLink() {}

    public static boolean isSupported(String raw) {
        if (raw == null || raw.trim().isEmpty()) return false;
        try {
            URI uri = new URI(raw.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return false;
            if (!scheme.equalsIgnoreCase("https") && !scheme.equalsIgnoreCase("http")) return false;
            String normalizedHost = host.toLowerCase(Locale.ROOT);
            return normalizedHost.equals("sharechat.com") || normalizedHost.endsWith(".sharechat.com")
                    || normalizedHost.equals("sharechat.onelink.me") || normalizedHost.endsWith(".sharechat.onelink.me");
        } catch (URISyntaxException ex) {
            return false;
        }
    }
}