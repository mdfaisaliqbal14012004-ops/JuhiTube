package com.faisal.downkit;

import java.util.Locale;

/**
 * One download handled by JuhiTube's own downloader (see {@link DownloadService}).
 * Pure Java so state/label logic can be unit tested.
 */
public final class DownloadJob {
    public static final int STATE_QUEUED = 0;
    public static final int STATE_RUNNING = 1;
    public static final int STATE_SUCCESS = 2;
    public static final int STATE_FAILED = 3;
    public static final int STATE_CANCELLED = 4;

    public final long id;
    public final String url;
    public final String extension;
    public final String filename;
    public final String thumbnailUrl;
    public final String platform;
    public final String title;
    public final long createdAt;

    public volatile int state = STATE_QUEUED;
    public volatile long downloadedBytes;
    public volatile long totalBytes = -1;
    public volatile double bytesPerSecond;
    public volatile String error;
    /** content:// Uri of the saved file (file:// on Android 9 and older if the media scanner did not answer). */
    public volatile String savedUri;
    public volatile String savedName;
    public volatile boolean cancelRequested;

    public DownloadJob(long id, String url, String extension, String filename, String thumbnailUrl,
                       String platform, String title, long createdAt) {
        this.id = id;
        this.url = url;
        this.extension = extension;
        this.filename = filename;
        this.thumbnailUrl = thumbnailUrl;
        this.platform = platform;
        this.title = title;
        this.createdAt = createdAt;
    }

    public boolean isActive() {
        return state == STATE_QUEUED || state == STATE_RUNNING;
    }

    public int progressPercent() {
        if (state == STATE_SUCCESS) return 100;
        return DownloadRecord.progressPercent(downloadedBytes, totalBytes);
    }

    /** Maps to the history screen's existing status constants. */
    public int historyStatus() {
        switch (state) {
            case STATE_SUCCESS: return DownloadRecord.STATUS_SUCCESS;
            case STATE_QUEUED:
            case STATE_RUNNING: return DownloadRecord.STATUS_RUNNING;
            default: return DownloadRecord.STATUS_FAILED;
        }
    }

    /** Short line for the history card. */
    public String historyDetail() {
        switch (state) {
            case STATE_QUEUED: return "Starting download…";
            case STATE_RUNNING: return progressLine("Downloading");
            case STATE_SUCCESS: return "Saved to Downloads" + (savedName != null ? " · " + savedName : "");
            case STATE_CANCELLED: return "Cancelled · You can try again";
            default: return "Download failed · " + (error == null ? "Unknown error" : error);
        }
    }

    /** Status line for the home screen under the download button. */
    public String homeStatus() {
        String kind = "mp4".equalsIgnoreCase(extension) ? "video" : "photo";
        switch (state) {
            case STATE_QUEUED: return "Starting " + kind + " download…";
            case STATE_RUNNING: return progressLine("Downloading " + kind + "…");
            case STATE_SUCCESS: return "Download complete ✓ Saved to Downloads folder.";
            case STATE_CANCELLED: return "Download cancelled.";
            default: return "Download failed: " + (error == null ? "Unknown error" : error);
        }
    }

    private String progressLine(String prefix) {
        long done = downloadedBytes;
        long total = totalBytes;
        StringBuilder line = new StringBuilder(prefix);
        if (total > 0) {
            line.append(' ').append(DownloadRecord.progressPercent(done, total)).append('%')
                    .append(" (").append(formatBytes(done)).append(" / ").append(formatBytes(total)).append(')');
        } else if (done > 0) {
            line.append(' ').append(formatBytes(done));
        }
        String speed = ChunkedDownloader.formatSpeed(bytesPerSecond);
        if (!speed.isEmpty()) line.append(" · ").append(speed);
        return line.toString();
    }

    public static String formatBytes(long bytes) {
        if (bytes < 1024) return Math.max(0, bytes) + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.0f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
        return String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    /**
     * Picks the file extension and MIME type from what the server actually sent, so a WebP/PNG photo
     * is not saved as a broken ".jpg". Returns {extension, mimeType}.
     */
    public static String[] resolveType(String requestedExtension, String contentType) {
        String ext = requestedExtension == null || requestedExtension.isEmpty() ? "bin" : requestedExtension.toLowerCase(Locale.ROOT);
        String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        int semicolon = type.indexOf(';');
        if (semicolon >= 0) type = type.substring(0, semicolon);
        type = type.trim();
        switch (type) {
            case "image/jpeg":
            case "image/jpg": return new String[]{"jpg", "image/jpeg"};
            case "image/png": return new String[]{"png", "image/png"};
            case "image/webp": return new String[]{"webp", "image/webp"};
            case "image/gif": return new String[]{"gif", "image/gif"};
            case "image/heic": return new String[]{"heic", "image/heic"};
            case "video/mp4": return new String[]{"mp4", "video/mp4"};
            case "video/webm": return new String[]{"webm", "video/webm"};
            case "video/quicktime": return new String[]{"mov", "video/quicktime"};
            default: break;
        }
        if ("mp4".equals(ext)) return new String[]{"mp4", "video/mp4"};
        if ("jpg".equals(ext) || "jpeg".equals(ext)) return new String[]{"jpg", "image/jpeg"};
        if ("png".equals(ext)) return new String[]{"png", "image/png"};
        if ("webp".equals(ext)) return new String[]{"webp", "image/webp"};
        if ("gif".equals(ext)) return new String[]{"gif", "image/gif"};
        if ("mov".equals(ext)) return new String[]{"mov", "video/quicktime"};
        if ("webm".equals(ext)) return new String[]{"webm", "video/webm"};
        return new String[]{ext, "application/octet-stream"};
    }

    /** Replaces the extension of {@code filename} with {@code extension}. */
    public static String withExtension(String filename, String extension) {
        if (filename == null || filename.isEmpty()) return "JuhiTube_media." + extension;
        int dot = filename.lastIndexOf('.');
        String base = dot > 0 ? filename.substring(0, dot) : filename;
        return base + "." + extension;
    }
}
