package com.rahcare.termuxbrowser

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView

/**
 * Chrome (Android)-এর পূর্ণ-পর্দা "Delete browsing data"।
 * বিন্যাস, ক্রম, লেখা ও শুরুর বাছাই Chromium 159-এর clear_browsing_data_preferences.xml,
 * ClearBrowsingDataFragment.java ও pref_names.cc থেকে।
 */
class ClearData(
    private val a: Activity,
    private val historyTimes: () -> List<Long>,
    private val tabCount: (Long) -> Int,
    private val onClose: () -> Unit,
    private val onDelete: (since: Long, on: BooleanArray) -> Unit,
) {
    private fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    private fun tv(t: String, sp: Float, c: Int) = TextView(a).apply { text = t; textSize = sp; setTextColor(c) }

    private val prefs = Store.prefs(a)
    private val periods = listOf(Cs.last15Min to 15 * 60_000L, Cs.lastHour to 3600_000L, Cs.last24Hours to 86400_000L,
        Cs.last7Days to 7 * 86400_000L, Cs.last4Weeks to 28 * 86400_000L, Cs.allTime to 0L)
    private var period = prefs.getInt("cbd_period", 1).coerceIn(0, periods.size - 1)
    /** ক্রম: ইতিহাস, কুকি, ক্যাশ, ট্যাব, সাইট সেটিংস */
    private val on = BooleanArray(5) { prefs.getBoolean("cbd_$it", it < 3) }
    private fun since() = periods[period].second.let { if (it == 0L) 0L else System.currentTimeMillis() - it }

    val root = FrameLayout(a).apply { setBackgroundColor(ChromeUi.SURFACE); isClickable = true }
    private val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

    init {
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val back = ChromeUi.PathIcon(a, ChromeUi.BACK, ChromeUi.ON_SURFACE).apply { contentDescription = "Back"; setPadding(dp(12), dp(12), dp(12), dp(12)); setOnClickListener { onClose() } }
        bar.addView(back, LinearLayout.LayoutParams(dp(48), dp(48)).apply { leftMargin = dp(4) })
        bar.addView(tv(Cs.deleteBrowsingData, 22f, ChromeUi.ON_SURFACE), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) })
        col.addView(bar, LinearLayout.LayoutParams(-1, dp(56)))
        col.addView(ScrollView(a).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val button = tv(Cs.deleteData, 14f, Color.WHITE).apply {
            gravity = Gravity.CENTER; setPadding(dp(24), 0, dp(24), 0); typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { setColor(ChromeUi.PRIMARY); cornerRadius = dp(20).toFloat() }
            setOnClickListener {
                if (on.none { it }) return@setOnClickListener
                prefs.edit().apply { putInt("cbd_period", period); on.forEachIndexed { i, v -> putBoolean("cbd_$i", v) } }.apply()
                onDelete(since(), on.copyOf())
            }
        }
        col.addView(FrameLayout(a).apply { addView(button, FrameLayout.LayoutParams(-2, dp(40), Gravity.END)); setPadding(dp(16), dp(12), dp(16), dp(16)) })
        root.addView(col, FrameLayout.LayoutParams(-1, -1))
        render()
    }

    private fun render() {
        list.removeAllViews()
        val range = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), 0, dp(16), 0) }
        range.addView(tv(Cs.timeRange, 16f, ChromeUi.ON_SURFACE), LinearLayout.LayoutParams(0, -2, 1f))
        range.addView(tv(periods[period].first + "  ▾", 16f, ChromeUi.ON_SURFACE))
        range.setOnClickListener { v ->
            val m = PopupMenu(a, v, Gravity.END)
            periods.forEachIndexed { i, p -> m.menu.add(0, i, i, p.first) }
            m.setOnMenuItemClickListener { period = it.itemId; render(); true }
            m.show()
        }
        list.addView(range, LinearLayout.LayoutParams(-1, dp(56)))

        val from = since()
        val visits = historyTimes().count { it >= from }
        val allOnly = from > 0L
        row(0, ChromeUi.HISTORY_CLOCK, Cs.browsingHistory, Cs.itemCount(visits))
        row(1, ChromeUi.GLOBE, Cs.cookiesAndSiteData, if (allOnly) Cs.signsOut + "\n" + Cs.cookiesAllTimeNote else Cs.signsOut)
        row(2, ChromeUi.IMAGE, Cs.cachedFiles, if (allOnly) Cs.allTimeNote else null)
        row(3, ChromeUi.ADD_BOX, Cs.tabsTitle, Cs.tabCount(tabCount(from)))
        row(4, ChromeUi.TUNE, Cs.siteSettings, if (allOnly) Cs.allTimeNote else null)
    }

    private fun row(i: Int, icon: String, title: String, summary: String?) {
        val r = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(12), dp(12), dp(12)); minimumHeight = dp(64) }
        r.addView(ChromeUi.PathIcon(a, icon, ChromeUi.ON_VAR), LinearLayout.LayoutParams(dp(24), dp(24)).apply { rightMargin = dp(24) })
        val txt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        txt.addView(tv(title, 16f, ChromeUi.ON_SURFACE))
        if (summary != null) txt.addView(tv(summary, 14f, ChromeUi.ON_VAR))
        r.addView(txt, LinearLayout.LayoutParams(0, -2, 1f))
        val box = CheckBox(a).apply {
            isChecked = on[i]; contentDescription = title
            buttonTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(ChromeUi.PRIMARY, ChromeUi.ON_VAR))
            setOnCheckedChangeListener { _, c -> on[i] = c }
        }
        r.addView(box)
        r.setOnClickListener { box.toggle() }
        list.addView(r, LinearLayout.LayoutParams(-1, -2))
    }
}
