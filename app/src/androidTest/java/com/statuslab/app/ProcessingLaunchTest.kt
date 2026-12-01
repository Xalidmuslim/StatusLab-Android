package com.statuslab.app

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.content.FileProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class ProcessingLaunchTest {
    @get:Rule val compose=createComposeRule()

    @Test fun actualForegroundServiceProcessesPhotoAndReopensResult() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File(studioExports(context),"launch_"+UUID.randomUUID()+".jpg")
        val bitmap=Bitmap.createBitmap(480,640,Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.rgb(30,110,80))
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,96,it)) }
            val uri=FileProvider.getUriForFile(context,context.packageName+".files",file)
            compose.setContent {
                StudioTheme(false,false) {
                    StudioScreen(StudioThemeMode.LIGHT,{},false,{},listOf(uri))
                }
            }
            compose.waitUntil(15_000) { compose.onAllNodesWithText("Обработать фото · 1").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Обработать фото · 1").assertIsEnabled().performClick()
            compose.waitUntil(60_000) { !StudioState.busy && (StudioState.outputs.isNotEmpty() || StudioState.errors.isNotEmpty()) }
            compose.runOnIdle {
                assertTrue(StudioState.errors.joinToString(),StudioState.errors.isEmpty())
                assertEquals(1,StudioState.outputs.size)
                assertTrue(StudioState.outputs.single().file.length()>0)
            }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Результат",substring=false).fetchSemanticsNodes().isNotEmpty() }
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
