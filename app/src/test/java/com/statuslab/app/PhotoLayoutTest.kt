package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class PhotoLayoutTest {
    @Test fun fitPreservesAspectAndDoesNotUpscale() {
        val r=photoPlacement(200,100,720,1280,false,0.5f,0.5f)
        assertEquals(200f,r.right-r.left,0.001f)
        assertEquals(100f,r.bottom-r.top,0.001f)
        assertEquals(260f,r.left,0.001f)
        assertEquals(590f,r.top,0.001f)
    }
    @Test fun fitPositionCanMoveWithinBlankCanvas() {
        val r=photoPlacement(200,100,720,1280,false,1f,0f)
        assertEquals(520f,r.left,0.001f)
        assertEquals(0f,r.top,0.001f)
    }
    @Test fun fillCropCoversCanvasAndPanChangesVisibleRegion() {
        val a=photoPlacement(1600,900,720,1280,true,0f,0.5f)
        val b=photoPlacement(1600,900,720,1280,true,1f,0.5f)
        assertEquals(0f,a.left,0.01f)
        assertEquals(720f,b.right,0.01f)
        assertTrue(a.right>=720f && b.left<0f)
        assertEquals(1280f,a.bottom-a.top,0.01f)
    }
    @Test fun invalidAlignmentIsCenteredAndBounded() {
        val r=photoPlacement(200,100,720,1280,false,Float.NaN,3f)
        assertEquals(260f,r.left,0.001f)
        assertEquals(1280f,r.bottom,0.001f)
    }
}
