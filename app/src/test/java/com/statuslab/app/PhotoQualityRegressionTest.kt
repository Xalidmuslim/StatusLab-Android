package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class PhotoQualityRegressionTest {
    private val photo=MediaFacts(3000,4000,false,0,0,0,null,null,"image/jpeg",false)
    @Test fun autoPreservesDetailRatherThanChasingSmallFile() {
        val p=planQuality(photo,QualityOptions(statusPreset=StatusPreset.AUTO,scene=Scene.DETAIL))
        assertEquals(Dimensions(1440,1920),p.dimensions)
        assertTrue(p.jpeg>=96)
        assertTrue(p.minJpeg>=94)
        assertTrue(p.jpegTargetBytes>=2_000_000L)
    }
    @Test fun detailKeepsMorePixelsAndNeverReducesJpegForSize() {
        val p=planQuality(photo,QualityOptions(statusPreset=StatusPreset.DETAIL))
        assertEquals(Dimensions(1920,2560),p.dimensions)
        assertTrue(p.jpeg>=98)
        assertEquals(0L,p.jpegTargetBytes)
    }
    @Test fun compatibleJpegCanBeCopiedWithoutAnotherGenerationOfLoss() {
        val src=photo.copy(width=1081,height=1920)
        val options=QualityOptions(statusPreset=StatusPreset.AUTO)
        val p=planQuality(src,options)
        assertEquals(Dimensions(1081,1920),p.dimensions)
        assertTrue(p.copyOriginal)
        assertFalse(planQuality(src,options.copy(copyCompatible=false)).copyOriginal)
        assertFalse(planQuality(src,options.copy(enhance=true)).copyOriginal)
        assertFalse(planQuality(src,options.copy(portrait=true)).copyOriginal)
        assertFalse(planQuality(src.copy(mime="image/png"),options).copyOriginal)
    }
    @Test fun textHasHighQualityFloorEvenInCompactMode() {
        val p=planQuality(photo,QualityOptions(statusPreset=StatusPreset.COMPAT,scene=Scene.TEXT))
        assertEquals(Dimensions(1200,1600),p.dimensions)
        assertTrue(p.minJpeg>=93)
    }
    @Test fun portraitRemainsStatusSizeAndDoesNotUpscaleSmallPhoto() {
        val p=planQuality(photo,QualityOptions(statusPreset=StatusPreset.DETAIL,portrait=true))
        assertEquals(Dimensions(1440,2560),p.dimensions)
        assertEquals(Dimensions(301,503),fitPhotoDimensions(301,503,1920))
    }
}
