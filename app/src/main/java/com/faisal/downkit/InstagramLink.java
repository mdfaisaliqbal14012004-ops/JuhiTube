package com.faisal.downkit;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Small, testable validator for Instagram post URLs. */
public final class InstagramLink {
    private InstagramLink() {}

    public static boolean isSupported(String raw) {
        if (raw == null || raw.trim().isEmpty()) return false;
        try {
            URI uri = new URI(raw.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return false;
            if (!scheme.equalsIgnoreCase("https") && !scheme.equalsIgnoreCase("http")) return false;
            String normalizedHost = host.toLowerCase(Locale.ROOT);
            boolean isValidHost = normalizedHost.equals("instagram.com") || normalizedHost.endsWith(".instagram.com")
                    || normalizedHost.equals("instagr.am") || normalizedHost.endsWith(".instagr.am")
                    || normalizedHost.equals("instagr.com") || normalizedHost.endsWith(".instagr.com");
            if (!isValidHost) return false;
            return extractShortcode(raw) != null;
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    public static String extractShortcode(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("/(?:p|reel|reels|tv|share/p|share/reel|share/tv)/([A-Za-z0-9_-]+)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(raw.trim());
            if (matcher.find()) {
                String code = matcher.group(1);
                if (code != null && !code.equalsIgnoreCase("login") && !code.equalsIgnoreCase("accounts")) {
                    return code;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }
}
