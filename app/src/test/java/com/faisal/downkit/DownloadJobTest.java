package com.faisal.downkit;

import org.junit.Test;

import static org.junit.Assert.*;

public class DownloadJobTest {
    private DownloadJob job(String ext) {
        return new DownloadJob(-1, "https://cdn.example/v.mp4", ext, "JuhiTube_1_1." + ext, null, "Instagram", "Reel", 0);
    }

    @Test public void activeStatesMapToRunningInHistory() {
        DownloadJob job = job("mp4");
        assertTrue(job.isActive());
        assertEquals(DownloadRecord.STATUS_RUNNING, job.historyStatus());
        job.state = DownloadJob.STATE_RUNNING;
        assertEquals(DownloadRecord.STATUS_RUNNING, job.historyStatus());
        job.state = DownloadJob.STATE_SUCCESS;
        assertFalse(job.isActive());
        assertEquals(DownloadRecord.STATUS_SUCCESS, job.historyStatus());
        assertEquals(100, job.progressPercent());
    }

    @Test public void failedAndCancelledJobsCanBeRetried() {
        DownloadJob job = job("mp4");
        job.state = DownloadJob.STATE_FAILED;
        assertTrue(DownloadRecord.canRetry(job.historyStatus()));
        job.state = DownloadJob.STATE_CANCELLED;
        assertTrue(DownloadRecord.canRetry(job.historyStatus()));
    }

    @Test public void progressTextShowsPercentSizeAndSpeed() {
        DownloadJob job = job("mp4");
        job.state = DownloadJob.STATE_RUNNING;
        job.downloadedBytes = 5L * 1024 * 1024;
        job.totalBytes = 10L * 1024 * 1024;
        job.bytesPerSecond = 2.0 * 1024 * 1024;
        assertEquals("Downloading video… 50% (5.0 MB / 10.0 MB) · 2.0 MB/s", job.homeStatus());
        assertEquals("Downloading 50% (5.0 MB / 10.0 MB) · 2.0 MB/s", job.historyDetail());
    }

    @Test public void failureTextIncludesReason() {
        DownloadJob job = job("jpg");
        job.state = DownloadJob.STATE_FAILED;
        job.error = "HTTP 403";
        assertEquals("Download failed: HTTP 403", job.homeStatus());
        assertTrue(job.historyDetail().contains("HTTP 403"));
    }

    @Test public void resolvesTypeFromServerContentType() {
        assertArrayEquals(new String[]{"webp", "image/webp"}, DownloadJob.resolveType("jpg", "image/webp"));
        assertArrayEquals(new String[]{"mp4", "video/mp4"}, DownloadJob.resolveType("mp4", "video/mp4; charset=binary"));
        assertArrayEquals(new String[]{"jpg", "image/jpeg"}, DownloadJob.resolveType("jpg", "application/octet-stream"));
        assertArrayEquals(new String[]{"mp4", "video/mp4"}, DownloadJob.resolveType("mp4", null));
    }

    @Test public void replacesExtension() {
        assertEquals("JuhiTube_1_2.webp", DownloadJob.withExtension("JuhiTube_1_2.jpg", "webp"));
        assertEquals("name.mp4", DownloadJob.withExtension("name", "mp4"));
    }

    @Test public void formatsBytes() {
        assertEquals("512 B", DownloadJob.formatBytes(512));
        assertEquals("2 KB", DownloadJob.formatBytes(2048));
        assertEquals("1.5 MB", DownloadJob.formatBytes(1536L * 1024));
    }
}
