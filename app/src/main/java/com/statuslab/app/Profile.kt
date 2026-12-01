package com.statuslab.app
import kotlin.math.roundToInt

data class Dimensions(val width: Int, val height: Int)
enum class Profile(val title: String, val maxEdge: Int, val bitrate: Int, val jpeg: Int) {
    COMPACT("720p · 1,5 Мбит/с",1280,1_500_000,88),
    BALANCED("1080p · 3 Мбит/с",1920,3_000_000,92),
    DETAIL("1080p · 6 Мбит/с",1920,6_000_000,96)
}
fun fitDimensions(width: Int, height: Int, maxEdge: Int): Dimensions {
    require(width >= 2 && height >= 2 && maxEdge >= 2)
    val factor = minOf(1.0, maxEdge.toDouble()/maxOf(width,height))
    fun even(n: Int) = ((n * factor).roundToInt()/2*2).coerceAtLeast(2)
    return Dimensions(even(width),even(height))
}
