package com.statuslab.app

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import kotlin.math.abs

internal data class PhotoCompareInfo(val before:StudioInput?,val after:StudioInput?,val difference:RgbDifference?)
internal fun photoCompareInfo(context:Context,before:Uri,after:Uri):PhotoCompareInfo {
    fun facts(uri:Uri)=runCatching { inspectStudio(context,uri,"image/jpeg",false) }.getOrNull()
    val a=facts(before);val b=facts(after)
    if(a==null || b==null || abs((a.facts.width.toDouble()/a.facts.height)/(b.facts.width.toDouble()/b.facts.height)-1.0)>0.025)
        return PhotoCompareInfo(a,b,null)
    val left=thumb(context,before,false,720) ?: return PhotoCompareInfo(a,b,null)
    try {
        val right=thumb(context,after,false,720) ?: return PhotoCompareInfo(a,b,null)
        try {
            // Compare at a shared bounded sample size, not pretend that all full-resolution
            // pixels are equal when resolutions differ.
            val w=minOf(left.width,right.width);val h=minOf(left.height,right.height)
            fun pixels(bitmap:Bitmap):IntArray {
                val scaled=Bitmap.createScaledBitmap(bitmap,w,h,true)
                try {
                    val p=IntArray(w*h);scaled.getPixels(p,0,w,0,0,w,h)
                    return p
                } finally { if(scaled!==bitmap) scaled.recycle() }
            }
            return PhotoCompareInfo(a,b,compareRgbPixels(pixels(left),pixels(right)))
        } finally { right.recycle() }
    } finally { left.recycle() }
}
