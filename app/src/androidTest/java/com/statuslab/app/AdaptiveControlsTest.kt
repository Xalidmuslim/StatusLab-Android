package com.statuslab.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AdaptiveControlsTest {
    @get:Rule val compose=createComposeRule()
    @Test fun videoPresetCanBeSelectedWithoutPhotoControls() {
        var chosen:QualityOptions?=null
        compose.setContent {
            StudioTheme(true,false) {
                var options by remember { mutableStateOf(QualityOptions(statusPreset=StatusPreset.AUTO)) }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    MediaSettingsPanel(true,options,true,null) { options=it;chosen=it }
                }
            }
        }
        compose.onNodeWithText("WhatsApp Adaptive").assertExists()
        compose.onNodeWithText("Плавность",substring=false).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(StatusPreset.SMOOTH,chosen?.statusPreset) }
        compose.onNodeWithText("Целевой размер: 15 МБ на фрагмент").assertExists()
        compose.onNodeWithText("Разрешение и качество JPEG").assertDoesNotExist()
    }
}
