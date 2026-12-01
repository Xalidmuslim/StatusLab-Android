package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class CompareToolsTest {
    @Test fun comparisonRangeUsesRemainingOriginalAndResultLength() {
        assertEquals(1000L,comparisonRangeMs(3000,1000,1000))
        assertEquals(500L,comparisonRangeMs(1500,1000,1000))
        assertEquals(0L,comparisonRangeMs(1000,1000,2000))
    }
    @Test fun identicalEdgesHaveNoLoss() {
        val p=intArrayOf(0,240,0,240)
        assertArrayEquals(IntArray(4),edgeLossMap(p,p,2,2))
    }
    @Test fun flattenedEdgesAreHighlightedButFlatAreasAreNot() {
        val p=intArrayOf(0,240,240,0,240,240)
        val q=IntArray(6){120}
        val m=edgeLossMap(p,q,3,2)
        assertEquals(240,m[0])
        assertEquals(0,m[2])
    }
}
