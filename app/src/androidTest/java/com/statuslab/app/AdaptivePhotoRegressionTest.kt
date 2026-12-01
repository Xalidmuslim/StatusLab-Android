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

class AdaptivePhotoRegressionTest {
    @Test fun realPhotoExportAndReceivedMetrics() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File(studioExports(context),"test_"+UUID.randomUUID()+".jpg")
        val outputs=mutableListOf<StudioOutput>();val failures=mutableListOf<String>()
        val bitmap=Bitmap.createBitmap(320,480,Bitmap.Config.ARGB_8888)
        try {
            val pixels=IntArray(320*480) { i -> Color.rgb((i%320)*255/319,(i/320)*255/479,((i%320)/16%2)*180) }
            bitmap.setPixels(pixels,0,320,0,0,320,480)
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,98,it)) }
            val uri=FileProvider.getUriForFile(context,context.packageName+".files",file)
            withContext(Dispatchers.Main) {
                StudioEngine(context).process(StudioRequest(listOf(uri),MediaQualitySettings(),LabRequest("test","test-version","Прямой статус")),{ _,_-> },{outputs.add(it)},{failures.add(it)})
            }
            assertTrue(failures.joinToString(),failures.isEmpty())
            assertEquals(3,outputs.size)
            assertEquals(3,outputs.mapNotNull { it.trial?.preset }.distinct().size)
            val control=measureControl(context,outputs.first(),uri)
            assertEquals("test",control.session)
            assertEquals(1.0,control.metrics.ssim,0.00001)
            assertTrue(control.byteIdentical)
            assertEquals(0.0,control.detailColor.chromaMae,0.00001)
            assertNull(bestAgainstControl(listOf(TrialScore(StatusPreset.COMPAT,0.98,30.0,100),TrialScore(StatusPreset.DETAIL,0.99,35.0,200)),control.metrics.ssim))
            for(out in outputs) {
                assertTrue(out.file.length()>0)
                assertEquals(320,out.facts.width);assertEquals(480,out.facts.height)
                val received=FileProvider.getUriForFile(context,context.packageName+".files",out.file)
                val measured=measureTrial(context,out,received)
                assertEquals(1.0,measured.exportMetrics.ssim,0.00001)
                assertTrue(measured.exportMetrics.psnr.isInfinite())
                assertTrue(measured.exportIdentical)
                assertEquals(1,measured.sampleCount)
            }
        } finally { bitmap.recycle();file.delete();outputs.forEach { it.file.delete() } }
        Unit
    }
}
