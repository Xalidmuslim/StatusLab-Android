package com.statuslab.app

import kotlin.math.abs

internal fun videoConformance(source:MediaFacts,result:MediaFacts,plan:QualityPlan,segment:Segment):List<String> = buildList {
    if(result.width!=plan.dimensions.width || result.height!=plan.dimensions.height) add("Разрешение отличается от запрошенного")
    if(result.videoCodec!="video/avc") add("Видеокодек отличается от H.264")
    if(source.audioCodec!=null && result.audioCodec!="audio/mp4a-latm") add("Звуковая дорожка отличается от AAC или отсутствует")
    if(plan.frameCap>0 && result.fps<=0) add("Не удалось подтвердить фактическую частоту кадров")
    else if(plan.frameCap>0 && result.fps>plan.frameCap+1) add("Частота кадров выше запрошенной")
    if(plan.toneMap && result.hdr) add("HDR не преобразован в SDR")
    val expected=segment.endMs-segment.startMs
    if(abs(result.durationMs-expected)>maxOf(500L,(expected*0.03).toLong())) add("Длительность отличается от запрошенной")
}
