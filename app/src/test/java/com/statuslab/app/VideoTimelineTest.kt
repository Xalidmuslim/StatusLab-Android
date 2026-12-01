package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class VideoTimelineTest {
    @Test fun audioPaddingCannotCreateAThirdVideoClip() {
        val duration=videoTimelineDurationMs(2022,2_000_000L)
        assertEquals(2000L,duration)
        assertEquals(listOf(Segment(0,1000),Segment(1000,2000)),splitSegments(duration,1))
    }
    @Test fun genuineVideoTailIsPreserved() {
        assertEquals(listOf(Segment(0,1000),Segment(1000,2000),Segment(2000,2035)),
            splitSegments(videoTimelineDurationMs(2050,2_035_000L),1))
    }
    @Test fun missingOrInvalidVideoTrackDurationUsesContainer() {
        assertEquals(2022L,videoTimelineDurationMs(2022,null))
        assertEquals(2022L,videoTimelineDurationMs(2022,-1L))
        assertEquals(2022L,videoTimelineDurationMs(2022,0L))
    }
    @Test fun trackDurationCannotExtendBeyondContainerTimeline() {
        assertEquals(2000L,videoTimelineDurationMs(2000,2_001_000L))
        assertEquals(2000L,videoTimelineDurationMs(2022,2_000_999L))
    }
}
