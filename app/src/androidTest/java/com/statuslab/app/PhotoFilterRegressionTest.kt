package com.statuslab.app

import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class PhotoFilterRegressionTest {
    @Test fun rowBasedFilterMatchesOriginalNeighborhoodAlgorithm() = runBlocking {
        val w=31;val h=23
        val src=IntArray(w*h) { i -> Color.rgb((i*3)%256,(i*5)%256,(i*7)%256) }
        val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        bitmap.setPixels(src,0,w,0,0,w,h)
        try {
            val expected=src.copyOf()
            for(y in 1 until h-1) for(x in 1 until w-1) {
                val i=y*w+x
                fun channel(get:(Int)->Int):Int {
                    val center=get(src[i]);val a=get(src[i-1]);val b=get(src[i+1]);val c=get(src[i-w]);val d=get(src[i+w])
                    val mean=(a+b+c+d)/4
                    var v=center
                    if(maxOf(abs(a-center),abs(b-center),abs(c-center),abs(d-center))<=14) v=(2*center+mean)/3
                    if(abs(center-mean)>5) v+=(center-mean).coerceIn(-40,40)/4
                    return v.coerceIn(maxOf(0,center-12),minOf(255,center+12))
                }
                expected[i]=Color.rgb(channel(Color::red),channel(Color::green),channel(Color::blue))
            }
            improvePhoto(bitmap,true,true)
            val actual=IntArray(w*h)
            bitmap.getPixels(actual,0,w,0,0,w,h)
            assertArrayEquals(expected,actual)
        } finally { bitmap.recycle() }
        Unit
    }

    @Test fun smartRowFilterUsesOriginalNeighborsAndKeepsBorder() = runBlocking {
        val w=31;val h=23
        val src=IntArray(w*h) { i -> Color.rgb(80+(i*3)%70,70+(i*3)%70,60+(i*3)%70) }
        val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        bitmap.setPixels(src,0,w,0,0,w,h)
        try {
            val expected=src.copyOf()
            for(y in 1 until h-1) for(x in 1 until w-1) {
                val i=y*w+x
                expected[i]=smartPhotoPixel(src[i],src[i-1],src[i+1],src[i-w],src[i+w],true,true)
            }
            improvePhoto(bitmap,true,true,smart=true)
            val actual=IntArray(w*h)
            bitmap.getPixels(actual,0,w,0,0,w,h)
            assertArrayEquals(expected,actual)
        } finally { bitmap.recycle() }
        Unit
    }
}
