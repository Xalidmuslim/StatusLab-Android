package com.statuslab.app

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class SmartPhotoPixelTest {
    private fun rgb(r:Int,g:Int,b:Int)=0xff000000.toInt() or (r shl 16) or (g shl 8) or b
    private fun gray(x:Int)=rgb(x,x,x)
    private fun r(p:Int)=(p ushr 16) and 255
    private fun g(p:Int)=(p ushr 8) and 255
    private fun b(p:Int)=p and 255
    @Test fun noFiltersOrFlatColorAreExact() {
        val c=rgb(120,80,40)
        assertEquals(c,smartPhotoPixel(c,gray(0),gray(255),c,c,false,false))
        assertEquals(c,smartPhotoPixel(c,c,c,c,c,true,true))
    }
    @Test fun hardTextEdgeDoesNotGainHalos() {
        val black=gray(8);val white=gray(244)
        assertEquals(black,smartPhotoPixel(black,black,white,black,black,true,true))
        assertEquals(white,smartPhotoPixel(white,black,white,white,white,true,true))
    }
    @Test fun sharpeningModerateDetailPreservesChromaAndNeighborBounds() {
        val c=rgb(130,100,70)
        val out=smartPhotoPixel(c,rgb(100,70,40),rgb(160,130,100),rgb(145,115,85),rgb(145,115,85),false,true)
        assertTrue(g(out)<g(c))
        assertEquals(r(c)-g(c),r(out)-g(out))
        assertEquals(g(c)-b(c),g(out)-b(out))
        assertTrue(g(out) in 70..130)
        assertTrue(abs(g(out)-g(c))<=10)
    }
    @Test fun denoiseReducesIsolatedSmallNoiseWithoutChangingChroma() {
        val c=rgb(130,110,90);val n=rgb(120,100,80)
        val out=smartPhotoPixel(c,n,n,n,n,true,false)
        assertTrue(g(out) in 100..109)
        assertEquals(r(c)-g(c),r(out)-g(out))
        assertEquals(g(c)-b(c),g(out)-b(out))
    }
    @Test fun equalLumaColorBoundaryIsNotSmoothed() {
        val c=rgb(200,20,20);val n=rgb(20,80,170)
        assertEquals(c,smartPhotoPixel(c,n,n,n,n,true,true))
    }
    @Test fun saturatedChannelsAreNotIndividuallyClipped() {
        val c=rgb(255,230,200)
        val out=smartPhotoPixel(c,rgb(230,205,175),rgb(230,205,175),rgb(230,205,175),rgb(255,240,210),false,true)
        assertEquals(r(c)-g(c),r(out)-g(out))
        assertEquals(g(c)-b(c),g(out)-b(out))
    }
}
