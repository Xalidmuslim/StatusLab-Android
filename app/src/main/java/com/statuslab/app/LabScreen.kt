package com.statuslab.app

import android.content.Intent
import android.content.ClipData
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.util.UUID
import java.util.Locale

internal class LabUiState {
    var original by mutableStateOf<Uri?>(null)
    var version by mutableStateOf("")
    var route by mutableStateOf("Прямой статус")
    var expanded by mutableStateOf(false)
    var receiver by mutableStateOf("")
    var content by mutableStateOf("")
    var measurements by mutableStateOf<Map<String,LabMeasurement>>(emptyMap())
    var pending by mutableStateOf<StudioOutput?>(null)
    var pendingControl by mutableStateOf<StudioOutput?>(null)
    var control by mutableStateOf<ControlMeasurement?>(null)
    var measuring by mutableStateOf(false)
    var error by mutableStateOf("")
    var saved by mutableStateOf("")
}
private fun metricNumber(value:Double,digits:Int=3)=if(value.isInfinite()) "∞" else String.format(Locale.US,"%.${digits}f",value)
private fun mb(bytes:Long?)=bytes?.let { String.format(Locale.US,"%.2f МБ",it/1_000_000.0) } ?: "неизвестно"
@Composable
private fun DetailColorText(metrics:DetailColorMetrics) {
    Text("Ошибка цвета: ${metricNumber(metrics.chromaMae,2)} / 255 · меньше лучше",style=MaterialTheme.typography.bodySmall)
    Text("Потеря контраста границ: "+(metrics.edgeLoss?.let { metricNumber(it*100,1)+"%" } ?: "нет выраженных границ"),style=MaterialTheme.typography.bodySmall)
}
@Composable
internal fun WhatsAppLabPanel(lab:LabUiState,onCalibrated:(CalibratedProfile)->Unit) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    val state=StudioState
    val tick=studioTick()
    val historyStore=remember { LabHistory(context) }
    var journal by remember { mutableStateOf<List<LabHistoryEntry>>(emptyList()) }
    LaunchedEffect(historyStore) { journal=withContext(Dispatchers.IO) { historyStore.read() } }
    val originalPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null && !state.busy && !lab.measuring) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            lab.original=uri;lab.error="";lab.saved=""
        }
    }
    val receivedPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val out=lab.pending;lab.pending=null
        if(uri!=null && out!=null && !lab.measuring && !state.busy) {
            lab.measuring=true;lab.error="";lab.saved=""
            scope.launch {
                try {
                    val m=measureTrial(context,out,uri)
                    lab.measurements=lab.measurements+(out.file.name to m)
                    val persisted=withContext(Dispatchers.IO) { historyStore.save(historyTrial(out,m)) }
                    if(!persisted) lab.error="Измерение выполнено, но не удалось записать журнал"
                    journal=withContext(Dispatchers.IO) { historyStore.read() }
                }
                catch(e:CancellationException) { throw e }
                catch(e:Exception) { lab.error=e.localizedMessage ?: "Не удалось сравнить файл" }
                finally { lab.measuring=false }
            }
        }
    }
    val controlPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val out=lab.pendingControl;lab.pendingControl=null
        if(uri!=null && out!=null && !lab.measuring && !state.busy) {
            lab.measuring=true;lab.error="";lab.saved="";lab.control=null
            scope.launch {
                try {
                    val m=measureControl(context,out,uri);lab.control=m
                    val persisted=withContext(Dispatchers.IO) { historyStore.save(historyControl(out,m)) }
                    if(!persisted) lab.error="Контроль измерен, но журнал не записан"
                    journal=withContext(Dispatchers.IO) { historyStore.read() }
                }
                catch(e:CancellationException) { throw e }
                catch(e:Exception) { lab.error=e.localizedMessage ?: "Не удалось сравнить контроль" }
                finally { lab.measuring=false }
            }
        }
    }
    val trials=state.outputs.filter { it.trial!=null }
    val ready=!state.busy && !lab.measuring
    Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("Экспериментальная лаборатория",style=MaterialTheme.typography.titleLarge)
                Text("1. Создайте варианты и опубликуйте также исходник без обработки.\n2. Используйте один способ и одну пару устройств для всех статусов.\n3. Импортируйте полученные файлы со второго телефона без пересжатия.",style=MaterialTheme.typography.bodyMedium)
                Text("Нужен оригинал фото или видео до 90 секунд. Не добавляйте надписи, обрезку или эффекты в WhatsApp.",style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(value=lab.version,onValueChange={lab.version=it.take(40)},enabled=ready,label={Text("Версия WhatsApp")},placeholder={Text("Укажите версию из настроек")},singleLine=true,modifier=Modifier.fillMaxWidth())
                OutlinedTextField(value=lab.receiver,onValueChange={lab.receiver=it.take(60)},enabled=ready,label={Text("Модель второго устройства (необязательно)")},singleLine=true,modifier=Modifier.fillMaxWidth())
                OutlinedTextField(value=lab.content,onValueChange={lab.content=it.take(60)},enabled=ready,label={Text("Тип исходника: реклама, фото, движение…")},singleLine=true,modifier=Modifier.fillMaxWidth())
                Text("Способ публикации",style=MaterialTheme.typography.titleMedium)
                listOf("Прямой статус","Из чата в статус","HD-чат → статус").forEach { route ->
                    FilterChip(selected=lab.route==route,enabled=ready,onClick={tick();lab.route=route},label={Text(route)})
                }
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Switch(checked=lab.expanded,onCheckedChange={lab.expanded=it},enabled=ready)
                    Text("Расширенные 5 вариантов · больше времени и памяти",modifier=Modifier.padding(start=8.dp))
                }
                OutlinedButton(enabled=ready,onClick={originalPicker.launch(arrayOf("image/*","video/*"))},modifier=Modifier.fillMaxWidth()) { Text(if(lab.original==null) "Выбрать оригинал" else "Оригинал выбран · заменить") }
                Button(enabled=ready && lab.original!=null && lab.version.trim().isNotBlank(),onClick={
                    val original=lab.original ?: return@Button
                    lab.measurements=emptyMap();lab.control=null;lab.error="";lab.saved=""
                    val request=LabRequest(UUID.randomUUID().toString(),lab.version.trim(),lab.route,lab.expanded,lab.receiver.trim(),lab.content.trim())
                    state.start(context,StudioRequest(listOf(original),MediaQualitySettings(),request))
                },modifier=Modifier.fillMaxWidth()) { Text(if(lab.expanded) "Создать 5 тестовых вариантов" else "Создать 3 тестовых варианта") }
                Text("Профили: фото $PHOTO_PROFILE_VERSION · видео $STATUS_PROFILE_VERSION. Настройки экспериментальные, не спецификация WhatsApp.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        state.errors.forEach { Text(it,color=MaterialTheme.colorScheme.error) }
        if(lab.error.isNotBlank()) Text(lab.error,color=MaterialTheme.colorScheme.error)
        if(trials.isNotEmpty()) {
            val tag=trials.first().trial!!
            Text("Тест: WhatsApp ${tag.whatsappVersion} · ${tag.route}",style=MaterialTheme.typography.titleMedium)
            val original=trials.first()
            val control=lab.control?.takeIf { it.session==tag.session }
            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Контроль · без обработки",style=MaterialTheme.typography.titleLarge)
                    Text("Опубликуйте исходник без изменений тем же способом: ${tag.route}.",style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(enabled=ready,onClick={
                        try {
                            val share=Intent(Intent.ACTION_SEND).apply {
                                type=context.contentResolver.getType(original.original) ?: if(original.facts.video) "video/*" else "image/*"
                                putExtra(Intent.EXTRA_STREAM,original.original)
                                clipData=ClipData.newRawUri("Оригинал",original.original)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(share,"Поделиться оригиналом"))
                        } catch(e:Exception) { lab.error="Не удалось открыть оригинал: ${e.localizedMessage ?: "ошибка доступа"}" }
                    },modifier=Modifier.fillMaxWidth()) { Text("Поделиться оригиналом") }
                    OutlinedButton(enabled=ready,onClick={
                        lab.pendingControl=original;controlPicker.launch(arrayOf(if(original.facts.video) "video/*" else "image/*"))
                    },modifier=Modifier.fillMaxWidth()) { Text("Импортировать контрольный статус") }
                    control?.let { m ->
                        FactsText(m.receivedFacts,m.receivedBytes)
                        Text("Контроль: SSIM ${metricNumber(m.metrics.ssim)} · PSNR ${metricNumber(m.metrics.psnr,1)} дБ")
                        DetailColorText(m.detailColor)
                        Text(if(m.byteIdentical) "SHA-256: статус побайтово совпадает с оригиналом" else "SHA-256: файлы различаются; это не доказывает пересжатие",style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
            trials.forEach { out ->
                val t=out.trial!!
                Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(t.preset.label,style=MaterialTheme.typography.titleLarge)
                        FactsText(out.facts,out.file.length())
                        if(out.targetExceeded) Text("Целевой размер превышен",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                        if(out.fallback) Text("Резервный кодировщик: не участвует в выборе профиля",style=MaterialTheme.typography.bodySmall)
                        out.warnings.forEach { Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error) }
                        ExportActions(out.file)
                        OutlinedButton(enabled=ready,onClick={
                            lab.pending=out;receivedPicker.launch(arrayOf(if(out.facts.video) "video/*" else "image/*"))
                        },modifier=Modifier.fillMaxWidth()) { Text("Импортировать полученный статус") }
                        lab.measurements[out.file.name]?.let { m ->
                            HorizontalDivider()
                            Text("После публикации",style=MaterialTheme.typography.titleMedium)
                            FactsText(m.receivedFacts,m.score.receivedBytes)
                            Text("Оригинал → статус: SSIM ${metricNumber(m.score.ssim)} · PSNR ${metricNumber(m.score.psnr,1)} дБ")
                            Text("Экспорт → статус: SSIM ${metricNumber(m.exportMetrics.ssim)} · PSNR ${metricNumber(m.exportMetrics.psnr,1)} дБ")
                            Text("${mb(m.sourceBytes)} → ${mb(m.exportedBytes)} → ${mb(m.score.receivedBytes)}",style=MaterialTheme.typography.bodySmall)
                            DetailColorText(m.detailColor)
                            Text("SHA-256 · оригинал / статус: "+if(m.sourceIdentical) "совпадают" else "различаются",style=MaterialTheme.typography.bodySmall)
                            Text("SHA-256 · экспорт / статус: "+if(m.exportIdentical) "совпадают" else "различаются",style=MaterialTheme.typography.bodySmall)
                            control?.let { Text("Разница SSIM с контролем: ${metricNumber(m.score.ssim-it.metrics.ssim,4)}",style=MaterialTheme.typography.bodySmall) }
                            Text(if(m.sampleCount==1) "Метрики нормализованного изображения; не OCR и не оценка всех артефактов." else "Выборочные метрики по 3 кадрам, не анализ всего видео или плавности.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if(lab.measuring) { LinearProgressIndicator(Modifier.fillMaxWidth());Text("Сравнение кадров…") }
            val candidates=trials.filter { !it.fallback && !it.targetExceeded && it.warnings.isEmpty() && it.trial?.session==tag.session }.mapNotNull { lab.measurements[it.file.name]?.score }
            val best=bestAgainstControl(candidates,control?.metrics?.ssim)
            if(best!=null && ready && control!=null) {
                val winner=trials.first { it.trial?.preset==best.preset }
                Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text("Лучший по SSIM относительно контроля",style=MaterialTheme.typography.titleLarge)
                        Text("${best.preset.label} · SSIM ${metricNumber(best.ssim)}")
                        Text("Выбор по SSIM, не комплексное доказательство лучшего качества. Разница должна быть больше 0,001 (условный числовой порог). Повторите на разных исходниках.",style=MaterialTheme.typography.bodySmall)
                        Button(onClick={
                            val profile=LabStore(context).save(winner.facts.video,winner.trial!!,best,control)
                            onCalibrated(profile);lab.saved="Профиль сохранён для этого способа и версии WhatsApp."
                        },modifier=Modifier.fillMaxWidth()) { Text("Сохранить профиль калибровки") }
                    }
                }
            } else Text(when {
                control==null -> "Для выбора профиля нужен контрольный статус без обработки."
                bestTrial(candidates)==null -> "Измерьте минимум два разных варианта без резервного кодирования и превышения цели."
                else -> "Преимущество над необработанным контролем по SSIM не выявлено. Рекомендуется оригинал для этого теста; универсальный вывод невозможен."
            },style=MaterialTheme.typography.bodySmall)
        }
        if(lab.saved.isNotBlank()) Text(lab.saved,color=MaterialTheme.colorScheme.primary)
        LabHistoryPanel(journal,ready,onClear={
            scope.launch {
                if(withContext(Dispatchers.IO) { historyStore.clear() }) journal=emptyList()
                else lab.error="Не удалось очистить журнал"
            }
        })
    }
}
