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

class StudioUiRegressionTest {
    @get:Rule val compose=createComposeRule()

    @Test fun homeProjectActionsStayIndependent() {
        var photo=0;var video=0;var batch=0
        compose.setContent {
            StudioTheme(false,false) {
                StudioHomeProjects(true,{photo++},{video++},{batch++})
            }
        }
        compose.onNodeWithText("Фото").performClick()
        compose.onNodeWithText("Видео").performClick()
        compose.onNodeWithText("Пакетная обработка").performClick()
        compose.runOnIdle { assertEquals(1,photo);assertEquals(1,video);assertEquals(1,batch) }
    }
    @Test fun photoControlsStaySeparateFromVideo() {
        var chosen:QualityOptions?=null
        compose.setContent {
            StudioTheme(false,false) {
                var options by remember { mutableStateOf(QualityOptions()) }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    MediaSettingsPanel(false,options,true,null) { options=it;chosen=it }
                }
            }
        }
        compose.onNodeWithText("Разрешение и качество JPEG").assertExists()
        compose.onNodeWithText("Разрешение и битрейт").assertDoesNotExist()
        compose.onNodeWithText("Мягкая резкость фото").assertDoesNotExist()
        compose.onNodeWithText("Детализация",substring=false).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(Profile.DETAIL,chosen?.profile) }
        compose.onNodeWithText("Расширенные настройки").performScrollTo().performClick()
        compose.onNodeWithText("Мягкая резкость фото").assertExists()
        compose.onNodeWithText("Нарезка видео").assertDoesNotExist()
    }
    @Test fun darkVideoPanelRetainsClippingControls() {
        var chosen:QualityOptions?=null
        compose.setContent {
            StudioTheme(true,false) {
                var options by remember { mutableStateOf(QualityOptions()) }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    MediaSettingsPanel(true,options,true,null) { options=it;chosen=it }
                }
            }
        }
        compose.onNodeWithText("Разрешение и битрейт").assertExists()
        compose.onNodeWithText("Разрешение и качество JPEG").assertDoesNotExist()
        compose.onNodeWithText("Расширенные настройки").performScrollTo().performClick()
        compose.onNodeWithText("Нарезка видео").assertExists()
        compose.onNodeWithText("Мягкая резкость фото").assertDoesNotExist()
        compose.onNodeWithText("60 сек.").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(60,chosen?.segmentSeconds) }
    }
}
