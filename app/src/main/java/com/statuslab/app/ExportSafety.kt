package com.statuslab.app
internal fun comparisonTimeUs(segment:Segment?,elapsedMs:Long):Long =
    ((segment?.startMs ?: 0L)+elapsedMs.coerceAtLeast(0L))*1000L
internal fun isCompletedExportName(name:String):Boolean =
    name.startsWith("SL_") && (name.endsWith(".jpg") || name.endsWith(".mp4"))
internal fun exportSavings(sourceBytes:Long?,resultBytes:Long):Double? =
    sourceBytes?.takeIf { it>0 }?.let { (1.0-resultBytes.toDouble()/it)*100.0 }
