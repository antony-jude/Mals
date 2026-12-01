package com.mals.assistant
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import kotlin.math.*

class OrbView(context: Context) : View(context) {
    var state = "idle"
        set(value) { field = value; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val x = width / 2f; val y = height / 2f
        if (x <= 0 || y <= 0) return
        val t = SystemClock.uptimeMillis() / 1000.0
        val r = min(x,y) * (.62f + .045f * sin(t * 2).toFloat())
        val color = when(state) { "listening" -> Color.rgb(95,245,188); "thinking" -> Color.rgb(179,126,255); "speaking" -> Color.rgb(255,144,215); else -> Color.rgb(66,210,255) }
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(x,y,r*1.55f,intArrayOf(color, color and 0x66ffffff,Color.TRANSPARENT),floatArrayOf(0f,.55f,1f),Shader.TileMode.CLAMP)
        canvas.drawCircle(x,y,r*1.55f,paint)
        paint.shader = RadialGradient(x-r*.2f,y-r*.3f,r,intArrayOf(Color.WHITE,color,Color.rgb(9,30,65)),floatArrayOf(0f,.26f,1f),Shader.TileMode.CLAMP)
        canvas.drawCircle(x,y,r*.77f,paint)
        paint.shader = null; paint.style = Paint.Style.STROKE; paint.strokeWidth = max(1f,r*.035f); paint.color = color
        for(i in 0..2) { val rr = r*(.95f+i*.13f); canvas.drawArc(x-rr,y-rr,x+rr,y+rr,(t*45*(i+1)).toFloat()%360,110f,false,paint) }
        paint.style = Paint.Style.FILL; paint.color = Color.WHITE
        for(i in -1..1 step 2) canvas.drawOval(x+i*r*.24f-r*.065f,y-r*.055f,x+i*r*.24f+r*.065f,y+r*.055f,paint)
        if (isShown) postInvalidateDelayed(40)
    }
}
