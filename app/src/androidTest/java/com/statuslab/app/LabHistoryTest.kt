package com.statuslab.app

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class LabHistoryTest {
    @Test fun measurementsArePersistedWithoutMediaUrisAndUpsertedBySessionAndVariant() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("lab_history_test",0)
        prefs.edit().clear().commit()
        val a=LabHistoryEntry("s1","Max","2.26.test","HD-чат → статус","Phone A","Phone B","Реклама",false,0.93,32.0,720,1280,0,1234,false,false,1)
        try {
            val store=LabHistory(prefs)
            assertTrue(store.save(a))
            assertTrue(store.save(a.copy(ssim=0.97,psnr=Double.POSITIVE_INFINITY,date=2)))
            assertTrue(store.save(a.copy(session="s2",route="Прямой статус",date=3)))
            val reopened=LabHistory(prefs).read()
            assertEquals(2,reopened.size)
            assertEquals("s2",reopened.first().session)
            assertEquals(0.97,reopened.last().ssim,0.00001)
            assertTrue(reopened.last().psnr.isInfinite())
            assertEquals("Phone B",reopened.last().receiver)
            assertEquals("Реклама",reopened.last().content)
            assertTrue(LabHistory(prefs).clear())
            assertTrue(LabHistory(prefs).read().isEmpty())
        } finally { prefs.edit().clear().commit() }
    }
}
