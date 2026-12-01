package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class ForegroundTypeTest {
    @Test fun android15And16UseMediaProcessingWithoutMasking() {
        for(api in listOf(35,36,37)) {
            val type=foregroundTypeForSdk(api)
            assertEquals(8192,type)
            assertNotEquals(0,type)
        }
    }
    @Test fun android10Through14UseDataSync() {
        for(api in 29..34) assertEquals(1,foregroundTypeForSdk(api))
    }
    @Test fun android9UsesLegacyOverload() {
        assertNull(foregroundTypeForSdk(28))
    }
}
