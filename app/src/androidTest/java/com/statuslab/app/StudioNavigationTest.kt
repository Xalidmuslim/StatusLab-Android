package com.statuslab.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class StudioNavigationTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()

    @Test fun navigationAndThemeSwitchDoNotLoseHomeActions() {
        compose.onNodeWithText("Новый проект").assertExists()
        compose.onNodeWithText("История",substring=false).performClick()
        compose.onNodeWithText("Временная история · 7 дней").assertExists()
        compose.onNodeWithText("Настройки",substring=false).performClick()
        compose.onNodeWithText("Оформление").assertExists()
        compose.onNodeWithText("Тёмная",substring=false).performClick()
        compose.onNodeWithText("Тёмная",substring=false).assertIsSelected()
        compose.onNodeWithText("Системная",substring=false).performClick()
        compose.onNodeWithText("Главная",substring=false).performClick()
        compose.onNodeWithText("Новый проект").assertExists()
        compose.onNodeWithText("Фото",substring=false).assertExists()
        compose.onNodeWithText("Видео",substring=false).assertExists()
    }
}
