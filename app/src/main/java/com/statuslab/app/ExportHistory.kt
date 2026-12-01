package com.statuslab.app

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File

internal data class ExportRecord(val original:Uri,val settings:MediaQualitySettings,val segment:Segment?)
internal class ExportHistory(context:Context,private val directory:File=File(context.filesDir,"export_metadata_v1")) {
    private val codec=ProjectStore(context)
    private fun metadata(export:File):File {
        require(isCompletedExportName(export.name))
        return File(directory,export.name+".json")
    }
    fun save(export:File,original:Uri,settings:MediaQualitySettings,segment:Segment?):Boolean=runCatching {
        require(export.isFile && export.length()>0 && original.scheme=="content")
        check(directory.isDirectory || directory.mkdirs())
        val j=codec.encode(listOf(original),settings)
        segment?.let { j.put("startMs",it.startMs).put("endMs",it.endMs) }
        val atomic=AtomicFile(metadata(export))
        val output=atomic.startWrite()
        try { output.write(j.toString().toByteArray(Charsets.UTF_8));atomic.finishWrite(output) }
        catch(e:Exception) { atomic.failWrite(output);throw e }
        true
    }.getOrDefault(false)
    private fun decode(file:File):ExportRecord?=runCatching {
        val j=JSONObject(AtomicFile(file).readFully().toString(Charsets.UTF_8));val saved=codec.decode(j)
        val uri=saved.files.single()
        require(uri.scheme=="content")
        val segment=if(j.has("startMs") && j.has("endMs")) Segment(j.getLong("startMs"),j.getLong("endMs")).takeIf { it.startMs>=0 && it.endMs>it.startMs } else null
        ExportRecord(uri,saved.settings,segment)
    }.getOrNull()
    fun load(export:File):ExportRecord?=if(export.isFile && isCompletedExportName(export.name)) decode(metadata(export)) else null
    fun retains(uri:Uri):Boolean=directory.listFiles().orEmpty().filter { it.name.endsWith(".json") }.any { decode(it)?.original==uri }
    fun remove(export:File) { if(isCompletedExportName(export.name)) AtomicFile(metadata(export)).delete() }
    fun prune(exports:List<File>) {
        val live=exports.filter { it.isFile && isCompletedExportName(it.name) }.map { it.name+".json" }.toSet()
        directory.listFiles().orEmpty().filter { it.name.endsWith(".json") && it.name !in live }.forEach { AtomicFile(it).delete() }
    }
}
