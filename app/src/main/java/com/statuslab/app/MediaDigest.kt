package com.statuslab.app

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.*
import java.io.InputStream
import java.security.MessageDigest

internal fun sha256Stream(input:InputStream,checkActive:()->Unit={}):String=input.use {
    val digest=MessageDigest.getInstance("SHA-256")
    val buffer=ByteArray(128*1024)
    while(true) {
        checkActive()
        val n=it.read(buffer)
        if(n<0) break
        if(n>0) digest.update(buffer,0,n)
    }
    digest.digest().joinToString("") { b -> "%02x".format(b.toInt() and 255) }
}
internal suspend fun mediaSha256(context:Context,uri:Uri):String=withContext(Dispatchers.IO) {
    val stream=context.contentResolver.openInputStream(uri) ?: error("Не удалось прочитать файл для SHA-256")
    sha256Stream(stream) { ensureActive() }
}
