package com.statuslab.app

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class ProjectPersistenceTest {
    @Test fun savedProjectAndInterruptedJobRoundTrip() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("project_test",0)
        prefs.edit().clear().commit()
        val store=ProjectStore(prefs)
        val options=MediaQualitySettings(photo=QualityOptions(statusPreset=StatusPreset.DETAIL,portrait=true,enhance=true,copyCompatible=false,photoMaxEdge=2560,photoJpeg=99),video=QualityOptions(statusPreset=StatusPreset.SMOOTH,segmentSeconds=30,targetMb=20))
        val uris=listOf(Uri.parse("content://example/document/1"))
        try {
            store.save(uris,options)
            assertEquals(uris,store.load().files)
            assertEquals(options,store.load().settings)
            store.markInterrupted(StudioRequest(uris,options))
            assertEquals(uris,store.interrupted()?.files)
            assertEquals(options,store.interrupted()?.settings)
            store.clearInterrupted()
            assertNull(store.interrupted())
        } finally { prefs.edit().clear().commit() }
    }
}
