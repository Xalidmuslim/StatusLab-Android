package com.statuslab.app

import kotlinx.coroutines.CancellationException
import android.content.pm.ServiceInfo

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

// Use platform constants directly; AndroidX ServiceCompat filters newer FGS bits.
internal fun foregroundTypeForSdk(sdk:Int):Int? = when {
    sdk>=35 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
    sdk>=29 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
    else -> null
}
