package com.statuslab.app

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MediaSourceTest {
    @get:Rule val compose=createComposeRule()
    @Test fun chooserOffersGalleryAndDocumentsAndDoesNotLaunchOnCancel() {
        var picked=""
        compose.setContent {
            StudioTheme(false,false) {
                var open by remember { mutableStateOf(false) }
                Column {
                    Button(onClick={open=true}) { Text("Выбрать") }
                    if(open) MediaSourceDialog(onGallery={picked="gallery";open=false},onDocuments={picked="documents";open=false},onDismiss={open=false})
                }
            }
        }
        compose.onNodeWithText("Выбрать").performClick()
        compose.onNodeWithText("Галерея",substring=false).assertExists()
        compose.onNodeWithText("Файлы",substring=false).assertExists()
        compose.onNodeWithText("Отмена").performClick()
        compose.runOnIdle { assertEquals("",picked) }
        compose.onNodeWithText("Выбрать").performClick()
        compose.onNodeWithText("Галерея",substring=false).performClick()
        compose.runOnIdle { assertEquals("gallery",picked) }
        compose.onNodeWithText("Выбрать").performClick()
        compose.onNodeWithText("Файлы",substring=false).performClick()
        compose.runOnIdle { assertEquals("documents",picked) }
    }
}
