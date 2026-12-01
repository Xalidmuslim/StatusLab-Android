package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class UltraQualityTest {
    private val video=MediaFacts(1080,1920,true,60,20_000_000,90000,"video/avc","audio/mp4a-latm","video/mp4",false)
    private val photo=MediaFacts(3000,4000,false,0,0,0,null,null,"image/jpeg",false)
    @Test fun ultraVideoDoesNotReduceResolutionForArbitrarySizeLimit() {
        val p=planQuality(video,QualityOptions(statusPreset=StatusPreset.ULTRA,targetMb=5))
        assertEquals(Dimensions(1080,1920),p.dimensions)
        assertTrue(p.bitrate>=6_000_000)
        assertEquals(0L,p.videoTargetBytes)
        assertEquals(30,p.frameCap)
    }
    @Test fun maxVideoSupports4kWithoutUpscaling() {
        val p=planQuality(video.copy(width=2160,height=3840),QualityOptions(statusPreset=StatusPreset.MAX))
        assertEquals(Dimensions(2160,3840),p.dimensions)
        assertEquals(60,p.frameCap)
        assertEquals(0L,p.videoTargetBytes)
        assertEquals(Dimensions(1080,1920),planQuality(video,QualityOptions(statusPreset=StatusPreset.MAX)).dimensions)
    }
    @Test fun maximumPhotoAndPngHaveNoJpegSizeTarget() {
        val p=planQuality(photo,QualityOptions(statusPreset=StatusPreset.MAX))
        assertEquals(Dimensions(2880,3840),p.dimensions)
        assertEquals(100,p.jpeg)
        assertEquals(0L,p.jpegTargetBytes)
        val png=planQuality(photo,QualityOptions(statusPreset=StatusPreset.LOSSLESS))
        assertTrue(png.png)
        assertEquals("png",exportExtension(photo,png))
    }
    @Test fun originalKeepsNativeDimensionsAndDisablesEditing() {
        val o=selectStatusPreset(QualityOptions(portrait=true,segmentSeconds=30,enhance=true,denoise=true),StatusPreset.ORIGINAL,true)
        assertFalse(o.portrait);assertFalse(o.denoise);assertEquals(0,o.segmentSeconds)
        val p=planQuality(video,o)
        assertTrue(p.copyOriginal);assertEquals(Dimensions(1080,1920),p.dimensions)
        assertEquals("mp4",exportExtension(video,p))
    }
    @Test fun originalDoesNotRelabelUnsupportedMedia() {
        val f=photo.copy(mime="image/png")
        assertEquals("png",exportExtension(f,planQuality(f,QualityOptions(statusPreset=StatusPreset.ORIGINAL))))
        val heic=photo.copy(mime="image/heic")
        assertNull(exportExtension(heic,planQuality(heic,QualityOptions(statusPreset=StatusPreset.ORIGINAL))))
    }
    @Test fun expandedLabHasExperimentalModesButLegacySetStaysThree() {
        assertEquals(3,labPresets(false).size)
        assertTrue(labPresets(false,true).contains(StatusPreset.LOSSLESS))
        assertTrue(labPresets(true,true).contains(StatusPreset.ULTRA))
        assertFalse(labPresets(true,true).contains(StatusPreset.LOSSLESS))
        assertFalse(labPresets(false,true).contains(StatusPreset.ORIGINAL))
    }
    @Test fun sha256KnownVector() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",sha256Stream("abc".byteInputStream()))
    }

    @Test fun smartCopyPreservesCompatibleTrackParameters() {
        val options=selectStatusPreset(QualityOptions(portrait=true,denoise=true,segmentSeconds=90),StatusPreset.SMART_COPY,true)
        assertFalse(options.portrait);assertFalse(options.denoise);assertEquals(90,options.segmentSeconds)
        val p=planQuality(video,options,30000)
        assertTrue(p.smartCopy);assertFalse(p.copyOriginal);assertEquals(Dimensions(1080,1920),p.dimensions)
        assertEquals(0,p.frameCap);assertEquals(0L,p.videoTargetBytes)
        assertTrue(smartCopyEligible(video));assertFalse(smartCopyEligible(video.copy(hdr=true)))
        assertFalse(smartCopyEligible(video.copy(videoCodec="video/hevc")))
    }
}
