package com.statuslab.app

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class NamedLibraryTest {
    @Test fun namedPresetAndProjectSurviveStoreRecreation() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("named_library_test",0)
        prefs.edit().clear().commit()
        val settings=defaultStudioSettings().copy(photo=QualityOptions(portrait=true,photoFill=true,photoX=0.25f,photoY=0.75f,photoBackground=PhotoBackground.BLACK))
        val uris=listOf(Uri.parse("content://example/document/1"))
        try {
            val store=NamedLibrary(prefs)
            assertTrue(store.savePreset("Реклама",settings))
            assertTrue(store.saveProject("Объект",uris,settings))
            val reopened=NamedLibrary(prefs)
            assertEquals(settings,reopened.presets().single().settings)
            assertEquals(uris,reopened.projects().single().files)
            assertEquals(settings,reopened.projects().single().settings)
            assertTrue(reopened.retains(uris.single()))
            assertTrue(reopened.deleteProject(reopened.projects().single().id))
            assertFalse(reopened.retains(uris.single()))
            assertTrue(reopened.deletePreset(reopened.presets().single().id))
            assertTrue(reopened.presets().isEmpty())
        } finally { prefs.edit().clear().commit() }
    }
}
