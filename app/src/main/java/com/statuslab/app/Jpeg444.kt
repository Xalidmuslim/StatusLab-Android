package com.statuslab.app

import android.graphics.Bitmap
import java.io.File

internal object Jpeg444 {
    val available:Boolean=runCatching { System.loadLibrary("statuslab_jpeg444") }.isSuccess
    private external fun encodeNative(bitmap:Bitmap,path:String,quality:Int):Boolean
    fun encode(bitmap:Bitmap,file:File,quality:Int):Boolean {
        require(bitmap.config==Bitmap.Config.ARGB_8888 && quality in 80..100)
        check(available) { "JPEG 4:4:4 недоступен на этой архитектуре" }
        return encodeNative(bitmap,file.absolutePath,quality)
    }
}
