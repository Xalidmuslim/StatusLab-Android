package com.statuslab.app

internal data class CompareViewport(val zoom:Float=1f,val x:Float=0f,val y:Float=0f) {
    fun transform(factor:Float,panX:Float,panY:Float,centerX:Float,centerY:Float,
                  width:Float,height:Float,fittedWidth:Float,fittedHeight:Float):CompareViewport {
        if(width<=0 || height<=0 || !factor.isFinite() || factor<=0) return this
        val next=(zoom*factor).coerceIn(1f,8f)
        if(next==1f) return CompareViewport()
        val ratio=next/zoom
        val cx=centerX-width/2f;val cy=centerY-height/2f
        val bx=((fittedWidth*next-width)/2f).coerceAtLeast(0f)
        val by=((fittedHeight*next-height)/2f).coerceAtLeast(0f)
        return CompareViewport(next,((x-cx)*ratio+cx+panX).coerceIn(-bx,bx),((y-cy)*ratio+cy+panY).coerceIn(-by,by))
    }
}

internal fun comparisonPhotoEdge(lowRam:Boolean,memoryClass:Int)=if(lowRam || memoryClass<=128) 1920 else 2560
