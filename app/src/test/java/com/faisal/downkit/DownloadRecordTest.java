package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.*;

public class DownloadRecordTest {
    @Test public void calculatesProgressAndClampsToRange() {
        assertEquals(25, DownloadRecord.progressPercent(25, 100));
        assertEquals(100, DownloadRecord.progressPercent(120, 100));
        assertEquals(0, DownloadRecord.progressPercent(-1, 100));
    }
    @Test public void unknownTotalHasUnknownProgress() {
        assertEquals(-1, DownloadRecord.progressPercent(12, -1));
    }
    @Test public void onlyFailedOrPausedRecordsCanBeRetried() {
        assertTrue(DownloadRecord.canRetry(DownloadRecord.STATUS_FAILED));
        assertTrue(DownloadRecord.canRetry(DownloadRecord.STATUS_PAUSED));
        assertFalse(DownloadRecord.canRetry(DownloadRecord.STATUS_RUNNING));
        assertFalse(DownloadRecord.canRetry(DownloadRecord.STATUS_SUCCESS));
    }
}
