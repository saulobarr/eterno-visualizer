package com.eterno.visualizer

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.SystemClock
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.eterno.visualizer.ui.theme.EternoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private class AmbientPreview(context:Context, private val sprites:AmbientSpriteSource?=null):View(context) {
    private var config:AmbientConfig?=null
    private var image:Bitmap?=null
    private var painter:AmbientPainter?=null
    private var epoch=SystemClock.elapsedRealtimeNanos()
    var animate=true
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
        p.draw(canvas,if(animate)(SystemClock.elapsedRealtimeNanos()-epoch)/1e9 else 0.0)
        canvas.restore()
        if(animate)postInvalidateDelayed(33)
    }
    override fun onAttachedToWindow(){super.onAttachedToWindow();rebuild();invalidate()}
    override fun onDetachedFromWindow(){painter?.close();painter=null;super.onDetachedFromWindow()}
}

@Composable
internal fun AmbientBetaScreen(onBack:()->Unit) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val prefs=remember { ctx.getSharedPreferences("eterno_ambient_beta_v1",Context.MODE_PRIVATE) }
    var cfg by remember { mutableStateOf(AmbientConfig.fromJson(prefs.getString("draft",null))) }
    var section by remember { mutableStateOf("Texto") }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var message by remember { mutableStateOf("") }
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    var width by remember { mutableIntStateOf(1920) }
    var withAudio by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    var animate by remember { mutableStateOf(true) }
    val player=remember { ExoPlayer.Builder(ctx).build() }
    val sprites=remember { AndroidAmbientSprites(ctx.applicationContext) }
    DisposableEffect(sprites) { onDispose { sprites.clear() } }
    var silentSeconds by remember { mutableIntStateOf(30) }
    val widths=remember { AmbientBetaExport.WIDTHS.filter { runCatching { AmbientBetaExport.supports(it) }.getOrDefault(it<=1920) } }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(cfg.audioUri) {
        player.stop();player.clearMediaItems();playing=false
        if(cfg.audioUri.isNotBlank()) runCatching {
            player.setMediaItem(MediaItem.fromUri(Uri.parse(cfg.audioUri)));player.prepare()
        }.onFailure { message="Não foi possível abrir o áudio." }
    }
    LaunchedEffect(cfg.imageUri) {
        val new=withContext(Dispatchers.IO) { runCatching { ambientReadImage(ctx,cfg.imageUri) }.getOrNull() }
        // View may still hold the previous bitmap until its update; GC owns old images.
        image=new
        if(new==null && cfg.imageUri.isNotBlank()) message="Revincule a imagem do projeto."
    }
    LaunchedEffect(cfg) {
        delay(350);withContext(Dispatchers.IO) { prefs.edit().putString("draft",cfg.json()).apply() }
    }
    val latestCfg by rememberUpdatedState(cfg)
    DisposableEffect(Unit) { onDispose { prefs.edit().putString("draft",latestCfg.json()).apply() } }
    fun retain(uri:Uri) { runCatching { ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
    val choosePhoto=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null){retain(uri);cfg=cfg.copy(imageUri=uri.toString())}
    }
    val chooseAudio=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null){retain(uri);cfg=cfg.copy(audioUri=uri.toString())}
    }
    val choosePng=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null){retain(uri);cfg=AmbientEdit.addImage(cfg,uri.toString())}
    }
    val chooseOutput=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        if(uri!=null && !exporting) {
            val snapshot=cfg;val resolution=width;val sound=withAudio;val silent=silentSeconds
            player.pause();playing=false;exporting=true;progress=0;message="Preparando..."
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
    BackHandler { if(exporting) message="Cancele a exportação antes de sair." else onBack() }
    Column(Modifier.fillMaxSize().background(EternoColors.Background).padding(horizontal=16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=onBack,enabled=!exporting){Text("Voltar")}
            Column(Modifier.weight(1f)) {
                Text("Eterno Beta",fontSize=23.sp,fontWeight=FontWeight.Bold)
                Text("AMBIENT / PLAYLIST LAB",fontSize=11.sp,color=EternoColors.Muted,letterSpacing=1.8.sp)
            }
            TextButton(onClick={animate=!animate}){Text(if(animate)"Pausar" else "Animar")}
        }
        AndroidView(
            factory={AmbientPreview(it,sprites)},
            update={v->v.animate=animate && !exporting;v.setScene(cfg,image);v.invalidate()},
            modifier=Modifier.fillMaxWidth().aspectRatio(16f/9f).clip(RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.height(10.dp))
        if(exporting) {
            LinearProgressIndicator(progress={progress/100f},modifier=Modifier.fillMaxWidth())
            Text(message,modifier=Modifier.padding(vertical=8.dp))
            OutlinedButton(onClick={exportJob?.cancel()},modifier=Modifier.fillMaxWidth()){Text("Cancelar exportação")}
            Text("Mantenha o aplicativo aberto durante esta exportação experimental.",fontSize=12.sp,color=EternoColors.Muted)
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("Coleções",fontWeight=FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    AmbientArt.values().forEach { art ->
                        val preview=remember(art){AmbientConfig.preset(art)}
                        Column(Modifier.width(155.dp).clip(RoundedCornerShape(8.dp)).clickable {
                            // Preserve the user's audio; switching a collection is an explicit reset of visual edits.
                            cfg=preview.copy(audioUri=cfg.audioUri)
                        }) {
                            AndroidView(factory={AmbientPreview(it,sprites).apply{animate=false}},
                                update={it.setScene(preview,null)},
                                modifier=Modifier.fillMaxWidth().aspectRatio(16f/9f))
                            Text(art.label,modifier=Modifier.padding(6.dp),fontSize=12.sp,
                                color=if(cfg.art==art)EternoColors.Accent else EternoColors.Text)
                        }
                    }
                }
                Text("Escolher coleção redefine os ajustes visuais; o áudio permanece.",fontSize=11.sp,color=EternoColors.Muted)
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    (if(cfg.layered) listOf("Texto","Fundo","Elementos","Partículas","Luzes","Áudio","Exportar")
                     else listOf("Texto","Fundo","Partículas","Áudio","Exportar")).forEach {
                        FilterChip(selected=section==it,onClick={section=it},label={Text(it)})
                    }
                }
                when(section) {
                    "Texto" -> {
                        AmbientToggle("Mostrar textos",cfg.showText){cfg=cfg.copy(showText=it)}
                        AmbientField("Título",cfg.title){cfg=cfg.copy(title=it.take(100))}
                        AmbientField("Subtítulo",cfg.subtitle){cfg=cfg.copy(subtitle=it.take(120))}
                        AmbientField("Marca",cfg.brand){cfg=cfg.copy(brand=it.take(50))}
                        AmbientField("Lista de faixas (uma por linha)",cfg.tracks,false){cfg=cfg.copy(tracks=it.take(2500))}
                        AmbientChoices(AmbientLayout.values().toList(),cfg.layout,{it.label}){cfg=cfg.copy(layout=it)}
                        AmbientChoices(AmbientFont.values().toList(),cfg.font,{it.label}){cfg=cfg.copy(font=it)}
                        AmbientField("Cor do texto · HEX",cfg.ink){cfg=cfg.copy(ink=it)}
                        AmbientSlider("Tamanho do título",cfg.titleScale,.5f..1.5f){cfg=cfg.copy(titleScale=it)}
                        AmbientSlider("Tamanho da lista",cfg.trackScale,.5f..1.5f){cfg=cfg.copy(trackScale=it)}
                        AmbientSlider("Posição horizontal",cfg.textX,-.25f.. .25f){cfg=cfg.copy(textX=it)}
                        AmbientSlider("Posição vertical",cfg.textY,-.25f.. .25f){cfg=cfg.copy(textY=it)}
                        AmbientToggle("Numerar faixas automaticamente",cfg.autoNumber){cfg=cfg.copy(autoNumber=it)}
                        AmbientToggle("Moldura decorativa",cfg.frame){cfg=cfg.copy(frame=it)}
                        if(cfg.listTop>=0f && cfg.listBottom>cfg.listTop) {
                            val count=AmbientText.trackLines(cfg.tracks,cfg.autoNumber).size
                            val width=((cfg.textRight.takeIf{it>0f}?:.9f)-(if(cfg.listLeft>=0f)cfg.listLeft else cfg.textLeft.coerceAtLeast(0f)))*1600f
                            val plan=AmbientText.layout(count,cfg.listTop*900f,cfg.listBottom*900f,width,cfg.trackScale)
                            if(plan.hidden>0) Text("${plan.hidden} faixas não cabem com tamanho legível. Diminua o tamanho da lista, encurte os nomes ou divida a playlist em dois vídeos.",
                                fontSize=12.sp,color=EternoColors.Warning)
                            else Text("Lista: ${plan.columns} coluna(s), texto ${plan.size.roundToInt()} px a cada 900 px de altura.",fontSize=11.sp,color=EternoColors.Muted)
                        }
                    }
                    "Fundo" -> {
                        Button(onClick={choosePhoto.launch(arrayOf("image/*"))},modifier=Modifier.fillMaxWidth()){Text("Importar imagem 16:9")}
                        if(cfg.imageUri.isNotBlank())OutlinedButton(onClick={cfg=cfg.copy(imageUri="")},modifier=Modifier.fillMaxWidth()){Text("Remover imagem")}
                        if(!cfg.layered) AmbientToggle("Ilustração do template",cfg.showArt){cfg=cfg.copy(showArt=it)}
                        AmbientField("Cor base · HEX",cfg.bg){cfg=cfg.copy(bg=it)}
                        if(cfg.layered) AmbientField("Cor inferior do degradê · HEX",cfg.bgBottom){cfg=cfg.copy(bgBottom=it.take(16))}
                        AmbientField("Cor de destaque · HEX",cfg.accent){cfg=cfg.copy(accent=it)}
                        AmbientSlider("Zoom da imagem",cfg.zoom,1f..2.5f){cfg=cfg.copy(zoom=it)}
                        AmbientSlider("Enquadramento X",cfg.photoX,-1f..1f){cfg=cfg.copy(photoX=it)}
                        AmbientSlider("Enquadramento Y",cfg.photoY,-1f..1f){cfg=cfg.copy(photoY=it)}
                        AmbientSlider("Escurecimento",cfg.dim,0f.. .8f){cfg=cfg.copy(dim=it)}
                        AmbientSlider("Textura de filme",cfg.grain,0f.. .5f){cfg=cfg.copy(grain=it)}
                    }
                    "Elementos" -> AmbientElementsPanel(cfg,{cfg=it}){choosePng.launch(arrayOf("image/png","image/webp","image/*"))}
                    "Luzes" -> AmbientLightsPanel(cfg){cfg=it}
                    "Partículas" -> if(cfg.layered) {
                        AmbientParticlesPanel(cfg){cfg=it}
                        AmbientSlider("Ciclo do loop (segundos)",cfg.loopSeconds.toFloat(),5f..30f){cfg=cfg.copy(loopSeconds=it.roundToInt())}
                    } else {
                        AmbientChoices(AmbientEffect.values().toList(),cfg.effect,{it.label}){cfg=cfg.copy(effect=it)}
                        AmbientField("Cor das partículas · HEX",cfg.particleColor){cfg=cfg.copy(particleColor=it)}
                        AmbientSlider("Quantidade",cfg.density.toFloat(),0f..240f){cfg=cfg.copy(density=it.roundToInt())}
                        AmbientSlider("Velocidade",cfg.speed,.15f..2f){cfg=cfg.copy(speed=it)}
                        AmbientSlider("Tamanho",cfg.particleSize,.35f..2.5f){cfg=cfg.copy(particleSize=it)}
                        AmbientSlider("Opacidade",cfg.opacity,0f..1f){cfg=cfg.copy(opacity=it)}
                        AmbientSlider("Halo luminoso",cfg.glow,0f..1f){cfg=cfg.copy(glow=it)}
                        AmbientSlider("Ciclo do loop (segundos)",cfg.loopSeconds.toFloat(),5f..30f){cfg=cfg.copy(loopSeconds=it.roundToInt())}
                    }
                    "Áudio" -> {
                        Text("Importe a playlist já mixada, em um único arquivo. A lista visual é independente.")
                        Button(onClick={chooseAudio.launch(arrayOf("audio/*"))},modifier=Modifier.fillMaxWidth()){Text("Importar áudio")}
                        if(cfg.audioUri.isNotBlank()) {
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick={if(player.isPlaying){player.pause();playing=false}else{player.play();playing=true}}){Text(if(playing)"Pausar áudio" else "Ouvir áudio")}
                                OutlinedButton(onClick={cfg=cfg.copy(audioUri="")}){Text("Remover")}
                            }
                        }
                    }
                    "Exportar" -> {
                        Text("MP4 · H.264 · 30 FPS · 16:9",fontWeight=FontWeight.SemiBold)
                        AmbientChoices(widths,width,{when(it){2560->"1440p";1920->"1080p";else->"720p"}}){width=it}
                        if(AmbientBetaExport.WIDTHS.size>widths.size) Text("1440p não aparece porque o encoder deste aparelho não declara esse tamanho.",fontSize=11.sp,color=EternoColors.Muted)
                        AmbientToggle("Incluir áudio completo (até 60 min)",withAudio){withAudio=it}
                        val withSound=withAudio && cfg.audioUri.isNotBlank()
                        if(!withSound) {
                            Text("Duração sem áudio",fontWeight=FontWeight.SemiBold)
                            AmbientChoices(AmbientBetaExport.SILENT_SECONDS.filter{it>=cfg.loopSeconds},silentSeconds,{if(it<60)"${it}s" else "${it/60} min"}){silentSeconds=it}
                        }
                        Text(if(withSound) "Renderiza um loop de ${cfg.loopSeconds}s e reutiliza o vídeo codificado até o final do áudio."
                             else "Renderiza um loop de ${cfg.loopSeconds}s e repete o vídeo codificado até ${if(silentSeconds<60)"${silentSeconds}s" else "${silentSeconds/60} min"}, sem renderizar de novo.")
                        Text("A faixa de áudio é convertida para AAC quando necessário. O arquivo final ainda exige espaço de armazenamento.",fontSize=12.sp,color=EternoColors.Muted)
                        Button(onClick={chooseOutput.launch("Eterno_Ambient.mp4")},modifier=Modifier.fillMaxWidth()){Text("Exportar MP4")}
                    }
                }
                if(message.isNotBlank())Text(message,color=EternoColors.Muted)
                Spacer(Modifier.height(12.dp))
            }
            if(section!="Exportar")Button(onClick={section="Exportar"},modifier=Modifier.fillMaxWidth()){Text("Preparar exportação")}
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
