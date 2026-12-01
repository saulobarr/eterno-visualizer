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
    SANTA("Santa's Christmas Collection"), FIREPLACE("By the Fireplace"), VILLAGE("Christmas Village")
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
    val frame: Boolean = false
) {
    val layered: Boolean get() = elements.isNotEmpty() || particleLayers.isNotEmpty()

    fun json(): String = JSONObject().apply {
        put("v",2); put("art",art.name); put("effect",effect.name); put("layout",layout.name)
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
            AmbientArt.SANTA, AmbientArt.FIREPLACE, AmbientArt.VILLAGE -> AmbientChristmas.preset(art)
        }
        fun fromJson(raw: String?): AmbientConfig = runCatching {
            val j = JSONObject(raw ?: "{}")
            val a = AmbientArt.values().firstOrNull { it.name == j.optString("art") } ?: AmbientArt.POSTCARD
            val d = preset(a)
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
                frame=j.optBoolean("frame",d.frame)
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
                              sprites: AmbientSpriteSource? = null) : AutoCloseable {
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
    init {
        val b=Canvas(bgBitmap); b.scale(width/w,height/h); background(b)
        val t=Canvas(textBitmap); t.scale(width/w,height/h); if(cfg.showText) text(t)
    }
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
            AmbientArt.SANTA, AmbientArt.FIREPLACE, AmbientArt.VILLAGE -> Unit // drawn as layered elements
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
    private fun fitText(c:Canvas,s:String,x:Float,y:Float,size:Float,maxWidth:Float,col:Int,center:Boolean=false, face:Typeface=typeface()) {
        solid(col);p.typeface=face;p.textSize=size;p.textAlign=if(center) Paint.Align.CENTER else Paint.Align.LEFT
        if(p.measureText(s)>maxWidth) p.textSize=size*maxWidth/p.measureText(s)
        p.setShadowLayer(2f,0f,2f,Color.argb(130,0,0,0));c.drawText(s,x,y,p);p.clearShadowLayer()
    }
    private fun text(c:Canvas) {
        if(cfg.frame) {
            p.shader=null;p.style=Paint.Style.STROKE;p.color=accent
            p.alpha=150;p.strokeWidth=2.2f;c.drawRect(26f,26f,w-26f,h-26f,p)
            p.alpha=90;p.strokeWidth=1f;c.drawRect(36f,36f,w-36f,h-36f,p)
            p.style=Paint.Style.FILL
        }
        c.save();c.translate(cfg.textX*w,cfg.textY*h)
        val custom=cfg.textLeft>=0f && cfg.textRight>cfg.textLeft
        val centered=cfg.layout!=AmbientLayout.EDITORIAL
        val colLeft=if(custom) cfg.textLeft*w else if(centered) 90f else 545f
        val colRight=if(custom) cfg.textRight*w else if(centered) 1510f else 1535f
        val x=if(centered)(colLeft+colRight)/2f else colLeft
        val maxW=colRight-colLeft
        fitText(c,cfg.brand,x,93f,25f,maxW,accent,centered,Typeface.create("sans-serif-medium",0))
        fitText(c,cfg.title,x,226f,112f*cfg.titleScale,maxW,ink,centered)
        fitText(c,cfg.subtitle,x,292f,29f,maxW,accent,centered,Typeface.create("sans-serif-medium",0))
        val left=if(centered)colLeft+90f else x
        line(c,left,328f,if(centered)colRight-90f else colRight-55f,328f,accent,2f,160)
        val names=AmbientText.trackLines(cfg.tracks,cfg.autoNumber)
        if(cfg.listTop>=0f && cfg.listBottom>cfg.listTop) {
            val lx0=if(cfg.listLeft>=0f) cfg.listLeft*w else left
            val lx1=colRight
            val plan=AmbientText.layout(names.size,cfg.listTop*h,cfg.listBottom*h,lx1-lx0,cfg.trackScale)
            val face=Typeface.create("sans-serif-medium",0)
            val single=plan.columns==1 && centered && cfg.listLeft<0f
            // One size for the whole list (never per line), never below the legible minimum;
            // a title that still does not fit is shortened with an ellipsis.
            val avail=plan.columnWidth-22f
            p.typeface=face;p.textSize=plan.size
            var widest=0f
            for(i in 0 until plan.shown) widest=max(widest,p.measureText(names[i]))
            val size=if(widest>avail) max(AmbientText.MIN_SIZE,plan.size*avail/widest) else plan.size
            p.textSize=size
            for(i in 0 until plan.shown) {
                val col=i/plan.rows;val row=i%plan.rows
                val xx=if(single)(lx0+lx1)/2f else lx0+col*plan.columnWidth
                val line=AmbientText.ellipsize(names[i],avail) { p.measureText(it) }
                fitText(c,line,xx,cfg.listTop*h+plan.size+row*plan.spacing,size,avail,ink,single,face)
            }
            c.restore();return
        }
        // Fit the full list rather than silently dropping titles; long lists use columns.
        val columns=if(cfg.layout==AmbientLayout.SPLIT || names.size>10)2 else 1
        val rows=max(1,(names.size+columns-1)/columns)
        val space=min(53f,465f/rows)
        val textSize=min(40f*cfg.trackScale,space*.83f)
        val cw=(if(centered)maxW-180f else maxW-50f)/columns
        names.forEachIndexed { i,s ->
            val col=i/rows;val row=i%rows;val xx=left+col*cw
            fitText(c,s,if(centered&&columns==1)w*.5f else xx,385f+row*space,textSize,cw-25,ink,centered&&columns==1,Typeface.create("sans-serif-medium",0))
        }
        c.restore()
    }
    fun draw(c:Canvas, timeSeconds:Double) {
        solid(Color.WHITE);c.drawBitmap(bgBitmap,0f,0f,p)
        val comp=compositor
        if(comp!=null) {
            c.save();c.scale(width/w,height/h);comp.drawScene(c,timeSeconds);c.restore()
            solid(Color.WHITE);c.drawBitmap(comp.overlay,0f,0f,p)
            c.drawBitmap(textBitmap,0f,0f,p)
            c.save();c.scale(width/w,height/h);comp.drawFront(c,timeSeconds);c.restore()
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
        c.restore();solid(Color.WHITE);c.drawBitmap(textBitmap,0f,0f,p)
    }
    override fun close(){bgBitmap.recycle();textBitmap.recycle();compositor?.close()}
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
    fun trackLines(raw: String, autoNumber: Boolean): List<String> {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (!autoNumber) return lines
        return lines.mapIndexed { i, s -> if (numbered.containsMatchIn(s)) s else "%02d  %s".format(i + 1, s) }
    }
}
