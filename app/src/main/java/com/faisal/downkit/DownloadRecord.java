package com.faisal.downkit;

/** Small, Android-independent helpers for download history presentation and retry rules. */
public final class DownloadRecord {
    public static final int STATUS_RUNNING = 1;
    public static final int STATUS_PAUSED = 2;
    public static final int STATUS_SUCCESS = 3;
    public static final int STATUS_FAILED = 4;

    private DownloadRecord() { }

    public static int progressPercent(long downloaded, long total) {
        if (total <= 0) return -1;
        if (downloaded <= 0) return 0;
        return (int) Math.min(100, (downloaded * 100L) / total);
    }

    public static boolean canRetry(int status) {
        return status == STATUS_FAILED || status == STATUS_PAUSED;
    }
}
