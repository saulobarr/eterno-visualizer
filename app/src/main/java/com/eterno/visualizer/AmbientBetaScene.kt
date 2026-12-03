package com.eterno.visualizer

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Build
import org.json.JSONObject
import kotlin.math.*
import kotlin.random.Random

internal enum class AmbientEffect(val label: String) {
    SNOW("Neve"), GOLD("Poeira dourada"), RAIN("Chuva"), EMBERS("Brasas"),
    STARS("Estrelas"), PETALS("Pétalas"), NONE("Sem partículas")
}
internal enum class AmbientArt(val label: String) {
    POSTCARD("Christmas Postcard"), CITY("Midnight Avenue"), DECO("Velvet Jazz"),
    ALPINE("Winter Reverie"), MOON("After Hours"),
    SANTA("Santa's Christmas Collection"), FIREPLACE("By the Fireplace"), VILLAGE("Christmas Village"),
    VHS_MEMORIES("Christmas VHS"), CRT_TV("Old Christmas TV"), SUPER8("Super 8 Home Movie"),
    VINTAGE_50S("Vintage Christmas 1950s"), GOLDEN("Golden Christmas"),
    ARTIST("Artist Christmas Album")
}
internal enum class AmbientLayout(val label: String) {
    EDITORIAL("Editorial"), CENTER("Central"), SPLIT("Duas colunas")
}
internal enum class AmbientFont(val label: String) {
    SERIF("Clássica"), SANS("Moderna"), CONDENSED("Condensada"), SCRIPT("Caligrafia")
}

internal data class AmbientConfig(
    val art: AmbientArt = AmbientArt.POSTCARD,
    val effect: AmbientEffect = AmbientEffect.SNOW,
    val layout: AmbientLayout = AmbientLayout.EDITORIAL,
    val font: AmbientFont = AmbientFont.SERIF,
    val title: String = "Christmas Classics",
    val subtitle: String = "A SEASON OF WARMTH",
    val tracks: String = "01  Winter Lights\n02  Home for the Holidays\n03  December Memories",
    val brand: String = "SKYLOOM",
    val bg: String = "#9C211C",
    val accent: String = "#EBC68A",
    val ink: String = "#FFF0CF",
    val particleColor: String = "#FFF6E5",
    val density: Int = 95,
    val speed: Float = 0.8f,
    val particleSize: Float = 1f,
    val opacity: Float = 0.75f,
    val glow: Float = 0.35f,
    val dim: Float = 0.2f,
    val zoom: Float = 1f,
    val photoX: Float = 0f,
    val photoY: Float = 0f,
    val textX: Float = 0f,
    val textY: Float = 0f,
    val titleScale: Float = 1f,
    val trackScale: Float = 1f,
    val grain: Float = 0.14f,
    val showText: Boolean = true,
    val showArt: Boolean = true,
    val loopSeconds: Int = 15,
    val imageUri: String = "",
    val audioUri: String = "",
    // Format v2: layered compositions (Christmas collections). Empty = classic painter.
    val elements: List<AmbientElement> = emptyList(),
    val lights: List<AmbientLights> = emptyList(),
    val particleLayers: List<AmbientParticleLayer> = emptyList(),
    /** Second background colour (vertical gradient); blank = darker shade of [bg]. */
    val bgBottom: String = "",
    /** Text column as fractions of the width; negative = layout default. */
    val textLeft: Float = -1f,
    val textRight: Float = -1f,
    /** Prefixes "01", "02"… to track lines that are not numbered yet. */
    val autoNumber: Boolean = false,
    /** Track list band (fractions); negative = classic layout. Columns are chosen to stay legible. */
    val listLeft: Float = -1f,
    val listTop: Float = -1f,
    val listBottom: Float = -1f,
    /** Thin double border in the accent colour (vintage card frame). */
    val frame: Boolean = false,
    // ---- Playlist (format v3). A single pre-mixed file is a one-track playlist with markers.
    val playlist: List<AmbientTrack> = emptyList(),
    val markers: List<AmbientMarker> = emptyList(),
    val gapMs: Int = 0,
    /** The on-screen track list follows the playlist titles (instead of the free text). */
    val autoTracklist: Boolean = true,
    // ---- Dynamic tracklist: the song that is playing is highlighted, in preview and MP4.
    val highlight: AmbientHighlight = AmbientHighlight.OFF,
    val activeColor: String = "#F2CC7A",
    val inactiveOpacity: Float = .78f,
    val highlightGlow: Float = .5f,
    val highlightSpeed: Float = 1f,
    // ---- Typography (independent of the template; see AmbientTypePreset).
    val titleFont: AmbientTypeface = AmbientTypeface.SYSTEM_SERIF,
    val subtitleFont: AmbientTypeface = AmbientTypeface.SYSTEM_SANS,
    val listFont: AmbientTypeface = AmbientTypeface.SYSTEM_SANS,
    val titleTracking: Float = 0f,
    val subtitleTracking: Float = 0f,
    /** Second title colour for a vertical gradient; blank = solid. */
    val titleGradient: String = "",
    val titleGlow: Float = 0f,
    val titleOutline: Float = 0f,
    val titleShadow: Float = .5f,
    val numberStyle: AmbientNumberStyle = AmbientNumberStyle.ZERO_PAD,
    val divider: AmbientDivider = AmbientDivider.LINE,
    val listSpacing: Float = 1f,
    // ---- Whole-frame look applied on the GPU (preview and export).
    val filter: AmbientFilter = AmbientFilter.NONE,
    val filterIntensity: Float = .8f,
    /** Comfortable viewing: removes flicker/exposure pulsing from analog filters. */
    val filterComfort: Boolean = true,
    /** Camcorder / film date stamp in a corner (one or two lines); blank = none. */
    val stamp: String = "",
    // ---- Music bars that react to the playlist (offline spectrum; preview = MP4).
    val barsEnabled: Boolean = false,
    val barsStyle: AmbientBarsStyle = AmbientBarsStyle.ROUND,
    val barsCount: Int = 64,
    val barsX0: Float = .04f,
    val barsX1: Float = .96f,
    /** Baseline (fraction of height) and maximum bar height (fraction). */
    val barsY: Float = .97f,
    val barsHeight: Float = .12f,
    val barsColor: String = "#FFF3DE",
    val barsOpacity: Float = .75f,
    val barsGlow: Float = .3f,
    val barsReflection: Boolean = false,
    val barsSensitivity: Float = 1f,
    /** Music (live, from the audio) or automatic (seamless pattern, no audio needed). */
    val barsSource: AmbientBarsSource = AmbientBarsSource.AUDIO,
    val barsAutoSpeed: Float = 1f,
    val barsAutoEnergy: Float = .7f,
    val barsAutoBeat: Float = .5f,
    val barsAutoBpm: Int = 96,
    val barsAutoSeed: Int = 7,
    // ---- Artist block (name + kicker) and title colours, for artist playlists.
    val artistName: String = "",
    val artistKicker: String = "",
    val artistFont: AmbientTypeface = AmbientTypeface.ABRIL,
    val artistColor: String = "#FFFFFF",
    val artistOutline: String = "#9E1B16",
    val artistX: Float = .78f,
    val artistY: Float = .93f,
    val artistScale: Float = 1f,
    /** Title fill / outline colours; blank = text colour / derived from background. */
    val titleColor: String = "",
    val titleOutlineColor: String = "",
    // ---- Slow camera move over the scene (never over the text).
    val cameraMotion: AmbientCameraMotion = AmbientCameraMotion.NONE,
    val cameraAmount: Float = .5f
) {
    /** Lines shown in the video's track list. */
    val trackTitles: List<String> get() {
        val seg = AmbientPlaylistPlan.segments(playlist, markers, gapMs)
        val raw = if (autoTracklist && seg.isNotEmpty()) seg.joinToString("\n") { it.title } else tracks
        return AmbientText.trackLines(raw, autoNumber, numberStyle)
    }
    val layered: Boolean get() = elements.isNotEmpty() || particleLayers.isNotEmpty()

    fun json(): String = JSONObject().apply {
        put("v",3); put("art",art.name); put("effect",effect.name); put("layout",layout.name)
        put("font",font.name); put("title",title); put("subtitle",subtitle); put("tracks",tracks)
        put("brand",brand); put("bg",bg); put("accent",accent); put("ink",ink); put("particleColor",particleColor)
        put("density",density); put("speed",speed.toDouble()); put("size",particleSize.toDouble())
        put("opacity",opacity.toDouble()); put("glow",glow.toDouble()); put("dim",dim.toDouble())
        put("zoom",zoom.toDouble()); put("photoX",photoX.toDouble()); put("photoY",photoY.toDouble())
        put("textX",textX.toDouble()); put("textY",textY.toDouble()); put("titleScale",titleScale.toDouble())
        put("trackScale",trackScale.toDouble()); put("grain",grain.toDouble()); put("showText",showText)
        put("showArt",showArt); put("loop",loopSeconds); put("image",imageUri); put("audio",audioUri)
        put("elements",AmbientCompositionJson.elements(elements)); put("lights",AmbientCompositionJson.lights(lights))
        put("particleLayers",AmbientCompositionJson.particles(particleLayers)); put("bgBottom",bgBottom)
        put("textLeft",textLeft.toDouble()); put("textRight",textRight.toDouble()); put("autoNumber",autoNumber)
        put("listLeft",listLeft.toDouble()); put("listTop",listTop.toDouble()); put("listBottom",listBottom.toDouble()); put("frame",frame)
        put("playlist",AmbientPlaylistJson.tracks(playlist)); put("markers",AmbientPlaylistJson.markers(markers))
        put("gapMs",gapMs); put("autoTracklist",autoTracklist); put("highlight",highlight.name)
        put("activeColor",activeColor); put("inactiveOpacity",inactiveOpacity.toDouble())
        put("highlightGlow",highlightGlow.toDouble()); put("highlightSpeed",highlightSpeed.toDouble())
        put("titleFont",titleFont.name); put("subtitleFont",subtitleFont.name); put("listFont",listFont.name)
        put("titleTracking",titleTracking.toDouble()); put("subtitleTracking",subtitleTracking.toDouble())
        put("titleGradient",titleGradient); put("titleGlow",titleGlow.toDouble()); put("titleOutline",titleOutline.toDouble())
        put("titleShadow",titleShadow.toDouble()); put("numberStyle",numberStyle.name); put("divider",divider.name)
        put("listSpacing",listSpacing.toDouble())
        put("filter",filter.name); put("filterIntensity",filterIntensity.toDouble()); put("filterComfort",filterComfort); put("stamp",stamp)
        put("barsEnabled",barsEnabled); put("barsStyle",barsStyle.name); put("barsCount",barsCount)
        put("barsX0",barsX0.toDouble()); put("barsX1",barsX1.toDouble()); put("barsY",barsY.toDouble()); put("barsHeight",barsHeight.toDouble())
        put("barsColor",barsColor); put("barsOpacity",barsOpacity.toDouble()); put("barsGlow",barsGlow.toDouble())
        put("barsReflection",barsReflection); put("barsSensitivity",barsSensitivity.toDouble())
        put("barsSource",barsSource.name); put("barsAutoSpeed",barsAutoSpeed.toDouble()); put("barsAutoEnergy",barsAutoEnergy.toDouble())
        put("barsAutoBeat",barsAutoBeat.toDouble()); put("barsAutoBpm",barsAutoBpm); put("barsAutoSeed",barsAutoSeed)
        put("artistName",artistName); put("artistKicker",artistKicker); put("artistFont",artistFont.name)
        put("artistColor",artistColor); put("artistOutline",artistOutline); put("artistX",artistX.toDouble())
        put("artistY",artistY.toDouble()); put("artistScale",artistScale.toDouble())
        put("titleColor",titleColor); put("titleOutlineColor",titleOutlineColor)
        put("cameraMotion",cameraMotion.name); put("cameraAmount",cameraAmount.toDouble())
    }.toString()

    companion object {
        fun preset(art: AmbientArt): AmbientConfig = when (art) {
            AmbientArt.POSTCARD -> AmbientConfig()
            AmbientArt.CITY -> AmbientConfig(art, AmbientEffect.SNOW, AmbientLayout.CENTER, AmbientFont.SERIF,
                "Christmas After Dark","THE CITY IN DECEMBER", "Winter Streets\nGolden Windows\nMidnight Bells",
                bg="#101F38",accent="#E9B871",ink="#FFF2DF",density=135,glow=.45f,grain=.08f)
            AmbientArt.DECO -> AmbientConfig(art, AmbientEffect.GOLD, AmbientLayout.EDITORIAL, AmbientFont.CONDENSED,
                "Velvet Jazz","THE GOLDEN HOURS", "Velvet Nights\nA Cup of Jazz\nSlow December",
                bg="#123C36",accent="#D4A75F",ink="#F5E5C4",particleColor="#FFD795",density=65,speed=.45f,glow=.55f)
            AmbientArt.ALPINE -> AmbientConfig(art, AmbientEffect.SNOW, AmbientLayout.SPLIT, AmbientFont.SERIF,
                "Winter Reverie","MUSIC FOR SNOWY EVENINGS", "Blue Mountains\nSnowfall\nA Quiet Morning",
                bg="#233C58",accent="#B3CAD9",ink="#F2F6F5",particleColor="#ECF5FF",density=165,speed=.65f,grain=.05f)
            AmbientArt.MOON -> AmbientConfig(art, AmbientEffect.STARS, AmbientLayout.CENTER, AmbientFont.SANS,
                "After Hours","A SOUNDTRACK FOR THE NIGHT", "Moonlit Avenue\nLate Night Radio\nSlow Motion",
                bg="#161B36",accent="#B29AD5",ink="#F4E8FF",particleColor="#D8C7FF",density=72,speed=.4f,glow=.65f,grain=.05f)
            AmbientArt.SANTA, AmbientArt.FIREPLACE, AmbientArt.VILLAGE, AmbientArt.VHS_MEMORIES, AmbientArt.CRT_TV,
            AmbientArt.SUPER8, AmbientArt.VINTAGE_50S, AmbientArt.GOLDEN, AmbientArt.ARTIST -> AmbientChristmas.preset(art)
        }
        fun fromJson(raw: String?): AmbientConfig = runCatching {
            val j = JSONObject(raw ?: "{}")
            val a = AmbientArt.values().firstOrNull { it.name == j.optString("art") } ?: AmbientArt.POSTCARD
            val d = preset(a)
            // Typography defaults for drafts saved before format v3: the classic look, not the new preset.
            val td = if (j.has("v") && j.optInt("v") < 3) AmbientConfig() else d
            fun f(key: String, default: Float, min: Float, max: Float): Float =
                j.optDouble(key,default.toDouble()).toFloat().let { if(it.isFinite()) it.coerceIn(min,max) else default }
            d.copy(
                effect = AmbientEffect.values().firstOrNull { it.name == j.optString("effect") } ?: d.effect,
                layout = AmbientLayout.values().firstOrNull { it.name == j.optString("layout") } ?: d.layout,
                font = AmbientFont.values().firstOrNull { it.name == j.optString("font") } ?: d.font,
                title=j.optString("title",d.title).take(100),subtitle=j.optString("subtitle",d.subtitle).take(120),
                tracks=j.optString("tracks",d.tracks).take(2500),brand=j.optString("brand",d.brand).take(50),
                bg=j.optString("bg",d.bg),accent=j.optString("accent",d.accent),ink=j.optString("ink",d.ink),
                particleColor=j.optString("particleColor",d.particleColor),
                density=j.optInt("density",d.density).coerceIn(0,240),speed=f("speed",d.speed,.15f,2f),
                particleSize=f("size",d.particleSize,.35f,2.5f),opacity=f("opacity",d.opacity,0f,1f),
                glow=f("glow",d.glow,0f,1f),dim=f("dim",d.dim,0f,.8f),zoom=f("zoom",d.zoom,1f,2.5f),
                photoX=f("photoX",0f,-1f,1f),photoY=f("photoY",0f,-1f,1f),textX=f("textX",0f,-.25f,.25f),
                textY=f("textY",0f,-.25f,.25f),titleScale=f("titleScale",1f,.5f,1.5f),
                trackScale=f("trackScale",1f,.5f,1.5f),grain=f("grain",d.grain,0f,.5f),
                showText=j.optBoolean("showText",true),showArt=j.optBoolean("showArt",true),
                loopSeconds=j.optInt("loop",d.loopSeconds).coerceIn(5,30),imageUri=j.optString("image"),audioUri=j.optString("audio"),
                // v1 drafts have none of these keys and keep the classic painter.
                elements=if(j.has("elements"))AmbientCompositionJson.readElements(j.optJSONArray("elements")) else d.elements,
                lights=if(j.has("lights"))AmbientCompositionJson.readLights(j.optJSONArray("lights")) else d.lights,
                particleLayers=if(j.has("particleLayers"))AmbientCompositionJson.readParticles(j.optJSONArray("particleLayers")) else d.particleLayers,
                bgBottom=j.optString("bgBottom",d.bgBottom).take(16),
                textLeft=f("textLeft",d.textLeft,-1f,.9f),textRight=f("textRight",d.textRight,-1f,1f),
                autoNumber=j.optBoolean("autoNumber",d.autoNumber),
                listLeft=f("listLeft",d.listLeft,-1f,.95f),listTop=f("listTop",d.listTop,-1f,.95f),
                listBottom=f("listBottom",d.listBottom,-1f,1f),
                frame=j.optBoolean("frame",d.frame),
                // v1/v2 drafts: the single audio file becomes a one-track playlist.
                playlist=if(j.has("playlist")) AmbientPlaylistJson.readTracks(j.optJSONArray("playlist"))
                    else j.optString("audio").takeIf { it.isNotBlank() }?.let { listOf(AmbientTrack("t0",it,"Áudio")) } ?: emptyList(),
                markers=AmbientPlaylistJson.readMarkers(j.optJSONArray("markers")),
                gapMs=j.optInt("gapMs",0).coerceIn(0,10_000),
                autoTracklist=j.optBoolean("autoTracklist",if(j.has("playlist")) d.autoTracklist else false),
                highlight=AmbientHighlight.values().firstOrNull { it.name==j.optString("highlight") } ?: if(j.has("v") && j.optInt("v")<3) AmbientHighlight.OFF else d.highlight,
                activeColor=j.optString("activeColor",d.activeColor).take(16),
                inactiveOpacity=f("inactiveOpacity",d.inactiveOpacity,.2f,1f),
                highlightGlow=f("highlightGlow",d.highlightGlow,0f,1f),
                highlightSpeed=f("highlightSpeed",d.highlightSpeed,.2f,3f),
                // Drafts saved before the typography round keep the faces they were made with.
                titleFont=AmbientTypeface.values().firstOrNull { it.name==j.optString("titleFont") } ?: if(j.has("v") && j.optInt("v")<3) AmbientTypeface.SYSTEM_SERIF else d.titleFont,
                subtitleFont=AmbientTypeface.values().firstOrNull { it.name==j.optString("subtitleFont") } ?: if(j.has("v") && j.optInt("v")<3) AmbientTypeface.SYSTEM_SANS else d.subtitleFont,
                listFont=AmbientTypeface.values().firstOrNull { it.name==j.optString("listFont") } ?: if(j.has("v") && j.optInt("v")<3) AmbientTypeface.SYSTEM_SANS else d.listFont,
                titleTracking=f("titleTracking",td.titleTracking,-.05f,.5f),
                subtitleTracking=f("subtitleTracking",td.subtitleTracking,-.05f,.6f),
                titleGradient=j.optString("titleGradient",td.titleGradient).take(16),
                titleGlow=f("titleGlow",td.titleGlow,0f,1f),titleOutline=f("titleOutline",td.titleOutline,0f,1f),
                titleShadow=f("titleShadow",td.titleShadow,0f,1f),
                numberStyle=AmbientNumberStyle.values().firstOrNull { it.name==j.optString("numberStyle") } ?: td.numberStyle,
                divider=AmbientDivider.values().firstOrNull { it.name==j.optString("divider") } ?: td.divider,
                listSpacing=f("listSpacing",td.listSpacing,.8f,1.6f),
                filter=AmbientFilter.values().firstOrNull { it.name==j.optString("filter") } ?: d.filter,
                filterIntensity=f("filterIntensity",d.filterIntensity,0f,1f),
                filterComfort=j.optBoolean("filterComfort",d.filterComfort),
                stamp=j.optString("stamp",d.stamp).take(80),
                barsEnabled=j.optBoolean("barsEnabled",d.barsEnabled),
                barsStyle=AmbientBarsStyle.values().firstOrNull { it.name==j.optString("barsStyle") } ?: d.barsStyle,
                barsCount=j.optInt("barsCount",d.barsCount).coerceIn(8,160),
                barsX0=f("barsX0",d.barsX0,0f,.9f),barsX1=f("barsX1",d.barsX1,.1f,1f),
                barsY=f("barsY",d.barsY,.1f,1f),barsHeight=f("barsHeight",d.barsHeight,.02f,.6f),
                barsColor=j.optString("barsColor",d.barsColor).take(16),barsOpacity=f("barsOpacity",d.barsOpacity,0f,1f),
                barsGlow=f("barsGlow",d.barsGlow,0f,1f),barsReflection=j.optBoolean("barsReflection",d.barsReflection),
                barsSensitivity=f("barsSensitivity",d.barsSensitivity,.3f,3f),
                barsSource=AmbientBarsSource.values().firstOrNull { it.name==j.optString("barsSource") } ?: d.barsSource,
                barsAutoSpeed=f("barsAutoSpeed",d.barsAutoSpeed,.2f,3f),barsAutoEnergy=f("barsAutoEnergy",d.barsAutoEnergy,.1f,1f),
                barsAutoBeat=f("barsAutoBeat",d.barsAutoBeat,0f,1f),barsAutoBpm=j.optInt("barsAutoBpm",d.barsAutoBpm).coerceIn(40,200),
                barsAutoSeed=j.optInt("barsAutoSeed",d.barsAutoSeed).coerceIn(0,999),
                artistName=j.optString("artistName",d.artistName).take(60),artistKicker=j.optString("artistKicker",d.artistKicker).take(60),
                artistFont=AmbientTypeface.values().firstOrNull { it.name==j.optString("artistFont") } ?: d.artistFont,
                artistColor=j.optString("artistColor",d.artistColor).take(16),artistOutline=j.optString("artistOutline",d.artistOutline).take(16),
                artistX=f("artistX",d.artistX,0f,1f),artistY=f("artistY",d.artistY,.05f,1f),artistScale=f("artistScale",d.artistScale,.4f,2f),
                titleColor=j.optString("titleColor",d.titleColor).take(16),titleOutlineColor=j.optString("titleOutlineColor",d.titleOutlineColor).take(16),
                cameraMotion=AmbientCameraMotion.values().firstOrNull { it.name==j.optString("cameraMotion") } ?: d.cameraMotion,
                cameraAmount=f("cameraAmount",d.cameraAmount,0f,1f)
            )
        }.getOrElse { AmbientConfig() }
    }
}

internal fun ambientReadImage(context: Context, uri: String): Bitmap? {
    if (uri.isBlank()) return null
    val source = Uri.parse(uri)
    return if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,source)) { decoder,info,_ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = min(1f,1920f/max(info.size.width,info.size.height))
            decoder.setTargetSize(max(1,(info.size.width*scale).toInt()),max(1,(info.size.height*scale).toInt()))
        }
    } else {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds=true }
        context.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it,null,opts) }
        var sample=1
        while(max(opts.outWidth,opts.outHeight)/sample>1920) sample*=2
        val decode=BitmapFactory.Options().apply { inSampleSize=sample }
        context.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it,null,decode) }
    }
}

/** One deterministic painter for View preview and offline encoder. Static art/text cached;
 * particle phase closes exactly at integer loop boundaries. No dependence on playback speed. */
internal class AmbientPainter(private val cfg: AmbientConfig, private val photo: Bitmap?, val width: Int, val height: Int,
                              sprites: AmbientSpriteSource? = null,
                              private val fontAssets: android.content.res.AssetManager? = (sprites as? AndroidAmbientSprites)?.assets) : AutoCloseable {
    val config: AmbientConfig get() = cfg
    /** Layered (v2) compositions; null = the classic single-layer painter. */
    private val compositor: AmbientCompositor? = if (cfg.layered) AmbientCompositor(cfg, sprites, width, height) else null
    private val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bgBitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
    private val textBitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
    private val r=Random(8421)
    private val w=1600f
    private val h=900f
    private fun color(s:String, fallback:Int=Color.WHITE):Int=runCatching { Color.parseColor(s) }.getOrDefault(fallback)
    private val base=color(cfg.bg,Color.BLACK)
    private val accent=color(cfg.accent)
    private val ink=color(cfg.ink)
    private val pc=color(cfg.particleColor)
    private data class Particle(val x:Float,val offset:Float,val z:Float,val drift:Float,val seed:Float)
    private val particles=List(cfg.density.coerceIn(0,240)) { Particle(r.nextFloat()*w,r.nextFloat(),r.nextFloat(),r.nextFloat()*2-1,r.nextFloat()) }
    private fun solid(c:Int, a:Int=255) { p.shader=null;p.style=Paint.Style.FILL;p.color=c;p.alpha=a.coerceIn(0,255) }
    private fun box(c:Canvas,x:Float,y:Float,x2:Float,y2:Float,col:Int,alpha:Int=255) { solid(col,alpha);c.drawRect(x,y,x2,y2,p) }
    private fun circle(c:Canvas,x:Float,y:Float,r:Float,col:Int,alpha:Int=255) { solid(col,alpha);c.drawCircle(x,y,r,p) }
    private fun line(c:Canvas,x:Float,y:Float,x2:Float,y2:Float,col:Int,sw:Float,alpha:Int=255) { solid(col,alpha);p.strokeWidth=sw;c.drawLine(x,y,x2,y2,p) }
    private fun poly(c:Canvas,col:Int,alpha:Int,vararg xy:Float) {
        val path=Path();path.moveTo(xy[0],xy[1]);var i=2
        while(i<xy.size){path.lineTo(xy[i],xy[i+1]);i+=2};path.close()
        solid(col,alpha);c.drawPath(path,p)
    }
    private fun fir(c:Canvas,x:Float,y:Float,size:Float,col:Int) {
        box(c,x-size*.035f,y-size*.3f,x+size*.035f,y,color("#49342D"))
        for(i in 0..3){val yy=y-size+i*size*.19f;val half=size*(.14f+i*.07f)
            poly(c,col,255,x,yy,x-half,yy+size*.38f,x+half,yy+size*.38f)}
    }
    private fun background(c:Canvas) {
        val comp=compositor
        if(comp!=null) {
            val bottom=if(cfg.bgBottom.isBlank()) Color.rgb(Color.red(base)/3,Color.green(base)/3,Color.blue(base)/3) else color(cfg.bgBottom,Color.BLACK)
            solid(base);p.shader=LinearGradient(0f,0f,0f,h,intArrayOf(base,bottom),null,Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,w,h,p);p.shader=null
            if(photo!=null) drawPhoto(c)
            comp.bakeStatic(c)
            return
        }
        solid(base);p.shader=LinearGradient(0f,0f,w*.8f,h,intArrayOf(base,Color.rgb(Color.red(base)/3,Color.green(base)/3,Color.blue(base)/3)),null,Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,w,h,p);p.shader=null
        if(photo!=null) drawPhoto(c)
        else if(cfg.showArt) when(cfg.art) {
            AmbientArt.POSTCARD -> {
                // Graphic holiday card: paper tones, curved ribbons, pine silhouettes, red ornaments.
                for(i in 0..3){ val xx=90f+i*115f;fir(c,xx,920f,350f+i*30f,color("#153E33")) }
                for(i in 0..7){val x=i*235f;fir(c,x,95f,255f,color("#194A39"))}
                for(i in 0..5){val x=90f+i*95f;circle(c,x,128f+(i%2)*36f,31f,accent,225)
                    circle(c,x-8,119f+(i%2)*36f,7f,ink,125)}
                circle(c,270f,470f,180f,accent,28);circle(c,270f,470f,152f,accent,22)
                // stylised gift/ornament motif, not a generic stock Santa render.
                circle(c,255f,525f,122f,color("#BC382B"));circle(c,220f,480f,32f,ink,65)
                box(c,232f,386f,278f,412f,accent);line(c,255f,385f,255f,238f,accent,3f)
                for(i in 0..8) line(c,132f+i*30,525f,144f+i*30,546f,accent,2f,120)
                poly(c,ink,220,0f,818f,270f,753f,490f,833f,780f,788f,1110f,845f,1600f,790f,1600f,900f,0f,900f)
            }
            AmbientArt.CITY -> {
                val rand=Random(31)
                for(i in 0..11){val x=i*145f;val bh=230f+rand.nextInt(330)
                    box(c,x,h-bh,x+132f,h,color("#18243A"));box(c,x-4,h-bh,x+136,h-bh+7,accent,90)
                    for(row in 0..4)for(col in 0..2){val yy=h-bh+40+row*56; if(yy<850)box(c,x+18+col*37,yy,x+39+col*37,yy+28,accent,if(rand.nextBoolean())170 else 32)}
                }
                for(i in 0..10){val xx=50+i*150f;line(c,xx,715f,xx,585f,accent,5f);circle(c,xx,585f,20f,accent,50);circle(c,xx,585f,8f,ink,230)}
                box(c,0f,843f,w,h,color("#0D1728"));line(c,0f,855f,w,855f,accent,2f,80)
            }
            AmbientArt.DECO -> {
                for(i in 0..9) {val off=i*25f;line(c,0f,off,480f,480f+off,accent,2f,90);line(c,0f,h-off,480f,420f-off,accent,2f,90)}
                circle(c,275f,450f,204f,color("#091E1C"));circle(c,275f,450f,188f,accent,90)
                circle(c,275f,450f,182f,color("#101B1A"))
                for(i in 0..15){solid(accent,70);p.style=Paint.Style.STROKE;p.strokeWidth=1f;c.drawCircle(275f,450f,55f+i*8,p)}
                circle(c,275f,450f,50f,accent);circle(c,275f,450f,8f,base)
                for(i in 0..2){val v=24f+i*10;line(c,v,v,w-v,v,accent,2f,130);line(c,v,h-v,w-v,h-v,accent,2f,130)}
            }
            AmbientArt.ALPINE -> {
                circle(c,1240f,192f,76f,ink,180)
                poly(c,color("#344F6B"),255,0f,580f,240f,220f,520f,590f,810f,160f,1210f,550f,1410f,300f,w,540f,w,h,0f,h)
                poly(c,color("#C0D0DB"),210,240f,220f,170f,325f,235f,308f,298f,350f)
                poly(c,color("#C0D0DB"),200,810f,160f,700f,276f,810f,242f,920f,306f)
                poly(c,color("#192B43"),255,0f,750f,390f,460f,700f,775f,1110f,460f,w,745f,w,h,0f,h)
                for(i in 0..10){val xx=i*165f;fir(c,xx,h,170f+(i%3)*45f,color("#112D37"))}
                poly(c,ink,180,0f,865f,360f,805f,820f,884f,1300f,832f,w,850f,w,h,0f,h)
            }
            AmbientArt.MOON -> {
                circle(c,800f,305f,145f,accent,24);circle(c,800f,305f,110f,accent,200)
                circle(c,845f,273f,105f,base)
                for(i in 0..11){val x=i*160f;val yy=680f+(i%3)*42f
                    box(c,x,yy,x+124f,h,color("#101525"));line(c,x,yy,x+124f,yy,accent,1f,100)
                    for(j in 0..3)box(c,x+20+j*24,yy+35,x+27+j*24,yy+50,accent,55)}
                for(i in 0..10){val y=780f+i*11;line(c,0f,y,w,y,accent,1f,25)}
            }
            AmbientArt.SANTA, AmbientArt.FIREPLACE, AmbientArt.VILLAGE, AmbientArt.VHS_MEMORIES, AmbientArt.CRT_TV,
            AmbientArt.SUPER8, AmbientArt.VINTAGE_50S, AmbientArt.GOLDEN, AmbientArt.ARTIST -> Unit // drawn as layered elements
        }
        if(cfg.grain>0) {
            val noise=Random(51);for(i in 0..4200)circle(c,noise.nextFloat()*w,noise.nextFloat()*h,.45f+noise.nextFloat()*1.1f,if(i%2==0)ink else Color.BLACK,(cfg.grain*85).toInt())
        }
        box(c,0f,0f,w,h,Color.BLACK,(cfg.dim*255).toInt())
        solid(Color.BLACK);p.shader=RadialGradient(w*.5f,h*.45f,w*.67f,intArrayOf(Color.TRANSPARENT,Color.argb(155,0,0,0)),floatArrayOf(.52f,1f),Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,w,h,p);p.shader=null
    }
    private fun drawPhoto(c:Canvas) {
        val ph=photo ?: return
        val scale=max(w/ph.width,h/ph.height)*cfg.zoom
        val ww=ph.width*scale;val hh=ph.height*scale
        val left=(w-ww)*(.5f+cfg.photoX*.5f);val top=(h-hh)*(.5f+cfg.photoY*.5f)
        solid(Color.WHITE);c.drawBitmap(ph,null,RectF(left,top,left+ww,top+hh),p)
    }
    private fun typeface():Typeface=when(cfg.font){
        AmbientFont.SERIF->Typeface.create("serif",Typeface.BOLD)
        AmbientFont.SANS->Typeface.create("sans-serif-medium",Typeface.NORMAL)
        AmbientFont.CONDENSED->Typeface.create("sans-serif-condensed",Typeface.BOLD)
        AmbientFont.SCRIPT->Typeface.create("cursive",Typeface.NORMAL)
    }
    private fun fitText(c:Canvas,s:String,x:Float,y:Float,size:Float,maxWidth:Float,col:Int,center:Boolean=false, face:Typeface=typeface(),
                        tracking:Float=0f) {
        solid(col);p.typeface=face;p.textSize=size;p.letterSpacing=tracking;p.textAlign=if(center) Paint.Align.CENTER else Paint.Align.LEFT
        if(p.measureText(s)>maxWidth) p.textSize=size*maxWidth/p.measureText(s)
        p.setShadowLayer(2f,0f,2f,Color.argb(130,0,0,0));c.drawText(s,x,y,p);p.clearShadowLayer();p.letterSpacing=0f
    }
    // ---- Typography: faces resolved once; the classic templates keep their original faces.
    private val titleFace:Typeface = if(cfg.titleFont==AmbientTypeface.SYSTEM_SERIF) typeface() else AmbientTypeface.load(fontAssets,cfg.titleFont)
    private val subFace:Typeface = AmbientTypeface.load(fontAssets,cfg.subtitleFont)
    private val listFace:Typeface = AmbientTypeface.load(fontAssets,cfg.listFont)
    private val activeInk=color(cfg.activeColor,accent)
    // ---- Track list geometry (design space, already including the text offset).
    private var lineText:Array<String> = emptyArray()
    private var lineX=FloatArray(0)
    private var lineY=FloatArray(0)
    private var lineCenter=false
    private var listSize=40f
    private var listAvail=900f
    private val dynamic:Boolean get()=cfg.highlight!=AmbientHighlight.OFF && lineText.isNotEmpty()
    private var listBitmap:Bitmap?=null
    private var listBitmapIndex=Int.MIN_VALUE

    private fun drawTitle(c:Canvas,s:String,x:Float,y:Float,size:Float,maxWidth:Float,center:Boolean) {
        p.reset();p.isAntiAlias=true;p.typeface=titleFace;p.textSize=size;p.letterSpacing=cfg.titleTracking
        p.textAlign=if(center) Paint.Align.CENTER else Paint.Align.LEFT
        if(p.measureText(s)>maxWidth) p.textSize=size*maxWidth/p.measureText(s)
        val fm=p.fontMetrics
        if(cfg.titleGlow>0f) { // soft halo in the accent colour, never a hard neon
            p.color=accent;p.alpha=(cfg.titleGlow*150).toInt();p.setShadowLayer(8f+cfg.titleGlow*26f,0f,0f,accent)
            c.drawText(s,x,y,p);p.clearShadowLayer()
        }
        if(cfg.titleShadow>0f) { p.color=Color.BLACK;p.alpha=(cfg.titleShadow*170).toInt();c.drawText(s,x+2.5f,y+4f,p) }
        if(cfg.titleOutline>0f) {
            p.style=Paint.Style.STROKE;p.strokeWidth=2f+cfg.titleOutline*5f;p.strokeJoin=Paint.Join.ROUND
            p.color=if(cfg.titleOutlineColor.isBlank()) Color.rgb(Color.red(base)/2,Color.green(base)/2,Color.blue(base)/2)
                else color(cfg.titleOutlineColor,Color.BLACK);p.alpha=230
            c.drawText(s,x,y,p);p.style=Paint.Style.FILL
        }
        val titleInk=if(cfg.titleColor.isBlank()) ink else color(cfg.titleColor,ink)
        p.alpha=255;p.color=titleInk
        val second=if(cfg.titleGradient.isBlank()) null else color(cfg.titleGradient,ink)
        if(second!=null) p.shader=LinearGradient(0f,y+fm.ascent,0f,y+fm.descent,titleInk,second,Shader.TileMode.CLAMP)
        c.drawText(s,x,y,p);p.shader=null;p.letterSpacing=0f
    }

    private fun drawDivider(c:Canvas,x0:Float,x1:Float,y:Float) {
        when(cfg.divider) {
            AmbientDivider.NONE -> Unit
            AmbientDivider.LINE -> line(c,x0,y,x1,y,accent,2f,160)
            AmbientDivider.DOUBLE -> { line(c,x0,y-3f,x1,y-3f,accent,1.6f,160);line(c,x0,y+3f,x1,y+3f,accent,1f,110) }
            AmbientDivider.ORNAMENT -> {
                val m=(x0+x1)/2f;val gap=22f
                line(c,x0,y,m-gap,y,accent,1.6f,150);line(c,m+gap,y,x1,y,accent,1.6f,150)
                poly(c,accent,220,m,y-8f,m+8f,y,m,y+8f,m-8f,y)
                circle(c,m-15f,y,2.2f,accent,200);circle(c,m+15f,y,2.2f,accent,200)
            }
            AmbientDivider.DOTS -> { val n=max(3,((x1-x0)/26f).toInt());for(i in 0..n) circle(c,x0+(x1-x0)*i/n,y,1.8f,accent,170) }
        }
    }

    /** Header (frame, brand, title, subtitle, divider) and the list geometry. */
    private fun text(c:Canvas) {
        if(cfg.frame) {
            p.shader=null;p.style=Paint.Style.STROKE;p.color=accent
            p.alpha=150;p.strokeWidth=2.2f;c.drawRect(26f,26f,w-26f,h-26f,p)
            p.alpha=90;p.strokeWidth=1f;c.drawRect(36f,36f,w-36f,h-36f,p)
            p.style=Paint.Style.FILL
        }
        if(cfg.stamp.isNotBlank()) { // camcorder OSD: monospace, white, soft shadow, top-left
            p.reset();p.isAntiAlias=true;p.typeface=Typeface.MONOSPACE;p.textSize=30f;p.letterSpacing=.08f
            // Bottom-left, like a camcorder date: never collides with the title block above.
            val lines=cfg.stamp.lines().take(2)
            lines.forEachIndexed { i,l -> val y=h-64f-(lines.size-1-i)*40f
                p.color=Color.BLACK;p.alpha=140;c.drawText(l,66f,y+2f,p)
                p.color=Color.WHITE;p.alpha=235;c.drawText(l,64f,y,p) }
            p.letterSpacing=0f
        }
        val dx=cfg.textX*w;val dy=cfg.textY*h
        c.save();c.translate(dx,dy)
        val custom=cfg.textLeft>=0f && cfg.textRight>cfg.textLeft
        val centered=cfg.layout!=AmbientLayout.EDITORIAL
        val colLeft=if(custom) cfg.textLeft*w else if(centered) 90f else 545f
        val colRight=if(custom) cfg.textRight*w else if(centered) 1510f else 1535f
        val x=if(centered)(colLeft+colRight)/2f else colLeft
        val maxW=colRight-colLeft
        fitText(c,cfg.brand,x,93f,25f,maxW,accent,centered,subFace,cfg.subtitleTracking*.8f)
        drawTitle(c,cfg.title,x,226f,112f*cfg.titleScale,maxW,centered)
        fitText(c,cfg.subtitle,x,292f,29f,maxW,accent,centered,subFace,cfg.subtitleTracking)
        val left=if(centered)colLeft+90f else x
        drawDivider(c,left,if(centered)colRight-90f else colRight-55f,328f)
        c.restore()
        val names=cfg.trackTitles
        val xs=ArrayList<Float>();val ys=ArrayList<Float>()
        if(cfg.listTop>=0f && cfg.listBottom>cfg.listTop) {
            val lx0=if(cfg.listLeft>=0f) cfg.listLeft*w else left
            val plan=AmbientText.layout(names.size,cfg.listTop*h,cfg.listBottom*h,colRight-lx0,cfg.trackScale)
            lineCenter=plan.columns==1 && centered && cfg.listLeft<0f
            // One size for the whole list (never per line), never below the legible minimum;
            // a title that still does not fit is shortened with an ellipsis.
            listAvail=plan.columnWidth-22f
            p.typeface=listFace;p.textSize=plan.size;p.letterSpacing=0f
            var widest=0f
            for(i in 0 until plan.shown) widest=max(widest,p.measureText(names[i]))
            listSize=if(widest>listAvail) max(AmbientText.MIN_SIZE,plan.size*listAvail/widest) else plan.size
            val spacing=(plan.spacing*cfg.listSpacing).coerceAtMost((cfg.listBottom-cfg.listTop)*h/max(1,plan.rows))
            for(i in 0 until plan.shown) {
                val col=i/plan.rows;val row=i%plan.rows
                xs+=dx+(if(lineCenter)(lx0+colRight)/2f else lx0+col*plan.columnWidth)
                ys+=dy+cfg.listTop*h+plan.size+row*spacing
            }
        } else {
            val columns=if(cfg.layout==AmbientLayout.SPLIT || names.size>10)2 else 1
            val rows=max(1,(names.size+columns-1)/columns)
            val space=min(53f,465f/rows)*cfg.listSpacing
            listSize=min(40f*cfg.trackScale,space*.83f)
            val cw=(if(centered)maxW-180f else maxW-50f)/columns
            listAvail=cw-25f;lineCenter=centered&&columns==1
            names.forEachIndexed { i,_ -> val col=i/rows;val row=i%rows
                xs+=dx+(if(lineCenter) w*.5f else left+col*cw); ys+=dy+385f+row*space }
        }
        drawArtist(c)
        p.typeface=listFace;p.textSize=listSize
        lineText=Array(xs.size) { AmbientText.ellipsize(names[it],listAvail) { s -> p.measureText(s) } }
        lineX=xs.toFloatArray();lineY=ys.toFloatArray()
        if(!dynamic) drawList(c,-1)
    }

    /** Artist block: small kicker above a large name, right-aligned at (artistX, artistY). */
    private fun drawArtist(c:Canvas) {
        if(cfg.artistName.isBlank()) return
        val face=AmbientTypeface.load(fontAssets,cfg.artistFont)
        val right=cfg.artistX*w;val base=cfg.artistY*h;val sz=86f*cfg.artistScale
        val maxW=min(right-40f,w*.55f)
        p.reset();p.isAntiAlias=true;p.typeface=face;p.textAlign=Paint.Align.RIGHT;p.textSize=sz
        if(p.measureText(cfg.artistName)>maxW) p.textSize=sz*maxW/p.measureText(cfg.artistName)
        val fill=color(cfg.artistColor);val edge=color(cfg.artistOutline,Color.BLACK)
        p.color=Color.BLACK;p.alpha=110;c.drawText(cfg.artistName,right+3f,base+5f,p)
        p.style=Paint.Style.STROKE;p.strokeJoin=Paint.Join.ROUND;p.strokeWidth=p.textSize*.07f;p.color=edge;p.alpha=255
        c.drawText(cfg.artistName,right,base,p)
        p.style=Paint.Style.FILL;p.color=fill;c.drawText(cfg.artistName,right,base,p)
        if(cfg.artistKicker.isNotBlank()) {
            val nameW=p.measureText(cfg.artistName)
            p.typeface=subFace;p.textSize=sz*.34f;p.letterSpacing=.06f
            if(p.measureText(cfg.artistKicker)>nameW) p.textSize*=nameW/p.measureText(cfg.artistKicker)
            p.color=Color.BLACK;p.alpha=110;c.drawText(cfg.artistKicker,right+2f,base-p.textSize*.2f-sz*.82f+3f,p)
            p.color=fill;p.alpha=235;c.drawText(cfg.artistKicker,right,base-p.textSize*.2f-sz*.82f,p)
            p.letterSpacing=0f
        }
        p.textAlign=Paint.Align.LEFT
    }

    /** All list lines except [active] (drawn live by [drawActive]). */
    private fun drawList(c:Canvas,active:Int) {
        val dim=if(active>=0 || dynamic) cfg.inactiveOpacity else 1f
        for(i in lineText.indices) {
            if(i==active) continue
            fitText(c,lineText[i],lineX[i],lineY[i],listSize,listAvail,ink,lineCenter,listFace)
        }
        if(dim<1f) { /* dimming is applied when the cached bitmap is drawn */ }
    }

    private fun listFor(active:Int):Bitmap {
        val cached=listBitmap
        if(cached!=null && listBitmapIndex==active) return cached
        val b=cached ?: Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888).also { listBitmap=it }
        b.eraseColor(Color.TRANSPARENT)
        val c=Canvas(b);c.scale(width/w,height/h);drawList(c,active)
        listBitmapIndex=active
        return b
    }

    /** The playing song: highlight style plus a short entrance when the song changes. */
    private fun drawActive(c:Canvas,i:Int,u:Double,enter:Float) {
        if(i !in lineText.indices) return
        val e=enter.coerceIn(0f,1f);val ease=1f-(1f-e)*(1f-e)*(1f-e)
        val k=AmbientMotion.cycles(cfg.loopSeconds,cfg.highlightSpeed,2.5f)
        val pulse=(.5+.5*kotlin.math.sin(2*PI*k*u)).toFloat()
        val s=lineText[i];val x=lineX[i]+(1f-ease)*14f;val y=lineY[i]
        p.reset();p.isAntiAlias=true;p.typeface=listFace;p.textSize=listSize
        p.textAlign=if(lineCenter) Paint.Align.CENTER else Paint.Align.LEFT
        val tw=p.measureText(s).coerceAtMost(listAvail)
        val left=if(lineCenter) x-tw/2f else x
        val alpha=(255*ease).toInt()
        when(cfg.highlight) {
            AmbientHighlight.SPOTLIGHT -> {
                p.shader=RadialGradient(left+tw/2f,y-listSize*.32f,max(tw*.7f,60f),
                    intArrayOf(Color.argb((70*cfg.highlightGlow*ease*(.75f+.25f*pulse)).toInt(),255,236,200),Color.TRANSPARENT),null,Shader.TileMode.CLAMP)
                c.drawRect(left-tw*.3f,y-listSize*1.4f,left+tw*1.3f,y+listSize*.7f,p);p.shader=null
            }
            AmbientHighlight.NOW_PLAYING -> for(b in 0..2) {
                val hgt=listSize*(.25f+.5f*(.5f+.5f*kotlin.math.sin(2*PI*(k*(b+1))*u+b*1.7).toFloat()))
                p.color=activeInk;p.alpha=alpha;c.drawRect(left-34f+b*8f,y-hgt,left-29f+b*8f,y,p)
            }
            AmbientHighlight.VINYL -> {
                val cx=left-26f;val cy=y-listSize*.34f;val r=listSize*.42f
                circle(c,cx,cy,r,Color.rgb(18,16,16),alpha)
                for(g in 1..3){p.style=Paint.Style.STROKE;p.strokeWidth=.8f;p.color=Color.rgb(60,56,54);p.alpha=alpha;c.drawCircle(cx,cy,r*(.45f+g*.16f),p)}
                p.style=Paint.Style.FILL;circle(c,cx,cy,r*.32f,activeInk,alpha)
                val a=(2*PI*k*u).toFloat();circle(c,cx+kotlin.math.cos(a)*r*.18f,cy+kotlin.math.sin(a)*r*.18f,1.8f,Color.WHITE,alpha)
            }
            else -> Unit
        }
        p.reset();p.isAntiAlias=true;p.typeface=listFace;p.textSize=listSize
        p.textAlign=if(lineCenter) Paint.Align.CENTER else Paint.Align.LEFT
        val col=if(cfg.highlight==AmbientHighlight.MINIMAL||cfg.highlight==AmbientHighlight.SPOTLIGHT) activeInk else activeInk
        val glow=when(cfg.highlight){
            AmbientHighlight.GOLDEN -> cfg.highlightGlow*.8f
            AmbientHighlight.NEON -> cfg.highlightGlow*(.35f+.65f*pulse)
            else -> 0f }
        if(glow>0f) { p.color=col;p.alpha=(alpha*.8f).toInt();p.setShadowLayer(4f+glow*16f,0f,0f,col);c.drawText(s,x,y,p);p.clearShadowLayer() }
        p.color=Color.BLACK;p.alpha=(alpha*.5f).toInt();c.drawText(s,x+1.5f,y+2f,p)
        p.color=col;p.alpha=alpha;c.drawText(s,x,y,p)
        if(cfg.highlight==AmbientHighlight.UNDERLINE) {
            val lw=tw*ease;p.strokeWidth=2.4f;p.color=col;p.alpha=(alpha*(.7f+.3f*pulse)).toInt()
            c.drawLine(left,y+listSize*.24f,left+lw,y+listSize*.24f,p)
        }
    }

    // Runs after every property above is initialised (fonts, list geometry, compositor).
    init {
        val b=Canvas(bgBitmap); b.scale(width/w,height/h); background(b)
        val t=Canvas(textBitmap); t.scale(width/w,height/h); if(cfg.showText) text(t)
    }

    /**
     * [timeSeconds] drives the scene (loop phase). [active] is the playing song
     * (-1 = none) and [enter] its entrance progress 0..1 (1 = settled).
     */
    fun draw(c:Canvas, timeSeconds:Double, active:Int=-1, enter:Float=1f, levels:FloatArray?=null) {
        val moving=cfg.cameraMotion!=AmbientCameraMotion.NONE
        if(moving) { // slow periodic camera over the scene layers; text and bars stay still
            AmbientCamera.pose(cfg.cameraMotion,cfg.cameraAmount,AmbientMotion.phase(timeSeconds,cfg.loopSeconds),cam)
            c.save();c.translate(width/2f+cam[1]*width/w,height/2f+cam[2]*height/h);c.rotate(cam[3]);c.scale(cam[0],cam[0])
            c.translate(-width/2f,-height/2f)
        }
        solid(Color.WHITE);c.drawBitmap(bgBitmap,0f,0f,p)
        val comp=compositor
        if(comp!=null) {
            c.save();c.scale(width/w,height/h);comp.drawScene(c,timeSeconds);c.restore()
            if(moving) c.restore()
            solid(Color.WHITE);c.drawBitmap(comp.overlay,0f,0f,p)
            c.drawBitmap(textBitmap,0f,0f,p)
            drawDynamicList(c,timeSeconds,active,enter)
            c.save();c.scale(width/w,height/h);comp.drawFront(c,timeSeconds);drawBars(c,timeSeconds,levels);c.restore()
            return
        }
        c.save();c.scale(width/w,height/h)
        val u=((timeSeconds/cfg.loopSeconds)%1.0+1.0)%1.0
        if(cfg.effect!=AmbientEffect.NONE) for(a in particles) {
            val cycles=max(1,(cfg.speed*(1+a.z*1.8f)).roundToInt())
            val phase=((u*cycles+a.offset)%1).toFloat()
            val edge=sin(PI*phase).toFloat().coerceIn(0f,1f)
            val alpha=(255*cfg.opacity*edge*(.25f+.75f*a.z)).toInt().coerceIn(0,255)
            val shift=sin(2*PI*u+a.seed*6.28).toFloat()*35*a.drift
            val xx=a.x+shift
            val up=cfg.effect==AmbientEffect.GOLD || cfg.effect==AmbientEffect.EMBERS
            val yy=if(cfg.effect==AmbientEffect.STARS) a.offset*h+sin(2*PI*u+a.seed*6.28).toFloat()*12
                else if(up) h+35-(h+70)*phase else -35+(h+70)*phase
            val radius=(1.3f+5.1f*a.z*a.z)*cfg.particleSize
            if(cfg.glow>0 && cfg.effect!=AmbientEffect.RAIN) {
                circle(c,xx,yy,radius*2.8f,pc,(alpha*cfg.glow*.13f).toInt())
                circle(c,xx,yy,radius*1.7f,pc,(alpha*cfg.glow*.22f).toInt())
            }
            when(cfg.effect){
                AmbientEffect.RAIN -> line(c,xx,yy,xx-4,yy-17-radius*3,pc,max(1f,radius*.32f),alpha)
                AmbientEffect.STARS -> {circle(c,xx,yy,radius*.55f,pc,alpha);if(a.z>.85f){line(c,xx-radius*2,yy,xx+radius*2,yy,pc,1f,alpha);line(c,xx,yy-radius*2,xx,yy+radius*2,pc,1f,alpha)}}
                AmbientEffect.PETALS -> {solid(pc,alpha);c.save();c.rotate((u*360*a.drift.roundToInt()+a.seed*360).toFloat(),xx,yy);c.drawOval(xx-radius*1.7f,yy-radius*.7f,xx+radius*1.7f,yy+radius*.7f,p);c.restore()}
                else -> circle(c,xx,yy,radius,pc,alpha)
            }
        }
        c.restore()
        if(moving) c.restore() // camera covered background and particles; text and bars stay still
        solid(Color.WHITE);c.drawBitmap(textBitmap,0f,0f,p)
        drawDynamicList(c,timeSeconds,active,enter)
        c.save();c.scale(width/w,height/h);drawBars(c,timeSeconds,levels);c.restore()
    }

    private val cam=FloatArray(4)
    private val barLevels=FloatArray(160)
    private val mirrorTmp=FloatArray(80)
    private val barInk=color(cfg.barsColor)
    private val barPath=Path()

    /** Music bars from the spectrum levels of this frame (design space). Pure function of [levels]. */
    private val autoLevels=FloatArray(AmbientBarsAuto.BANDS)

    private fun drawBars(c:Canvas,timeSeconds:Double,audioLevels:FloatArray?) {
        if(!cfg.barsEnabled) return
        val levels=if(cfg.barsSource==AmbientBarsSource.AUTO) {
            AmbientBarsAuto.levels(AmbientMotion.phase(timeSeconds,cfg.loopSeconds),cfg.loopSeconds,cfg.barsAutoSpeed,cfg.barsAutoEnergy,
                cfg.barsAutoBeat,cfg.barsAutoBpm,cfg.barsAutoSeed,autoLevels); autoLevels
        } else audioLevels ?: return
        val n=cfg.barsCount.coerceIn(8,160)
        val mirror=cfg.barsStyle==AmbientBarsStyle.MIRROR
        if(mirror) { // symmetric: low frequencies in the centre
            val half=(n+1)/2;AmbientBarsLayout.resample(levels,half,mirrorTmp,cfg.barsSensitivity)
            AmbientBarsLayout.mirror(mirrorTmp,half,n,barLevels)
        } else AmbientBarsLayout.resample(levels,n,barLevels,cfg.barsSensitivity)
        val x0=cfg.barsX0*w;val x1=cfg.barsX1*w;val base=cfg.barsY*h;val hmax=cfg.barsHeight*h
        val alpha=(cfg.barsOpacity*255).toInt().coerceIn(0,255)
        p.reset();p.isAntiAlias=true;p.color=barInk
        fun pass(glow:Boolean) {
            if(glow){p.alpha=(alpha*cfg.barsGlow*.55f).toInt();p.setShadowLayer(6f+cfg.barsGlow*16f,0f,0f,barInk)} else {p.alpha=alpha;p.clearShadowLayer()}
            when(cfg.barsStyle) {
                AmbientBarsStyle.LINE -> {
                    barPath.reset()
                    for(i in 0 until n){val (bx,bw)=AmbientBarsLayout.slot(i,n,x0,x1,0f);val y=base-max(2f,barLevels[i]*hmax)
                        if(i==0) barPath.moveTo(bx+bw/2,y) else barPath.lineTo(bx+bw/2,y)}
                    p.style=Paint.Style.STROKE;p.strokeWidth=3.2f;p.strokeJoin=Paint.Join.ROUND;p.strokeCap=Paint.Cap.ROUND
                    c.drawPath(barPath,p);p.style=Paint.Style.FILL
                }
                AmbientBarsStyle.DOTS -> for(i in 0 until n){val (bx,bw)=AmbientBarsLayout.slot(i,n,x0,x1,.3f)
                    val r=bw/2;val steps=max(1,(barLevels[i]*hmax/(bw*1.35f)).toInt())
                    for(k in 0 until steps) c.drawCircle(bx+r,base-r-k*bw*1.35f,r,p)}
                else -> for(i in 0 until n){val (bx,bw)=AmbientBarsLayout.slot(i,n,x0,x1)
                    val bh=max(3f,barLevels[i]*hmax)
                    if(cfg.barsStyle==AmbientBarsStyle.BARS) c.drawRect(bx,base-bh,bx+bw,base,p)
                    else c.drawRoundRect(bx,base-bh,bx+bw,base,bw/2,bw/2,p)}
            }
        }
        if(cfg.barsGlow>0f) pass(true)
        pass(false)
        if(cfg.barsReflection && cfg.barsStyle!=AmbientBarsStyle.LINE) { // soft mirror image under the baseline
            p.clearShadowLayer();p.alpha=(alpha*.22f).toInt()
            for(i in 0 until n){val (bx,bw)=AmbientBarsLayout.slot(i,n,x0,x1);val bh=min(h-base,max(2f,barLevels[i]*hmax*.35f))
                c.drawRect(bx,base+3f,bx+bw,base+3f+bh,p)}
        }
        p.clearShadowLayer()
    }

    private fun drawDynamicList(c:Canvas,timeSeconds:Double,active:Int,enter:Float) {
        if(!dynamic || !cfg.showText) return
        solid(Color.WHITE);p.alpha=(cfg.inactiveOpacity*255).toInt()
        c.drawBitmap(listFor(active),0f,0f,p)
        if(active<0) return
        c.save();c.scale(width/w,height/h)
        drawActive(c,active,AmbientMotion.phase(timeSeconds,cfg.loopSeconds),enter)
        c.restore()
    }
    override fun close(){bgBitmap.recycle();textBitmap.recycle();listBitmap?.recycle();compositor?.close()}
}

internal object AmbientText {
    /** Smallest track text (design px, 900 tall) we allow before reporting an overflow. */
    const val MIN_SIZE = 25f
    const val MAX_COLUMNS = 4

    /** Shortens [s] with "…" until [measure] fits [maxWidth]. */
    fun ellipsize(s: String, maxWidth: Float, measure: (String) -> Float): String {
        if (measure(s) <= maxWidth) return s
        var n = s.length
        while (n > 1 && measure(s.take(n).trimEnd() + "…") > maxWidth) n--
        return s.take(n).trimEnd() + "…"
    }

    data class Plan(val columns: Int, val rows: Int, val size: Float, val spacing: Float,
                    val columnWidth: Float, val shown: Int, val hidden: Int)

    /**
     * Places [count] tracks in a band [top]..[bottom] of width [width]. Prefers one
     * column; adds columns before going below [MIN_SIZE]; never shrinks below it.
     * Tracks that still do not fit are reported in [Plan.hidden] (the editor warns).
     */
    fun layout(count: Int, top: Float, bottom: Float, width: Float, scale: Float = 1f): Plan {
        val band = (bottom - top).coerceAtLeast(1f)
        val wanted = 40f * scale.coerceIn(.5f, 1.5f)
        if (count <= 0) return Plan(1, 1, wanted, wanted * 1.3f, width, 0, 0)
        for (cols in 1..MAX_COLUMNS) {
            val rows = (count + cols - 1) / cols
            val spacing = minOf(wanted * 1.32f, band / rows)
            val size = minOf(wanted, spacing * .8f)
            val columnWidth = width / cols
            // ~0.5 em per character is a safe estimate for the condensed UI faces we use.
            if (size >= MIN_SIZE && columnWidth >= size * 9f) return Plan(cols, rows, size, spacing, columnWidth, count, 0)
        }
        // Overflow: only as many columns as stay readable at the minimum size.
        val cols = (width / (MIN_SIZE * 9f)).toInt().coerceIn(1, MAX_COLUMNS)
        val spacing = MIN_SIZE / .8f
        val rows = maxOf(1, (band / spacing).toInt())
        val shown = minOf(count, rows * cols)
        return Plan(cols, rows, MIN_SIZE, spacing, width / cols, shown, count - shown)
    }

    private val numbered = Regex("^\\d{1,3}[.)\\-]?\\s")
    /** Non-empty track lines; with [autoNumber], unnumbered lines get "01  ", "02  "… */
    fun trackLines(raw: String, autoNumber: Boolean, style: AmbientNumberStyle = AmbientNumberStyle.ZERO_PAD): List<String> {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (!autoNumber || style == AmbientNumberStyle.NONE) return lines
        return lines.mapIndexed { i, s -> if (numbered.containsMatchIn(s)) s else style.prefix(i + 1) + s }
    }
}

internal enum class AmbientCategory(val label: String) {
    FAVORITES("Favoritos"), CHRISTMAS("Natal"), ANALOG("Analógico"), COZY("Aconchego"), URBAN("Urbano"), VINTAGE("Vintage"),
    NATURE("Natureza"), NIGHT("Noturno")
}

/** Template library: categories, switching that keeps the user's work, blank start. */
internal object AmbientCatalog {
    fun category(art: AmbientArt): AmbientCategory = when (art) {
        AmbientArt.POSTCARD, AmbientArt.SANTA, AmbientArt.VILLAGE, AmbientArt.GOLDEN, AmbientArt.ARTIST -> AmbientCategory.CHRISTMAS
        AmbientArt.VHS_MEMORIES, AmbientArt.CRT_TV, AmbientArt.SUPER8 -> AmbientCategory.ANALOG
        AmbientArt.VINTAGE_50S -> AmbientCategory.VINTAGE
        AmbientArt.FIREPLACE -> AmbientCategory.COZY
        AmbientArt.CITY -> AmbientCategory.URBAN
        AmbientArt.DECO -> AmbientCategory.VINTAGE
        AmbientArt.ALPINE -> AmbientCategory.NATURE
        AmbientArt.MOON -> AmbientCategory.NIGHT
    }
    fun arts(c: AmbientCategory) = AmbientArt.values().filter { category(it) == c }

    /** New templates that have not reached the 8/10 bar yet: usable, but shown as "LAB · em refinamento". */
    val LAB = setOf(AmbientArt.VHS_MEMORIES, AmbientArt.CRT_TV, AmbientArt.SUPER8, AmbientArt.VINTAGE_50S, AmbientArt.GOLDEN)

    /** A template's look with the user's music, texts and typography choices kept. */
    fun switchTo(current: AmbientConfig, art: AmbientArt): AmbientConfig = AmbientConfig.preset(art).copy(
        title = current.title, subtitle = current.subtitle, brand = current.brand, tracks = current.tracks,
        playlist = current.playlist, markers = current.markers, gapMs = current.gapMs, autoTracklist = current.autoTracklist,
        audioUri = current.audioUri, highlight = current.highlight, activeColor = current.activeColor,
        inactiveOpacity = current.inactiveOpacity, highlightGlow = current.highlightGlow, highlightSpeed = current.highlightSpeed,
        artistName = current.artistName.ifBlank { AmbientConfig.preset(art).artistName },
        artistKicker = current.artistKicker.ifBlank { AmbientConfig.preset(art).artistKicker }
    ).let { next -> // keep the artist photo the user picked when switching to another artist layout
        val photo = current.elements.firstOrNull { it.id == AmbientChristmas.ARTIST_PHOTO }?.asset
        if (photo == null || !photo.startsWith("content:")) next
        else next.copy(elements = next.elements.map { if (it.id == AmbientChristmas.ARTIST_PHOTO) it.copy(asset = photo) else it })
    }

    /** Empty layered scene: plain gradient, light snow, the user's texts and music. */
    fun blank(current: AmbientConfig): AmbientConfig = switchTo(current, AmbientArt.SANTA).copy(
        elements = emptyList(), lights = emptyList(), bg = "#1A1424", bgBottom = "#07060B", frame = false,
        particleLayers = listOf(AmbientParticleLayer("snow", AmbientParticleKind.SNOW_FAR, AmbientDepth.BACK, 90, .8f, 1f, 2.2f, opacity = .5f))
    )
}
