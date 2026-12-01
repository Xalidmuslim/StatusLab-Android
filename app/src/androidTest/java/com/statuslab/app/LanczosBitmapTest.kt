package com.statuslab.app

import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LanczosBitmapTest {
    @Test fun flatImageKeepsColorAndTransparency() = runBlocking {
        val source=Bitmap.createBitmap(19,13,Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.argb(128,80,120,160))
        val out=lanczosResize(source,7,5)
        try {
            assertEquals(7,out.width);assertEquals(5,out.height)
            val expected=source.getPixel(0,0)
            for(y in 0 until out.height) for(x in 0 until out.width) {
                val p=out.getPixel(x,y)
                assertEquals(Color.alpha(expected),Color.alpha(p))
                assertTrue(kotlin.math.abs(Color.red(expected)-Color.red(p))<=2)
                assertTrue(kotlin.math.abs(Color.green(expected)-Color.green(p))<=2)
                assertTrue(kotlin.math.abs(Color.blue(expected)-Color.blue(p))<=2)
            }
        } finally { out.recycle();source.recycle() }
        Unit
    }
    @Test fun alternatingStripesAreAntialiasedWhenDownsampled() = runBlocking {
        val src=Bitmap.createBitmap(32,16,Bitmap.Config.ARGB_8888)
        for(y in 0 until 16) for(x in 0 until 32) src.setPixel(x,y,if(x%2==0) Color.WHITE else Color.BLACK)
        val out=lanczosResize(src,8,4)
        try { assertTrue(Color.red(out.getPixel(4,2)) in 110..145) }
        finally { out.recycle();src.recycle() }
        Unit
    }
}
