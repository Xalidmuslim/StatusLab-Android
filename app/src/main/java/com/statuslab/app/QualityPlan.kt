package com.statuslab.app

import kotlin.math.roundToInt

enum class Scene(val label: String) {
    AUTO("Авто"), TEXT("Текст / реклама"), DETAIL("Мелкие детали"), MOTION("Движение")
}
data class MediaFacts(
    val width: Int, val height: Int, val video: Boolean,
    val fps: Int, val bitrate: Long, val durationMs: Long,
    val videoCodec: String?, val audioCodec: String?, val mime: String, val hdr: Boolean,
    val edge: Double = 0.0, val motion: Double = 0.0
)
data class QualityOptions(
    val profile: Profile? = null, val scene: Scene = Scene.AUTO,
    val portrait: Boolean = false, val segmentSeconds: Int = 0,
    val enhance: Boolean = false, val denoise: Boolean = false,
    val copyCompatible: Boolean = true,
    val statusPreset: StatusPreset? = null,
    val targetMb: Int = 15,
    val photoMaxEdge:Int?=null,val photoJpeg:Int?=null,
    val photoFill:Boolean=false,val photoX:Float=0.5f,val photoY:Float=0.5f,
    val photoBackground:PhotoBackground=PhotoBackground.WHITE,val photoColor:Int=0xffffffff.toInt(),val photoLanczos:Boolean=false,val adaptiveSegments:Boolean=false,val photoJpeg444:Boolean=false
)
data class MediaQualitySettings(val photo: QualityOptions = QualityOptions(), val video: QualityOptions = QualityOptions()) {
    fun forMedia(isVideo: Boolean): QualityOptions = if(isVideo) video.copy(enhance=false,statusPreset=if(video.statusPreset==StatusPreset.LOSSLESS) StatusPreset.DETAIL else video.statusPreset)
        else photo.copy(segmentSeconds=0,scene=if(photo.scene==Scene.MOTION) Scene.AUTO else photo.scene,statusPreset=if(photo.statusPreset==StatusPreset.SMOOTH || photo.statusPreset==StatusPreset.SMART_COPY || photo.statusPreset==StatusPreset.ULTRA) StatusPreset.DETAIL else photo.statusPreset)
}
fun profileDescription(profile: Profile?, isVideo: Boolean): String =
    if(profile==null) {
        if(isVideo) "Авто · разрешение и битрейт" else "Авто · разрешение и JPEG"
    } else if(isVideo) profile.title else "До ${profile.maxEdge} px · JPEG ${profile.jpeg}%"

data class Segment(val startMs: Long, val endMs: Long)
data class QualityPlan(
    val dimensions: Dimensions, val bitrate: Int, val jpeg: Int,
    val copyOriginal: Boolean, val scene: Scene, val toneMap: Boolean,
    val frameCap: Int = 0, val audioBitrate: Int = 0, val keyframeSeconds: Float = 0f,
    val videoTargetBytes: Long = 0, val jpegTargetBytes: Long = 0, val minJpeg: Int = 82, val png:Boolean=false,val smartCopy:Boolean=false
)

fun splitSegments(durationMs: Long, seconds: Int): List<Segment> {
    require(durationMs >= 0 && seconds in 0..600)
    if(durationMs == 0L) return emptyList()
    if(seconds == 0) return listOf(Segment(0,durationMs))
    val step = seconds * 1000L
    require((durationMs - 1) / step < 500) { "Слишком много фрагментов: максимум 500" }
    return generateSequence(0L) { previous ->
        if(durationMs - previous > step) previous + step else null
    }.map { start -> Segment(start,start + minOf(step,durationMs-start)) }.toList()
}

fun planQuality(source: MediaFacts, options: QualityOptions, segmentDurationMs: Long? = null): QualityPlan {
    require(source.width >= 2 && source.height >= 2)
    val scene = if(options.scene != Scene.AUTO) options.scene else when {
        source.motion >= 0.09 -> Scene.MOTION
        source.edge >= 0.12 && source.motion < 0.025 -> Scene.TEXT
        else -> Scene.DETAIL
    }
    if(options.statusPreset!=null) return adaptivePlan(source,options,scene,segmentDurationMs)
    val maxEdge = options.profile?.maxEdge ?: 1920
    val dims = if(options.portrait) {
        if(maxEdge <= 1280) Dimensions(720,1280) else Dimensions(1080,1920)
    } else fitDimensions(source.width,source.height,maxEdge)
    val sceneRate = when(scene) { Scene.MOTION -> 0.10; Scene.TEXT -> 0.055; else -> 0.075 }
    val fps = source.fps.takeIf { it in 1..120 } ?: 30
    val computed = (dims.width.toDouble()*dims.height*fps*sceneRate).roundToInt().coerceIn(400_000,8_000_000)
    val bitrate = options.profile?.bitrate ?: minOf(computed,source.bitrate.takeIf { it>0 }?.coerceIn(400_000,8_000_000)?.toInt() ?: computed)
    val jpeg = options.profile?.jpeg ?: if(scene == Scene.TEXT) 97 else 94
    val unchanged = options.copyCompatible && options.profile == null && options.scene == Scene.AUTO &&
        !options.portrait && !options.enhance && !options.denoise && !options.photoLanczos && !options.photoJpeg444 &&
        (options.segmentSeconds == 0 || source.durationMs <= options.segmentSeconds * 1000L) &&
        dims.width == source.width && dims.height == source.height && !source.hdr
    val compatible = if(source.video) {
        source.mime == "video/mp4" && source.videoCodec == "video/avc" &&
            (source.audioCodec == null || source.audioCodec == "audio/mp4a-latm") &&
            source.fps in 1..60 && source.bitrate in 1..4_000_000
    } else source.mime == "image/jpeg"
    return QualityPlan(dims,bitrate,jpeg,unchanged && compatible,scene,source.hdr)
}
fun fallbackPlan(plan: QualityPlan): QualityPlan = plan.copy(
    dimensions=fitDimensions(plan.dimensions.width,plan.dimensions.height,1280),
    bitrate=minOf(plan.bitrate,2_000_000),copyOriginal=false,smartCopy=false
)
