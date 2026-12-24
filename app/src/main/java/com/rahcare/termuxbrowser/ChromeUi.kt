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
    var dark = false   // Settings → Theme
    private fun c(light: String, night: String) = Color.parseColor(if (dark) night else light)
    val SURFACE get() = c("#F9F9F9", "#131314")
    val CONTAINER get() = c("#E8E8E8", "#2D2E30")
    val OMNI_BG get() = c("#EEEEEE", "#1E1F20")
    val PRIMARY get() = c("#0E6D35", "#3C9A62")
    val ON_SURFACE get() = c("#1B1B1B", "#E3E3E3")
    val ON_VAR get() = c("#474747", "#C4C7C5")
    val DIVIDER get() = c("#DBDBDB", "#444746")
    val TAB_CARD get() = c("#E2E2E2", "#2D2E30")
    val PILL_TONAL get() = c("#C8D5CC", "#33473A")
    val CHIP_SEL get() = c("#D2E8D3", "#24512F")
    val FAV_BG get() = c("#F3F3F3", "#2D2E30")
    val HINT get() = c("#6F7881", "#9AA0A6")
    val DISABLED get() = c("#C6C6C6", "#5E5E5E")

    // Material আইকন (24x24 ভিউপোর্ট)
    const val HOME = CrIcons.HOME
    const val MIC = "M12,14c1.66,0 3,-1.34 3,-3V5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3zM17,11c0,2.76 -2.24,5 -5,5s-5,-2.24 -5,-5H5c0,3.53 2.61,6.43 6,6.92V21h2v-3.08c3.39,-0.49 6,-3.39 6,-6.92h-2z"
    const val LENS = "M4,8V6c0,-1.1 0.9,-2 2,-2h3l1,-1h4l1,1h3c1.1,0 2,0.9 2,2v2h-2V6H6v2H4zM4,16h2v2h4v2H6c-1.1,0 -2,-0.9 -2,-2v-2zM12,9a3.5,3.5 0,1 1,0 7a3.5,3.5 0,1 1,0 -7zM18,15.5a2,2 0,1 1,0 4a2,2 0,1 1,0 -4z"
    const val HISTORY_CLOCK = "M13,3a9,9 0,0 0,-9 9H1l3.89,3.89 0.07,0.14L9,12H6c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 -3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21a9,9 0,0 0,0 -18zM12,8v5l4.28,2.54 0.72,-1.21 -3.5,-2.08V8H12z"
    const val ADD = "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z"
    const val CLOSE = CrIcons.CLOSE
    const val LOCK = "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2zM9,6c0,-1.66 1.34,-3 3,-3s3,1.34 3,3v2H9V6zM12,17c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2z"
    const val WARN = "M1,21h22L12,2 1,21zM13,18h-2v-2h2v2zM13,14h-2v-4h2v4z"
    const val DOWNLOAD_DONE = CrIcons.DOWNLOAD_DONE
    const val FIND = CrIcons.FIND
    const val DESKTOP = CrIcons.DESKTOP
    const val MORE = CrIcons.MORE
    const val TUNE = CrIcons.TUNE
    const val FORWARD = CrIcons.FORWARD
    const val REFRESH = CrIcons.REFRESH
    const val STAR = CrIcons.STAR
    const val STAR_BORDER = CrIcons.STAR_BORDER
    const val DOWNLOAD = CrIcons.DOWNLOAD
    const val INFO = CrIcons.INFO
    const val ADD_BOX = CrIcons.ADD_BOX
    const val INCOGNITO = CrIcons.INCOGNITO
    const val HISTORY = CrIcons.HISTORY
    const val SEARCH = CrIcons.SEARCH
    const val SHARE = CrIcons.SHARE
    const val SETTINGS = CrIcons.SETTINGS
    const val RECENT = CrIcons.RECENT
    const val TRANSLATE = CrIcons.TRANSLATE
    const val ADD_TO_HOME = CrIcons.ADD_TO_HOME
    const val HELP = CrIcons.HELP
    const val SHIELD = "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12V5l-9,-4zM12,11.99h7c-0.53,4.12 -3.28,7.79 -7,8.94V12H5V6.3l7,-3.11v8.8z"
    const val INFO_OUT = "M11,7h2v2h-2zM11,11h2v6h-2zM12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8 8,3.59 8,8 -3.59,8 -8,8z"
    const val CANCEL = "M12,2C6.47,2 2,6.47 2,12s4.47,10 10,10 10,-4.47 10,-10S17.53,2 12,2zM17,15.59L15.59,17 12,13.41 8.41,17 7,15.59 10.59,12 7,8.41 8.41,7 12,10.59 15.59,7 17,8.41 13.41,12 17,15.59z"
    const val FILE = "M6,2c-1.1,0 -1.99,0.9 -1.99,2L4,20c0,1.1 0.89,2 1.99,2H18c1.1,0 2,-0.9 2,-2V8l-6,-6H6zM13,9V3.5L18.5,9H13z"
    const val AUDIO = "M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7h4V3h-6z"
    const val IMAGE = "M21,19V5c0,-1.1 -0.9,-2 -2,-2H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2zM8.5,13.5l2.5,3.01L14.5,12l4.5,6H5l3.5,-4.5z"
    const val CHECKMARK = "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z"
    const val DELETE = CrIcons.DELETE
    const val CHECK_ON = "M19,3H5c-1.11,0 -2,0.9 -2,2v14c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2zM10,17l-5,-5 1.41,-1.41L10,14.17l7.59,-7.59L19,8l-9,9z"
    const val CHECK_OFF = "M19,5v14H5V5h14m0,-2H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2z"

    // Chromium-এ নেই এমন নিজস্ব ফাংশনের আইকন (Material)
    const val GLOBE = CrIcons.GLOBE
    const val EDIT = CrIcons.EDIT
    const val BACK = CrIcons.BACK
    const val BOLT = CrIcons.BOLT
    const val GROUP = CrIcons.GROUP
    const val KEY = CrIcons.KEY
    const val BELL = "M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,16v-5c0,-3.07 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2zM16,17H8v-6c0,-2.48 1.51,-4.5 4,-4.5s4,2.02 4,4.5v6z"
    const val RECORD = "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM12,20c-4.42,0 -8,-3.58 -8,-8s3.58,-8 8,-8 8,3.58 8,8 -3.58,8 -8,8zM12,7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5 5,-2.24 5,-5 -2.24,-5 -5,-5z"
    const val ROBOT = "M20,9V7c0,-1.1 -0.9,-2 -2,-2h-3c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5H6c-1.1,0 -2,0.9 -2,2v2c-1.66,0 -3,1.34 -3,3s1.34,3 3,3v4c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2v-4c1.66,0 3,-1.34 3,-3S21.66,9 20,9zM18,19H6V7h12V19zM9,13c-0.83,0 -1.5,-0.67 -1.5,-1.5S8.17,10 9,10s1.5,0.67 1.5,1.5S9.83,13 9,13zM15,13c-0.83,0 -1.5,-0.67 -1.5,-1.5S14.17,10 15,10s1.5,0.67 1.5,1.5S15.83,13 15,13zM8,15h8v2H8z"
    const val SEND = "M4,4.5v6l9,1.5 -9,1.5v6L22,12z"
    const val SWAP = "M6.99,11L3,15l3.99,4v-3H14v-2H6.99v-3zM21,9l-3.99,-4v3H10v2h7.01v3L21,9z"
    const val CODE = "M9.4,16.6L4.8,12l4.6,-4.6L8,6l-6,6 6,6 1.4,-1.4zM14.6,16.6l4.6,-4.6 -4.6,-4.6L16,6l6,6 -6,6 -1.4,-1.4z"
    const val BUILD = "M22.7,19l-9.1,-9.1c0.9,-2.3 0.4,-5 -1.5,-6.9 -2,-2 -5,-2.4 -7.4,-1.3L9,6 6,9 1.6,4.7C0.4,7.1 0.9,10.1 2.9,12.1c1.9,1.9 4.6,2.4 6.9,1.5l9.1,9.1c0.4,0.4 1,0.4 1.4,0l2.3,-2.3c0.5,-0.4 0.5,-1.1 0.1,-1.4z"
    const val COPY = "M16,1H4c-1.1,0 -2,0.9 -2,2v14h2V3h12V1zM19,5H8c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2zM19,21H8V7h11v14z"
    const val REFINE = "M5,15h2V8.41L18.59,20 20,18.59 8.41,7H15V5H5v10z"

    /** ভেক্টর পাথ আঁকা আইকন */
    class PathIcon(ctx: Context, data: String, var tint: Int, sizeDp: Int = 24) : View(ctx) {
        private var viewport = 24f
        private var path: Path? = parse(data)
        /** "960e|পাথ" = ভিউপোর্ট ৯৬০, evenOdd; উপসর্গ না থাকলে ২৪ */
        private fun parse(d: String): Path? = try {
            val i = d.indexOf('|'); val head = if (i < 0) "24" else d.substring(0, i)
            viewport = head.removeSuffix("e").toFloat()
            androidx.core.graphics.PathParser.createPathFromPathData(d.substring(i + 1))?.apply { if (head.endsWith("e")) fillType = Path.FillType.EVEN_ODD }
        } catch (_: Throwable) { null }
        fun setPath(d: String) { path = parse(d); invalidate() }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val sz = (sizeDp * ctx.resources.displayMetrics.density).toInt()
        override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(sz, sz) }
        override fun onDraw(c: Canvas) {
            val p = path ?: return
            paint.color = tint
            c.save(); c.scale(width / viewport, height / viewport); c.drawPath(p, paint); c.restore()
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
