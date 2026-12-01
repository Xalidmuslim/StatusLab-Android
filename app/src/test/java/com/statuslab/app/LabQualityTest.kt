package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test

class LabQualityTest {
    private val a=TrialScore(StatusPreset.COMPAT,0.93,32.0,1000)
    private val b=TrialScore(StatusPreset.DETAIL,0.97,35.0,2000)
    private fun rgb(r:Int,g:Int,b:Int)=0xff000000.toInt() or (r shl 16) or (g shl 8) or b
    private fun gray(x:Int)=rgb(x,x,x)
    @Test fun noWinnerWithoutUnprocessedControlOrTwoCandidates() {
        assertNull(bestAgainstControl(listOf(a,b),null))
        assertNull(bestAgainstControl(listOf(b),0.90))
        assertNull(bestAgainstControl(listOf(a,b),Double.NaN))
    }
    @Test fun controlMustBeBeatenByMoreThanTolerance() {
        assertNull(bestAgainstControl(listOf(a,b),0.970))
        assertNull(bestAgainstControl(listOf(a,b),0.9695))
        assertEquals(b,bestAgainstControl(listOf(a,b),0.950))
    }
    @Test fun identicalFrameHasZeroChromaErrorAndZeroEdgeLoss() {
        val p=intArrayOf(gray(10),gray(240),gray(10),gray(240))
        val m=compareDetailColor(p,p,2,2)
        assertEquals(0.0,m.chromaMae,1e-8)
        assertEquals(0.0,m.edgeLoss!!,1e-8)
    }
    @Test fun blurredReferenceEdgeHasLossButNotChromaError() {
        val source=intArrayOf(gray(0),gray(240),gray(0),gray(240))
        val received=intArrayOf(gray(120),gray(120),gray(120),gray(120))
        val m=compareDetailColor(source,received,2,2)
        assertEquals(0.0,m.chromaMae,1e-8)
        assertEquals(1.0,m.edgeLoss!!,1e-8)
    }
    @Test fun chromaShiftDetectedEvenOnFlatImage() {
        val source=IntArray(4) { rgb(200,20,20) }
        val received=IntArray(4) { rgb(20,80,170) }
        val m=compareDetailColor(source,received,2,2)
        assertTrue(m.chromaMae>20)
        assertNull(m.edgeLoss)
    }
}
