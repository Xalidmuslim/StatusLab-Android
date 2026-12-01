package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class SegmentAnalysisTest {
    @Test fun sampleTimestampsStayInsideTheActualClip() {
        assertEquals(listOf(30000L,34500L,40500L,49500L,55500L),segmentSampleTimes(30000,30000))
        assertEquals(listOf(900L),segmentSampleTimes(900,200))
    }
    @Test fun adaptiveSceneUsesClipStatisticsAndNeverOverridesManualScene() {
        val input=MediaFacts(1080,1920,true,30,12000000,60000,"video/avc","audio/mp4a-latm","video/mp4",false)
        val o=QualityOptions(statusPreset=StatusPreset.ULTRA,adaptiveSegments=true)
        assertTrue(shouldAnalyzeSegment(input,o,2))
        assertFalse(shouldAnalyzeSegment(input,o.copy(scene=Scene.TEXT),2))
        assertFalse(shouldAnalyzeSegment(input,o.copy(statusPreset=StatusPreset.ORIGINAL),2))
        assertFalse(shouldAnalyzeSegment(input,o,1))
        assertTrue(planQuality(input.copy(motion=0.2),o,30000).bitrate>planQuality(input.copy(motion=0.0),o,30000).bitrate)
    }
}
