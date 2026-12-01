package com.statuslab.app

import kotlin.math.*

internal data class LanczosTap(val first:Int,val weights:FloatArray)
private fun sinc(x:Double):Double=if(abs(x)<1e-10) 1.0 else sin(PI*x)/(PI*x)
internal fun lanczosAxis(source:Int,dest:Int):List<LanczosTap> {
    require(source>0 && dest in 1..source)
    if(source==dest) return List(dest) { LanczosTap(it,floatArrayOf(1f)) }
    val scale=dest.toDouble()/source
    val radius=3.0/scale
    return List(dest) { d ->
        val center=(d+0.5)/scale-0.5
        val first=maxOf(0,ceil(center-radius).toInt())
        val last=minOf(source-1,floor(center+radius).toInt())
        val values=DoubleArray(last-first+1) { k ->
            val t=(first+k-center)*scale
            if(abs(t)>=3.0) 0.0 else sinc(t)*sinc(t/3.0)
        }
        val sum=values.sum()
        check(abs(sum)>1e-10)
        LanczosTap(first,FloatArray(values.size) { (values[it]/sum).toFloat() })
    }
}
internal fun professionalDecodeEdge(lowRam:Boolean,memoryClass:Int)=when {
    lowRam || memoryClass<192 -> 2048
    memoryClass<384 -> 3072
    else -> 4096
}
