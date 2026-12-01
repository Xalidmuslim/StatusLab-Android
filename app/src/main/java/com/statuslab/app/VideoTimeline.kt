package com.statuslab.app

/**
 * Video statuses are bounded by the visual track, not AAC padding or an
 * audio-only tail. Keep genuine short visual segments; don't discard them
 * using a blanket minimum clip length. Android exposes timestamps in us.
 */
internal fun videoTimelineDurationMs(containerDurationMs:Long, videoTrackDurationUs:Long?):Long {
    require(containerDurationMs>0)
    val trackMs=videoTrackDurationUs?.takeIf { it>0 }?.div(1000)?.coerceAtLeast(1)
    return if(trackMs==null) containerDurationMs else minOf(containerDurationMs,trackMs)
}
