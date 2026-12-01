package com.statuslab.app

import kotlin.math.abs

private fun red(p:Int)=(p ushr 16) and 255
private fun green(p:Int)=(p ushr 8) and 255
private fun blue(p:Int)=p and 255
private fun luma(p:Int)=(77*red(p)+150*green(p)+29*blue(p))/256
private fun channelDistance(a:Int,b:Int)=maxOf(abs(red(a)-red(b)),abs(green(a)-green(b)),abs(blue(a)-blue(b)))

/**
 * Optional conservative filter for adaptive photos. Apply the same integer
 * correction to every RGB channel, keeping channel differences intact.
 * Hard edges, chromatic boundaries, saturated channels and flat regions
 * are protected. This is a local heuristic, not a WhatsApp codec model.
 */
internal fun smartPhotoPixel(center:Int,left:Int,right:Int,up:Int,down:Int,denoise:Boolean,sharpen:Boolean):Int {
    if(!denoise && !sharpen) return center
    val c=luma(center);val l=luma(left);val r=luma(right);val u=luma(up);val d=luma(down)
    val lo=minOf(c,minOf(l,r),minOf(u,d))
    val hi=maxOf(c,maxOf(l,r),maxOf(u,d))
    val span=hi-lo
    val chromaticEdge=maxOf(channelDistance(center,left),channelDistance(center,right),
        maxOf(channelDistance(center,up),channelDistance(center,down)))
    val mean=(l+r+u+d)/4
    var delta=0
    if(denoise && chromaticEdge<=14) delta=(mean-c)/3
    if(sharpen && span in 18..80 && chromaticEdge<=90 && abs(c-mean)>5) delta+=(c-mean)/4
    val cr=red(center);val cg=green(center);val cb=blue(center)
    // Clamp a common delta, not the channels separately. No overshoot beyond
    // the local luminance extrema and no out-of-gamut channel clipping.
    delta=delta.coerceIn(maxOf(-10,lo-c,-minOf(cr,cg,cb)),minOf(10,hi-c,255-maxOf(cr,cg,cb)))
    return (center and 0xff000000.toInt()) or ((cr+delta) shl 16) or ((cg+delta) shl 8) or (cb+delta)
}
