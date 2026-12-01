package com.statuslab.app

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import androidx.media3.transformer.Composition as MediaComposition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import java.io.File
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colors = if (androidx.compose.foundation.isSystemInDarkTheme()) darkColorScheme(primary=Color(0xFFA8DFCA)) else lightColorScheme(primary=Color(0xFF176B58), surface=Color(0xFFF7F8F5))
            MaterialTheme(colorScheme=colors) { Surface(Modifier.fillMaxSize()) { StatusScreen() } }
        }
    }
}

data class InputMedia(val uri: Uri, val mime: String, val width: Int, val height: Int, val durationMs: Long, val bytes: Long?) {
    val video get() = mime.startsWith("video/")
}
data class OutputMedia(val file: File, val mime: String, val width: Int, val height: Int, val durationMs: Long)
private fun inspect(context: Context, uri: Uri): InputMedia {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri) ?: throw IllegalArgumentException("Неизвестный тип файла")
    val bytes = runCatching { resolver.openAssetFileDescriptor(uri,"r")?.use { it.length.takeIf { n -> n >= 0 } } }.getOrNull()
    if (mime.startsWith("image/")) {
        var width = 0; var height = 0
        val sample = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri)) { decoder, info, _ ->
            width = info.size.width; height = info.size.height
            decoder.setTargetSampleSize(maxOf(1, maxOf(width,height)/64))
        }
        sample.recycle()
        require(width >= 2 && height >= 2) { "Некорректный размер изображения" }
        return InputMedia(uri,mime,width,height,0,bytes)
    }
    require(mime.startsWith("video/")) { "Выберите фото или видео" }
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(context,uri)
        val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val rotation = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
        require(w >= 2 && h >= 2 && duration > 0) { "Не удалось прочитать видео" }
        return InputMedia(uri,mime,if(rotation%180!=0) h else w,if(rotation%180!=0) w else h,duration,bytes)
    } finally { r.release() }
}
private fun inspectOutput(file: File, mime: String): OutputMedia {
    check(file.isFile && file.length() > 0) { "Выходной файл пуст" }
    if (mime == "image/jpeg") {
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(file.path,opts)
        check(opts.outWidth > 0 && opts.outHeight > 0)
        return OutputMedia(file,mime,opts.outWidth,opts.outHeight,0)
    }
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(file.path)
        val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
        check(w>0 && h>0 && duration>0) { "Невозможно прочитать экспорт" }
        return OutputMedia(file,mime,if(rot%180!=0) h else w,if(rot%180!=0) w else h,duration)
    } finally { r.release() }
}

@androidx.annotation.OptIn(UnstableApi::class)
class StatusModel(app: Application) : AndroidViewModel(app) {
    private val context = app.applicationContext
    var input by mutableStateOf<InputMedia?>(null); private set
    var output by mutableStateOf<OutputMedia?>(null); private set
    var profile by mutableStateOf(Profile.BALANCED); private set
    var busy by mutableStateOf(false); private set
    var progress by mutableIntStateOf(-1); private set
    var message by mutableStateOf(""); private set
    private var transformer: Transformer? = null
    private var worker: Job? = null
    private var poll: Job? = null
    private var pending: File? = null
    fun select(uri: Uri) {
        if (busy) return
        input=null; output=null; message=""; busy=true; progress=-1
        worker=viewModelScope.launch {
            try { input=withContext(Dispatchers.IO) { inspect(context,uri) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { message=e.localizedMessage ?: "Не удалось открыть файл" }
            finally { busy=false }
        }
    }
    fun choose(value: Profile) { if(!busy) { profile=value; output=null; message="" } }
    private fun finish(file: File,mime: String) {
        poll?.cancel(); poll=null; transformer=null
        worker=viewModelScope.launch {
            try { output=withContext(Dispatchers.IO) { inspectOutput(file,mime) }; pending=null; message="Файл готов к отправке" }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { file.delete(); pending=null; message=e.localizedMessage ?: "Ошибка проверки файла" }
            finally { busy=false; progress=-1 }
        }
    }
    fun export() {
        val source=input ?: return
        if(busy) return
        val mode=profile
        val dimensions=fitDimensions(source.width,source.height,mode.maxEdge)
        val directory=File(context.cacheDir,"exports")
        if(!directory.isDirectory && !directory.mkdirs()) { message="Не удалось создать временную папку"; return }
        val file=File(directory,UUID.randomUUID().toString()+if(source.video) ".mp4" else ".jpg")
        pending=file; busy=true; progress=-1; output=null; message=""
        if(!source.video) {
            worker=viewModelScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,source.uri)) { decoder,info,_ ->
                            val scale=minOf(1.0,mode.maxEdge.toDouble()/maxOf(info.size.width,info.size.height))
                            decoder.setTargetSize((info.size.width*scale).toInt().coerceAtLeast(1),(info.size.height*scale).toInt().coerceAtLeast(1))
                            decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                        try {
                            val flattened=Bitmap.createBitmap(bitmap.width,bitmap.height,Bitmap.Config.ARGB_8888)
                            try { Canvas(flattened).apply { drawColor(AndroidColor.WHITE); drawBitmap(bitmap,0f,0f,null) }; file.outputStream().use { check(flattened.compress(Bitmap.CompressFormat.JPEG,mode.jpeg,it)) } }
                            finally { flattened.recycle() }
                        } finally { bitmap.recycle() }
                    }
                    finish(file,"image/jpeg")
                } catch(e: CancellationException) { file.delete(); throw e }
                  catch(e: Exception) { file.delete(); pending=null; busy=false; message=e.localizedMessage ?: "Ошибка обработки фото" }
            }
            return
        }
        try {
            val encoder=DefaultEncoderFactory.Builder(context).setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(mode.bitrate).build()).build()
            val edited=EditedMediaItem.Builder(MediaItem.fromUri(source.uri)).setEffects(Effects(emptyList(),listOf(Presentation.createForWidthAndHeight(dimensions.width,dimensions.height,Presentation.LAYOUT_SCALE_TO_FIT)))).build()
            val t=Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).setEncoderFactory(encoder).addListener(object: Transformer.Listener {
                override fun onCompleted(composition: MediaComposition, exportResult: ExportResult) { finish(file,"video/mp4") }
                override fun onError(composition: MediaComposition, exportResult: ExportResult, exportException: ExportException) { poll?.cancel(); poll=null; transformer=null; pending=null; file.delete(); busy=false; progress=-1; message=exportException.localizedMessage ?: "Ошибка кодирования" }
            }).build()
            transformer=t
            t.start(edited,file.path)
            poll=viewModelScope.launch {
                val holder=ProgressHolder()
                while(transformer===t) { if(t.getProgress(holder)==Transformer.PROGRESS_STATE_AVAILABLE) progress=holder.progress; delay(250) }
            }
        } catch(e: Exception) { transformer?.cancel(); transformer=null; file.delete(); pending=null; busy=false; progress=-1; message=e.localizedMessage ?: "Ошибка запуска кодирования" }
    }
    fun cancelVideo() {
        val t=transformer ?: return
        transformer=null; poll?.cancel(); t.cancel(); pending?.delete(); pending=null; busy=false; progress=-1; message="Обработка отменена"
    }
    val canCancel get() = busy && input?.video==true && transformer!=null
    override fun onCleared() { poll?.cancel(); transformer?.cancel(); worker?.cancel(); pending?.delete(); super.onCleared() }
}

private fun share(context: Context, out: OutputMedia) {
    try {
        val uri=FileProvider.getUriForFile(context,context.packageName+".files",out.file)
        val intent=Intent(Intent.ACTION_SEND).apply { type=out.mime; putExtra(Intent.EXTRA_STREAM,uri); clipData=ClipData.newRawUri("StatusLab",uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        context.startActivity(Intent.createChooser(intent,"Поделиться файлом"))
    } catch (e: Exception) { Toast.makeText(context,"Не удалось отправить файл",Toast.LENGTH_LONG).show() }
}
private fun sizeLabel(bytes: Long?)= bytes?.let { "%.2f МБ".format(it/1_000_000.0) } ?: "Размер неизвестен"
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun StatusScreen(model: StatusModel = viewModel()) {
    val context=LocalContext.current
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { runCatching { context.contentResolver.takePersistableUriPermission(it,Intent.FLAG_GRANT_READ_URI_PERMISSION) }; model.select(it) }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Text("StatusLab",style=MaterialTheme.typography.headlineLarge)
        Text("Подготовка фото и видео для статусов",style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick={picker.launch(arrayOf("image/*","video/*"))},enabled=!model.busy,modifier=Modifier.fillMaxWidth()) { Text("Выбрать фото или видео") }
        model.input?.let { media ->
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text("Исходный файл",style=MaterialTheme.typography.titleMedium)
                Text("${media.width} × ${media.height} · ${sizeLabel(media.bytes)}")
                if(media.video) Text("Длительность: ${media.durationMs/1000} сек.")
            } }
            Text("Профиль обработки",style=MaterialTheme.typography.titleLarge)
            Profile.entries.forEach { p ->
                OutlinedCard(onClick={model.choose(p)},enabled=!model.busy,modifier=Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                        RadioButton(selected=model.profile==p,onClick=null,enabled=!model.busy)
                        Column { Text(if(media.video) p.title else "До ${p.maxEdge} px · JPEG ${p.jpeg}%"); Text(if(p==Profile.COMPACT) "Компактный" else if(p==Profile.BALANCED) "Баланс" else "Детализация",style=MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            Button(onClick=model::export,enabled=!model.busy,modifier=Modifier.fillMaxWidth()) { Text("Подготовить файл") }
        }
        if(model.busy) {
            if(model.progress>=0) { LinearProgressIndicator(progress={model.progress/100f},modifier=Modifier.fillMaxWidth()); Text("${model.progress}%") }
            else LinearProgressIndicator(Modifier.fillMaxWidth())
            if(model.canCancel) OutlinedButton(onClick=model::cancelVideo) { Text("Отменить") }
        }
        if(model.message.isNotEmpty()) Text(model.message)
        model.output?.let { out ->
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Результат",style=MaterialTheme.typography.titleLarge)
                Text("${out.width} × ${out.height} · ${sizeLabel(out.file.length())}")
                if(out.durationMs>0) Text("Длительность: ${out.durationMs/1000} сек.")
                Button(onClick={share(context,out)},modifier=Modifier.fillMaxWidth()) { Text("Поделиться в WhatsApp") }
            } }
        }
        Text("Файлы обрабатываются на телефоне. WhatsApp может дополнительно сжать их после отправки. Профили экспериментальные; HD статуса не гарантируется.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
