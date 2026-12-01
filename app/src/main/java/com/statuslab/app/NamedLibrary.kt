package com.statuslab.app

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class LibraryEntry(val id:String,val name:String,val files:List<Uri>,val settings:MediaQualitySettings,val savedAt:Long)
internal class NamedLibrary(private val prefs:SharedPreferences) {
    constructor(context:Context):this(context.getSharedPreferences("studio_named_v1",Context.MODE_PRIVATE))
    private val codec=ProjectStore(prefs)
    private fun read(key:String):List<LibraryEntry> {
        val array=runCatching { JSONArray(prefs.getString(key,"[]")) }.getOrElse { JSONArray() }
        return (0 until minOf(array.length(),20)).mapNotNull { i ->
            runCatching {
                val j=array.getJSONObject(i);val data=codec.decode(j.getJSONObject("project"))
                LibraryEntry(j.getString("id"),j.getString("name"),data.files,data.settings,j.getLong("date"))
            }.getOrNull()
        }
    }
    private fun write(key:String,entries:List<LibraryEntry>):Boolean {
        val array=JSONArray()
        entries.forEach { p -> array.put(JSONObject().put("id",p.id).put("name",p.name).put("date",p.savedAt).put("project",codec.encode(p.files,p.settings))) }
        return prefs.edit().putString(key,array.toString()).commit()
    }
    fun presets()=read("presets")
    fun projects()=read("projects")
    private fun save(key:String,name:String,files:List<Uri>,settings:MediaQualitySettings):Boolean {
        val title=name.trim().take(60)
        if(title.isEmpty()) return false
        val entries=read(key)
        if(entries.size>=20 || entries.any { it.name.equals(title,true) }) return false
        return write(key,listOf(LibraryEntry(UUID.randomUUID().toString(),title,files.distinct().take(20),settings,System.currentTimeMillis()))+entries)
    }
    fun savePreset(name:String,settings:MediaQualitySettings)=save("presets",name,emptyList(),settings)
    fun saveProject(name:String,files:List<Uri>,settings:MediaQualitySettings):Boolean =
        files.isNotEmpty() && files.all { it.scheme=="content" } && save("projects",name,files,settings)
    fun deletePreset(id:String)=write("presets",presets().filterNot { it.id==id })
    fun deleteProject(id:String)=write("projects",projects().filterNot { it.id==id })
    fun retains(uri:Uri)=projects().any { uri in it.files }
}
