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

class PhotoPassthroughTest {
    @Test fun compatibleJpegRemainsByteIdentical() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File(studioExports(context),"quality_"+UUID.randomUUID()+".jpg")
        val outputs=mutableListOf<StudioOutput>();val failures=mutableListOf<String>()
        val bitmap=Bitmap.createBitmap(301,503,Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.rgb(38,120,92))
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,96,it)) }
            val uri=FileProvider.getUriForFile(context,context.packageName+".files",file)
            withContext(Dispatchers.Main) {
                StudioEngine(context).process(StudioRequest(listOf(uri),MediaQualitySettings(photo=QualityOptions(statusPreset=StatusPreset.AUTO))),{ _,_-> },{outputs.add(it)},{failures.add(it)})
            }
            assertTrue(failures.joinToString(),failures.isEmpty())
            assertEquals(1,outputs.size)
            assertTrue(outputs.single().copied)
            assertArrayEquals(file.readBytes(),outputs.single().file.readBytes())
            assertEquals(301,outputs.single().facts.width)
            assertEquals(503,outputs.single().facts.height)
        } finally { bitmap.recycle();file.delete();outputs.forEach { it.file.delete() } }
        Unit
    }
}
