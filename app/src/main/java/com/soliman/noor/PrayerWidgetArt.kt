package com.soliman.noor

import android.content.Context
import android.graphics.*
import android.text.TextUtils
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.StaticLayout
import android.text.Layout
import androidx.core.content.res.ResourcesCompat
import kotlin.math.min
import kotlin.math.roundToInt

/** Draw Cairo glyphs in Noor, never in the launcher. The only launcher text is the live clock. */
internal object PrayerWidgetArt {
    data class Art(val bitmap: Bitmap, val clockSizeDp: Float)
    private val ink = Color.rgb(245, 254, 252)
    private val dim = Color.rgb(176, 201, 204)
    private val mint = Color.rgb(110, 232, 178)
    private val gold = Color.rgb(248, 215, 133)
    private val edge = 0x47C4DEDC

    fun draw(ctx: Context, f: PrayerWidget.Frame, widthDp: Int, heightDp: Int, compact: Boolean,
        cairo: Boolean = true): Art {
        val w = widthDp.coerceIn(140, 1200).toFloat()
        val h = heightDp.coerceIn(100, 1200).toFloat()
        val density = min(ctx.resources.displayMetrics.density, 740f / maxOf(w, h))
        val bmp = Bitmap.createBitmap((w * density).roundToInt(), (h * density).roundToInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp).apply { scale(bmp.width / w, bmp.height / h) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        val bold = if (cairo) requireNotNull(ResourcesCompat.getFont(ctx, R.font.cairo_bold)) else Typeface.DEFAULT_BOLD
        val normal = if (cairo) requireNotNull(ResourcesCompat.getFont(ctx, R.font.cairo_regular)) else Typeface.DEFAULT
        fun box(r: RectF, radius: Float, fill: Int, border: Int = 0) {
            p.shader = null; p.style = Paint.Style.FILL; p.color = fill; c.drawRoundRect(r, radius, radius, p)
            if (border != 0) { p.style = Paint.Style.STROKE; p.strokeWidth = .7f; p.color = border
                c.drawRoundRect(r, radius, radius, p); p.style = Paint.Style.FILL }
        }
        fun words(text: String, x: Float, y: Float, size: Float, color: Int, weight: Boolean = false,
            align: Paint.Align = Paint.Align.RIGHT, max: Float = w * .86f) {
            p.shader = null; p.style = Paint.Style.FILL; p.typeface = if (weight) bold else normal
            p.color = color; p.textSize = size; p.textAlign = Paint.Align.LEFT
            val textPaint = TextPaint(p)
            val available = max.roundToInt().coerceAtLeast(1)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, available)
                .setIncludePad(false).setMaxLines(1).setEllipsize(TextUtils.TruncateAt.END)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
            val move = when (align) {
                Paint.Align.LEFT -> layout.getLineLeft(0)
                Paint.Align.CENTER -> (layout.getLineLeft(0) + layout.getLineRight(0)) / 2f
                else -> layout.getLineRight(0)
            }
            c.save(); c.translate(x - move, y - layout.getLineBaseline(0)); layout.draw(c); c.restore()
        }
        val sx = w / 320f
        val sp = min(sx, if (compact) h / 140f else h / 255f).coerceAtMost(1.85f)
        val radius = 15f * min(1.5f, sx)
        val bg = RectF(.5f,.5f,w-.5f,h-.5f)
        p.shader = LinearGradient(0f,0f,w,h,intArrayOf(0xFF183A43.toInt(),0xFF202B39.toInt(),0xFF182636.toInt()),null,Shader.TileMode.CLAMP)
        c.drawRoundRect(bg,radius,radius,p)
        val outline = Path().apply { addRoundRect(bg,radius,radius,Path.Direction.CW) }
        c.save(); c.clipPath(outline)
        p.shader = RadialGradient(.93f*w,.10f*h,.62f*w,intArrayOf(0x535C502D,0x005C502D),null,Shader.TileMode.CLAMP)
        c.drawRect(bg,p); p.shader=null
        // Repeating eight-point petals behind the header, taken from the reference's geometry.
        p.color=0x18DFDFC7; p.style=Paint.Style.STROKE; p.strokeWidth=.55f*sp
        for (j in 0..1) for (k in 0..3) for (ring in 0..1) {
            val x=w*(.55f+.125f*k); val y=h*(.065f+.086f*j); val q=(12f+ring*2)*sx
            c.save();c.rotate(45f,x,y);c.drawRect(x-q,y-q,x+q,y+q,p);c.restore();c.drawRect(x-q,y-q,x+q,y+q,p)
        }
        c.restore(); box(bg,radius,0,edge)
        val left = w*.036f; val right=w-left; val topHero=h*(if (compact) .30f else .27f)
        val bottomHero = h*(if (compact) .965f else .60f)
        val dates=f.dates.split(" · ",limit=2)
        if (compact) {
            words(f.dayName,left,h*.145f,22f*sp,ink,true,Paint.Align.LEFT,w*.45f)
            words(dates[0],right,h*.111f,9.7f*sp,dim,max=w*.48f)
            if (dates.size>1) words(dates[1],right,h*.208f,9.7f*sp,dim,max=w*.48f)
        } else {
            words(f.dayName,left,h*.103f,23f*sp,ink,true,Paint.Align.LEFT)
            words(dates[0],left,h*.155f,10.4f*sp,dim,false,Paint.Align.LEFT)
            if (dates.size>1) words(dates[1],left,h*.197f,10.4f*sp,dim,false,Paint.Align.LEFT)
        }
        val cityWidth=((f.city.length*5.9f+15)*sp).coerceAtMost(w*.46f)
        val chip=RectF(left,h*(if(compact).175f else .211f),left+cityWidth,h*(if(compact).269f else .259f))
        box(chip,8f*sp,0x244FE0AE)
        words(f.city,chip.centerX(),chip.centerY()+2.4f*sp,8.5f*sp,mint,true,Paint.Align.CENTER,cityWidth-3f)
        val hero=RectF(left,topHero,right,bottomHero)
        box(hero,11f*sp,0x345D7480,edge)
        val dx=w*.058f; val hw=hero.height()
        words("الصلاة القادمة",dx,topHero+.20f*hw,9.2f*sp,dim,false,Paint.Align.LEFT,w*.37f)
        words("صلاة ${f.nextName}",dx,topHero+.35f*hw,15f*sp,ink,true,Paint.Align.LEFT,w*.36f)
        words(f.nextTime,dx,topHero+.49f*hw,10.1f*sp,dim,false,Paint.Align.LEFT,w*.34f)
        words("متبقي على صلاة ${f.nextName}",w-dx,topHero+.49f*hw,8.5f*sp,dim,max=w*.46f)
        val trackY=topHero+.57f*hw
        val track=RectF(dx,trackY,w-dx,trackY+maxOf(2f,3.3f*sp))
        box(track,3f*sp,0x386D8890)
        val fraction=if(f.span<=0)0f else (f.elapsed.toFloat()/f.span).coerceIn(0f,1f)
        val mark=track.left+fraction*track.width()
        if(fraction>0){ p.shader=LinearGradient(track.left,0f,mark,0f,mint,gold,Shader.TileMode.CLAMP)
            c.drawRoundRect(track.left,track.top,mark,track.bottom,3f*sp,3f*sp,p);p.shader=null }
        box(RectF(mark-.65f,track.top-2f*sp,mark+.65f,track.bottom+2f*sp),sp,ink)
        words(f.percent,w-dx,topHero+.74f*hw,11f*sp,gold,true)
        words(f.remaining,w-dx-29f*sp,topHero+.735f*hw,8.7f*sp,dim,max=w*.69f)
        val logged=Tracker.get(ctx,f.currentDay,f.currentKey)
        val labels=listOf(if(logged==Tracker.PRAYED) "تم إتمام ${f.currentLabel} ✓" else "تم إتمام ${f.currentLabel}","في الوقت","جماعة","في المسجد")
        var ax=0f
        labels.forEachIndexed { i,label ->
            val aw=w*(if(i==0).4f else .2f)
            val r=RectF(maxOf(ax+3f*sx,dx),topHero+.80f*hw,minOf(ax+aw-3f*sx,w-dx),topHero+.94f*hw)
            box(r,8f*sp,if(i==0||logged==i)0x4669CBAB else 0x175EAAA1,if(i==0)edge else 0)
            words(label,r.centerX(),r.centerY()+3f*sp,8.2f*sp,if(i==0)ink else dim,i==0,Paint.Align.CENTER,r.width()-4f)
            ax+=aw
        }
        if(!compact){
            f.cards.forEachIndexed { i,card ->
                val cw=(right-left)/5f
                val r=RectF(right-(i+1)*cw+1.7f*sx,h*.625f,right-i*cw-1.7f*sx,h*.86f)
                val active=card.isNext; val tick=card.marked && !active
                box(r,9f*sp,if(active)0x5A245D60 else if(tick)0x47497376 else 0x355D7480,if(active) mint else edge)
                val iy=r.top+r.height()*.30f; val ir=8f*sp
                prayerIcon(c, r.centerX(), iy, ir, card.key, if(active || tick) mint else dim)
                if (card.key.isNotEmpty()) {
                    val check=RectF(r.right-9f*sp,r.top+3f*sp,r.right-3f*sp,r.top+9f*sp)
                    box(check,2f*sp,if(tick)mint else 0,if(tick)mint else edge)
                    if(tick) words("✓",check.centerX(),check.bottom-1.1f*sp,6.5f*sp,0xFF153A36.toInt(),true,Paint.Align.CENTER)
                }
                words(card.label,r.centerX(),r.top+r.height()*.58f,10.4f*sp,ink,true,Paint.Align.CENTER,r.width()-2f*sx)
                words(card.time,r.centerX(),r.top+r.height()*.74f,8.6f*sp,dim,false,Paint.Align.CENTER,r.width()-2f*sx)
                if(active) words("قادمة",r.centerX(),r.top+r.height()*.91f,7.5f*sp,mint,true,Paint.Align.CENTER)
            }
            val footer=RectF(left,h*.9f,right,h*.973f)
            box(footer,8f*sp,0x355D7480,edge)
            words("صلوات اليوم: ${arabicNum(f.done)}/٥ تمت",right-7f*sx,footer.centerY()+3.7f*sp,10.2f*sp,ink,true)
            for(i in 0..4) {
                val x=left+(7+i*17)*sx
                box(RectF(x,footer.centerY()-1.4f*sp,x+13f*sx,footer.centerY()+1.4f*sp),3f*sp,if(i<f.done)mint else 0x536D8790)
            }
        }
        return Art(bmp,min(w*.099f,hw*.245f))
    }
    private fun prayerIcon(c: Canvas, x: Float, y: Float, r: Float, key: String, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        c.save(); c.translate(x, y); c.scale(r / 10f, r / 10f)
        fun line(a: Float, b: Float, d: Float, e: Float) = c.drawLine(a,b,d,e,p)
        fun moon() {
            val crescent = Path().apply {
                moveTo(2f,-8f); cubicTo(-6f,-10f,-11f,-2f,-8f,4f)
                cubicTo(-5f,10f,3f,11f,7f,6f); cubicTo(0f,8f,-4f,0f,2f,-8f); close()
            }
            c.drawPath(crescent,p)
        }
        when (key) {
            "fajr" -> { c.save(); c.translate(0f,-4f); c.scale(.56f,.56f); moon(); c.restore()
                c.drawArc(-6f,0f,6f,12f,180f,180f,false,p); line(-9f,6f,9f,6f); line(-5f,9f,5f,9f) }
            "dhuhr" -> { c.drawCircle(0f,0f,4.1f,p)
                for(i in 0..7){c.save();c.rotate(i*45f);line(0f,-7f,0f,-9f);c.restore()} }
            "asr" -> { c.drawCircle(0f,0f,8.8f,p); line(0f,-5f,0f,0f); line(0f,0f,4.8f,2.9f) }
            "maghrib" -> { c.drawArc(-6f,-7f,6f,5f,180f,180f,false,p); line(-9f,-1f,9f,-1f)
                line(0f,2f,0f,8f);line(-3f,5f,0f,8f);line(3f,5f,0f,8f) }
            "isha" -> { moon(); line(6f,-7f,6f,-2f); line(3.5f,-4.5f,8.5f,-4.5f) }
        }
        c.restore()
    }

}
