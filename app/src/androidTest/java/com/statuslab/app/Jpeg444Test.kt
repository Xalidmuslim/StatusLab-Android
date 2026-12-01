package com.statuslab.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class Jpeg444Test {
    @Test fun encoderProducesActual444SamplingAndDecodableJpeg() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File(context.cacheDir,"jpeg444_"+UUID.randomUUID()+".jpg")
        val src=Bitmap.createBitmap(96,64,Bitmap.Config.ARGB_8888)
        try {
            for(y in 0 until 64) for(x in 0 until 96)
                src.setPixel(x,y,if(x%2==0) Color.RED else Color.BLUE)
            assertTrue(Jpeg444.available)
            assertTrue(Jpeg444.encode(src,file,98))
            val bytes=file.readBytes()
            assertTrue(bytes.size>100)
            assertEquals(0xff,bytes[0].toInt() and 255)
            assertEquals(0xd8,bytes[1].toInt() and 255)
            var cursor=2;var checked=false
            while(cursor+4<bytes.size) {
                assertEquals(0xff,bytes[cursor].toInt() and 255)
                val marker=bytes[cursor+1].toInt() and 255
                val size=((bytes[cursor+2].toInt() and 255) shl 8) or (bytes[cursor+3].toInt() and 255)
                require(size>=2 && cursor+2+size<=bytes.size)
                if(marker==0xc0 || marker==0xc1 || marker==0xc2) {
                    assertEquals(3,bytes[cursor+9].toInt() and 255)
                    for(i in 0..2) assertEquals("Component sampling",0x11,bytes[cursor+11+3*i].toInt() and 255)
                    checked=true;break
                }
                if(marker==0xda) break
                cursor+=2+size
            }
            assertTrue("SOF sampling not found",checked)
            val decoded=BitmapFactory.decodeFile(file.path)
            assertNotNull(decoded)
            try {
                assertEquals(96,decoded.width);assertEquals(64,decoded.height)
                val red=decoded.getPixel(20,30);val blue=decoded.getPixel(21,30)
                assertTrue(Color.red(red)>220 && Color.blue(red)<40)
                assertTrue(Color.blue(blue)>220 && Color.red(blue)<40)
            } finally { decoded.recycle() }
        } finally { src.recycle();file.delete() }
    }
}
