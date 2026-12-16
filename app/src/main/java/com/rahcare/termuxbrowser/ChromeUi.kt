package com.rahcare.termuxbrowser

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView

/** Chrome (Android, Material 3) চেহারা: রং, আইকন, তিন-ডট মেনু। রং/মাপ আসল Chrome-এর স্ক্রিনশট থেকে মাপা। */
object ChromeUi {
    val SURFACE = Color.parseColor("#F9F9F9")
    val CONTAINER = Color.parseColor("#E8E8E8")
    val PRIMARY = Color.parseColor("#0E6D35")
    val ON_SURFACE = Color.parseColor("#1B1B1B")
    val ON_VAR = Color.parseColor("#474747")
    val DIVIDER = Color.parseColor("#DBDBDB")
    val TAB_CARD = Color.parseColor("#E2E2E2")
    val PILL_TONAL = Color.parseColor("#C8D5CC")
    val CHIP_SEL = Color.parseColor("#D2E8D3")
    val FAV_BG = Color.parseColor("#F3F3F3")
    val DISABLED = Color.parseColor("#C6C6C6")

    // Material আইকন (24x24 ভিউপোর্ট)
    const val HOME = "M12,5.69l5,4.5V18h-2v-6H9v6H7v-7.81l5,-4.5M12,3L2,12h3v8h6v-6h2v6h6v-8h3L12,3z"
    const val ADD = "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z"
    const val CLOSE = "M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,13.41z"
    const val LOCK = "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2zM9,6c0,-1.66 1.34,-3 3,-3s3,1.34 3,3v2H9V6zM12,17c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2z"
    const val WARN = "M1,21h22L12,2 1,21zM13,18h-2v-2h2v2zM13,14h-2v-4h2v4z"
    const val DOWNLOAD_DONE = "M5,18h14v2H5v-2zM9.6,15.3L5,10.7l1.4,-1.4 3.2,3.2 8,-8L19,5.9l-9.4,9.4z"
    const val FIND = "M20,19.59V8l-6,-6H6c-1.1,0 -1.99,0.9 -1.99,2L4,20c0,1.1 0.89,2 1.99,2H18c0.45,0 0.85,-0.15 1.19,-0.4l-4.43,-4.43c-0.8,0.52 -1.74,0.83 -2.76,0.83 -2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5c0,1.02 -0.31,1.96 -0.83,2.75L20,19.59zM9,13c0,1.66 1.34,3 3,3s3,-1.34 3,-3 -1.34,-3 -3,-3 -3,1.34 -3,3z"
    const val DESKTOP = "M21,2H3C1.9,2 1,2.9 1,4v12c0,1.1 0.9,2 2,2h7v2H8v2h8v-2h-2v-2h7c1.1,0 2,-0.9 2,-2V4C23,2.9 22.1,2 21,2zM21,16H3V4h18V16z"
    const val MORE = "M12,8c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2 -2,0.9 -2,2 0.9,2 2,2zM12,10c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2zM12,16c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2z"
    const val TUNE = "M3,17v2h6v-2H3zM3,5v2h10V5H3zM13,21v-2h8v-2h-8v-2h-2v6h2zM7,9v2H3v2h4v2h2V9H7zM21,13v-2H11v2h10zM15,9h2V7h4V5h-4V3h-2v6z"
    const val FORWARD = "M12,4l-1.41,1.41L16.17,11H4v2h12.17l-5.58,5.59L12,20l8,-8z"
    const val REFRESH = "M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z"
    const val STAR = "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z"
    const val STAR_BORDER = "M22,9.24l-7.19,-0.62L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21 12,17.27 18.18,21l-1.63,-7.03L22,9.24zM12,15.4l-3.76,2.27 1,-4.28 -3.32,-2.88 4.38,-0.38L12,6.1l1.71,4.04 4.38,0.38 -3.32,2.88 1,4.28L12,15.4z"
    const val DOWNLOAD = "M19,9h-4V3H9v6H5l7,7 7,-7zM5,18v2h14v-2H5z"
    const val INFO = "M11,7h2v2h-2zM11,11h2v6h-2zM12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8 8,3.59 8,8 -3.59,8 -8,8z"
    const val ADD_BOX = "M19,3H5C3.9,3 3,3.9 3,5v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V5C21,3.9 20.1,3 19,3zM19,19H5V5h14V19zM13,7h-2v4H7v2h4v4h2v-4h4v-2h-4V7z"
    const val INCOGNITO = "M17.06,13c-1.86,0 -3.42,1.33 -3.82,3.1 -0.95,-0.41 -1.82,-0.3 -2.48,-0.01C10.35,14.31 8.79,13 6.94,13c-2.22,0 -4,1.78 -4,4s1.78,4 4,4c2.02,0 3.66,-1.49 3.94,-3.43 0.34,-0.28 1.06,-0.62 2.24,0.01C13.4,19.51 15.04,21 17.06,21c2.22,0 4,-1.78 4,-4s-1.78,-4 -4,-4zM6.94,19.86c-1.56,0 -2.81,-1.26 -2.81,-2.81s1.26,-2.81 2.81,-2.81 2.81,1.26 2.81,2.81 -1.25,2.81 -2.81,2.81zM17.06,19.86c-1.56,0 -2.81,-1.26 -2.81,-2.81s1.26,-2.81 2.81,-2.81 2.81,1.26 2.81,2.81 -1.26,2.81 -2.81,2.81zM22,10.5H2V12h20v-1.5zM15.5,2.5h-7L7,9.5h10l-1.5,-7z"
    const val HISTORY = "M13,3c-4.97,0 -9,4.03 -9,9L1,12l3.89,3.89 0.07,0.14L9,12L6,12c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 -3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9zM12,8v5l4.28,2.54 0.72,-1.21 -3.5,-2.08L13.5,8L12,8z"
    const val SEARCH = "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 11.99,14 9.5,14z"
    const val SHARE = "M18,16.08c-0.76,0 -1.44,0.3 -1.96,0.77L8.91,12.7c0.05,-0.23 0.09,-0.46 0.09,-0.7s-0.04,-0.47 -0.09,-0.7l7.05,-4.11c0.54,0.5 1.25,0.81 2.04,0.81 1.66,0 3,-1.34 3,-3s-1.34,-3 -3,-3 -3,1.34 -3,3c0,0.24 0.04,0.47 0.09,0.7L8.04,9.81C7.5,9.31 6.79,9 6,9c-1.66,0 -3,1.34 -3,3s1.34,3 3,3c0.79,0 1.5,-0.31 2.04,-0.81l7.12,4.16c-0.05,0.21 -0.08,0.43 -0.08,0.65 0,1.61 1.31,2.92 2.92,2.92 1.61,0 2.92,-1.31 2.92,-2.92s-1.31,-2.92 -2.92,-2.92z"
    const val SETTINGS = "M19.14,12.94c0.04,-0.3 0.06,-0.61 0.06,-0.94c0,-0.32 -0.02,-0.64 -0.07,-0.94l2.03,-1.58c0.18,-0.14 0.23,-0.41 0.12,-0.61l-1.92,-3.32c-0.12,-0.22 -0.37,-0.29 -0.59,-0.22l-2.39,0.96c-0.5,-0.38 -1.03,-0.7 -1.62,-0.94L14.4,2.81c-0.04,-0.24 -0.24,-0.41 -0.48,-0.41h-3.84c-0.24,0 -0.43,0.17 -0.47,0.41L9.25,5.35C8.66,5.59 8.12,5.92 7.63,6.29L5.24,5.33c-0.22,-0.08 -0.47,0 -0.59,0.22L2.74,8.87C2.62,9.08 2.66,9.34 2.86,9.48l2.03,1.58C4.84,11.36 4.8,11.69 4.8,12s0.02,0.64 0.07,0.94l-2.03,1.58c-0.18,0.14 -0.23,0.41 -0.12,0.61l1.92,3.32c0.12,0.22 0.37,0.29 0.59,0.22l2.39,-0.96c0.5,0.38 1.03,0.7 1.62,0.94l0.36,2.54c0.05,0.24 0.24,0.41 0.48,0.41h3.84c0.24,0 0.44,-0.17 0.47,-0.41l0.36,-2.54c0.59,-0.24 1.13,-0.56 1.62,-0.94l2.39,0.96c0.22,0.08 0.47,0 0.59,-0.22l1.92,-3.32c0.12,-0.22 0.07,-0.47 -0.12,-0.61L19.14,12.94zM12,15.6c-1.98,0 -3.6,-1.62 -3.6,-3.6s1.62,-3.6 3.6,-3.6s3.6,1.62 3.6,3.6S13.98,15.6 12,15.6z"
    const val RECENT = "M4,6h18V4H4c-1.1,0 -2,0.9 -2,2v11H0v3h14v-3H4V6zM23,8h-6c-0.55,0 -1,0.45 -1,1v10c0,0.55 0.45,1 1,1h6c0.55,0 1,-0.45 1,-1V9c0,-0.55 -0.45,-1 -1,-1zM22,17h-4v-7h4v7z"
    const val TRANSLATE = "M12.87,15.07l-2.54,-2.51 0.03,-0.03c1.74,-1.94 2.98,-4.17 3.71,-6.53H17V4h-7V2H8v2H1v1.99h11.17C11.5,7.92 10.44,9.75 9,11.35 8.07,10.32 7.3,9.19 6.69,8h-2c0.73,1.63 1.73,3.17 2.98,4.56l-5.09,5.02L4,19l5,-5 3.11,3.11 0.76,-2.04zM18.5,10h-2L12,22h2l1.12,-3h4.75L21,22h2l-4.5,-12zM15.88,17l1.62,-4.33L19.12,17h-3.24z"
    const val ADD_TO_HOME = "M18,1.01L8,1c-1.1,0 -2,0.9 -2,2v3h2V5h10v14H8v-1H6v3c0,1.1 0.9,2 2,2h10c1.1,0 2,-0.9 2,-2V3c0,-1.1 -0.9,-1.99 -2,-1.99zM10,15h2V8H5v2h3.59L3,15.59 4.41,17 10,11.41z"
    const val HELP = "M11,18h2v-2h-2v2zM12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8 8,3.59 8,8 -3.59,8 -8,8zM12,6c-2.21,0 -4,1.79 -4,4h2c0,-1.1 0.9,-2 2,-2s2,0.9 2,2c0,2 -3,1.75 -3,5h2c0,-2.25 3,-2.5 3,-5 0,-2.21 -1.79,-4 -4,-4z"
    const val SHIELD = "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12V5l-9,-4zM12,11.99h7c-0.53,4.12 -3.28,7.79 -7,8.94V12H5V6.3l7,-3.11v8.8z"
    const val INFO_OUT = "M11,7h2v2h-2zM11,11h2v6h-2zM12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8 8,3.59 8,8 -3.59,8 -8,8z"
    const val CANCEL = "M12,2C6.47,2 2,6.47 2,12s4.47,10 10,10 10,-4.47 10,-10S17.53,2 12,2zM17,15.59L15.59,17 12,13.41 8.41,17 7,15.59 10.59,12 7,8.41 8.41,7 12,10.59 15.59,7 17,8.41 13.41,12 17,15.59z"
    const val FILE = "M6,2c-1.1,0 -1.99,0.9 -1.99,2L4,20c0,1.1 0.89,2 1.99,2H18c1.1,0 2,-0.9 2,-2V8l-6,-6H6zM13,9V3.5L18.5,9H13z"
    const val AUDIO = "M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7h4V3h-6z"
    const val IMAGE = "M21,19V5c0,-1.1 -0.9,-2 -2,-2H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2zM8.5,13.5l2.5,3.01L14.5,12l4.5,6H5l3.5,-4.5z"
    const val CHECKMARK = "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z"
    const val DELETE = "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM8,9h8v10H8V9zM15.5,4l-1,-1h-5l-1,1H5v2h14V4z"
    const val CHECK_ON = "M19,3H5c-1.11,0 -2,0.9 -2,2v14c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2zM10,17l-5,-5 1.41,-1.41L10,14.17l7.59,-7.59L19,8l-9,9z"
    const val CHECK_OFF = "M19,5v14H5V5h14m0,-2H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2z"

    /** ভেক্টর পাথ আঁকা আইকন */
    class PathIcon(ctx: Context, data: String, var tint: Int, sizeDp: Int = 24) : View(ctx) {
        private var path: Path? = parse(data)
        private fun parse(d: String): Path? = try { androidx.core.graphics.PathParser.createPathFromPathData(d) } catch (_: Throwable) { null }
        fun setPath(d: String) { path = parse(d); invalidate() }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val sz = (sizeDp * ctx.resources.displayMetrics.density).toInt()
        override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(sz, sz) }
        override fun onDraw(c: Canvas) {
            val p = path ?: return
            paint.color = tint
            c.save(); c.scale(width / 24f, height / 24f); c.drawPath(p, paint); c.restore()
        }
    }

    class Btn(val id: Int, val path: String, val enabled: Boolean = true)
    sealed class E {
        class Row(val id: Int, val label: String, val path: String? = null, val emoji: String? = null, val checked: Boolean? = null, val accent: Boolean = false) : E()
        object Sep : E()
        class Head(val text: String) : E()
    }

    /** Chrome-এর তিন-ডট মেনু: ওপরে ডানে ভাসমান কার্ড, ওপরে আইকনের সারি, নিচে ৪৮dp-র সারি */
    fun showMenu(act: Activity, anchor: View, btns: List<Btn>, es: List<E>, pick: (Int) -> Unit) {
        val dm = act.resources.displayMetrics
        fun dp(v: Int) = (v * dm.density).toInt()
        var pw: PopupWindow? = null
        val col = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        val top = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(CONTAINER) }
        for (b in btns) {
            val cell = FrameLayout(act)
            cell.addView(PathIcon(act, b.path, if (b.enabled) ON_VAR else DISABLED), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            if (b.enabled) cell.setOnClickListener { pw?.dismiss(); pick(b.id) }
            top.addView(cell, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        if (btns.isNotEmpty()) col.addView(top, LinearLayout.LayoutParams(-1, dp(48)))
        for (e in es) when (e) {
            is E.Sep -> col.addView(View(act).apply { setBackgroundColor(DIVIDER) },
                LinearLayout.LayoutParams(-1, dp(1)).apply { setMargins(dp(16), dp(5), dp(16), dp(5)) })
            is E.Head -> col.addView(TextView(act).apply {
                text = e.text; textSize = 12f; setTextColor(ON_VAR); typeface = Typeface.DEFAULT_BOLD; setPadding(dp(16), dp(10), dp(16), dp(2))
            })
            is E.Row -> {
                val row = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), 0, dp(16), 0) }
                val tint = if (e.accent) PRIMARY else ON_VAR
                if (e.path != null) row.addView(PathIcon(act, e.path, tint), LinearLayout.LayoutParams(dp(24), dp(24)))
                else row.addView(TextView(act).apply { text = e.emoji ?: "•"; textSize = 17f; gravity = Gravity.CENTER; setTextColor(tint) }, LinearLayout.LayoutParams(dp(24), dp(24)))
                row.addView(TextView(act).apply {
                    text = e.label; textSize = 16f; setTextColor(if (e.accent) PRIMARY else ON_SURFACE); maxLines = 2
                }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) })
                if (e.checked != null) row.addView(PathIcon(act, if (e.checked) CHECK_ON else CHECK_OFF, if (e.checked) PRIMARY else ON_VAR),
                    LinearLayout.LayoutParams(dp(24), dp(24)).apply { leftMargin = dp(8) })
                row.setOnClickListener { pw?.dismiss(); pick(e.id) }
                col.addView(row, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { })
                row.minimumHeight = dp(48)
            }
        }
        val card = GradientDrawable().apply { setColor(SURFACE); cornerRadius = dp(12).toFloat() }
        val sv = ScrollView(act).apply { addView(col); isVerticalScrollBarEnabled = false; background = card; clipToOutline = true }
        val w = minOf(dp(258), dm.widthPixels - dp(16))
        val loc = IntArray(2); anchor.getLocationOnScreen(loc)
        val y = maxOf(0, loc[1] + dp(4))
        val maxH = dm.heightPixels - y - dp(24)
        sv.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST))
        val win = PopupWindow(sv, w, minOf(sv.measuredHeight, maxH), true).apply {
            setBackgroundDrawable(card); elevation = dp(8).toFloat(); isOutsideTouchable = true
        }
        pw = win
        win.showAtLocation(anchor.rootView, Gravity.TOP or Gravity.END, dp(6), y)
    }
}
