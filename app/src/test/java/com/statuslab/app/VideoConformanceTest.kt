package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class VideoConformanceTest {
    private val source=MediaFacts(1080,1920,true,60,8_000_000L,60_000L,"video/avc","audio/mp4a-latm","video/mp4",false)
    private val plan=planQuality(source,QualityOptions(statusPreset=StatusPreset.COMPAT),30_000L)
    private val correct=source.copy(width=720,height=1280,fps=30,durationMs=30_000)
    @Test fun matchingOutputHasNoWarnings() {
        assertTrue(videoConformance(source,correct,plan,Segment(0,30_000)).isEmpty())
    }
    @Test fun unexpectedResolutionFpsCodecAudioAndDurationAreReported() {
        val wrong=correct.copy(width=480,height=854,fps=60,videoCodec="video/hevc",audioCodec=null,durationMs=25_000)
        assertEquals(5,videoConformance(source,wrong,plan,Segment(0,30_000)).size)
    }
    @Test fun hdrThatWasNotToneMappedIsReported() {
        assertTrue(videoConformance(source.copy(hdr=true),correct.copy(hdr=true),plan.copy(toneMap=true),Segment(0,30_000)).any { it.contains("HDR") })
    }
}
