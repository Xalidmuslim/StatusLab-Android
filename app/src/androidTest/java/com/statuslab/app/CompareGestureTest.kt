package com.statuslab.app

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class CompareGestureTest {
    @get:Rule val compose=createComposeRule()
    @Test fun twoFingerPinchZoomsAndResetRestoresView() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val f=File(studioExports(context),"compare_"+UUID.randomUUID()+".jpg")
        val bitmap=Bitmap.createBitmap(800,800,Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.rgb(38,120,92))
            f.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,98,it)) }
            val uri=FileProvider.getUriForFile(context,context.packageName+".files",f)
            compose.setContent {
                StudioTheme(false,false) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { ComparePreview(uri,uri,false) }
                }
            }
            compose.waitUntil(15000) { compose.onAllNodesWithTag("compare-zoom-canvas").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("compare-zoom-label").assertTextEquals("Масштаб 100%")
            compose.onNodeWithTag("compare-zoom-canvas").performTouchInput {
                val c=center
                val d=width*0.12f
                pinch(c-Offset(d,0f),c+Offset(d,0f),c-Offset(2*d,0f),c+Offset(2*d,0f),500)
            }
            compose.onNodeWithTag("compare-zoom-label").assert(!hasText("Масштаб 100%"))
            compose.onNodeWithText("Сбросить").performClick()
            compose.onNodeWithTag("compare-zoom-label").assertTextEquals("Масштаб 100%")
            compose.onNodeWithTag("compare-zoom-canvas").performScrollTo().performTouchInput {
                swipe(start=center,end=Offset(width*0.8f,center.y),durationMillis=400)
            }
            val slider=compose.onNodeWithTag("compare-divider-slider").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
            assertTrue("Divider was not dragged: ${slider.current}",slider.current>0.65f)
            compose.onNodeWithText("На весь экран").performScrollTo().performClick()
            compose.onNodeWithText("Закрыть").assertExists().performClick()
            compose.onNodeWithText("На весь экран").assertExists()
        } finally { bitmap.recycle();f.delete() }
    }
}
