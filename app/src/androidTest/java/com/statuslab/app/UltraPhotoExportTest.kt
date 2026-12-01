package com.statuslab.app

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class UltraPhotoExportTest {
    @Test fun originalPngIsByteIdenticalAndPngModeWritesValidPng() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File(studioExports(context),"ultra_"+UUID.randomUUID()+".png")
        val bitmap=Bitmap.createBitmap(320,480,Bitmap.Config.ARGB_8888)
        val results=mutableListOf<StudioOutput>();val failures=mutableListOf<String>()
        try {
            bitmap.eraseColor(Color.rgb(38,120,92))
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
            val uri=FileProvider.getUriForFile(context,context.packageName+".files",file)
            for(preset in listOf(StatusPreset.ORIGINAL,StatusPreset.LOSSLESS)) {
                val options=QualityOptions(statusPreset=preset,copyCompatible=false)
                withContext(Dispatchers.Main) {
                    StudioEngine(context).process(StudioRequest(listOf(uri),MediaQualitySettings(photo=options)),{ _,_-> },{results.add(it)},{failures.add(it)})
                }
            }
            assertTrue(failures.joinToString(),failures.isEmpty())
            assertEquals(2,results.size)
            assertTrue(results[0].copied)
            assertArrayEquals(file.readBytes(),results[0].file.readBytes())
            assertFalse(results[1].copied)
            results.forEach {
                assertEquals("image/png",it.mime)
                assertEquals("png",it.file.extension)
                assertNull(it.actualJpeg)
                assertTrue(isCompletedExportName(it.file.name))
                assertEquals(320,it.facts.width);assertEquals(480,it.facts.height)
                val decoded=android.graphics.BitmapFactory.decodeFile(it.file.path)
                assertNotNull(decoded)
                assertEquals(Color.rgb(38,120,92),decoded.getPixel(100,100))
                decoded.recycle()
            }
        } finally { bitmap.recycle();file.delete();results.forEach { it.file.delete() } }
        Unit
    }
}
