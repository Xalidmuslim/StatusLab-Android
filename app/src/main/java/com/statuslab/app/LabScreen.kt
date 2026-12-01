package com.statuslab.app

import android.content.Intent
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
    var measurements by mutableStateOf<Map<String,LabMeasurement>>(emptyMap())
    var pending by mutableStateOf<StudioOutput?>(null)
    var measuring by mutableStateOf(false)
    var error by mutableStateOf("")
    var saved by mutableStateOf("")
}
private fun metricNumber(value:Double,digits:Int=3)=if(value.isInfinite()) "∞" else String.format(Locale.US,"%.${digits}f",value)
private fun mb(bytes:Long?)=bytes?.let { String.format(Locale.US,"%.2f МБ",it/1_000_000.0) } ?: "неизвестно"
@Composable
internal fun WhatsAppLabPanel(lab:LabUiState,onCalibrated:(CalibratedProfile)->Unit) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    val state=StudioState
    val tick=studioTick()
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
                try { lab.measurements=lab.measurements+(out.file.name to measureTrial(context,out,uri)) }
                catch(e:CancellationException) { throw e }
                catch(e:Exception) { lab.error=e.localizedMessage ?: "Не удалось сравнить файл" }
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
                Text("1. Создайте три варианта одного оригинала.\n2. Опубликуйте каждый одним способом.\n3. Импортируйте соответствующие полученные файлы со второго телефона без пересжатия.",style=MaterialTheme.typography.bodyMedium)
                Text("Нужен оригинал фото или видео до 60 секунд. Не добавляйте надписи, обрезку или эффекты в WhatsApp.",style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(value=lab.version,onValueChange={lab.version=it.take(40)},enabled=ready,label={Text("Версия WhatsApp")},placeholder={Text("Укажите версию из настроек")},singleLine=true,modifier=Modifier.fillMaxWidth())
                Text("Способ публикации",style=MaterialTheme.typography.titleMedium)
                listOf("Прямой статус","Из чата в статус").forEach { route ->
                    FilterChip(selected=lab.route==route,enabled=ready,onClick={tick();lab.route=route},label={Text(route)})
                }
                OutlinedButton(enabled=ready,onClick={originalPicker.launch(arrayOf("image/*","video/*"))},modifier=Modifier.fillMaxWidth()) { Text(if(lab.original==null) "Выбрать оригинал" else "Оригинал выбран · заменить") }
                Button(enabled=ready && lab.original!=null && lab.version.trim().isNotBlank(),onClick={
                    val original=lab.original ?: return@Button
                    lab.measurements=emptyMap();lab.error="";lab.saved=""
                    val request=LabRequest(UUID.randomUUID().toString(),lab.version.trim(),lab.route)
                    state.start(context,StudioRequest(listOf(original),MediaQualitySettings(),request))
                },modifier=Modifier.fillMaxWidth()) { Text("Создать 3 тестовых варианта") }
                Text("Профили: фото $PHOTO_PROFILE_VERSION · видео $STATUS_PROFILE_VERSION. Настройки экспериментальные, не спецификация WhatsApp.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        state.errors.forEach { Text(it,color=MaterialTheme.colorScheme.error) }
        if(lab.error.isNotBlank()) Text(lab.error,color=MaterialTheme.colorScheme.error)
        if(trials.isNotEmpty()) {
            val tag=trials.first().trial!!
            Text("Тест: WhatsApp ${tag.whatsappVersion} · ${tag.route}",style=MaterialTheme.typography.titleMedium)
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
                            Text(if(m.sampleCount==1) "Яркостные метрики нормализованного изображения." else "Яркостные метрики по 3 кадрам, не анализ всего видео.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if(lab.measuring) { LinearProgressIndicator(Modifier.fillMaxWidth());Text("Сравнение кадров…") }
            val candidates=trials.filter { !it.fallback && !it.targetExceeded && it.warnings.isEmpty() && it.trial?.session==tag.session }.mapNotNull { lab.measurements[it.file.name]?.score }
            val best=bestTrial(candidates)
            if(best!=null && ready) {
                val winner=trials.first { it.trial?.preset==best.preset }
                Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text("Лучший из измеренных вариантов",style=MaterialTheme.typography.titleLarge)
                        Text("${best.preset.label} · SSIM ${metricNumber(best.ssim)}")
                        Text("По выборочным кадрам и этой паре устройств. Повторите на разных исходниках перед универсальным выводом.",style=MaterialTheme.typography.bodySmall)
                        Button(onClick={
                            val profile=LabStore(context).save(winner.facts.video,winner.trial!!,best)
                            onCalibrated(profile);lab.saved="Профиль сохранён для этого способа и версии WhatsApp."
                        },modifier=Modifier.fillMaxWidth()) { Text("Сохранить профиль калибровки") }
                    }
                }
            } else Text("Для выбора профиля измерьте минимум два разных варианта без резервного кодирования и превышения цели.",style=MaterialTheme.typography.bodySmall)
        }
        if(lab.saved.isNotBlank()) Text(lab.saved,color=MaterialTheme.colorScheme.primary)
    }
}
