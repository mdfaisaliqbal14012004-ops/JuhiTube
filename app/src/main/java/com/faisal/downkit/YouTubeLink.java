package com.faisal.downkit;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Validates and parses public YouTube video and Shorts links. */
public final class YouTubeLink {
    private static final Pattern VIDEO_ID_PATTERN = Pattern.compile(
            "(?:[?&]v=|/shorts/|/live/|/embed/|/v/|youtu\\.be/)([A-Za-z0-9_-]{11})(?:[?&#/]|$)", Pattern.CASE_INSENSITIVE);

    private YouTubeLink() {}

    public static boolean isSupported(String raw) {
        if (raw == null || raw.trim().isEmpty()) return false;
        try {
            URI uri = new URI(raw.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return false;
            if (!scheme.equalsIgnoreCase("https") && !scheme.equalsIgnoreCase("http")) return false;
            String normalizedHost = host.toLowerCase(Locale.ROOT);
            if (!(normalizedHost.equals("youtube.com") || normalizedHost.endsWith(".youtube.com")
                    || normalizedHost.equals("youtu.be") || normalizedHost.endsWith(".youtu.be"))) {
                return false;
            }
            return extractVideoId(raw) != null;
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    public static String extractVideoId(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        Matcher matcher = VIDEO_ID_PATTERN.matcher(raw.trim());
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }
}