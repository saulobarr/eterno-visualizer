package com.eterno.visualizer

import android.content.Context
import android.opengl.GLES30
import android.util.Log
import kotlin.math.max

/**
 * Experimental native Avee scene executor.
 *
 * Unlike the old 'Avee Reference' approximation, each reachable composition
 * is rendered to its own texture in dependency order. Every original Image
 * and supported Circle Bars node is visited in the author's element order.
 *
 * The executor does NOT silently claim to support other effect classes.
 * Unimplemented effects remain intact in the graph and are reported.
 */
internal class AveeGlesCompositionRunner(private val context: Context) {
    private data class Target(val fbo:Int,val texture:Int,val w:Int,val h:Int)
    private var lastKey=""
    private var lastDebugMode=AveeVizDebugMode.NORMAL
    private var plan: AveeRenderPlan?=null
    private var audioRouter: AveeVizAudioRouter?=null
    private var neutralMasks:Set<Int> = emptySet()
    private var reconstructed:AveeVizReconstructionPlan?=null
    private val sourceReconstruction=AveeGlesSourceReconstruction()
    private val assets=AveeGlesImagePass(context)
    private val bars=AveeGlesBarsPass()
    private val effects=AveeGlesEffectPass()
    private val dummy=AveeGlesDummyPass()
    private val blur=AveeGlesBlurPass()
    private val dummyEffects by lazy { AveeDummyEffects.load(context) }
    private val particles=AveeGlesParticlesPass()
    private val textPass=AveeGlesTextPass()
    private val inspector=AveeGlesFrameInspector()
    private var lastProbeId=0
    private val live=mutableMapOf<Int,Target>()
    private val free=mutableListOf<Target>()
    private var w=0
    private var h=0
    private var screenProgram=0
    private var lastError=""
    var coverageReport: Map<String,Int> = emptyMap()
        private set
    val diagnostic: String get()=lastError

    fun resetContext() {
        lastKey="";plan=null;audioRouter=null;neutralMasks=emptySet()
        reconstructed=null
        live.clear();free.clear()
        w=0;h=0;screenProgram=0;lastError=""
        lastDebugMode=AveeVizDebugMode.NORMAL
        assets.resetContext();bars.resetContext();effects.resetContext();dummy.resetContext();blur.resetContext()
        particles.resetContext()
        textPass.resetContext()
        inspector.resetContext()
        lastProbeId=0
    }

    fun release() {
        for(t in live.values+free)destroy(t)
        live.clear();free.clear()
        if(screenProgram>0)GLES30.glDeleteProgram(screenProgram)
        screenProgram=0
        assets.release();bars.release();effects.release();particles.release();dummy.release();blur.release()
        textPass.release()
        inspector.release()
        lastKey="";plan=null;audioRouter=null;neutralMasks=emptySet()
        lastDebugMode=AveeVizDebugMode.NORMAL
    }

    fun render(
        sourcePath:String,editPath:String,frameWidth:Int,frameHeight:Int,
        spectrum:FloatArray,kick:Float,timeSeconds:Float,
        durationSeconds:Float, rootCompositionIndex:Int = 0,
        debugMode:AveeVizDebugMode=AveeVizDebugMode.NORMAL,
        /** Project switch vizAveeBlur, per call: preview and export never share a global. */
        aveeBlur:Boolean=false
    ):Boolean {
        if(sourcePath.isBlank()) return false
        val key="$sourcePath|$editPath|$rootCompositionIndex"
        if(key!=lastKey || lastDebugMode!=debugMode) {
            // Never blend previous-frame motion blur from another imported
            // template, selected composition, or diagnostic mode.
            effects.clearHistory()
            lastDebugMode=debugMode
        }
        if(key!=lastKey) {
            lastKey=key
            val graph=runCatching {
                AveeSceneEditStore.load(context,sourcePath,editPath)
            }.onFailure { Log.e("EternoViz","Falha ao ler árvore importada",it) }.getOrNull()
            reconstructed=graph?.let(AveeVizReconstructionPlanner::create)
            plan=graph?.let {
                audioRouter=AveeVizAudioRouter(it)
                neutralMasks=AveeVizMaskFallbacks.neutralMasks(it)
                if(neutralMasks.isNotEmpty())
                    Log.w("EternoViz","Album-art masks sem imagem; " +
                        "fallback neutro limitado: $neutralMasks")
                val root=rootCompositionIndex.coerceIn(0,it.compositions.lastIndex)
                AveeRenderPlanner.compile(it,root)
            }
            dummyEffects.size // the coverage classifier needs the registry's type list
            AveeGlesBlurPass.enabled=aveeBlur // coverage text only; rendering uses the parameter
            // Compile every Avee shader effect of the scene now, not mid-frame.
            plan?.ordered?.forEach { pass -> pass.elements.forEach { node ->
                if(node.visible && (dummyEffects[node.type]!=null ||
                        !node.propertyValue("shaderFragment").isNullOrBlank()))
                    dummy.warmUp(node,dummyEffects[node.type]) } }
            coverageReport=plan?.let(AveeRenderCoverage::unimplementedByType) ?: emptyMap()
            Log.i("EternoViz","Novo plano importado, faltam passes reais: $coverageReport")
        }
        val pipeline=plan ?: return fail("Projeto .viz sem grafo interpretável")
        // Invalid external references and circular feedback edges are isolated
        // per node; the remaining DAG must still render. Never black out the
        // whole project because a single optional mask/effect is missing.
        if(frameWidth<64 || frameHeight<64) return fail("Tamanho de renderização inválido")
        if(w!=frameWidth || h!=frameHeight) {
            releaseTargets();w=frameWidth;h=frameHeight
        }
        if(screenProgram==0)screenProgram=compileScreen()
        if(screenProgram<=0) return fail("Shader final não compilou no dispositivo")
        val savedFb=IntArray(1)
        val savedVp=IntArray(4)
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING,savedFb,0)
        GLES30.glGetIntegerv(GLES30.GL_VIEWPORT,savedVp,0)
        live.clear()
        val providerFrames=mutableMapOf<Int,FloatArray>()
        val meter=AveeMeter(timeSeconds,durationSeconds,
            audioRouter?.frameRms(spectrum) ?: AveeVizMeasure.rmsFromBands(spectrum,0f,.2f))
        val uses=mutableMapOf<Int,Int>()
        for(pass in pipeline.ordered) {
            for(ref in pass.dependencies.map { it.targetComposition }.distinct())
                uses[ref]=(uses[ref] ?: 0)+1
        }
        val probeId=AveeVizDebugStore.currentRequest()
        val capture=probeId>lastProbeId
        if(capture)lastProbeId=probeId
        val probeStats=if(capture)mutableListOf<AveeVizPassStats>() else null
        var completed=false
        var rendered=0
        var unavailable=0
        val types=mutableMapOf<String,Int>()
        try {
            for(pass in pipeline.ordered) {
                val target=borrow() ?: return fail(
                    if(lastError.isNotBlank()) lastError else
                        "Memória de composição insuficiente para ${w}×${h}")
                live[pass.index]=target
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,target.fbo)
                GLES30.glViewport(0,0,w,h)
                GLES30.glDisable(GLES30.GL_BLEND)
                GLES30.glClearColor(0f,0f,0f,0f)
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
                for(node in pass.elements) {
                    if(!node.visible) continue
                    val allowedSource = { index: Int ->
                        if(pass.dependencies.any {
                            it.consumerElement == node.elementIndex &&
                                it.targetComposition == index
                        }) live[index]?.texture ?: 0
                        else 0 // cyclic/self feedback or malformed reference
                    }
                    val dummyEffect=dummyEffects[node.type]
                    val drawn=if(dummyEffect!=null || !node.propertyValue("shaderFragment").isNullOrBlank())
                        // Avee DummyElement family: original shader, generic runtime.
                        (if(AveeVizDebugRules.bypassFx(debugMode)) false else
                        dummy.draw(node,dummyEffect,allowedSource,w,h,meter) { index ->
                            providerFrames.getOrPut(index) { audioRouter?.resolve(index,spectrum) ?: spectrum }
                        })
                    else when(node.type) {
                        "Image" -> assets.draw(node,sourcePath,allowedSource,w,h,
                            timeSeconds,durationSeconds,kick,spectrum,debugMode,
                            neutralMasks,meter)
                        "Bars" -> {
                            val providerIndex=node.propertyValue("audioProviderIndex")
                                ?.toIntOrNull() ?: 0
                            val sampled=providerFrames.getOrPut(providerIndex) {
                                audioRouter?.resolve(providerIndex,spectrum)
                                    ?:spectrum
                            }
                            bars.setBands(sampled)
                            bars.draw(node,w,h,kick,
                                audioRouter?.providers?.getOrNull(providerIndex)
                                    ?.sampleOutCount ?: 64)
                        }
                        "Particles" -> particles.draw(node,w,h,timeSeconds,kick,meter)
                        "Text" -> textPass.draw(node,w,h,timeSeconds,durationSeconds)
                        "BlurEffect" -> if(AveeVizDebugRules.bypassFx(debugMode) || !aveeBlur)
                            effects.draw(node,allowedSource,w,h,timeSeconds,kick,
                                AveeVizDebugRules.bypassFx(debugMode),meter)
                            else blur.draw(node,allowedSource,w,h,meter)
                        "MirrorEffect","RgbSplitEffect",
                        "MotionBlurEffect","EdgeEffect","FOV",
                        "ColorCorrection","LiquifyEffect","PixelEffect" ->
                            effects.draw(node,allowedSource,
                                w,h,timeSeconds,kick,
                                AveeVizDebugRules.bypassFx(debugMode),meter)
                        // Providers are analysis nodes, not expected to draw.
                        "AudioProvider" -> null
                        else -> false // Source node is preserved, not silently dropped.
                    }
                    if(drawn==true) {
                        rendered++
                        types[node.type]=(types[node.type] ?: 0)+1
                    } else if(drawn==false) unavailable++
                }
                if(capture) inspector.scan(pass.index,target.texture,w,h)?.let {
                    probeStats?.add(it)
                }
                for(ref in pass.dependencies.map { it.targetComposition }.distinct()) {
                    val left=(uses[ref] ?: 0)-1
                    uses[ref]=left
                    if(left==0 && ref != 0)live.remove(ref)?.let { free.add(it) }
                }
            }
            val outputIndex=pipeline.ordered.lastOrNull()?.index
                ?: return fail("Plano de composição vazio")
            val root=live[outputIndex] ?: return fail("Composição selecionada ausente")
            if(debugMode==AveeVizDebugMode.SOURCE_RECONSTRUCTION){
                val sourcePlan=reconstructed
                if(sourcePlan!=null){
                    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,root.fbo)
                    GLES30.glViewport(0,0,w,h)
                    GLES30.glDisable(GLES30.GL_BLEND)
                    GLES30.glClearColor(0f,0f,0f,0f)
                    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
                    rendered+=sourceReconstruction.render(
                        sourcePlan,sourcePath,assets,bars,particles,textPass,
                        audioRouter,w,h,timeSeconds,durationSeconds,
                        spectrum,kick
                    )
                    // Replace only root probe; dependencies still represent
                    // the native graph, root now represents the opt-in rebuild.
                    if(capture){
                        probeStats?.removeAll { it.composition==outputIndex }
                        inspector.scan(outputIndex,root.texture,w,h)?.let{
                            probeStats?.add(it)
                        }
                    }
                }
            }
            if(rendered==0) {
                return fail("Composição ${outputIndex+1}: nenhuma camada visual " +
                    "renderizada. Verifique recursos e shaders no diagnóstico.")
            }
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,savedFb[0])
            GLES30.glViewport(savedVp[0],savedVp[1],savedVp[2],savedVp[3])
            GLES30.glDisable(GLES30.GL_BLEND)
            // glGetError reports the FIRST error since the last check, which may come
            // from an earlier, non-fatal pass. Drain the queue so only the final blit
            // is judged, and never blank a frame that was actually drawn.
            val earlier=drainGlErrors()
            GLES30.glUseProgram(screenProgram)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,root.texture)
            GLES30.glUniform1i(
                GLES30.glGetUniformLocation(screenProgram,"uTexture"),0)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP,0,4)
            val gpuError=GLES30.glGetError()
            if(gpuError!=GLES30.GL_NO_ERROR) {
                return fail("Erro OpenGL 0x${gpuError.toString(16)} na " +
                    "composição ${outputIndex+1}")
            }
            if(earlier!=0) Log.w("EternoViz",
                "Erro OpenGL anterior 0x${earlier.toString(16)} ignorado: o quadro foi desenhado")
            completed=true
            lastError="Composição ${outputIndex+1}: $rendered camadas visuais, " +
                "$unavailable ainda não desenhadas. " +
                if(pipeline.feedbackReferences.isNotEmpty() ||
                    pipeline.unresolvedReferences.isNotEmpty())
                    "Atenção: referências parciais na cena." else ""
            return true
        } finally {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,savedFb[0])
            GLES30.glViewport(savedVp[0],savedVp[1],savedVp[2],savedVp[3])
            live.values.forEach { if(it !in free)free.add(it) }
            live.clear()
            if(capture) {
                val problems=buildList {
                    if(!completed)add("Desenho não finalizado: $lastError")
                    if(inspector.lastFailure.isNotBlank())add(inspector.lastFailure)
                    if(neutralMasks.isNotEmpty())
                        add("Máscaras de capa sem imagem original: C" +
                            neutralMasks.joinToString(", C") { (it+1).toString() } +
                            " (substituídas por branco neutro)")
                    if(pipeline.unresolvedReferences.isNotEmpty())
                        add("Referências inválidas: " +
                            pipeline.unresolvedReferences.take(3).joinToString())
                    if(pipeline.feedbackReferences.isNotEmpty())
                        add("Feedback circular isolado: " +
                            pipeline.feedbackReferences.take(2).joinToString())
                }
                AveeVizDebugStore.publish(AveeVizFrameSnapshot(
                    scenePath=sourcePath,
                    selectedComposition=rootCompositionIndex,
                    mode=debugMode,
                    timeSeconds=timeSeconds,
                    stats=probeStats.orEmpty(),
                    problems=problems
                ))
                Log.i("EternoVizProbe",
                    "Captura da composição ${rootCompositionIndex+1} " +
                    "aos ${timeSeconds}s: ${probeStats?.size ?: 0} passes, " +
                    "${problems.size} avisos")
            }
            if(!completed)Log.w("EternoViz","Composição não finalizada: $lastError")
        }
    }

    private fun borrow():Target? {
        if(free.isNotEmpty())return free.removeAt(free.lastIndex)
        val maxTexture=IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE,maxTexture,0)
        if(w>maxTexture[0] || h>maxTexture[0]) {
            lastError="Composição ${w}×${h} supera a textura GPU " +
                "máxima (${maxTexture[0]})."
            return null
        }
        // Individual allocations are checked against glCheckFramebufferStatus.
        val ids=IntArray(1)
        GLES30.glGenTextures(1,ids,0)
        val texture=ids[0];if(texture<=0)return null
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,texture)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D,0,GLES30.GL_RGBA8,w,h,0,
            GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,null)
        val texError=GLES30.glGetError()
        if(texError!=GLES30.GL_NO_ERROR) {
            lastError="GPU recusou textura ${w}×${h}: " +
                "GL 0x${texError.toString(16)}"
            GLES30.glDeleteTextures(1,intArrayOf(texture),0)
            return null
        }
        GLES30.glGenFramebuffers(1,ids,0)
        val fbo=ids[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,fbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER,GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,texture,0)
        val framebufferStatus=GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        if(framebufferStatus!=GLES30.GL_FRAMEBUFFER_COMPLETE) {
            lastError="Framebuffer incompleto: GL 0x" +
                framebufferStatus.toString(16)
            GLES30.glDeleteFramebuffers(1,intArrayOf(fbo),0)
            GLES30.glDeleteTextures(1,intArrayOf(texture),0)
            return null
        }
        return Target(fbo,texture,w,h)
    }

    private fun releaseTargets() {
        (live.values+free).forEach(::destroy)
        live.clear();free.clear()
    }
    private fun destroy(t:Target) {
        GLES30.glDeleteFramebuffers(1,intArrayOf(t.fbo),0)
        GLES30.glDeleteTextures(1,intArrayOf(t.texture),0)
    }
    /** Clears pending GL errors; returns the first one (0 if none). */
    private fun drainGlErrors():Int {
        var first=0
        repeat(8) {
            val e=GLES30.glGetError()
            if(e==GLES30.GL_NO_ERROR) return first
            if(first==0) first=e
        }
        return first
    }

    private fun fail(message:String):Boolean {
        lastError=message
        Log.w("EternoViz",message)
        return false
    }
    private fun compileScreen():Int {
        fun shader(type:Int,text:String):Int {
            val id=GLES30.glCreateShader(type)
            GLES30.glShaderSource(id,text);GLES30.glCompileShader(id)
            val ok=IntArray(1);GLES30.glGetShaderiv(id,GLES30.GL_COMPILE_STATUS,ok,0)
            if(ok[0]!=0)return id
            Log.e("EternoViz","Composite shader: "+GLES30.glGetShaderInfoLog(id))
            GLES30.glDeleteShader(id);return 0
        }
        val v=shader(GLES30.GL_VERTEX_SHADER,VERT);if(v==0)return -1
        val f=shader(GLES30.GL_FRAGMENT_SHADER,FRAG)
        if(f==0){GLES30.glDeleteShader(v);return -1}
        val p=GLES30.glCreateProgram()
        GLES30.glAttachShader(p,v);GLES30.glAttachShader(p,f)
        GLES30.glLinkProgram(p);GLES30.glDeleteShader(v);GLES30.glDeleteShader(f)
        val ok=IntArray(1);GLES30.glGetProgramiv(p,GLES30.GL_LINK_STATUS,ok,0)
        if(ok[0]!=0)return p
        Log.e("EternoViz","Composite link: "+GLES30.glGetProgramInfoLog(p))
        GLES30.glDeleteProgram(p);return -1
    }
    private companion object {
        const val VERT="""#version 300 es
precision highp float;
out vec2 vUv;
void main() {
vec2 p=vec2((gl_VertexID&1)==0?-1.:1.,gl_VertexID<2?-1.:1.);
vUv=p*.5+.5;gl_Position=vec4(p,0.,1.);
}"""
        const val FRAG="""#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uTexture;
void main(){ frag=texture(uTexture,vUv); }
"""
    }
}
