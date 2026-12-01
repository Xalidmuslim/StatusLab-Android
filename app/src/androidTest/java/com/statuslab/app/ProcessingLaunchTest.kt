package com.statuslab.app

import android.content.ComponentName
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import androidx.core.content.FileProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class ProcessingLaunchTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()

    @Test fun actualForegroundServiceProcessesPhotoAndReopensResult() {
        val context=compose.activity
        val file=File(studioExports(context),"launch_"+UUID.randomUUID()+".jpg")
        val bitmap=Bitmap.createBitmap(480,640,Bitmap.Config.ARGB_8888)
        try {
            if(Build.VERSION.SDK_INT>=29) {
                val info=context.packageManager.getServiceInfo(ComponentName(context,StudioService::class.java),0)
                val type=requireNotNull(foregroundTypeForSdk(Build.VERSION.SDK_INT))
                assertEquals(type,info.foregroundServiceType and type)
            }
            bitmap.eraseColor(Color.rgb(30,110,80))
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,96,it)) }
            val uri=FileProvider.getUriForFile(context,context.packageName+".files",file)
            compose.runOnIdle {
                StudioState.start(context,StudioRequest(listOf(uri),MediaQualitySettings(photo=QualityOptions(statusPreset=StatusPreset.AUTO))))
            }
            compose.waitUntil(60_000) { !StudioState.busy && (StudioState.outputs.isNotEmpty() || StudioState.errors.isNotEmpty()) }
            compose.runOnIdle {
                assertTrue(StudioState.errors.joinToString(),StudioState.errors.isEmpty())
                assertEquals(1,StudioState.outputs.size)
                assertTrue(StudioState.outputs.single().file.length()>0)
            }
            compose.onNodeWithTag("studio-list-HOME").performScrollToNode(hasText("Последний результат"))
            compose.onNodeWithText("Последний результат").performClick()
            compose.onNodeWithText("Результат",substring=false).assertExists()
        } finally {
            bitmap.recycle();file.delete()
            compose.runOnIdle {
                if(StudioState.busy) StudioState.cancel(context)
                else {
                    StudioState.outputs.forEach { it.file.delete() }
                    StudioState.outputs=emptyList()
                }
            }
        }
    }
}
