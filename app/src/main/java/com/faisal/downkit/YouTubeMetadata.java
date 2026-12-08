package com.faisal.downkit;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves public YouTube video metadata and direct video stream URLs. */
public final class YouTubeMetadata {
    public static final String ANDROID_PLAYER_USER_AGENT =
            "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip";
    private static final String DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static final Pattern STREAM_URL_PATTERN = Pattern.compile(
            "https?:\\\\?/\\\\?/[^\"'\\s]+\\.googlevideo\\.com\\\\?/videoplayback[^\"'\\s>]+",
            Pattern.CASE_INSENSITIVE);

    public final String title;
    public final String videoUrl;
    public final String thumbnailUrl;

    public YouTubeMetadata(String title, String videoUrl, String thumbnailUrl) {
        this.title = title;
        this.videoUrl = videoUrl;
        this.thumbnailUrl = thumbnailUrl;
    }

    public static YouTubeMetadata resolve(String videoId) throws Exception {
        if (videoId == null || videoId.isEmpty()) {
            throw new Exception("Invalid YouTube video identifier.");
        }

        String title = "YouTube video";
        String thumbnail = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
        String streamUrl = null;

        JSONObject playerJson = fetchAndroidPlayerResponse(videoId);
        if (playerJson != null) {
            JSONObject videoDetails = playerJson.optJSONObject("videoDetails");
            if (videoDetails != null) {
                String t = videoDetails.optString("title", "");
                String author = videoDetails.optString("author", "");
                if (!t.isEmpty()) {
                    title = author.isEmpty() ? t : t + " • " + author;
                }
                JSONObject thumbObj = videoDetails.optJSONObject("thumbnail");
                JSONArray thumbs = thumbObj == null ? null : thumbObj.optJSONArray("thumbnails");
                if (thumbs != null && thumbs.length() > 0) {
                    JSONObject lastThumb = thumbs.optJSONObject(thumbs.length() - 1);
                    String thumbUrl = lastThumb == null ? "" : lastThumb.optString("url", "");
                    if (!thumbUrl.isEmpty()) thumbnail = thumbUrl;
                }
            }
            streamUrl = extractStreamFromPlayerJson(playerJson);
        }

        if ("YouTube video".equals(title)) {
            try {
                String oembedUrl = "https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=" + videoId + "&format=json";
                URL url = new URL(oembedUrl);
                HttpURLConnection connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);
                connection.setRequestProperty("User-Agent", DESKTOP_USER_AGENT);
                try {
                    int code = connection.getResponseCode();
                    if (code == 200) {
                        StringBuilder response = new StringBuilder();
                        try (InputStream input = connection.getInputStream();
                             BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = reader.readLine()) != null) response.append(line);
                        }
                        JSONObject json = new JSONObject(response.toString());
                        String t = json.optString("title", "");
                        String author = json.optString("author_name", "");
                        if (!t.isEmpty()) title = author.isEmpty() ? t : t + " • " + author;
                        String thumb = json.optString("thumbnail_url", "");
                        if (!thumb.isEmpty()) thumbnail = thumb;
                    }
                } finally {
                    connection.disconnect();
                }
            } catch (Exception ignored) {}
        }

        if (streamUrl == null) {
            try {
                String html = fetchHtml("https://www.youtube.com/watch?v=" + videoId);
                streamUrl = extractStreamUrl(html);
            } catch (Exception ignored) {}
        }

        if (streamUrl == null) {
            try {
                String embedHtml = fetchHtml("https://www.youtube.com/embed/" + videoId);
                streamUrl = extractStreamUrl(embedHtml);
            } catch (Exception ignored) {}
        }

        return new YouTubeMetadata(title, streamUrl, thumbnail);
    }

    private static JSONObject fetchAndroidPlayerResponse(String videoId) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false");
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setRequestProperty("User-Agent", ANDROID_PLAYER_USER_AGENT);
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");

            JSONObject client = new JSONObject()
                    .put("clientName", "ANDROID")
                    .put("clientVersion", "20.10.38")
                    .put("androidSdkVersion", 34)
                    .put("hl", "en")
                    .put("gl", "US");
            JSONObject payload = new JSONObject()
                    .put("videoId", videoId)
                    .put("context", new JSONObject().put("client", client));

            byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body);
            }

            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) return null;

            StringBuilder response = new StringBuilder();
            try (InputStream input = connection.getInputStream();
                 BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null && response.length() < 3_000_000) {
                    response.append(line);
                }
            }
            return new JSONObject(response.toString());
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String fetchHtml(String pageUrl) throws Exception {
        URL url = new URL(pageUrl);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("User-Agent", DESKTOP_USER_AGENT);
        connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");

        try {
            int code = connection.getResponseCode();
            if (code == 404) throw new Exception("YouTube video not found or private.");
            if (code < 200 || code >= 300) throw new Exception("YouTube returned HTTP " + code);

            StringBuilder html = new StringBuilder();
            try (InputStream input = connection.getInputStream();
                 BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null && html.length() < 3_000_000) {
                    html.append(line).append('\n');
                }
            }
            return html.toString();
        } finally {
            connection.disconnect();
        }
    }

    static String extractStreamUrl(String html) {
        if (html == null) return null;

        try {
            int playerRespIdx = html.indexOf("ytInitialPlayerResponse");
            if (playerRespIdx != -1) {
                int startJson = html.indexOf('{', playerRespIdx);
                if (startJson != -1) {
                    int braceCount = 0;
                    boolean inString = false;
                    boolean escaped = false;
                    int endJson = -1;
                    for (int i = startJson; i < Math.min(html.length(), startJson + 500000); i++) {
                        char c = html.charAt(i);
                        if (escaped) {
                            escaped = false;
                            continue;
                        }
                        if (c == '\\' && inString) {
                            escaped = true;
                            continue;
                        }
                        if (c == '"') {
                            inString = !inString;
                            continue;
                        }
                        if (!inString) {
                            if (c == '{') braceCount++;
                            else if (c == '}') {
                                braceCount--;
                                if (braceCount == 0) {
                                    endJson = i + 1;
                                    break;
                                }
                            }
                        }
                    }
                    if (endJson != -1) {
                        JSONObject playerResp = new JSONObject(html.substring(startJson, endJson));
                        String extracted = extractStreamFromPlayerJson(playerResp);
                        if (extracted != null) return extracted;
                    }
                }
            }
        } catch (Exception ignored) {}

        Matcher matcher = STREAM_URL_PATTERN.matcher(html);
        while (matcher.find()) {
            String candidate = InstagramMetadata.cleanUrl(matcher.group());
            if (isDirectVideoStreamUrl(candidate)) {
                return candidate;
            }
        }

        return null;
    }

    private static String extractStreamFromPlayerJson(JSONObject playerResp) {
        if (playerResp == null) return null;
        JSONObject streamingData = playerResp.optJSONObject("streamingData");
        if (streamingData == null) return null;

        JSONArray formats = streamingData.optJSONArray("formats");
        String bestMp4 = null;
        int bestHeight = -1;
        String fallbackFormat = null;

        if (formats != null) {
            for (int i = 0; i < formats.length(); i++) {
                JSONObject fmt = formats.optJSONObject(i);
                if (fmt == null) continue;
                String mime = fmt.optString("mimeType", "").toLowerCase(Locale.ROOT);
                String cleaned = InstagramMetadata.cleanUrl(fmt.optString("url", ""));
                if (!isDirectVideoStreamUrl(cleaned)) continue;
                if (mime.contains("video/mp4")) {
                    int height = fmt.optInt("height", 0);
                    if (bestMp4 == null || height >= bestHeight) {
                        bestMp4 = cleaned;
                        bestHeight = height;
                    }
                } else if (fallbackFormat == null) {
                    fallbackFormat = cleaned;
                }
            }
        }

        if (bestMp4 == null) {
            JSONArray adaptive = streamingData.optJSONArray("adaptiveFormats");
            if (adaptive != null) {
                for (int i = 0; i < adaptive.length(); i++) {
                    JSONObject fmt = adaptive.optJSONObject(i);
                    if (fmt == null) continue;
                    String mime = fmt.optString("mimeType", "").toLowerCase(Locale.ROOT);
                    String cleaned = InstagramMetadata.cleanUrl(fmt.optString("url", ""));
                    if (!isDirectVideoStreamUrl(cleaned)) continue;
                    if (mime.contains("video/mp4")) {
                        int height = fmt.optInt("height", 0);
                        if (bestMp4 == null || height >= bestHeight) {
                            bestMp4 = cleaned;
                            bestHeight = height;
                        }
                    } else if (fallbackFormat == null) {
                        fallbackFormat = cleaned;
                    }
                }
            }
        }

        if (bestMp4 != null) return bestMp4;
        return fallbackFormat;
    }

    static boolean isDirectVideoStreamUrl(String candidate) {
        if (candidate == null || candidate.isEmpty()) return false;
        String lower = candidate.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false;
        if (!lower.contains("googlevideo.com")) return false;
        if (lower.contains("mime=audio") || lower.contains("mime%3daudio")) return false;
        if (lower.contains("sabr=1") || lower.contains("sabr%3d1")) return false;
        return true;
    }

    public InstagramMetadata toCommonMetadata() {
        List<String> images = new ArrayList<>();
        if (thumbnailUrl != null && !thumbnailUrl.isEmpty()) {
            images.add(thumbnailUrl);
        }
        return new InstagramMetadata(title, videoUrl, images);
    }
}
