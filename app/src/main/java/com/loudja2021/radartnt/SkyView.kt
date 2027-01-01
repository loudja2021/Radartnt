package com.loudja2021.radartnt

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class SkyView(c: Context) : View(c) {

    // كل قمر: [الاتجاه, الارتفاع, الرقم, النوع, قوة الإشارة, مستعمل 1/0]
    var sats: List<FloatArray> = emptyList()
    var heading = 0f
    var qiblaAz = -1f
    var rotateWithCompass = false

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun angle(az: Float): Float {
        return if (rotateWithCompass) az - heading else az
    }

    override fun onDraw(cv: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val rad = minOf(cx, cy) - 50f

        // الحلقات: 0 و30 و60 درجة ارتفاع
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        p.color = Color.rgb(0, 120, 0)
        for (k in 1..3) cv.drawCircle(cx, cy, rad * k / 3, p)
        cv.drawLine(cx - rad, cy, cx + rad, cy, p)
        cv.drawLine(cx, cy - rad, cx, cy + rad, p)

        // أرقام الحلقات
        p.style = Paint.Style.FILL
        p.textSize = 24f
        p.color = Color.rgb(0, 160, 0)
        cv.drawText("60", cx + 6, cy - rad / 3 + 24, p)
        cv.drawText("30", cx + 6, cy - rad * 2 / 3 + 24, p)
        cv.drawText("0", cx + 6, cy - rad + 24, p)

        // الجهات الأربع
        p.textSize = 36f
        val cardinals = arrayOf("N" to 0f, "E" to 90f, "S" to 180f, "W" to 270f)
        for ((label, az) in cardinals) {
            val t = Math.toRadians(angle(az).toDouble())
            val x = cx + ((rad + 28) * sin(t)).toFloat()
            val y = cy - ((rad + 28) * cos(t)).toFloat()
            p.color = if (label == "N") Color.RED else Color.GREEN
            cv.drawText(label, x - 12, y + 12, p)
        }

        // سهم اتجاه الهاتف
        val ht = Math.toRadians(angle(heading).toDouble())
        p.color = Color.YELLOW
        p.strokeWidth = 5f
        p.style = Paint.Style.STROKE
        cv.drawLine(cx, cy, cx + (rad * sin(ht)).toFloat(), cy - (rad * cos(ht)).toFloat(), p)
        p.style = Paint.Style.FILL

        // علامة القبلة على الحافة
        if (qiblaAz >= 0) {
            val qt = Math.toRadians(angle(qiblaAz).toDouble())
            val qx = cx + (rad * sin(qt)).toFloat()
            val qy = cy - (rad * cos(qt)).toFloat()
            p.color = Color.rgb(255, 215, 0)
            cv.drawCircle(qx, qy, 16f, p)
            p.color = Color.BLACK
            p.textSize = 24f
            cv.drawText("ق", qx - 8, qy + 8, p)
        }

        // الأقمار: غير اللي عندهم إشارة
        for (a in sats) {
            val cn0 = if (a.size > 4) a[4] else 0f
            if (cn0 <= 0f) continue

            val r = rad * (90f - a[1]) / 90f
            val t = Math.toRadians(angle(a[0]).toDouble())
            val x = cx + (r * sin(t)).toFloat()
            val y = cy - (r * cos(t)).toFloat()
            val type = a[3].toInt()
            val svid = a[2].toInt()
            val used = a.size > 5 && a[5] > 0.5f

            val dotR = when {
                cn0 >= 35 -> 13f
                cn0 >= 28 -> 11f
                cn0 >= 20 -> 9f
                else -> 7f
            }

            // اللون دايما لون المنظومة، والمستعمل عندو حلقة بيضاء
            p.color = SatInfo.colorInt(type, svid)
            cv.drawCircle(x, y, dotR, p)
            if (used) {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2f
                p.color = Color.WHITE
                cv.drawCircle(x, y, dotR, p)
                p.style = Paint.Style.FILL
            }

            p.color = SatInfo.colorInt(type, svid)
            p.textSize = 24f
            cv.drawText(SatInfo.short(type, svid), x + dotR + 3, y + 8, p)
        }
    }
}
