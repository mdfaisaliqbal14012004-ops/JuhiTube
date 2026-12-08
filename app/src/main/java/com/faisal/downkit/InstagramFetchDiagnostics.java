package com.faisal.downkit;

import java.util.Locale;

/** User-facing explanations for common public-page fetch outcomes. */
public final class InstagramFetchDiagnostics {
    private InstagramFetchDiagnostics() {}

    public static String forHttpStatus(int status) {
        return forHttpStatus(status, "Instagram");
    }

    public static String forHttpStatus(int status, String platform) {
        String source = (platform == null || platform.trim().isEmpty()) ? "The platform" : platform;
        if (status == 403) return source + " refused this public-page request (HTTP 403). The post may require a signed-in session or access may be restricted.";
        if (status == 429) return source + " is receiving too many requests from this connection (HTTP 429). Wait a while and try again.";
        if (status >= 500) return source + "'s server is temporarily unavailable (HTTP " + status + "). Try again later.";
        return source + " returned HTTP " + status + " while loading this post.";
    }

    public static String forResponse(int status, String finalUrl, String html) {
        InstagramMetadata metadata = (html == null || html.trim().isEmpty()) ? null : InstagramMetadata.parse(html);
        return forParsedResponse(status, finalUrl, html, metadata, "Instagram");
    }

    public static String forParsedResponse(int status, String finalUrl, String html, InstagramMetadata metadata, String platform) {
        String source = (platform == null || platform.trim().isEmpty()) ? "The platform" : platform;
        String destination = finalUrl == null ? "" : finalUrl.toLowerCase(Locale.ROOT);
        if (destination.contains("/accounts/login") || destination.contains("/challenge/") || destination.contains("/login")) {
            return source + " redirected this link to a login or verification page. Downkit cannot access media behind that gate.";
        }
        if (status < 200 || status >= 300) return forHttpStatus(status, source);
        if (html == null || html.trim().isEmpty()) return source + " returned an empty page. Try again later or check the link.";
        if (metadata == null || (metadata.videoUrl == null && metadata.imageUrls.isEmpty())) {
            return source + " returned the post page, but this response did not contain recognized public media metadata. Public posts can still omit media data from automated page responses. Downkit checked Open Graph tags and embedded media fields; no supported public media metadata was found.";
        }
        return null;
    }
}
