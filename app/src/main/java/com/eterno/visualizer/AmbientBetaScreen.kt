package com.eterno.visualizer

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.eterno.visualizer.ui.theme.EternoColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Live preview. With music playing, the scene runs on the playlist clock (the same
 * time base as the MP4) and the playing song is highlighted; otherwise it free-runs.
 */
private class AmbientPreview(context:Context, private val sprites:AmbientSpriteSource?=null):View(context) {
    private var config:AmbientConfig?=null
    private var image:Bitmap?=null
    private var painter:AmbientPainter?=null
    private var epoch=SystemClock.elapsedRealtimeNanos()
    var animate=true
    /** Returns (scene time s, active song, entrance 0..1) or null to free-run. */
    var clock:(()->Triple<Double,Int,Float>?)?=null
    /** Spectrum levels for the music bars at the playback position (null = bars off). */
    var levels:(()->FloatArray?)?=null
    fun setScene(c:AmbientConfig,b:Bitmap?) {
        if(config==c && image===b)return
        config=c;image=b;rebuild();invalidate()
    }
    private fun rebuild() {
        painter?.close();painter=null
        val c=config ?: return
        if(width>0 && height>0) {
            // Keep the phone preview at most 720p; export independently renders native resolution.
            val pw=width.coerceAtMost(1280)
            painter=AmbientPainter(c,image,pw,(pw*9/16).coerceAtLeast(1),sprites)
        }
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){super.onSizeChanged(w,h,oldw,oldh);rebuild()}
    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas)
        val p=painter ?: return
        canvas.save();canvas.scale(width.toFloat()/p.width,height.toFloat()/p.height)
        val state=clock?.invoke()
        val lv=levels?.invoke()
        if(state!=null) p.draw(canvas,state.first,state.second,state.third,lv)
        else p.draw(canvas,if(animate)(SystemClock.elapsedRealtimeNanos()-epoch)/1e9 else 0.0,levels=lv)
        canvas.restore()
        if(animate)postInvalidateDelayed(33)
    }
    override fun onAttachedToWindow(){super.onAttachedToWindow();rebuild();invalidate()}
    override fun onDetachedFromWindow(){painter?.close();painter=null;super.onDetachedFromWindow()}
}

/**
 * Preview through the GPU filter (used only when a filter is active). The painter
 * draws into a bitmap on the GL thread; the same AmbientFilterPass as the encoder
 * draws it to the screen, so the preview matches the MP4.
 */
private class AmbientGlPreview(context:Context, private val sprites:AmbientSpriteSource?):android.opengl.GLSurfaceView(context) {
    @Volatile private var config:AmbientConfig?=null
    @Volatile private var image:Bitmap?=null
    @Volatile private var dirty=true
    @Volatile var clock:(()->Triple<Double,Int,Float>?)?=null
    @Volatile var levels:(()->FloatArray?)?=null
    @Volatile var animate=true
    @Volatile private var failed=false
    /** Called on the UI thread when the GPU preview fails (the editor shows a message). */
    var onError:((String)->Unit)?=null
    private val epoch=SystemClock.elapsedRealtimeNanos()
    private val tick=object:Runnable { override fun run() { requestRender(); if(isAttachedToWindow) postDelayed(this,33) } }
    init {
        setEGLContextClientVersion(3)
        setRenderer(object:Renderer {
            private var painter:AmbientPainter?=null
            private var frame:Bitmap?=null
            private val pass=AmbientFilterPass()
            private var vw=1; private var vh=1
            override fun onSurfaceCreated(gl:javax.microedition.khronos.opengles.GL10?,c:javax.microedition.khronos.egl.EGLConfig?) { pass.reset() }
            override fun onSurfaceChanged(gl:javax.microedition.khronos.opengles.GL10?,w:Int,h:Int) { vw=w;vh=h;dirty=true }
            override fun onDrawFrame(gl:javax.microedition.khronos.opengles.GL10?) {
                if(failed) { android.opengl.GLES30.glClearColor(.05f,.04f,.06f,1f); android.opengl.GLES30.glClear(android.opengl.GLES30.GL_COLOR_BUFFER_BIT); return }
                try { drawFrame() } catch(t:Throwable) {
                    // Never take the app down from the GL thread: report and fall back.
                    android.util.Log.e("AmbientGlPreview","preview failed",t)
                    failed=true; post { onError?.invoke(t.message ?: t.javaClass.simpleName) }
                }
            }
            private fun drawFrame() {
                val cfg=config ?: return
                if(dirty) {
                    dirty=false; painter?.close(); frame?.recycle()
                    val pw=vw.coerceIn(2,1280); val ph=(pw*9/16).coerceAtLeast(2)
                    painter=AmbientPainter(cfg,image,pw,ph,sprites); frame=Bitmap.createBitmap(pw,ph,Bitmap.Config.ARGB_8888)
                }
                val p=painter ?: return; val b=frame ?: return
                val st=runCatching { clock?.invoke() }.getOrNull()
                val t=st?.first ?: if(animate)(SystemClock.elapsedRealtimeNanos()-epoch)/1e9 else 0.0
                p.draw(Canvas(b),t,st?.second ?: -1,st?.third ?: 1f,runCatching { levels?.invoke() }.getOrNull())
                val loopFrames=cfg.loopSeconds*AmbientBetaExport.FPS
                val frameIndex=(t*AmbientBetaExport.FPS).toLong()
                pass.render(b,vw,vh,cfg.filter,cfg.filterIntensity,AmbientMotion.phase(t,cfg.loopSeconds).toFloat(),
                    (frameIndex%loopFrames).toInt(),cfg.filterComfort)
            }
        })
        renderMode=RENDERMODE_WHEN_DIRTY
    }
    fun setScene(c:AmbientConfig,b:Bitmap?) { if(config!=c || image!==b) { config=c;image=b;dirty=true;failed=false } }
    override fun onAttachedToWindow(){ super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow(){ removeCallbacks(tick); super.onDetachedFromWindow() }
}

private enum class AmbientTab(val label:String, val advancedOnly:Boolean=false) {
    TEMPLATES("Templates"), SCENE("Cena",true), TEXT("Texto"), EFFECTS("Efeitos"), MUSIC("Música"), EXPORT("Exportar")
}

private fun displayName(ctx:Context,uri:Uri):String = runCatching {
    ctx.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { c ->
        if(c.moveToFirst()) c.getString(0) else null }
}.getOrNull() ?: uri.lastPathSegment ?: "Música"

@Composable
internal fun AmbientBetaScreen(onBack:()->Unit) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val prefs=remember { ctx.getSharedPreferences("eterno_ambient_beta_v1",Context.MODE_PRIVATE) }
    val store=remember { AmbientProjectStore(File(ctx.filesDir,"ambient_projects")) }
    // Projects replace the single draft: the old draft becomes "Eterno 00" once.
    var projects by remember { mutableStateOf(store.apply { migrateDraft(prefs.getString("draft",null),System.currentTimeMillis())
        ?.let { prefs.edit().remove("draft").apply() } }.list()) }
    var project by remember { mutableStateOf<AmbientProject?>(null) }
    var cfg by remember { mutableStateOf(AmbientConfig()) }
    fun openProject(p:AmbientProject){ project=p; cfg=p.config }
    val history=remember { SettingsHistory<AmbientConfig>() }
    var historyTick by remember { mutableIntStateOf(0) }
    fun update(n:AmbientConfig){ if(n!=cfg){ history.record(cfg,SystemClock.uptimeMillis()); cfg=n; historyTick++ } }
    fun checkpoint(n:AmbientConfig){ if(n!=cfg){ history.checkpoint(cfg); cfg=n; historyTick++ } }
    var advanced by remember { mutableStateOf(prefs.getBoolean("advanced",false)) }
    var tab by remember { mutableStateOf(AmbientTab.TEMPLATES) }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var message by remember { mutableStateOf("") }
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    var width by remember { mutableIntStateOf(1920) }
    var withAudio by remember { mutableStateOf(true) }
    var animate by remember { mutableStateOf(true) }
    var positionUs by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var replaceId by remember { mutableStateOf<String?>(null) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorites",emptySet())!!.toSet()) }
    var category by remember { mutableStateOf<AmbientCategory?>(null) }
    val playback=remember { AmbientPlayback(ctx) }
    DisposableEffect(playback) { onDispose { playback.release() } }
    val sprites=remember { AndroidAmbientSprites(ctx.applicationContext) }
    DisposableEffect(sprites) { onDispose { sprites.clear() } }
    var silentSeconds by remember { mutableIntStateOf(30) }
    val widths=remember { AmbientBetaExport.WIDTHS.filter { runCatching { AmbientBetaExport.supports(it) }.getOrDefault(it<=1920) } }
    val segments=remember(cfg.playlist,cfg.markers,cfg.gapMs) { AmbientPlaylistPlan.segments(cfg.playlist,cfg.markers,cfg.gapMs) }
    val latestSegments by rememberUpdatedState(segments)
    LaunchedEffect(cfg.playlist) { playback.setPlaylist(cfg.playlist) }
    // Measure songs whose duration is still unknown (imported files, migrated drafts).
    // Re-measure every song once per file set: saved durations may come from wrong VBR metadata,
    // and the player offsets / bars must match what the export (which always re-measures) will use.
    LaunchedEffect(cfg.playlist.map { it.uri }) {
        val measured=withContext(Dispatchers.IO) { cfg.playlist.associate { it.id to AmbientPlaylistAudio.durationUs(ctx,it.uri) } }
        val next=cfg.playlist.map { t -> measured[t.id]?.takeIf { it>0 && kotlin.math.abs(it-t.sourceDurationUs)>200_000L }?.let { t.copy(sourceDurationUs=it) } ?: t }
        if(next!=cfg.playlist) cfg=cfg.copy(playlist=next)
    }
    LaunchedEffect(cfg.playlist.map { it.uri to it.sourceDurationUs }) {
        val missing=cfg.playlist.filter { it.sourceDurationUs<=0L }
        if(missing.isNotEmpty()) {
            val measured=withContext(Dispatchers.IO) { missing.associate { it.id to AmbientPlaylistAudio.durationUs(ctx,it.uri) } }
            cfg=cfg.copy(playlist=cfg.playlist.map { t -> measured[t.id]?.takeIf { it>0 }?.let { t.copy(sourceDurationUs=it) } ?: t })
        }
    }
    LaunchedEffect(Unit) { var n=0; while(true) { playback.sample()
        if(n++%4==0) { positionUs=playback.globalPositionUs(); playing=playback.playing }; delay(30) } }
    // Music bars: the playlist is analysed once (cached); preview = playback without gaps.
    val spectrum=remember { AmbientSpectrumHolder() }
    var spectrumProgress by remember { mutableIntStateOf(-1) }
    LaunchedEffect(cfg.barsEnabled,cfg.barsSource,cfg.playlist,cfg.gapMs) {
        spectrum.setTimeline(null,emptyList(),0)
        if(!cfg.barsEnabled || cfg.barsSource!=AmbientBarsSource.AUDIO || cfg.playlist.isEmpty() || cfg.playlist.any { it.durationUs<=0 }) { spectrumProgress=-1; return@LaunchedEffect }
        spectrumProgress=0
        // Same timeline (and cache) as the export, gaps included; levelsAt maps the gapless player position.
        val t=withContext(Dispatchers.IO) { runCatching { AmbientPlaylistAudio.spectrum(ctx,cfg.playlist,cfg.gapMs) { p -> spectrumProgress=p } }.getOrNull() }
        spectrum.setTimeline(t,cfg.playlist,cfg.gapMs); spectrumProgress=if(t==null) -2 else -1
    }
    LaunchedEffect(cfg.imageUri) {
        val new=withContext(Dispatchers.IO) { runCatching { ambientReadImage(ctx,cfg.imageUri) }.getOrNull() }
        // View may still hold the previous bitmap until its update; GC owns old images.
        image=new
        if(new==null && cfg.imageUri.isNotBlank()) message="Revincule a imagem do projeto."
    }
    // Autosave: every change is written to the open project (debounced, off the UI thread).
    LaunchedEffect(cfg,project?.id) {
        val p=project ?: return@LaunchedEffect
        delay(600)
        val saved=p.copy(config=cfg,updatedAt=System.currentTimeMillis())
        withContext(Dispatchers.IO) { runCatching { store.save(saved) } }
    }
    val latestCfg by rememberUpdatedState(cfg)
    val latestProject by rememberUpdatedState(project)
    DisposableEffect(Unit) { onDispose { latestProject?.let { runCatching { store.save(it.copy(config=latestCfg,updatedAt=System.currentTimeMillis())) } } } }
    // Full screen while editing: the phone's navigation bar was covering the bottom controls.
    val view=LocalView.current
    DisposableEffect(project!=null) {
        val window=(view.context as? android.app.Activity)?.window
        val controller=window?.let { WindowCompat.getInsetsController(it,view) }
        if(project!=null) {
            controller?.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    fun retain(uri:Uri) { runCatching { ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
    val choosePhoto=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null){retain(uri);update(cfg.copy(imageUri=uri.toString()))}
    }
    val chooseAudio=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if(uris.isNotEmpty()) {
            uris.forEach(::retain)
            update(cfg.copy(playlist=AmbientPlaylistEdit.add(cfg.playlist,uris.map { it.toString() to displayName(ctx,it) })))
            tab=AmbientTab.MUSIC
        }
    }
    val chooseReplacement=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id=replaceId
        if(uri!=null && id!=null){retain(uri);update(cfg.copy(playlist=AmbientPlaylistEdit.replace(cfg.playlist,id,uri.toString(),displayName(ctx,uri),0L)))}
        replaceId=null
    }
    val chooseArtistPhoto=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null){retain(uri);update(AmbientEdit.setArtistPhoto(cfg,uri.toString()))}
    }
    val choosePng=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null){retain(uri);update(AmbientEdit.addImage(cfg,uri.toString()))}
    }
    val chooseOutput=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        if(uri!=null && !exporting) {
            val snapshot=cfg;val resolution=width;val sound=withAudio;val silent=silentSeconds
            playback.pause();exporting=true;progress=0;message="Preparando..."
            exportJob=scope.launch {
                try {
                    AmbientBetaExport.export(ctx.applicationContext,snapshot,uri,resolution,sound,silent) { p,t ->
                        scope.launch { progress=p;message=t }
                    }
                    message="MP4 exportado para o local escolhido."
                } catch(e:CancellationException) { message="Exportação cancelada.";throw e }
                catch(e:Exception) { message="Falha: " + (e.message ?: "erro desconhecido") }
                finally { exporting=false }
            }
        }
    }
    BackHandler { if(exporting) message="Cancele a exportação antes de sair."
        else if(project!=null) { project?.let { runCatching { store.save(it.copy(config=cfg,updatedAt=System.currentTimeMillis())) } }
            projects=store.list(); project=null; playback.pause() }
        else onBack() }
    if(project==null) {
        AmbientProjectLibrary(projects,onBack,
            onOpen={ openProject(it) },
            onNew={ val p=store.create(AmbientConfig.preset(AmbientArt.SANTA),System.currentTimeMillis()); projects=store.list(); openProject(p) },
            onDuplicate={ store.duplicate(it.id,System.currentTimeMillis()); projects=store.list() },
            onRename={ p,name -> store.save(p.copy(name=name.take(60).ifBlank { p.name })); projects=store.list() },
            onDelete={ store.delete(it.id); projects=store.list() })
        return
    }
    Surface(Modifier.fillMaxSize(),color=EternoColors.Background,contentColor=EternoColors.Text) {
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick={ project?.let { runCatching { store.save(it.copy(config=cfg,updatedAt=System.currentTimeMillis())) } }
                projects=store.list(); project=null; playback.pause() },enabled=!exporting){Text("Projetos")}
            Column(Modifier.weight(1f)) {
                Text(project?.name ?: "",fontSize=19.sp,fontWeight=FontWeight.Bold,color=EternoColors.Text,maxLines=1)
                Text("AMBIENT STUDIO · SALVO AUTOMATICAMENTE",fontSize=9.sp,color=EternoColors.Muted,letterSpacing=1.4.sp)
            }
            key(historyTick) {
                TextButton(enabled=history.canUndo && !exporting,onClick={ history.undo(cfg)?.let{cfg=it;historyTick++} }){Text("Desfazer")}
                TextButton(enabled=history.canRedo && !exporting,onClick={ history.redo(cfg)?.let{cfg=it;historyTick++} }){Text("Refazer")}
            }
        }
        val previewClock:()->Triple<Double,Int,Float>? = {
            // Called by the preview renderers (the GL one runs on its own thread): snapshot only.
            if(playback.estimatedPlaying && latestSegments.isNotEmpty()) {
                val t=playback.estimatedPositionUs()
                val i=AmbientPlaylistPlan.activeIndex(latestSegments,t)
                val since=(t-latestSegments[i].startUs)/1e6
                Triple(t/1e6,i,(since/AmbientBetaExport.ENTRANCE_SECONDS).toFloat().coerceIn(0f,1f))
            } else null
        }
        val previewLevels:()->FloatArray? = {
            // Same timeline + frame index as the export (frame = position × 30 fps).
            if(!latestCfg.barsEnabled || latestCfg.barsSource!=AmbientBarsSource.AUDIO) null
            else spectrum.levelsAt(if(latestCfg.playlist.isEmpty()) -1L else playback.estimatedPositionUs())
        }
        val previewModifier=Modifier.fillMaxWidth().aspectRatio(16f/9f).clip(RoundedCornerShape(10.dp))
        if(cfg.filter==AmbientFilter.NONE) AndroidView(
            factory={AmbientPreview(it,sprites)},
            update={v-> v.animate=animate && !exporting;v.setScene(cfg,image);v.clock=previewClock;v.levels=previewLevels;v.invalidate() },
            modifier=previewModifier)
        else AndroidView(
            factory={AmbientGlPreview(it,sprites)},
            update={v-> v.animate=animate && !exporting;v.setScene(cfg,image);v.clock=previewClock;v.levels=previewLevels
                v.onError={ m -> message="Prévia com filtro indisponível neste aparelho ($m). O filtro ainda pode ser desligado na aba Efeitos." } },
            modifier=previewModifier)
        // Transport: the whole playlist on one timeline.
        val totalUs=if(cfg.playlist.size==1) cfg.playlist[0].durationUs else AmbientPlaylistPlan.totalUs(cfg.playlist,0)
        if(cfg.playlist.isNotEmpty() && !exporting) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            FilledTonalButton(onClick={playback.toggle()},contentPadding=PaddingValues(horizontal=14.dp)){Text(if(playing)"Pausar" else "Tocar")}
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                val i=AmbientPlaylistPlan.activeIndex(segments,positionUs)
                Text(segments.getOrNull(i)?.title ?: "",fontSize=12.sp,maxLines=1,color=EternoColors.Text)
                Slider(value=(positionUs.toFloat()/totalUs.coerceAtLeast(1L)).coerceIn(0f,1f),
                    onValueChange={ f -> playback.seekGlobal((f*totalUs).toLong()); positionUs=(f*totalUs).toLong() })
            }
            Text("${AmbientPlaylistPlan.clock(positionUs)} / ${AmbientPlaylistPlan.clock(totalUs)}",fontSize=11.sp,color=EternoColors.Muted)
        }
        if(spectrumProgress>=0 && !exporting) Text("Analisando a música para as barras… $spectrumProgress%",fontSize=11.sp,color=EternoColors.Muted)
        if(spectrumProgress==-2 && !exporting) Text("Não foi possível analisar a música para as barras.",fontSize=11.sp,color=EternoColors.Muted)
        if(exporting) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress={progress/100f},modifier=Modifier.fillMaxWidth())
            Text(message,modifier=Modifier.padding(vertical=8.dp),color=EternoColors.Text)
            OutlinedButton(onClick={exportJob?.cancel()},modifier=Modifier.fillMaxWidth()){Text("Cancelar exportação")}
            Text("Mantenha o aplicativo aberto durante esta exportação experimental.",fontSize=12.sp,color=EternoColors.Muted)
            return@Column
        }
        Row(Modifier.fillMaxWidth().padding(top=4.dp),verticalAlignment=Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                AmbientTab.values().filter { advanced || !it.advancedOnly }.forEach {
                    FilterChip(selected=tab==it,onClick={tab=it},label={Text(it.label)})
                }
            }
            FilterChip(selected=advanced,onClick={ advanced=!advanced; prefs.edit().putBoolean("advanced",advanced).apply()
                if(!advanced && tab.advancedOnly) tab=AmbientTab.TEXT },label={Text(if(advanced)"Avançado" else "Simples")})
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top=8.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            when(tab) {
                AmbientTab.TEMPLATES -> {
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected=category==null,onClick={category=null},label={Text("Todos")})
                        FilterChip(selected=category==AmbientCategory.FAVORITES,onClick={category=AmbientCategory.FAVORITES},label={Text("Favoritos")})
                        AmbientCategory.values().filter { it!=AmbientCategory.FAVORITES && AmbientCatalog.arts(it).isNotEmpty() }.forEach { c ->
                            FilterChip(selected=category==c,onClick={category=c},label={Text(c.label)})
                        }
                    }
                    val arts=AmbientArt.values().filter { a -> when(category) { null -> true
                        AmbientCategory.FAVORITES -> a.name in favorites
                        else -> AmbientCatalog.category(a)==category } }
                    if(arts.isEmpty()) Text("Nenhum template nesta categoria. Toque na estrela de um template para favoritá-lo.",fontSize=12.sp,color=EternoColors.Muted)
                    arts.chunked(2).forEach { pair -> Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        pair.forEach { art ->
                            val preview=remember(art){AmbientConfig.preset(art)}
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(EternoColors.Card).clickable {
                                // Switching template keeps the music and the texts the user typed.
                                checkpoint(AmbientCatalog.switchTo(cfg,art))
                            }) {
                                AndroidView(factory={AmbientPreview(it,sprites).apply{animate=false}},update={it.setScene(preview,null)},
                                    modifier=Modifier.fillMaxWidth().aspectRatio(16f/9f))
                                Row(Modifier.padding(horizontal=8.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(art.label,fontSize=12.sp,maxLines=1,color=if(cfg.art==art)EternoColors.Accent else EternoColors.Text)
                                        if(art in AmbientCatalog.LAB) Text("LAB · em refinamento",fontSize=9.sp,color=EternoColors.Muted,letterSpacing=.8.sp)
                                    }
                                    Text(if(art.name in favorites)"★" else "☆",color=EternoColors.Accent,modifier=Modifier.clickable {
                                        favorites=if(art.name in favorites) favorites-art.name else favorites+art.name
                                        prefs.edit().putStringSet("favorites",favorites).apply()
                                    }.padding(4.dp))
                                }
                            }
                        }
                        if(pair.size==1) Spacer(Modifier.weight(1f))
                    } }
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick={checkpoint(AmbientCatalog.blank(cfg))}){Text("Começar do zero")}
                        OutlinedButton(onClick={checkpoint(AmbientCatalog.switchTo(cfg,cfg.art))}){Text("Restaurar template")}
                    }
                    Text("Trocar ou restaurar o template mantém as músicas e os textos; o template da biblioteca nunca é alterado.",fontSize=11.sp,color=EternoColors.Muted)
                }
                AmbientTab.SCENE -> {
                    AmbientSection("Fundo",initiallyOpen=true) {
                        Button(onClick={choosePhoto.launch(arrayOf("image/*"))},modifier=Modifier.fillMaxWidth()){Text("Importar imagem 16:9")}
                        if(cfg.imageUri.isNotBlank())OutlinedButton(onClick={update(cfg.copy(imageUri=""))},modifier=Modifier.fillMaxWidth()){Text("Remover imagem")}
                        if(!cfg.layered) AmbientToggle("Ilustração do template",cfg.showArt){update(cfg.copy(showArt=it))}
                        AmbientField("Cor base · HEX",cfg.bg){update(cfg.copy(bg=it))}
                        if(cfg.layered) AmbientField("Cor inferior do degradê · HEX",cfg.bgBottom){update(cfg.copy(bgBottom=it.take(16)))}
                        AmbientField("Cor de destaque · HEX",cfg.accent){update(cfg.copy(accent=it))}
                        AmbientSlider("Zoom da imagem",cfg.zoom,1f..2.5f){update(cfg.copy(zoom=it))}
                        AmbientSlider("Enquadramento X",cfg.photoX,-1f..1f){update(cfg.copy(photoX=it))}
                        AmbientSlider("Enquadramento Y",cfg.photoY,-1f..1f){update(cfg.copy(photoY=it))}
                        AmbientSlider("Escurecimento",cfg.dim,0f.. .8f){update(cfg.copy(dim=it))}
                        AmbientSlider("Textura de filme",cfg.grain,0f.. .5f){update(cfg.copy(grain=it))}
                    }
                    if(cfg.layered) AmbientSection("Elementos e camadas",initiallyOpen=true) {
                        AmbientElementsPanel(cfg,{update(it)}){choosePng.launch(arrayOf("image/png","image/webp","image/*"))}
                    }
                }
                AmbientTab.TEXT -> AmbientTextTab(cfg,advanced,{chooseArtistPhoto.launch(arrayOf("image/*"))}){update(it)}
                AmbientTab.EFFECTS -> {
                    AmbientSection("Filtros",initiallyOpen=true) {
                        Text("Analógicos",fontSize=12.sp,color=EternoColors.Muted)
                        AmbientChoices(AmbientFilter.values().filter { it==AmbientFilter.NONE || it.analog },cfg.filter,{it.label}){update(cfg.copy(filter=it))}
                        Text("Cor e cinema",fontSize=12.sp,color=EternoColors.Muted)
                        AmbientChoices(AmbientFilter.values().filter { !it.analog && it!=AmbientFilter.NONE },cfg.filter,{it.label}){update(cfg.copy(filter=it))}
                        if(cfg.filter!=AmbientFilter.NONE) {
                            AmbientSlider("Intensidade do filtro",cfg.filterIntensity,0f..1f){update(cfg.copy(filterIntensity=it))}
                            if(cfg.filter.analog) AmbientToggle("Modo confortável (sem cintilação)",cfg.filterComfort){update(cfg.copy(filterComfort=it))}
                        }
                        Text("O filtro roda na GPU igual na prévia e no MP4.",fontSize=11.sp,color=EternoColors.Muted)
                    }
                    AmbientSection("Barras de música",initiallyOpen=cfg.barsEnabled) {
                        AmbientToggle("Mostrar barras que reagem à música",cfg.barsEnabled){update(cfg.copy(barsEnabled=it))}
                        if(cfg.barsEnabled) {
                            Text("Movimento",fontSize=12.sp,color=EternoColors.Muted)
                            AmbientChoices(AmbientBarsSource.values().toList(),cfg.barsSource,{it.label}){update(cfg.copy(barsSource=it))}
                            if(cfg.barsSource==AmbientBarsSource.AUTO) {
                                Text("Automático: as barras dançam sozinhas, sem depender do áudio, e o loop fecha sem emenda. A exportação continua rápida.",fontSize=11.sp,color=EternoColors.Muted)
                                AmbientSlider("Velocidade",cfg.barsAutoSpeed,.2f..3f){update(cfg.copy(barsAutoSpeed=it))}
                                AmbientSlider("Energia",cfg.barsAutoEnergy,.1f..1f){update(cfg.copy(barsAutoEnergy=it))}
                                AmbientSlider("Batida",cfg.barsAutoBeat,0f..1f){update(cfg.copy(barsAutoBeat=it))}
                                AmbientSlider("Ritmo (BPM)",cfg.barsAutoBpm.toFloat(),40f..200f){update(cfg.copy(barsAutoBpm=it.roundToInt()))}
                                OutlinedButton(onClick={update(cfg.copy(barsAutoSeed=(cfg.barsAutoSeed*7+13)%1000))},modifier=Modifier.fillMaxWidth()){Text("Variar padrão")}
                            }
                            Text("Estilo",fontSize=12.sp,color=EternoColors.Muted)
                            AmbientChoices(AmbientBarsStyle.values().toList(),cfg.barsStyle,{it.label}){update(cfg.copy(barsStyle=it))}
                            AmbientField("Cor das barras · HEX",cfg.barsColor){update(cfg.copy(barsColor=it.take(16)))}
                            AmbientSlider("Quantidade de barras",cfg.barsCount.toFloat(),16f..160f){update(cfg.copy(barsCount=it.roundToInt()))}
                            AmbientSlider("Altura máxima",cfg.barsHeight,.03f.. .4f){update(cfg.copy(barsHeight=it))}
                            if(cfg.barsSource==AmbientBarsSource.AUDIO) AmbientSlider("Sensibilidade",cfg.barsSensitivity,.3f..3f){update(cfg.copy(barsSensitivity=it))}
                            AmbientSlider("Opacidade",cfg.barsOpacity,.1f..1f){update(cfg.copy(barsOpacity=it))}
                            AmbientSlider("Brilho",cfg.barsGlow,0f..1f){update(cfg.copy(barsGlow=it))}
                            AmbientToggle("Reflexo abaixo",cfg.barsReflection){update(cfg.copy(barsReflection=it))}
                            AmbientSlider("Posição vertical (base)",cfg.barsY,.2f..1f){update(cfg.copy(barsY=it))}
                            if(advanced) {
                                AmbientSlider("Início (esquerda)",cfg.barsX0,0f.. .8f){update(cfg.copy(barsX0=it.coerceAtMost(cfg.barsX1-.1f)))}
                                AmbientSlider("Fim (direita)",cfg.barsX1,.2f..1f){update(cfg.copy(barsX1=it.coerceAtLeast(cfg.barsX0+.1f)))}
                            }
                            if(cfg.barsSource==AmbientBarsSource.AUDIO) Text("As barras seguem a música na prévia e no MP4. Com barras ao vivo, a exportação desenha todos os quadros: é mais lenta (pode levar perto do tempo da música).",
                                fontSize=11.sp,color=EternoColors.Muted)
                        }
                    }
                    AmbientSection("Câmera") {
                        AmbientChoices(AmbientCameraMotion.values().toList(),cfg.cameraMotion,{it.label}){update(cfg.copy(cameraMotion=it))}
                        if(cfg.cameraMotion!=AmbientCameraMotion.NONE) AmbientSlider("Intensidade",cfg.cameraAmount,0f..1f){update(cfg.copy(cameraAmount=it))}
                        Text("Movimento lento do cenário; textos e barras ficam parados. Fecha o ciclo do loop sem emenda.",fontSize=11.sp,color=EternoColors.Muted)
                    }
                    if(!advanced) { Text("Partículas, luzes e animação ficam no modo Avançado.",fontSize=12.sp,color=EternoColors.Muted) }
                    else if(cfg.layered) {
                        AmbientSection("Partículas",initiallyOpen=true) { AmbientParticlesPanel(cfg){update(it)} }
                        AmbientSection("Luzes") { AmbientLightsPanel(cfg){update(it)} }
                    } else AmbientSection("Partículas",initiallyOpen=true) {
                        AmbientChoices(AmbientEffect.values().toList(),cfg.effect,{it.label}){update(cfg.copy(effect=it))}
                        AmbientField("Cor das partículas · HEX",cfg.particleColor){update(cfg.copy(particleColor=it))}
                        AmbientSlider("Quantidade",cfg.density.toFloat(),0f..240f){update(cfg.copy(density=it.roundToInt()))}
                        AmbientSlider("Velocidade",cfg.speed,.15f..2f){update(cfg.copy(speed=it))}
                        AmbientSlider("Tamanho",cfg.particleSize,.35f..2.5f){update(cfg.copy(particleSize=it))}
                        AmbientSlider("Opacidade",cfg.opacity,0f..1f){update(cfg.copy(opacity=it))}
                        AmbientSlider("Halo luminoso",cfg.glow,0f..1f){update(cfg.copy(glow=it))}
                    }
                    if(advanced) AmbientSection("Animação") {
                        AmbientToggle("Animar a prévia",animate){animate=it}
                        AmbientSlider("Ciclo do loop (segundos)",cfg.loopSeconds.toFloat(),5f..30f){update(cfg.copy(loopSeconds=it.roundToInt()))}
                        Text("Todos os movimentos fecham o ciclo sem emenda; ciclos maiores dão mais variedade e custam mais na exportação.",fontSize=11.sp,color=EternoColors.Muted)
                    }
                }
                AmbientTab.MUSIC -> AmbientMusicPanel(cfg,{update(it)},playback,positionUs,
                    onAddFiles={chooseAudio.launch(arrayOf("audio/*"))},onReplace={ id -> replaceId=id; chooseReplacement.launch(arrayOf("audio/*")) })
                AmbientTab.EXPORT -> {
                    Text("MP4 · H.264 · 30 FPS · 16:9",fontWeight=FontWeight.SemiBold,color=EternoColors.Text)
                    AmbientChoices(widths,width,{when(it){2560->"1440p";1920->"1080p";else->"720p"}}){width=it}
                    if(AmbientBetaExport.WIDTHS.size>widths.size) Text("1440p não aparece porque o encoder deste aparelho não declara esse tamanho.",fontSize=11.sp,color=EternoColors.Muted)
                    Text("Áudio no vídeo",fontWeight=FontWeight.SemiBold,color=EternoColors.Text)
                    AmbientChoices(listOf(true,false),withAudio,{ if(it) "Com áudio" else "Sem áudio (só imagem)" }){withAudio=it}
                    val withSound=withAudio && cfg.playlist.isNotEmpty()
                    if(withAudio && cfg.playlist.isEmpty()) Text("Nenhuma música na playlist: o vídeo sai sem áudio.",fontSize=12.sp,color=EternoColors.Muted)
                    val followPlaylist=!withSound && cfg.playlist.isNotEmpty() && silentSeconds==AmbientBetaExport.PLAYLIST_LENGTH
                    if(!withSound) {
                        Text("Duração do vídeo",fontWeight=FontWeight.SemiBold,color=EternoColors.Text)
                        val options=(if(cfg.playlist.isNotEmpty()) listOf(AmbientBetaExport.PLAYLIST_LENGTH) else emptyList()) +
                            AmbientBetaExport.SILENT_SECONDS.filter{it>=cfg.loopSeconds}
                        AmbientChoices(options,silentSeconds,{ when {
                            it==AmbientBetaExport.PLAYLIST_LENGTH -> "Igual à playlist (${AmbientPlaylistPlan.clock(AmbientPlaylistPlan.totalUs(cfg.playlist,cfg.gapMs))})"
                            it<60 -> "${it}s"
                            else -> "${it/60} min" } }){silentSeconds=it}
                    }
                    val liveBars=cfg.barsEnabled && cfg.barsSource==AmbientBarsSource.AUDIO
                    val timed=withSound || followPlaylist
                    val dynamic=timed && cfg.highlight!=AmbientHighlight.OFF && segments.isNotEmpty()
                    if(liveBars && !timed) Text("Sem a playlist, as barras ao vivo não aparecem no MP4. Use o movimento Automático nas barras ou a duração \"Igual à playlist\".",fontSize=12.sp,color=EternoColors.Warning)
                    if(timed && AmbientPlaylistPlan.totalUs(cfg.playlist,cfg.gapMs)>AmbientPlaylistPlan.MAX_TOTAL_US) Text("A playlist passa de 280 minutos: o vídeo termina em 4:40:00.",fontSize=12.sp,color=EternoColors.Warning)
                    if(android.os.Build.VERSION.SDK_INT<30) Text("Android 10 ou anterior: vídeos muito longos saem com qualidade um pouco menor para o arquivo não passar de 4 GB.",fontSize=11.sp,color=EternoColors.Muted)
                    Text(when {
                        liveBars && timed -> "Barras ao vivo: analisa a música e desenha cada quadro do vídeo (${AmbientPlaylistPlan.clock(totalUs)}). Mais lento que o modo loop; mantenha o aparelho carregando em vídeos longos."
                        dynamic -> "Destaque da música atual: renderiza 1 s de entrada + 1 loop de ${cfg.loopSeconds}s por música (${segments.size} músicas) e reutiliza o vídeo até o fim de cada faixa."
                        timed -> "Renderiza um loop de ${cfg.loopSeconds}s e reutiliza o vídeo codificado até o fim da playlist (${AmbientPlaylistPlan.clock(totalUs)})."
                        else -> "Renderiza um loop de ${cfg.loopSeconds}s e repete o vídeo codificado até ${if(silentSeconds<60)"${silentSeconds}s" else "${silentSeconds/60} min"}."
                    },color=EternoColors.Text,fontSize=13.sp)
                    Text("Cortes, volumes e fades da aba Música entram no MP4. O arquivo final ainda exige espaço de armazenamento.",fontSize=12.sp,color=EternoColors.Muted)
                    Button(onClick={chooseOutput.launch("Eterno_Ambient.mp4")},modifier=Modifier.fillMaxWidth()){Text("Exportar MP4")}
                }
            }
            if(message.isNotBlank())Text(message,color=EternoColors.Muted)
            Spacer(Modifier.height(12.dp))
        }
    }
    }
}

/** Texto: content, typography presets/fonts, list layout and the playing-song highlight. */
@Composable
private fun AmbientTextTab(cfg:AmbientConfig,advanced:Boolean,onArtistPhoto:()->Unit,update:(AmbientConfig)->Unit) {
    AmbientSection("Conteúdo",initiallyOpen=true) {
        AmbientToggle("Mostrar textos",cfg.showText){update(cfg.copy(showText=it))}
        AmbientToggle("Destacar a música que está tocando (cor e animação)",cfg.highlight!=AmbientHighlight.OFF){ on ->
            update(cfg.copy(highlight=if(on) AmbientHighlight.GOLDEN else AmbientHighlight.OFF)) }
        AmbientField("Título",cfg.title){update(cfg.copy(title=it.take(100)))}
        AmbientField("Subtítulo",cfg.subtitle){update(cfg.copy(subtitle=it.take(120)))}
        AmbientField("Marca",cfg.brand){update(cfg.copy(brand=it.take(50)))}
        if(!cfg.autoTracklist || cfg.playlist.isEmpty())
            AmbientField("Lista de faixas (uma por linha)",cfg.tracks,false){update(cfg.copy(tracks=it.take(2500)))}
    }
    AmbientSongNamesSection(cfg,update)
    AmbientSection("Artista",initiallyOpen=cfg.art==AmbientArt.ARTIST) {
        Text("Nome e foto do artista. Deixe o nome vazio para esconder o bloco.",fontSize=12.sp,color=EternoColors.Muted)
        AmbientField("Nome do artista",cfg.artistName){update(cfg.copy(artistName=it.take(60)))}
        AmbientField("Linha acima do nome (ex.: THE CHRISTMAS ALBUM)",cfg.artistKicker){update(cfg.copy(artistKicker=it.take(60)))}
        if(cfg.layered) {
            Button(onClick=onArtistPhoto,modifier=Modifier.fillMaxWidth()){Text("Escolher foto do artista")}
            val photo=cfg.elements.firstOrNull { it.id==AmbientChristmas.ARTIST_PHOTO }
            if(photo!=null) {
                Text("Fotos com fundo recortado (PNG) ficam mais naturais; fotos comuns usam a borda suave.",fontSize=11.sp,color=EternoColors.Muted)
                fun setPhoto(f:(AmbientElement)->AmbientElement)=update(cfg.copy(elements=cfg.elements.map { if(it.id==photo.id) f(it) else it }))
                AmbientSlider("Tamanho da foto",photo.scale,.3f..1.4f){ v -> setPhoto { it.copy(scale=v) } }
                AmbientSlider("Posição da foto",photo.x,.45f..1f){ v -> setPhoto { it.copy(x=v) } }
                AmbientSlider("Borda suave",photo.fade,0f..1f){ v -> setPhoto { it.copy(fade=v) } }
                AmbientToggle("Espelhar foto",photo.flip){ v -> setPhoto { it.copy(flip=v) } }
            }
        }
        Text("Fonte do nome",fontSize=12.sp,color=EternoColors.Muted)
        AmbientChoices(AmbientTypeface.values().toList(),cfg.artistFont,{it.label}){update(cfg.copy(artistFont=it))}
        AmbientField("Cor do nome · HEX",cfg.artistColor){update(cfg.copy(artistColor=it.take(16)))}
        AmbientField("Contorno do nome · HEX",cfg.artistOutline){update(cfg.copy(artistOutline=it.take(16)))}
        AmbientSlider("Tamanho do nome",cfg.artistScale,.4f..2f){update(cfg.copy(artistScale=it))}
        if(advanced) {
            AmbientSlider("Posição horizontal do nome (borda direita)",cfg.artistX,.3f..1f){update(cfg.copy(artistX=it))}
            AmbientSlider("Posição vertical do nome",cfg.artistY,.15f..1f){update(cfg.copy(artistY=it))}
        }
    }
    AmbientSection("Estilo tipográfico",initiallyOpen=true) {
        Text("Presets (funcionam em qualquer template)",fontSize=12.sp,color=EternoColors.Muted)
        AmbientChoices(AmbientTypePreset.values().toList(),AmbientTypePreset.values().firstOrNull {
            it.title==cfg.titleFont && it.list==cfg.listFont && it.subtitle==cfg.subtitleFont },{it?.label ?: ""}){ p -> p?.let { update(it.applyTo(cfg)) } }
        if(advanced) {
            Text("Fonte do título",fontSize=12.sp,color=EternoColors.Muted)
            AmbientChoices(AmbientTypeface.values().toList(),cfg.titleFont,{it.label}){update(cfg.copy(titleFont=it))}
            Text("Fonte do subtítulo e marca",fontSize=12.sp,color=EternoColors.Muted)
            AmbientChoices(AmbientTypeface.values().toList(),cfg.subtitleFont,{it.label}){update(cfg.copy(subtitleFont=it))}
            Text("Fonte da lista",fontSize=12.sp,color=EternoColors.Muted)
            AmbientChoices(AmbientTypeface.values().toList(),cfg.listFont,{it.label}){update(cfg.copy(listFont=it))}
            AmbientField("Cor do texto · HEX",cfg.ink){update(cfg.copy(ink=it))}
            AmbientField("Cor do título · HEX (vazio = cor do texto)",cfg.titleColor){update(cfg.copy(titleColor=it.take(16)))}
            AmbientField("Cor do contorno do título · HEX",cfg.titleOutlineColor){update(cfg.copy(titleOutlineColor=it.take(16)))}
            AmbientField("Degradê do título (2ª cor · HEX, vazio = sólido)",cfg.titleGradient){update(cfg.copy(titleGradient=it.take(16)))}
            AmbientSlider("Tamanho do título",cfg.titleScale,.5f..1.5f){update(cfg.copy(titleScale=it))}
            AmbientSlider("Espaçamento das letras do título",cfg.titleTracking,-.05f.. .3f){update(cfg.copy(titleTracking=it))}
            AmbientSlider("Espaçamento das letras do subtítulo",cfg.subtitleTracking,0f.. .6f){update(cfg.copy(subtitleTracking=it))}
            AmbientSlider("Brilho suave do título",cfg.titleGlow,0f..1f){update(cfg.copy(titleGlow=it))}
            AmbientSlider("Contorno do título",cfg.titleOutline,0f..1f){update(cfg.copy(titleOutline=it))}
            AmbientSlider("Sombra do título",cfg.titleShadow,0f..1f){update(cfg.copy(titleShadow=it))}
            AmbientChoices(AmbientDivider.values().toList(),cfg.divider,{it.label}){update(cfg.copy(divider=it))}
        }
    }
    AmbientSection("Lista de músicas") {
        AmbientToggle("Numerar automaticamente",cfg.autoNumber){update(cfg.copy(autoNumber=it))}
        AmbientChoices(AmbientNumberStyle.values().toList(),cfg.numberStyle,{it.label}){update(cfg.copy(numberStyle=it))}
        AmbientChoices(AmbientLayout.values().toList(),cfg.layout,{it.label}){update(cfg.copy(layout=it))}
        AmbientSlider("Tamanho da lista",cfg.trackScale,.5f..1.5f){update(cfg.copy(trackScale=it))}
        AmbientSlider("Espaçamento entre linhas",cfg.listSpacing,.8f..1.6f){update(cfg.copy(listSpacing=it))}
        AmbientToggle("Moldura decorativa",cfg.frame){update(cfg.copy(frame=it))}
        if(advanced) {
            AmbientSlider("Posição horizontal",cfg.textX,-.25f.. .25f){update(cfg.copy(textX=it))}
            AmbientSlider("Posição vertical",cfg.textY,-.25f.. .25f){update(cfg.copy(textY=it))}
        }
        if(cfg.listTop>=0f && cfg.listBottom>cfg.listTop) {
            val count=cfg.trackTitles.size
            val width=((cfg.textRight.takeIf{it>0f}?:.9f)-(if(cfg.listLeft>=0f)cfg.listLeft else cfg.textLeft.coerceAtLeast(0f)))*1600f
            val plan=AmbientText.layout(count,cfg.listTop*900f,cfg.listBottom*900f,width,cfg.trackScale)
            if(plan.hidden>0) Text("${plan.hidden} faixas não cabem com tamanho legível. Diminua o tamanho da lista, encurte os nomes ou divida a playlist em dois vídeos.",
                fontSize=12.sp,color=EternoColors.Warning)
            else Text("Lista: ${plan.columns} coluna(s), texto ${plan.size.roundToInt()} px a cada 900 px de altura.",fontSize=11.sp,color=EternoColors.Muted)
        }
    }
    AmbientSection("Destaque da música atual") {
        Text("A música que está tocando ganha destaque na prévia e no MP4.",fontSize=12.sp,color=EternoColors.Muted)
        AmbientChoices(AmbientHighlight.values().toList(),cfg.highlight,{it.label}){update(cfg.copy(highlight=it))}
        if(cfg.highlight!=AmbientHighlight.OFF) {
            AmbientField("Cor da música ativa · HEX",cfg.activeColor){update(cfg.copy(activeColor=it.take(16)))}
            AmbientSlider("Opacidade das outras músicas",cfg.inactiveOpacity,.2f..1f){update(cfg.copy(inactiveOpacity=it))}
            AmbientSlider("Intensidade do brilho",cfg.highlightGlow,0f..1f){update(cfg.copy(highlightGlow=it))}
            AmbientSlider("Velocidade da animação",cfg.highlightSpeed,.2f..3f){update(cfg.copy(highlightSpeed=it))}
        }
    }
}

@Composable
internal fun AmbientField(label:String,value:String,single:Boolean=true,onChange:(String)->Unit) {
    OutlinedTextField(value=value,onValueChange=onChange,label={Text(label)},singleLine=single,
        minLines=if(single)1 else 4,maxLines=if(single)1 else 12,modifier=Modifier.fillMaxWidth())
}
@Composable
internal fun AmbientToggle(label:String,value:Boolean,onChange:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f));Switch(checked=value,onCheckedChange=onChange)
    }
}
@Composable
internal fun AmbientSlider(label:String,value:Float,range:ClosedFloatingPointRange<Float>,onChange:(Float)->Unit) {
    Text(label + " · " + String.format(java.util.Locale.US,"%.2f",value),fontSize=12.sp)
    Slider(value=value,onValueChange=onChange,valueRange=range)
}
@Composable
internal fun <T> AmbientChoices(values:List<T>,current:T,label:(T)->String,onChange:(T)->Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        values.forEach { FilterChip(selected=it==current,onClick={onChange(it)},label={Text(label(it))}) }
    }
}

/** Ambient Studio home: the user's projects (saved automatically). */
@Composable
private fun AmbientProjectLibrary(projects:List<AmbientProject>,onBack:()->Unit,onOpen:(AmbientProject)->Unit,onNew:()->Unit,
                                  onDuplicate:(AmbientProject)->Unit,onRename:(AmbientProject,String)->Unit,onDelete:(AmbientProject)->Unit) {
    var renaming by remember { mutableStateOf<AmbientProject?>(null) }
    var deleting by remember { mutableStateOf<AmbientProject?>(null) }
    Surface(Modifier.fillMaxSize(),color=EternoColors.Background,contentColor=EternoColors.Text) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick=onBack){Text("Voltar")}
                Column(Modifier.weight(1f)) {
                    Text("Ambient Studio",fontSize=22.sp,fontWeight=FontWeight.Bold,color=EternoColors.Text)
                    Text("Playlists longas e cenas animadas · projetos salvos sozinhos",fontSize=12.sp,color=EternoColors.Muted)
                }
            }
            Button(onClick=onNew,modifier=Modifier.fillMaxWidth()){Text("Novo projeto")}
            if(projects.isEmpty()) Text("Nenhum projeto ainda. Toque em Novo projeto para começar.",color=EternoColors.Muted)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                projects.forEach { p ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(EternoColors.Card).clickable { onOpen(p) }.padding(12.dp)) {
                        Text(p.name,fontSize=16.sp,fontWeight=FontWeight.SemiBold,color=EternoColors.Text)
                        Text("${p.config.art.label} · ${p.config.playlist.size} música(s) · editado ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(java.util.Date(p.updatedAt))}",
                            fontSize=12.sp,color=EternoColors.Muted)
                        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick={onOpen(p)}){Text("Abrir")}
                            TextButton(onClick={renaming=p}){Text("Renomear")}
                            TextButton(onClick={onDuplicate(p)}){Text("Duplicar")}
                            TextButton(onClick={deleting=p}){Text("Excluir",color=EternoColors.Error)}
                        }
                    }
                }
            }
        }
    }
    renaming?.let { p ->
        var name by remember(p.id) { mutableStateOf(p.name) }
        AlertDialog(onDismissRequest={renaming=null},title={Text("Renomear projeto")},
            text={OutlinedTextField(value=name,onValueChange={name=it.take(60)},singleLine=true)},
            confirmButton={TextButton(onClick={onRename(p,name);renaming=null}){Text("Salvar")}},
            dismissButton={TextButton(onClick={renaming=null}){Text("Cancelar")}})
    }
    deleting?.let { p ->
        AlertDialog(onDismissRequest={deleting=null},title={Text("Excluir ${p.name}?")},
            text={Text("O projeto será apagado deste aparelho. As músicas e imagens originais não são apagadas.")},
            confirmButton={TextButton(onClick={onDelete(p);deleting=null}){Text("Excluir",color=EternoColors.Error)}},
            dismissButton={TextButton(onClick={deleting=null}){Text("Cancelar")}})
    }
}

/** Spectrum shared with the preview renderers (the GL one reads it on its own thread). */
internal class AmbientSpectrumHolder {
    @Volatile var timeline:AmbientSpectrumTimeline?=null; private set
    /** Gapless start of each song in the player, and the export gap added after each song. */
    @Volatile private var starts=LongArray(0)
    @Volatile private var gapUs=0L
    fun setTimeline(t:AmbientSpectrumTimeline?,tracks:List<AmbientTrack>,gapMs:Int) {
        var acc=0L; starts=LongArray(tracks.size) { i -> acc.also { acc+=tracks[i].durationUs } }
        gapUs=gapMs*1000L; timeline=t
    }
    private var buffer=FloatArray(48)
    private val zeros=FloatArray(48)
    /** Levels at playback position [us]; flat bars while the analysis runs or without music. */
    fun levelsAt(us:Long):FloatArray {
        val t=timeline ?: return zeros
        if(us<0) return zeros
        if(buffer.size!=t.bands) buffer=FloatArray(t.bands)
        val s=starts; var idx=0
        while(idx+1<s.size && s[idx+1]<=us) idx++
        t.levels((us+idx*gapUs)*AmbientBetaExport.FPS/1_000_000L,buffer)
        return buffer
    }
}
