package com.statuslab.app
internal fun comparisonTimeUs(segment:Segment?,elapsedMs:Long):Long =
    ((segment?.startMs ?: 0L)+elapsedMs.coerceAtLeast(0L))*1000L
internal fun isCompletedExportName(name:String):Boolean =
    name.startsWith("SL_") && (name.endsWith(".jpg") || name.endsWith(".mp4") || name.endsWith(".png"))
internal fun exportSavings(sourceBytes:Long?,resultBytes:Long):Double? =
    sourceBytes?.takeIf { it>0 }?.let { (1.0-resultBytes.toDouble()/it)*100.0 }

internal fun exportExtension(source:MediaFacts,plan:QualityPlan):String? =
    if(plan.copyOriginal) when(source.mime) {
        "image/jpeg" -> if(!source.video) "jpg" else null
        "image/png" -> if(!source.video) "png" else null
        "video/mp4" -> if(source.video) "mp4" else null
        else -> null
    } else if(source.video) "mp4" else if(plan.png) "png" else "jpg"

internal fun exportMime(extension:String):String=when(extension.lowercase()) {
    "mp4"->"video/mp4";"png"->"image/png";else->"image/jpeg"
}
