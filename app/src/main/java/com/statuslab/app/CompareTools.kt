package com.statuslab.app

import kotlin.math.abs

internal fun comparisonRangeMs(beforeDuration:Long,afterDuration:Long,offset:Long):Long =
    minOf((beforeDuration-offset.coerceAtLeast(0)).coerceAtLeast(0),afterDuration.coerceAtLeast(0))
internal fun edgeLossMap(source:IntArray,result:IntArray,w:Int,h:Int):IntArray {
    require(w>0 && h>0 && w.toLong()*h==source.size.toLong() && source.size==result.size)
    val map=IntArray(source.size)
    for(y in 0 until h) for(x in 0 until w) {
        val i=y*w+x
        fun edge(j:Int) {
            val a=abs(source[i]-source[j])
            if(a>=16) map[i]=maxOf(map[i],(a-abs(result[i]-result[j])).coerceAtLeast(0))
        }
        if(x+1<w) edge(i+1)
        if(y+1<h) edge(i+w)
    }
    return map
}
