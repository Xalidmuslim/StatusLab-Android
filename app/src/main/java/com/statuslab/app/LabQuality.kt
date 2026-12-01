package com.statuslab.app

import kotlin.math.abs

// Numerical guard against choosing a profile on a negligible SSIM difference.
// Not an experimentally established perceptual threshold.
internal const val CONTROL_SSIM_MARGIN=0.001
internal fun bestAgainstControl(scores:List<TrialScore>,controlSsim:Double?):TrialScore? {
    if(controlSsim==null || !controlSsim.isFinite() || controlSsim !in -1.0..1.0) return null
    return bestTrial(scores)?.takeIf { it.ssim-controlSsim>CONTROL_SSIM_MARGIN }
}
data class DetailColorMetrics(val chromaMae:Double,val edgeLoss:Double?)
private fun r(p:Int)=(p ushr 16) and 255
private fun g(p:Int)=(p ushr 8) and 255
private fun b(p:Int)=p and 255
internal fun lumaOf(p:Int)=(77*r(p)+150*g(p)+29*b(p))/256
private fun cb(p:Int)=(((-43*r(p)-85*g(p)+128*b(p)) shr 8)+128).coerceIn(0,255)
private fun cr(p:Int)=(((128*r(p)-107*g(p)-21*b(p)) shr 8)+128).coerceIn(0,255)

/** Normalized aligned RGB frames. Edge loss is measured on reference gradients,
 * not OCR, not a sharpness score and not a complete compression-artifact metric. */
internal fun compareDetailColor(source:IntArray,received:IntArray,width:Int,height:Int):DetailColorMetrics {
    require(width>0 && height>0 && width.toLong()*height==source.size.toLong() && source.size==received.size)
    var chromaError=0L;var refEdges=0L;var lostEdges=0L
    fun edge(i:Int,j:Int) {
        val a=abs(lumaOf(source[i])-lumaOf(source[j]))
        if(a>=16) {
            val b=abs(lumaOf(received[i])-lumaOf(received[j]))
            refEdges+=a;lostEdges+=(a-b).coerceAtLeast(0)
        }
    }
    for(y in 0 until height) for(x in 0 until width) {
        val i=y*width+x;val p=source[i];val q=received[i]
        chromaError+=abs(cb(p)-cb(q))+abs(cr(p)-cr(q))
        if(x+1<width) edge(i,i+1)
        if(y+1<height) edge(i,i+width)
    }
    return DetailColorMetrics(chromaError/(2.0*source.size),if(refEdges==0L) null else lostEdges.toDouble()/refEdges)
}
internal fun aggregateDetailColor(scores:List<DetailColorMetrics>):DetailColorMetrics {
    require(scores.isNotEmpty())
    val edges=scores.mapNotNull { it.edgeLoss }
    return DetailColorMetrics(scores.map { it.chromaMae }.average(),edges.takeIf { it.isNotEmpty() }?.average())
}
