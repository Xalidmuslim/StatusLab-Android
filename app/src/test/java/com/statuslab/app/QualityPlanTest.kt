package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class QualityPlanTest {
    private val video = MediaFacts(1080,1920,true,30,3_000_000L,60_000L,"video/avc","audio/mp4a-latm","video/mp4",false)
    @Test fun compatibleOriginalCanPassThrough() {
        assertTrue(planQuality(video, QualityOptions()).copyOriginal)
    }
    @Test fun hdrRequiresEncoding() {
        assertFalse(planQuality(video.copy(hdr=true), QualityOptions()).copyOriginal)
    }
    @Test fun hevcRequiresEncoding() {
        assertFalse(planQuality(video.copy(videoCodec="video/hevc"), QualityOptions()).copyOriginal)
    }
    @Test fun portraitCanvasDisablesCopy() {
        val plan=planQuality(video.copy(width=1920,height=1080), QualityOptions(portrait=true))
        assertEquals(Dimensions(1080,1920),plan.dimensions)
        assertFalse(plan.copyOriginal)
    }
    @Test fun contentProfileChangesBitrate() {
        val source=video.copy(bitrate=12_000_000)
        assertTrue(planQuality(source,QualityOptions(scene=Scene.MOTION)).bitrate>planQuality(source,QualityOptions(scene=Scene.TEXT)).bitrate)
    }
    @Test fun lowResolutionDoesNotUpscale() {
        assertEquals(Dimensions(480,854),planQuality(video.copy(width=480,height=854),QualityOptions()).dimensions)
    }
    @Test fun splitKeepsAllTimeWithoutOverlap() {
        assertEquals(listOf(Segment(0,30000),Segment(30000,60000),Segment(60000,60001)),splitSegments(60001,30))
    }
    @Test fun exactBoundaryNoEmptyClip() {
        assertEquals(listOf(Segment(0,30000)),splitSegments(30000,30))
    }
    @Test fun noSplitKeepsDuration() {
        assertEquals(listOf(Segment(0,60001)),splitSegments(60001,0))
    }
    @Test fun photoHasNoVideoSegments() {
        assertEquals(emptyList<Segment>(),splitSegments(0,30))
    }
    @Test fun jpegCopyDisabledByEnhancement() {
        val image=MediaFacts(1000,1500,false,0,0,0,null,null,"image/jpeg",false)
        assertTrue(planQuality(image,QualityOptions()).copyOriginal)
        assertFalse(planQuality(image,QualityOptions(enhance=true)).copyOriginal)
    }
    @Test fun splitDisablesPassThrough() {
        assertFalse(planQuality(video, QualityOptions(segmentSeconds=30)).copyOriginal)
    }
    @Test fun fallbackKeepsPortraitAndReducesBitrate() {
        val plan=planQuality(video, QualityOptions(portrait=true,scene=Scene.MOTION))
        val fallback=fallbackPlan(plan)
        assertEquals(Dimensions(720,1280),fallback.dimensions)
        assertTrue(fallback.bitrate<=2_000_000)
        assertFalse(fallback.copyOriginal)
    }
}
