package com.statuslab.app

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class ExportHistoryTest {
    @Test fun completedExportRetainsItsOriginalAndSettings() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val directory=File(context.cacheDir,"test_meta_"+UUID.randomUUID())
        val export=File(directory,"SL_test.mp4")
        directory.mkdirs();export.writeBytes(byteArrayOf(1))
        val original=Uri.parse("content://example/document/23")
        val settings=defaultStudioSettings().copy(video=QualityOptions(segmentSeconds=30,statusPreset=StatusPreset.COMPAT))
        try {
            val store=ExportHistory(context,directory)
            assertTrue(store.save(export,original,settings,Segment(30000,60000)))
            val restored=ExportHistory(context,directory).load(export)
            assertEquals(original,restored?.original)
            assertEquals(settings,restored?.settings)
            assertEquals(Segment(30000,60000),restored?.segment)
            assertTrue(store.retains(original))
            export.delete();store.prune(listOf(export))
            assertNull(store.load(export))
            assertFalse(store.retains(original))
        } finally { directory.deleteRecursively() }
    }
}
