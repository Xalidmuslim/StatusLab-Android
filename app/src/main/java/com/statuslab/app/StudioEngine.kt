package com.statuslab.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.StatFs
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.FrameDropEffect
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import androidx.media3.effect.GlEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.roundToInt

data class StudioInput(val uri: Uri,val facts: MediaFacts,val bytes: Long?)
data class StudioOutput(
    val file: File,val mime: String,val facts: MediaFacts,
    val copied: Boolean,val fallback: Boolean,val original: Uri,
    val trial: TrialTag? = null,val requestedPlan: QualityPlan? = null,val targetExceeded:Boolean = false,
    val photoPreset:StatusPreset?=null,val actualJpeg:Int?=null,
    val sourceSegment:Segment?=null,val sourceBytes:Long?=null,
    val warnings:List<String> = emptyList(),val videoConversion:String?=null
)
data class TrialTag(val session:String,val preset:StatusPreset,val whatsappVersion:String,val route:String,val profileVersion:String=STATUS_PROFILE_VERSION,val receiver:String="",val content:String="")
data class LabRequest(val session:String,val whatsappVersion:String,val route:String,val expanded:Boolean=false,val receiver:String="",val content:String="")
data class StudioRequest(val files: List<Uri>,val settings: MediaQualitySettings,val lab:LabRequest?=null)

private fun mimeOfFile(file: File) = exportMime(file.extension)
fun studioExports(context: Context): File = File(context.filesDir,"exports").apply { check(isDirectory || mkdirs()) }
internal fun exportDirectories(context:Context)=listOf(studioExports(context),File(context.cacheDir,"exports"))

fun thumb(context: Context, uri: Uri, video: Boolean, edge: Int = 640, timeUs: Long = 0, exactFrame:Boolean=false): Bitmap? =
    runCatching {
        if(video) {
            val r=MediaMetadataRetriever()
            try {
                r.setDataSource(context,uri)
                val w=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 640
                val h=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 640
                val rotation=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                val dims=fitDimensions(if(rotation%180!=0) h else w,if(rotation%180!=0) w else h,edge)
                r.getScaledFrameAtTime(timeUs,if(exactFrame) MediaMetadataRetriever.OPTION_CLOSEST else MediaMetadataRetriever.OPTION_CLOSEST_SYNC,dims.width,dims.height)
            } finally { r.release() }
        } else ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,uri)) { d,info,_ ->
            val s=minOf(1.0,edge.toDouble()/maxOf(info.size.width,info.size.height))
            d.setTargetSize((info.size.width*s).roundToInt().coerceAtLeast(1),(info.size.height*s).roundToInt().coerceAtLeast(1))
            d.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
            d.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
        }
    }.getOrNull()

private fun lumaSamples(bitmap: Bitmap): IntArray {
    val small=Bitmap.createScaledBitmap(bitmap,48,48,true)
    val pixels=IntArray(48*48)
    try { small.getPixels(pixels,0,48,0,0,48,48) }
    finally { if(small !== bitmap) small.recycle() }
    return pixels.map { (Color.red(it)*77+Color.green(it)*150+Color.blue(it)*29)/256 }.toIntArray()
}
private fun sceneStats(context: Context, uri: Uri, video: Boolean, durationMs: Long,startMs:Long=0L): Pair<Double,Double> {
    val a=thumb(context,uri,video,160,startMs*1000L,startMs>0) ?: return 0.0 to 0.0
    val p=try { lumaSamples(a) } finally { a.recycle() }
    var edge=0L
    for(y in 0 until 47) for(x in 0 until 47) {
        val i=y*48+x
        edge+=abs(p[i]-p[i+1])+abs(p[i]-p[i+48])
    }
    var last=p;var changes=0.0;var count=0
    if(video && durationMs>500) {
        for(time in segmentSampleTimes(startMs,durationMs).drop(1)) {
            val b=thumb(context,uri,true,160,time*1000L,true) ?: continue
            val q=try { lumaSamples(b) } finally { b.recycle() }
            changes+=last.indices.sumOf { abs(last[it]-q[it]) }.toDouble()/(last.size*255)
            last=q;count++
        }
    }
    return edge.toDouble()/(47*47*2*255) to (if(count>0) changes/count else 0.0)
}
private fun trackInfo(context: Context, uri: Uri): List<MediaFormat> {
    val extractor=MediaExtractor()
    try {
        extractor.setDataSource(context,uri,null)
        return (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
    } finally { extractor.release() }
}
private fun MediaFormat.intOrNull(key: String) = runCatching { getInteger(key) }.getOrNull()
private fun MediaFormat.mimeOrNull() = runCatching { getString(MediaFormat.KEY_MIME) }.getOrNull()
fun inspectStudio(context: Context, uri: Uri, mimeOverride: String? = null, analyze: Boolean = true): StudioInput {
    val resolver=context.contentResolver
    val mime=mimeOverride ?: resolver.getType(uri) ?: throw IllegalArgumentException("Тип файла неизвестен")
    val bytes=runCatching { resolver.openAssetFileDescriptor(uri,"r")?.use { it.length.takeIf { n -> n>=0 } } }.getOrNull()
    if(mime.startsWith("image/")) {
        var w=0; var h=0
        val b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri)) { decoder,info,_ ->
            w=info.size.width; h=info.size.height
            decoder.setTargetSampleSize(maxOf(1,maxOf(w,h)/64))
        }
        b.recycle()
        require(w>=2 && h>=2)
        val stats=if(analyze) sceneStats(context,uri,false,0) else 0.0 to 0.0
        return StudioInput(uri,MediaFacts(w,h,false,0,0,0,null,null,mime,false,stats.first,stats.second),bytes)
    }
    require(mime.startsWith("video/")) { "Выберите фотографию или видео" }
    val r=MediaMetadataRetriever()
    try {
        r.setDataSource(context,uri)
        fun meta(key:Int)=r.extractMetadata(key)
        val w=meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val h=meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val rotation=meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val containerDuration=meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val bitrate=meta(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
        require(w>=2 && h>=2 && containerDuration>0) { "Не удалось прочитать видео" }
        val tracks=trackInfo(context,uri)
        val v=tracks.firstOrNull { it.mimeOrNull()?.startsWith("video/")==true } ?: error("Видеодорожка отсутствует")
        val audio=tracks.firstOrNull { it.mimeOrNull()?.startsWith("audio/")==true }
        val duration=videoTimelineDurationMs(containerDuration,runCatching { v.getLong(MediaFormat.KEY_DURATION) }.getOrNull())
        val fps=v.intOrNull(MediaFormat.KEY_FRAME_RATE) ?: 0
        val transfer=v.intOrNull(MediaFormat.KEY_COLOR_TRANSFER)
        val hdr=transfer==MediaFormat.COLOR_TRANSFER_ST2084 || transfer==MediaFormat.COLOR_TRANSFER_HLG ||
            v.mimeOrNull()=="video/dolby-vision"
        val stats=if(analyze) sceneStats(context,uri,true,duration) else 0.0 to 0.0
        return StudioInput(uri,MediaFacts(if(rotation%180!=0) h else w,if(rotation%180!=0) w else h,true,fps,bitrate,duration,v.mimeOrNull(),audio?.mimeOrNull(),mime,hdr,stats.first,stats.second),bytes)
    } finally { r.release() }
}

private suspend fun copyStream(context: Context, uri: Uri, target: File) = withContext(Dispatchers.IO) {
    val input=context.contentResolver.openInputStream(uri) ?: error("Не удалось открыть оригинал")
    input.use { from -> target.outputStream().use { to ->
        val buffer=ByteArray(128*1024)
        while(true) { ensureActive(); val n=from.read(buffer); if(n<0) break; to.write(buffer,0,n) }
    } }
}
private fun boundedColor(value:Int,near:Int,limit:Int)=value.coerceIn(maxOf(0,near-limit),minOf(255,near+limit))
internal suspend fun improvePhoto(bitmap: Bitmap, denoise:Boolean, sharpen:Boolean, smart:Boolean=false) {
    if(!denoise && !sharpen) return
    val w=bitmap.width;val h=bitmap.height
    if(w<3 || h<3) return
    // Keep only three original rows and one output row, not two full-frame arrays.
    var prev=IntArray(w);var current=IntArray(w);var next=IntArray(w);val dst=IntArray(w)
    bitmap.getPixels(prev,0,w,0,0,w,1)
    bitmap.getPixels(current,0,w,0,1,w,1)
    val ctx=currentCoroutineContext()
    for(y in 1 until h-1) {
        ctx.ensureActive()
        bitmap.getPixels(next,0,w,0,y+1,w,1)
        current.copyInto(dst)
        for(x in 1 until w-1) {
            val p=current[x];val l=current[x-1];val r=current[x+1];val u=prev[x];val d=next[x]
            if(smart) {
                dst[x]=smartPhotoPixel(p,l,r,u,d,denoise,sharpen)
                continue
            }
            fun channel(get:(Int)->Int):Int {
                val center=get(p);val a=get(l);val b=get(r);val c=get(u);val e=get(d)
                val mean=(a+b+c+e)/4
                var value=center
                if(denoise && maxOf(abs(a-center),abs(b-center),abs(c-center),abs(e-center))<=14) value=(2*center+mean)/3
                if(sharpen && abs(center-mean)>5) value+=(center-mean).coerceIn(-40,40)/4
                return boundedColor(value,center,12)
            }
            dst[x]=Color.rgb(channel(Color::red),channel(Color::green),channel(Color::blue))
        }
        bitmap.setPixels(dst,0,w,0,y,w,1)
        val old=prev;prev=current;current=next;next=old
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal class ForceAudioEncode:BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat:AudioProcessor.AudioFormat)=inputAudioFormat
    override fun queueInput(inputBuffer:ByteBuffer) {
        // Media3 polls with the shared EMPTY_BUFFER. BaseAudioProcessor initially
        // owns that exact same buffer; copying it onto itself throws.
        if(!inputBuffer.hasRemaining()) return
        val output=replaceOutputBuffer(inputBuffer.remaining())
        output.put(inputBuffer);output.flip()
    }
}
@androidx.annotation.OptIn(UnstableApi::class)
class StudioEngine(private val context: Context) {
    private suspend fun photo(input: StudioInput, options: QualityOptions, plan: QualityPlan, file: File):Int? = withContext(Dispatchers.IO) {
        if(maxOf(plan.dimensions.width,plan.dimensions.height)>2560) {
            val manager=context.getSystemService(android.app.ActivityManager::class.java)
            val bytes=plan.dimensions.width.toLong()*plan.dimensions.height*8
            check(!manager.isLowRamDevice && bytes<manager.memoryClass*1024L*1024L/2) { "Недостаточно памяти для Max/PNG: выберите меньшее разрешение или Оригинал" }
        }
        var source=ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,input.uri)) { decoder,info,_ ->
            val fill=options.portrait && options.photoFill
            val wanted=if(fill) maxOf(plan.dimensions.width.toDouble()/info.size.width,plan.dimensions.height.toDouble()/info.size.height)
                else minOf(plan.dimensions.width.toDouble()/info.size.width,plan.dimensions.height.toDouble()/info.size.height)
            // Bound even extreme panoramas; the crop mode may upscale the selected region.
            val limit=4096.0/maxOf(info.size.width,info.size.height)
            val manager=context.getSystemService(android.app.ActivityManager::class.java)
            val scale=if(options.photoLanczos && wanted<1.0)
                minOf(1.0,maxOf(minOf(wanted,limit),professionalDecodeEdge(manager.isLowRamDevice,manager.memoryClass).toDouble()/maxOf(info.size.width,info.size.height)))
                else minOf(1.0,wanted,limit)
            decoder.setTargetSize((info.size.width*scale).roundToInt().coerceAtLeast(1),(info.size.height*scale).roundToInt().coerceAtLeast(1))
            decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
        }
        try {
            if(options.photoLanczos) {
                val wanted=if(options.portrait && options.photoFill)
                    maxOf(plan.dimensions.width.toDouble()/source.width,plan.dimensions.height.toDouble()/source.height)
                    else minOf(plan.dimensions.width.toDouble()/source.width,plan.dimensions.height.toDouble()/source.height)
                val scale=minOf(1.0,wanted)
                val w=(source.width*scale).roundToInt().coerceAtLeast(1)
                val h=(source.height*scale).roundToInt().coerceAtLeast(1)
                if(w<source.width || h<source.height) {
                    val resized=lanczosResize(source,w,h)
                    source.recycle();source=resized
                }
            }
            val w=if(options.portrait) plan.dimensions.width else source.width
            val h=if(options.portrait) plan.dimensions.height else source.height
            val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            try {
                val canvas=Canvas(out)
                drawPhotoCanvas(canvas,source,w,h,options)
                source.recycle()
                improvePhoto(out,options.denoise,options.enhance,smart=options.statusPreset!=null)
                if(plan.png) {
                    currentCoroutineContext().ensureActive()
                    file.outputStream().use { check(out.compress(Bitmap.CompressFormat.PNG,100,it)) }
                    return@withContext null
                }
                var quality=plan.jpeg
                do {
                    currentCoroutineContext().ensureActive()
                    if(options.photoJpeg444) check(Jpeg444.encode(out,file,quality.coerceIn(80,100))) { "Ошибка JPEG 4:4:4" }
                    else file.outputStream().use { check(out.compress(Bitmap.CompressFormat.JPEG,quality,it)) }
                    if(plan.jpegTargetBytes<=0 || file.length()<=plan.jpegTargetBytes || quality<=plan.minJpeg) break
                    quality=maxOf(plan.minJpeg,quality-3)
                } while(true)
                quality
            } finally { out.recycle() }
        } finally { if(!source.isRecycled) source.recycle() }
    }

    private suspend fun video(input: StudioInput, options: QualityOptions, plan: QualityPlan, segment: Segment, file: File, progress:(Int)->Unit):String = coroutineScope {
        var transformer: Transformer?=null
        val polling=launch {
            val holder=ProgressHolder()
            while(isActive) { transformer?.let { if(it.getProgress(holder)==Transformer.PROGRESS_STATE_AVAILABLE) progress(holder.progress) };delay(250) }
        }
        try {
            suspendCancellableCoroutine<String> { continuation ->
                val item=MediaItem.Builder().setUri(input.uri).apply {
                    if(segment.startMs!=0L || segment.endMs<input.facts.durationMs) setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(segment.startMs).setEndPositionMs(segment.endMs).build())
                }.build()
                val effects=mutableListOf<androidx.media3.common.Effect>()
                if(!plan.smartCopy) {
                    val presentation=Presentation.createForWidthAndHeight(plan.dimensions.width,plan.dimensions.height,Presentation.LAYOUT_SCALE_TO_FIT)
                    // Force encoding only for explicit transcoding profiles.
                    effects.add(GlEffect { c,hdr -> presentation.toGlShaderProgram(c,hdr) })
                    if(options.denoise) effects.add(GaussianBlur(0.6f))
                    if(plan.frameCap>0 && (input.facts.fps<=0 || input.facts.fps>plan.frameCap)) effects.add(FrameDropEffect.createDefaultFrameDropEffect(plan.frameCap.toFloat()))
                }
                val audioEffects=if(!plan.smartCopy && plan.audioBitrate>0) listOf<AudioProcessor>(ForceAudioEncode()) else emptyList()
                val edited=EditedMediaItem.Builder(item).setEffects(Effects(audioEffects,effects)).build()
                val composition=Composition.Builder(EditedMediaItemSequence.Builder(edited).build()).apply {
                    if(plan.toneMap) setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                }.build()
                val builder=Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
                if(plan.smartCopy) {
                    if(segment.startMs!=0L || segment.endMs<input.facts.durationMs) builder.experimentalSetTrimOptimizationEnabled(true)
                } else {
                    val videoSettings=VideoEncoderSettings.Builder().setBitrate(plan.bitrate).apply {
                        if(plan.keyframeSeconds>0) setiFrameIntervalSeconds(plan.keyframeSeconds)
                    }.build()
                    val encoder=DefaultEncoderFactory.Builder(context).setRequestedVideoEncoderSettings(videoSettings).apply {
                        if(plan.audioBitrate>0) setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(plan.audioBitrate).build())
                    }.build()
                    builder.setEncoderFactory(encoder)
                }
                val t=builder.addListener(object: Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        val videoProcess=exportResult.videoConversionProcess
                        val audioProcess=exportResult.audioConversionProcess
                        val kind=when {
                            videoProcess==ExportResult.CONVERSION_PROCESS_TRANSMUXED &&
                                (audioProcess==ExportResult.CONVERSION_PROCESS_TRANSMUXED || audioProcess==ExportResult.CONVERSION_PROCESS_NA) -> "TRANSMUXED"
                            videoProcess==ExportResult.CONVERSION_PROCESS_TRANSMUXED || videoProcess==ExportResult.CONVERSION_PROCESS_TRANSMUXED_AND_TRANSCODED -> "PARTIAL"
                            videoProcess==ExportResult.CONVERSION_PROCESS_TRANSCODED -> "TRANSCODED"
                            else -> "UNKNOWN"
                        }
                        if(continuation.isActive) continuation.resume(kind)
                    }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { if(continuation.isActive) continuation.resumeWithException(exportException) }
                }).build()
                transformer=t
                try { t.start(composition,file.path) }
                catch(e:Exception) { if(continuation.isActive) continuation.resumeWithException(e) }
            }
        } finally { polling.cancel(); transformer?.cancel() }
    }

    suspend fun process(request: StudioRequest, status:(String,Int)->Unit, output:(StudioOutput)->Unit, failure:(String)->Unit) {
        require(request.files.isNotEmpty() && request.files.size<=20)
        val directory=withContext(Dispatchers.IO) { studioExports(context) }
        var totalParts=0
        require(request.lab==null || request.files.size==1)
        val labInput=if(request.lab!=null) withContext(Dispatchers.IO) { inspectStudio(context,request.files.single()) } else null
        val jobs=if(request.lab!=null && labInput!=null) {
            require(!labInput.facts.video || labInput.facts.durationMs<=90_000) { "Для лаборатории выберите видео до 90 секунд" }
            labPresets(labInput.facts.video,request.lab.expanded).map { preset -> Triple(labInput.uri,QualityOptions(statusPreset=preset,copyCompatible=false),TrialTag(request.lab.session,preset,request.lab.whatsappVersion,request.lab.route,profileVersionFor(labInput.facts.video),request.lab.receiver,request.lab.content)) }
        } else request.files.map { Triple(it,null,null) }
        jobs.forEachIndexed { index,job ->
            val (uri,overrideOptions,trial)=job
            currentCoroutineContext().ensureActive()
            try {
                status("Файл ${index+1} из ${jobs.size} · анализ",-1)
                val input=labInput ?: withContext(Dispatchers.IO) { inspectStudio(context,uri) }
                val options=overrideOptions ?: request.settings.forMedia(input.facts.video)
                if(options.statusPreset==StatusPreset.SMART_COPY)
                    require(smartCopyEligible(input.facts)) { "Smart Copy: нужен SDR MP4 с H.264 и AAC (или без звука). Для других видео используйте Ultra HD." }
                val segments=if(input.facts.video) splitSegments(input.facts.durationMs,if(options.statusPreset==StatusPreset.ORIGINAL) 0 else options.segmentSeconds) else listOf(Segment(0,0))
                check(totalParts+segments.size<=500) { "Лимит очереди: 500 выходных файлов" }
                totalParts+=segments.size
                segments.forEachIndexed { part,segment ->
                    currentCoroutineContext().ensureActive()
                    val planningFacts=if(shouldAnalyzeSegment(input.facts,options,segments.size)) {
                        status("Анализ фрагмента ${part+1}/${segments.size}",-1)
                        val stats=withContext(Dispatchers.IO) { sceneStats(context,input.uri,true,segment.endMs-segment.startMs,segment.startMs) }
                        input.facts.copy(edge=stats.first,motion=stats.second)
                    } else input.facts
                    val plan=planQuality(planningFacts,options,if(input.facts.video) segment.endMs-segment.startMs else null)
                    var actualPlan=plan
                    val extension=exportExtension(input.facts,plan) ?: error("Оригинал: поддерживаются JPEG, PNG и MP4; для остальных форматов поделитесь исходным файлом из галереи")
                    val finalFile=File(directory,"SL_"+System.currentTimeMillis()+"_"+UUID.randomUUID().toString().take(8)+"."+extension)
                    val file=File(directory,"pending_"+finalFile.name)
                    val mime=mimeOfFile(finalFile)
                    var copied=false;var fallback=false;var complete=false;var jpegQuality:Int?=null;var conversion:String?=null
                    try {
                        val estimate=if(plan.copyOriginal) input.bytes ?: 128_000_000 else if(input.facts.video) ((segment.endMs-segment.startMs)*(plan.bitrate.toLong()+192_000)/8000L).coerceAtLeast(8_000_000) else if(plan.png || maxOf(plan.dimensions.width,plan.dimensions.height)>2560) 96_000_000L else 32_000_000L
                        check(StatFs(directory.path).availableBytes>estimate+64_000_000L) { "Недостаточно свободного места" }
                        val label=if(trial!=null) "Lab · ${trial.preset.label}" else "Файл ${index+1}/${jobs.size} · часть ${part+1}/${segments.size}"
                        status(label,-1)
                        if(plan.copyOriginal) {
                            copyStream(context,input.uri,file)
                            if(options.statusPreset==StatusPreset.ORIGINAL) check(mediaSha256(context,input.uri)==mediaSha256(context,Uri.fromFile(file))) { "SHA-256 копии не совпадает с оригиналом" }
                            copied=true
                        }
                        else if(!input.facts.video) jpegQuality=photo(input,options,plan,file)
                        else {
                            try { conversion=video(input,options,plan,segment,file) { status(label,it) } }
                            catch(e:CancellationException) { throw e }
                            catch(e:Exception) {
                                if(e !is ExportException && !isRecoverableCodecError(e)) throw e
                                ProcessingDiagnostics.record(context,"Кодировщик: резервный режим",e)
                                file.delete();fallback=true
                                val safe=safeCodecPlan(plan)
                                actualPlan=safe
                                conversion=video(input,options.copy(denoise=false),safe,segment,file) { status("$label · резервный режим",it) }
                            }
                            if(actualPlan.videoTargetBytes>0 && file.length()>actualPlan.videoTargetBytes) {
                                val next=retryForSize(actualPlan,file.length(),actualPlan.videoTargetBytes)
                                if(next.bitrate<actualPlan.bitrate) {
                                    val alternative=File(directory,"retry_"+UUID.randomUUID()+".mp4")
                                    try {
                                        val retryConversion=video(input,if(fallback) options.copy(denoise=false) else options,next,segment,alternative) { status("$label · коррекция размера",it) }
                                        if(alternative.length() in 1 until file.length()) {
                                            val retryFacts=withContext(Dispatchers.IO) { inspectStudio(context,Uri.fromFile(alternative),mime,false).facts }
                                            if(retryFacts.video && retryFacts.durationMs>0 && alternative.renameTo(file)) { actualPlan=next;conversion=retryConversion }
                                        }
                                    } catch(ex:CancellationException) { throw ex }
                                      catch(ex:Exception) {
                                          // A failed optional retry must not destroy the first export.
                                          ProcessingDiagnostics.record(context,"Повторное кодирование",ex)
                                          /* Сохраняем первый экспорт. */
                                      }
                                    finally { alternative.delete() }
                                }
                            }
                        }
                        val facts=withContext(Dispatchers.IO) {
                            check(file.isFile && file.length()>0)
                            inspectStudio(context,Uri.fromFile(file),mime,false).facts
                        }
                        val target=if(input.facts.video) actualPlan.videoTargetBytes else actualPlan.jpegTargetBytes
                        val exceeded=target>0 && file.length()>target
                        withContext(Dispatchers.IO) { check(file.renameTo(finalFile)) { "Не удалось завершить запись файла" } }
                        complete=true
                        val fullSource=!input.facts.video || (segment.startMs==0L && segment.endMs==input.facts.durationMs)
                        val warnings=if(input.facts.video && !copied) videoConformance(input.facts,facts,plan,segment) else emptyList()
                        if(request.lab==null && input.uri.scheme=="content") {
                            val stored=withContext(Dispatchers.IO) { ExportHistory(context).save(finalFile,input.uri,request.settings,if(input.facts.video) segment else null) }
                            if(!stored) ProcessingDiagnostics.record(context,"История экспорта",IllegalStateException("Metadata save failed"))
                        }
                        output(StudioOutput(finalFile,mime,facts,copied,fallback,input.uri,trial,actualPlan,exceeded,if(input.facts.video) null else options.statusPreset,jpegQuality,if(input.facts.video) segment else null,input.bytes.takeIf { fullSource },warnings,conversion))
                    } finally { if(!complete) file.delete() }
                }
            } catch(e:CancellationException) { throw e }
              catch(e:Exception) {
                  ProcessingDiagnostics.record(context,"Обработка файла",e)
                  failure("Файл ${index+1}: ${e.javaClass.simpleName} · ${e.localizedMessage ?: "ошибка обработки"}")
              }
        }
    }
}
