package com.statuslab.app

import kotlin.math.abs

internal data class RgbDifference(val meanAbsoluteError:Double,val changedFraction:Double)
internal fun compareRgbPixels(a:IntArray,b:IntArray):RgbDifference {
    require(a.isNotEmpty() && a.size==b.size)
    var error=0L;var changed=0L
    for(i in a.indices) {
        val x=a[i];val y=b[i]
        val dr=abs(((x ushr 16) and 255)-((y ushr 16) and 255))
        val dg=abs(((x ushr 8) and 255)-((y ushr 8) and 255))
        val db=abs((x and 255)-(y and 255))
        error+=dr+dg+db
        if(dr+dg+db>0) changed++
    }
    return RgbDifference(error/(3.0*a.size),changed.toDouble()/a.size)
}
// Optional only; protect low-memory devices and bound the two decoded images.
internal fun detailedComparisonEdge(lowRam:Boolean,memoryClass:Int)=when {
    lowRam || memoryClass<=128 -> 1920
    memoryClass<256 -> 3072
    memoryClass<512 -> 4096
    else -> 5120
}
