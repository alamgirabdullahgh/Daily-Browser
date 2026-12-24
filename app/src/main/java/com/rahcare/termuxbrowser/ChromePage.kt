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

/** Chrome (Android) -এর ভেতরের পূর্ণ-পর্দা তালিকা-পাতা: ইতিহাস, বুকমার্ক, ডাউনলোড। মাপ/রং ব্যবহারকারীর ফোনের আসল Chrome-এর স্ক্রিনশট থেকে। */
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
    private val downloads: Boolean = false,
    private val onShare: ((Item) -> Unit)? = null,
    private val onGear: (() -> Unit)? = null,
    private val storage: (() -> String)? = null,
    private val onSelection: ((List<Item>, () -> Unit) -> Unit)? = null,
) {
    class Item(val title: String, val url: String, val whenMs: Long = 0L, val sub: String? = null, val kind: Int = 0)

    private fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    private fun tv(t: String, sp: Float, c: Int) = TextView(a).apply { text = t; textSize = sp; setTextColor(c) }

    val root = FrameLayout(a)
    private val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    private val search = EditText(a)
    private val titleView = tv(title, 22f, ChromeUi.ON_SURFACE)
    private var searching = false
    private val selected = LinkedHashSet<String>()
    private var moreBtn: View? = null
    private fun key(i: Item) = "${i.whenMs} ${i.url}"
    private fun endSelection() { selected.clear(); render(search.text?.toString().orEmpty()) }
    private var filter = 0   // 0 All, 1 Audio, 2 Images, 3 Other

    init {
        root.setBackgroundColor(ChromeUi.SURFACE); root.isClickable = true
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val bar = FrameLayout(a)
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(titleView, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(16) })
        fun ic(path: String, desc: String, tint: Int = ChromeUi.ON_VAR, click: () -> Unit): ChromeUi.PathIcon =
            ChromeUi.PathIcon(a, path, tint).apply { contentDescription = desc; setPadding(dp(12), dp(12), dp(12), dp(12)); setOnClickListener { click() } }
        if (downloads) row.addView(ic(ChromeUi.SETTINGS, "Settings", ChromeUi.ON_SURFACE) { onGear?.invoke() }, LinearLayout.LayoutParams(dp(48), dp(48)))
        row.addView(ic(ChromeUi.SEARCH, "Search", ChromeUi.ON_SURFACE) { toggleSearch(true) }, LinearLayout.LayoutParams(dp(48), dp(48)))
        moreBtn = ic(ChromeUi.MORE, "Selection options", ChromeUi.ON_SURFACE) { onSelection?.invoke(load().filter { key(it) in selected }) { endSelection() } }.also {
            it.visibility = View.GONE; row.addView(it, LinearLayout.LayoutParams(dp(48), dp(48)))
        }
        row.addView(ic(ChromeUi.CLOSE, "Close", ChromeUi.ON_SURFACE) { if (selected.isNotEmpty()) endSelection() else if (searching) toggleSearch(false) else onClose() }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { rightMargin = dp(12) })
        search.apply {
            hint = if (title == Cs.history) Cs.searchHistory else if (title == Cs.bookmarks) Cs.searchBookmarks else "Search $title"
            setSingleLine(); textSize = 18f; setTextColor(ChromeUi.ON_SURFACE); background = null
            visibility = View.GONE
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { render(s?.toString().orEmpty()) }
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            })
        }
        bar.addView(row, FrameLayout.LayoutParams(-1, dp(56)))
        bar.addView(search, FrameLayout.LayoutParams(-1, dp(56)).apply { leftMargin = dp(16); rightMargin = dp(56) })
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

    var onBack: (() -> Unit)? = null
    fun handleBack(): Boolean { if (selected.isEmpty() && !searching) onBack?.let { it(); return true }; if (selected.isNotEmpty()) { endSelection(); return true }; if (searching) { toggleSearch(false); return true }; return false }

    private fun dayLabel(ms: Long): String {
        val now = Calendar.getInstance(); val d = Calendar.getInstance().apply { timeInMillis = ms }
        val short = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(ms))
        fun same(x: Calendar, y: Calendar) = x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
        if (same(now, d)) return Cs.today + " - " + short
        now.add(Calendar.DAY_OF_YEAR, -1)
        if (same(now, d)) return Cs.yesterday + " - " + short
        return short
    }

    private fun divider() = View(a).apply { setBackgroundColor(ChromeUi.DIVIDER) }

    private fun chip(label: String, kind: Int, path: String, q: String): View {
        val sel = filter == kind
        val c = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, dp(14), 0)
            background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); if (sel) setColor(ChromeUi.CHIP_SEL) else setStroke(dp(1), Color.parseColor("#777777")) }
            setOnClickListener { filter = kind; render(q) }
        }
        c.addView(ChromeUi.PathIcon(a, if (sel) ChromeUi.CHECKMARK else path, ChromeUi.ON_SURFACE), LinearLayout.LayoutParams(dp(20), dp(20)).apply { rightMargin = dp(8) })
        c.addView(tv(label, 15f, ChromeUi.ON_SURFACE))
        return c
    }

    private fun render(q: String) {
        list.removeAllViews()
        titleView.text = if (selected.isEmpty()) title else "${selected.size} selected"
        moreBtn?.visibility = if (selected.isEmpty()) View.GONE else View.VISIBLE
        // খোঁজার সময় বাছাই চললে গোনাটা দেখা যায়
        if (searching) { titleView.visibility = if (selected.isEmpty()) View.INVISIBLE else View.VISIBLE; search.visibility = if (selected.isEmpty()) View.VISIBLE else View.GONE }
        if (downloads) {
            storage?.let { st -> list.addView(tv(st(), 14f, ChromeUi.ON_VAR).apply { setPadding(dp(16), dp(2), dp(16), dp(14)) }) }
            list.addView(divider(), LinearLayout.LayoutParams(-1, dp(1)))
            val chips = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(16), dp(14), dp(16), dp(6)) }
            val defs = listOf(Triple("All", 0, ChromeUi.CHECKMARK), Triple("Audio", 1, ChromeUi.AUDIO), Triple("Images", 2, ChromeUi.IMAGE), Triple("Other", 3, ChromeUi.FILE))
            for ((l, k, ph) in defs) chips.addView(chip(l, k, ph, q), LinearLayout.LayoutParams(-2, dp(36)).apply { rightMargin = dp(8) })
            list.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(chips) })
        }
        val all = load().filter { (q.isBlank() || it.title.contains(q, true) || it.url.contains(q, true)) && (!downloads || filter == 0 || it.kind == filter) }
        if (all.isEmpty()) {
            val card = tv(if (q.isBlank() && filter == 0) emptyText else Cs.noResults, 14f, ChromeUi.ON_VAR).apply {
                gravity = Gravity.CENTER; setPadding(dp(16), dp(28), dp(16), dp(28))
                background = GradientDrawable().apply { setColor(ChromeUi.CONTAINER); cornerRadius = dp(16).toFloat() }
            }
            list.addView(FrameLayout(a).apply { addView(card, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply { leftMargin = dp(16); rightMargin = dp(16) }) }, LinearLayout.LayoutParams(-1, dp(420)))
            return
        }
        if (clearLabel != null && onClear != null && q.isBlank()) {
            list.addView(tv(clearLabel, 16f, ChromeUi.PRIMARY).apply {
                setPadding(dp(16), dp(22), dp(16), dp(22)); setOnClickListener { onClear.invoke(); render("") }
            })
            list.addView(divider(), LinearLayout.LayoutParams(-1, dp(1)))
        }
        var lastDay = ""
        for (it in all) {
            if (it.whenMs > 0) {
                val dl = dayLabel(it.whenMs)
                if (dl != lastDay) { lastDay = dl; list.addView(tv(dl, 16f, ChromeUi.ON_VAR).apply { setPadding(dp(16), dp(22), dp(16), dp(12)) }) }
            }
            val r = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(8), dp(8), dp(8)); isClickable = true }
            val host = try { android.net.Uri.parse(it.url).host?.removePrefix("www.") ?: it.url } catch (_: Exception) { it.url }
            val circle = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ChromeUi.FAV_BG) }
            if (downloads) {
                val path = when (it.kind) { 1 -> ChromeUi.AUDIO; 2 -> ChromeUi.IMAGE; else -> ChromeUi.FILE }
                val f = FrameLayout(a).apply { background = circle }
                f.addView(ChromeUi.PathIcon(a, path, ChromeUi.ON_SURFACE), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
                r.addView(f, LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(16) })
            } else {
                val fav = tv(if (it.url.startsWith("folder:")) "📁" else (host.firstOrNull() ?: '•').uppercase(), 16f, ChromeUi.PRIMARY).apply { gravity = Gravity.CENTER; background = circle }
                val logo = if (it.url.startsWith("folder:")) null else Fav.host(it.url)?.let { h -> Fav.get(a, h) }
                val v: View = if (logo == null) fav else FrameLayout(a).apply { background = circle; addView(android.widget.ImageView(a).apply { setImageBitmap(logo) }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)) }
                r.addView(v, LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(16) })
            }
            val txt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            txt.addView(tv(it.title.ifBlank { it.url }, 16f, ChromeUi.ON_SURFACE).apply { maxLines = 1; ellipsize = if (downloads) TextUtils.TruncateAt.MIDDLE else TextUtils.TruncateAt.END })
            txt.addView(tv(it.sub ?: host, 14f, ChromeUi.ON_VAR).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            r.addView(txt, LinearLayout.LayoutParams(0, -2, 1f))
            val x = ChromeUi.PathIcon(a, if (downloads) ChromeUi.MORE else ChromeUi.CANCEL, if (downloads) ChromeUi.ON_SURFACE else ChromeUi.ON_VAR).apply {
                contentDescription = if (downloads) "More options" else "Remove"; setPadding(dp(12), dp(12), dp(12), dp(12))
            }
            r.addView(x, LinearLayout.LayoutParams(dp(48), dp(48)))
            if (downloads) x.setOnClickListener { v ->
                val m = android.widget.PopupMenu(a, v)
                m.menu.add(0, 1, 0, "Share"); m.menu.add(0, 2, 1, "Delete")
                m.setOnMenuItemClickListener { mi -> if (mi.itemId == 1) onShare?.invoke(it) else { onRemove(it); render(search.text?.toString().orEmpty()) }; true }
                m.show()
            } else x.setOnClickListener { _ -> onRemove(it); render(search.text?.toString().orEmpty()) }
            fun toggle() { if (!selected.remove(key(it))) selected.add(key(it)); render(search.text?.toString().orEmpty()) }
            if (key(it) in selected) r.setBackgroundColor(ChromeUi.CHIP_SEL)
            if (selected.isNotEmpty()) x.visibility = View.INVISIBLE
            r.setOnClickListener { _ -> if (selected.isEmpty()) onOpen(it.url) else toggle() }
            if (onSelection != null) r.setOnLongClickListener { _ -> toggle(); true }
            list.addView(r, LinearLayout.LayoutParams(-1, -2))
        }
    }
}

/** Chrome-ধাঁচের সেটিংস পাতা: শিরোনাম + ✕, নিচে আইকন-শিরোনাম-সারাংশ সারি */
class ChromeSettings(private val a: Activity, private val rows: List<Row>, val onClose: () -> Unit, private val heading: String = Cs.settings, private val icons: Boolean = true) {
    class Row(val icon: String, val title: String, val summary: String?, val onClick: () -> Unit)
    private fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    val root = FrameLayout(a).apply { setBackgroundColor(ChromeUi.SURFACE); isClickable = true }
    fun handleBack() = false
    init {
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val back = ChromeUi.PathIcon(a, ChromeUi.BACK, ChromeUi.ON_SURFACE).apply { contentDescription = "Back"; setPadding(dp(12), dp(12), dp(12), dp(12)); setOnClickListener { onClose() } }
        bar.addView(back, LinearLayout.LayoutParams(dp(48), dp(48)).apply { leftMargin = dp(4) })
        bar.addView(TextView(a).apply { text = heading; textSize = 22f; setTextColor(ChromeUi.ON_SURFACE) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) })
        col.addView(bar, LinearLayout.LayoutParams(-1, dp(56)))
        val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        for (r in rows) {
            if (r.icon.isEmpty()) {   // অংশের শিরোনাম (Chrome: Basics / Advanced)
                list.addView(TextView(a).apply { text = r.title; textSize = 14f; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(ChromeUi.PRIMARY); setPadding(dp(16), dp(20), dp(16), dp(8)) })
                continue
            }
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12)); isClickable = true; setOnClickListener { r.onClick() } }
            if (icons) row.addView(ChromeUi.PathIcon(a, r.icon, ChromeUi.ON_VAR), LinearLayout.LayoutParams(dp(24), dp(24)).apply { rightMargin = dp(32) })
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
