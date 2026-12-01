package com.statuslab.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun MediaSourceDialog(onGallery:()->Unit,onDocuments:()->Unit,onDismiss:()->Unit) {
    AlertDialog(onDismissRequest=onDismiss,title={Text("Источник файлов")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Button(onClick=onGallery,modifier=Modifier.fillMaxWidth()) { Text("Галерея") }
                Text("Фото и видео телефона · системный выбор медиа",style=MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick=onDocuments,modifier=Modifier.fillMaxWidth()) { Text("Файлы") }
                Text("Папки, накопители и файловый менеджер",style=MaterialTheme.typography.bodySmall)
            }
        },confirmButton={},dismissButton={TextButton(onClick=onDismiss) { Text("Отмена") }})
}

/** Photo Picker on supported Android versions, SAF document picker otherwise.
 * No broad storage permission; callers keep the selected URI grants. */
@Composable
internal fun rememberMediaSourcePicker(multiple:Boolean=false,onPicked:(List<Uri>)->Unit): (Array<String>)->Unit {
    val callback by rememberUpdatedState(onPicked)
    var sourceType by rememberSaveable { mutableStateOf("") }
    val galleryOne=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> callback(listOfNotNull(uri)) }
    val galleryMany=rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris -> callback(uris.distinct().take(20)) }
    val documentOne=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> callback(listOfNotNull(uri)) }
    val documentMany=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> callback(uris) }
    if(sourceType.isNotBlank()) {
        val type=sourceType
        fun close() { sourceType="" }
        MediaSourceDialog(onGallery={
            close()
            val mediaType=when(type) {
                "image"->ActivityResultContracts.PickVisualMedia.ImageOnly
                "video"->ActivityResultContracts.PickVisualMedia.VideoOnly
                else->ActivityResultContracts.PickVisualMedia.ImageAndVideo
            }
            val request=PickVisualMediaRequest(mediaType)
            if(multiple) galleryMany.launch(request) else galleryOne.launch(request)
        },onDocuments={
            close()
            val mime=when(type) { "image"->arrayOf("image/*");"video"->arrayOf("video/*");else->arrayOf("image/*","video/*") }
            if(multiple) documentMany.launch(mime) else documentOne.launch(mime)
        },onDismiss={ close();callback(emptyList()) })
    }
    return { types -> sourceType=when {
        types.all { it.startsWith("image/") }->"image"
        types.all { it.startsWith("video/") }->"video"
        else->"both"
    } }
}
