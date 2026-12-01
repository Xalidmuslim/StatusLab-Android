package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class PhotoCompareQualityTest {
    @Test fun identicalRgbPixelsReportNoDifference() {
        val p=intArrayOf(0xff001122.toInt(),0xffabcdee.toInt())
        val m=compareRgbPixels(p,p)
        assertEquals(0.0,m.meanAbsoluteError,1e-8)
        assertEquals(0.0,m.changedFraction,1e-8)
    }
    @Test fun colorDifferencesAreNotLostInLumaOnlyComparison() {
        val a=intArrayOf(0xffff0000.toInt(),0xff888888.toInt())
        val b=intArrayOf(0xff008300.toInt(),0xff888888.toInt())
        val m=compareRgbPixels(a,b)
        assertEquals(0.5,m.changedFraction,1e-8)
        assertEquals(386.0/6,m.meanAbsoluteError,1e-8)
    }
    @Test fun detailPreviewIsBoundedByMemoryClass() {
        assertEquals(1920,detailedComparisonEdge(true,512))
        assertEquals(1920,detailedComparisonEdge(false,128))
        assertEquals(3072,detailedComparisonEdge(false,192))
        assertEquals(4096,detailedComparisonEdge(false,256))
        assertEquals(5120,detailedComparisonEdge(false,512))
    }
}
