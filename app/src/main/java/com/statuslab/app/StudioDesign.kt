package com.statuslab.app

import kotlin.math.pow

enum class StudioThemeMode(val label:String) {
    SYSTEM("Системная"), LIGHT("Светлая"), DARK("Тёмная");
    fun isDark(systemDark:Boolean)=when(this) { SYSTEM->systemDark; LIGHT->false; DARK->true }
    companion object { fun fromSaved(value:String?)=entries.firstOrNull { it.name==value } ?: SYSTEM }
}
enum class StudioPage { HOME, EDITOR, RESULT, LAB }
fun canProcessSelection(busy:Boolean,count:Int,types:List<Boolean>?) =
    !busy && count>0 && types!=null && types.size==count
fun processingActionLabel(types:List<Boolean>):String {
    val photos=types.count { !it };val videos=types.count { it }
    return when { types.isEmpty()->"Выбрать файлы";videos==0->"Обработать фото · $photos";photos==0->"Обработать видео · $videos";else->"Обработать все · ${types.size}" }
}
fun afterProcessing(page:StudioPage,wasBusy:Boolean,busy:Boolean,outputCount:Int)=
    if(page==StudioPage.EDITOR && wasBusy && !busy && outputCount>0) StudioPage.RESULT else page

data class StudioPalette(val background:Long,val surface:Long,val ink:Long,val muted:Long,val primary:Long,val onPrimary:Long,val soft:Long,val border:Long,val hero:Long,val heroInk:Long,val heroMuted:Long)
fun studioPalette(dark:Boolean)=if(dark) StudioPalette(
    0xFF101614,0xFF1B2421,0xFFEDF4EF,0xFF9AAEA5,0xFFA3E5BB,0xFF101614,0xFF283E33,0xFF34463E,0xFF233C30,0xFFE6FFEE,0xFFA6C8B3
) else StudioPalette(
    0xFFF5F5F1,0xFFFFFFFF,0xFF182523,0xFF62716D,0xFF14765E,0xFFFFFFFF,0xFFE0EEE7,0xFFDBE1DC,0xFF1B302B,0xFFFFFFFF,0xFFB7D1C5
)
fun contrastRatio(a:Long,b:Long):Double {
    fun luma(c:Long):Double {
        fun channel(shift:Int):Double { val v=((c shr shift) and 255).toDouble()/255;return if(v<=0.04045) v/12.92 else ((v+0.055)/1.055).pow(2.4) }
        return channel(16)*0.2126+channel(8)*0.7152+channel(0)*0.0722
    }
    val x=luma(a);val y=luma(b)
    return (maxOf(x,y)+0.05)/(minOf(x,y)+0.05)
}
