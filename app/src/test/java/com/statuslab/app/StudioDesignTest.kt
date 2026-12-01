package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class StudioDesignTest {
    @Test fun explicitThemeOverridesSystem() {
        assertFalse(StudioThemeMode.LIGHT.isDark(true))
        assertTrue(StudioThemeMode.DARK.isDark(false))
        assertTrue(StudioThemeMode.SYSTEM.isDark(true))
        assertFalse(StudioThemeMode.SYSTEM.isDark(false))
    }
    @Test fun invalidThemePreferenceUsesSystem() {
        assertEquals(StudioThemeMode.SYSTEM, StudioThemeMode.fromSaved("invalid"))
        assertEquals(StudioThemeMode.SYSTEM, StudioThemeMode.fromSaved(null))
        assertEquals(StudioThemeMode.DARK, StudioThemeMode.fromSaved("DARK"))
    }
    @Test fun selectionActionNamesMatchMedia() {
        assertEquals("Обработать фото · 2", processingActionLabel(listOf(false,false)))
        assertEquals("Обработать видео · 1", processingActionLabel(listOf(true)))
        assertEquals("Обработать все · 3", processingActionLabel(listOf(false,true,true)))
    }
    @Test fun incompleteSelectionCannotStart() {
        assertFalse(canProcessSelection(false,2,listOf(true)))
        assertFalse(canProcessSelection(false,1,null))
        assertFalse(canProcessSelection(false,0,emptyList()))
        assertFalse(canProcessSelection(true,1,listOf(false)))
        assertTrue(canProcessSelection(false,2,listOf(true,false)))
    }
    @Test fun resultsOpenOnlyAfterEditorCompletes() {
        assertEquals(StudioPage.RESULT, afterProcessing(StudioPage.EDITOR, true, false, 1))
        assertEquals(StudioPage.EDITOR, afterProcessing(StudioPage.EDITOR, true, false, 0))
        assertEquals(StudioPage.EDITOR, afterProcessing(StudioPage.EDITOR, true, true, 1))
        assertEquals(StudioPage.HOME, afterProcessing(StudioPage.HOME, true, false, 1))
    }
    @Test fun themeTextAndActionContrast() {
        for(dark in listOf(false,true)) {
            val p=studioPalette(dark)
            assertTrue(contrastRatio(p.ink,p.background)>=4.5)
            assertTrue(contrastRatio(p.muted,p.background)>=4.5)
            assertTrue(contrastRatio(p.onPrimary,p.primary)>=4.5)
            assertTrue(contrastRatio(p.heroInk,p.hero)>=4.5)
            assertTrue(contrastRatio(p.heroMuted,p.hero)>=4.5)
        }
    }
}
