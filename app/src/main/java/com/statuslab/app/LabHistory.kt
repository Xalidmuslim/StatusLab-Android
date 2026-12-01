package com.statuslab.app

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

internal data class LabHistoryEntry(
    val session:String,val variant:String,val version:String,val route:String,
    val sender:String,val receiver:String,val content:String,val video:Boolean,
    val ssim:Double,val psnr:Double,val width:Int,val height:Int,val fps:Int,val bytes:Long,
    val sourceIdentical:Boolean,val exportIdentical:Boolean,val date:Long,
    val profileVersion:String="",val chromaMae:Double?=null,val edgeLoss:Double?=null
)
internal class LabHistory(private val prefs:SharedPreferences) {
    constructor(context:Context):this(context.getSharedPreferences("statuslab_lab_history_v1",Context.MODE_PRIVATE))
    private fun encode(m:LabHistoryEntry)=JSONObject()
        .put("session",m.session).put("variant",m.variant).put("version",m.version).put("route",m.route)
        .put("sender",m.sender).put("receiver",m.receiver).put("content",m.content).put("video",m.video)
        .put("ssim",m.ssim).put("psnr",if(m.psnr.isInfinite()) "infinity" else m.psnr.toString())
        .put("width",m.width).put("height",m.height).put("fps",m.fps).put("bytes",m.bytes)
        .put("sourceIdentical",m.sourceIdentical).put("exportIdentical",m.exportIdentical).put("date",m.date)
        .put("profileVersion",m.profileVersion).put("chromaMae",m.chromaMae ?: JSONObject.NULL)
        .put("edgeLoss",m.edgeLoss ?: JSONObject.NULL)
    fun read():List<LabHistoryEntry> {
        val a=runCatching { JSONArray(prefs.getString("entries","[]")) }.getOrElse { JSONArray() }
        return (0 until minOf(a.length(),100)).mapNotNull { i ->
            runCatching {
                val j=a.getJSONObject(i)
                LabHistoryEntry(j.getString("session"),j.getString("variant"),j.getString("version"),j.getString("route"),
                    j.getString("sender"),j.getString("receiver"),j.getString("content"),j.getBoolean("video"),
                    j.getDouble("ssim"),if(j.getString("psnr")=="infinity") Double.POSITIVE_INFINITY else j.getString("psnr").toDouble(),
                    j.getInt("width"),j.getInt("height"),j.getInt("fps"),j.getLong("bytes"),
                    j.getBoolean("sourceIdentical"),j.getBoolean("exportIdentical"),j.getLong("date"),j.optString("profileVersion"),
                    j.optDouble("chromaMae",Double.NaN).takeIf { it.isFinite() },
                    j.optDouble("edgeLoss",Double.NaN).takeIf { it.isFinite() })
            }.getOrNull()?.takeIf { it.ssim in -1.0..1.0 && !it.psnr.isNaN() && it.bytes>0 && it.width>0 && it.height>0 }
        }.sortedByDescending { it.date }
    }
    @Synchronized fun save(entry:LabHistoryEntry):Boolean=runCatching {
        require(entry.ssim in -1.0..1.0 && !entry.psnr.isNaN() && entry.bytes>0)
        val rows=(listOf(entry)+read().filterNot { it.session==entry.session && it.variant==entry.variant }).sortedByDescending { it.date }.take(100)
        val a=JSONArray();rows.forEach { a.put(encode(it)) }
        prefs.edit().putString("entries",a.toString()).commit()
    }.getOrDefault(false)
    @Synchronized fun clear()=prefs.edit().remove("entries").commit()
}
internal fun historyTrial(out:StudioOutput,m:LabMeasurement):LabHistoryEntry {
    val tag=requireNotNull(out.trial)
    val f=m.receivedFacts
    return LabHistoryEntry(tag.session,tag.preset.label,tag.whatsappVersion,tag.route,Build.MODEL,tag.receiver,tag.content,
        f.video,m.score.ssim,m.score.psnr,f.width,f.height,f.fps,m.score.receivedBytes,m.sourceIdentical,m.exportIdentical,
        System.currentTimeMillis(),tag.profileVersion,m.detailColor.chromaMae,m.detailColor.edgeLoss)
}
internal fun historyControl(out:StudioOutput,m:ControlMeasurement):LabHistoryEntry {
    val tag=requireNotNull(out.trial);val f=m.receivedFacts
    return LabHistoryEntry(tag.session,"Контроль",tag.whatsappVersion,tag.route,Build.MODEL,tag.receiver,tag.content,
        f.video,m.metrics.ssim,m.metrics.psnr,f.width,f.height,f.fps,m.receivedBytes,m.byteIdentical,false,
        System.currentTimeMillis(),tag.profileVersion,m.detailColor.chromaMae,m.detailColor.edgeLoss)
}
