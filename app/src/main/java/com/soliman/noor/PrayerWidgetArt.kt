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
        // Before fajr no prayer of this day has come in yet, so there is no current prayer and the
        // first chip has nothing to say: it is left empty rather than naming last night's isha.
        val hasCurrent=f.currentKey.isNotEmpty()
        val labels= if(!hasCurrent) listOf("","في الوقت","جماعة","في المسجد")
            else listOf(if(logged==Tracker.PRAYED) "تم إتمام ${f.currentLabel} ✓" else "تم إتمام ${f.currentLabel}","في الوقت","جماعة","في المسجد")
        var ax=0f
        labels.forEachIndexed { i,label ->
            val aw=w*(if(i==0).4f else .2f)
            if(!(i==0 && !hasCurrent)) {
                val r=RectF(maxOf(ax+3f*sx,dx),topHero+.80f*hw,minOf(ax+aw-3f*sx,w-dx),topHero+.94f*hw)
                box(r,8f*sp,if(i==0||logged==i)0x4669CBAB else 0x175EAAA1,if(i==0)edge else 0)
                words(label,r.centerX(),r.centerY()+3f*sp,8.2f*sp,if(i==0)ink else dim,i==0,Paint.Align.CENTER,r.width()-4f)
            }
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
    /** The five prayers, drawn here in the app: no borrowed artwork, nothing to attribute. Each is
     *  a 20x20 stroke figure so the five read as one family at card size. */
    private fun prayerIcon(c: Canvas, x: Float, y: Float, r: Float, key: String, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 1.45f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        c.save(); c.translate(x, y); c.scale(r / 10f, r / 10f)
        fun line(a: Float, b: Float, d: Float, e: Float) = c.drawLine(a, b, d, e, p)
        fun dot(cx: Float, cy: Float, rr: Float) {
            val fill = Paint(p).apply { style = Paint.Style.FILL }; c.drawCircle(cx, cy, rr, fill)
        }
        fun crescent(dx: Float, dy: Float, s: Float) {
            c.save(); c.translate(dx, dy); c.scale(s, s)
            val path = Path().apply {
                moveTo(1.6f, -7.4f)
                cubicTo(-5.2f, -8.6f, -9.4f, -1.4f, -6.6f, 4.2f)
                cubicTo(-4.0f, 9.4f, 3.2f, 9.2f, 6.2f, 4.0f)
                cubicTo(0.4f, 6.4f, -3.0f, -1.0f, 1.6f, -7.4f)
                close()
            }
            c.drawPath(path, p); c.restore()
        }
        fun rays(from: Float, to: Float, inner: Float, outer: Float, count: Int) {
            for (i in 0 until count) {
                val a = Math.toRadians((from + (to - from) * i / (count - 1).toFloat()).toDouble())
                line((inner * Math.cos(a)).toFloat(), (inner * Math.sin(a)).toFloat(),
                     (outer * Math.cos(a)).toFloat(), (outer * Math.sin(a)).toFloat())
            }
        }
        when (key) {
            // Before sunrise: the crescent low over the horizon with the dawn star.
            "fajr" -> {
                crescent(-0.6f, -3.4f, 0.82f)
                dot(6.6f, -5.6f, 1.15f)
                line(-8.4f, 5.6f, 8.4f, 5.6f)
                line(-5.0f, 8.4f, 5.0f, 8.4f)
            }
            // Noon: the sun at its height, rays all round.
            "dhuhr" -> {
                c.drawCircle(0f, 0f, 3.9f, p)
                rays(-90f, 270f, 6.0f, 8.4f, 8)
            }
            // Afternoon: the sun already low, its rays longer on one side.
            "asr" -> {
                c.drawCircle(0f, -1.2f, 3.5f, p)
                rays(-180f, 0f, 5.4f, 7.6f, 5)
                rays(10f, 80f, 5.4f, 7.2f, 2)
                line(-8.4f, 6.2f, 8.4f, 6.2f)
            }
            // Sunset: the sun going under the horizon, a ray still up.
            "maghrib" -> {
                c.save(); c.clipRect(-10f, -10f, 10f, 2.2f)
                c.drawCircle(0f, 2.2f, 4.0f, p); c.restore()
                rays(-160f, -20f, 5.6f, 8.2f, 4)
                line(-8.4f, 2.2f, 8.4f, 2.2f)
                line(0f, 4.6f, 0f, 8.6f); line(-2.4f, 6.4f, 0f, 8.8f); line(2.4f, 6.4f, 0f, 8.8f)
            }
            // Night: the crescent with two stars.
            "isha" -> {
                crescent(-1.2f, 0.6f, 0.94f)
                dot(6.2f, -6.0f, 1.05f); dot(7.4f, 2.6f, 0.75f)
            }
        }
        c.restore()
    }

    /** The small card: the prayer coming up, its time, and a countdown the launcher keeps ticking
     *  itself. A short, wide card is a strip: the countdown at one end and the prayer at the other.
     *  A squarer one keeps the stacked card he approved. clockSizeDp is the countdown's text size in
     *  dp, and 0 when the card draws its own words instead of a live Chronometer. */
    fun drawNext(ctx: Context, f: PrayerWidget.Frame, widthDp: Int, heightDp: Int): NextArt {
        val w = widthDp.coerceIn(90, 1200).toFloat()
        val h = heightDp.coerceIn(36, 1200).toFloat()
        return if (w >= h * 1.7f) strip(ctx, f, w, h) else stacked(ctx, f, w, h)
    }

    /** The card's bitmap plus the size and inset of the countdown the launcher draws over it. */
    data class NextArt(val bitmap: Bitmap, val clockSizeDp: Float, val clockPadDp: Float)

    /** The card the reference asks for, at the size the launcher gives it: the ringed crescent on
     *  the start side, the prayer's name as large as the width allows with its time under it in
     *  mint, and the pill holding the hourglass and the live countdown. The «الصلاة القادمة» label
     *  and its dot need a second line, so they come back only when the card is tall enough to
     *  carry one; the words form of the remaining time stays with the big card. */
    private fun strip(ctx: Context, f: PrayerWidget.Frame, w: Float, h: Float): NextArt {
        val density = min(ctx.resources.displayMetrics.density, 740f / maxOf(w, h))
        val bmp = Bitmap.createBitmap((w * density).roundToInt(), (h * density).roundToInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp).apply { scale(bmp.width / w, bmp.height / h) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        val bold = requireNotNull(ResourcesCompat.getFont(ctx, R.font.cairo_bold))
        val normal = requireNotNull(ResourcesCompat.getFont(ctx, R.font.cairo_regular))

        val radius = (h * .26f).coerceIn(7f, 26f)
        val bg = RectF(.5f, .5f, w - .5f, h - .5f)
        p.shader = LinearGradient(0f, 0f, w, h,
            intArrayOf(0xFF17333C.toInt(), 0xFF1E2A38.toInt(), 0xFF16233A.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(bg, radius, radius, p)
        p.shader = null
        c.save()
        c.clipPath(Path().apply { addRoundRect(bg, radius, radius, Path.Direction.CW) })
        p.shader = RadialGradient(w * .16f, h * .10f, w * .55f,
            intArrayOf(0x2E5C502D, 0x005C502D), null, Shader.TileMode.CLAMP)
        c.drawRect(bg, p)
        p.shader = null
        c.restore()
        p.style = Paint.Style.STROKE; p.strokeWidth = .7f; p.color = edge
        c.drawRoundRect(bg, radius, radius, p)
        p.style = Paint.Style.FILL

        fun measure(text: String, size: Float, tf: Typeface): Float {
            p.shader = null; p.typeface = tf; p.textSize = size
            return p.measureText(text)
        }

        fun words(text: String, x: Float, y: Float, size: Float, color: Int, tf: Typeface, max: Float) {
            p.shader = null; p.style = Paint.Style.FILL; p.typeface = tf
            p.color = color; p.textSize = size; p.textAlign = Paint.Align.LEFT
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, TextPaint(p), max.roundToInt().coerceAtLeast(1))
                .setIncludePad(false).setMaxLines(1).setEllipsize(TextUtils.TruncateAt.END)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
            c.save(); c.translate(x - layout.getLineRight(0), y - layout.getLineBaseline(0)); layout.draw(c); c.restore()
        }

        val pad = (h * .11f).coerceIn(3.5f, 8f)
        val clockSize = (h * .19f).coerceIn(7f, 13f)
        val pillH = (h * .42f).coerceIn(13f, 26f)
        val hourglass = (pillH * .50f).coerceIn(4.5f, 10f)
        val inset = pad * .35f
        val hourGap = (h * .04f).coerceIn(1.2f, 3f)
        // Room for the widest the launcher's clock can get (an hour count in double figures), so the
        // ticking digits never run past the pill they sit in.
        val digits = measure("10:59:59", clockSize, bold)
        val pillW = inset + hourglass + hourGap + digits + pad * .55f
        val mid = h / 2f

        // The pill: a soft translucent lozenge with the hourglass at its start, the digits over it.
        val pill = RectF(pad, mid - pillH / 2f, pad + pillW, mid + pillH / 2f)
        p.shader = null; p.style = Paint.Style.FILL; p.color = 0x1FF5FEFC
        c.drawRoundRect(pill, pillH / 2f, pillH / 2f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = .8f; p.color = 0x40F8D785
        c.drawRoundRect(pill, pillH / 2f, pillH / 2f, p)
        p.style = Paint.Style.FILL
        hourglassIcon(c, pill.left + inset + hourglass / 2f, mid, hourglass / 2f, gold)

        // The ringed crescent on the start side: an open ring with the prayer's own icon inside it.
        val ringR = (h * .24f).coerceIn(7f, 15f)
        val ringCx = w - pad - ringR
        p.style = Paint.Style.STROKE
        p.strokeWidth = (h * .035f).coerceIn(.9f, 2.2f)
        p.strokeCap = Paint.Cap.ROUND
        p.color = mint
        c.drawArc(RectF(ringCx - ringR, mid - ringR, ringCx + ringR, mid + ringR), 320f, 300f, false, p)
        p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
        prayerIcon(c, ringCx, mid, ringR * .60f, f.cards.firstOrNull { it.isNext }?.key ?: "", mint)

        // What sits between the two: the prayer, then its time. Each drops out rather than crowd.
        val gap = (h * .07f).coerceIn(2f, 6f)
        val left = pad + pillW + gap
        val right = ringCx - ringR - gap
        val avail = (right - left).coerceAtLeast(1f)
        val key = f.cards.firstOrNull { it.isNext }?.key ?: ""
        val label = "الصلاة القادمة"
        val labelSize = (h * .17f).coerceIn(6f, 11f)
        val wantLabel = h >= 52f && avail >= measure(label, labelSize, normal) + h * .12f

        val nameSize = (h * .30f).coerceIn(8f, 20f)
        // The name is sized to the width it has; the word «صلاة» joins it only when it still fits
        // at that size, so a long name never shrinks to make room for a word it did not need.
        var size = nameSize
        while (size > h * .20f && measure(f.nextName, size, bold) > avail) size -= .5f
        val withWord = "صلاة ${f.nextName}"
        val shown = if (measure(withWord, size, bold) <= avail) withWord else f.nextName
        val timeSize = (h * .20f).coerceIn(6.5f, 12f)
        val showTime = avail >= measure(f.nextTime, timeSize, bold)

        val nameBaseline = if (wantLabel) h * .53f else if (showTime) h * .47f else mid + size * .36f
        val timeBaseline = nameBaseline + timeSize * 1.35f

        if (wantLabel) {
            val line = nameBaseline - size * .95f
            p.style = Paint.Style.FILL; p.color = mint
            c.drawCircle(right - labelSize * .34f, line - labelSize * .22f, labelSize * .22f, p)
            words(label, right - labelSize * 1.1f, line, labelSize, dim, normal, avail - labelSize * 1.1f)
        }
        words(shown, right, nameBaseline, size, ink, bold, avail)
        if (showTime) words(f.nextTime, right, timeBaseline, timeSize, mint, bold, avail)

        // The countdown starts right after the hourglass; its size is what the launcher paints.
        return NextArt(bmp, clockSize, pad + inset + hourglass + hourGap)
    }

    /** The hourglass from the reference's pill: two triangles meeting at the waist, in gold. */
    private fun hourglassIcon(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = (r * .26f).coerceIn(.7f, 1.6f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val w = r * .78f
        val top = y - r
        val bottom = y + r
        c.drawLine(x - w, top, x + w, top, p)
        c.drawLine(x - w, bottom, x + w, bottom, p)
        val path = Path().apply {
            moveTo(x - w * .82f, top)
            lineTo(x + w * .82f, top)
            lineTo(x, y)
            close()
            moveTo(x - w * .82f, bottom)
            lineTo(x + w * .82f, bottom)
            lineTo(x, y)
            close()
        }
        c.drawPath(path, p)
    }

    /** The stacked card: label, icon, prayer, its time, the words for how long is left and the bar
     *  of the stretch. No Chronometer: this one draws its own countdown words. */
    private fun stacked(ctx: Context, f: PrayerWidget.Frame, w: Float, h: Float): NextArt {
        val density = min(ctx.resources.displayMetrics.density, 740f / maxOf(w, h))
        val bmp = Bitmap.createBitmap((w * density).roundToInt(), (h * density).roundToInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp).apply { scale(bmp.width / w, bmp.height / h) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        val bold = requireNotNull(ResourcesCompat.getFont(ctx, R.font.cairo_bold))
        val normal = requireNotNull(ResourcesCompat.getFont(ctx, R.font.cairo_regular))
        fun box(r: RectF, radius: Float, fill: Int, border: Int = 0) {
            p.shader = null; p.style = Paint.Style.FILL; p.color = fill; c.drawRoundRect(r, radius, radius, p)
            if (border != 0) { p.style = Paint.Style.STROKE; p.strokeWidth = .7f; p.color = border
                c.drawRoundRect(r, radius, radius, p); p.style = Paint.Style.FILL }
        }
        fun words(text: String, x: Float, y: Float, size: Float, color: Int, weight: Boolean = false,
                  align: Paint.Align = Paint.Align.RIGHT, max: Float = w * .9f) {
            p.shader = null; p.style = Paint.Style.FILL; p.typeface = if (weight) bold else normal
            p.color = color; p.textSize = size; p.textAlign = Paint.Align.LEFT
            val textPaint = TextPaint(p)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, max.roundToInt().coerceAtLeast(1))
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
        val s = min(w, h) / 150f
        val radius = 16f * min(1.4f, w / 130f)
        val bg = RectF(.5f, .5f, w - .5f, h - .5f)
        p.shader = LinearGradient(0f, 0f, w, h,
            intArrayOf(0xFF17333C.toInt(), 0xFF1E2A38.toInt(), 0xFF16233A.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(bg, radius, radius, p); p.shader = null
        val outline = Path().apply { addRoundRect(bg, radius, radius, Path.Direction.CW) }
        c.save(); c.clipPath(outline)
        p.shader = RadialGradient(w * .82f, h * .12f, w * .9f,
            intArrayOf(0x4A5C502D, 0x005C502D), null, Shader.TileMode.CLAMP)
        c.drawRect(bg, p); p.shader = null
        p.color = 0x16DFDFC7; p.style = Paint.Style.STROKE; p.strokeWidth = .5f * s
        for (k in 0..2) {
            val x = w * (.62f + .17f * k); val y = h * .17f; val q = 9f * s
            c.save(); c.rotate(45f, x, y); c.drawRect(x - q, y - q, x + q, y + q, p); c.restore()
        }
        c.restore()
        box(bg, radius, 0, edge)

        val pad = w * .085f
        words("الصلاة القادمة", w - pad, h * .205f, 9.4f * s, dim, false, Paint.Align.RIGHT, w - 2 * pad)
        // The icon gets its own corner on the header line, so the prayer name below it can use the
        // full width of the card instead of being squeezed against the drawing. It wears the same
        // open ring the small card gives it, so the two cards read as one family.
        val iconR = 11.5f * s
        p.style = Paint.Style.STROKE
        p.strokeWidth = (.95f * s).coerceAtLeast(.6f)
        p.strokeCap = Paint.Cap.ROUND
        p.color = mint
        c.drawArc(RectF(pad, h * .225f - iconR, pad + iconR * 2f, h * .225f + iconR), 320f, 300f, false, p)
        p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
        prayerIcon(c, pad + iconR, h * .225f, 6.8f * s,
            f.cards.firstOrNull { it.isNext }?.key ?: "", mint)
        words("صلاة ${f.nextName}", w - pad, h * .47f, 17f * s, ink, true, Paint.Align.RIGHT, w - 2 * pad)
        words(f.nextTime, w - pad, h * .645f, 11.5f * s, mint, true, Paint.Align.RIGHT, w - 2 * pad)

        val pill = RectF(pad, h * .72f, w - pad, h * .895f)
        box(pill, pill.height() / 2f, 0x2E6EE8B2)
        p.typeface = bold; p.textSize = 10.2f * s
        val remainingW = p.measureText(f.remaining)
        hourglassIcon(c, pill.centerX() - remainingW / 2f - 7.5f * s, pill.centerY(), 4.4f * s, gold)
        words(f.remaining, pill.centerX() + 4.5f * s, pill.centerY() + 3.1f * s, 10.2f * s, gold, true,
            Paint.Align.CENTER, pill.width() - 6f * s)

        val track = RectF(pad, h - 4.5f * s, w - pad, h - 2.2f * s)
        box(track, 2f * s, 0x386D8890)
        val fraction = if (f.span <= 0) 0f else (f.elapsed.toFloat() / f.span).coerceIn(0f, 1f)
        if (fraction > 0) {
            p.shader = LinearGradient(track.left, 0f, track.left + fraction * track.width(), 0f, mint, gold, Shader.TileMode.CLAMP)
            c.drawRoundRect(track.left, track.top, track.left + fraction * track.width(), track.bottom, 2f * s, 2f * s, p)
            p.shader = null
        }
        return NextArt(bmp, 0f, 0f)
    }

    /** The 1x1 card: an open ring with a bead that walks the arc as the stretch passes, the time
     *  left in hours and minutes inside it, the prayer's own time under a hairline, and its name
     *  under the ring. The ring and the bead move once a minute, on the same tick and the same
     *  prayer-time alarm the other cards use: the launcher can only animate text by itself (a
     *  Chronometer), never an arc, so a per-second ring would mean our code repainting every
     *  second. Hours and minutes are the finest unit this card shows anyway. */
    fun drawRing(ctx: Context, f: PrayerWidget.Frame, widthDp: Int, heightDp: Int): Bitmap {
        val w = widthDp.coerceIn(40, 300).toFloat()
        val h = heightDp.coerceIn(40, 300).toFloat()
        val density = min(ctx.resources.displayMetrics.density, 740f / maxOf(w, h))
        val bmp = Bitmap.createBitmap((w * density).roundToInt(), (h * density).roundToInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp).apply { scale(bmp.width / w, bmp.height / h) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        val bold = requireNotNull(ResourcesCompat.getFont(ctx, R.font.cairo_bold))

        fun words(text: String, x: Float, y: Float, size: Float, color: Int, max: Float) {
            p.shader = null; p.style = Paint.Style.FILL; p.typeface = bold
            p.color = color; p.textSize = size; p.textAlign = Paint.Align.LEFT
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, TextPaint(p), max.roundToInt().coerceAtLeast(1))
                .setIncludePad(false).setMaxLines(1).setEllipsize(TextUtils.TruncateAt.END)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            c.save(); c.translate(x - layout.width / 2f, y - layout.getLineBaseline(0)); layout.draw(c); c.restore()
        }
        fun fit(text: String, size: Float, max: Float): Float {
            p.typeface = bold; p.textSize = size
            val m = p.measureText(text)
            return if (m <= max || m <= 0f) size else size * max / m
        }

        val bg = RectF(.5f, .5f, w - .5f, h - .5f)
        val radius = (w * .21f).coerceIn(8f, 22f)
        p.shader = LinearGradient(0f, 0f, w, h,
            intArrayOf(0xFF17333C.toInt(), 0xFF1E2A38.toInt(), 0xFF16233A.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(bg, radius, radius, p)
        p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = .7f; p.color = edge
        c.drawRoundRect(bg, radius, radius, p)

        // The ring, open at the bottom: a dim track, the part already gone in mint, and a bead on
        // the head of the arc. The bead is twice the stroke, which stays a bead and not a blob at
        // one cell because the stroke itself is never thinner than a pixel and a half.
        val pad = (w * .10f).coerceIn(2.5f, 8f)
        val d = min(w - 2 * pad, h * .58f)
        val r = d / 2f
        val cx = w / 2f
        val cy = pad + r + h * .03f
        val stroke = (r * .13f).coerceIn(1.3f, 3.2f)
        val box = RectF(cx - r, cy - r, cx + r, cy + r)
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = stroke
        p.color = 0x336EE8B2
        c.drawArc(box, 120f, 300f, false, p)
        val fraction = if (f.span <= 0) 0f else (f.elapsed.toFloat() / f.span).coerceIn(0f, 1f)
        if (fraction > 0f) { p.color = mint; c.drawArc(box, 120f, 300f * fraction, false, p) }
        val a = Math.toRadians((120f + 300f * fraction).toDouble())
        val bx = cx + r * kotlin.math.cos(a).toFloat()
        val by = cy + r * kotlin.math.sin(a).toFloat()
        p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
        p.color = 0xFF10222B.toInt(); c.drawCircle(bx, by, stroke * 1.6f, p)
        p.color = mint; c.drawCircle(bx, by, stroke * 1.2f, p)
        p.color = 0xFFF5FEFC.toInt(); c.drawCircle(bx, by, stroke * .55f, p)

        val left = ((f.leftMs + 59_999L) / 60_000L).toInt()
        val hh = left / 60
        val mm = left % 60
        // Under an hour the card says the minutes the way the rest of the app does («١٦ د»);
        // from an hour up it is hours and minutes, which is what his reference shows.
        val clock = if (hh > 0) {
            arabicNum(hh) + ":" + (if (mm < 10) "٠" + arabicNum(mm) else arabicNum(mm))
        } else arabicNum(mm) + " د"
        words(clock, cx, cy - r * .04f, fit(clock, r * .66f, r * 1.55f), ink, r * 1.8f)
        p.style = Paint.Style.FILL; p.color = 0x55F5FEFC
        val rule = (h * .008f).coerceIn(.5f, 1.2f)
        c.drawRect(cx - r * .46f, cy + r * .24f, cx + r * .46f, cy + r * .24f + rule, p)
        words(f.nextTime, cx, cy + r * .66f, fit(f.nextTime, r * .36f, r * 1.35f), mint, r * 1.6f)
        val nameSize = (h * .115f).coerceIn(6.5f, 15f)
        words(f.nextName, cx, cy + r + pad + nameSize, fit(f.nextName, nameSize, w - 2 * pad), ink, w - 2 * pad)
        return bmp
    }
}
