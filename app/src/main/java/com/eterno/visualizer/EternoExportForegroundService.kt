package com.eterno.visualizer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/**
 * State shared within the app process. Notifications remain authoritative if
 * the activity is closed while the foreground service continues exporting.
 */
internal object EternoExportMonitor {
    val status=MutableStateFlow(EternoExportStatus())
}

/** JSON request is small, versioned and carries only user-granted SAF URI strings. */
internal object EternoExportRequestCodec {
    fun encode(value:EternoExportOptions):String = JSONObject().apply {
        put("v",1);put("size",value.size.name);put("fps",value.fps)
        put("bitrate",value.bitrateMbps);put("audio",value.exportAudio)
        put("audioKbps",value.audioBitrateKbps)
        put("startMs",value.startMs);put("endMs",value.endMs)
        put("filename",value.fileName)
        put("codec",value.codec.name)
        value.customWidth?.let { put("width",it) }
        value.customHeight?.let { put("height",it) }
        value.rateMode?.let { put("rateMode",it.name) }
        put("gop",value.gopSeconds)
        value.encoderName?.let { put("encoder",it) }
    }.toString()

    fun decode(text:String):EternoExportOptions {
        val json=JSONObject(text)
        require(json.optInt("v")==1) { "Formato de exportação desconhecido" }
        val size=ExportSize.valueOf(json.getString("size"))
        val codec=ExportCodec.valueOf(json.getString("codec"))
        return EternoExportOptions(
            size=size,fps=json.getInt("fps"),
            bitrateMbps=json.getInt("bitrate"),
            exportAudio=json.getBoolean("audio"),
            audioBitrateKbps=json.getInt("audioKbps"),
            startMs=json.getLong("startMs"),
            endMs=json.getLong("endMs"),
            fileName=json.optString("filename","Eterno_Studio.mp4").take(120),
            codec=codec,
            customWidth=if(json.has("width"))json.getInt("width") else null,
            customHeight=if(json.has("height"))json.getInt("height") else null,
            rateMode=json.optString("rateMode","").takeIf { it.isNotBlank() }
                ?.let { ExportRateMode.valueOf(it) },
            gopSeconds=json.optInt("gop",1),
            encoderName=json.optString("encoder","").takeIf { it.isNotBlank() }?.take(80)
        )
    }
}

/** Media-processing foreground service: persists through Activity screen changes. */
class EternoExportForegroundService:Service() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private var job:Job?=null
    private var notificationManager:NotificationManager?=null

    override fun onBind(intent:Intent?):IBinder?=null

    override fun onCreate() {
        super.onCreate()
        val nm=getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager=nm
        if(Build.VERSION.SDK_INT>=26) {
            nm.createNotificationChannel(NotificationChannel(
                CHANNEL,"Exportação de vídeo",NotificationManager.IMPORTANCE_LOW))
        }
    }

    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action==ACTION_CANCEL) {
            job?.cancel()
            EternoExportMonitor.status.value=EternoExportStatus(
                message="Exportação cancelada")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if(intent?.action!=ACTION_START || job?.isActive==true) {
            if(job?.isActive!=true)stopSelf(startId)
            return START_NOT_STICKY
        }
        // mediaProcessing only exists on Android 15 (API 35). On Android 14 an
        // unknown type makes startForeground() throw and the export never starts,
        // so API 29-34 uses dataSync, which every Android 10+ device understands.
        val started=runCatching {
            val note=notification(0,"Preparando exportação…")
            when {
                Build.VERSION.SDK_INT>=35 -> startForeground(NOTIFICATION_ID,note,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
                Build.VERSION.SDK_INT>=29 -> startForeground(NOTIFICATION_ID,note,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                else -> startForeground(NOTIFICATION_ID,note)
            }
        }
        started.exceptionOrNull()?.let { error ->
            Log.e("EternoExportService","startForeground falhou",error)
            EternoExportMonitor.status.value=EternoExportStatus(message=
                "Exportação não iniciou: o Android recusou o serviço em primeiro plano (" +
                (error.message ?: error.javaClass.simpleName)+")")
            stopSelf(startId)
            return START_NOT_STICKY
        }
        job=scope.launch {
            val monitor=EternoExportMonitor.status
            try {
                val source=requireNotNull(intent.getStringExtra("source")) {
                    "A música de origem não foi informada"
                }.let(Uri::parse)
                val destination=requireNotNull(intent.getStringExtra("destination")) {
                    "Destino da exportação não foi informado"
                }.let(Uri::parse)
                require(source.scheme=="content" && destination.scheme=="content") {
                    "Selecione arquivos autorizados pelo Android"
                }
                val settings=VisualizerProjectStore.deserialize(
                    requireNotNull(intent.getStringExtra("settings")))
                val options=EternoExportRequestCodec.decode(
                    requireNotNull(intent.getStringExtra("options")))
                fun update(progress:Int,detail:String) {
                    val percent=progress.coerceIn(0,100)
                    monitor.value=EternoExportStatus(
                        running=percent<100,percent=percent,
                        message=detail,completed=percent==100)
                    notificationManager?.notify(NOTIFICATION_ID,
                        notification(percent,detail))
                }
                update(0,"Preparando análise musical…")
                // Service cannot borrow the Activity's BeatSyncSession or player.
                // Rehydrate validated PCM analysis or decode again in the worker.
                val key=BeatSyncCache.fingerprint(applicationContext,source)
                val cached=key?.let { BeatSyncCache.load(applicationContext,it) }
                val timeline=cached ?: BeatSyncDecoder.analyze(applicationContext,source) {
                    progress -> update((progress*7f).toInt(),"Analisando música…")
                }.also { result ->
                    if(key!=null)BeatSyncCache.save(applicationContext,key,result)
                }
                val bridge=BeatSyncBridge()
                bridge.replaceTimeline(timeline)
                EternoExportEngine.export(applicationContext,source,destination,settings,
                    bridge,options) { progress ->
                    update(progress,"Renderizando vídeo — "+progress+"%")
                }
                update(100,"Vídeo salvo e validado")
            } catch(cancelled:CancellationException) {
                monitor.value=EternoExportStatus(message="Exportação cancelada")
            } catch(error:Exception) {
                Log.e("EternoExportService","Falha durante exportação",error)
                val message="Exportação não concluída: "+(error.message ?: "erro desconhecido")
                monitor.value=EternoExportStatus(message=message)
                notificationManager?.notify(NOTIFICATION_ID,notification(0,message))
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun notification(percent:Int,title:String):Notification {
        val cancelIntent=PendingIntent.getService(this,1,
            cancelIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this,CHANNEL)
            .setSmallIcon(R.drawable.ic_eterno_notification)
            .setContentTitle("Eterno Studio")
            .setContentText(title)
            .setOnlyAlertOnce(true)
            .setOngoing(percent<100)
            .setProgress(100,percent,false)
            .addAction(Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel,"Cancelar",cancelIntent).build())
            .build()
    }

    override fun onTimeout(startId:Int,fgsType:Int) {
        if(Build.VERSION.SDK_INT>=35) {
            job?.cancel()
            EternoExportMonitor.status.value=EternoExportStatus(
                message="O Android encerrou o tempo de exportação")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL="eterno-video-export"
        private const val NOTIFICATION_ID=611
        private const val ACTION_START="com.eterno.visualizer.action.EXPORT"
        private const val ACTION_CANCEL="com.eterno.visualizer.action.CANCEL_EXPORT"

        internal fun startIntent(context:Context,source:Uri,destination:Uri,
                        settings:VisualizerSettings,options:EternoExportOptions):Intent =
            Intent(context,EternoExportForegroundService::class.java).apply {
                action=ACTION_START
                putExtra("source",source.toString())
                putExtra("destination",destination.toString())
                putExtra("settings",VisualizerProjectStore.serialize(settings))
                putExtra("options",EternoExportRequestCodec.encode(options))
            }

        internal fun cancelIntent(context:Context):Intent =
            Intent(context,EternoExportForegroundService::class.java)
                .setAction(ACTION_CANCEL)
    }
}
