package com.statuslab.app

import android.graphics.Bitmap
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.roundToInt

/** Separable Lanczos-3, bounded source, row cache, premultiplied-alpha filtering.
 * Returns a new bitmap; caller owns source and result. No upscaling. */
internal suspend fun lanczosResize(source:Bitmap,width:Int,height:Int):Bitmap {
    require(width in 1..source.width && height in 1..source.height)
    val xTaps=lanczosAxis(source.width,width)
    val yTaps=lanczosAxis(source.height,height)
    val result=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
    val input=IntArray(source.width)
    val output=IntArray(width)
    val accum=FloatArray(width*4)
    val cache=linkedMapOf<Int,FloatArray>()
    val ctx=currentCoroutineContext()
    fun horizontal(y:Int,row:FloatArray) {
        source.getPixels(input,0,source.width,0,y,source.width,1)
        for(x in 0 until width) {
            val t=xTaps[x]
            var a=0f;var r=0f;var g=0f;var b=0f
            for(k in t.weights.indices) {
                val p=input[t.first+k]
                val alpha=(p ushr 24)/255f
                val weight=t.weights[k]
                a+=alpha*weight
                val w=alpha*weight
                r+=((p ushr 16) and 255)*w
                g+=((p ushr 8) and 255)*w
                b+=(p and 255)*w
            }
            val i=x*4
            row[i]=a;row[i+1]=r;row[i+2]=g;row[i+3]=b
        }
    }
    try {
        for(y in 0 until height) {
            ctx.ensureActive()
            val t=yTaps[y]
            val end=t.first+t.weights.size
            // Rows not needed by this output or the next are reused.
            val spare=ArrayDeque<FloatArray>()
            val iterator=cache.entries.iterator()
            while(iterator.hasNext()) {
                val entry=iterator.next()
                if(entry.key<t.first || entry.key>=end) { spare.addLast(entry.value);iterator.remove() }
            }
            accum.fill(0f)
            // Bound cache memory even for extremely narrow output.
            val maxCached=(2_000_000L/(width*16L)).toInt().coerceIn(1,64)
            for(k in t.weights.indices) {
                if(k%16==0) ctx.ensureActive()
                val sy=t.first+k
                val existing=cache[sy]
                val row=existing ?: (spare.removeFirstOrNull() ?: FloatArray(width*4)).also { horizontal(sy,it) }
                val weight=t.weights[k]
                for(i in accum.indices) accum[i]+=row[i]*weight
                if(existing==null) {
                    if(cache.size<maxCached) cache[sy]=row else spare.addLast(row)
                }
            }
            for(x in 0 until width) {
                val i=x*4
                val alpha=accum[i].coerceIn(0f,1f)
                val a=(alpha*255f).roundToInt()
                if(a==0) output[x]=0 else {
                    fun c(n:Int)=(accum[i+n]/alpha).roundToInt().coerceIn(0,255)
                    output[x]=(a shl 24) or (c(1) shl 16) or (c(2) shl 8) or c(3)
                }
            }
            result.setPixels(output,0,width,0,y,width,1)
        }
        return result
    } catch(e:Throwable) { result.recycle();throw e }
}
