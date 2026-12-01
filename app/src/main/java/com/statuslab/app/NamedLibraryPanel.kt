package com.statuslab.app

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
internal fun NamedLibraryPanel(library:NamedLibrary,settings:MediaQualitySettings,selected:List<Uri>,enabled:Boolean,
    onLoadPreset:(MediaQualitySettings)->Unit,onLoadProject:(LibraryEntry)->Unit) {
    val context=LocalContext.current
    var presets by remember(library) { mutableStateOf(library.presets()) }
    var projects by remember(library) { mutableStateOf(library.projects()) }
    var expanded by remember { mutableStateOf(false) }
    var saveType by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<Pair<Boolean,LibraryEntry>?>(null) }
    fun refresh() { presets=library.presets();projects=library.projects() }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Мои пресеты и проекты",style=MaterialTheme.typography.titleMedium)
            TextButton(onClick={expanded=!expanded;refresh()}) { Text(if(expanded) "Свернуть" else "Открыть · ${presets.size} пресетов / ${projects.size} проектов") }
            if(expanded) {
                OutlinedButton(enabled=enabled,onClick={name="";saveType="preset";message=""},modifier=Modifier.fillMaxWidth()) { Text("Сохранить текущие настройки") }
                OutlinedButton(enabled=enabled && selected.isNotEmpty(),onClick={name="";saveType="project";message=""},modifier=Modifier.fillMaxWidth()) { Text("Сохранить проект с оригиналами") }
                Text("Проекты хранят ссылки на оригиналы и настройки, а не копии медиа. Экспорты имеют отдельный срок хранения.",style=MaterialTheme.typography.bodySmall)
                if(message.isNotEmpty()) Text(message,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                presets.forEach { p ->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        TextButton(enabled=enabled,onClick={onLoadPreset(p.settings)},modifier=Modifier.weight(1f)) { Text(p.name) }
                        TextButton(enabled=enabled,onClick={deleting=false to p}) { Text("Удалить") }
                    }
                }
                projects.forEach { p ->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        TextButton(enabled=enabled,onClick={
                            val grants=context.contentResolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }.toSet()
                            if(p.files.all { it in grants }) { message="";onLoadProject(p) }
                            else message="Доступ к части оригиналов утрачен. Выберите их заново."
                        },modifier=Modifier.weight(1f)) { Text("${p.name} · ${p.files.size} файлов") }
                        TextButton(enabled=enabled,onClick={deleting=true to p}) { Text("Удалить") }
                    }
                }
            }
        }
    }
    if(saveType.isNotEmpty()) AlertDialog(onDismissRequest={saveType=""},title={Text(if(saveType=="preset") "Новый пресет" else "Новый проект")},
        text={OutlinedTextField(value=name,onValueChange={name=it.take(60)},label={Text("Название")},singleLine=true)},
        confirmButton={TextButton(enabled=name.isNotBlank() && enabled,onClick={
            val ok=if(saveType=="preset") library.savePreset(name,settings) else {
                val grants=context.contentResolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }.toSet()
                selected.all { it in grants } && library.saveProject(name,selected,settings)
            }
            message=if(ok) "" else "Не удалось сохранить: проверьте доступ, уникальность имени и лимит 20."
            saveType="";refresh()
        }) { Text("Сохранить") }},dismissButton={TextButton(onClick={saveType=""}) { Text("Отмена") }})
    deleting?.let { (project,p) ->
        AlertDialog(onDismissRequest={deleting=null},title={Text("Удалить ${p.name}?")},text={Text("Оригиналы и экспортированные файлы не удаляются.")},
            confirmButton={TextButton(enabled=enabled,onClick={
                val ok=if(project) library.deleteProject(p.id) else library.deletePreset(p.id)
                if(!ok) message="Не удалось удалить"
                deleting=null;refresh()
            }) { Text("Удалить") }},dismissButton={TextButton(onClick={deleting=null}) { Text("Отмена") }})
    }
}
