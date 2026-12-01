package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class WhatsAppAdaptiveTest {
    private val video=MediaFacts(1080,1920,true,60,8_000_000L,60_000L,"video/avc","audio/mp4a-latm","video/mp4",false)
    private val photo=MediaFacts(1080,1920,false,0,0,0,null,null,"image/jpeg",false)
    @Test fun durationChangesBudget() {
        assertTrue(videoBudget(15,30000,128000)>videoBudget(15,60000,128000))
        assertEquals(3_672_000,videoBudget(15,30000,128000))
    }
    @Test fun segmentedBudgetUsesSegmentLength() {
        val options=QualityOptions(statusPreset=StatusPreset.DETAIL,segmentSeconds=30)
        val a=planQuality(video,options,30000)
        val b=planQuality(video,options,60000)
        assertTrue(a.bitrate>b.bitrate)
    }
    @Test fun compatibilityLimitsResolutionAndFrames() {
        val p=planQuality(video,QualityOptions(statusPreset=StatusPreset.COMPAT))
        assertEquals(Dimensions(720,1280),p.dimensions)
        assertEquals(30,p.frameCap)
        assertEquals(96000,p.audioBitrate)
        assertFalse(p.copyOriginal)
    }
    @Test fun smoothDoesNotInventFrames() {
        val p=planQuality(video.copy(fps=24),QualityOptions(statusPreset=StatusPreset.SMOOTH))
        assertEquals(24,p.frameCap)
        assertEquals(60,planQuality(video,QualityOptions(statusPreset=StatusPreset.SMOOTH)).frameCap)
    }
    @Test fun jpegDependsOnContent() {
        val text=planQuality(photo,QualityOptions(statusPreset=StatusPreset.AUTO,scene=Scene.TEXT))
        val detail=planQuality(photo,QualityOptions(statusPreset=StatusPreset.AUTO,scene=Scene.DETAIL))
        assertTrue(text.jpeg>detail.jpeg)
        assertTrue(text.jpegTargetBytes>0L)
    }
    @Test fun sizeRetryReducesBitrate() {
        val plan=planQuality(video,QualityOptions(statusPreset=StatusPreset.DETAIL))
        val retry=retryForSize(plan,20_000_000,15_000_000)
        assertTrue(retry.bitrate<plan.bitrate)
        assertEquals(plan.frameCap,retry.frameCap)
    }
    @Test fun legacyRemainsUnchanged() {
        val p=planQuality(video,QualityOptions(profile=Profile.DETAIL))
        assertEquals(6_000_000,p.bitrate)
        assertEquals(0,p.frameCap)
        assertEquals(0L,p.videoTargetBytes)
    }
    @Test fun identicalPixelsHavePerfectSimilarity() {
        val p=IntArray(64){it*4}
        val m=compareLuma(p,p,8,8)
        assertEquals(1.0,m.ssim,1e-8)
        assertTrue(m.psnr.isInfinite())
    }
    @Test fun distortedPixelsHaveLowerSimilarity() {
        val a=IntArray(64){it*4};val b=IntArray(64){255-a[it]}
        val m=compareLuma(a,b,8,8)
        assertTrue(m.ssim<0.5)
        assertTrue(m.psnr<20.0)
    }
    @Test fun calibrationRequiresComparableVariants() {
        val a=TrialScore(StatusPreset.COMPAT,0.93,32.0,1000)
        val b=TrialScore(StatusPreset.DETAIL,0.97,35.0,2000)
        assertNull(bestTrial(listOf(a)))
        assertNull(bestTrial(listOf(a,a)))
        assertEquals(b,bestTrial(listOf(a,b)))
    }
    @Test fun squareAndFourThreeFitBothResolutionLimits() {
        assertEquals(Dimensions(1080,1080),fitStatusDimensions(2160,2160,1920))
        assertEquals(Dimensions(1440,1080),fitStatusDimensions(4000,3000,1920))
        assertEquals(Dimensions(480,854),fitStatusDimensions(480,854,1920))
    }
    @Test fun pooledPsnrCountsPerfectFrames() {
        val result=aggregateLumaMetrics(listOf(LumaMetrics(1.0,Double.POSITIVE_INFINITY),LumaMetrics(0.8,20.0)))
        assertEquals(0.9,result.ssim,1e-8)
        assertEquals(23.0103,result.psnr,0.001)
    }
    @Test fun labVariantsDependOnType() {
        assertFalse(labPresets(false).contains(StatusPreset.SMOOTH))
        assertTrue(labPresets(true).contains(StatusPreset.SMOOTH))
    }
}
