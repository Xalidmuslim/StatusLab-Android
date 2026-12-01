package com.statuslab.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import kotlinx.coroutines.*
import org.json.JSONObject
import kotlin.math.abs
import java.io.File

data class LabMeasurement(
    val score:TrialScore,
    val exportMetrics:LumaMetrics,
    val receivedFacts:MediaFacts,
    val sourceBytes:Long?,
    val exportedBytes:Long,
    val sampleCount:Int
)
private fun sampledLuma(bitmap:Bitmap,width:Int,height:Int):IntArray {
    val scaled=Bitmap.createScaledBitmap(bitmap,width,height,true)
    try {
        val p=IntArray(width*height)
        scaled.getPixels(p,0,width,0,0,width,height)
        return p.map { (77*Color.red(it)+150*Color.green(it)+29*Color.blue(it))/256 }.toIntArray()
    } finally { if(scaled!==bitmap) scaled.recycle() }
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
    val dims=fitDimensions(source.facts.width,source.facts.height,384)
    val times=if(source.facts.video) listOf(0.10,0.50,0.90).map { (source.facts.durationMs*it*1000).toLong() } else listOf(0L)
    val receivedScores=mutableListOf<LumaMetrics>();val exportedScores=mutableListOf<LumaMetrics>()
    val exportedUri=Uri.fromFile(output.file)
    for(time in times) {
        ensureActive()
        fun sample(uri:Uri):IntArray {
            val b=thumb(context,uri,source.facts.video,512,time,true) ?: error("Не удалось декодировать кадр")
            try { return sampledLuma(b,dims.width,dims.height) } finally { b.recycle() }
        }
        val original=sample(output.original);val encoded=sample(exportedUri);val after=sample(received)
        receivedScores+=compareLuma(original,after,dims.width,dims.height)
        exportedScores+=compareLuma(encoded,after,dims.width,dims.height)
    }
    fun mean(scores:List<LumaMetrics>):LumaMetrics {
        val psnr=scores.map { it.psnr }.filter { it.isFinite() }
        return LumaMetrics(scores.map { it.ssim }.average(),if(psnr.isEmpty()) Double.POSITIVE_INFINITY else psnr.average())
    }
    val m=mean(receivedScores)
    LabMeasurement(TrialScore(tag.preset,m.ssim,m.psnr,receivedSize),mean(exportedScores),result.facts,source.bytes,output.file.length(),times.size)
}
data class CalibratedProfile(val preset:StatusPreset,val whatsappVersion:String,val route:String,val profileVersion:String,val score:Double,val savedAt:Long,val video:Boolean)
class LabStore(context:Context) {
    private val preferences=context.getSharedPreferences("statuslab_calibration",Context.MODE_PRIVATE)
    private fun key(video:Boolean)="last_"+if(video) "video" else "photo"
    fun get(video:Boolean):CalibratedProfile?=runCatching {
        val j=JSONObject(preferences.getString(key(video),null) ?: return null)
        val profile=CalibratedProfile(StatusPreset.valueOf(j.getString("preset")),j.getString("whatsapp"),j.getString("route"),j.getString("profile"),j.getDouble("ssim"),j.getLong("date"),video)
        profile.takeIf { it.profileVersion==STATUS_PROFILE_VERSION && it.score.isFinite() && it.score in -1.0..1.0 && (video || it.preset!=StatusPreset.SMOOTH) }
    }.getOrNull()
    fun save(video:Boolean,tag:TrialTag,score:TrialScore):CalibratedProfile {
        require(tag.preset==score.preset && tag.profileVersion==STATUS_PROFILE_VERSION)
        val p=CalibratedProfile(score.preset,tag.whatsappVersion,tag.route,tag.profileVersion,score.ssim,System.currentTimeMillis(),video)
        val json=JSONObject().put("preset",p.preset.name).put("whatsapp",p.whatsappVersion).put("route",p.route).put("profile",p.profileVersion).put("ssim",p.score).put("date",p.savedAt).toString()
        preferences.edit().putString(key(video),json).putString("record_"+key(video)+"_"+p.profileVersion+"_"+p.whatsappVersion+"_"+p.route,json).apply()
        return p
    }
}
