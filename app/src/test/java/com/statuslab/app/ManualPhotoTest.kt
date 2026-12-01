package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class ManualPhotoTest {
    private val source=MediaFacts(3000,4000,false,0,0,0,null,null,"image/jpeg",false)
    @Test fun customSettingsActuallyOverrideProfile() {
        val options=QualityOptions(statusPreset=StatusPreset.AUTO,photoMaxEdge=2560,photoJpeg=99)
        val p=planQuality(source,options)
        assertEquals(Dimensions(1920,2560),p.dimensions)
        assertEquals(99,p.jpeg)
        assertEquals(99,p.minJpeg)
        assertEquals(0L,p.jpegTargetBytes)
        assertFalse(p.copyOriginal)
    }
    @Test fun customPortraitKeepsAspect() {
        val p=planQuality(source,QualityOptions(statusPreset=StatusPreset.DETAIL,portrait=true,photoMaxEdge=1600))
        assertEquals(Dimensions(900,1600),p.dimensions)
    }
    @Test fun customJpegNeverAccidentallyCopiesOriginal() {
        val p=planQuality(source.copy(width=301,height=503),QualityOptions(statusPreset=StatusPreset.AUTO,photoJpeg=95))
        assertFalse(p.copyOriginal)
        assertEquals(Dimensions(301,503),p.dimensions)
        assertEquals(95,p.jpeg)
    }
    @Test fun previewMemoryCapPreservesHighResolutionOnCapablePhones() {
        assertEquals(1920,comparisonPhotoEdge(true,256))
        assertEquals(1920,comparisonPhotoEdge(false,128))
        assertEquals(2560,comparisonPhotoEdge(false,256))
    }
}
