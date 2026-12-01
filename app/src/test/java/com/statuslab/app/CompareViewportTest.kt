package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class CompareViewportTest {
    @Test fun pinchKeepsFocalPointStable() {
        val v=CompareViewport().transform(2f,0f,0f,300f,200f,400f,400f,400f,400f)
        assertEquals(2f,v.zoom,0.001f)
        assertEquals(-100f,v.x,0.001f)
        assertEquals(0f,v.y,0.001f)
    }
    @Test fun panIsBoundedAndResetFits() {
        val v=CompareViewport().transform(100f,0f,0f,200f,200f,400f,400f,400f,400f)
        assertEquals(8f,v.zoom,0.001f)
        val p=v.transform(1f,10000f,-10000f,200f,200f,400f,400f,400f,400f)
        assertEquals(1400f,p.x,0.001f)
        assertEquals(-1400f,p.y,0.001f)
        assertEquals(CompareViewport(),p.transform(0.001f,0f,0f,200f,200f,400f,400f,400f,400f))
    }
    @Test fun noPanBeyondUnfilledAxis() {
        val v=CompareViewport().transform(2f,100f,100f,200f,200f,400f,400f,100f,400f)
        assertEquals(0f,v.x,0.001f)
        assertEquals(100f,v.y,0.001f)
    }
}
