package com.rahcare.termuxbrowser

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Chrome (Android) -এর ভেতরের পূর্ণ-পর্দা তালিকা-পাতা: ইতিহাস, বুকমার্ক। ওপরে শিরোনাম + খোঁজ + ✕। */
class ChromePage(
    private val a: Activity,
    private val title: String,
    private val emptyText: String,
    private val clearLabel: String?,
    private val load: () -> List<Item>,
    private val onOpen: (String) -> Unit,
    private val onRemove: (Item) -> Unit,
    private val onClear: (() -> Unit)?,
    private val onClose: () -> Unit,
) {
    class Item(val title: String, val url: String, val whenMs: Long = 0L, val sub: String? = null)

    private fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    private fun tv(t: String, sp: Float, c: Int) = TextView(a).apply { text = t; textSize = sp; setTextColor(c) }

    val root = FrameLayout(a)
    private val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    private val search = EditText(a)
    private val titleView = tv(title, 22f, ChromeUi.ON_SURFACE)
    private var searching = false

    init {
        root.setBackgroundColor(ChromeUi.SURFACE); root.isClickable = true
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val bar = FrameLayout(a)
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(titleView, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(16) })
        val sIc = ChromeUi.PathIcon(a, ChromeUi.SEARCH, ChromeUi.ON_VAR)
        val cIc = ChromeUi.PathIcon(a, ChromeUi.CLOSE, ChromeUi.ON_VAR)
        for (v in listOf(sIc, cIc)) { v.contentDescription = if (v === sIc) "Search" else "Close"; v.setPadding(dp(12), dp(12), dp(12), dp(12)) }
        row.addView(sIc, LinearLayout.LayoutParams(dp(48), dp(48)))
        row.addView(cIc, LinearLayout.LayoutParams(dp(48), dp(48)).apply { rightMargin = dp(12) })
        sIc.setOnClickListener { toggleSearch(true) }
        cIc.setOnClickListener { if (searching) toggleSearch(false) else onClose() }
        search.apply {
            hint = "Search $title".let { if (title == Cs.history) Cs.searchHistory else if (title == Cs.bookmarks) Cs.searchBookmarks else it }
            setSingleLine(); textSize = 18f; setTextColor(ChromeUi.ON_SURFACE); background = null
            visibility = View.GONE
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { render(s?.toString().orEmpty()) }
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            })
        }
        bar.addView(row, FrameLayout.LayoutParams(-1, dp(56)))
        bar.addView(search, FrameLayout.LayoutParams(-1, dp(56)).apply { leftMargin = dp(16); rightMargin = dp(52) })
        col.addView(bar, LinearLayout.LayoutParams(-1, dp(56)))
        val sv = ScrollView(a).apply { isFillViewport = true; addView(list, ViewGroup.LayoutParams(-1, -2)) }
        col.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(col, FrameLayout.LayoutParams(-1, -1))
        render("")
    }

    private fun toggleSearch(on: Boolean) {
        searching = on
        titleView.visibility = if (on) View.INVISIBLE else View.VISIBLE
        search.visibility = if (on) View.VISIBLE else View.GONE
        val imm = a.getSystemService(Activity.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        if (on) { search.requestFocus(); imm.showSoftInput(search, 0) } else { search.setText(""); imm.hideSoftInputFromWindow(search.windowToken, 0) }
    }

    fun handleBack(): Boolean { if (searching) { toggleSearch(false); return true }; return false }

    private fun dayLabel(ms: Long): String {
        val now = Calendar.getInstance(); val d = Calendar.getInstance().apply { timeInMillis = ms }
        val full = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date(ms))
        fun same(x: Calendar, y: Calendar) = x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
        if (same(now, d)) return Cs.today + " - " + full
        now.add(Calendar.DAY_OF_YEAR, -1)
        if (same(now, d)) return Cs.yesterday + " - " + full
        return full
    }

    private fun render(q: String) {
        list.removeAllViews()
        val all = load().filter { q.isBlank() || it.title.contains(q, true) || it.url.contains(q, true) }
        if (all.isEmpty()) {
            val card = tv(if (q.isBlank()) emptyText else Cs.noResults, 14f, ChromeUi.ON_VAR).apply {
                gravity = Gravity.CENTER; setPadding(dp(16), dp(28), dp(16), dp(28))
                background = GradientDrawable().apply { setColor(ChromeUi.CONTAINER); cornerRadius = dp(16).toFloat() }
            }
            list.addView(FrameLayout(a).apply { addView(card, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply { leftMargin = dp(16); rightMargin = dp(16) }) }, LinearLayout.LayoutParams(-1, dp(480)))
            return
        }
        if (clearLabel != null && onClear != null && q.isBlank()) {
            list.addView(tv(clearLabel, 14f, ChromeUi.PRIMARY).apply {
                setPadding(dp(16), dp(12), dp(16), dp(12)); setOnClickListener { onClear.invoke(); render("") }
            })
        }
        var lastDay = ""
        for (it in all) {
            if (it.whenMs > 0) {
                val dl = dayLabel(it.whenMs)
                if (dl != lastDay) { lastDay = dl; list.addView(tv(dl, 14f, ChromeUi.ON_VAR).apply { setTypeface(typeface, android.graphics.Typeface.BOLD); setPadding(dp(16), dp(20), dp(16), dp(8)) }) }
            }
            val r = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(8), dp(4), dp(8)); isClickable = true }
            val host = try { android.net.Uri.parse(it.url).host?.removePrefix("www.") ?: it.url } catch (_: Exception) { it.url }
            val fav = tv(((if (it.sub != null) it.title else host).firstOrNull() ?: '•').uppercase(), 16f, ChromeUi.PRIMARY).apply {
                gravity = Gravity.CENTER; background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ChromeUi.CONTAINER) }
            }
            r.addView(fav, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(16) })
            val txt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            txt.addView(tv(it.title.ifBlank { it.url }, 16f, ChromeUi.ON_SURFACE).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            txt.addView(tv(it.sub ?: host, 14f, ChromeUi.ON_VAR).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            r.addView(txt, LinearLayout.LayoutParams(0, -2, 1f))
            val x = ChromeUi.PathIcon(a, ChromeUi.CLOSE, ChromeUi.ON_VAR).apply { contentDescription = "Remove"; setPadding(dp(12), dp(12), dp(12), dp(12)) }
            r.addView(x, LinearLayout.LayoutParams(dp(48), dp(48)))
            x.setOnClickListener { _ -> onRemove(it); render(search.text?.toString().orEmpty()) }
            r.setOnClickListener { _ -> onOpen(it.url) }
            list.addView(r, LinearLayout.LayoutParams(-1, -2))
        }
    }
}

/** Chrome-ধাঁচের সেটিংস পাতা: শিরোনাম + ✕, নিচে আইকন-শিরোনাম-সারাংশ সারি */
class ChromeSettings(private val a: Activity, private val rows: List<Row>, private val onClose: () -> Unit) {
    class Row(val icon: String, val title: String, val summary: String?, val onClick: () -> Unit)
    private fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    val root = FrameLayout(a).apply { setBackgroundColor(ChromeUi.SURFACE); isClickable = true }
    fun handleBack() = false
    init {
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bar.addView(TextView(a).apply { text = Cs.settings; textSize = 22f; setTextColor(ChromeUi.ON_SURFACE) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(16) })
        val x = ChromeUi.PathIcon(a, ChromeUi.CLOSE, ChromeUi.ON_VAR).apply { contentDescription = "Close"; setPadding(dp(12), dp(12), dp(12), dp(12)); setOnClickListener { onClose() } }
        bar.addView(x, LinearLayout.LayoutParams(dp(48), dp(48)).apply { rightMargin = dp(12) })
        col.addView(bar, LinearLayout.LayoutParams(-1, dp(56)))
        val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        for (r in rows) {
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12)); isClickable = true; setOnClickListener { r.onClick() } }
            row.addView(ChromeUi.PathIcon(a, r.icon, ChromeUi.ON_VAR), LinearLayout.LayoutParams(dp(24), dp(24)).apply { rightMargin = dp(32) })
            val t = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            t.addView(TextView(a).apply { text = r.title; textSize = 16f; setTextColor(ChromeUi.ON_SURFACE) })
            if (r.summary != null) t.addView(TextView(a).apply { text = r.summary; textSize = 14f; setTextColor(ChromeUi.ON_VAR) })
            row.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
            list.addView(row, LinearLayout.LayoutParams(-1, dp(64)))
        }
        col.addView(ScrollView(a).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(col, FrameLayout.LayoutParams(-1, -1))
    }
}
