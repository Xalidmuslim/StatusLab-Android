package com.statuslab.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlin.math.roundToInt

@Composable
internal fun PhotoEditorPanel(input:StudioInput?,options:QualityOptions,enabled:Boolean,onChange:(QualityOptions)->Unit) {
    val context=LocalContext.current
    val plan=remember(input,options) { input?.let { planQuality(it.facts,options) } }
    // Decode once per source. Coalesce slider changes before rendering to
    // avoid repeated disk I/O and allocations while dragging.
    val cachedSource by produceState<Bitmap?>(null,input?.uri) {
        value=null
        val uri=input?.uri ?: return@produceState
        value=withContext(Dispatchers.IO) { thumb(context,uri,false,640) }
    }
    val frame by produceState<Bitmap?>(null,input?.uri,cachedSource,options.photoFill,options.photoBackground,options.photoColor,options.photoX,options.photoY,plan?.dimensions) {
        val src=input ?: return@produceState
        val dims=plan?.dimensions ?: return@produceState
        val source=cachedSource ?: run { value=null;return@produceState }
        delay(100)
        value=withContext(Dispatchers.Default) {
                val ratio=320f/dims.height
                val w=(dims.width*ratio).roundToInt().coerceAtLeast(1)
                val h=320
                val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                // Model the decoded foreground size; previews can be upscaled from a thumbnail only.
                val desired=if(options.photoFill) maxOf(dims.width.toDouble()/src.facts.width,dims.height.toDouble()/src.facts.height)
                    else minOf(dims.width.toDouble()/src.facts.width,dims.height.toDouble()/src.facts.height)
                val decoded=minOf(1.0,desired,4096.0/maxOf(src.facts.width,src.facts.height))
                val scaled=Bitmap.createScaledBitmap(source,(src.facts.width*decoded*ratio).roundToInt().coerceAtLeast(1),
                    (src.facts.height*decoded*ratio).roundToInt().coerceAtLeast(1),true)
                try { drawPhotoCanvas(Canvas(out),scaled,w,h,options);out }
                finally { if(scaled!==source) scaled.recycle() }
        }
    }
    Text("Композиция фото 9:16",style=MaterialTheme.typography.titleMedium)
    frame?.let { Image(it.asImageBitmap(),contentDescription="Предпросмотр композиции",contentScale=ContentScale.Fit,modifier=Modifier.fillMaxWidth().height(220.dp)) }
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        FilterChip(selected=!options.photoFill,onClick={onChange(options.copy(photoFill=false))},label={Text("Вписать")},enabled=enabled)
        FilterChip(selected=options.photoFill,onClick={onChange(options.copy(photoFill=true))},label={Text("Заполнить")},enabled=enabled)
    }
    Text(if(options.photoFill) "Обрезка краёв; маленький оригинал может увеличиваться." else "Без растяжения и увеличения исходника.",style=MaterialTheme.typography.bodySmall)
    Text("Горизонтальное положение")
    Slider(value=options.photoX,onValueChange={onChange(options.copy(photoX=it))},enabled=enabled)
    Text("Вертикальное положение")
    Slider(value=options.photoY,onValueChange={onChange(options.copy(photoY=it))},enabled=enabled)
    TextButton(onClick={onChange(options.copy(photoX=0.5f,photoY=0.5f))},enabled=enabled) { Text("По центру") }
    if(!options.photoFill) {
        Text("Фон")
        PhotoBackground.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                pair.forEach { mode -> FilterChip(selected=options.photoBackground==mode,onClick={onChange(options.copy(photoBackground=mode))},label={Text(mode.label)},enabled=enabled) }
            }
        }
        if(options.photoBackground==PhotoBackground.CUSTOM) {
            var hex by remember(options.photoColor) { mutableStateOf("%06X".format(options.photoColor and 0xffffff)) }
            OutlinedTextField(value=hex,onValueChange={hex=it.filter { c -> c in "0123456789abcdefABCDEF" }.take(6);if(hex.length==6) onChange(options.copy(photoColor=AndroidColor.parseColor("#"+hex)))},label={Text("Цвет RGB · 6 символов")},enabled=enabled,singleLine=true,modifier=Modifier.fillMaxWidth())
        }
    }
}
