package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class LanczosTest {
    @Test fun normalizedKernelDoesNotChangeFlatColor() {
        for(tap in lanczosAxis(19,7)) {
            assertEquals(1.0,tap.weights.sumOf { it.toDouble() },0.00001)
            assertTrue(tap.first>=0 && tap.first+tap.weights.size<=19)
        }
    }
    @Test fun oneToOneKernelIsIdentity() {
        val taps=lanczosAxis(8,8)
        taps.forEachIndexed { index,tap ->
            assertEquals(index,tap.first)
            assertArrayEquals(floatArrayOf(1f),tap.weights,0.00001f)
        }
    }
    @Test fun onlyDownscalingAndSafeSourceEdge() {
        assertEquals(4096,professionalDecodeEdge(false,512))
        assertEquals(3072,professionalDecodeEdge(false,256))
        assertEquals(2048,professionalDecodeEdge(true,128))
    }
}
