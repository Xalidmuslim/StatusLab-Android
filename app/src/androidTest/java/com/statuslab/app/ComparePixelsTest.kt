package com.statuslab.app

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class ComparePixelsTest {
    @get:Rule val compose=createComposeRule()
    @Test fun endpointsReallyRenderDifferentFilesAndFullscreenKeepsDivider() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=File(studioExports(context),"compare_red_"+UUID.randomUUID()+".jpg")
        val result=File(studioExports(context),"compare_blue_"+UUID.randomUUID()+".jpg")
        val bitmap=Bitmap.createBitmap(640,640,Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.RED)
            source.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,98,it)) }
            bitmap.eraseColor(Color.BLUE)
            result.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,98,it)) }
            val a=FileProvider.getUriForFile(context,context.packageName+".files",source)
            val b=FileProvider.getUriForFile(context,context.packageName+".files",result)
            compose.setContent {
                StudioTheme(false,false) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { ComparePreview(a,b,false) }
                }
            }
            compose.waitUntil(15000) { compose.onAllNodesWithTag("compare-zoom-canvas").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Обычный предпросмотр").assertExists()
            compose.onNodeWithTag("compare-show-original").performScrollTo().performClick()
            fun assertColor(red:Boolean) {
                val image=compose.onNodeWithTag("compare-zoom-canvas").captureToImage().toPixelMap()
                val c=image[image.width/2,image.height/2]
                if(red) assertTrue("Expected original red: $c",c.red>0.8f && c.blue<0.2f)
                else assertTrue("Expected result blue: $c",c.blue>0.8f && c.red<0.2f)
            }
            compose.onNodeWithTag("compare-zoom-canvas").performScrollTo()
            assertColor(true)
            compose.onNodeWithTag("compare-show-result").performScrollTo().performClick()
            compose.onNodeWithTag("compare-zoom-canvas").performScrollTo()
            assertColor(false)
            compose.onNodeWithText("На весь экран").performScrollTo().performClick()
            compose.waitForIdle()
            assertColor(false)
            compose.onNodeWithTag("compare-show-original").performClick()
            assertColor(true)
        } finally { bitmap.recycle();source.delete();result.delete() }
    }
}
