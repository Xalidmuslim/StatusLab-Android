package com.statuslab.app

import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.*
import kotlin.math.abs

@Composable
internal fun SyncedVideoCompare(before:Uri,after:Uri,offsetMs:Long) {
    var open by remember(before,after,offsetMs) { mutableStateOf(false) }
    OutlinedButton(onClick={open=!open},modifier=Modifier.fillMaxWidth()) { Text(if(open) "Закрыть сравнение видео" else "Синхронное видео до / после") }
    if(!open) return
    DualVideoPanel(before,after,offsetMs.coerceAtLeast(0))
}

@Composable
private fun DualVideoPanel(before:Uri,after:Uri,offsetMs:Long) {
    val context=LocalContext.current
    val original=remember(before,after,offsetMs) { VideoView(context) }
    val result=remember(before,after,offsetMs) { VideoView(context) }
    var a by remember(original) { mutableStateOf<MediaPlayer?>(null) }
    var b by remember(result) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(original,result) { mutableStateOf(false) }
    var range by remember(original,result) { mutableStateOf(0L) }
    var position by remember(original,result) { mutableFloatStateOf(0f) }
    var error by remember(original,result) { mutableStateOf("") }
    fun pause() {
        playing=false
        runCatching { original.pause() }
        runCatching { result.pause() }
    }
    fun seek(ms:Long) {
        val p=ms.coerceIn(0,range)
        position=p.toFloat()
        runCatching { a?.seekTo(offsetMs+p,MediaPlayer.SEEK_CLOSEST);b?.seekTo(p,MediaPlayer.SEEK_CLOSEST) }
            .onFailure { pause();error="Не удалось перемотать видео" }
    }
    DisposableEffect(original,result) {
        var active=true
        fun update() {
            if(!active) return
            val left=a ?: return
            val right=b ?: return
            range=comparisonRangeMs(left.duration.toLong(),right.duration.toLong(),offsetMs)
            if(range>0) seek(0) else error="Нет общего интервала для сравнения"
        }
        original.setOnPreparedListener { player -> if(active) {
            a=player;player.setVolume(0f,0f);update()
        } }
        result.setOnPreparedListener { player -> if(active) { b=player;update() } }
        val onError=MediaPlayer.OnErrorListener { _,_,_ -> if(active) { pause();error="Два декодера недоступны на этом устройстве. Используйте обычный предпросмотр." };true }
        original.setOnErrorListener(onError);result.setOnErrorListener(onError)
        original.setOnCompletionListener { if(active) pause() }
        result.setOnCompletionListener { if(active) { pause();position=range.toFloat() } }
        val owner=context as? LifecycleOwner
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_STOP) pause() }
        owner?.lifecycle?.addObserver(observer)
        original.setVideoURI(before);result.setVideoURI(after)
        onDispose {
            active=false;owner?.lifecycle?.removeObserver(observer)
            original.setOnPreparedListener(null);result.setOnPreparedListener(null)
            original.setOnCompletionListener(null);result.setOnCompletionListener(null)
            original.setOnErrorListener(null);result.setOnErrorListener(null)
            runCatching { original.stopPlayback() };runCatching { result.stopPlayback() }
        }
    }
    LaunchedEffect(playing,range) {
        if(playing) {
            var lastCorrection=0L
            while(isActive && playing) {
                delay(250)
                val p=runCatching { b?.currentPosition?.toLong() }.getOrNull() ?: break
                val q=runCatching { a?.currentPosition?.toLong() }.getOrNull() ?: break
                position=p.coerceIn(0,range).toFloat()
                if(p>=range) { pause();break }
                val now=android.os.SystemClock.elapsedRealtime()
                if(abs(q-(offsetMs+p))>300 && now-lastCorrection>900) {
                    lastCorrection=now
                    runCatching { a?.seekTo(offsetMs+p,MediaPlayer.SEEK_CLOSEST) }
                        .onFailure { pause();error="Ошибка синхронизации" }
                }
            }
        }
    }
    Text("Оригинал",style=MaterialTheme.typography.titleMedium)
    AndroidView(factory={original},modifier=Modifier.fillMaxWidth().height(170.dp))
    Text("Результат",style=MaterialTheme.typography.titleMedium)
    AndroidView(factory={result},modifier=Modifier.fillMaxWidth().height(170.dp))
    if(error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
    Slider(value=position.coerceIn(0f,range.coerceAtLeast(1).toFloat()),onValueChange={pause();position=it},
        onValueChangeFinished={seek(position.toLong())},valueRange=0f..range.coerceAtLeast(1).toFloat(),
        enabled=range>0 && error.isEmpty())
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Button(enabled=range>0 && a!=null && b!=null && error.isEmpty(),onClick={
            if(playing) pause() else {
                if(position>=range) seek(0)
                runCatching { original.start();result.start();playing=true }.onFailure { pause();error="Не удалось запустить оба видео" }
            }
        }) { Text(if(playing) "Пауза" else "Воспроизвести оба") }
        TextButton(enabled=range>0,onClick={pause();seek(0)}) { Text("С начала") }
    }
    Text("%.1f / %.1f сек. · звук только результата".format(position/1000f,range/1000f),style=MaterialTheme.typography.bodySmall)
    Text("Общее управление временем с периодической коррекцией. Точное совпадение кадров не гарантируется; нагрузка выше из-за двух декодеров.",style=MaterialTheme.typography.bodySmall)
}
