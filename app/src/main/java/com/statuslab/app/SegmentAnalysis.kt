package com.statuslab.app

internal fun segmentSampleTimes(startMs:Long,durationMs:Long):List<Long> {
    require(startMs>=0 && durationMs>=0)
    return if(durationMs<=500) listOf(startMs) else listOf(0.0,0.15,0.35,0.65,0.85).map { startMs+(durationMs*it).toLong() }.distinct()
}
internal fun shouldAnalyzeSegment(source:MediaFacts,options:QualityOptions,count:Int):Boolean =
    source.video && options.adaptiveSegments && count>1 && options.scene==Scene.AUTO &&
        options.statusPreset!=StatusPreset.ORIGINAL && options.statusPreset!=StatusPreset.SMART_COPY
