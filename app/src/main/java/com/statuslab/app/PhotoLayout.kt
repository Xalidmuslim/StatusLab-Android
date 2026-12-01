package com.statuslab.app

enum class PhotoBackground(val label:String,val argb:Int) {
    WHITE("Белый",0xffffffff.toInt()), BLACK("Чёрный",0xff000000.toInt()),
    GRAPHITE("Графит",0xff303030.toInt()), BEIGE("Бежевый",0xffe6dfd3.toInt()),
    BLUR("Размытый",0xff000000.toInt()), CUSTOM("Свой цвет",0xffffffff.toInt())
}
internal data class PhotoPlacement(val left:Float,val top:Float,val right:Float,val bottom:Float)
internal fun photoAlignment(v:Float)=if(v.isFinite()) v.coerceIn(0f,1f) else 0.5f
internal fun photoPlacement(sw:Int,sh:Int,w:Int,h:Int,fill:Boolean,x:Float,y:Float):PhotoPlacement {
    require(sw>0 && sh>0 && w>0 && h>0)
    val scale=if(fill) maxOf(w.toFloat()/sw,h.toFloat()/sh) else minOf(1f,w.toFloat()/sw,h.toFloat()/sh)
    val width=sw*scale;val height=sh*scale
    val left=(w-width)*photoAlignment(x);val top=(h-height)*photoAlignment(y)
    return PhotoPlacement(left,top,left+width,top+height)
}
