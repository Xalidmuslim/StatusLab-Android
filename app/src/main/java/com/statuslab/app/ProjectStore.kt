package com.statuslab.app

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

internal fun defaultStudioSettings() = MediaQualitySettings(
    photo=QualityOptions(statusPreset=StatusPreset.AUTO,copyCompatible=false),
    video=QualityOptions(statusPreset=StatusPreset.AUTO)
)
internal data class SavedProject(val files:List<Uri>,val settings:MediaQualitySettings)
internal class ProjectStore(private val preferences:SharedPreferences) {
    constructor(context:Context):this(context.getSharedPreferences("studio_project_v1",Context.MODE_PRIVATE))
    internal fun encodeOptions(o:QualityOptions)=JSONObject()
        .put("profile",o.profile?.name ?: "").put("scene",o.scene.name)
        .put("portrait",o.portrait).put("segment",o.segmentSeconds)
        .put("enhance",o.enhance).put("denoise",o.denoise)
        .put("copy",o.copyCompatible).put("preset",o.statusPreset?.name ?: "")
        .put("target",o.targetMb).put("photoEdge",o.photoMaxEdge ?: 0).put("photoJpeg",o.photoJpeg ?: 0)
        .put("photoFill",o.photoFill).put("photoX",photoAlignment(o.photoX).toDouble()).put("photoY",photoAlignment(o.photoY).toDouble())
        .put("photoBackground",o.photoBackground.name).put("photoColor",o.photoColor or 0xff000000.toInt())
        .put("photoLanczos",o.photoLanczos).put("adaptiveSegments",o.adaptiveSegments).put("photoJpeg444",o.photoJpeg444)
    internal fun decodeOptions(j:JSONObject,d:QualityOptions):QualityOptions = QualityOptions(
        profile=Profile.entries.firstOrNull { it.name==j.optString("profile") },
        scene=Scene.entries.firstOrNull { it.name==j.optString("scene") } ?: d.scene,
        portrait=j.optBoolean("portrait",d.portrait),
        segmentSeconds=j.optInt("segment",d.segmentSeconds).takeIf { it in listOf(0,30,60,90) } ?: 0,
        enhance=j.optBoolean("enhance",d.enhance),
        denoise=j.optBoolean("denoise",d.denoise),
        copyCompatible=j.optBoolean("copy",d.copyCompatible),
        statusPreset=StatusPreset.entries.firstOrNull { it.name==j.optString("preset") },
        targetMb=j.optInt("target",d.targetMb).coerceIn(5,60),
        photoMaxEdge=j.optInt("photoEdge").takeIf { it in listOf(1280,1600,1920,2560,3840) },
        photoJpeg=j.optInt("photoJpeg").takeIf { it in 80..100 },
        photoFill=j.optBoolean("photoFill",false),photoX=photoAlignment(j.optDouble("photoX",0.5).toFloat()),
        photoY=photoAlignment(j.optDouble("photoY",0.5).toFloat()),
        photoBackground=PhotoBackground.entries.firstOrNull { it.name==j.optString("photoBackground") } ?: PhotoBackground.WHITE,
        photoColor=j.optInt("photoColor",0xffffffff.toInt()) or 0xff000000.toInt(),
        photoLanczos=j.optBoolean("photoLanczos",false),adaptiveSegments=j.optBoolean("adaptiveSegments",false),photoJpeg444=j.optBoolean("photoJpeg444",false)
    )
    internal fun encode(files:List<Uri>,s:MediaQualitySettings)=JSONObject()
        .put("schema",1).put("files",JSONArray(files.distinct().take(20).map { it.toString() }))
        .put("photo",encodeOptions(s.photo)).put("video",encodeOptions(s.video))
    internal fun decode(j:JSONObject):SavedProject {
        require(j.optInt("schema")==1)
        val a=j.getJSONArray("files")
        val files=(0 until minOf(a.length(),20)).map { Uri.parse(a.getString(it)) }.filter { it.scheme=="content" || it.scheme=="file" }.distinct()
        val d=defaultStudioSettings()
        return SavedProject(files,MediaQualitySettings(decodeOptions(j.getJSONObject("photo"),d.photo),decodeOptions(j.getJSONObject("video"),d.video)))
    }
    fun load():SavedProject = runCatching { decode(JSONObject(preferences.getString("project",null) ?: return SavedProject(emptyList(),defaultStudioSettings()))) }.getOrElse { SavedProject(emptyList(),defaultStudioSettings()) }
    fun save(files:List<Uri>,settings:MediaQualitySettings) {
        preferences.edit().putString("project",encode(files,settings).toString()).apply()
    }
    fun markInterrupted(request:StudioRequest):Boolean {
        val j=encode(request.files,request.settings)
        request.lab?.let { j.put("lab",JSONObject().put("session",it.session).put("version",it.whatsappVersion).put("route",it.route).put("expanded",it.expanded).put("receiver",it.receiver).put("content",it.content)) }
        return preferences.edit().putString("interrupted",j.toString()).commit()
    }
    fun interrupted():StudioRequest?=runCatching {
        val j=JSONObject(preferences.getString("interrupted",null) ?: return null)
        val p=decode(j)
        if(p.files.isEmpty()) return null
        val lab=j.optJSONObject("lab")?.let { LabRequest(it.getString("session"),it.getString("version"),it.getString("route"),it.optBoolean("expanded",false),it.optString("receiver").take(60),it.optString("content").take(60)) }
        StudioRequest(p.files,p.settings,lab)
    }.getOrNull()
    fun clearInterrupted() { preferences.edit().remove("interrupted").commit() }
}
