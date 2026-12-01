package com.statuslab.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.roundToInt

internal fun drawPhotoCanvas(canvas:Canvas,source:Bitmap,w:Int,h:Int,options:QualityOptions,preview:Boolean=false) {
    val background=if(options.portrait) options.photoBackground else PhotoBackground.WHITE
    canvas.drawColor(if(background==PhotoBackground.CUSTOM) options.photoColor or 0xff000000.toInt() else background.argb)
    val paint=Paint(Paint.FILTER_BITMAP_FLAG)
    if(background==PhotoBackground.BLUR && !options.photoFill) {
        // Tiny bounded copy, filtered twice, then cover the canvas.
        val scale=minOf(1f,16f/maxOf(source.width,source.height))
        val small=Bitmap.createScaledBitmap(source,(source.width*scale).roundToInt().coerceAtLeast(1),(source.height*scale).roundToInt().coerceAtLeast(1),true)
        try {
            val a=photoPlacement(small.width,small.height,w,h,true,0.5f,0.5f)
            canvas.drawBitmap(small,null,RectF(a.left,a.top,a.right,a.bottom),paint)
        } finally { if(small!==source) small.recycle() }
    }
    val a=photoPlacement(source.width,source.height,w,h,options.portrait && (options.photoFill || preview),
        if(options.portrait) options.photoX else 0.5f,if(options.portrait) options.photoY else 0.5f)
    canvas.drawBitmap(source,null,RectF(a.left,a.top,a.right,a.bottom),paint)
}
