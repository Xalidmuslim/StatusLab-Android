package com.statuslab.app

import kotlin.math.*

const val STATUS_PROFILE_VERSION = "2026-12-01.3"
const val PHOTO_PROFILE_VERSION = "2026-12-01.6"
fun profileVersionFor(video:Boolean)=if(video) STATUS_PROFILE_VERSION else PHOTO_PROFILE_VERSION
enum class StatusPreset(val label:String) {
    AUTO("Адаптивный"), COMPAT("Совместимость"), DETAIL("Детализация"), SMOOTH("Плавность"),
    ORIGINAL("Оригинал"), ULTRA("Ultra HD"), MAX("Max"), LOSSLESS("PNG Lossless"), SMART_COPY("Smart Copy / Cut");
}
fun selectStatusPreset(options:QualityOptions,preset:StatusPreset?,video:Boolean):QualityOptions =
    if(preset==StatusPreset.ORIGINAL) options.copy(statusPreset=preset,portrait=false,segmentSeconds=0,enhance=false,denoise=false,copyCompatible=true,photoMaxEdge=null,photoJpeg=null)
    else if(preset==StatusPreset.SMART_COPY) options.copy(statusPreset=preset,portrait=false,enhance=false,denoise=false,copyCompatible=false)
    else options.copy(statusPreset=preset,copyCompatible=if(video || preset==null) options.copyCompatible else false,
        photoMaxEdge=if(video) options.photoMaxEdge else null,photoJpeg=if(video) options.photoJpeg else null)
fun availableStatusPresets(video:Boolean):List<StatusPreset> =
    if(video) StatusPreset.entries.filter { it!=StatusPreset.LOSSLESS }
    else StatusPreset.entries.filter { it!=StatusPreset.SMOOTH && it!=StatusPreset.ULTRA && it!=StatusPreset.SMART_COPY }
fun labPresets(video:Boolean,expanded:Boolean=false):List<StatusPreset> {
    val basic=if(video) listOf(StatusPreset.COMPAT,StatusPreset.DETAIL,StatusPreset.SMOOTH) else listOf(StatusPreset.COMPAT,StatusPreset.DETAIL,StatusPreset.AUTO)
    return if(!expanded) basic else basic+(if(video) listOf(StatusPreset.ULTRA,StatusPreset.MAX) else listOf(StatusPreset.MAX,StatusPreset.LOSSLESS))
}
internal fun smartCopyEligible(source:MediaFacts)=source.video && source.mime=="video/mp4" && !source.hdr &&
    source.videoCodec=="video/avc" && (source.audioCodec==null || source.audioCodec=="audio/mp4a-latm")
internal fun hasVideoSizeTarget(preset:StatusPreset?)=preset in listOf(StatusPreset.COMPAT,StatusPreset.AUTO,StatusPreset.DETAIL,StatusPreset.SMOOTH)

fun videoBudget(targetMb:Int,durationMs:Long,audioBitrate:Int):Int {
    require(targetMb in 1..100 && durationMs>0 && audioBitrate>=0)
    return (targetMb*8_000_000.0*0.95/(durationMs/1000.0)-audioBitrate).coerceIn(0.0,Int.MAX_VALUE.toDouble()).toInt()
}

fun fitStatusDimensions(width:Int,height:Int,maxEdge:Int):Dimensions {
    require(width>=2 && height>=2 && maxEdge>=2)
    val shortLimit=when(maxEdge) {3840->2160;1920->1080;1280->720;854->480;640->360;else->maxEdge}
    val factor=minOf(1.0,maxEdge.toDouble()/maxOf(width,height),shortLimit.toDouble()/minOf(width,height))
    fun even(n:Int)=((n*factor).roundToInt()/2*2).coerceAtLeast(2)
    return Dimensions(even(width),even(height))
}

fun fitPhotoDimensions(width:Int,height:Int,maxEdge:Int):Dimensions {
    require(width>=2 && height>=2 && maxEdge>=2)
    val scale=minOf(1.0,maxEdge.toDouble()/maxOf(width,height))
    return Dimensions((width*scale).roundToInt().coerceAtLeast(2),(height*scale).roundToInt().coerceAtLeast(2))
}

fun adaptivePlan(source:MediaFacts,options:QualityOptions,scene:Scene,segmentDurationMs:Long?):QualityPlan {
    val preset=requireNotNull(options.statusPreset)
    if(preset==StatusPreset.ORIGINAL) return QualityPlan(Dimensions(source.width,source.height),
        source.bitrate.coerceIn(0,Int.MAX_VALUE.toLong()).toInt(),0,true,scene,false)
    if(source.video && preset==StatusPreset.SMART_COPY) return QualityPlan(Dimensions(source.width,source.height),
        source.bitrate.coerceIn(120_000L,Int.MAX_VALUE.toLong()).toInt(),0,false,scene,false,smartCopy=true)
    if(!source.video) {
        val manualEdge=options.photoMaxEdge?.takeIf { it in listOf(1280,1600,1920,2560,3840) }
        val manualJpeg=options.photoJpeg?.coerceIn(80,100)
        val png=preset==StatusPreset.LOSSLESS
        val maxEdge=manualEdge ?: when(preset) { StatusPreset.COMPAT->1600;StatusPreset.AUTO->1920;StatusPreset.MAX,StatusPreset.LOSSLESS->3840;else->2560 }
        val dims=if(options.portrait && manualEdge!=null) Dimensions(manualEdge*9/16,manualEdge)
        else if(options.portrait) when(preset) {
            StatusPreset.COMPAT->Dimensions(720,1280)
            StatusPreset.AUTO->Dimensions(1080,1920)
            StatusPreset.MAX,StatusPreset.LOSSLESS->Dimensions(2160,3840)
            else->Dimensions(1440,2560)
        } else fitPhotoDimensions(source.width,source.height,maxEdge)
        val jpeg=if(png) 0 else manualJpeg ?: when(preset) {
            StatusPreset.COMPAT->if(scene==Scene.TEXT) 96 else 94
            StatusPreset.AUTO->if(scene==Scene.TEXT) 98 else 96
            StatusPreset.MAX,StatusPreset.ULTRA->100
            else->if(scene==Scene.TEXT) 100 else 98
        }
        val target=if(png || manualJpeg!=null) 0L else when(preset) { StatusPreset.COMPAT->1_500_000L;StatusPreset.AUTO->2_500_000L;else->0L }
        val floor=if(png) 0 else manualJpeg ?: when(preset) { StatusPreset.COMPAT->if(scene==Scene.TEXT) 93 else 91;StatusPreset.AUTO->if(scene==Scene.TEXT) 96 else 94;else->jpeg }
        val copy=!png && manualEdge==null && manualJpeg==null && options.copyCompatible && preset!=StatusPreset.COMPAT && options.scene==Scene.AUTO &&
            !options.portrait && !options.enhance && !options.denoise && !options.photoLanczos && !options.photoJpeg444 &&
            source.mime=="image/jpeg" && !source.hdr && dims.width==source.width && dims.height==source.height
        return QualityPlan(dims,0,jpeg,copy,scene,false,jpegTargetBytes=if(copy) 0L else target,minJpeg=floor,png=png)
    }
    require(preset!=StatusPreset.LOSSLESS) { "PNG предназначен только для фото" }
    val high=preset==StatusPreset.ULTRA || preset==StatusPreset.MAX
    val audio=if(source.audioCodec==null) 0 else if(preset==StatusPreset.COMPAT) 96_000 else if(high) 192_000 else 128_000
    val desiredCap=if(preset==StatusPreset.SMOOTH || preset==StatusPreset.MAX) 60 else 30
    val cap=if(source.fps>0) minOf(source.fps,desiredCap) else desiredCap
    val duration=segmentDurationMs ?: if(options.segmentSeconds>0) minOf(source.durationMs,options.segmentSeconds*1000L) else source.durationMs
    val budget=if(high) Int.MAX_VALUE else videoBudget(options.targetMb.coerceIn(5,60),duration.coerceAtLeast(1),audio)
    val limit=when(preset) {
        StatusPreset.COMPAT->1_800_000;StatusPreset.DETAIL->3_500_000;StatusPreset.SMOOTH->4_500_000
        StatusPreset.ULTRA->8_000_000;StatusPreset.MAX->24_000_000
        else->if(scene==Scene.MOTION) 3_500_000 else 3_000_000
    }
    var edge=if(preset==StatusPreset.MAX) 3840 else if(preset==StatusPreset.COMPAT || budget<1_900_000) 1280 else 1920
    if(budget<700_000) edge=854
    if(budget<350_000) edge=640
    val dims=if(options.portrait) when(edge) {3840->Dimensions(2160,3840);1920->Dimensions(1080,1920);1280->Dimensions(720,1280);854->Dimensions(480,854);else->Dimensions(360,640)} else fitStatusDimensions(source.width,source.height,edge)
    val pixelRate=if(high) when(scene) {Scene.MOTION->0.16;Scene.TEXT->0.13;else->0.12}
        else when(scene) {Scene.MOTION->0.10;Scene.TEXT->0.075;else->0.07}
    val contentRate=(dims.width.toDouble()*dims.height*cap*pixelRate).roundToInt().coerceAtLeast(120_000)
    val sourceRate=if(high) Int.MAX_VALUE else source.bitrate.takeIf { it>0 }?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: Int.MAX_VALUE
    val bitrate=minOf(limit,budget,contentRate,sourceRate).coerceAtLeast(120_000)
    return QualityPlan(dims,bitrate,0,false,scene,source.hdr,cap,audio,2f,if(high) 0L else options.targetMb.coerceIn(5,60)*1_000_000L)
}
fun retryForSize(plan:QualityPlan,actualBytes:Long,targetBytes:Long):QualityPlan {
    require(actualBytes>0 && targetBytes>0)
    val next=(plan.bitrate*targetBytes.toDouble()/actualBytes*0.90).roundToInt().coerceAtLeast(120_000)
    return plan.copy(bitrate=minOf(plan.bitrate,next),copyOriginal=false)
}

data class LumaMetrics(val ssim:Double,val psnr:Double)
fun compareLuma(a:IntArray,b:IntArray,width:Int,height:Int):LumaMetrics {
    require(width>0 && height>0 && width.toLong()*height==a.size.toLong() && a.size==b.size)
    val c1=6.5025;val c2=58.5225
    var error=0.0;var score=0.0;var windows=0
    for(y0 in 0 until height step 8) for(x0 in 0 until width step 8) {
        var sa=0.0;var sb=0.0;var aa=0.0;var bb=0.0;var ab=0.0;var n=0
        for(y in y0 until minOf(y0+8,height)) for(x in x0 until minOf(x0+8,width)) {
            val i=y*width+x;val x1=a[i].toDouble();val x2=b[i].toDouble()
            sa+=x1;sb+=x2;aa+=x1*x1;bb+=x2*x2;ab+=x1*x2;error+=(x1-x2)*(x1-x2);n++
        }
        val ma=sa/n;val mb=sb/n
        val va=(aa/n-ma*ma).coerceAtLeast(0.0);val vb=(bb/n-mb*mb).coerceAtLeast(0.0);val cov=ab/n-ma*mb
        score+=(2*ma*mb+c1)*(2*cov+c2)/((ma*ma+mb*mb+c1)*(va+vb+c2));windows++
    }
    val mse=error/a.size
    return LumaMetrics((score/windows).coerceIn(-1.0,1.0),if(mse==0.0) Double.POSITIVE_INFINITY else 10*log10(255.0*255/mse))
}
fun aggregateLumaMetrics(scores:List<LumaMetrics>):LumaMetrics {
    require(scores.isNotEmpty())
    val mse=scores.map { if(it.psnr==Double.POSITIVE_INFINITY) 0.0 else 255.0*255.0/10.0.pow(it.psnr/10.0) }.average()
    return LumaMetrics(scores.map { it.ssim }.average(),if(mse==0.0) Double.POSITIVE_INFINITY else 10*log10(255.0*255.0/mse))
}
data class TrialScore(val preset:StatusPreset,val ssim:Double,val psnr:Double,val receivedBytes:Long)
fun bestTrial(scores:List<TrialScore>):TrialScore? {
    val distinct=scores.filter { it.ssim.isFinite() && it.ssim in -1.0..1.0 && !it.psnr.isNaN() && it.receivedBytes>0 }.groupBy { it.preset }.values.map { it.last() }
    if(distinct.size<2) return null
    return distinct.sortedWith(compareByDescending<TrialScore>{it.ssim}.thenByDescending{it.psnr}.thenBy{it.receivedBytes}).first()
}
