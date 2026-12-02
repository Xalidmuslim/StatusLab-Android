package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class MediaQualitySettingsTest {
    private val photo=MediaFacts(1000,1500,false,0,0,0,null,null,"image/jpeg",false)
    private val video=MediaFacts(1080,1920,true,30,3_000_000L,60_000L,"video/avc","audio/mp4a-latm","video/mp4",false)
    @Test fun photoAndVideoProfilesAreIndependent() {
        val settings=MediaQualitySettings(photo=QualityOptions(profile=Profile.DETAIL),video=QualityOptions(profile=Profile.COMPACT))
        assertEquals(96,planQuality(photo,settings.forMedia(false)).jpeg)
        assertEquals(1_500_000,planQuality(video,settings.forMedia(true)).bitrate)
    }
    @Test fun photoEnhancementDoesNotForceVideoEncoding() {
        val settings=MediaQualitySettings(photo=QualityOptions(enhance=true,denoise=true))
        assertFalse(planQuality(photo,settings.forMedia(false)).copyOriginal)
        assertTrue(planQuality(video,settings.forMedia(true)).copyOriginal)
    }
    @Test fun videoClippingDoesNotChangePhotoExport() {
        val settings=MediaQualitySettings(video=QualityOptions(segmentSeconds=30,portrait=true))
        assertTrue(planQuality(photo,settings.forMedia(false)).copyOriginal)
        assertFalse(planQuality(video,settings.forMedia(true)).copyOriginal)
    }
    @Test fun irrelevantControlsAreNormalized() {
        val settings=MediaQualitySettings(photo=QualityOptions(segmentSeconds=30,scene=Scene.MOTION),video=QualityOptions(enhance=true))
        assertEquals(0,settings.forMedia(false).segmentSeconds)
        assertEquals(Scene.AUTO,settings.forMedia(false).scene)
        assertFalse(settings.forMedia(true).enhance)
    }
    @Test fun eachMediaTypeHasItsOwnDescription() {
        assertTrue(profileDescription(Profile.DETAIL,false).contains("JPEG 96%"))
        assertFalse(profileDescription(Profile.DETAIL,false).contains("Мбит"))
        assertTrue(profileDescription(Profile.DETAIL,true).contains("Мбит"))
        assertFalse(profileDescription(Profile.DETAIL,true).contains("JPEG"))
    }
}
