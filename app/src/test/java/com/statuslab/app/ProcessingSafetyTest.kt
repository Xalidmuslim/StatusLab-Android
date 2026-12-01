package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.CancellationException

class ProcessingSafetyTest {
    @Test fun startupSecurityErrorBecomesVisibleFailure() {
        val result=guardForegroundStart { throw SecurityException("service denied") }
        assertNotNull(result)
        assertTrue(result!!.contains("service denied"))
    }
    @Test fun successfulForegroundStartHasNoError() {
        assertNull(guardForegroundStart {})
    }
    @Test fun cancellationIsNotACodecRetry() {
        assertFalse(isRecoverableCodecError(CancellationException("cancelled")))
        assertTrue(isRecoverableCodecError(IllegalStateException("codec")))
        assertTrue(isRecoverableCodecError(IllegalArgumentException("unsupported")))
        assertFalse(isRecoverableCodecError(SecurityException("permission")))
    }
    @Test fun safePlanRemovesNewEncoderOptions() {
        val plan=QualityPlan(Dimensions(1080,1920),3_500_000,0,false,Scene.MOTION,true,60,128000,2f,15_000_000L)
        val safe=safeCodecPlan(plan)
        assertEquals(Dimensions(720,1280),safe.dimensions)
        assertTrue(safe.bitrate<=2_000_000)
        assertEquals(0,safe.frameCap)
        assertEquals(0,safe.audioBitrate)
        assertEquals(0f,safe.keyframeSeconds,0f)
        assertTrue(safe.toneMap)
    }
}
