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
import android.provider.DocumentsContract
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
    /** Last video of a finished queue, for Abrir / Compartilhar. */
    val lastBatchUri=MutableStateFlow<Uri?>(null)
}

internal object EternoBatchCodec {
    fun encodeItems(items:List<BatchItem>):String = org.json.JSONArray().apply {
        items.forEach { put(JSONObject().put("source",it.source).put("music",it.musicName)
            .put("file",it.fileName).put("moment",it.moment)) }
    }.toString()

    fun decodeItems(text:String):List<BatchItem> = runCatching {
        val array=org.json.JSONArray(text)
        (0 until array.length()).map { i -> array.getJSONObject(i).let {
            BatchItem(it.getString("source"),it.optString("music"),it.getString("file"),
                it.optInt("moment",-1)) } }
    }.getOrDefault(emptyList())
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
    // Keeps the CPU running while the screen is off: without it a long 2K export
    // can stall when the phone sleeps, even inside a foreground service.
    private var wakeLock:android.os.PowerManager.WakeLock?=null

    private fun holdWakeLock() {
        if(wakeLock?.isHeld==true) return
        wakeLock=runCatching {
            (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager)
                .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK,"Eterno:export")
                .apply { setReferenceCounted(false); acquire(WAKE_LOCK_MAX_MS) }
        }.onFailure { Log.w("EternoExportService","wake lock indisponível",it) }.getOrNull()
    }

    private fun releaseWakeLock() {
        runCatching { if(wakeLock?.isHeld==true) wakeLock?.release() }
        wakeLock=null
    }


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
            synchronized(pending) { pending.clear() }
            job?.cancel()
            releaseWakeLock()
            EternoExportMonitor.status.value=EternoExportStatus(
                message="Exportação cancelada")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val batch=intent?.action==ACTION_START_BATCH
        if(intent?.action!=ACTION_START && !batch) {
            if(job?.isActive!=true)stopSelf(startId)
            return START_NOT_STICKY
        }
        // E2.1: a single video asked for while another renders waits in the queue.
        if(job?.isActive==true) {
            if(batch || !singleRunning) return START_NOT_STICKY
            val waiting=synchronized(pending) { pending.addLast(intent!!); pending.size }
            val now=EternoExportMonitor.status.value
            EternoExportMonitor.status.value=now.copy(queued=waiting)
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
        holdWakeLock()
        if(batch) {
            job=scope.launch {
                try { runBatch(intent!!) } finally {
                    releaseWakeLock()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf(startId)
                }
            }
            return START_NOT_STICKY
        }
        singleRunning=true
        job=scope.launch {
            var next:Intent?=intent
            var done=0
            try {
                while(next!=null) {
                    runSingle(next,done)
                    done++
                    next=synchronized(pending) { pending.removeFirstOrNull() }
                }
            } finally {
                singleRunning=false
                synchronized(pending) { pending.clear() }
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf() // queued requests have newer start ids
            }
        }
        return START_NOT_STICKY
    }

    private val pending=ArrayDeque<Intent>()
    @Volatile private var singleRunning=false
    private fun waiting()=synchronized(pending) { pending.size }

    /** One video of the queue; errors end this item only, the next one still renders. */
    private suspend fun runSingle(intent:Intent,doneBefore:Int) {
            val monitor=EternoExportMonitor.status
            val prefix=if(doneBefore>0 || waiting()>0) "Vídeo ${doneBefore+1} de ${doneBefore+1+waiting()} · " else ""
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
                    val left=waiting()
                    val last=percent==100 && left==0
                    monitor.value=EternoExportStatus(
                        running=!last,percent=percent,
                        message=prefix+detail,completed=last,queued=left)
                    notificationManager?.notify(NOTIFICATION_ID,
                        notification(percent,prefix+detail))
                }
                update(0,"Preparando análise musical…")
                AlbumArtStore.loadFrom(applicationContext, source)
                val timeline=analyze(source) { p -> update((p*7f).toInt(),"Analisando música…") }
                render(source,destination,settings,options,
                    timeline.withKickEdits(KickEdits.decode(settings.kickEdits),settings.beatGridLock)) { progress ->
                    update(progress,"Renderizando vídeo — "+progress+"%")
                }
                update(100,"Vídeo salvo e validado")
            } catch(cancelled:CancellationException) {
                monitor.value=EternoExportStatus(message="Exportação cancelada")
                throw cancelled
            } catch(error:Exception) {
                Log.e("EternoExportService","Falha durante exportação",error)
                val message=prefix+"Exportação não concluída: "+(error.message ?: "erro desconhecido")
                monitor.value=EternoExportStatus(message=message,queued=waiting())
                notificationManager?.notify(NOTIFICATION_ID,notification(0,message))
            }
    }

    /** Service cannot borrow the Activity's BeatSyncSession: use the cache or decode again. */
    private suspend fun analyze(source:Uri,progress:(Float)->Unit):BeatSyncTimeline {
        val key=BeatSyncCache.fingerprint(applicationContext,source)
        val cached=key?.let { BeatSyncCache.load(applicationContext,it) }
        return cached ?: BeatSyncDecoder.analyze(applicationContext,source) { p -> progress(p) }
            .also { result -> if(key!=null)BeatSyncCache.save(applicationContext,key,result) }
    }

    private suspend fun render(source:Uri,destination:Uri,settings:VisualizerSettings,
                               options:EternoExportOptions,timeline:BeatSyncTimeline,
                               progress:(Int)->Unit) {
        val bridge=BeatSyncBridge()
        bridge.replaceTimeline(timeline)
        EternoExportEngine.export(applicationContext,source,destination,settings,
            bridge,options) { p -> progress(p) }
    }

    /** "Exportar várias músicas": one TikTok drop clip per song, same look, one folder. */
    private suspend fun runBatch(intent:Intent) {
        val monitor=EternoExportMonitor.status
        val items=EternoBatchCodec.decodeItems(intent.getStringExtra("items").orEmpty())
        val folder=Uri.parse(requireNotNull(intent.getStringExtra("folder")))
        val base=VisualizerProjectStore.deserialize(requireNotNull(intent.getStringExtra("settings")))
        val template=EternoExportRequestCodec.decode(requireNotNull(intent.getStringExtra("options")))
        val clipMs=intent.getLongExtra("clipMs",EternoTikTokExport.DEFAULT_CLIP_MS)
        var saved=0
        var lastUri:Uri?=null
        // 1.54.0: several Shorts of one song analyse it once.
        var cachedSource:String?=null
        var cachedTimeline:BeatSyncTimeline?=null
        val momentCount=items.count { it.moment>=0 }
        items.forEachIndexed { index,item ->
            val label=if(item.moment>=0) "Short ${index+1} de ${items.size}" else "Música ${index+1} de ${items.size}"
            fun update(p:Int,detail:String) {
                val overall=EternoBatchExport.overall(index,items.size,p)
                monitor.value=EternoExportStatus(running=true,percent=overall.coerceAtMost(99),
                    message="$label · $detail")
                notificationManager?.notify(NOTIFICATION_ID,notification(overall,"$label · $detail"))
            }
            var destination:Uri?=null
            try {
                val source=Uri.parse(item.source)
                AlbumArtStore.loadFrom(applicationContext, source)
                update(0,"Analisando…")
                val timeline=cachedTimeline.takeIf { cachedSource==item.source }
                    ?: analyze(source) { p -> update((p*7f).toInt(),"Analisando…") }
                cachedSource=item.source; cachedTimeline=timeline
                val durationMs=timeline.durationUs/1000L
                val window=if(item.moment>=0) {
                    // A track too short for this many moments: the extra Shorts are skipped.
                    EternoTikTokExport.findMoments(timeline,durationMs,momentCount,clipMs).getOrNull(item.moment)
                        ?: return@forEachIndexed
                } else EternoTikTokExport.findDrop(timeline,durationMs,clipMs)
                    ?: 0L..minOf(durationMs,clipMs)
                destination=createInFolder(folder,item.fileName+template.codec.extension,
                    "video/"+template.codec.container)
                val options=template.copy(startMs=window.first,endMs=window.last,
                    fileName=item.fileName+template.codec.extension,hideTimecode=true)
                // Moments of the open song keep the project as it is (title, track list).
                render(source,destination,if(item.moment>=0) base else EternoBatchExport.settingsFor(base,item.musicName),
                    options,timeline.withKickEdits(KickEdits.NONE,base.beatGridLock)) { p -> update(p,"Renderizando $p%") }
                saved++
                lastUri=destination
            } catch(cancelled:CancellationException) {
                destination?.let { runCatching { DocumentsContract.deleteDocument(contentResolver,it) } }
                monitor.value=EternoExportStatus(message="Exportação cancelada · "+
                    EternoBatchExport.summary(saved,items.size))
                throw cancelled
            } catch(error:Exception) {
                Log.e("EternoExportService","Falha na música ${index+1}",error)
                destination?.let { runCatching { DocumentsContract.deleteDocument(contentResolver,it) } }
            }
        }
        EternoExportMonitor.lastBatchUri.value=lastUri
        val summary=EternoBatchExport.summary(saved,items.size)
        monitor.value=EternoExportStatus(percent=if(saved>0)100 else 0,message=summary,
            completed=saved>0)
        notificationManager?.notify(NOTIFICATION_ID,notification(100,summary))
    }

    private fun createInFolder(tree:Uri,name:String,mime:String):Uri {
        val parent=DocumentsContract.buildDocumentUriUsingTree(tree,
            DocumentsContract.getTreeDocumentId(tree))
        return requireNotNull(DocumentsContract.createDocument(contentResolver,parent,mime,name)) {
            "Não foi possível criar $name na pasta escolhida"
        }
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
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL="eterno-video-export"
        private const val NOTIFICATION_ID=611
        /** Safety net: a stuck export never keeps the phone awake for more than 2 h. */
        private const val WAKE_LOCK_MAX_MS=2L*60L*60L*1000L
        private const val ACTION_START="com.eterno.visualizer.action.EXPORT"
        private const val ACTION_CANCEL="com.eterno.visualizer.action.CANCEL_EXPORT"
        private const val ACTION_START_BATCH="com.eterno.visualizer.action.EXPORT_BATCH"

        internal fun startIntent(context:Context,source:Uri,destination:Uri,
                        settings:VisualizerSettings,options:EternoExportOptions):Intent =
            Intent(context,EternoExportForegroundService::class.java).apply {
                action=ACTION_START
                putExtra("source",source.toString())
                putExtra("destination",destination.toString())
                putExtra("settings",VisualizerProjectStore.serialize(settings))
                putExtra("options",EternoExportRequestCodec.encode(options))
            }

        internal fun batchIntent(context:Context,items:List<BatchItem>,folder:Uri,
                        settings:VisualizerSettings,options:EternoExportOptions,
                        clipMs:Long=EternoTikTokExport.DEFAULT_CLIP_MS):Intent =
            Intent(context,EternoExportForegroundService::class.java).apply {
                action=ACTION_START_BATCH
                putExtra("items",EternoBatchCodec.encodeItems(items))
                putExtra("folder",folder.toString())
                putExtra("settings",VisualizerProjectStore.serialize(settings))
                putExtra("options",EternoExportRequestCodec.encode(options))
                putExtra("clipMs",clipMs)
            }

        internal fun cancelIntent(context:Context):Intent =
            Intent(context,EternoExportForegroundService::class.java)
                .setAction(ACTION_CANCEL)
    }
}
