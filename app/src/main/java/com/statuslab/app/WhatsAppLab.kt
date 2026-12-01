package com.statuslab.app

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.*
import org.json.JSONObject
import kotlin.math.abs

data class LabMeasurement(
    val score:TrialScore,
    val exportMetrics:LumaMetrics,
    val receivedFacts:MediaFacts,
    val sourceBytes:Long?,
    val exportedBytes:Long,
    val sampleCount:Int,
    val detailColor:DetailColorMetrics,
    val sourceIdentical:Boolean=false,val exportIdentical:Boolean=false
)
data class ControlMeasurement(
    val session:String,val metrics:LumaMetrics,val detailColor:DetailColorMetrics,
    val receivedFacts:MediaFacts,val receivedBytes:Long,val sampleCount:Int,val byteIdentical:Boolean=false
)
private fun sampledRgb(bitmap:Bitmap,width:Int,height:Int):IntArray {
    val scaled=Bitmap.createScaledBitmap(bitmap,width,height,true)
    try {
        val p=IntArray(width*height)
        scaled.getPixels(p,0,width,0,0,width,height)
        return p
    } finally { if(scaled!==bitmap) scaled.recycle() }
}
private fun frameLuma(pixels:IntArray)=IntArray(pixels.size) { lumaOf(pixels[it]) }
private fun labTimes(source:MediaFacts)=if(source.video) listOf(0.10,0.50,0.90).map { (source.durationMs*it*1000).toLong() } else listOf(0L)
private fun labFrame(context:Context,uri:Uri,video:Boolean,dims:Dimensions,time:Long):IntArray {
    val b=thumb(context,uri,video,1080,time,true) ?: error("Не удалось декодировать кадр")
    try { return sampledRgb(b,dims.width,dims.height) } finally { b.recycle() }
}
private fun compatibleGeometry(source:MediaFacts,other:MediaFacts):Boolean {
    if(source.video!=other.video) return false
    val a=source.width.toDouble()/source.height;val b=other.width.toDouble()/other.height
    if(abs(a/b-1)>0.025) return false
    return !source.video || abs(source.durationMs-other.durationMs)<=maxOf(500L,(source.durationMs*0.03).toLong())
}
suspend fun measureTrial(context:Context,output:StudioOutput,received:Uri):LabMeasurement=withContext(Dispatchers.IO) {
    val tag=requireNotNull(output.trial)
    val source=inspectStudio(context,output.original,analyze=false)
    val result=inspectStudio(context,received,analyze=false)
    val exported=output.facts
    require(compatibleGeometry(source.facts,exported) && compatibleGeometry(source.facts,result.facts)) { "Различаются пропорции, тип или длительность. Сравните тот же файл без обрезки." }
    val receivedSize=result.bytes ?: error("Размер полученного файла неизвестен")
    require(receivedSize>0)
    val dims=fitDimensions(source.facts.width,source.facts.height,1080)
    val times=labTimes(source.facts)
    val receivedScores=mutableListOf<LumaMetrics>();val exportedScores=mutableListOf<LumaMetrics>()
    val detailScores=mutableListOf<DetailColorMetrics>()
    val exportedUri=Uri.fromFile(output.file)
    for(time in times) {
        ensureActive()
        val original=labFrame(context,output.original,source.facts.video,dims,time)
        val after=labFrame(context,received,source.facts.video,dims,time)
        val afterLuma=frameLuma(after)
        receivedScores+=compareLuma(frameLuma(original),afterLuma,dims.width,dims.height)
        detailScores+=compareDetailColor(original,after,dims.width,dims.height)
        val encoded=labFrame(context,exportedUri,source.facts.video,dims,time)
        exportedScores+=compareLuma(frameLuma(encoded),afterLuma,dims.width,dims.height)
    }
    val m=aggregateLumaMetrics(receivedScores)
    val receivedHash=mediaSha256(context,received)
    LabMeasurement(TrialScore(tag.preset,m.ssim,m.psnr,receivedSize),aggregateLumaMetrics(exportedScores),result.facts,source.bytes,output.file.length(),times.size,aggregateDetailColor(detailScores),
        mediaSha256(context,output.original)==receivedHash,mediaSha256(context,exportedUri)==receivedHash)
}

suspend fun measureControl(context:Context,output:StudioOutput,received:Uri):ControlMeasurement=withContext(Dispatchers.IO) {
    val tag=requireNotNull(output.trial)
    val source=inspectStudio(context,output.original,analyze=false)
    val result=inspectStudio(context,received,analyze=false)
    require(compatibleGeometry(source.facts,result.facts)) { "Контроль должен быть тем же оригиналом без обрезки или изменения длительности." }
    val bytes=result.bytes ?: error("Размер контрольного статуса неизвестен")
    require(bytes>0)
    val dims=fitDimensions(source.facts.width,source.facts.height,1080)
    val times=labTimes(source.facts)
    val luma=mutableListOf<LumaMetrics>();val detail=mutableListOf<DetailColorMetrics>()
    for(time in times) {
        ensureActive()
        val a=labFrame(context,output.original,source.facts.video,dims,time)
        val b=labFrame(context,received,source.facts.video,dims,time)
        luma+=compareLuma(frameLuma(a),frameLuma(b),dims.width,dims.height)
        detail+=compareDetailColor(a,b,dims.width,dims.height)
    }
    ControlMeasurement(tag.session,aggregateLumaMetrics(luma),aggregateDetailColor(detail),result.facts,bytes,times.size,mediaSha256(context,output.original)==mediaSha256(context,received))
}

data class CalibratedProfile(val preset:StatusPreset,val whatsappVersion:String,val route:String,val profileVersion:String,val score:Double,val savedAt:Long,val video:Boolean,val controlSsim:Double?=null)
class LabStore(context:Context) {
    private val preferences=context.getSharedPreferences("statuslab_calibration",Context.MODE_PRIVATE)
    private fun key(video:Boolean)="last_"+if(video) "video" else "photo"
    fun get(video:Boolean):CalibratedProfile?=runCatching {
        val j=JSONObject(preferences.getString(key(video),null) ?: return null)
        val profile=CalibratedProfile(StatusPreset.valueOf(j.getString("preset")),j.getString("whatsapp"),j.getString("route"),j.getString("profile"),j.getDouble("ssim"),j.getLong("date"),video,j.optDouble("controlSsim",Double.NaN).takeIf { it.isFinite() })
        profile.takeIf { it.profileVersion==profileVersionFor(video) && it.score.isFinite() && it.score in -1.0..1.0 &&
            it.controlSsim?.let { baseline -> baseline in -1.0..1.0 && it.score-baseline>CONTROL_SSIM_MARGIN }==true &&
            it.preset in availableStatusPresets(video) && it.preset!=StatusPreset.ORIGINAL }
    }.getOrNull()
    fun save(video:Boolean,tag:TrialTag,score:TrialScore,control:ControlMeasurement):CalibratedProfile {
        require(tag.preset==score.preset && tag.profileVersion==profileVersionFor(video) && tag.session==control.session)
        require(control.receivedFacts.video==video && control.metrics.ssim in -1.0..1.0 && score.ssim in -1.0..1.0 &&
            score.ssim-control.metrics.ssim>CONTROL_SSIM_MARGIN)
        val p=CalibratedProfile(score.preset,tag.whatsappVersion,tag.route,tag.profileVersion,score.ssim,System.currentTimeMillis(),video,control.metrics.ssim)
        val json=JSONObject().put("preset",p.preset.name).put("whatsapp",p.whatsappVersion).put("route",p.route).put("profile",p.profileVersion).put("ssim",p.score).put("controlSsim",control.metrics.ssim).put("date",p.savedAt).toString()
        preferences.edit().putString(key(video),json).putString("record_"+key(video)+"_"+p.profileVersion+"_"+p.whatsappVersion+"_"+p.route,json).apply()
        return p
    }
}
