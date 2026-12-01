package com.statuslab.app

import android.content.Context
import android.os.Build
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

internal object ProcessingDiagnostics {
    private val installed=AtomicBoolean(false)
    private const val PREFS="processing_diagnostics"
    fun install(context:Context) {
        if(!installed.compareAndSet(false,true)) return
        val app=context.applicationContext
        val previous=Thread.getDefaultUncaughtExceptionHandler()
        if(previous==null) return
        Thread.setDefaultUncaughtExceptionHandler { thread,error ->
            try { record(app,"Необработанное исключение",error,true) }
            finally { previous.uncaughtException(thread,error) }
        }
    }
    fun record(context:Context,stage:String,error:Throwable,synchronous:Boolean=false) {
        runCatching {
            val trace=error.stackTrace.take(20).joinToString("\n") { "${it.className}.${it.methodName}:${it.lineNumber}" }
            val diagnostic="StatusLab 0.7.0-alpha · Android API ${Build.VERSION.SDK_INT}\n$stage · ${error.javaClass.name}\n$trace"
            val editor=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString("last_error",diagnostic.take(6000))
            if(synchronous) editor.commit() else editor.apply()
            Log.e("StatusLab",stage,error)
        }
    }
    fun last(context:Context):String?=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString("last_error",null)
}
