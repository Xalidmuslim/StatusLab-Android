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

class PhotoPresetExportTest {
    @Test fun verticalPresetsActuallyProduceDifferentDimensions() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File(studioExports(context),"preset_"+UUID.randomUUID()+".jpg")
        val outputs=mutableListOf<StudioOutput>();val failures=mutableListOf<String>()
        val bitmap=Bitmap.createBitmap(900,1600,Bitmap.Config.ARGB_8888)
        try {
            val pixels=IntArray(900*1600) { i -> Color.rgb((i%900)*255/899,(i/900)*255/1599,(i%31)*8) }
            bitmap.setPixels(pixels,0,900,0,0,900,1600)
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,98,it)) }
            val uri=FileProvider.getUriForFile(context,context.packageName+".files",file)
            for(preset in listOf(StatusPreset.COMPAT,StatusPreset.AUTO,StatusPreset.DETAIL)) {
                val options=QualityOptions(statusPreset=preset,portrait=true,copyCompatible=false)
                withContext(Dispatchers.Main) {
                    StudioEngine(context).process(StudioRequest(listOf(uri),MediaQualitySettings(photo=options)),{ _,_-> },{outputs.add(it)},{failures.add(it)})
                }
            }
            assertTrue(failures.joinToString(),failures.isEmpty())
            assertEquals(3,outputs.size)
            assertEquals(listOf(Dimensions(720,1280),Dimensions(1080,1920),Dimensions(1440,2560)),outputs.map { Dimensions(it.facts.width,it.facts.height) })
            assertTrue(outputs.all { !it.copied && it.actualJpeg!=null })
            assertTrue(outputs[0].actualJpeg!!<outputs[1].actualJpeg!!)
            assertTrue(outputs[1].actualJpeg!!<outputs[2].actualJpeg!!)
        } finally { bitmap.recycle();file.delete();outputs.forEach { it.file.delete() } }
        Unit
    }
}
