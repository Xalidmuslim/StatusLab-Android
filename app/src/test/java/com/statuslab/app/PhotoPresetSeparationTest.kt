package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class PhotoPresetSeparationTest {
    private val source=MediaFacts(3000,4000,false,0,0,0,null,null,"image/jpeg",false)
    @Test fun verticalStatusProfilesHaveDistinctCanvasSizes() {
        val sizes=listOf(StatusPreset.COMPAT,StatusPreset.AUTO,StatusPreset.DETAIL).map {
            planQuality(source,QualityOptions(statusPreset=it,portrait=true,copyCompatible=false)).dimensions
        }
        assertEquals(listOf(Dimensions(720,1280),Dimensions(1080,1920),Dimensions(1440,2560)),sizes)
    }
    @Test fun selectedPhotoPresetEncodesUnlessOriginalExplicitlyRequested() {
        val options=QualityOptions(statusPreset=StatusPreset.AUTO,copyCompatible=true)
        val src=source.copy(width=900,height=1200)
        val auto=selectStatusPreset(options,StatusPreset.AUTO,false)
        val detail=selectStatusPreset(options,StatusPreset.DETAIL,false)
        assertFalse(planQuality(src,auto).copyOriginal)
        assertFalse(planQuality(src,detail).copyOriginal)
        assertTrue(planQuality(src,detail).jpeg>planQuality(src,auto).jpeg)
        assertTrue(planQuality(src,detail.copy(copyCompatible=true)).copyOriginal)
    }
    @Test fun videoPresetSelectionDoesNotChangeOtherSettings() {
        val o=QualityOptions(statusPreset=StatusPreset.AUTO,copyCompatible=true,segmentSeconds=30)
        assertEquals(o.copy(statusPreset=StatusPreset.SMOOTH),selectStatusPreset(o,StatusPreset.SMOOTH,true))
    }
}
