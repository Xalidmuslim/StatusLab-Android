package com.statuslab.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import java.io.File

object StudioState {
    var busy by mutableStateOf(false); internal set
    var status by mutableStateOf(""); internal set
    var progress by mutableIntStateOf(-1); internal set
    var outputs by mutableStateOf<List<StudioOutput>>(emptyList()); internal set
    var errors by mutableStateOf<List<String>>(emptyList()); internal set
    internal var request: StudioRequest?=null
    fun start(context: Context, request: StudioRequest) {
        if(busy) return
        if(!ProjectStore(context).markInterrupted(request)) {
            errors=listOf("Не удалось сохранить очередь обработки");status="Ошибка запуска";return
        }
        this.request=request; outputs=emptyList();errors=emptyList();busy=true;status="Подготовка";progress=-1
        val error=guardForegroundStart {
            try { context.startForegroundService(Intent(context,StudioService::class.java).setAction(StudioService.START)) }
            catch(e:Exception) { ProcessingDiagnostics.record(context,"Запуск службы",e);throw e }
        }
        if(error!=null) { this.request=null;busy=false;progress=-1;status="Ошибка запуска";errors=listOf(error);ProjectStore(context).clearInterrupted() }
    }
    fun cancel(context:Context) {
        if(busy) {
            runCatching { context.startService(Intent(context,StudioService::class.java).setAction(StudioService.CANCEL)) }
        }
    }
}

class StudioService: Service() {
    companion object { const val START="com.statuslab.app.START"; const val CANCEL="com.statuslab.app.CANCEL"; private const val CHANNEL="statuslab_processing"; private const val ID=4102 }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var worker: Job?=null
    private var completed=false
    private var lastNotificationAt=0L
    private val manager get()=getSystemService(NotificationManager::class.java)
    override fun onBind(intent:Intent?):IBinder?=null
    private fun notification(title:String, message:String, ongoing:Boolean, progress:Int=-1):Notification {
        val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle(title).setContentText(message)
            .setContentIntent(open).setOngoing(ongoing).setOnlyAlertOnce(true).apply {
                if(ongoing) setProgress(100,progress.coerceAtLeast(0),progress<0) else setAutoCancel(true)
            }.build()
    }
    @SuppressLint("MissingPermission")
    private fun notifyIfAllowed(n:Notification) {
        try {
            if(Build.VERSION.SDK_INT<33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) manager.notify(ID,n)
        } catch(e:Exception) { ProcessingDiagnostics.record(this,"Уведомление",e) }
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action==CANCEL) {
            StudioState.status="Отмена…";worker?.cancel()
            if(worker==null) { StudioState.request=null;StudioState.busy=false;ProjectStore(this).clearInterrupted();stopSelf() }
            return START_NOT_STICKY
        }
        if(worker?.isActive==true) return START_NOT_STICKY
        val request=StudioState.request
        val startupError=guardForegroundStart {
            try {
                manager.createNotificationChannel(NotificationChannel(CHANNEL,"Обработка StatusLab",NotificationManager.IMPORTANCE_LOW))
                val notice=notification("StatusLab","Подготовка файлов",true)
                // Do not call ServiceCompat: its allowed-type mask can drop MEDIA_PROCESSING.
                if(Build.VERSION.SDK_INT>=29) {
                    val type=requireNotNull(foregroundTypeForSdk(Build.VERSION.SDK_INT))
                    check(type!=0) { "Не указан тип службы обработки" }
                    startForeground(ID,notice,type)
                } else startForeground(ID,notice)
            } catch(e:Exception) {
                ProcessingDiagnostics.record(this,"Foreground service",e);throw e
            }
        }
        if(startupError!=null) {
            StudioState.request=null;StudioState.errors=listOf(startupError)
            StudioState.status="Ошибка запуска";StudioState.progress=-1
            ProjectStore(this).clearInterrupted()
            stopSelf(startId);StudioState.busy=false
            return START_NOT_STICKY
        }
        if(request==null || intent?.action!=START) {
            stopSelf(startId);return START_NOT_STICKY
        }
        completed=false
        StudioState.request=null
        worker=scope.launch {
            try {
                withContext(Dispatchers.IO) { cleanExpired(applicationContext) }
                StudioEngine(applicationContext).process(request,{ message,pct ->
                    StudioState.status=message;StudioState.progress=pct
                    val now=android.os.SystemClock.elapsedRealtime()
                    if(now-lastNotificationAt>=750 || pct==100 || pct<0) {
                        lastNotificationAt=now
                        runCatching { notifyIfAllowed(notification("StatusLab",message,true,pct)) }.onFailure { ProcessingDiagnostics.record(this@StudioService,"Создание уведомления",it) }
                    }
                },{ StudioState.outputs=StudioState.outputs+it },{ StudioState.errors=StudioState.errors+it })
                completed=true
                StudioState.status=when {
                    StudioState.errors.isEmpty()->"Готово: ${StudioState.outputs.size} файлов"
                    StudioState.outputs.isEmpty()->"Обработка не завершена"
                    else->"Готово: ${StudioState.outputs.size} файлов · ошибок: ${StudioState.errors.size}"
                }
            } catch(e:CancellationException) { StudioState.status="Обработка отменена";throw e }
              catch(e:OutOfMemoryError) {
                ProcessingDiagnostics.record(this@StudioService,"Недостаточно памяти",e)
                StudioState.errors=StudioState.errors+"Недостаточно памяти. Попробуйте один файл или режим 720p."
                StudioState.status="Ошибка обработки"
            } catch(e:Exception) {
                ProcessingDiagnostics.record(this@StudioService,"Обработка",e)
                StudioState.errors=StudioState.errors+("${e.javaClass.simpleName}: "+(e.localizedMessage ?: "Ошибка обработки"));StudioState.status="Ошибка"
            } finally {
                StudioState.progress=-1
                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                if(completed) runCatching { notifyIfAllowed(notification("StatusLab",StudioState.status,false)) }
                ProjectStore(this@StudioService).clearInterrupted()
                stopSelf()
                StudioState.busy=false
            }
        }
        return START_NOT_STICKY
    }
    override fun onTimeout(startId:Int,fgsType:Int) { worker?.cancel();stopSelf() }
    override fun onDestroy() {
        scope.cancel()
        if(StudioState.busy && StudioState.request==null) { StudioState.busy=false;StudioState.progress=-1;StudioState.status="Обработка остановлена" }
        super.onDestroy()
    }
}
fun cleanExpired(context:Context) {
    val cutoff=System.currentTimeMillis()-7L*24*60*60*1000
    exportDirectories(context).flatMap { it.listFiles()?.toList().orEmpty() }
        .filter { it.isFile && it.lastModified()<cutoff && (isCompletedExportName(it.name) || it.name.startsWith("pending_") || it.name.startsWith("retry_")) }
        .forEach { it.delete() }
    ExportHistory(context).prune(historyFiles(context))
}
fun historyFiles(context:Context):List<File> = exportDirectories(context).flatMap { it.listFiles()?.toList().orEmpty() }
    .filter { it.isFile && it.length()>0 && isCompletedExportName(it.name) }.sortedByDescending { it.lastModified() }
