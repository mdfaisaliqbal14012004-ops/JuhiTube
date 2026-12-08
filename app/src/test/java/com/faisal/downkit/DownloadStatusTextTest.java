package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class DownloadStatusTextTest {
    @Test public void mapsDownloadManagerStatusesToReadableLabels() {
        assertEquals("Queued", DownloadStatusText.describe(DownloadStatusText.PENDING));
        assertEquals("Downloading", DownloadStatusText.describe(DownloadStatusText.RUNNING));
        assertEquals("Paused", DownloadStatusText.describe(DownloadStatusText.PAUSED));
        assertEquals("Completed", DownloadStatusText.describe(DownloadStatusText.SUCCESSFUL));
        assertEquals("Failed", DownloadStatusText.describe(DownloadStatusText.FAILED));
        assertEquals("Unknown", DownloadStatusText.describe(-1));
    }
}
