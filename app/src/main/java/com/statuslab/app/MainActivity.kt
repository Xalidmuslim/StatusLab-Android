package com.statuslab.app

import android.Manifest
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.roundToInt

class MainActivity: ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colors=if(isSystemInDarkTheme()) darkColorScheme(primary=Color(0xFFA8DFCA),surface=Color(0xFF171D1B)) else lightColorScheme(primary=Color(0xFF176B58),surface=Color(0xFFF7F8F5))
            MaterialTheme(colorScheme=colors) { Surface(Modifier.fillMaxSize()) { StudioScreen() } }
        }
    }
}
private fun sizeLabel(bytes:Long?)=bytes?.let { "%.2f МБ".format(it/1_000_000.0) } ?: "Размер неизвестен"
private fun fileMime(file:File)=if(file.extension=="mp4") "video/mp4" else "image/jpeg"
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
    if(bitmap!=null) Image(bitmap!!.asImageBitmap(),contentDescription="Предпросмотр",contentScale=ContentScale.Fit,modifier=modifier)
    else Box(modifier,contentAlignment=Alignment.Center) { Text("Предпросмотр") }
}
@Composable
private fun VideoPreview(uri:Uri) {
    val context=LocalContext.current
    val view=remember(uri) { VideoView(context).apply { setMediaController(MediaController(context).also { it.setAnchorView(this) });setVideoURI(uri) } }
    DisposableEffect(view) { onDispose { view.stopPlayback() } }
    AndroidView(factory={view},modifier=Modifier.fillMaxWidth().height(260.dp))
}
@Composable
private fun ComparePreview(before:Uri,after:Uri,video:Boolean) {
    val context=LocalContext.current
    val pair by produceState<Pair<ImageBitmap?,ImageBitmap?>>(null to null,before,after,video) {
        value=withContext(Dispatchers.IO) { thumb(context,before,video,720)?.asImageBitmap() to thumb(context,after,video,720)?.asImageBitmap() }
    }
    var position by remember(before,after) { mutableFloatStateOf(0.5f) }
    val (a,b)=pair
    if(a==null || b==null) { Text("Сравнение: кадр недоступен");return }
    Canvas(Modifier.fillMaxWidth().height(250.dp)) {
        fun fitted(image:ImageBitmap):Pair<IntOffset,IntSize> {
            val scale=minOf(size.width/image.width,size.height/image.height)
            val w=(image.width*scale).roundToInt().coerceAtLeast(1);val h=(image.height*scale).roundToInt().coerceAtLeast(1)
            return IntOffset(((size.width-w)/2).roundToInt(),((size.height-h)/2).roundToInt()) to IntSize(w,h)
        }
        val (ao,asz)=fitted(a);val (bo,bsz)=fitted(b)
        drawRect(Color.Black)
        drawImage(b,dstOffset=bo,dstSize=bsz)
        clipRect(right=size.width*position) { drawRect(Color.Black);drawImage(a,dstOffset=ao,dstSize=asz) }
        val x=size.width*position
        drawLine(Color.White,androidx.compose.ui.geometry.Offset(x,0f),androidx.compose.ui.geometry.Offset(x,size.height),2.dp.toPx())
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text("Оригинал");Text("Результат") }
    Slider(value=position,onValueChange={position=it})
    if(video) Text("Сравнивается первый кадр, не всё видео.",style=MaterialTheme.typography.bodySmall)
}

@Composable
private fun FactsText(facts:MediaFacts,bytes:Long?) {
    Text("${facts.width} × ${facts.height} · ${sizeLabel(bytes)}")
    if(facts.video) {
        Text("${facts.durationMs/1000} сек. · "+(if(facts.fps>0) "${facts.fps} FPS" else "FPS неизвестен")+" · "+(if(facts.bitrate>0) "%.2f Мбит/с".format(facts.bitrate/1_000_000.0) else "битрейт неизвестен"))
        Text((facts.videoCodec ?: "Кодек неизвестен")+(if(facts.hdr) " · HDR" else ""))
    }
}
@Composable
private fun ExportActions(file:File) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val document=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(fileMime(file))) { uri ->
        if(uri!=null) scope.launch {
            saving=true
            val result=runCatching { withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("Не удалось записать файл") } }
            saving=false;Toast.makeText(context,if(result.isSuccess) "Файл сохранён" else "Не удалось сохранить",Toast.LENGTH_SHORT).show()
        }
    }
    Button(onClick={shareFile(context,file,"com.whatsapp")},modifier=Modifier.fillMaxWidth()) { Text("WhatsApp") }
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
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) { Text(label);Text(description,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
        Switch(checked,onChange,enabled=enabled)
    }
}

@Composable
fun StudioScreen() {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var options by remember { mutableStateOf(QualityOptions()) }
    var inspected by remember { mutableStateOf<StudioInput?>(null) }
    var error by remember { mutableStateOf("") }
    var history by remember { mutableStateOf<List<File>>(emptyList()) }
    var historySelected by remember { mutableStateOf<File?>(null) }
    var published by remember { mutableStateOf<Uri?>(null) }
    var compareOutput by remember { mutableStateOf<StudioOutput?>(null) }
    val state=StudioState
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if(!state.busy && uris.isNotEmpty()) {
            val next=uris.distinct().take(20)
            next.forEach { runCatching { context.contentResolver.takePersistableUriPermission(it,Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
            selected.filter { it !in next }.forEach { runCatching { context.contentResolver.releasePersistableUriPermission(it,Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
            selected=next;inspected=null;error=if(uris.size>20) "Выбраны первые 20 файлов" else ""
        }
    }
    val publishedPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { published=it }
    val notificationPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(selected) {
        inspected=null
        selected.firstOrNull()?.let { uri ->
            try { inspected=withContext(Dispatchers.IO) { inspectStudio(context,uri) } }
            catch(e:CancellationException) { throw e }
            catch(e:Exception) { error=e.localizedMessage ?: "Не удалось прочитать первый файл" }
        }
    }
    LaunchedEffect(tab,state.busy,state.outputs.size) {
        if(tab==1 && !state.busy) history=withContext(Dispatchers.IO) { historyFiles(context) }
    }
    Scaffold(bottomBar={
        NavigationBar {
            listOf("Главная","История","Настройки").forEachIndexed { i,title ->
                NavigationBarItem(selected=tab==i,onClick={tab=i},icon={Text(listOf("◉","◷","⚙")[i])},label={Text(title)})
            }
        }
    }) { padding ->
        key(tab) {
            LazyColumn(Modifier.fillMaxSize().padding(padding).safeDrawingPadding(),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                item { Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
                Text("StatusLab",style=MaterialTheme.typography.headlineLarge)
                Text(listOf("Smart Studio · локальная обработка","История обработки","Настройки и конфиденциальность")[tab],color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(state.busy) {
                    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(state.status)
                        if(state.progress>=0) { LinearProgressIndicator(progress={state.progress/100f},modifier=Modifier.fillMaxWidth());Text("${state.progress}%") }
                        else LinearProgressIndicator(Modifier.fillMaxWidth())
                        OutlinedButton(onClick={state.cancel(context)}) { Text("Отменить обработку") }
                    } }
                }
                } }
                when(tab) {
                    0 -> {
                        item { Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        Button(enabled=!state.busy,onClick={picker.launch(arrayOf("image/*","video/*"))},modifier=Modifier.fillMaxWidth()) { Text("Выбрать фото и видео · до 20") }
                        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
                        AnimatedVisibility(visible=selected.isNotEmpty()) {
                            Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                                Text("Выбрано: ${selected.size}",style=MaterialTheme.typography.titleMedium)
                                inspected?.let { input ->
                                    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                        Preview(input.uri,input.facts.video,Modifier.fillMaxWidth().height(180.dp))
                                        FactsText(input.facts,input.bytes)
                                        val p=planQuality(input.facts,options)
                                        Text("План: ${p.dimensions.width} × ${p.dimensions.height} · ${p.scene.label}")
                                        Text(if(p.copyOriginal) "Без локального перекодирования" else if(input.facts.video) "H.264 · %.2f Мбит/с".format(p.bitrate/1_000_000.0) else "JPEG ${p.jpeg}%")
                                        if(p.toneMap) Text("HDR → SDR")
                                    } }
                                }
                                Text("Качество",style=MaterialTheme.typography.titleLarge)
                                val modes=listOf<Profile?>(null)+Profile.entries
                                modes.forEach { mode ->
                                    OutlinedCard(onClick={options=options.copy(profile=mode)},enabled=!state.busy,modifier=Modifier.fillMaxWidth()) {
                                        Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                                            RadioButton(options.profile==mode,onClick=null)
                                            Column { Text(mode?.let { when(it) { Profile.COMPACT->"Компактный";Profile.BALANCED->"Баланс";Profile.DETAIL->"Детализация" } } ?: "Smart Quality · авто");Text(mode?.title ?: "Адаптация под кадры и параметры файла",style=MaterialTheme.typography.bodySmall) }
                                        }
                                    }
                                }
                                Text("Содержание")
                                Scene.entries.chunked(2).forEach { pair -> Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { scene -> FilterChip(selected=options.scene==scene,onClick={options=options.copy(scene=scene)},label={Text(scene.label)},enabled=!state.busy) }
                                } }
                                Option("Без повторного кодирования","Для совместимых оригиналов; сохраняет исходные метаданные.",options.copyCompatible,!state.busy) { options=options.copy(copyCompatible=it) }
                                Option("Формат 9:16","Вписать без растягивания, с полями.",options.portrait,!state.busy) { options=options.copy(portrait=it) }
                                Option("Мягкая резкость фото","Локальный фильтр, не нейросеть.",options.enhance,!state.busy) { options=options.copy(enhance=it) }
                                Option("Снижение шума","Необязательный фильтр фото и видео; может смягчить детали.",options.denoise,!state.busy) { options=options.copy(denoise=it) }
                                Text("Нарезка видео")
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { listOf(0,30,60).forEach { n ->
                                    FilterChip(selected=options.segmentSeconds==n,onClick={options=options.copy(segmentSeconds=n)},label={Text(if(n==0) "Нет" else "$n сек.")},enabled=!state.busy)
                                } }
                                Button(enabled=!state.busy && selected.isNotEmpty(),onClick={state.start(context,StudioRequest(selected.toList(),options))},modifier=Modifier.fillMaxWidth()) { Text("Обработать ${selected.size} файлов") }
                            }
                        }
                        if(!state.busy && state.status.isNotBlank()) Text(state.status,style=MaterialTheme.typography.titleMedium)
                        state.errors.forEach { Text(it,color=MaterialTheme.colorScheme.error) }
                        } }
                        items(state.outputs,key={it.file.name}) { out ->
                                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Preview(Uri.fromFile(out.file),out.facts.video,Modifier.fillMaxWidth().height(190.dp))
                                    Text(if(out.copied) "Оригинал без перекодирования" else if(out.fallback) "Резервное кодирование" else "Обработано",style=MaterialTheme.typography.titleMedium)
                                    FactsText(out.facts,out.file.length())
                                    var playing by remember { mutableStateOf(false) }
                                    if(out.facts.video) {
                                        OutlinedButton(onClick={playing=!playing}) { Text(if(playing) "Закрыть видео" else "Воспроизвести видео") }
                                        if(playing) VideoPreview(Uri.fromFile(out.file))
                                    }
                                    OutlinedButton(onClick={compareOutput=if(compareOutput==out) null else out;published=null}) { Text("Сравнить до / после") }
                                    if(compareOutput==out) {
                                        ComparePreview(out.original,Uri.fromFile(out.file),out.facts.video)
                                        OutlinedButton(onClick={publishedPicker.launch(arrayOf(if(out.facts.video) "video/*" else "image/*"))}) { Text("Импортировать полученный статус") }
                                        published?.let { uri -> Text("Локальный экспорт / полученный файл");ComparePreview(Uri.fromFile(out.file),uri,out.facts.video) }
                                    }
                                    ExportActions(out.file)
                                } }
                        }
                    }
                    1 -> {
                        item { Column { Text("Временная история · 7 дней");if(history.isEmpty()) Text("История пока пуста") } }
                        items(history,key={it.name}) { file ->
                            OutlinedCard(onClick={historySelected=if(historySelected==file) null else file},modifier=Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(if(file.extension=="mp4") "Видео · ${sizeLabel(file.length())}" else "Фото · ${sizeLabel(file.length())}")
                                    Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(file.lastModified())),style=MaterialTheme.typography.bodySmall)
                                    if(historySelected==file) { Preview(Uri.fromFile(file),file.extension=="mp4",Modifier.fillMaxWidth().height(160.dp));ExportActions(file) }
                                }
                            }
                        }
                    }
                    2 -> {
                        item { Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        Text("Все файлы обрабатываются локально, без аккаунта и сервера.")
                        Text("WhatsApp может дополнительно сжимать статусы. Smart Quality — экспериментальная эвристика, а не гарантия HD.")
                        if(Build.VERSION.SDK_INT>=33) OutlinedButton(onClick={notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)}) { Text("Разрешить уведомления") }
                        Text("Обработка продолжается в foreground service. При принудительной остановке или завершении процесса очередь не восстанавливается.")
                        var confirm by remember { mutableStateOf(false) }
                        OutlinedButton(enabled=!state.busy,onClick={confirm=true}) { Text("Очистить временную историю") }
                        if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Удалить временные файлы?")},text={Text("Копии, сохранённые в галерею, останутся.")},confirmButton={TextButton(onClick={
                            confirm=false;scope.launch { withContext(Dispatchers.IO) { historyFiles(context).forEach { it.delete() } };history=emptyList();StudioState.outputs=emptyList();compareOutput=null }
                        }) { Text("Удалить") }},dismissButton={TextButton(onClick={confirm=false}) { Text("Отмена") }})
                        Text("StatusLab 0.2.0 · тестовая версия",style=MaterialTheme.typography.bodySmall)
                        } }
                    }
                }
            }
        }
    }
}
