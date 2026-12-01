package com.statuslab.app

import android.Manifest
import android.app.ActivityManager
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.roundToInt

class MainActivity: ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        ProcessingDiagnostics.install(this)
        enableEdgeToEdge()
        val preferences=getSharedPreferences("studio_appearance",MODE_PRIVATE)
        setContent {
            var theme by remember { mutableStateOf(StudioThemeMode.fromSaved(preferences.getString("theme",null))) }
            var haptics by remember { mutableStateOf(preferences.getBoolean("haptics",true)) }
            val dark=theme.isDark(isSystemInDarkTheme())
            SideEffect {
                val bars=WindowCompat.getInsetsController(window,window.decorView)
                bars.isAppearanceLightStatusBars=!dark
                bars.isAppearanceLightNavigationBars=!dark
            }
            StudioTheme(dark,haptics) {
                Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
                    StudioScreen(theme,{ theme=it;preferences.edit().putString("theme",it.name).apply() },haptics,{ haptics=it;preferences.edit().putBoolean("haptics",it).apply() })
                }
            }
        }
    }
}
private fun sizeLabel(bytes:Long?)=bytes?.let { "%.2f МБ".format(it/1_000_000.0) } ?: "Размер неизвестен"
private fun fileMime(file:File)=exportMime(file.extension)
private fun shareFile(context:Context,file:File,target:String?=null) {
    try {
        require(file.isFile)
        val uri=FileProvider.getUriForFile(context,context.packageName+".files",file)
        val intent=Intent(Intent.ACTION_SEND).apply {
            type=fileMime(file);putExtra(Intent.EXTRA_STREAM,uri);clipData=ClipData.newRawUri("StatusLab",uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if(target!=null) setPackage(target)
        }
        context.startActivity(if(target==null) Intent.createChooser(intent,"Поделиться файлом") else intent)
    } catch(e:Exception) { Toast.makeText(context,"Приложение недоступно или файл удалён",Toast.LENGTH_LONG).show() }
}
@androidx.annotation.RequiresApi(29)
private suspend fun saveGallery(context:Context,file:File):Uri = withContext(Dispatchers.IO) {
    check(Build.VERSION.SDK_INT>=29)
    val video=file.extension=="mp4"
    val collection=if(video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val values=ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME,file.name)
        put(MediaStore.MediaColumns.MIME_TYPE,fileMime(file))
        put(MediaStore.MediaColumns.RELATIVE_PATH,if(video) "Movies/StatusLab" else "Pictures/StatusLab")
        put(MediaStore.MediaColumns.IS_PENDING,1)
    }
    val r=context.contentResolver;val uri=r.insert(collection,values) ?: error("Не удалось создать файл")
    try {
        r.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("Не удалось записать файл")
        r.update(uri,ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING,0) },null,null)
        uri
    } catch(e:Exception) { r.delete(uri,null,null);throw e }
}
@Composable
private fun Preview(uri:Uri,video:Boolean,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val bitmap by produceState<Bitmap?>(null,uri,video) {
        value=null;value=withContext(Dispatchers.IO) { thumb(context,uri,video,640) }
    }
    Box(modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.background),contentAlignment=Alignment.Center) {
        if(bitmap!=null) Image(bitmap!!.asImageBitmap(),contentDescription="Предпросмотр",contentScale=ContentScale.Fit,modifier=Modifier.fillMaxSize())
        else StudioIcon(if(video) R.drawable.studio_video else R.drawable.studio_photo,Modifier.size(34.dp),description="Предпросмотр")
    }
}
@Composable
private fun VideoPreview(uri:Uri) {
    val context=LocalContext.current
    val view=remember(uri) { VideoView(context).apply { setMediaController(MediaController(context).also { it.setAnchorView(this) });setVideoURI(uri) } }
    DisposableEffect(view) { onDispose { view.stopPlayback() } }
    AndroidView(factory={view},modifier=Modifier.fillMaxWidth().height(260.dp))
}
@Composable
internal fun ComparePreview(before:Uri,after:Uri,video:Boolean,beforeTimeUs:Long=0L,beforeLabel:String="Оригинал",afterLabel:String="Результат") {
    val context=LocalContext.current
    var detailed by remember(before,after,video) { mutableStateOf(!video) }
    var position by remember(before,after,video,beforeTimeUs) { mutableFloatStateOf(0.5f) }
    val edge=remember(video,detailed) {
        val manager=context.getSystemService(ActivityManager::class.java)
        if(video) 1280 else if(detailed) detailedComparisonEdge(manager.isLowRamDevice,manager.memoryClass)
        else comparisonPhotoEdge(manager.isLowRamDevice,manager.memoryClass)
    }
    val info by produceState<PhotoCompareInfo?>(null,before,after,video) {
        value=null
        if(!video) value=withContext(Dispatchers.IO) { photoCompareInfo(context,before,after) }
    }
    val pair by produceState<Pair<ImageBitmap?,ImageBitmap?>>(null to null,before,after,video,beforeTimeUs,edge) {
        value=null to null
        value=withContext(Dispatchers.IO) { thumb(context,before,video,edge,beforeTimeUs,video)?.asImageBitmap() to thumb(context,after,video,edge,0L,video)?.asImageBitmap() }
    }
    var fullscreen by remember(before,after,video,beforeTimeUs) { mutableStateOf(false) }
    val (a,b)=pair
    if(a==null || b==null) { Text("Сравнение: загрузка или кадр недоступен");return }
    if(fullscreen) {
        Dialog(onDismissRequest={fullscreen=false},properties=DialogProperties(usePlatformDefaultWidth=false)) {
            Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().systemBarsPadding().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                        Text("До / После",style=MaterialTheme.typography.titleLarge)
                        TextButton(onClick={fullscreen=false}) { Text("Закрыть") }
                    }
                    CompareCanvas(a,b,video,edge,true,position,{position=it},beforeLabel,afterLabel)
                }
            }
        }
        TextButton(onClick={fullscreen=false}) { Text("Вернуться к сравнению") }
    } else {
        CompareCanvas(a,b,video,edge,false,position,{position=it},beforeLabel,afterLabel)
        OutlinedButton(onClick={fullscreen=true},modifier=Modifier.fillMaxWidth()) { Text("На весь экран") }
        if(!video) {
            Text(if(detailed) "Повышенная детализация включена" else "Обычный предпросмотр включён",style=MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick={detailed=!detailed},modifier=Modifier.fillMaxWidth()) { Text(if(detailed) "Обычный предпросмотр" else "Повышенная детализация") }
            Text("Декодировано: ${a.width} × ${a.height} / ${b.width} × ${b.height}",style=MaterialTheme.typography.bodySmall)
            info?.let { m ->
                m.before?.let { Text("$beforeLabel: ${it.facts.width} × ${it.facts.height} · ${sizeLabel(it.bytes)}",style=MaterialTheme.typography.bodySmall) }
                m.after?.let { Text("$afterLabel: ${it.facts.width} × ${it.facts.height} · ${sizeLabel(it.bytes)}",style=MaterialTheme.typography.bodySmall) }
                m.difference?.let { diff ->
                    Text("RGB: средняя разница %.2f / 255 · различаются %.2f%% выборочных пикселей".format(diff.meanAbsoluteError,diff.changedFraction*100),style=MaterialTheme.typography.bodySmall)
                    if(diff.changedFraction==0.0) Text("На нормализованной выборке различий не найдено. Это не доказательство побайтового равенства файлов.",style=MaterialTheme.typography.bodySmall)
                    else Text("Оценка на общем размере до 720 px; разница не означает улучшение качества.",style=MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun CompareCanvas(a:ImageBitmap,b:ImageBitmap,video:Boolean,edge:Int,fullscreen:Boolean,position:Float,onPosition:(Float)->Unit,beforeLabel:String,afterLabel:String) {
    val currentPosition by rememberUpdatedState(position)
    val setPosition by rememberUpdatedState(onPosition)
    var viewport by remember(a,b) { mutableStateOf(CompareViewport()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    fun fitted(image:ImageBitmap,w:Float,h:Float):Pair<Float,Float> {
        val scale=minOf(w/image.width,h/image.height)
        return image.width*scale to image.height*scale
    }
    Column(if(fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
    Canvas(Modifier.fillMaxWidth().then(if(fullscreen) Modifier.weight(1f) else Modifier.height(340.dp)).clip(MaterialTheme.shapes.large)
        .testTag("compare-zoom-canvas").onSizeChanged { canvasSize=it;viewport=CompareViewport() }
        .pointerInput(a,b,canvasSize) {
            awaitEachGesture {
                val down=awaitFirstDown(requireUnconsumed=false)
                var dividerDrag=kotlin.math.abs(down.position.x-canvasSize.width*currentPosition)<=24.dp.toPx()
                do {
                    val event=awaitPointerEvent()
                    val fingers=event.changes.count { it.pressed }
                    if(event.changes.any { it.isConsumed }) break
                    if(fingers>=2) dividerDrag=false
                    if(fingers==1 && dividerDrag) {
                        val x=event.changes.first { it.pressed }.position.x
                        if(canvasSize.width>0) setPosition((x/canvasSize.width).coerceIn(0f,1f))
                        event.changes.forEach { if(it.pressed) it.consume() }
                    } else if(fingers>=2 || (fingers==1 && viewport.zoom>1f)) {
                        val centroid=event.calculateCentroid(useCurrent=false)
                        if(centroid.x.isFinite() && centroid.y.isFinite()) {
                            val pan=event.calculatePan()
                            val w=canvasSize.width.toFloat();val h=canvasSize.height.toFloat()
                            val (aw,ah)=fitted(a,w,h);val (bw,bh)=fitted(b,w,h)
                            viewport=viewport.transform(if(fingers>=2) event.calculateZoom() else 1f,pan.x,pan.y,centroid.x,centroid.y,w,h,maxOf(aw,bw),maxOf(ah,bh))
                            event.changes.forEach { if(it.pressed) it.consume() }
                        }
                    }
                } while(event.changes.any { it.pressed })
            }
        }) {
        fun rect(image:ImageBitmap):Pair<IntOffset,IntSize> {
            val (fw,fh)=fitted(image,size.width,size.height)
            val w=(fw*viewport.zoom).roundToInt().coerceAtLeast(1)
            val h=(fh*viewport.zoom).roundToInt().coerceAtLeast(1)
            return IntOffset(((size.width-w)/2+viewport.x).roundToInt(),((size.height-h)/2+viewport.y).roundToInt()) to IntSize(w,h)
        }
        val (ao,asz)=rect(a);val (bo,bsz)=rect(b)
        clipRect {
            drawRect(Color.Black)
            val bFilter=if(!video && (bsz.width>b.width || bsz.height>b.height)) FilterQuality.None else FilterQuality.Medium
            val aFilter=if(!video && (asz.width>a.width || asz.height>a.height)) FilterQuality.None else FilterQuality.Medium
            drawImage(b,dstOffset=bo,dstSize=bsz,filterQuality=bFilter)
            if(position>0f) clipRect(right=size.width*position) {
                drawRect(Color.Black)
                drawImage(a,dstOffset=ao,dstSize=asz,filterQuality=aFilter)
            }
            if(position>0f && position<1f) {
                val x=size.width*position
                drawLine(Color.White,Offset(x,0f),Offset(x,size.height),2.dp.toPx())
                drawCircle(Color.White,7.dp.toPx(),Offset(x,size.height/2))
            }
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
        Text(beforeLabel);Text(afterLabel)
    }
    Slider(value=position,onValueChange=onPosition,modifier=Modifier.testTag("compare-divider-slider"))
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
        Text("Масштаб ${(viewport.zoom*100).roundToInt()}%",style=MaterialTheme.typography.bodyMedium,modifier=Modifier.testTag("compare-zoom-label"))
        TextButton(onClick={viewport=CompareViewport();onPosition(0.5f)}) { Text("Сбросить") }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        TextButton(onClick={onPosition(1f)},modifier=Modifier.weight(1f).testTag("compare-show-original")) { Text("До") }
        TextButton(onClick={onPosition(0.5f)},modifier=Modifier.weight(1f)) { Text("50 / 50") }
        TextButton(onClick={onPosition(0f)},modifier=Modifier.weight(1f).testTag("compare-show-result")) { Text("После") }
    }
    Text("Разделитель — ползунок. Два пальца — масштаб, один палец вне разделителя — перемещение.",style=MaterialTheme.typography.bodySmall)
    if(video) Text("Сравнивается начало соответствующего фрагмента, не всё видео.",style=MaterialTheme.typography.bodySmall)
    else Text("Предпросмотр до $edge px. При увеличении сверх декодированного размера пиксели показываются без сглаживания.",style=MaterialTheme.typography.bodySmall)
    if(kotlin.math.abs((a.width.toFloat()/a.height)/(b.width.toFloat()/b.height)-1f)>0.025f)
        Text("Пропорции различаются: изображения вписаны отдельно, пиксельное совпадение не гарантируется.",style=MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Metric(label:String,value:String,modifier:Modifier=Modifier) {
    Column(modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
        Text(value,style=MaterialTheme.typography.titleMedium)
        Text(label,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable
internal fun FactsText(facts:MediaFacts,bytes:Long?) {
    Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.background,border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(4.dp)) {
            Row {
                Metric("Разрешение","${facts.width} × ${facts.height}",Modifier.weight(1f))
                Metric("Размер файла",sizeLabel(bytes),Modifier.weight(1f))
            }
            if(facts.video) {
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                Row {
                    Metric("Частота кадров",if(facts.fps>0) "${facts.fps} FPS" else "Неизвестна",Modifier.weight(1f))
                    Metric("Битрейт",if(facts.bitrate>0) "%.2f Мбит/с".format(facts.bitrate/1_000_000.0) else "Неизвестен",Modifier.weight(1f))
                }
                Text("${facts.durationMs/1000} сек. · "+(facts.videoCodec ?: "Кодек неизвестен")+(if(facts.hdr) " · HDR" else ""),Modifier.padding(10.dp),style=MaterialTheme.typography.bodySmall)
            } else Text(facts.mime.substringAfter('/').uppercase(),Modifier.padding(horizontal=10.dp,vertical=4.dp),style=MaterialTheme.typography.bodySmall)
        }
    }
}
@Composable
internal fun ExportActions(file:File) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val document=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(fileMime(file))) { uri ->
        if(uri!=null) scope.launch {
            saving=true
            val result=runCatching { withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("Не удалось записать файл") } }
            saving=false;Toast.makeText(context,if(result.isSuccess) "Файл сохранён" else "Не удалось сохранить",Toast.LENGTH_SHORT).show()
        }
    }
    Button(onClick={shareFile(context,file,"com.whatsapp")},modifier=Modifier.fillMaxWidth().heightIn(min=52.dp),shape=MaterialTheme.shapes.large) { Text("Отправить в WhatsApp") }
    OutlinedButton(onClick={shareFile(context,file,"com.whatsapp.w4b")},modifier=Modifier.fillMaxWidth()) { Text("WhatsApp Business") }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick={shareFile(context,file)},modifier=Modifier.weight(1f)) { Text("Поделиться") }
        OutlinedButton(enabled=!saving,onClick={
            if(Build.VERSION.SDK_INT>=29) scope.launch {
                saving=true
                val result=runCatching { saveGallery(context,file) }
                saving=false;Toast.makeText(context,if(result.isSuccess) "Сохранено в галерею" else "Ошибка сохранения",Toast.LENGTH_SHORT).show()
            } else document.launch(file.name)
        },modifier=Modifier.weight(1f)) { Text(if(saving) "Сохранение…" else "Сохранить") }
    }
}
@Composable
private fun Option(label:String,description:String,checked:Boolean,enabled:Boolean,onChange:(Boolean)->Unit) {
    val tick=studioTick()
    Row(Modifier.fillMaxWidth().heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) { Text(label,style=MaterialTheme.typography.titleSmall);Text(description,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
        Switch(checked,{ tick();onChange(it) },enabled=enabled)
    }
}

@Composable
internal fun MediaSettingsPanel(isVideo:Boolean,options:QualityOptions,enabled:Boolean,input:StudioInput?,calibration:CalibratedProfile?=null,onChange:(QualityOptions)->Unit) {
    val tick=studioTick()
    var advanced by rememberSaveable(isVideo) { mutableStateOf(false) }
    val colors=MaterialTheme.colorScheme
    Column(verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            StudioIcon(if(isVideo) R.drawable.studio_video else R.drawable.studio_photo)
            Text(if(isVideo) "Настройки видео" else "Настройки фото",style=MaterialTheme.typography.headlineSmall)
        }
        input?.let {
            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=colors.surface)) {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Preview(it.uri,isVideo,Modifier.fillMaxWidth().height(190.dp))
                    FactsText(it.facts,it.bytes)
                    val p=planQuality(it.facts,MediaQualitySettings(photo=options,video=options).forMedia(isVideo))
                    Surface(color=colors.primaryContainer,shape=MaterialTheme.shapes.medium) {
                        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                            Text("План обработки",style=MaterialTheme.typography.titleMedium,color=colors.onPrimaryContainer)
                            Text("${p.dimensions.width} × ${p.dimensions.height} · ${p.scene.label}",color=colors.onPrimaryContainer)
                            Text(if(p.copyOriginal) "Без локального перекодирования" else if(p.smartCopy) "Smart Copy · перенос дорожек по возможности" else if(isVideo) "H.264 · %.2f Мбит/с".format(p.bitrate/1_000_000.0) else if(p.png) "PNG · без потерь при записи" else "JPEG ${p.jpeg}%",style=MaterialTheme.typography.bodySmall,color=colors.onPrimaryContainer)
                            if(isVideo && p.toneMap) Text("HDR → SDR",color=colors.onPrimaryContainer)
                            if(p.frameCap>0) Text("До ${p.frameCap} FPS · ключевые кадры ${p.keyframeSeconds.toInt()} сек.",style=MaterialTheme.typography.bodySmall)
                            if(p.videoTargetBytes>0) Text("Цель до ${p.videoTargetBytes/1_000_000} МБ на фрагмент · не гарантия",style=MaterialTheme.typography.bodySmall)
                            if(p.jpegTargetBytes>0) Text("Цель ${sizeLabel(p.jpegTargetBytes)} · качество не ниже ${p.minJpeg}%",style=MaterialTheme.typography.bodySmall)
                            if(!isVideo && options.statusPreset!=null && !p.copyOriginal && !p.png && p.jpegTargetBytes==0L) Text("Приоритет качества · без снижения JPEG ради размера",style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        Text("Профиль качества",style=MaterialTheme.typography.titleLarge)
        Text(if(isVideo) "Разрешение и битрейт" else "Разрешение и качество JPEG",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
        Option("WhatsApp Adaptive","Экспериментальные · ${profileVersionFor(isVideo)}. Выключите для классических профилей.",options.statusPreset!=null,enabled) { onChange(selectStatusPreset(options,if(it) StatusPreset.AUTO else null,isVideo)) }
        if(options.statusPreset!=null) {
            val presets=availableStatusPresets(isVideo)
            presets.forEach { preset ->
                val selected=options.statusPreset==preset
                Surface(shape=MaterialTheme.shapes.medium,color=if(selected) colors.primaryContainer else colors.surface,border=BorderStroke(1.dp,if(selected) colors.primary else colors.outlineVariant)) {
                    Row(Modifier.fillMaxWidth().selectable(selected=selected,enabled=enabled,role=Role.RadioButton,onClick={tick();onChange(selectStatusPreset(options,preset,isVideo))}).padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(preset.label,style=MaterialTheme.typography.titleMedium)
                            Text(if(isVideo) when(preset) {
                                StatusPreset.AUTO->"Smart Bitrate · до 30 FPS"
                                StatusPreset.COMPAT->"До 720p · 30 FPS · AAC 96"
                                StatusPreset.DETAIL->"До 1080p · 30 FPS · AAC 128"
                                StatusPreset.SMOOTH->"До 1080p · до 60 FPS · AAC 128"
                                StatusPreset.ORIGINAL->"MP4 · побайтовая копия, без нарезки"
                                StatusPreset.ULTRA->"До 1080p · до 8 Мбит/с · VBR"
                                StatusPreset.MAX->"До 4K · до 24 Мбит/с · до 60 FPS"
                                StatusPreset.LOSSLESS->"Только для фото"
                                StatusPreset.SMART_COPY->"SDR H.264/AAC · перенос и оптимизация нарезки"
                            } else when(preset) { StatusPreset.COMPAT->"До 1600 px · JPEG 94–96%";StatusPreset.AUTO->"До 1920 px · JPEG 96–98%";StatusPreset.ORIGINAL->"JPEG / PNG · побайтовая копия";StatusPreset.MAX->"До 3840 px · JPEG 100%";StatusPreset.LOSSLESS->"До 3840 px · PNG, без потерь при записи";else->"До 2560 px · JPEG 98–100%" },style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                        }
                        RadioButton(selected,onClick=null,enabled=enabled)
                    }
                }
            }
            if(isVideo && hasVideoSizeTarget(options.statusPreset)) {
                Text("Целевой размер: ${options.targetMb} МБ на фрагмент",style=MaterialTheme.typography.titleMedium)
                Slider(value=options.targetMb.toFloat(),onValueChange={onChange(options.copy(targetMb=it.roundToInt()))},valueRange=5f..60f,steps=54,enabled=enabled)
                Text("При низком бюджете разрешение снижается. Размер проверяется после экспорта.",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
            }
            if(options.statusPreset==StatusPreset.ORIGINAL) {
                Text("Копируется исходный JPEG, PNG или MP4 без изменений с проверкой SHA-256. Сохраняются метаданные, включая возможный GPS. WhatsApp всё равно может перекодировать файл.",style=MaterialTheme.typography.bodySmall)
            }
            if(options.statusPreset==StatusPreset.MAX || options.statusPreset==StatusPreset.ULTRA)
                Text("Экспериментальный режим: без ограничения размера; на некоторых устройствах кодировщик может перейти в резервный режим.",style=MaterialTheme.typography.bodySmall)
            if(options.statusPreset==StatusPreset.LOSSLESS)
                Text("PNG без потерь при записи декодированного SDR-кадра. Возможны масштабирование, преобразование цвета и удаление прозрачности. Не гарантирует PNG в статусе.",style=MaterialTheme.typography.bodySmall)
            if(calibration!=null) {
                OutlinedButton(enabled=enabled,onClick={tick();onChange(QualityOptions(statusPreset=calibration.preset,targetMb=15,copyCompatible=false))},modifier=Modifier.fillMaxWidth()) { Text("Применить калиброванный профиль") }
                Text("WhatsApp ${calibration.whatsappVersion} · ${calibration.route} · ${calibration.preset.label}. Проверьте актуальность версии.",style=MaterialTheme.typography.bodySmall)
            }
        } else {
        val modes=listOf<Profile?>(null)+Profile.entries
        modes.forEach { mode ->
            val selected=options.profile==mode
            Surface(shape=MaterialTheme.shapes.medium,color=if(selected) colors.primaryContainer else colors.surface,border=BorderStroke(1.dp,if(selected) colors.primary else colors.outlineVariant)) {
                Row(Modifier.fillMaxWidth().selectable(selected=selected,enabled=enabled,role=Role.RadioButton,onClick={tick();onChange(options.copy(profile=mode))}).padding(14.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(mode?.let { when(it) { Profile.COMPACT->"Компактный";Profile.BALANCED->"Баланс";Profile.DETAIL->"Детализация" } } ?: "Smart Quality",style=MaterialTheme.typography.titleMedium)
                        Text(profileDescription(mode,isVideo),style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                    }
                    RadioButton(selected,onClick=null,enabled=enabled)
                }
            }
        }
        }
        if(options.statusPreset==StatusPreset.ORIGINAL) return@Column
        if(options.statusPreset==StatusPreset.SMART_COPY) {
            Text("Без фильтров и изменения разрешения. Нарезка может перекодировать часть или весь ролик; фактический способ будет указан в результате.",style=MaterialTheme.typography.bodySmall)
            if(input!=null && !smartCopyEligible(input.facts)) Text("Исходник не подходит: требуется SDR MP4 H.264/AAC.",color=colors.error)
            Text("Нарезка Smart Cut",style=MaterialTheme.typography.titleMedium)
            listOf(0,30,60,90).chunked(2).forEach { durations ->
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    durations.forEach { n -> FilterChip(selected=options.segmentSeconds==n,onClick={onChange(options.copy(segmentSeconds=n))},label={Text(if(n==0) "Нет" else "$n сек.")},enabled=enabled) }
                }
            }
            return@Column
        }
        Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=colors.surface)) {
            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Option("Формат 9:16",if(!isVideo && options.statusPreset!=null) "720×1280 / 1080×1920 / 1440×2560 по профилю; без растягивания." else "Вписать без растягивания, с полями.",options.portrait,enabled) { onChange(options.copy(portrait=it)) }
                if(!isVideo && options.portrait) PhotoEditorPanel(input,options,enabled,onChange)
                HorizontalDivider(color=colors.outlineVariant)
                if(!isVideo && options.statusPreset!=null) {
                    if(options.statusPreset!=StatusPreset.COMPAT && options.statusPreset!=StatusPreset.LOSSLESS && options.photoJpeg==null && options.photoMaxEdge==null) Option("Без повторного сжатия JPEG","При включении подходящий оригинал будет скопирован вместо кодирования. Метаданные, включая возможный GPS, сохраняются.",options.copyCompatible,enabled) { onChange(options.copy(copyCompatible=it)) }
                    else Text(if(options.photoJpeg!=null || options.photoMaxEdge!=null) "Ручные параметры требуют перекодирования." else "Совместимость уменьшает размер фотографии. Для мелкого текста выбирайте Детализацию.",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                } else if(options.statusPreset==null) Option("Сохранить оригинал","Для совместимых файлов в режиме авто; метаданные сохраняются.",options.copyCompatible,enabled) { onChange(options.copy(copyCompatible=it)) }
                else Text("Adaptive использует перекодирование. Для копирования совместимых оригиналов отключите Adaptive.",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
            }
        }
        OutlinedCard(onClick={tick();advanced=!advanced},modifier=Modifier.fillMaxWidth(),colors=CardDefaults.outlinedCardColors(containerColor=colors.surface)) {
            Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Расширенные настройки",style=MaterialTheme.typography.titleMedium)
                    Text(if(isVideo) "Сцена · шумоподавление · нарезка" else "Сцена · резкость · шумоподавление",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                }
                StudioIcon(if(advanced) R.drawable.studio_expand else R.drawable.studio_arrow,description=if(advanced) "Свернуть" else "Развернуть")
            }
        }
        AnimatedVisibility(visible=advanced) {
            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=colors.surface)) {
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Text("Содержание",style=MaterialTheme.typography.titleMedium)
                    Scene.entries.filter { isVideo || it!=Scene.MOTION }.chunked(2).forEach { pair ->
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            pair.forEach { scene -> FilterChip(selected=options.scene==scene,onClick={tick();onChange(options.copy(scene=scene))},label={Text(scene.label)},enabled=enabled) }
                        }
                    }
                    if(!isVideo) Option("Lanczos-3","Качественное уменьшение фото; медленнее стандартного декодирования. На больших исходниках действует лимит памяти.",options.photoLanczos,enabled) { onChange(options.copy(photoLanczos=it,copyCompatible=if(it) false else options.copyCompatible)) }
                    if(!isVideo && options.statusPreset!=StatusPreset.LOSSLESS) Option("JPEG 4:4:4","Без уменьшения цветового разрешения при локальном кодировании; размер и время обработки могут увеличиться. "+if(Jpeg444.available) "" else "Кодировщик недоступен.",options.photoJpeg444,enabled && Jpeg444.available) { onChange(options.copy(photoJpeg444=it,copyCompatible=if(it) false else options.copyCompatible)) }
                    if(isVideo) Option("Анализ каждого фрагмента","Адаптация битрейта по содержанию отдельных частей при нарезке; не покадровый CRF.",options.adaptiveSegments,enabled) { onChange(options.copy(adaptiveSegments=it)) }
                    if(!isVideo && options.statusPreset!=null) {
                        Option("Ручное разрешение","Длинная сторона, без увеличения исходника.",options.photoMaxEdge!=null,enabled) { onChange(options.copy(photoMaxEdge=if(it) 1920 else null,copyCompatible=false)) }
                        if(options.photoMaxEdge!=null) {
                            listOf(1280,1600,1920,2560,3840).chunked(2).forEach { edges ->
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    edges.forEach { edge -> FilterChip(selected=options.photoMaxEdge==edge,enabled=enabled,onClick={onChange(options.copy(photoMaxEdge=edge,copyCompatible=false))},label={Text("$edge px")}) }
                                }
                            }
                        }
                        if(options.statusPreset!=StatusPreset.LOSSLESS) Option("Ручное качество JPEG","Фиксированное качество, без снижения ради размера.",options.photoJpeg!=null,enabled) { onChange(options.copy(photoJpeg=if(it) 98 else null,copyCompatible=false)) }
                        options.photoJpeg?.takeIf { options.statusPreset!=StatusPreset.LOSSLESS }?.let { q ->
                            Text("JPEG $q%",style=MaterialTheme.typography.titleMedium)
                            Slider(value=q.toFloat(),onValueChange={onChange(options.copy(photoJpeg=it.roundToInt(),copyCompatible=false))},valueRange=80f..100f,steps=19,enabled=enabled)
                        }
                    }
                    if(!isVideo) Option("Мягкая резкость фото",if(options.statusPreset!=null) "Экспериментальный адаптивный фильтр: защищает резкие границы и цвет." else "Локальный фильтр, не нейросеть.",options.enhance,enabled) { onChange(options.copy(enhance=it)) }
                    Option(if(isVideo) "Снижение шума видео" else "Снижение шума фото","Необязательный фильтр; может смягчить детали.",options.denoise,enabled) { onChange(options.copy(denoise=it)) }
                    if(isVideo) {
                        Text("Нарезка видео",style=MaterialTheme.typography.titleMedium)
                        listOf(0,30,60,90).chunked(2).forEach { durations -> Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { durations.forEach { n ->
                            FilterChip(selected=options.segmentSeconds==n,onClick={tick();onChange(options.copy(segmentSeconds=n))},label={Text(if(n==0) "Нет" else "$n сек.")},enabled=enabled)
                        } } }
                        Text(if(options.statusPreset==null) "FPS сохраняется по возможности · H.264 / AAC при кодировании" else "Adaptive: до 30/60 FPS без генерации кадров · H.264 / AAC",style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioHeader(title:String,subtitle:String,back:(()->Unit)?=null) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        if(back!=null) IconButton(onClick=back) { StudioIcon(R.drawable.studio_back,description="Назад") }
        else Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.primary,modifier=Modifier.size(46.dp)) {
            Box(contentAlignment=Alignment.Center) { StudioIcon(R.drawable.studio_logo,Modifier.size(28.dp),MaterialTheme.colorScheme.onPrimary) }
        }
        Column(Modifier.weight(1f)) {
            Text(title,style=MaterialTheme.typography.headlineMedium)
            Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable
private fun StudioHero() {
    val p=LocalStudioPalette.current
    Surface(color=Color(p.hero),shape=MaterialTheme.shapes.extraLarge) {
        Row(Modifier.fillMaxWidth().padding(20.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("SMART QUALITY",fontSize=11.sp,fontWeight=FontWeight.SemiBold,letterSpacing=1.5.sp,color=Color(p.heroMuted))
                Text("Качество\nв деталях.",style=MaterialTheme.typography.headlineLarge,color=Color(p.heroInk))
                Text("Фото и видео для статусов",style=MaterialTheme.typography.bodyMedium,color=Color(p.heroMuted))
            }
            Box(Modifier.size(78.dp),contentAlignment=Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke=androidx.compose.ui.graphics.drawscope.Stroke(width=1.dp.toPx())
                    drawCircle(Color(p.heroMuted).copy(alpha=.25f),radius=size.minDimension*.48f,style=stroke)
                    drawCircle(Color(p.heroMuted).copy(alpha=.42f),radius=size.minDimension*.35f,style=stroke)
                    drawCircle(Color(p.heroMuted).copy(alpha=.55f),radius=size.minDimension*.22f,style=stroke)
                }
                StudioIcon(R.drawable.studio_logo,Modifier.size(36.dp),Color(p.heroInk))
            }
        }
    }
}
@Composable
private fun ProjectTile(title:String,description:String,icon:Int,enabled:Boolean,modifier:Modifier=Modifier,onClick:()->Unit) {
    val tick=studioTick()
    OutlinedCard(onClick={tick();onClick()},enabled=enabled,modifier=modifier,shape=MaterialTheme.shapes.large,
        colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surface),
        border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().heightIn(min=124.dp).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.primaryContainer,modifier=Modifier.size(40.dp)) {
                Box(contentAlignment=Alignment.Center) { StudioIcon(icon) }
            }
            Text(title,style=MaterialTheme.typography.titleLarge)
            Text(description,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable
internal fun StudioHomeProjects(enabled:Boolean,onPhoto:()->Unit,onVideo:()->Unit,onBatch:()->Unit) {
    val tick=studioTick()
    Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
        StudioHero()
        Text("Новый проект",style=MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            ProjectTile("Фото","JPEG · Детализация",R.drawable.studio_photo,enabled,Modifier.weight(1f),onPhoto)
            ProjectTile("Видео","FPS · Битрейт",R.drawable.studio_video,enabled,Modifier.weight(1f),onVideo)
        }
        OutlinedCard(onClick={tick();onBatch()},enabled=enabled,modifier=Modifier.fillMaxWidth(),colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surface),border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
            Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                StudioIcon(R.drawable.studio_stack)
                Column(Modifier.weight(1f)) { Text("Пакетная обработка",style=MaterialTheme.typography.titleMedium);Text("До 20 медиафайлов",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                StudioIcon(R.drawable.studio_arrow)
            }
        }
    }
}
@Composable
private fun FloatingStudioNav(tab:Int,onTab:(Int)->Unit) {
    val tick=studioTick();val colors=MaterialTheme.colorScheme
    Surface(shape=MaterialTheme.shapes.extraLarge,color=colors.surface,border=BorderStroke(1.dp,colors.outlineVariant),shadowElevation=4.dp) {
        Row(Modifier.fillMaxWidth().padding(6.dp).selectableGroup(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            val labels=listOf("Главная","История","Настройки")
            val icons=listOf(R.drawable.studio_home,R.drawable.studio_history,R.drawable.studio_settings)
            labels.forEachIndexed { index,label ->
                val selected=tab==index
                val tint=if(selected) colors.primary else colors.onSurfaceVariant
                Column(Modifier.weight(1f).clip(MaterialTheme.shapes.large).background(if(selected) colors.primaryContainer else Color.Transparent)
                    .selectable(selected=selected,role=Role.Tab,onClick={tick();onTab(index)}).heightIn(min=58.dp).padding(horizontal=3.dp,vertical=7.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    StudioIcon(icons[index],Modifier.size(22.dp),tint)
                    Text(label,style=MaterialTheme.typography.labelSmall,color=tint)
                }
            }
        }
    }
}
@Composable
private fun ProcessingCard(state:StudioState,onCancel:()->Unit) {
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Обработка",style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f))
                if(state.progress>=0) Text("${state.progress}%",color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.titleMedium)
            }
            Text(state.status,style=MaterialTheme.typography.bodySmall)
            if(state.progress>=0) {
                val pct by animateFloatAsState(targetValue=(state.progress/100f).coerceIn(0f,1f),animationSpec=tween(220),label="progress")
                LinearProgressIndicator(progress={pct},modifier=Modifier.fillMaxWidth())
            } else LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedButton(onClick=onCancel) { Text("Отменить обработку") }
        }
    }
}

@Composable
fun StudioScreen(themeMode:StudioThemeMode,onThemeChange:(StudioThemeMode)->Unit,haptics:Boolean,onHapticsChange:(Boolean)->Unit,initialSelection:List<Uri> = emptyList()) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var pageName by rememberSaveable { mutableStateOf(if(initialSelection.isEmpty()) StudioPage.HOME.name else StudioPage.EDITOR.name) }
    val page=StudioPage.valueOf(pageName)
    val tick=studioTick()
    var previousBusy by remember { mutableStateOf(false) }
    val homeScroll=rememberLazyListState()
    val editorScroll=rememberLazyListState()
    val resultScroll=rememberLazyListState()
    val historyScroll=rememberLazyListState()
    val settingsScroll=rememberLazyListState()
    val projectStore=remember { ProjectStore(context) }
    val library=remember { NamedLibrary(context) }
    val restored=remember { projectStore.load() }
    var selected by remember { mutableStateOf(if(initialSelection.isNotEmpty()) initialSelection.distinct().take(20) else restored.files) }
    var settings by remember { mutableStateOf(restored.settings) }
    var interrupted by remember { mutableStateOf(projectStore.interrupted()) }
    LaunchedEffect(selected,settings) { if(initialSelection.isEmpty()) projectStore.save(selected,settings) }
    val lab=remember { LabUiState() }
    var photoCalibration by remember { mutableStateOf(LabStore(context).get(false)) }
    var videoCalibration by remember { mutableStateOf(LabStore(context).get(true)) }
    val labScroll=rememberLazyListState()
    var inspected by remember { mutableStateOf<List<StudioInput>>(emptyList()) }
    var selectedTypes by remember { mutableStateOf<List<Boolean>?>(null) }
    var error by remember { mutableStateOf("") }
    var history by remember { mutableStateOf<List<File>>(emptyList()) }
    var historySelected by remember { mutableStateOf<File?>(null) }
    var published by remember { mutableStateOf<Uri?>(null) }
    var compareOutput by remember { mutableStateOf<StudioOutput?>(null) }
    val state=StudioState
    val picker=rememberMediaSourcePicker(multiple=true) { uris ->
        if(!state.busy && uris.isNotEmpty()) {
            val next=uris.distinct().take(20)
            next.forEach { runCatching { context.contentResolver.takePersistableUriPermission(it,Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
            selected.filter { uri -> uri !in next && state.outputs.none { it.original==uri } && interrupted?.files?.contains(uri)!=true && lab.original!=uri && !library.retains(uri) && !ExportHistory(context).retains(uri) }.forEach { runCatching { context.contentResolver.releasePersistableUriPermission(it,Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
            selectedTypes=null;inspected=emptyList();selected=next;pageName=StudioPage.EDITOR.name;tab=0;error=if(uris.size>20) "Выбраны первые 20 файлов" else ""
        }
    }
    val publishedPicker=rememberMediaSourcePicker { uris -> uris.firstOrNull()?.let { published=it } }
    val notificationPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(selected) {
        inspected=emptyList();selectedTypes=null
        if(selected.isNotEmpty()) {
            val groups=withContext(Dispatchers.IO) {
                selected.map { uri -> uri to runCatching { context.contentResolver.getType(uri) }.getOrNull() }
            }
            selectedTypes=groups.mapNotNull { (_,mime) -> when {
                mime?.startsWith("video/")==true -> true
                mime?.startsWith("image/")==true -> false
                else -> null
            } }
            if(selectedTypes?.size!=selected.size) error="Некоторые файлы имеют неизвестный тип. Выберите их заново."
            val previews=listOf(false,true).mapNotNull { video ->
                val uri=groups.firstOrNull { (_,mime) -> mime?.startsWith(if(video) "video/" else "image/")==true }?.first ?: return@mapNotNull null
                try { withContext(Dispatchers.IO) { inspectStudio(context,uri) } }
                catch(e:CancellationException) { throw e }
                catch(e:Exception) { null }
            }
            inspected=previews
        }
    }
    LaunchedEffect(state.busy) { interrupted=if(state.busy) null else projectStore.interrupted() }
    LaunchedEffect(tab,state.busy,state.outputs.size) {
        if(tab==1 && !state.busy) history=withContext(Dispatchers.IO) { historyFiles(context) }
    }
    LaunchedEffect(state.busy,state.outputs.size) {
        pageName=afterProcessing(StudioPage.valueOf(pageName),previousBusy,state.busy,state.outputs.size).name
        previousBusy=state.busy
    }
    LaunchedEffect(page,selected.size,state.outputs.size) {
        if(page==StudioPage.EDITOR && selected.isEmpty()) pageName=StudioPage.HOME.name
        if(page==StudioPage.RESULT && state.outputs.isEmpty() && !state.busy) pageName=StudioPage.HOME.name
    }
    fun goBack() {
        tick()
        if(tab!=0) tab=0
        else pageName=(if(page==StudioPage.RESULT && selected.isNotEmpty()) StudioPage.EDITOR else StudioPage.HOME).name
    }
    BackHandler(enabled=tab!=0 || page!=StudioPage.HOME) { goBack() }
    val route=if(tab==0) page.name else if(tab==1) "HISTORY" else "SETTINGS"
    Scaffold(containerColor=MaterialTheme.colorScheme.background,
        contentWindowInsets=WindowInsets.safeDrawing.only(WindowInsetsSides.Top+WindowInsetsSides.Horizontal),
        bottomBar={
            Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).navigationBarsPadding().padding(horizontal=18.dp,vertical=8.dp),
                verticalArrangement=Arrangement.spacedBy(8.dp)) {
                AnimatedVisibility(tab==0 && page==StudioPage.EDITOR && selected.isNotEmpty()) {
                    Button(enabled=canProcessSelection(state.busy,selected.size,selectedTypes),
                        onClick={tick();state.start(context,StudioRequest(selected.toList(),settings))},
                        modifier=Modifier.fillMaxWidth().heightIn(min=52.dp),shape=MaterialTheme.shapes.large) {
                        Text(if(state.busy) "Обработка…" else processingActionLabel(selectedTypes ?: emptyList()))
                    }
                }
                FloatingStudioNav(tab) { index -> tab=index }
            }
        }) { padding ->
        Crossfade(targetState=route,animationSpec=tween(180),modifier=Modifier.fillMaxSize().padding(padding),label="studio-route") { visible ->
            val scroll=when(visible) { StudioPage.HOME.name->homeScroll;StudioPage.EDITOR.name->editorScroll;StudioPage.RESULT.name->resultScroll;StudioPage.LAB.name->labScroll;"HISTORY"->historyScroll;else->settingsScroll }
            LazyColumn(state=scroll,modifier=Modifier.fillMaxSize().testTag("studio-list-"+visible),contentPadding=PaddingValues(start=20.dp,end=20.dp,top=16.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                item {
                    Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        when(visible) {
                            StudioPage.HOME.name -> StudioHeader("StatusLab","SMART STUDIO")
                            StudioPage.EDITOR.name -> StudioHeader(if(selectedTypes?.all { !it }==true) "Фото" else if(selectedTypes?.all { it }==true) "Видео" else "Новый проект","${selected.size} файлов · Настройки обработки",::goBack)
                            StudioPage.RESULT.name -> StudioHeader("Результат","${state.outputs.size} готовых файлов",::goBack)
                            StudioPage.LAB.name -> StudioHeader("WhatsApp Lab","Эксперименты и калибровка",::goBack)
                            "HISTORY" -> StudioHeader("История","Последние обработанные файлы")
                            else -> StudioHeader("Настройки","Персонализация и безопасность")
                        }
                        if(state.busy) ProcessingCard(state) { state.cancel(context) }
                    }
                }
                when(visible) {
                    StudioPage.HOME.name -> {
                        item {
                            StudioHomeProjects(!state.busy,{picker(arrayOf("image/*"))},{picker(arrayOf("video/*"))},{picker(arrayOf("image/*","video/*"))})
                        }
                        item {
                            OutlinedCard(onClick={tick();pageName=StudioPage.LAB.name},modifier=Modifier.fillMaxWidth(),colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                                Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                    StudioIcon(R.drawable.studio_logo)
                                    Column(Modifier.weight(1f)) { Text("WhatsApp Lab",style=MaterialTheme.typography.titleMedium);Text("Тесты качества и калибровка",style=MaterialTheme.typography.bodySmall) }
                                    StudioIcon(R.drawable.studio_arrow)
                                }
                            }
                        }
                        if(interrupted!=null && !state.busy) item {
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Text("Обработка была прервана",style=MaterialTheme.typography.titleMedium)
                                    Text("Готовые файлы сохранены в истории. Повтор начнёт очередь заново и может создать копии.",style=MaterialTheme.typography.bodySmall)
                                    Button(onClick={
                                        val job=interrupted ?: return@Button
                                        if(job.lab==null) { selected=job.files;settings=job.settings;pageName=StudioPage.EDITOR.name }
                                        else pageName=StudioPage.LAB.name
                                        state.start(context,job);interrupted=null
                                    },modifier=Modifier.fillMaxWidth()) { Text("Повторить обработку") }
                                    TextButton(onClick={projectStore.clearInterrupted();interrupted=null}) { Text("Не повторять") }
                                }
                            }
                        }
                        if(selected.isNotEmpty()) item {
                            OutlinedButton(onClick={tick();pageName=StudioPage.EDITOR.name},modifier=Modifier.fillMaxWidth()) { Text("Вернуться к текущему проекту") }
                        }
                        if(state.outputs.isNotEmpty()) item {
                            OutlinedCard(onClick={tick();pageName=StudioPage.RESULT.name},modifier=Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                    StudioIcon(R.drawable.studio_check)
                                    Column(Modifier.weight(1f)) { Text("Последний результат",style=MaterialTheme.typography.titleMedium);Text("${state.outputs.size} файлов",style=MaterialTheme.typography.bodySmall) }
                                    StudioIcon(R.drawable.studio_arrow)
                                }
                            }
                        }
                        item {
                            Row(Modifier.padding(vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically) {
                                StudioIcon(R.drawable.studio_shield)
                                Column { Text("Конфиденциальность",style=MaterialTheme.typography.titleMedium);Text("Локальная обработка. Без загрузки в облако.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                    StudioPage.EDITOR.name -> {
                        item {
                            Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                val types=selectedTypes
                                if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
                                if(types==null) { LinearProgressIndicator(Modifier.fillMaxWidth());Text("Определяем типы файлов…") }
                                else Text("Фото: ${types.count { !it }} · Видео: ${types.count { it }}",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                OutlinedButton(enabled=!state.busy,onClick={tick();pageName=StudioPage.HOME.name},modifier=Modifier.fillMaxWidth()) { Text("Изменить выбор файлов") }
                            }
                        }
                        item(key="saved-library-editor") {
                            NamedLibraryPanel(library,settings,selected,!state.busy,onLoadPreset={settings=it},onLoadProject={entry ->
                                selected=entry.files;settings=entry.settings;tab=0;pageName=StudioPage.EDITOR.name;error=""
                            })
                        }
                        if(selectedTypes?.any { !it }==true) item(key="photo-settings") {
                            MediaSettingsPanel(false,settings.photo,!state.busy,inspected.firstOrNull { !it.facts.video },photoCalibration) { settings=settings.copy(photo=it) }
                        }
                        if(selectedTypes?.any { it }==true) item(key="video-settings") {
                            MediaSettingsPanel(true,settings.video,!state.busy,inspected.firstOrNull { it.facts.video },videoCalibration) { settings=settings.copy(video=it) }
                        }
                        if(!state.busy && state.status.isNotBlank()) item { Text(state.status,style=MaterialTheme.typography.titleMedium) }
                        items(state.errors) { Text(it,color=MaterialTheme.colorScheme.error) }
                        if(state.outputs.isNotEmpty()) item { OutlinedButton(onClick={pageName=StudioPage.RESULT.name},modifier=Modifier.fillMaxWidth()) { Text("Открыть результаты") } }
                    }
                    StudioPage.RESULT.name -> {
                        if(!state.busy && state.status.isNotBlank()) item { Text(state.status,style=MaterialTheme.typography.titleMedium) }
                        items(state.errors) { Text(it,color=MaterialTheme.colorScheme.error) }
                        items(state.outputs,key={it.file.name}) { out ->
                            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                        StudioIcon(if(out.facts.video) R.drawable.studio_video else R.drawable.studio_photo)
                                        Text(if(out.facts.video) "Видео" else "Фото",style=MaterialTheme.typography.titleLarge)
                                    }
                                    Preview(Uri.fromFile(out.file),out.facts.video,Modifier.fillMaxWidth().height(210.dp))
                                    Text(if(out.copied) "Оригинал без перекодирования" else if(out.fallback) "Резервное кодирование" else "Обработано",style=MaterialTheme.typography.titleMedium)
                                    FactsText(out.facts,out.file.length())
                                    out.videoConversion?.let { kind ->
                                        Text(when(kind) {
                                            "TRANSMUXED"->"Дорожки перенесены без перекодирования"
                                            "PARTIAL"->"Частичное перекодирование дорожек"
                                            "TRANSCODED"->"Видео перекодировано"
                                            else->"Способ преобразования не подтверждён"
                                        },style=MaterialTheme.typography.bodySmall)
                                    }
                                    exportSavings(out.sourceBytes,out.file.length())?.let { saved ->
                                        Text(if(saved>=0) "Размер меньше на %.1f%%".format(saved) else "Размер больше на %.1f%%".format(-saved),style=MaterialTheme.typography.bodySmall)
                                    }
                                    if(!out.facts.video) {
                                        out.photoPreset?.let { Text("Профиль: ${it.label}",style=MaterialTheme.typography.bodySmall) }
                                        out.actualJpeg?.let { Text("Экспорт JPEG: $it%",style=MaterialTheme.typography.bodySmall) }
                                    }
                                    out.trial?.let { Text("Lab · ${it.preset.label}",style=MaterialTheme.typography.bodySmall) }
                                    if(out.targetExceeded) Text("Целевой размер превышен",color=MaterialTheme.colorScheme.error)
                                    out.warnings.forEach { Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error) }
                                    var playing by remember { mutableStateOf(false) }
                                    if(out.facts.video) {
                                        OutlinedButton(onClick={playing=!playing}) { Text(if(playing) "Закрыть видео" else "Воспроизвести видео") }
                                        if(playing) VideoPreview(Uri.fromFile(out.file))
                                    }
                                    OutlinedButton(onClick={tick();compareOutput=if(compareOutput==out) null else out;published=null},modifier=Modifier.fillMaxWidth()) { Text("Сравнить до / после") }
                                    AnimatedVisibility(compareOutput==out) {
                                        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                            ComparePreview(out.original,Uri.fromFile(out.file),out.facts.video,comparisonTimeUs(out.sourceSegment,0L))
                                            if(out.facts.video) SyncedVideoCompare(out.original,Uri.fromFile(out.file),out.sourceSegment?.startMs ?: 0L)
                                            else DetailLossPanel(out.original,Uri.fromFile(out.file))
                                            OutlinedButton(onClick={publishedPicker(arrayOf(if(out.facts.video) "video/*" else "image/*"))}) { Text("Импортировать полученный статус") }
                                            published?.let { uri ->
                                                Text("Локальный экспорт / полученный файл")
                                                ComparePreview(Uri.fromFile(out.file),uri,out.facts.video,beforeLabel="Экспорт",afterLabel="Статус")
                                                if(out.facts.video) SyncedVideoCompare(Uri.fromFile(out.file),uri,0L)
                                                else DetailLossPanel(Uri.fromFile(out.file),uri)
                                            }
                                        }
                                    }
                                    ExportActions(out.file)
                                }
                            }
                        }
                        item { Text("WhatsApp может дополнительно сжимать файлы. HD не гарантируется.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    StudioPage.LAB.name -> {
                        item { WhatsAppLabPanel(lab) { calibrated -> if(calibrated.video) videoCalibration=calibrated else photoCalibration=calibrated } }
                    }
                    "HISTORY" -> {
                        item {
                            NamedLibraryPanel(library,settings,selected,!state.busy,onLoadPreset={settings=it;tab=0;if(selected.isNotEmpty()) pageName=StudioPage.EDITOR.name},onLoadProject={entry ->
                                selected=entry.files;settings=entry.settings;tab=0;pageName=StudioPage.EDITOR.name;error=""
                            })
                            Text("Временная история · 7 дней",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if(history.isEmpty()) item {
                            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                    StudioIcon(R.drawable.studio_history,Modifier.size(40.dp))
                                    Text("История пока пуста",style=MaterialTheme.typography.titleMedium)
                                    Text("Здесь появятся обработанные файлы",style=MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        items(history,key={it.name}) { file ->
                            OutlinedCard(onClick={tick();historySelected=if(historySelected==file) null else file},modifier=Modifier.fillMaxWidth(),colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surface),border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
                                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                        StudioIcon(if(file.extension=="mp4") R.drawable.studio_video else R.drawable.studio_photo,Modifier.size(28.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(if(file.extension=="mp4") "Видео · ${sizeLabel(file.length())}" else "Фото · ${sizeLabel(file.length())}",style=MaterialTheme.typography.titleMedium)
                                            Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(file.lastModified())),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        StudioIcon(if(historySelected==file) R.drawable.studio_expand else R.drawable.studio_arrow)
                                    }
                                    AnimatedVisibility(historySelected==file) {
                                        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                            Preview(Uri.fromFile(file),file.extension=="mp4",Modifier.fillMaxWidth().height(160.dp))
                                            if(historySelected==file) {
                                                val record by produceState<ExportRecord?>(null,file) { value=withContext(Dispatchers.IO) { ExportHistory(context).load(file) } }
                                                record?.let { saved ->
                                                    val accessible=context.contentResolver.persistedUriPermissions.any { it.uri==saved.original && it.isReadPermission }
                                                    if(accessible) {
                                                        OutlinedButton(enabled=!state.busy,onClick={selected=listOf(saved.original);settings=saved.settings;tab=0;pageName=StudioPage.EDITOR.name;error=""},modifier=Modifier.fillMaxWidth()) { Text("Повторить исходник с настройками") }
                                                        var compare by remember(file) { mutableStateOf(false) }
                                                        OutlinedButton(onClick={compare=!compare}) { Text(if(compare) "Закрыть сравнение" else "Сравнить с оригиналом") }
                                                        if(compare) {
                                                            ComparePreview(saved.original,Uri.fromFile(file),file.extension=="mp4",comparisonTimeUs(saved.segment,0L))
                                                            if(file.extension=="mp4") SyncedVideoCompare(saved.original,Uri.fromFile(file),saved.segment?.startMs ?: 0L)
                                                            else DetailLossPanel(saved.original,Uri.fromFile(file))
                                                        }
                                                    } else Text("Доступ к оригиналу утрачен; экспорт сохранён.",style=MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                            ExportActions(file)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        item {
                            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Text("Оформление",style=MaterialTheme.typography.titleLarge)
                                    StudioThemeMode.entries.forEach { mode ->
                                        Row(Modifier.fillMaxWidth().selectable(selected=themeMode==mode,role=Role.RadioButton,onClick={tick();onThemeChange(mode)}).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                                            Text(mode.label,modifier=Modifier.weight(1f));RadioButton(themeMode==mode,onClick=null)
                                        }
                                    }
                                    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                                    Option("Тактильная отдача","Лёгкий отклик при выборе настроек.",haptics,true,onHapticsChange)
                                }
                            }
                        }
                        item {
                            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                    Text("Обработка и уведомления",style=MaterialTheme.typography.titleLarge)
                                    Text("Обработка продолжается в фоне. После завершения процесса можно повторить сохранённую очередь с начала. Готовые файлы остаются в истории.",style=MaterialTheme.typography.bodySmall)
                                    if(Build.VERSION.SDK_INT>=33) OutlinedButton(onClick={notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)}) { Text("Разрешить уведомления") }
                                }
                            }
                        }
                        item {
                            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                    Text("Временные файлы",style=MaterialTheme.typography.titleLarge)
                                    Text("Новые результаты хранятся во внутреннем хранилище до 7 дней. Старые файлы кэша могут быть удалены Android раньше. Сохраните важные файлы в галерею.",style=MaterialTheme.typography.bodySmall)
                                    var confirm by remember { mutableStateOf(false) }
                                    OutlinedButton(enabled=!state.busy,onClick={confirm=true}) { Text("Очистить временную историю") }
                                    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Удалить временные файлы?")},text={Text("Копии, сохранённые в галерею, останутся.")},confirmButton={TextButton(onClick={
                                        confirm=false;scope.launch { withContext(Dispatchers.IO) { historyFiles(context).forEach { it.delete() };ExportHistory(context).prune(historyFiles(context)) };history=emptyList();StudioState.outputs=emptyList();compareOutput=null }
                                    }) { Text("Удалить") }},dismissButton={TextButton(onClick={confirm=false}) { Text("Отмена") }})
                                }
                            }
                        }
                        item {
                            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                Text("Конфиденциальность",style=MaterialTheme.typography.titleLarge)
                                Text("Все файлы обрабатываются локально, без аккаунта и сервера.")
                                Text("WhatsApp может дополнительно сжимать статусы. Smart Quality — экспериментальная эвристика, а не гарантия HD.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("StatusLab 0.9.1-alpha · Studio Pro",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
