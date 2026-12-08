package com.faisal.downkit;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Public Open Graph metadata exposed by a post page; never bypasses Instagram access controls. */
public final class InstagramMetadata {
    private static final Pattern META = Pattern.compile("<meta\\b([^>]*)>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ATTR = Pattern.compile("([a-zA-Z_:][-a-zA-Z0-9_:.]*)\\s*=\\s*(?:\\\"([^\\\"]*)\\\"|'([^']*)'|([^\\s>]+))");
    private static final Pattern EMBEDDED_VIDEO = Pattern.compile("\\\"(?:video_url|video_url_dash|contentUrl|videoUrl|compressedVideoUrl|downloadUrl|mediaUrl|video_link|playable_url|playable_url_quality_hd|browser_native_hd_url|browser_native_sd_url|sd_src|hd_src|video_src|stream_url|content_url)\\\"\\s*:\\s*\\\"((?:\\\\.|[^\\\"\\\\])*)\\\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO_VERSIONS_PATTERN = Pattern.compile("\"video_versions\"\\s*:\\s*\\[\\s*\\{[^}]*\"url\"\\s*:\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO_RESOURCES_PATTERN = Pattern.compile("\"video_resources\"\\s*:\\s*\\[\\s*\\{[^}]*\"src\"\\s*:\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO_TAG_PATTERN = Pattern.compile("<video[^>]+src\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern EMBEDDED_IMAGE = Pattern.compile("\\\"(?:display_url|thumbnail_src|display_src|thumbnailUrl)\\\"\\s*:\\s*\\\"((?:\\\\.|[^\\\"\\\\])*)\\\"", Pattern.CASE_INSENSITIVE);

    public final String title;
    public final String videoUrl;
    public final List<String> imageUrls;

    InstagramMetadata(String title, String videoUrl, List<String> imageUrls) {
        this.title = title;
        this.videoUrl = videoUrl;
        this.imageUrls = imageUrls;
    }

    public static InstagramMetadata parse(String html) {
        String title = null;
        String video = null;
        LinkedHashSet<String> images = new LinkedHashSet<>();
        if (html == null) return new InstagramMetadata(null, null, new ArrayList<>());
        Matcher tags = META.matcher(html);
        while (tags.find()) {
            String property = null;
            String content = null;
            Matcher attrs = ATTR.matcher(tags.group(1));
            while (attrs.find()) {
                String name = attrs.group(1).toLowerCase();
                String value = firstNonNull(attrs.group(2), attrs.group(3), attrs.group(4));
                if ("property".equals(name) || "name".equals(name)) property = value;
                if ("content".equals(name)) content = value;
            }
            if (property == null || content == null) continue;
            String key = property.toLowerCase();
            String value = cleanUrl(content.trim());
            if ("og:title".equals(key) && title == null) title = value;
            if (video == null && ("og:video:secure_url".equals(key) || "og:video".equals(key)
                    || "og:video:url".equals(key) || "twitter:player:stream".equals(key)) && isMediaHttpUrl(value)) video = value;
            if ("og:image".equals(key) || "og:image:secure_url".equals(key) || "twitter:image".equals(key)) {
                if (isMediaHttpUrl(value)) images.add(value);
            }
        }

        if (video == null) {
            Matcher videoTagMatcher = VIDEO_TAG_PATTERN.matcher(html);
            if (videoTagMatcher.find()) {
                String candidate = cleanUrl(videoTagMatcher.group(1));
                if (isMediaHttpUrl(candidate)) video = candidate;
            }
        }

        if (video == null) {
            Matcher embeddedVideo = EMBEDDED_VIDEO.matcher(html);
            while (embeddedVideo.find()) {
                String candidate = cleanUrl(decodeJsonString(embeddedVideo.group(1)));
                if (isMediaHttpUrl(candidate)) { video = candidate; break; }
            }
        }

        if (video == null) {
            Matcher versionsMatcher = VIDEO_VERSIONS_PATTERN.matcher(html);
            if (versionsMatcher.find()) {
                String candidate = cleanUrl(decodeJsonString(versionsMatcher.group(1)));
                if (isMediaHttpUrl(candidate)) video = candidate;
            }
        }

        if (video == null) {
            Matcher resourcesMatcher = VIDEO_RESOURCES_PATTERN.matcher(html);
            if (resourcesMatcher.find()) {
                String candidate = cleanUrl(decodeJsonString(resourcesMatcher.group(1)));
                if (isMediaHttpUrl(candidate)) video = candidate;
            }
        }

        if (video == null) {
            Matcher pinVideoMatcher = Pattern.compile("(https?:\\\\?/\\\\?/v[0-9]*\\.pinimg\\.com\\\\?/videos\\\\?/[^\"'\\s>]+)", Pattern.CASE_INSENSITIVE).matcher(html);
            if (pinVideoMatcher.find()) {
                String candidate = cleanUrl(decodeJsonString(pinVideoMatcher.group(1)));
                if (isMediaHttpUrl(candidate)) video = candidate;
            }
        }

        if (video == null) {
            Matcher mojVideoMatcher = Pattern.compile("(https?:\\\\?/\\\\?/[^\"'\\s>]+\\.mojapp\\.in\\\\?/[^\"'\\s>]+\\.mp4[^\"'\\s>]*)", Pattern.CASE_INSENSITIVE).matcher(html);
            if (mojVideoMatcher.find()) {
                String candidate = cleanUrl(decodeJsonString(mojVideoMatcher.group(1)));
                if (isMediaHttpUrl(candidate)) video = candidate;
            }
        }

        if (video == null) {
            Matcher shareChatMatcher = Pattern.compile("(https?:\\\\?/\\\\?/[^\"'\\s>]+\\.sharechat\\.com\\\\?/[^\"'\\s>]+\\.mp4[^\"'\\s>]*)", Pattern.CASE_INSENSITIVE).matcher(html);
            if (shareChatMatcher.find()) {
                String candidate = cleanUrl(decodeJsonString(shareChatMatcher.group(1)));
                if (isMediaHttpUrl(candidate)) video = candidate;
            }
        }

        if (video == null) {
            Matcher genericMp4Matcher = Pattern.compile("(https?:\\\\?/\\\\?/[^\"'\\s><]+\\.mp4[^\"'\\s><]*)", Pattern.CASE_INSENSITIVE).matcher(html);
            while (genericMp4Matcher.find()) {
                String match = genericMp4Matcher.group(1);
                if (match != null) {
                    String candidate = cleanUrl(decodeJsonString(match));
                    if (isMediaHttpUrl(candidate)) { video = candidate; break; }
                }
            }
        }

        Matcher embeddedImages = EMBEDDED_IMAGE.matcher(html);
        while (embeddedImages.find()) {
            String candidate = cleanUrl(decodeJsonString(embeddedImages.group(1)));
            if (isMediaHttpUrl(candidate)) images.add(candidate);
        }

        Matcher pinImageMatcher = Pattern.compile("(https?:\\\\?/\\\\?/i\\.pinimg\\.com\\\\?/(?:originals|736x|564x)\\\\?/[^\"'\\s><]+)", Pattern.CASE_INSENSITIVE).matcher(html);
        while (pinImageMatcher.find()) {
            String candidate = cleanUrl(decodeJsonString(pinImageMatcher.group(1)));
            if (isMediaHttpUrl(candidate)) images.add(candidate);
        }
        return new InstagramMetadata(title, video, new ArrayList<>(images));
    }

    public static String cleanUrl(String raw) {
        if (raw == null) return null;
        String val = raw.trim();
        val = decodeJsonString(val);
        val = val.replace("\\/", "/");
        val = val.replace("\\u0026", "&");
        val = val.replace("\\u002f", "/").replace("\\u002F", "/");
        val = val.replace("\\u003c", "<").replace("\\u003C", "<");
        val = val.replace("\\u003e", ">").replace("\\u003E", ">");
        val = val.replace("\\u0022", "\"");
        val = val.replace("\\u0027", "'");
        val = val.replace("\\u003d", "=").replace("\\u003D", "=");
        val = decodeEntities(val);
        if ((val.startsWith("\"") && val.endsWith("\"")) || (val.startsWith("'") && val.endsWith("'"))) {
            if (val.length() >= 2) {
                val = val.substring(1, val.length() - 1);
            }
        }
        val = val.replaceAll("[\\\\\"\\s]+$", "");
        val = val.replaceAll("^[\\\\\"\\s]+", "");
        return val.trim();
    }

    private static String decodeJsonString(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '\\' || i + 1 >= value.length()) { out.append(c); continue; }
            char escaped = value.charAt(++i);
            switch (escaped) {
                case '\\': out.append('\\'); break;
                case '/': out.append('/'); break;
                case '\"': out.append('\"'); break;
                case 'b': out.append('\b'); break;
                case 'f': out.append('\f'); break;
                case 'n': out.append('\n'); break;
                case 'r': out.append('\r'); break;
                case 't': out.append('\t'); break;
                case 'u':
                    if (i + 4 < value.length()) {
                        try {
                            out.append((char) Integer.parseInt(value.substring(i + 1, i + 5), 16));
                            i += 4;
                        } catch (NumberFormatException ex) {
                            out.append("\\u");
                        }
                    } else out.append("\\u");
                    break;
                default: out.append(escaped);
            }
        }
        return decodeEntities(out.toString());
    }

    private static String firstNonNull(String... values) {
        for (String value : values) if (value != null) return value;
        return null;
    }

    private static boolean isMediaHttpUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        String val = value.trim();
        String lower = val.toLowerCase(java.util.Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false;
        if (lower.contains("instagram.com/p/") || lower.contains("instagram.com/reel/")
                || lower.contains("instagram.com/reels/") || lower.contains("instagram.com/tv/")
                || lower.contains("instagram.com/accounts/")
                || lower.contains("static.cdninstagram.com/rsrc.php")) {
            return false;
        }
        return true;
    }

    private static String decodeEntities(String value) {
        return value.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&#039;", "'")
                .replace("&#x27;", "'")
                .replace("&apos;", "'")
                .replace("&#x2F;", "/")
                .replace("&#x2f;", "/")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
    }
}
