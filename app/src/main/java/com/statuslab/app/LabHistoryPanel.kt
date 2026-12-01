package com.statuslab.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
internal fun LabHistoryPanel(entries:List<LabHistoryEntry>,enabled:Boolean,onClear:()->Unit) {
    var open by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var limit by remember { mutableIntStateOf(8) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Журнал испытаний",style=MaterialTheme.typography.titleLarge)
            Text("До 100 измерений, локально, без хранения копий файлов. Сравнивайте одинаковые условия и исходники.",style=MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick={open=!open},modifier=Modifier.fillMaxWidth()) { Text(if(open) "Свернуть" else "Открыть · ${entries.size}") }
            if(open) {
                entries.take(limit).forEach { m ->
                    HorizontalDivider()
                    Text("${m.variant} · ${if(m.video) "Видео" else "Фото"}",style=MaterialTheme.typography.titleMedium)
                    Text("WA ${m.version} · ${m.route} · ${m.profileVersion}",style=MaterialTheme.typography.bodySmall)
                    Text("${m.sender} → ${m.receiver.ifBlank { "не указано" }} · ${m.content.ifBlank { "тип не указан" }}",style=MaterialTheme.typography.bodySmall)
                    Text(String.format(Locale.US,"SSIM %.4f · %d × %d · %.2f МБ",m.ssim,m.width,m.height,m.bytes/1_000_000.0))
                    if(m.video) Text("FPS по метаданным: ${m.fps}",style=MaterialTheme.typography.bodySmall)
                    Text("SHA-256 оригинал / статус: "+if(m.sourceIdentical) "совпадают" else "различаются",style=MaterialTheme.typography.bodySmall)
                    Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(m.date)),style=MaterialTheme.typography.bodySmall)
                }
                if(entries.size>limit) TextButton(onClick={limit+=8}) { Text("Показать ещё") }
                if(entries.isNotEmpty()) TextButton(enabled=enabled,onClick={confirm=true}) { Text("Очистить журнал") }
            }
        }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Удалить журнал испытаний?")},
        text={Text("Экспорты и исходные файлы останутся.")},
        confirmButton={TextButton(enabled=enabled,onClick={confirm=false;onClear()}) { Text("Удалить") }},
        dismissButton={TextButton(onClick={confirm=false}) { Text("Отмена") }})
}
