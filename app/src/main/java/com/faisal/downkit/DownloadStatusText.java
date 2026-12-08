package com.faisal.downkit;

/** Small pure helper so download status labels can be unit-tested without Android services. */
public final class DownloadStatusText {
    public static final int PENDING = 1;
    public static final int RUNNING = 2;
    public static final int PAUSED = 4;
    public static final int SUCCESSFUL = 8;
    public static final int FAILED = 16;

    private DownloadStatusText() { }

    public static String describe(int status) {
        switch (status) {
            case PENDING: return "Queued";
            case RUNNING: return "Downloading";
            case PAUSED: return "Paused";
            case SUCCESSFUL: return "Completed";
            case FAILED: return "Failed";
            default: return "Unknown";
        }
    }
}
