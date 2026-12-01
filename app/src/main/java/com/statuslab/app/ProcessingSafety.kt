package com.statuslab.app

import kotlinx.coroutines.CancellationException

internal fun guardForegroundStart(start:()->Unit):String? = try {
    start();null
} catch(e:Exception) {
    if(e is CancellationException) throw e
    "Не удалось запустить обработку: ${e.javaClass.simpleName} · ${e.localizedMessage ?: "ошибка службы"}"
}
internal fun isRecoverableCodecError(error:Exception):Boolean =
    error !is CancellationException && (error is IllegalArgumentException || error is IllegalStateException || error is UnsupportedOperationException)

internal fun safeCodecPlan(plan:QualityPlan):QualityPlan =
    fallbackPlan(plan).copy(frameCap=0,audioBitrate=0,keyframeSeconds=0f)
