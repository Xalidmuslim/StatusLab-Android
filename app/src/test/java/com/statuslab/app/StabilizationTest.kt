package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class StabilizationTest {
    @Test fun comparisonMatchesSecondSegment() {
        assertEquals(30_000_000L,comparisonTimeUs(Segment(30_000,60_000),0L))
        assertEquals(45_000_000L,comparisonTimeUs(Segment(30_000,60_000),15_000L))
        assertEquals(0L,comparisonTimeUs(null,0L))
    }
    @Test fun historyRejectsUnfinishedExports() {
        assertTrue(isCompletedExportName("SL_123_abcdef12.mp4"))
        assertTrue(isCompletedExportName("SL_123_abcdef12.jpg"))
        assertFalse(isCompletedExportName("pending_SL_123.mp4"))
        assertFalse(isCompletedExportName("retry_123.mp4"))
        assertFalse(isCompletedExportName("SL_123.tmp"))
    }
    @Test fun savingSpaceMayBeNegative() {
        assertEquals(75.0,exportSavings(4000L,1000L)!!,0.01)
        assertEquals(-50.0,exportSavings(1000L,1500L)!!,0.01)
        assertNull(exportSavings(null,1500L))
        assertNull(exportSavings(0L,1500L))
    }
}
