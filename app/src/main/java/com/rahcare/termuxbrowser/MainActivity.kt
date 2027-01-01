package com.rahcare.termuxbrowser

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Environment
import android.os.Message
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import android.webkit.*
import android.widget.*
import org.json.JSONArray
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

class Tab(val web: WebView) {
    val aid: String = AgentBrowser.nextId()   // Browser MCP-র ট্যাব আইডি (tab_N)
    var title = Cs.newTab
    var group: String? = null   // Chrome-এর ট্যাব-গ্রুপের নাম
    var url = ""
    var jobKey: String? = null // কমান্ডের নিজস্ব ট্যাব হলে কাজের চাবি
    var site: String? = null   // ওয়ার্কস্পেস হলে তার আইডি (আলাদা লগইন-প্রোফাইলে চলে)
    var limitAt = 0L           // শেষ কখন "লিমিট শেষ" ধরা পড়েছে
    var stuckHits = 0          // পরপর কয়বার "আটকে আছে" লেখা দেখা গেছে
    var stuckReloadAt = 0L     // শেষ স্বয়ংক্রিয় রিলোডের সময়
    var stuckReloads = 0       // একটানা কয়বার রিলোড করা হয়েছে (অনন্ত চক্র এড়াতে)
    var desk = false       // এই ট্যাবে আলাদা ডেস্কটপ মোড (মূল ডেস্কটপ সুইচ বন্ধ থাকলেও)
    var flowShown = ""    // অটো-ক্লিকের শেষ দেখানো বার্তা
    val navLog = ArrayList<String>()   // শেষ কয়েকটা মূল-পেজ নেভিগেশন (সার্ভার-রিডাইরেক্ট না পেজ-স্ক্রিপ্ট বোঝার জন্য)
    var deskReport = false  // 🖥 চাপার পর পরের পেজ-লোডে ফলাফল দেখানোর চিহ্ন
    var deskAuto = false   // Vids "computer-এ যান" পেজ দেখে নিজে চালু করা হয়ে গেছে কিনা (প্রতি ট্যাবে একবার)
    var mdSet = false      // setUserAgentMetadata বসানো আছে কিনা (বসানো না থাকলে মোবাইলে ছুঁই না)
    var deskScript: androidx.webkit.ScriptHandler? = null  // ডেস্কটপ-মোডের document-start স্ক্রিপ্ট (বন্ধ করলে সরানো হয়)
    var chatUrl = ""           // শেষ জানা চ্যাটের ঠিকানা (/chat/… বা /code/…)
    var limitHits = 0          // পরপর কয়বার লিমিটের লেখা দেখা গেছে (ভুল শনাক্ত এড়াতে ২ বার লাগে)
    var lastUsed = System.currentTimeMillis()  // শেষ কখন এই ট্যাবে ছিলেন (অব্যবহৃত ট্যাব ঘুম পাড়ানোর জন্য)
    var busyUntil = 0L         // এই সময় পর্যন্ত ট্যাব "কাজে" ধরা হয় (এজেন্ট কাজ পাঠিয়েছে বা আপনি সদ্য ছেড়েছেন) — ঘুমাবে না
    var sleepUrl = ""          // খালি নয় মানে ট্যাব ঘুমাচ্ছে: ঠিকানা মনে আছে, WebView খালি; ট্যাবে ফিরলে আবার লোড
    var lastChat = ""          // শেষ সফলভাবে পড়া চ্যাটের লেখা (হ্যান্ডঅফে লাইভ পড়া ব্যর্থ হলে ব্যাকআপ)
    var lastChatUrl = ""       // ওই লেখা যে পাতার (ঠিকানার পথ), ভুল চ্যাটের লেখা না যাওয়ার জন্য
    var lastChatAt = 0L
    var thumb: Bitmap? = null  // ট্যাব তালিকার ছোট প্রিভিউ
    var opener: Tab? = null    // যে ট্যাব থেকে এটা খুলেছে (ক্রোমের মতো: ইতিহাস শেষ হলে Back এখানে ফেরে)
    var errUrl: String? = null // ত্রুটির পাতা দেখাচ্ছে হলে আসল ঠিকানা (নেট ফিরলে নিজে থেকে আবার খুলবে)
    var incognito = false      // ইনকগনিটো ট্যাব (সাময়িক আলাদা প্রোফাইল, ইতিহাস নেই)
    var profileName: String? = null  // ইনকগনিটো প্রোফাইলের নাম
    val isHome get() = url == Home.BASE || (url.startsWith(Home.BASE) && !url.startsWith(Home.JOB))
}

class MainActivity : Activity() {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val blobBridge = BlobBridge(this) { r -> handler.post { r() } }
    companion object { const val REFRESH = "com.rahcare.termuxbrowser.REFRESH" }

    private val tabs = mutableListOf<Tab>()
    private var cur: Tab? = null

    /** Browser MCP (AgentBrowser) যে ট্যাবগুলো চালায় — সব কল মেইন থ্রেডে আসে */
    fun agWebOpen(url: String) { agentHost.open(url, true) }

    private val agentHost = object : AgentHost {
        override fun snapshot(): List<AgentTab> = tabs.map { AgentTab(it.aid, it.title, it.web.url ?: it.url, it === cur, it.sleepUrl.isNotEmpty()) }
        override fun webOf(id: String?): WebView? = (if (id == null) cur else tabs.firstOrNull { it.aid == id })?.web
        override fun open(url: String, fresh: Boolean): String? {
            val c = cur
            return if (fresh || c == null || c.jobKey != null) newTab(url).aid else { c.web.loadUrl(url); c.aid }
        }
        override fun activate(id: String) { tabs.firstOrNull { it.aid == id }?.let { if (it !== cur) select(it) } }
    }
    private var desktop = false
    private lateinit var content: FrameLayout
    private lateinit var address: EditText
    private lateinit var addrActions: LinearLayout
    private fun curPageUrl(): String? = cur?.takeIf { !it.isHome && it.url != "about:blank" && it.jobKey == null }?.url
    private lateinit var deskBtn: TextView
    private lateinit var siteIcon: ChromeUi.PathIcon
    private lateinit var pillBox: View
    private lateinit var topBar: View
    private var urlFocusUi: ((Boolean) -> Unit)? = null
    private fun closeUrlFocus() {
        (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(address.windowToken, 0)
        address.clearFocus()
    }
    private var sugBox: View? = null
    private fun hideSuggest() { sugBox?.let { (it.parent as? ViewGroup)?.removeView(it) }; sugBox = null }
    private val sugCache = HashMap<String, List<String>>()
    private val sugAsked = HashSet<String>()
    /** Google-এর খোঁজার সাজেশন; উত্তর এলে তালিকা নতুন করে সাজে। ইনকগনিটোতে কিছু পাঠানো হয় না */
    private fun webSuggest(q: String): List<String> {
        if (q.length < 2 || cur?.incognito == true) return emptyList()
        sugCache[q]?.let { return it }
        if (sugAsked.add(q)) Thread {
            val res = try {
                val c = java.net.URL("https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8&q=" + java.net.URLEncoder.encode(q, "UTF-8")).openConnection()
                c.connectTimeout = 4000; c.readTimeout = 4000
                val arr = org.json.JSONArray(c.getInputStream().bufferedReader().use { it.readText() }).getJSONArray(1)
                (0 until arr.length()).map { arr.getString(it) }
            } catch (_: Exception) { null }
            handler.post { if (res == null) sugAsked.remove(q) else { sugCache[q] = res; if (address.hasFocus()) showSuggest() } }
        }.start()
        return emptyList()
    }
    /** "এই পাতার সাথে সম্পর্কিত" খোঁজার শব্দ: শিরোনামের প্রথম অংশ। ব্যক্তিগত সাইটের শিরোনাম বাইরে পাঠানো হয় না */
    private fun relatedQuery(page: String): String {
        val host = android.net.Uri.parse(page).host.orEmpty()
        if (!page.startsWith("http") || listOf("claude.ai", "github.com", "mail.google.com", "accounts.google.com", "drive.google.com", "docs.google.com", "127.0.0.1", "localhost").any { host == it || host.endsWith(".$it") }) return ""
        return cur?.title.orEmpty().split(" - ", " | ", " · ", " — ", ": ").first().trim().split(" ").take(3).joinToString(" ").lowercase()
    }
    private fun searchTerm(u: String): String? = try {
        val x = android.net.Uri.parse(u)
        val h = x.host.orEmpty().removePrefix("www.")
        if (((h.startsWith("google.") || h == "bing.com") && x.path == "/search") || (h == "duckduckgo.com" && x.path == "/")) x.getQueryParameter("q")?.trim()?.ifBlank { null } else null
    } catch (_: Exception) { null }

    /** ঠিকানায় চাপলে Chrome-এর পর্দা: বর্তমান পাতার কার্ড, বেশি দেখা সাইট, সম্পর্কিত খোঁজ, সাম্প্রতিক খোঁজ; লিখলে সাজেশন */
    private fun showSuggest() {
        val typed = address.text.toString().trim()
        val page = curPageUrl().orEmpty()
        val q = if (typed == page) "" else typed
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, dp(8), dp(16)) }
        fun pretty(u: String) = u.removePrefix("https://").removePrefix("http://").removePrefix("www.").removeSuffix("/")
        fun line(t: String, sp: Float, c: Int) = TextView(this).apply { text = t; textSize = sp; setTextColor(c); setSingleLine(); ellipsize = android.text.TextUtils.TruncateAt.END }
        fun action(path: String, desc: String, click: () -> Unit) = FrameLayout(this).apply {
            contentDescription = desc
            addView(ChromeUi.PathIcon(this@MainActivity, path, ChromeUi.ON_SURFACE, 20), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
            setOnClickListener { click() }
        }
        var group: LinearLayout? = null
        fun newGroup(title: String?) {
            group = null
            if (title != null) col.addView(line(title, 14f, ChromeUi.ON_VAR).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), 0, 0, 0) }, LinearLayout.LayoutParams(-1, dp(40)))
        }
        fun row(icon: String, host: String?, title: String, url: String?, actions: List<View>, click: () -> Unit) {
            val g = group ?: LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = bg(ChromeUi.SURFACE, 16); clipToOutline = true }.also { group = it; col.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) }) }
            if (g.childCount > 0) g.addView(View(this).apply { setBackgroundColor(ChromeUi.CONTAINER) }, LinearLayout.LayoutParams(-1, dp(1)))
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(8), dp(4), dp(8)); minimumHeight = dp(56); setOnClickListener { click() } }
            val fav = host?.let { Fav.get(this, it) }
            if (fav != null) r.addView(android.widget.ImageView(this).apply { setImageBitmap(fav) }, LinearLayout.LayoutParams(dp(24), dp(24)))
            else r.addView(ChromeUi.PathIcon(this, icon, ChromeUi.ON_VAR), LinearLayout.LayoutParams(dp(24), dp(24)))
            val txt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            txt.addView(line(title, 16f, ChromeUi.ON_SURFACE))
            if (url != null) txt.addView(line(url, 14f, ChromeUi.PRIMARY))
            r.addView(txt, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(16) })
            actions.forEach { r.addView(it, LinearLayout.LayoutParams(dp(44), dp(48))) }
            g.addView(r, LinearLayout.LayoutParams(-1, -2))
            r.setOnLongClickListener {
                val gone = History.all(this).map { it.second }.filter { u -> if (url != null) pretty(u) == url else searchTerm(u) == title }
                if (gone.isEmpty()) return@setOnLongClickListener false
                AlertDialog.Builder(this).setTitle(title).setMessage("Remove from history?")
                    .setPositiveButton("Remove") { _, _ -> gone.forEach { History.remove(this, it) }; showSuggest() }
                    .setNegativeButton("Cancel", null).show()
                true
            }
        }
        fun refine(fill: String) = action(ChromeUi.REFINE, "Refine") { address.setText(fill); address.setSelection(address.text.length) }
        fun open(x: String) { go(x); closeUrlFocus() }
        fun searchRow(icon: String, x: String) = row(icon, null, x, null, listOf(refine(x))) { open(x) }
        val history = History.all(this)

        if (q.isEmpty()) {
            if (page.startsWith("http")) row(ChromeUi.GLOBE, android.net.Uri.parse(page).host, cur?.title.orEmpty().ifBlank { pretty(page) }, pretty(page), listOf(
                action(ChromeUi.SHARE, "Share") { shareText(page) },
                action(ChromeUi.COPY, "Copy link") { copyText(page) },
                action(ChromeUi.EDIT, "Edit") { address.setText(page); address.setSelection(address.text.length) })) { open(page) }
            // বেশি দেখা সাইটের সারি
            val top = history.filter { it.second.startsWith("http") && searchTerm(it.second) == null }
                .groupBy { android.net.Uri.parse(it.second).host.orEmpty() }.entries.filter { it.key.isNotEmpty() }
                .sortedByDescending { it.value.size }.take(8)
            if (top.isNotEmpty()) {
                val tiles = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                top.forEach { e ->
                    val best = e.value.groupingBy { it.second }.eachCount().maxByOrNull { it.value }!!.key
                    val name = e.value.first { it.second == best }.first.ifBlank { e.key }
                    val tile = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setOnClickListener { open(best) } }
                    val circle = FrameLayout(this).apply { background = bg(ChromeUi.SURFACE, 24) }
                    val fav = Fav.get(this, e.key)
                    val ic: View = if (fav != null) android.widget.ImageView(this).apply { setImageBitmap(fav) } else ChromeUi.PathIcon(this, ChromeUi.GLOBE, ChromeUi.ON_VAR)
                    circle.addView(ic, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
                    tile.addView(circle, LinearLayout.LayoutParams(dp(48), dp(48)))
                    tile.addView(line(name, 12f, ChromeUi.ON_VAR).apply { gravity = Gravity.CENTER; setPadding(dp(4), dp(6), dp(4), 0) }, LinearLayout.LayoutParams(-1, -2))
                    tile.setOnLongClickListener {
                        AlertDialog.Builder(this).setTitle(name).setItems(if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) arrayOf("Open in new tab", "Remove", "Open in Incognito tab") else arrayOf("Open in new tab", "Remove")) { _, i ->
                            if (i == 1) { e.value.forEach { History.remove(this, it.second) }; showSuggest() }
                            else { closeUrlFocus(); openTabNow(newTab(best, null, i == 2)) }
                        }.show()
                        true
                    }
                    tiles.addView(tile, LinearLayout.LayoutParams(dp(76), -2))
                }
                col.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(tiles) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12); bottomMargin = dp(4) })
            }
            val rel = webSuggest(relatedQuery(page)).take(8)
            if (rel.isNotEmpty()) { newGroup("Related to this page"); rel.forEach { searchRow(ChromeUi.SEARCH, it) } }
            val recent = history.mapNotNull { searchTerm(it.second) }.distinct().take(5)
            if (recent.isNotEmpty()) { newGroup("Recent searches"); recent.forEach { searchRow(ChromeUi.HISTORY_CLOCK, it) } }
        } else {
            searchRow(ChromeUi.SEARCH, q)
            // ঠিকানা লিখলে তা বাইরে পাঠানো হয় না
            if (!q.contains("://") && !(q.contains('.') && !q.contains(' '))) webSuggest(q).filter { it != q }.take(5).forEach { searchRow(ChromeUi.SEARCH, it) }
            val bms = Bookmarks.all(this).map { Triple(it.first, it.second, ChromeUi.STAR) }
            val hist = history.map { Triple(it.first, it.second, ChromeUi.GLOBE) }
            (bms + hist).asSequence()
                .filter { it.second.startsWith("http") && it.second != page && searchTerm(it.second) == null && (it.first.contains(q, true) || it.second.contains(q, true)) }
                .distinctBy { it.first.ifBlank { it.second } + "\n" + android.net.Uri.parse(it.second).host }
                .take(6).forEach { m -> row(m.third, android.net.Uri.parse(m.second).host, m.first.ifBlank { pretty(m.second) }, pretty(m.second), listOf(refine(m.second))) { open(m.second) } }
        }
        val old = sugBox as? ScrollView
        if (col.childCount == 0) { hideSuggest(); return }
        val keep = old?.scrollY ?: 0
        val sv = old ?: ScrollView(this).apply { setBackgroundColor(ChromeUi.OMNI_BG); isClickable = true }.also { sugBox = it; content.addView(it, FrameLayout.LayoutParams(-1, -1)) }
        sv.removeAllViews(); sv.addView(col); sv.bringToFront()
        sv.post { sv.scrollTo(0, keep) }
    }

    /** ঠিকানা-বারের মাইক: ফোনের কথা-চেনা পর্দা, ফল সরাসরি খোঁজে যায় */
    private fun omniVoice() {
        try {
            startActivityForResult(Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), 4712)
        } catch (_: Exception) { Toast.makeText(this, "ফোনে ভয়েস-সার্চ পাওয়া যায়নি", Toast.LENGTH_SHORT).show() }
    }
    private fun omniLens() {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("googleapp://lens"))); closeUrlFocus() }
        catch (_: Exception) { Toast.makeText(this, "Google Lens পাওয়া যায়নি", Toast.LENGTH_SHORT).show() }
    }
    private lateinit var swBar: View
    private lateinit var countBox: TextView
    private lateinit var plusBtn: View
    private lateinit var swCount: TextView
    private lateinit var swSearch: EditText
    private var switchQuery = ""
    private lateinit var runBox: TextView
    private var refreshQueued = false
    private var lastOverlay = 0L
    private lateinit var progress: ProgressBar
    private var overlay: View? = null
    private var upd: Updater.Info? = null
    private var updBusy = false
    private var pendingInstall = false
    private lateinit var updBtn: TextView   // নিচের ভাসমান আপডেট বোতাম (AutoReply-এর মতো)
    private var updPct = -1
    private var updTxt = ""
    private lateinit var banner: TextView
    private lateinit var swipe: androidx.swiperefreshlayout.widget.SwipeRefreshLayout
    private val macroHost = object : Macro.Host {
        override fun web(): WebView? = cur?.takeIf { !it.url.startsWith(AGENT) && !it.isHome }?.web
        override fun open(url: String): WebView? = try { newTab(url).web } catch (_: Exception) { null }
    }
    private var fileCb: ValueCallback<Array<Uri>>? = null     // ওয়েবসাইটের "ফাইল বাছুন" অনুরোধ
    private var pendingWebPerm: PermissionRequest? = null     // ক্যামেরা/মাইকের অনুরোধ (Android অনুমতির অপেক্ষায়)

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { scheduleRefresh() }
    }

    private fun statusMark(j: Job) = when (j.status) { "running" -> "⏳ "; "ok" -> "✓ "; "stopped" -> "■ "; else -> "✗ " }

    /** লাইভ আপডেট বারবার এলে ২০০ms-এ একবার আঁকা */
    private fun scheduleRefresh() {
        if (refreshQueued) return
        refreshQueued = true
        handler.postDelayed({ refreshQueued = false; refreshAll() }, 200)
    }

    /** সব ট্যাব, প্রগ্রেস বার, চলমান-সংখ্যা ও ট্যাব তালিকা এখনকার অবস্থায় আনে */
    private fun refreshAll() {
        val homeJs = "var e=document.getElementById('jobs');if(e)e.innerHTML=${JSONObject.quote(Home.jobsHtml())}"
        tabs.forEach { t ->
            val j = t.jobKey?.let { Jobs.find(it) }
            when {
                t.isHome -> t.web.evaluateJavascript(homeJs, null)
                j != null -> { t.title = statusMark(j) + j.title; t.web.evaluateJavascript("if(window.upd)upd(${Home.state(j)})", null) }
            }
        }
        val n = Jobs.running()
        runBox.visibility = if (n > 0) View.VISIBLE else View.GONE
        runBox.text = "⟳ $n"
        syncProgress(); updateBar()
        val now = System.currentTimeMillis()
        if (overlay != null && now - lastOverlay > 1000) showSwitcher()
    }

    /** চলমান (বা আটকে থাকা) কাজ জোর করে থামায়: Termux-এ প্রক্রিয়া মারে, তালিকায় "বন্ধ করা হয়েছে" দেখায় */
    private fun killJob(j: Job) {
        AlertDialog.Builder(this).setTitle("কাজ থামাবেন?")
            .setMessage("“${j.title}” Termux-এ থামানো হবে। এরপর তালিকা থেকে 🗑 দিয়ে মুছতে পারবেন।")
            .setPositiveButton("থামান") { _, _ ->
                Runner.kill(this, j)
                j.status = "stopped"; j.end = System.currentTimeMillis(); j.reattach = false
                j.out = (j.out + "\n(আপনি থামিয়েছেন)").trim()
                Jobs.save(this); scheduleRefresh()
            }
            .setNegativeButton("না", null).show()
    }

    /** শেষ হওয়া সব কাজ মুছে তালিকা পরিষ্কার করে (চলমানগুলো থাকে) */
    private fun clearFinishedJobs() {
        val n = Jobs.clearFinished()
        Jobs.save(this)
        Toast.makeText(this, if (n > 0) "$n টি শেষ হওয়া কাজ মুছেছে" else "মোছার মতো শেষ হওয়া কাজ নেই", Toast.LENGTH_SHORT).show()
        if (overlay != null) showSwitcher()
        scheduleRefresh()
    }

    /** কাজের ট্যাব খোলা থাকলে ওপরের প্রগ্রেস বার পেজ-লোডের মতো চলে: শতাংশ জানলে ভরে, নইলে ঘুরতে থাকে */
    private fun syncProgress() {
        val j = cur?.jobKey?.let { Jobs.find(it) } ?: return
        if (j.status == "running") {
            progress.visibility = View.VISIBLE
            progress.isIndeterminate = j.pct < 0
            if (j.pct >= 0) progress.progress = j.pct
        } else { progress.isIndeterminate = false; progress.visibility = View.GONE }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun bg(color: Int, r: Int = 20, stroke: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat(); if (stroke != 0) setStroke(dp(2), stroke)
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        try { java.io.File(filesDir, "offline_model.task").delete(); java.io.File(filesDir, "offline_model.tmp").delete() } catch (_: Exception) {}   // বাদ দেওয়া অফলাইন মডেলের ফাইল থাকলে জায়গা খালি
        AgentBus.catOverride = { id -> Store.prefs(this).getString("agcat_$id", "") }
        val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        ChromeUi.dark = when (Store.prefs(this).getInt("theme", 1)) { 0 -> night; 2 -> true; else -> false }
        if (ChromeUi.dark) setTheme(R.style.AppThemeDark)
        window.statusBarColor = ChromeUi.SURFACE
        window.navigationBarColor = ChromeUi.SURFACE
        window.decorView.systemUiVisibility = if (ChromeUi.dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            (if (android.os.Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
        desktop = Store.prefs(this).getBoolean("desktop", false)
        autoSwitch = Store.prefs(this).getBoolean("autoswitch", true)
        AgentBrowser.start(this, agentHost)   // CLI-দের ব্রাউজার-হাত (127.0.0.1:7691)
        Sites.ensureReserve(this)            // রিজার্ভ ওয়ার্কস্পেস (তালিকার উপরে, অটো সুইচের বাইরে)
        RemoteRules.load(this); RemoteRules.refresh(this, true)   // রিপোর অটো-ক্লিক নিয়ম

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(ChromeUi.SURFACE) }
        // ট্যাব বদলে ফোকাস-থাকা ভিউ সরলে Android যেন ঠিকানা-বারকে নিজে ফোকাস না দেয় (দিলে পাতার বদলে লিংক-সম্পাদনা খুলে যেত)
        root.isFocusableInTouchMode = true
        if (android.os.Build.VERSION.SDK_INT >= 26) root.defaultFocusHighlightEnabled = false
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, dp(6), 0); setBackgroundColor(ChromeUi.SURFACE)
        }
        fun icon(t: String, size: Float = 22f, click: () -> Unit) = TextView(this).apply {
            text = t; textSize = size; gravity = Gravity.CENTER; setTextColor(ChromeUi.ON_VAR)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(44)); setOnClickListener { click() }
        }
        // ---- Chrome-এর টুলবার: হোম | ঠিকানা-পিল | (চলমান কাজ) | ট্যাব-সংখ্যা | ⋮ ----
        fun cBtn(path: String, w: Int = 48, click: () -> Unit): View = FrameLayout(this).apply {
            addView(ChromeUi.PathIcon(this@MainActivity, path, ChromeUi.ON_VAR), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            layoutParams = LinearLayout.LayoutParams(dp(w), dp(56)); setOnClickListener { click() }
        }
        val homeBtn = cBtn(ChromeUi.HOME) { val h = Store.prefs(this).getString("homepage", "").orEmpty(); if (h.isEmpty()) openHome() else go(h) }
        bar.addView(homeBtn)
        // ঠিকানায় চাপলে Chrome-এর মতো: বাকি বোতাম সরে, বাঁয়ে ফেরার তীর, ডানে ✕
        val urlBack = cBtn(ChromeUi.BACK) { closeUrlFocus() }
        urlBack.visibility = View.GONE
        bar.addView(urlBack)
        val urlClear = cBtn(ChromeUi.CLOSE, 40) { address.setText("") }
        urlClear.visibility = View.GONE
        siteIcon = ChromeUi.PathIcon(this, ChromeUi.TUNE, ChromeUi.ON_VAR, 20)
        val urlMic = cBtn(ChromeUi.MIC, 44) { omniVoice() }
        val urlLens = cBtn(ChromeUi.LENS, 44) { omniLens() }
        listOf(urlMic, urlLens).forEach { it.visibility = View.GONE }
        fun urlButtons() {
            val f = address.hasFocus(); val empty = address.text.isEmpty()
            urlMic.visibility = if (f && empty) View.VISIBLE else View.GONE
            urlLens.visibility = urlMic.visibility
            urlClear.visibility = if (f && !empty) View.VISIBLE else View.GONE
        }
        address = EditText(this).apply {
            setSingleLine(); textSize = 16f; hint = "Search or type web address"; background = null
            setTextColor(ChromeUi.ON_SURFACE); setHintTextColor(ChromeUi.HINT)
            setPadding(dp(10), 0, dp(14), 0); imeOptions = EditorInfo.IME_ACTION_GO
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI or android.text.InputType.TYPE_CLASS_TEXT
            setOnEditorActionListener { _, a, e ->
                if (a == EditorInfo.IME_ACTION_GO || (e != null && e.keyCode == KeyEvent.KEYCODE_ENTER)) { if (text.isNotBlank()) go(text.toString()); true } else false
            }
            setOnFocusChangeListener { v, f ->
                urlFocusUi?.invoke(f)
                if (!f) hideSuggest()
                if (f) { (v as EditText).setText(""); v.hint = "Search Google or type URL" } else handler.post { updateBar() }
                                if (f) v.post { if (v.hasFocus()) showSuggest() }
            }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(e: android.text.Editable?) { if (hasFocus()) { urlButtons(); showSuggest() } }
                override fun beforeTextChanged(x: CharSequence?, st: Int, c: Int, af: Int) {}
                override fun onTextChanged(x: CharSequence?, st: Int, b: Int, c: Int) {}
            })
                    }
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = bg(ChromeUi.CONTAINER, 22); setPadding(dp(14), 0, 0, 0)
        }
        pillBox = pill
        address.setOnLongClickListener { v ->
            val u = curPageUrl()
            if (v.hasFocus() || u == null) false   // লেখার সময় সাধারণ কপি/পেস্ট মেনু
            else { copyText(u); true }
        }
        pill.addView(siteIcon, LinearLayout.LayoutParams(dp(20), dp(20)))
        pill.addView(address, LinearLayout.LayoutParams(0, -1, 1f))
        pill.addView(urlClear, LinearLayout.LayoutParams(dp(40), dp(40)))
        pill.addView(urlMic, LinearLayout.LayoutParams(dp(44), dp(40)))
        pill.addView(urlLens, LinearLayout.LayoutParams(dp(44), dp(40)))
        bar.addView(pill, LinearLayout.LayoutParams(0, dp(40), 1f).apply { setMargins(0, 0, dp(4), 0) })
        plusBtn = cBtn(ChromeUi.ADD) { newTab(null); openHome() }
        bar.addView(plusBtn)
        deskBtn = TextView(this)   // দৃশ্যমান নয়: ডেস্কটপ সাইট এখন মেনুর চেকবক্স (Chrome-এর মতো)
        runBox = TextView(this).apply {
            textSize = 12f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = bg(Color.parseColor("#F59E0B"), 13); visibility = View.GONE
            setPadding(dp(8), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(-2, dp(26)).apply { setMargins(dp(4), 0, dp(2), 0) }
            setOnClickListener { showSwitcher() }
        }
        bar.addView(runBox)
        countBox = TextView(this).apply {
            textSize = 12f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(ChromeUi.ON_VAR)
            includeFontPadding = false
            background = bg(Color.TRANSPARENT, 4, ChromeUi.ON_VAR)
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply { setMargins(dp(6), 0, dp(6), 0) }
            setOnClickListener { val m = this@MainActivity; if (m.overlay?.parent != null) m.hideSwitcher() else { m.overlay = null; m.showSwitcher() } }
        }
        countBox.setOnLongClickListener {
            ChromeUi.showMenu(this, countBox, emptyList(), listOf<ChromeUi.E>(
                ChromeUi.E.Row(1, "Close tab", ChromeUi.CLOSE), ChromeUi.E.Row(2, Cs.newTab, ChromeUi.ADD_BOX), ChromeUi.E.Row(3, Cs.newIncognito, ChromeUi.INCOGNITO))) { id ->
                when (id) { 1 -> cur?.let { closeTab(it) }; 2 -> { newTab(null); openHome() }; 3 -> newIncognito() }
            }
            true
        }
        bar.addView(countBox)
        val dots = cBtn(ChromeUi.MORE) {}
        dots.setOnClickListener { menu(dots) }
        bar.addView(dots)
        bar.elevation = 0f
        topBar = bar
        urlFocusUi = { f ->
            val normal = if (f) View.GONE else View.VISIBLE
            homeBtn.visibility = normal; countBox.visibility = normal; dots.visibility = normal
            if (f) { plusBtn.visibility = View.GONE; runBox.visibility = View.GONE }
            bar.setBackgroundColor(if (f) ChromeUi.OMNI_BG else ChromeUi.SURFACE)
            bar.setPadding(if (f) dp(8) else 0, 0, if (f) dp(8) else dp(6), 0)
            pill.background = if (f) bg(ChromeUi.SURFACE, 16) else bg(ChromeUi.CONTAINER, 22)
            pill.setPadding(if (f) dp(4) else dp(14), 0, 0, 0)
            (pill.layoutParams as LinearLayout.LayoutParams).apply { height = dp(if (f) 48 else 40); rightMargin = if (f) 0 else dp(4) }
            pill.requestLayout()
            if (f) siteIcon.visibility = View.GONE
            urlButtons()
        }
        root.addView(bar)
        // ট্যাব-গ্রিডের Chrome-ধাঁচের বার: "+ নতুন ট্যাব" বাঁয়ে, ⋮ ডানে (গ্রিড খুললে মূল বারের জায়গায় আসে)
        val sw = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(ChromeUi.SURFACE); visibility = View.GONE }
        val swRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(8), dp(4), 0) }
        val ntBtn = FrameLayout(this).apply {
            background = bg(ChromeUi.PRIMARY, 12); contentDescription = Cs.newTab; setOnClickListener { newTab(null); openHome() }
            addView(ChromeUi.PathIcon(this@MainActivity, ChromeUi.ADD, Color.WHITE), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        }
        swRow.addView(ntBtn, LinearLayout.LayoutParams(dp(40), dp(40)))
        swRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        swCount = TextView(this).apply {
            textSize = 12f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(ChromeUi.ON_SURFACE); includeFontPadding = false
            background = bg(Color.TRANSPARENT, 5, ChromeUi.ON_SURFACE); text = tabs.size.toString()
        }
        val seg = FrameLayout(this).apply { background = bg(ChromeUi.SURFACE, 16, ChromeUi.CONTAINER); setPadding(dp(14), dp(6), dp(14), dp(6)) }
        seg.addView(swCount, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        val segBox = FrameLayout(this).apply { background = bg(ChromeUi.CONTAINER, 22); setPadding(dp(4), dp(4), dp(4), dp(4)) }
        segBox.addView(seg, FrameLayout.LayoutParams(dp(60), dp(34)))
        swRow.addView(segBox, LinearLayout.LayoutParams(dp(70), dp(42)))
        swRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val swDots = cBtn(ChromeUi.MORE, 44) {}
        swDots.setOnClickListener { switcherMenu(swDots) }
        swRow.addView(swDots)
        sw.addView(swRow, LinearLayout.LayoutParams(-1, dp(56)))
        swSearch = EditText(this).apply {
            hint = Cs.searchTabs; setSingleLine(); textSize = 17f; setTextColor(ChromeUi.ON_SURFACE); setHintTextColor(ChromeUi.ON_VAR)
            background = bg(ChromeUi.CONTAINER, 24); setPadding(dp(20), 0, dp(20), 0)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(e: android.text.Editable?) { switchQuery = e?.toString().orEmpty(); if (overlay != null) showSwitcher() }
                override fun beforeTextChanged(x: CharSequence?, st: Int, c: Int, af: Int) {}
                override fun onTextChanged(x: CharSequence?, st: Int, b: Int, c: Int) {}
            })
        }
        sw.addView(swSearch, LinearLayout.LayoutParams(-1, dp(48)).apply { setMargins(dp(16), dp(8), dp(16), dp(8)) })
        swBar = sw
        root.addView(sw, LinearLayout.LayoutParams(-1, -2))
        addrActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setBackgroundColor(ChromeUi.SURFACE); setPadding(dp(8), dp(4), dp(8), dp(6)); visibility = View.GONE
        }
        root.addView(addrActions, LinearLayout.LayoutParams(-1, -2))
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; visibility = View.GONE }
        root.addView(progress, LinearLayout.LayoutParams(-1, dp(3)))
        banner = TextView(this).apply {
            textSize = 14f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#2563EB"))
            setPadding(dp(12), dp(10), dp(12), dp(10)); visibility = View.GONE; setOnClickListener { startUpdate() }
        }
        root.addView(banner, LinearLayout.LayoutParams(-1, -2))
        findBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(ChromeUi.SURFACE); setPadding(dp(16), 0, dp(4), 0); visibility = View.GONE
        }
        findInput = EditText(this).apply {
            hint = Cs.findInPage; setSingleLine(); textSize = 16f; background = null; setTextColor(ChromeUi.ON_SURFACE)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) { runFind(s?.toString() ?: "") }
            })
        }
        findCount = TextView(this).apply { textSize = 14f; setTextColor(ChromeUi.ON_VAR); setPadding(dp(8), 0, dp(8), 0) }
        findBar.addView(findInput, LinearLayout.LayoutParams(0, dp(56), 1f))
        findBar.addView(findCount)
        findBar.addView(View(this).apply { setBackgroundColor(ChromeUi.DIVIDER) }, LinearLayout.LayoutParams(dp(1), dp(24)))
        findBar.addView(cBtn("M7.41,15.41L12,10.83l4.59,4.58L18,14l-6,-6 -6,6z") { cur?.web?.findNext(false) })
        findBar.addView(cBtn("M7.41,8.59L12,13.17l4.59,-4.58L18,10l-6,6 -6,-6z") { cur?.web?.findNext(true) })
        findBar.addView(cBtn(ChromeUi.CLOSE) { closeFind() })
        root.addView(findBar, LinearLayout.LayoutParams(-1, -2))
        content = FrameLayout(this)
        // টেনে রিফ্রেশ: শুধু সাধারণ ওয়েবপেজে, পেজ একদম ওপরে থাকলে। চ্যাট-ওয়ার্কস্পেসে বন্ধ (ভেতরের স্ক্রলে ভুলে রিলোড হয়ে লেখা হারাত) — সেখানে ↻ বোতাম আছে
        swipe = androidx.swiperefreshlayout.widget.SwipeRefreshLayout(this).apply {
            addView(content, ViewGroup.LayoutParams(-1, -1))
            setOnChildScrollUpCallback { _, _ -> val t = cur; t == null || t.site != null || t.jobKey != null || overlay != null || t.web.scrollY > 0 }
            setOnRefreshListener { reloadCur(); handler.postDelayed({ isRefreshing = false }, 1500L) }
        }
        root.addView(swipe, LinearLayout.LayoutParams(-1, 0, 1f))
        // নিচে ভাসমান আপডেট বোতাম (AutoReply-এর মতো): নতুন সংস্করণ থাকলে মূল পেজে দেখায়; চাপলে বোতামটাই প্রগ্রেস বার হয়ে যায়
        updBtn = object : TextView(this) {
            private val fp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            private val tp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = android.graphics.Paint.Align.CENTER
                color = Color.WHITE
                textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 17f, resources.displayMetrics)
            }
            override fun onDraw(c: Canvas) {
                if (updBusy) {
                    val w = width.toFloat(); val h = height.toFloat(); val r = h / 2
                    fp.color = Color.parseColor("#7DB894")
                    c.drawRoundRect(0f, 0f, w, h, r, r, fp)
                    if (updPct >= 0) {
                        fp.color = ChromeUi.PRIMARY
                        c.save(); c.clipRect(0f, 0f, w * updPct / 100f, h)
                        c.drawRoundRect(0f, 0f, w, h, r, r, fp)
                        c.restore()
                    }
                }
                super.onDraw(c)
                if (updBusy && updTxt.isNotEmpty()) {
                    val y = height / 2f - (tp.descent() + tp.ascent()) / 2f
                    c.drawText(updTxt, width / 2f, y, tp)
                }
            }
        }.apply {
            text = "Update"; textSize = 22f; includeFontPadding = false
            setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
            background = bg(ChromeUi.PRIMARY, 26)
            elevation = dp(6).toFloat(); visibility = View.GONE
            setOnClickListener { if (!updBusy) startUpdate() }
        }
        val frame = FrameLayout(this)
        frame.addView(root, FrameLayout.LayoutParams(-1, -1))
        frame.addView(updBtn, FrameLayout.LayoutParams(dp(170), dp(52), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(27) })
        setContentView(frame)
        applyBarPosition()

        // আগের চালুর ইনকগনিটো প্রোফাইল (অ্যাপ হঠাৎ বন্ধ হলে থেকে যেতে পারে) মুছে দিই
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
                ProfileStore.getInstance().allProfileNames.filter { it.startsWith("incog_") }.forEach { try { ProfileStore.getInstance().deleteProfile(it) } catch (_: Exception) {} }
        } catch (_: Exception) {}
        // একবারের পরিষ্কার: আগের স্বয়ংক্রিয় কপিতে মিশে যাওয়া পুরনো GitHub লগইন মুছে দিই, যাতে প্রতিটি জায়গায় নতুন করে ঠিক অ্যাকাউন্টে লগইন করা যায়
        if (!Store.prefs(this).getBoolean("gh_reset_v1", false)) {
            ghClearAll(); Store.prefs(this).edit().putBoolean("gh_reset_v1", true).apply()
            Toast.makeText(this, "GitHub লগইন রিসেট হয়েছে — প্রতিটি ওয়ার্কস্পেসে নিজের অ্যাকাউন্টে লগইন করুন", Toast.LENGTH_LONG).show()
        }
        watchNetwork()
        try { java.io.File(cacheDir, "up").listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 24 * 3600 * 1000L) it.deleteRecursively() } } catch (_: Exception) {}
        restore()
        if (tabs.isEmpty()) { newTab(null); openHome() }
        handleIntent(intent)
    }

    /** ↻ বোতাম/টেনে রিফ্রেশ/মেনু — সব একই কাজ */
    private fun reloadCur() {
        val t = cur ?: return
        when {
            t.isHome -> loadHome(t)
            t.jobKey != null -> scheduleRefresh()
            else -> t.web.reload()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        if (Macro.onResult(this, rc, res, data)) return
        if (rc == 4712) {
            val said = data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (res == RESULT_OK && !said.isNullOrBlank()) { go(said); closeUrlFocus() }
            return
        }
        if (rc == 4711) {
            val cb = fileCb; fileCb = null
            if (cb == null) return
            // একাধিক ছবি: clipData-র সব ছবি + data.data নিই
            val uris = linkedSetOf<Uri>()
            if (res == RESULT_OK && data != null) {
                data.clipData?.let { cd -> for (k in 0 until cd.itemCount) cd.getItemAt(k).uri?.let { uris.add(it) } }
                data.data?.let { uris.add(it) }
            }
            if (uris.isEmpty()) { cb.onReceiveValue(null); return }
            // বাছাইয়ের অ্যাপের অস্থায়ী অনুমতি হারিয়ে যেতে পারে (Chrome-এর মতো) — তাই ফাইলগুলো নিজের ক্যাশে কপি করে সেটা দিই
            Thread {
                val out = uris.map { copyPicked(it) ?: it }
                runOnUiThread { cb.onReceiveValue(out.toTypedArray()) }
            }.start()
        }
    }

    /** বাছাই করা ফাইল ক্যাশে নাম-সহ কপি করে file:// ঠিকানা দেয়; না পারলে null (তখন আসল ঠিকানাই যায়) */
    private fun copyPicked(u: Uri): Uri? = try {
        if (u.scheme == "file") null else {
            var name = "file"
            contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.let { name = it }
            }
            name = name.replace('/', '_').ifBlank { "file" }
            val dir = java.io.File(cacheDir, "up/" + System.nanoTime()); dir.mkdirs()
            val f = java.io.File(dir, name)
            contentResolver.openInputStream(u)?.use { i -> f.outputStream().use { o -> i.copyTo(o) } } ?: throw Exception("empty")
            Uri.fromFile(f)
        }
    } catch (_: Exception) { null }

    /** কিবোর্ড/পেস্ট থেকে আসা ছবি পড়ে ওয়েবপেজে "পেস্ট" হিসেবে পাঠায় */
    private fun pasteImage(w: WebView, uri: Uri, mime0: String?) {
        val mime = if (mime0 != null && mime0.startsWith("image/")) mime0 else "image/png"
        Thread {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw Exception("empty")
                if (bytes.size > 12_000_000) { runOnUiThread { Toast.makeText(this, "ছবিটা অনেক বড় (১২ MB-র বেশি)", Toast.LENGTH_LONG).show() }; return@Thread }
                val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                val ext = mime.substringAfter('/').substringBefore('+').ifBlank { "png" }
                val js = Sites.pasteImageJs(b64, mime, "image.$ext")
                runOnUiThread {
                    w.evaluateJavascript(js) { r ->
                        if (r == null || !(r.contains("pasted") || r.contains("input")))
                            Toast.makeText(this, "ছবি বসানো যায়নি — ＋ চেপে গ্যালারি থেকে দিন", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (_: Exception) { runOnUiThread { Toast.makeText(this, "ক্লিপবোর্ডের ছবি পড়া যায়নি", Toast.LENGTH_LONG).show() } }
        }.start()
    }

    /** ওয়েবসাইট ক্যামেরা/মাইক চাইলে: আগে ব্যবহারকারীকে জিজ্ঞেস, তারপর Android-এর অনুমতি, তারপর সাইটকে দেওয়া */
    private fun askWebPermission(r: PermissionRequest) {
        val need = mutableListOf<String>(); val names = mutableListOf<String>()
        r.resources.forEach {
            when (it) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> { need.add(android.Manifest.permission.CAMERA); names.add("ক্যামেরা") }
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> { need.add(android.Manifest.permission.RECORD_AUDIO); names.add("মাইক্রোফোন") }
            }
        }
        if (need.isEmpty()) { r.deny(); return }
        if ((android.Manifest.permission.CAMERA in need && !siteOn("cam")) || (android.Manifest.permission.RECORD_AUDIO in need && !siteOn("mic"))) { r.deny(); return }
        val keys = need.map { permKey(r.origin.toString(), if (it == android.Manifest.permission.CAMERA) "cam" else "mic") }
        val saved = if (cur?.incognito == true) emptyList() else keys.map { Store.prefs(this).getString(it, null) }
        if (saved.any { it == "block" }) { r.deny(); return }
        fun remember(v: String) { if (cur?.incognito != true) Store.prefs(this).edit().apply { keys.forEach { putString(it, v) } }.apply() }
        fun allow() {
            val missing = need.filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
            if (missing.isEmpty()) r.grant(r.resources) else { pendingWebPerm = r; requestPermissions(missing.toTypedArray(), 4712) }
        }
        if (saved.isNotEmpty() && saved.all { it == "allow" }) { allow(); return }
        AlertDialog.Builder(this).setTitle("অনুমতি চাইছে")
            .setMessage("${r.origin.host ?: r.origin} এই সাইটটি ${names.joinToString(" ও ")} ব্যবহার করতে চায়। দেবেন?")
            .setPositiveButton("দিন") { _, _ -> remember("allow"); allow() }
            .setNegativeButton("না") { _, _ -> remember("block"); r.deny() }
            .setOnCancelListener { r.deny() }.show()
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); handleIntent(i) }
    private fun handleIntent(i: Intent?) {
        val u = i?.data?.toString() ?: return
        i?.data = null   // আবার চালু হলে একই লিংক দ্বিতীয়বার না খোলার জন্য
        if (!(u.startsWith("http://") || u.startsWith("https://"))) return
        newTab(null); go(u)
    }

    override fun onResume() {
        super.onResume()
        Updater.fg = true
        Reopen.done(this)   // আপডেটের পর অ্যাপ খুলে গেছে: "আবার খুলতে হবে" চিহ্ন ও নোটিফিকেশন মুছি
        AutoUpdate.fg = true; AutoUpdate.schedule(this)
        Updater.onFail = { runOnUiThread { if (updBusy) resetUpd() } }
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(rx, IntentFilter(REFRESH), Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(rx, IntentFilter(REFRESH))
        Live.onUpdate = { _ -> handler.post { scheduleRefresh() } }
        Keep.webUntil = 0L
        // অন্য অ্যাপ থেকে ফিরলে যেসব চলমান কাজের লাইভ সংযোগ ছিঁড়ে গেছে সেগুলো এখনই আবার জুড়ি
        try { Runner.reconnect(this, 3000L, true) } catch (_: Exception) {}
        retryErrorTabs()
        // ফিরে এলে প্রতিটি সাইটকে "আবার দেখো" সংকেত: ছেঁড়া স্ট্রিম থাকলে সাইট নিজেই উত্তর/অবস্থা আবার টেনে আনে
        tabs.forEachIndexed { i, t -> if (t.jobKey == null && !t.isHome && t.sleepUrl.isEmpty() && t.url.startsWith("http")) handler.postDelayed({ if (tabs.contains(t))
            try { t.web.resumeTimers(); t.web.evaluateJavascript("try{window.dispatchEvent(new Event('online'));window.dispatchEvent(new Event('focus'));document.dispatchEvent(new Event('visibilitychange'))}catch(e){}", null) } catch (_: Exception) {} }, if (t === cur) 0L else 600L * (i + 1)) }
        // অনুমতি/ইনস্টল বদলে থাকলে হোম পেজ নতুন করে আঁকি
        cur?.let { if (it.isHome) loadHome(it) }
        scheduleRefresh()
        askRunPermission()
        askBackgroundSetup()
        handler.postDelayed({ if (!isFinishing) { termuxHealthCheck(); offerTermuxSetup() } }, 2000L)
        if (pendingInstall && packageManager.canRequestPackageInstalls()) { pendingInstall = false; startUpdate() }
        handler.removeCallbacks(updCheck); updCheck.run()
        handler.removeCallbacks(jobSaver); handler.postDelayed(jobSaver, 5000L)
        handler.removeCallbacks(siteWatcher); handler.postDelayed(siteWatcher, 6000L); handler.removeCallbacks(popWatcher); handler.postDelayed(popWatcher, 2000L)
        handler.removeCallbacks(agentTick); handler.postDelayed(agentTick, 15000L); handler.removeCallbacks(sleeper); handler.postDelayed(sleeper, 60000L)
    }

    // কোনো সময়ের বাধা নেই: অ্যাপ খুললেই খোঁজে, আর সামনে থাকলে প্রতি ২০ সেকেন্ডে আবার খোঁজে
    private val updCheck = object : Runnable {
        override fun run() {
            // সামনে থাকা অবস্থায় নিয়মিত অবস্থা সংরক্ষণ: আপডেট বসে প্রসেস মারা গেলেও ট্যাব/চ্যাট আগের জায়গায় ফেরে
            try { save() } catch (_: Exception) {}
            Thread { val i = Updater.check(); runOnUiThread { if (i != null) { upd = i.takeIf { it.v > Updater.curVer(this@MainActivity) } }; showBanner(); autoStartUpdate() } }.start()
            handler.postDelayed(this, 20000L)
        }
    }

    /** অ্যাপ খোলা অবস্থায় নতুন সংস্করণ এলে বোতাম না চাপলেও নিজে থেকে শুরু হয় (AutoReply-এর মতো): বোতামটাই প্রগ্রেস বার হয়ে যায়।
     *  প্রতি সংস্করণে একবারই; বাতিল করলে আবার জোর করে না, তখন বোতাম ব্যবহার করা যাবে। "অজানা উৎস" অনুমতি না থাকলে সেটিংস-পর্দা জোর করে খোলে না */
    private fun autoStartUpdate() {
        val u = upd ?: return
        if (updBusy || isFinishing || !packageManager.canRequestPackageInstalls()) return
        val p = Store.prefs(this)
        if (p.getInt("fg_auto_v", 0) == u.v) return
        p.edit().putInt("fg_auto_v", u.v).apply()
        startUpdate()
    }

    // ব্যানার আর নেই: নতুন সংস্করণ এলে নিচের বোতাম দেখায়, আর আপডেট নিজে নিজেও ব্যাকগ্রাউন্ডে হয়ে যায়
    private fun showBanner() { banner.visibility = View.GONE; refreshUpdBtn() }

    /** বোতাম যেকোনো ট্যাব/পেজের নিচে দেখায় (নতুন সংস্করণ থাকলে বা আপডেট চলার সময়); নতুন সংস্করণ না থাকলে লুকানো থাকে।
     *  শুধু ট্যাব-তালিকা খোলা থাকলে বা পূর্ণ-পর্দা ভিডিও চলার সময় লুকায় */
    private fun refreshUpdBtn() {
        if (!::updBtn.isInitialized) return
        val switcherOpen = overlay?.parent != null
        val show = (upd != null || updBusy) && !switcherOpen && customView == null
        if (!updBusy) updBtn.text = if (packageManager.canRequestPackageInstalls()) "Update" else "Allow update"
        updBtn.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun resetUpd() {
        updBusy = false; updPct = -1; updTxt = ""
        updBtn.setTextColor(Color.WHITE)
        updBtn.invalidate(); refreshUpdBtn()
    }

    private fun startUpdate() {
        val u = upd ?: return
        if (updBusy) return
        if (!packageManager.canRequestPackageInstalls()) {
            pendingInstall = true
            Toast.makeText(this, "\"Allow from this source\" চালু করে ফিরে আসুন — আপডেট নিজেই শুরু হবে", Toast.LENGTH_LONG).show()
            startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        // বোতামটাই প্রগ্রেস বার; অ্যাপ সামনে থাকায় নিশ্চিত-পর্দা স্বাভাবিক (নীরব ইনস্টল ব্যাকগ্রাউন্ডে নিজে হয়)
        updBusy = true; updPct = 0; updTxt = "0%"
        updBtn.setTextColor(Color.argb(115, 255, 255, 255))
        updBtn.invalidate(); refreshUpdBtn()
        runInstall(u, false)
    }

    private fun runInstall(u: Updater.Info, silent: Boolean) {
        try { save(true) } catch (_: Exception) {}   // ইনস্টলের ঠিক আগে অবস্থা সংরক্ষণ (সিঙ্ক্রোনাস: প্রসেস মরার আগেই ডিস্কে পৌঁছাক)
        Thread {
            val err = Updater.install(this, u.url, silent) { p -> runOnUiThread { updPct = p; updTxt = if (p < 100) "$p%" else "Installing…"; updBtn.invalidate() } }
            runOnUiThread {
                if (err != null) { resetUpd(); Toast.makeText(this, "আপডেট শুরু হয়নি ($err)", Toast.LENGTH_LONG).show() }
                else handler.postDelayed({ if (updBusy) resetUpd() }, 180000L)
            }
        }.start()
    }

    /** সব প্রোফাইলের (প্রতিটি ওয়ার্কস্পেসের) লগইন-কুকি জোর করে ডিস্কে লিখি — নইলে অ্যাপ হঠাৎ বন্ধ/আপডেট হলে সদ্য-লগইনের কুকি হারিয়ে যেতে পারে */
    private fun flushCookies() {
        try { CookieManager.getInstance().flush() } catch (_: Exception) {}
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
                ProfileStore.getInstance().allProfileNames.forEach { try { ProfileStore.getInstance().getProfile(it)?.cookieManager?.flush() } catch (_: Exception) {} }
        } catch (_: Exception) {}
    }
    private val flushRun = Runnable { flushCookies() }

    override fun onPause() {
        super.onPause()
        flushCookies()
        Updater.fg = false
        AutoUpdate.fg = false; AutoUpdate.kick(this, 60_000L)
        handler.removeCallbacks(updCheck); handler.removeCallbacks(jobSaver); handler.removeCallbacks(siteWatcher); handler.removeCallbacks(popWatcher); handler.removeCallbacks(agentTick); handler.removeCallbacks(sleeper)
        try { unregisterReceiver(rx) } catch (_: Exception) {}
        Live.onUpdate = null
        // সাইটের ট্যাব খোলা থাকলে ব্যাকগ্রাউন্ডেও সচল রাখি (ফোরগ্রাউন্ড সার্ভিস + CPU/Wi-Fi জাগানো)
        if (tabs.any { it.jobKey == null && !it.isHome && it.url.startsWith("http") }) {
            Keep.webUntil = System.currentTimeMillis() + 3 * 60 * 60 * 1000L
            KeepAliveService.start(this)
        }
        save()
    }

    override fun onDestroy() {
        super.onDestroy()
        try { netCb?.let { getSystemService(android.net.ConnectivityManager::class.java).unregisterNetworkCallback(it) } } catch (_: Exception) {}
        flushCookies()
        tabs.forEach { it.web.destroy() }
    }

    // ---------- নেট ফিরলে ত্রুটির পাতা নিজে থেকে আবার খোলা ----------
    private var netCb: android.net.ConnectivityManager.NetworkCallback? = null
    private fun watchNetwork() {
        try {
            val cm = getSystemService(android.net.ConnectivityManager::class.java)
            val cb = object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(n: android.net.Network) { handler.post { retryErrorTabs() } }
            }
            cm.registerDefaultNetworkCallback(cb); netCb = cb
        } catch (_: Exception) {}
    }
    private fun retryErrorTabs() {
        tabs.toList().forEach { t ->
            val u = t.errUrl
            if (u != null) { t.errUrl = null; try { t.web.loadUrl(u) } catch (_: Exception) {} }
        }
    }

    // ---------- ট্যাব ----------
    private fun newTab(url: String?, site: String? = null, incognito: Boolean = false, reuseProfile: String? = null): Tab {
        val w = object : WebView(this@MainActivity) {
            // কিবোর্ডের (Gboard ইত্যাদি) ক্লিপবোর্ড/স্ক্রিনশট থেকে ছবি পাঠানো: ওয়েবভিউকে জানাতে হয় যে এই ঘর ছবি নিতে পারে
            override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
                val ic = super.onCreateInputConnection(outAttrs) ?: return null
                EditorInfoCompat.setContentMimeTypes(outAttrs, arrayOf("image/png", "image/jpeg", "image/gif", "image/webp"))
                return InputConnectionCompat.createWrapper(ic, outAttrs) { info, flags, _ ->
                    if ((flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0) {
                        try { info.requestPermission() } catch (_: Exception) { return@createWrapper false }
                    }
                    pasteImage(this, info.contentUri, info.description.getMimeType(0))
                    true
                }
            }
        }
        // আলাদা লগইন-প্রোফাইল WebView-এর অন্য কোনো কাজের আগেই বসাতে হয়; না বসলে লগইন মিশে যেত, তাই তখন সাইট লোডই করি না
        var siteOk: String? = null
        if (site != null) {
            siteOk = try {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                    val pn = Sites.profile(site)
                    ProfileStore.getInstance().getOrCreateProfile(pn)
                    WebViewCompat.setProfile(w, pn); site
                } else null
            } catch (_: Exception) { null }
            if (siteOk == null) Toast.makeText(this, "আলাদা লগইন চালু করা যায়নি — Android System WebView আপডেট করুন", Toast.LENGTH_LONG).show()
        }
        var incName: String? = null
        if (incognito) {
            incName = try {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                    val nm = reuseProfile ?: ("incog_" + System.nanoTime())
                    ProfileStore.getInstance().getOrCreateProfile(nm); WebViewCompat.setProfile(w, nm); nm
                } else null
            } catch (_: Exception) { null }
        }
        val t = Tab(w)
        w.addJavascriptInterface(blobBridge, "DailyDl")
        w.addJavascriptInterface(MacroBridge(this), "DailyMacro"); Macro.host = macroHost   // অটো-রেকর্ডার
        w.addJavascriptInterface(CliBridge(this) { w.url?.startsWith("http://127.0.0.1:${CliAgents.WEB_PORT}/") == true }, "DailyCli")   // CLI চ্যাট-পাতার লগইন (শুধু ওই পাতায় সক্রিয়)
        w.addJavascriptInterface(VoiceBridge(this, { w.url?.startsWith(AGENT) == true }, { js -> w.evaluateJavascript(js, null) }, { addAgentFlow() }, { AiRouter.dialog(this) { pushAgents() } }), "DailyVoice")
        t.site = siteOk
        t.profileName = incName
        t.incognito = incName != null
        if (t.incognito) t.title = Cs.newIncognito
        w.settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true; setSupportMultipleWindows(true)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            builtInZoomControls = true; displayZoomControls = false
            useWideViewPort = true; loadWithOverviewMode = true
        }
        t.desk = desktop
        applyDesktop(t); applyView(t)
        // ব্যাকগ্রাউন্ডে গেলেও ওয়েব-রেন্ডারার "গুরুত্বপূর্ণ" থাকে, যাতে সাইটের কাজ/স্ট্রিম থামে না
        if (android.os.Build.VERSION.SDK_INT >= 26) try { w.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false) } catch (_: Exception) {}
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) WebViewCompat.addDocumentStartJavaScript(w, Browse.KEEP_JS, setOf("*")) } catch (_: Exception) {}
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) WebViewCompat.addDocumentStartJavaScript(w, BLOB_HOOK_JS, setOf("*")) } catch (_: Exception) {}
        w.setFindListener { idx, n, _ -> if (t === cur) findCount.text = if (n == 0) "০" else "${idx + 1}/$n" }
        w.setOnLongClickListener { _ -> handleLongPress(t) }
        w.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): android.webkit.WebResourceResponse? {
                val us = r.url.toString()
                return when {
                    us.startsWith(AGENT) -> agentLoader.shouldInterceptRequest(r.url)
                    else -> null
                }
            }
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val u = r.url
                when (u.scheme) {
                    "http", "https" -> {
                        if (r.isForMainFrame) navNote(t, (if (r.isRedirect) "সার্ভার-রিডাইরেক্ট" else if (r.hasGesture()) "আপনার ক্লিক" else "পেজের স্ক্রিপ্ট/লিংক"), u.toString())
                        return false
                    }
                    "termux" -> {
                        // শুধু আমাদের নিজস্ব হোম পেজ থেকেই Termux কমান্ড চলবে; অন্য কোনো সাইট পারবে না
                        // v.url ডেটা-লোড করা পেজে অনির্ভরযোগ্য (null/about:blank হতে পারে), তাই ট্যাবের নিজের url-ও দেখি
                        if (v.url?.startsWith(Home.BASE) == true || t.url.startsWith(Home.BASE)) {
                            handler.post { try { termuxAction(u, t) } catch (e: Exception) { Toast.makeText(this@MainActivity, "ত্রুটি: ${e.message}", Toast.LENGTH_LONG).show() } }
                        } else Toast.makeText(this@MainActivity, "এই পেজ থেকে Termux কমান্ড চলে না", Toast.LENGTH_SHORT).show()
                        return true
                    }
                    "tel", "mailto" -> try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: Exception) {}
                }
                return true
            }
            override fun onReceivedHttpAuthRequest(v: WebView, h: HttpAuthHandler, host: String, realm: String) {
                // শুধু নিজের ফোনের ওয়েব-টার্মিনালের জন্য পাসওয়ার্ড দিই
                if (host == "127.0.0.1") h.proceed("tb", webPw()) else h.cancel()
            }
            // সংযোগ/DNS/SSL ত্রুটিতে Chrome-এর মতো ত্রুটির পাতা (আবার চেষ্টার লিংকসহ)
            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                if (!r.isForMainFrame) return
                val c = e.errorCode
                if (c == WebViewClient.ERROR_HOST_LOOKUP || c == WebViewClient.ERROR_CONNECT || c == WebViewClient.ERROR_TIMEOUT || c == WebViewClient.ERROR_IO || c == WebViewClient.ERROR_FAILED_SSL_HANDSHAKE) {
                    val u = r.url.toString()
                    t.errUrl = u
                    v.loadDataWithBaseURL(u, Browse.errorHtml(u, e.description.toString()), "text/html", "utf-8", u)
                }
            }
            override fun onReceivedSslError(v: WebView, h: SslErrorHandler, e: SslError) {
                h.cancel()
                if (e.url == v.url) v.loadDataWithBaseURL(e.url, Browse.errorHtml(e.url, "সংযোগ নিরাপদ নয় (SSL): সাইটের সার্টিফিকেট যাচাই করা যায়নি"), "text/html", "utf-8", e.url)
            }
            override fun onPageStarted(v: WebView, u: String, f: Bitmap?) { if (t.sleepUrl.isNotEmpty() && u.startsWith("about:blank")) return; t.url = u; applyJs(t, u); if (t.navLog.lastOrNull()?.contains(u.take(90)) != true) navNote(t, "লোড", u); if (t === cur) { if (address.text.isNullOrEmpty()) releaseBar(); updateBar() } }
            override fun onPageFinished(v: WebView, u: String) {
                if (t.sleepUrl.isNotEmpty() && u.startsWith("about:blank")) return
                if (v.title != Browse.ERR_TITLE) t.errUrl = null
                if (u.startsWith("http")) handler.postDelayed({ if (t === cur && overlay == null && tabs.contains(t)) snap(t) }, 2500L)   // ট্যাব-তালিকার ছবি তাজা রাখতে
                handler.removeCallbacks(flushRun); handler.postDelayed(flushRun, 4000L)   // পাতা লোডের পর (লগইন সম্ভবত হয়েছে) কুকি ডিস্কে
                if (u.startsWith("http")) v.evaluateJavascript(Browse.KEEP_JS, null)
                if (u.startsWith("http://127.0.0.1:6080/")) v.evaluateJavascript(VNC_FIT_JS, null)
                Macro.onPage(this@MainActivity, v, u)
                if (t.deskReport && u.startsWith("http")) { t.deskReport = false; reportDesk(t) }
                // সাইটভেদে অটো-ক্লিক (যেমন claude.ai-এর অনুমতি-কার্ড) — সব AutoClick.kt-তে; স্ক্রিপ্ট নিজেই হোস্ট যাচাই করে
                if (clickOn()) AutoClick.pageJs(u)?.let { js -> v.evaluateJavascript(js, null) }
                healStaleCliServer(u)
                if (CliLogin.onPage(this@MainActivity, u, v, webPw()) { m -> Toast.makeText(this@MainActivity, m, Toast.LENGTH_LONG).show() }) {
                    // Google কোড-পাতা থেকে কোড CLI-তে গেছে — চ্যাট-ট্যাবে ফেরা
                    tabs.firstOrNull { it.url.startsWith("http://127.0.0.1:${CliAgents.WEB_PORT}/") }?.let { select(it) }
                }
                AutoLogin.onPage(this@MainActivity, t.site, u, v) { m -> Toast.makeText(this@MainActivity, m, Toast.LENGTH_LONG).show() }
                // ওয়ার্কস্পেস-ট্যাবে Google সাইন-ইনের ধাপ (Sign in to Vids / Cancel / Skip) অটো-ক্লিক; Vids-এর "computer-এ যান" পেজে শুধু এই ট্যাবে ডেস্কটপ
                if (clickOn()) AutoClick.workspaceJs(u)?.let { js ->
                    v.evaluateJavascript(js, null)
                    // স্ক্রিপ্ট কী করল তা ছোট বার্তায় (চাপলাম / বোতাম পাইনি) — কাজ না করলে কারণ বোঝার জন্য
                    for (d in longArrayOf(3500L, 14500L, 33000L)) handler.postDelayed({
                        if (tabs.contains(t)) v.evaluateJavascript("(function(){try{return window.__tbFlowLog||''}catch(e){return ''}})()") { r ->
                            val m = Sites.unquote(r ?: "")
                            if (m.isNotBlank() && m != t.flowShown) { t.flowShown = m; Toast.makeText(this@MainActivity, "অটো-ক্লিক: $m", Toast.LENGTH_SHORT).show() }
                        }
                    }, d)
                }
                checkVidsDesk(t, u)
                // নতুন (নিয়ম-না-থাকা) ওয়ার্কস্পেস সাইট হলে স্ক্রিনশট ও পাতার ঘর-বোতাম রিজার্ভকে পাঠায়
                if (clickOn() && t.site != null && u.startsWith("http")) handler.postDelayed({ if (tabs.contains(t)) checkNewSite(t) }, 6000L)
                if (u.startsWith(AGENT)) {
                    // অ্যাপে সংরক্ষিত GitHub টোকেন (এনক্রিপ্টেড) থাকলে হাব-পেজকে একবার দিই; পেজে আগে থেকে টোকেন থাকলে ছুঁই না
                    val tk = Secret.get(this@MainActivity)
                    if (tk.isNotEmpty()) {
                        val q = org.json.JSONObject.quote(tk)
                        v.evaluateJavascript("(function(){try{if(!localStorage.getItem('gh_tok')){localStorage.setItem('gh_tok',$q);location.reload()}}catch(e){}})()", null)
                    }
                    pushAgents(); detectAgentVersions()
                }
                t.url = u; if (t.isHome) t.title = "Termux হোম" else if (t.jobKey == null && !v.title.isNullOrBlank()) t.title = v.title!!
                t.site?.let { sid -> if (!(Uri.parse(u).host ?: "").endsWith("github.com")) detectEmail(t, sid, true) }
                if (!t.incognito && !t.isHome && t.jobKey == null && u.startsWith("http") && !u.startsWith(AGENT) && v.title != Browse.ERR_TITLE) History.add(this@MainActivity, v.title ?: u, u)
                if (t === cur) { updateBar(); swipe.isRefreshing = false }
            }
        }
        w.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, p: Int) {
                if (t === cur && t.jobKey == null) { progress.isIndeterminate = false; progress.progress = p; progress.visibility = if (p in 1..99) View.VISIBLE else View.GONE }
            }
            override fun onReceivedIcon(v: WebView, icon: Bitmap?) { if (icon != null && !t.incognito && v.url?.startsWith("http") == true) Fav.put(this@MainActivity, v.url!!, icon) }
            override fun onReceivedTitle(v: WebView, title: String?) { if (!t.isHome && t.jobKey == null && !title.isNullOrBlank()) t.title = title }
            override fun onCreateWindow(v: WebView, d: Boolean, g: Boolean, m: Message): Boolean {
                val n = newTab(null, t.site, t.incognito, t.profileName)  // পপআপ (যেমন লগইন) একই প্রোফাইলে খুলুক
                n.opener = t
                // পপআপ/নতুন উইন্ডো যে ট্যাব থেকে খুলল তার ডেস্কটপ-অবস্থা পাবে (আগে সাধারণ সুইচ থেকে আসত, তাই ডেস্কটপ হারিয়ে যেত); লোড শুরুর আগেই বসে
                if (n.desk != t.desk) { n.desk = t.desk; applyDesktop(n) }
                n.deskAuto = t.deskAuto; n.deskReport = t.desk
                // GitHub অটো-কানেক্ট চলার সময় (যেমন Install on GitHub) নতুন উইন্ডো খুললে অটোমেশন ওটাই চালাবে, নইলে GitHub-এর পাতায় কেউ ক্লিক করত না
                if (gcTab === t) { gcOrigin = t; gcTab = n; gcLastRun = System.currentTimeMillis() }
                (m.obj as WebView.WebViewTransport).webView = n.web; m.sendToTarget(); return true
            }
            override fun onCloseWindow(v: WebView) { closeTab(t) }
            // ছবি/অডিও/ভিডিও/যেকোনো ফাইল আপলোড: ফোনের ফাইল-বাছাইয়ের পর্দা খোলে (accept ও একাধিক-নির্বাচন সাইটের চাওয়া অনুযায়ী)
            override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                if (Macro.fileChooser(this@MainActivity, cb)) return true   // অটো-রেকর্ডারের রিপ্লে নিজে ফাইল দেয়
                fileCb?.onReceiveValue(null); fileCb = cb
                return try { startActivityForResult(p.createIntent(), 4711); true }
                catch (_: Exception) { fileCb = null; Toast.makeText(this@MainActivity, "ফাইল বাছাইয়ের অ্যাপ পাওয়া যায়নি", Toast.LENGTH_LONG).show(); false }
            }
            // ক্যামেরা/মাইক চাইলে ব্যবহারকারীকে জিজ্ঞেস করে তবেই (সাইটকে নিজে থেকে দেওয়া হয় না)
            override fun onPermissionRequest(r: PermissionRequest) { handler.post { askWebPermission(r) } }
            override fun onPermissionRequestCanceled(r: PermissionRequest) { if (pendingWebPerm === r) pendingWebPerm = null }
            override fun onJsAlert(v: WebView, url: String?, message: String?, r: JsResult): Boolean = jsAlert(url, message, r)
            override fun onJsConfirm(v: WebView, url: String?, message: String?, r: JsResult): Boolean = jsConfirm(url, message, r)
            override fun onJsPrompt(v: WebView, url: String?, message: String?, defaultValue: String?, r: JsPromptResult): Boolean = jsPrompt(url, message, defaultValue, r)
            override fun onShowCustomView(view: View, callback: CustomViewCallback) { showFullscreen(view, callback) }
            override fun onHideCustomView() { hideFullscreen() }
            override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) { handler.post { askGeo(origin, callback) } }
        }
        w.setDownloadListener { u, ua, cd, mime, _ -> enqueueDownload(t, u, ua, cd, mime) }
        applyView(t)
        tabs.add(t); select(t)
        if (url != null && !(site != null && siteOk == null) && !(incognito && !t.incognito)) w.loadUrl(url)
        return t
    }

    /** Google লগইন মোড (মোবাইল মোডে): 0 = WebView-এর নিজস্ব; 1 = Chrome-সদৃশ (UA, Client Hints, X-Requested-With সব একসাথে মেলানো); 2 = ১ + window.chrome ইত্যাদি */
    /** ডেস্কটপ মোড এই ট্যাবে চালু? — মূল সুইচ (সব ট্যাব) অথবা শুধু এই ট্যাবের নিজস্ব সুইচ */
    private fun deskOf(t: Tab): Boolean = t.desk
    private fun gmode(t: Tab): Int = if (deskOf(t)) 0 else Store.prefs(this).getInt("gmode", 0)

    /** Google Vids-এর "Go to vids.new on a computer" পেজ এলে শুধু ওই ট্যাবে ডেস্কটপ মোড চালু করে আবার লোড (প্রতি ট্যাবে একবার, অনন্ত চক্র নেই) */
    private fun checkVidsDesk(t: Tab, u: String) {
        if (deskOf(t) || t.deskAuto || !u.startsWith("https://docs.google.com")) return
        val js = "(function(){try{return /go to vids\\.new on a computer|want to create a video/i.test((document.body&&document.body.innerText)||'')?'1':''}catch(e){return ''}})()"
        val test = {
            t.web.evaluateJavascript(js) { r ->
                if (r != null && r.contains("1") && tabs.contains(t) && !deskOf(t) && !t.deskAuto) {
                    t.deskAuto = true; t.desk = true; t.deskReport = true; applyDesktop(t); refreshDeskBtn(); t.web.reload()
                    Toast.makeText(this, "এই পেজ ডেস্কটপ চায় — শুধু এই ট্যাবে ডেস্কটপ মোড চালু করলাম", Toast.LENGTH_LONG).show()
                }
            }
        }
        test(); handler.postDelayed({ if (tabs.contains(t)) test() }, 2500L)
    }

    private fun applyDesktop(t: Tab) {
        val ds = t.web.settings
        val ua = WebSettings.getDefaultUserAgent(this)
        //  আসল WebView-এর Chrome ভার্সনই বসে (পুরনো/ভুয়া ভার্সন দেখলে সাইট আটকায়)
        val ver = Regex("Chrome/([0-9.]+)").find(ua)?.groupValues?.get(1) ?: "131.0.0.0"
        val major = ver.substringBefore('.')
        val gm = gmode(t)
        val dk = deskOf(t)
        fun bv(brand: String, mj: String, fv: String) = androidx.webkit.UserAgentMetadata.BrandVersion.Builder().setBrand(brand).setMajorVersion(mj).setFullVersion(fv).build()
        val brands = listOf(bv("Chromium", major, ver), bv("Google Chrome", major, ver), bv("Not_A Brand", "24", "24.0.0.0"))
        ds.userAgentString = if (dk) "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$ver Safari/537.36"
            else if (gm >= 1) ua.replace("; wv)", ")").replace("Version/4.0 ", "") else ua
        //  Client Hints: UA-র সাথে মিল থাকতে হবে (Google দুটো মিলিয়ে দেখে — মিল না থাকলে WebView/বট ধরে)
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
                val md = if (dk) androidx.webkit.UserAgentMetadata.Builder().setBrandVersionList(brands)
                    .setFullVersion(ver).setPlatform("Linux").setPlatformVersion("6.5.0").setArchitecture("x86").setBitness(64).setModel("").setMobile(false)
                    .also { b -> // ক্রোমের ডেক্সটপ মোডের মতো Sec-CH-UA-Form-Factors: "Desktop" (নইলে WebView ফোনের "Mobile" পাঠায়)
                        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA_FORM_FACTORS)) b.setFormFactors(listOf(androidx.webkit.UserAgentMetadata.FORM_FACTOR_DESKTOP)) } catch (_: Throwable) {}
                    }.build()
                else if (gm >= 1) {
                    val av = Regex("Android ([0-9.]+)").find(ua)?.groupValues?.get(1) ?: "14"
                    val pv = av.split('.').let { l -> (l + List(3) { "0" }).take(3).joinToString(".") }
                    val model = Regex("Android [0-9.]+; ([^;)]*?)(?: Build/[^;)]*)?[;)]").find(ua)?.groupValues?.get(1)?.trim() ?: ""
                    androidx.webkit.UserAgentMetadata.Builder().setBrandVersionList(brands).setFullVersion(ver)
                        .setPlatform("Android").setPlatformVersion(pv).setModel(model).setMobile(true).build()
                } else null
                if (md != null) { androidx.webkit.WebSettingsCompat.setUserAgentMetadata(ds, md); t.mdSet = true }
                else if (t.mdSet) { androidx.webkit.WebSettingsCompat.setUserAgentMetadata(ds, androidx.webkit.UserAgentMetadata.Builder().build()); t.mdSet = false }
            }
        } catch (_: Exception) {}
        //  X-Requested-With (অ্যাপের প্যাকেজ নাম) — মোড ১/২-এ বাদ, মোড ০-তে WebView-এর স্বাভাবিক আচরণ
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST))
                androidx.webkit.WebSettingsCompat.setRequestedWithHeaderOriginAllowList(ds, if (dk || gm >= 1) emptySet() else setOf("*"))
        } catch (_: Exception) {}
        //  ডেস্কটপ লেআউট (width=1280), navigator.platform ও userAgentData: পেজ লোডের শুরুতেই বসে
        try {
            t.deskScript?.let { try { it.remove() } catch (_: Exception) {} }; t.deskScript = null
            val scr = if (dk) (ChromeShim.JS + ";" + DesktopMode.JS) else if (gm >= 2) ChromeShim.JS else null
            if (scr != null && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT))
                t.deskScript = WebViewCompat.addDocumentStartJavaScript(t.web, scr, setOf("*"))
        } catch (e: Exception) { if (dk) Toast.makeText(this, "ডেস্কটপ স্ক্রিপ্ট বসেনি: " + (e.message ?: e.javaClass.simpleName).take(80), Toast.LENGTH_LONG).show() }
    }

    /** ট্যাবের ছোট ছবি তোলে (ট্যাব তালিকায় ক্রোমের মতো প্রিভিউ দেখাতে) এবং ডিস্কেও রাখে, যাতে ঘুমন্ত/অ্যাপ-পুনরায়-চালু ট্যাবেও ছবি দেখা যায় */
    private fun snap(t: Tab) {
        try {
            if (t.sleepUrl.isNotEmpty() || t.incognito) return
            val wu = t.web.url ?: ""
            if (!t.isHome && (wu.isEmpty() || wu.startsWith("about:blank"))) return
            val w = t.web.width; val h = t.web.height
            if (w <= 0 || h <= 0) return
            val sc = 0.4f
            val b = Bitmap.createBitmap(maxOf(1, (w * sc).toInt()), maxOf(1, (h * sc).toInt()), Bitmap.Config.RGB_565)
            val c = Canvas(b); c.drawColor(Color.WHITE); c.scale(sc, sc); t.web.draw(c)
            t.thumb = b
            if (!t.isHome && wu.startsWith("http")) {
                val f = thumbFile(wu)
                Thread { try { java.io.FileOutputStream(f).use { o -> b.compress(Bitmap.CompressFormat.JPEG, 70, o) } } catch (_: Exception) {} }.start()
            }
        } catch (_: Exception) {}
    }

    private fun thumbFile(url: String): java.io.File {
        val d = java.io.File(filesDir, "thumbs"); d.mkdirs()
        return java.io.File(d, Integer.toHexString(url.hashCode()) + ".jpg")
    }

    /** ট্যাবের ছবি মেমরিতে না থাকলে ডিস্ক থেকে আনে (ঘুমন্ত ট্যাব বা অ্যাপ নতুন করে চালুর পর) */
    private fun thumbOf(t: Tab): Bitmap? {
        t.thumb?.let { return it }
        if (t.incognito) return null
        val u = if (t.sleepUrl.isNotEmpty()) t.sleepUrl else (t.web.url?.takeIf { it.startsWith("http") } ?: t.url)
        if (!u.startsWith("http")) return null
        return try { val f = thumbFile(u); if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.path)?.also { t.thumb = it } else null } catch (_: Exception) { null }
    }

    /** ঘুমন্ত ট্যাব জাগায় (ঠিকানা আবার লোড) */
    private fun wakeTab(t: Tab) {
        if (t.sleepUrl.isEmpty()) return
        val su = t.sleepUrl; t.sleepUrl = ""; t.url = su; t.lastUsed = System.currentTimeMillis(); t.web.loadUrl(su)
    }

    private fun select(t: Tab) {
        releaseBar()   // ঠিকানা-ঘরে ফোকাস থাকলে নতুন ট্যাবের ঠিকানা বসত না — পুরনো সাইটের লিংক থেকে যেত
        flushCookies()  // ওয়ার্কস্পেস বদলের সময় লগইন-কুকি ডিস্কে লিখে রাখি
        if (overlay == null) cur?.let { snap(it) }
        cur?.let { o -> o.lastUsed = System.currentTimeMillis(); if (o.site != null) o.busyUntil = maxOf(o.busyUntil, o.lastUsed + 10 * 60000L) }   // ওয়ার্কস্পেস ছাড়লেও ১০ মিনিট সচল (চ্যাট চলতে পারে)
        cur = t; hideSwitcher()
        t.lastUsed = System.currentTimeMillis()
        wakeTab(t)   // ঘুমন্ত ট্যাব জাগাই
        content.removeAllViews()
        (t.web.parent as? ViewGroup)?.removeView(t.web)
        content.addView(t.web, FrameLayout.LayoutParams(-1, -1))
        if (t.jobKey == null) { progress.isIndeterminate = false; progress.visibility = View.GONE }
        updateBar(); syncProgress()
    }

    private fun closeTab(t: Tab) {
        val i = tabs.indexOf(t); if (i < 0) return
        if (t.url.startsWith("http") && !t.incognito) { closedTabs.removeAll { it.second == t.url }; closedTabs.add(0, t.title to t.url); while (closedTabs.size > 10) closedTabs.removeAt(closedTabs.size - 1) }
        val snackT = t.title; val snackU = t.url
        tabs.remove(t); t.web.destroy()
        t.profileName?.let { pn -> if (tabs.none { o -> o.profileName == pn }) try { ProfileStore.getInstance().deleteProfile(pn) } catch (_: Exception) {} }
        if (tabs.isEmpty()) { newTab(null); openHome(); return }
        if (cur === t) select(tabs[minOf(i, tabs.size - 1)]) else updateBar()
        if (overlay != null) { showSwitcher(); if (snackU.startsWith("http")) showClosedSnack(snackT, snackU) }
    }

    private var snack: View? = null
    private fun showClosedSnack(title: String, url: String) {
        snack?.let { content.removeView(it) }
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = bg(ChromeUi.CONTAINER, 20); setPadding(dp(20), 0, dp(20), 0); elevation = dp(4).toFloat() }
        r.addView(TextView(this).apply { text = "Closed " + title.ifBlank { url }; textSize = 16f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setTextColor(ChromeUi.ON_SURFACE) }, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(TextView(this).apply { text = "Undo"; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(ChromeUi.PRIMARY); setPadding(dp(16), dp(16), 0, dp(16))
            setOnClickListener { content.removeView(r); snack = null; newTab(url); if (overlay != null) showSwitcher() } })
        content.addView(r, FrameLayout.LayoutParams(-1, dp(56), Gravity.BOTTOM).apply { setMargins(dp(16), 0, dp(16), dp(24)) })
        snack = r
        handler.postDelayed({ if (snack === r) { content.removeView(r); snack = null } }, 5000)
    }

    /** ঠিকানা-ঘরের ফোকাস ও কীবোর্ড ছাড়ে, যাতে updateBar() এখনকার পাতার ঠিকানা বসাতে পারে */
    private fun releaseBar() {
        address.clearFocus()
        (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(address.windowToken, 0)
    }

    private fun updateBar() {
        countBox.text = tabs.size.toString()
        refreshUpdBtn()
        val t = cur ?: return
        if (!address.hasFocus()) address.setText(if (t.isHome || t.url == "about:blank") "" else if (t.jobKey != null) "⚙ " + t.title else (try { Uri.parse(t.url).host?.removePrefix("www.") } catch (_: Exception) { null } ?: t.url))
        plusBtn.visibility = if (t.isHome || address.hasFocus()) View.GONE else View.VISIBLE
        topBar.setBackgroundColor(if (t.isHome) ChromeUi.CONTAINER else ChromeUi.SURFACE)
        if (::swCount.isInitialized) swCount.text = tabs.size.toString()
        if (!address.hasFocus()) address.hint = Cs.searchBox
        siteIcon.visibility = if (address.hasFocus() || t.isHome || t.url == "about:blank") View.GONE else View.VISIBLE
        siteIcon.setPath(ChromeUi.TUNE)
        if (!address.hasFocus()) pillBox.visibility = if (t.isHome) View.INVISIBLE else View.VISIBLE   // Chrome-এর NTP-তে ওপরে ঠিকানা-বার নেই
        refreshDeskBtn()
    }

    /** 🖥 বোতামের রং: নীল = এই ট্যাবে ডেস্কটপ চালু, ধূসর = মোবাইল */
    private fun refreshDeskBtn() {
        val t = cur
        val on = t != null && deskOf(t)
        deskBtn.alpha = if (on) 1f else 0.35f
        deskBtn.background = if (on) bg(Color.parseColor("#DBEAFE"), 10) else null
    }

    /** 🖥 চাপার পর পেজ লোড হলে: পেজ নিজের চোখে কী দেখছে — ডেস্কটপ আসলে প্রয়োগ হলো কিনা ও কোন অ্যাপ-সংস্করণ চলছে */
    private fun navNote(t: Tab, how: String, url: String) {
        t.navLog.add("[$how] " + url.take(90)); while (t.navLog.size > 8) t.navLog.removeAt(0)
    }

    private fun reportDesk(t: Tab) {
        val vc = try { packageManager.getPackageInfo(packageName, 0).let { if (android.os.Build.VERSION.SDK_INT >= 28) it.longVersionCode else @Suppress("DEPRECATION") it.versionCode.toLong() } } catch (_: Exception) { 0L }
        val js = "(function(){try{var u=navigator.userAgentData;var ua=navigator.userAgent;var mq=function(q){try{return matchMedia(q).matches}catch(e){return null}};" +
            "return JSON.stringify({x11:/X11; Linux/.test(ua),mob:/Mobile|Android/.test(ua),uadMobile:u?u.mobile:null,plat:navigator.platform,inner:innerWidth,chrome:typeof window.chrome," +
            "ua:ua.slice(0,110),touch:navigator.maxTouchPoints,scr:screen.width+'x'+screen.height,dpr:devicePixelRatio,coarse:mq('(pointer:coarse)'),hover:mq('(hover:hover)')," +
            "vp:(document.querySelector('meta[name=viewport]')||{}).content||'-',url:location.href.slice(0,70)})}catch(e){return '{}'}})()"
        t.web.evaluateJavascript(js) { raw ->
            val j = try { org.json.JSONObject(Sites.unquote(raw)) } catch (_: Exception) { org.json.JSONObject() }
            val want = t.desk
            val isDesk = j.optBoolean("x11") && !j.optBoolean("mob")
            val host = try { Uri.parse(t.url).host ?: "" } catch (_: Exception) { "" }
            val msg = "[সংস্করণ $vc] ট্যাব ${tabs.indexOf(t) + 1}/${tabs.size} (" + (if (t === cur) "সামনের" else "পেছনের") + ", $host)" +
                "\n🖥 বোতাম (এখন)=" + (if (cur?.let { deskOf(it) } == true) "নীল" else "ধূসর") +
                "\n\nচাওয়া: " + (if (want) "ডেস্কটপ" else "মোবাইল") + " → পেজ দেখছে: " + (if (isDesk) "ডেস্কটপ" else "মোবাইল") +
                "\n\nপ্ল্যাটফর্ম=" + j.optString("plat") + "\nUA-mobile=" + j.opt("uadMobile") + "\nপ্রস্থ(inner)=" + j.optInt("inner") + ", স্ক্রিন=" + j.optString("scr") + ", dpr=" + j.optString("dpr") +
                "\nটাচ-পয়েন্ট=" + j.optString("touch") + ", pointer:coarse=" + j.optString("coarse") + ", hover=" + j.optString("hover") +
                "\nwindow.chrome=" + j.optString("chrome") + "\nviewport=" + j.optString("vp") + "\nUA=" + j.optString("ua") + "\nURL=" + j.optString("url") +
                "\n\nনেভিগেশনের ধাপ (পুরোনো→নতুন):\n" + t.navLog.joinToString("\n").ifBlank { "(কিছু নেই)" } +
                (if (want != isDesk) "\n\n⚠ প্রয়োগ হয়নি — চাওয়া আর পেজের দেখা মেলেনি" else if (want) "\n\n✔ ডেস্কটপ প্রয়োগ হয়েছে। এরপরও সাইট মোবাইল বললে সে অন্য সংকেত (টাচ/স্ক্রিন মাপ) দেখছে" else "")
            try {
                AlertDialog.Builder(this).setTitle("ডেস্কটপ মোড ফলাফল").setMessage(msg).setPositiveButton("ঠিক আছে", null).show()
            } catch (_: Exception) { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
        }
    }

    /** শুধু এই ট্যাবে ডেস্কটপ মোড চালু/বন্ধ (অন্য ট্যাব অপরিবর্তিত) */
    private fun toggleDeskCur() {
        val t = cur ?: return
        t.desk = !t.desk; t.deskReport = true; applyDesktop(t); try { t.web.clearCache(false) } catch (_: Exception) {}
        if (!t.isHome) t.web.reload()
        refreshDeskBtn()
        Toast.makeText(this, if (t.desk) "শুধু এই ট্যাবে ডেস্কটপ মোড চালু" else "এই ট্যাবে ডেস্কটপ মোড বন্ধ", Toast.LENGTH_SHORT).show()
    }

    /** ডেস্কটপ মোড ঠিকমতো বসেছে কিনা: পেজের নিজের চোখে UA, platform, userAgentData, width ইত্যাদি দেখায় */
    private fun deskDiag() {
        val t = cur ?: return
        val js = "(function(){try{var u=navigator.userAgentData;return JSON.stringify({ua:navigator.userAgent,platform:navigator.platform,uadMobile:u?u.mobile:'n/a',uadPlatform:u?u.platform:'n/a',inner:innerWidth+'x'+innerHeight,screen:screen.width+'x'+screen.height,dpr:devicePixelRatio,touch:navigator.maxTouchPoints,chrome:typeof window.chrome,webdriver:navigator.webdriver,vp:(document.querySelector('meta[name=viewport]')||{}).content||'-',url:location.href.slice(0,60)},null,1)}catch(e){return 'ERR '+e}})()"
        t.web.evaluateJavascript(js) { raw ->
            val sup = "UA-মেটাডেটা: " + WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA) +
                "\nডকুমেন্ট-স্টার্ট স্ক্রিপ্ট: " + WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) +
                "\nX-Requested-With নিয়ন্ত্রণ: " + WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST) +
                "\nএই ট্যাবে ডেস্কটপ: " + deskOf(t) + "\n\nপেজ যা দেখছে:\n" + Sites.unquote(raw)
            AlertDialog.Builder(this).setTitle("ডেস্কটপ মোড পরীক্ষা").setMessage(sup).setPositiveButton("ঠিক আছে", null)
                .setNeutralButton("সার্ভারে যাওয়া হেডার দেখুন") { _, _ ->
                    // একই মোডে নতুন ট্যাবে হেডার-প্রতিধ্বনি পেজ: সার্ভার আসলে কী পাচ্ছে (UA, Sec-CH-UA-*, X-Requested-With) — ক্রোমের সাথে মিলিয়ে দেখার জন্য
                    val d = deskOf(t); val nt = newTab(null); nt.desk = d; applyDesktop(nt); nt.web.loadUrl("https://httpbin.org/headers")
                    select(nt)
                }.show()
        }
    }

    /** AI-এজেন্টের জন্য (UI থ্রেডে): আইডি ধরে ওয়ার্কস্পেস মোছে — ট্যাব বন্ধ, তালিকা থেকে বাদ, লগইন-প্রোফাইল মুছে ফেলা। ফেরত: কয়টা মোছা হলো */
    fun agDelete(ids: List<String>): Int {
        val list = Sites.all(this)
        val del = list.filter { it.id in ids }
        if (del.isEmpty()) return 0
        val dset = del.map { it.id }.toSet()
        tabs.filter { it.site in dset }.forEach { closeTab(it) }
        list.removeAll { it.id in dset }; Sites.save(this, list)
        del.forEach { s ->
            try { ProfileStore.getInstance().deleteProfile(Sites.profile(s.id)) } catch (_: Exception) {}
            AutoLogin.reset(s.id)
            ApiAgent.forget(this, s.id)
        }
        refreshHomes()
        return del.size
    }

    /** AI-এজেন্টের জন্য (UI থ্রেডে): ওয়ার্কস্পেসের ট্যাবে ডেস্কটপ মোড চালু/বন্ধ; ট্যাব না থাকলে খুলে নেয় */
    fun agSetDesktop(id: String, on: Boolean): Boolean {
        val t = tabs.firstOrNull { it.site == id } ?: openSite(id) ?: return false
        val wasAsleep = t.sleepUrl.isNotEmpty(); wakeTab(t); t.desk = on; applyDesktop(t); if (!t.isHome && !wasAsleep) t.web.reload()
        refreshDeskBtn(); return true
    }

    private fun loadHome(t: Tab) {
        if (t === cur) releaseBar()
        t.url = Home.BASE; t.title = "Termux হোম"
        t.web.loadDataWithBaseURL(Home.BASE, Home.html(this), "text/html", "utf-8", null)
        if (t === cur) updateBar()
    }

    private fun openHome() { cur?.let { loadHome(it) } }

    private fun go(input: String) {
        val q = input.trim(); if (q.isEmpty()) return
        addrActions.visibility = View.GONE
        val u = when {
            q.startsWith("http://") || q.startsWith("https://") -> q
            !q.contains(" ") && (q.startsWith("localhost") || Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$").containsMatchIn(q)) -> "http://$q"
            !q.contains(" ") && q.contains(".") -> "https://$q"
            else -> engines[engineIndex()].second + Uri.encode(q)
        }
        releaseBar()
        cur?.web?.loadUrl(u)
    }

    // ---------- Termux ----------
    private var askedRun = false

    private fun webPw(): String {
        val sp = Store.prefs(this)
        var p = sp.getString("webpw", null)
        if (p == null) {
            val chars = "abcdefghijkmnpqrstuvwxyz23456789"; val r = java.security.SecureRandom()
            p = (1..16).map { chars[r.nextInt(chars.length)] }.joinToString("")
            sp.edit().putString("webpw", p).apply()
        }
        return p
    }

    /** ttyd চালু হলে (পোর্ট ৭৬৮১ খুললে) নতুন ট্যাবে টার্মিনাল খোলে */
    // চ্যাট-পাতা (127.0.0.1:৭৬৯০) খুললে /ver মিলিয়ে দেখে; পুরনো সার্ভার চলতে থাকলে অ্যাপ নিজেই সেই CLI-র "চালু" কমান্ড আবার চালায় (cliw পুরনো সার্ভার মেরে নতুনটা তোলে ও ব্রাউজারে ফেরে)
    private var healAt = 0L
    private fun healStaleCliServer(u: String) {
        val base = "http://127.0.0.1:${CliAgents.WEB_PORT}/"
        if (!u.startsWith(base)) return
        val now = System.currentTimeMillis()
        if (now - healAt < 120_000L) return
        val cli = u.substringAfter("#", "codex").substringBefore("+").ifEmpty { "codex" }.let { if (it == "gemini") "codex" else it }
        Thread {
            val cur = try {
                val c = java.net.URL(base + "ver").openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 800; c.readTimeout = 1200
                try { if (c.responseCode == 200) c.inputStream.bufferedReader().readText().trim() else "" } finally { c.disconnect() }
            } catch (_: Exception) { return@Thread }
            if (cur == CliAgents.WEB_VER.toString()) return@Thread
            runOnUiThread {
                if (System.currentTimeMillis() - healAt < 120_000L) return@runOnUiThread
                healAt = System.currentTimeMillis()
                Toast.makeText(this, "চ্যাট-সার্ভার পুরনো (সংস্করণ ${cur.ifEmpty { "৬-এর আগের" }}) — নতুন করে চালু করছি…", Toast.LENGTH_LONG).show()
                runById("cli_${cli}_run")
            }
        }.start()
    }

    private fun waitWebTerm(port: Int = 7681, path: String = "/", ver: Int? = null) {
        Thread {
            var up = false
            for (i in 1..120) {
                try {
                    if (ver == null) { java.net.Socket().use { it.connect(java.net.InetSocketAddress("127.0.0.1", port), 400) }; up = true; break }
                    // পুরনো সার্ভার তখনও চলতে পারে — শুধু পোর্ট খোলা দেখে নয়, নতুন সংস্করণ (/ver) না আসা পর্যন্ত অপেক্ষা
                    val c = java.net.URL("http://127.0.0.1:$port/ver").openConnection() as java.net.HttpURLConnection
                    c.connectTimeout = 500; c.readTimeout = 800
                    val body = try { if (c.responseCode == 200) c.inputStream.bufferedReader().readText().trim() else "" } finally { c.disconnect() }
                    if (body == ver.toString()) { up = true; break } else Thread.sleep(1000)
                } catch (_: Exception) { Thread.sleep(1000) }
            }
            runOnUiThread {
                if (up) {
                    val ex = tabs.firstOrNull { it.url.startsWith("http://127.0.0.1:$port") }
                    if (ex != null) { select(ex); ex.web.loadUrl("http://127.0.0.1:$port$path"); ex.web.reload() } else { newTab(null); go("http://127.0.0.1:$port$path") }
                }
                else Toast.makeText(this, "ওয়েব-টার্মিনাল চালু হয়নি — কাজের ট্যাবে ত্রুটি দেখুন", Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    /** Termux-এর RUN_COMMAND অনুমতি রানটাইমে চায়; নতুন ইনস্টলে এটা না দিলে কোনো আইটেম চলে না */
    private fun askRunPermission(force: Boolean = false) {
        if (!Runner.installed(this) || Runner.hasPermission(this)) return
        if (askedRun && !force) return
        askedRun = true
        try { requestPermissions(arrayOf("com.termux.permission.RUN_COMMAND"), 77) } catch (_: Exception) {}
    }

    // ---------- ক্রমানুসারে কমান্ড (একটা শেষ হলে পরেরটা নিজে চলে; ব্যর্থ হলে নিজে ঠিক করে একবার আবার চেষ্টা) ----------
    private val chainQ = ArrayList<Cmd>()
    private var chainJob: Job? = null
    private var chainTries = 0
    private var chainPaused = false   // Termux সংযোগ সেটআপের অপেক্ষায়; ঠিক হলে নিজে আবার চলে

    private fun chooseChain() {
        if (!Runner.installed(this)) { Toast.makeText(this, "আগে F-Droid থেকে Termux ইনস্টল করুন", Toast.LENGTH_LONG).show(); return }
        if (chainQ.isNotEmpty()) { Toast.makeText(this, "আগের ক্রম এখনো চলছে", Toast.LENGTH_SHORT).show(); return }
        // যেগুলোর বিশেষ ব্যবস্থা লাগে (ডেস্কটপ মোড, ওয়েব-টার্মিনাল) সেগুলো বাদ; Termux-পর্দায় চলা কমান্ডেরও কাজ-ট্র্যাকিং নেই
        val all = Store.all(this).filter { it.background && it.id != "d10" && it.id != "d17" && it.id != "d11" && it.id != "d12" && !it.id.startsWith("cli_") }
        val sel = BooleanArray(all.size)
        AlertDialog.Builder(this).setTitle("ক্রমানুসারে চালাতে বাছুন (তালিকার ক্রমে চলবে)")
            .setMultiChoiceItems(all.map { it.title }.toTypedArray(), sel) { _, i, on -> sel[i] = on }
            .setPositiveButton("▶ শুরু") { _, _ ->
                val pick = all.filterIndexed { i, _ -> sel[i] }
                if (pick.isEmpty()) Toast.makeText(this, "কিছু বাছা হয়নি", Toast.LENGTH_SHORT).show() else startChain(pick)
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun startChain(list: List<Cmd>) {
        chainQ.clear(); chainQ.addAll(list); chainJob = null; chainTries = 0; chainPaused = false
        Toast.makeText(this, "${list.size}টি কমান্ড একটার পর একটা চলবে", Toast.LENGTH_SHORT).show()
        chainNext()
    }

    private fun chainNext() {
        val cmd = chainQ.firstOrNull() ?: run { chainJob = null; Toast.makeText(this, "সব কমান্ড শেষ ✓", Toast.LENGTH_LONG).show(); return }
        // পুনঃচেষ্টায় আগে আটকে থাকা apt/dpkg থামিয়ে প্যাকেজ-ডেটাবেস মেরামত করি
        val toRun = if (chainTries > 0) cmd.copy(script = "pkill -x apt 2>/dev/null; pkill -x apt-get 2>/dev/null; pkill -x dpkg 2>/dev/null; sleep 1; tb_fix\n" + cmd.script) else cmd
        val (job, err) = Runner.run(this, toRun)
        if (err != null) {
            chainQ.clear(); chainJob = null
            AlertDialog.Builder(this).setTitle("ক্রম থেমেছে").setMessage(err).setPositiveButton("ঠিক আছে", null).show()
            return
        }
        chainJob = job
        if (job == null) { chainQ.removeAt(0); chainNext(); return }
        openJobTab(job); chainWatch()
    }

    private fun chainWatch() {
        handler.postDelayed({
            val j = chainJob ?: return@postDelayed
            if (j.status == "running") { chainWatch(); return@postDelayed }
            val cmd = chainQ.firstOrNull()
            chainJob = null
            when {
                j.status == "ok" -> { if (chainQ.isNotEmpty()) chainQ.removeAt(0); chainTries = 0; chainNext() }
                j.status == "stopped" -> { chainQ.clear(); Toast.makeText(this, "ক্রম বন্ধ — কাজ থামানো হয়েছিল", Toast.LENGTH_LONG).show() }
                Runner.pending != null && Runner.pending?.id == cmd?.id -> chainPaused = true   // সংযোগ সেটআপ শেষ হলে নিজে আবার চলবে
                chainTries < 1 -> { chainTries++; Toast.makeText(this, "ব্যর্থ — নিজে ঠিক করে আবার চেষ্টা হচ্ছে", Toast.LENGTH_LONG).show(); chainNext() }
                else -> {
                    val t = cmd?.title ?: ""
                    chainQ.clear()
                    AlertDialog.Builder(this).setTitle("ক্রম থেমেছে")
                        .setMessage("\"$t\" দুইবার চেষ্টায়ও হয়নি। কাজের ট্যাবে কারণ দেখুন; ঠিক হলে আবার চালান।")
                        .setPositiveButton("ঠিক আছে", null).show()
                }
            }
        }, 2500L)
    }

    private var termuxProbed = false

    /** অ্যাপ খোলার সময় একবার (আর সেটআপের পর ফিরলে) Termux-এর সংযোগ যাচাই: ডেটা ক্লিয়ার হয়ে allow-external-apps হারালে নিজে ধরে সেটআপ প্রস্তাব করে; ঠিক হলে আটকে থাকা কমান্ড নিজে আবার চালায় */
    private fun termuxHealthCheck() {
        if (!Runner.installed(this) || !Runner.hasPermission(this)) return
        val pend = Runner.pending
        val fresh = pend != null && System.currentTimeMillis() - Runner.pendingAt < 15 * 60 * 1000
        if (termuxProbed && !fresh) return
        if (Jobs.list.any { it.status == "running" }) return
        termuxProbed = true
        Thread {
            val r = Runner.check(this)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                cur?.let { if (it.isHome) loadHome(it) }
                if (r == null) {
                    val id = if (fresh) pend?.id else null
                    Runner.pending = null
                    if (chainPaused) { chainPaused = false; chainTries = 0; Toast.makeText(this, "Termux সংযুক্ত হয়েছে — ক্রম আবার চলছে", Toast.LENGTH_SHORT).show(); chainNext() }
                    else if (id != null) { Toast.makeText(this, "Termux সংযুক্ত হয়েছে — কমান্ডটা আবার চালানো হচ্ছে", Toast.LENGTH_SHORT).show(); runById(id) }
                } else if (r == "perm" || r.contains("allow-external-apps", true)) offerTermuxSetup()
            }
        }.start()
    }

    private var termuxSetupAsked = false

    /** সেটআপ কমান্ড ক্লিপবোর্ডে কপি করে Termux খোলে — ব্যবহারকারী শুধু Paste করে Enter চাপবে (Termux অন্য অ্যাপকে নিজের ফোল্ডারে লিখতে দেয় না, তাই এটুকু হাতে করতে হয়) */
    private fun setupTermux() {
        if (!Runner.installed(this)) { Toast.makeText(this, "আগে F-Droid থেকে Termux ইনস্টল করুন", Toast.LENGTH_LONG).show(); return }
        (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("termux-setup", Runner.SETUP_CMD))
        Toast.makeText(this, "কমান্ড কপি হয়েছে — Termux-এ স্ক্রিন লম্বা চেপে Paste করে Enter চাপুন", Toast.LENGTH_LONG).show()
        if (!Runner.openTermux(this)) Toast.makeText(this, "Termux খোলা যায়নি — নিজে খুলে Paste করুন", Toast.LENGTH_LONG).show()
    }

    /** Termux ইনস্টল ও অনুমতি আছে অথচ এখনো সংযোগ নিশ্চিত হয়নি — অ্যাপ চালুর সময় একবার এক-চাপের সেটআপ প্রস্তাব করে */
    private fun offerTermuxSetup() {
        val sp = Store.prefs(this)
        if (termuxSetupAsked || !Runner.installed(this) || !Runner.hasPermission(this) || Runner.verified(this) || sp.getBoolean("termux_nomore", false)) return
        termuxSetupAsked = true
        AlertDialog.Builder(this).setTitle("Termux-এর সাথে সংযোগ")
            .setMessage("একবার এই ধাপ সারলেই Termux সব সময়ের জন্য সংযুক্ত থাকবে:\n১. নিচের বোতামে চাপুন — কমান্ড কপি হয়ে Termux খুলবে\n২. Termux-এ স্ক্রিন লম্বা চেপে Paste করে Enter চাপুন\n৩. কাজ না হলে Termux পুরো বন্ধ করে আবার খুলুন\n\nএরপর এখান থেকে যেকোনো কমান্ড চালালেই সংযোগ নিশ্চিত হবে, আর এই বার্তা আসবে না।")
            .setPositiveButton("এক চাপে সেটআপ") { _, _ -> setupTermux() }
            .setNegativeButton("পরে", null)
            .setNeutralButton("আর দেখাবেন না") { _, _ -> sp.edit().putBoolean("termux_nomore", true).apply() }.show()
    }

    /** AutoReply-এর মতো: নোটিফিকেশন অনুমতি + ব্যাটারি সীমাবদ্ধতা তুলে নেওয়া, যাতে ব্যাকগ্রাউন্ডে কাজ না থামে */
    private fun askBackgroundSetup() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
            try { requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 78) } catch (_: Exception) {}
        val pm = getSystemService(android.os.PowerManager::class.java)
        val sp = Store.prefs(this)
        if (!pm.isIgnoringBatteryOptimizations(packageName) && !sp.getBoolean("bat_asked", false)) {
            sp.edit().putBoolean("bat_asked", true).apply()
            AlertDialog.Builder(this).setTitle("ব্যাকগ্রাউন্ডে চালু রাখুন")
                .setMessage("অ্যাপ মিনিমাইজ করলেও কমান্ড যেন চলতে থাকে, তাই ব্যাটারি সীমাবদ্ধতা তুলে দিন (পরের পর্দায় \"অনুমতি দিন/Allow\" চাপুন)।")
                .setPositiveButton("ঠিক আছে") { _, _ ->
                    try { startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) } catch (_: Exception) {}
                }.setNegativeButton("পরে", null).show()
        }
    }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, g: IntArray) {
        super.onRequestPermissionsResult(rc, p, g)
        if (rc == 4712) {
            val r = pendingWebPerm; pendingWebPerm = null
            if (r != null) {
                if (g.isNotEmpty() && g.all { it == android.content.pm.PackageManager.PERMISSION_GRANTED }) r.grant(r.resources)
                else { r.deny(); Toast.makeText(this, "অনুমতি পাওয়া যায়নি: ⋮ › অ্যাপ অনুমতি থেকে ক্যামেরা/মাইক দিন", Toast.LENGTH_LONG).show() }
            }
        }
        if (rc == Voice.PERM_CODE) Voice.onPerm(g.isNotEmpty() && g[0] == android.content.pm.PackageManager.PERMISSION_GRANTED)
        if (rc == 4713) {
            val gp = pendingGeo; pendingGeo = null
            gp?.second?.invoke(gp.first, g.isNotEmpty() && g.any { it == android.content.pm.PackageManager.PERMISSION_GRANTED }, false)
        }
        if (rc == 77) {
            cur?.let { if (it.isHome) loadHome(it) }
            if (g.isNotEmpty() && g[0] != android.content.pm.PackageManager.PERMISSION_GRANTED)
                Toast.makeText(this, "অনুমতি না দিলে আইটেম চলবে না: ⋮ › অ্যাপ অনুমতি থেকে দিন", Toast.LENGTH_LONG).show()
        }
    }

    /** একটি কমান্ড (id ধরে) চালায় — হোমের বোতাম আর সংযোগ ঠিক হওয়ার পর স্বয়ংক্রিয় পুনঃচেষ্টা দুটোই এটা ব্যবহার করে */
    private fun runById(id: String, skipVncCheck: Boolean = false) {
        val cmd = Store.all(this).firstOrNull { it.id == id }
        if (cmd == null) { Toast.makeText(this, "কমান্ড পাওয়া যায়নি, হোম রিফ্রেশ করুন", Toast.LENGTH_SHORT).show(); return }
        if (Runner.installed(this) && !Runner.hasPermission(this)) { askRunPermission(true); return }
        // কম্পিউটার মোড (VNC): আগে থেকেই চালু থাকলে আবার না চালিয়ে সরাসরি ট্যাবে খুলি; নইলে ধাপে ধাপে ইনস্টল/চালু (থেমে গেলে আবার চাপলে বাকিটা থেকে)
        if (cmd.id == "d17" && !skipVncCheck) {
            Thread {
                val up = vncUp()
                runOnUiThread { if (up) openVncTab() else runById(id, true) }
            }.start()
            return
        }
        val cliPort = CliAgents.webPort(cmd.id)
        val run = if (cmd.id == "d17") cmd.copy(script = cmd.script.replace("@@VNCPW@@", vncPw()))
            else if (cmd.id == "d12" || cliPort != null) cmd.copy(script = cmd.script.replace("@@WEBPW@@", webPw())) else cmd
        val (job, err) = Runner.run(this, run)
        if (err == null && cmd.id == "d12") waitWebTerm()
        if (err == null && cliPort != null) waitWebTerm(cliPort, CliAgents.webPath(cmd.id), CliAgents.WEB_VER)   // CLI বাটন: টার্মিনাল চালু হলে ব্রাউজারের ট্যাবে খোলে
        if (err == null && cmd.id == "d17") waitVnc()
        if (err != null) AlertDialog.Builder(this).setTitle("চালানো যায়নি").setMessage(err).setPositiveButton("ঠিক আছে", null).show()
        else if (job != null) openJobTab(job)
        else Toast.makeText(this, "Termux স্ক্রিনে চলছে: ${cmd.title}", Toast.LENGTH_SHORT).show()
    }

    private fun termuxAction(u: Uri, t: Tab) {
        val segs = u.pathSegments.ifEmpty { listOf(u.host ?: "") }
        val kind = u.host ?: ""
        val id = segs.lastOrNull() ?: ""
        when (kind) {
            "search" -> { pillBox.visibility = View.VISIBLE; address.requestFocus(); (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(address, 1) }
            "incognito" -> newIncognito()
            "setup" -> setupTermux()
            "run" -> runById(id)
            "chain" -> chooseChain()
            "job" -> Jobs.find(id)?.let { openJobTab(it) }
            "clear" -> clearFinishedJobs()
            "kill" -> Jobs.find(id)?.let { killJob(it) }
            "site" -> openSite(id)
            "siteedit" -> editSite(Sites.all(this).firstOrNull { it.id == id })
            "edit" -> edit(Store.all(this).firstOrNull { it.id == id })
        }
    }

    /** কমান্ডের জন্য নিজস্ব ট্যাব (আগে খোলা থাকলে সেটাতেই যায়) */
    private fun openJobTab(j: Job) {
        tabs.firstOrNull { it.jobKey == j.key }?.let { select(it); scheduleRefresh(); return }
        val t = newTab(null)
        t.jobKey = j.key; t.url = Home.JOB + j.key; t.title = statusMark(j) + j.title
        t.web.loadDataWithBaseURL(t.url, Home.jobHtml(j), "text/html", "utf-8", null)
        select(t); scheduleRefresh()
    }

    private fun edit(cmd: Cmd?) {
        val list = Store.all(this)
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val t = EditText(this).apply { hint = "বাটনের নাম"; setText(cmd?.title ?: "") }
        val s = EditText(this).apply { hint = "কমান্ড (bash)"; typeface = Typeface.MONOSPACE; setText(cmd?.script ?: ""); minLines = 3; gravity = Gravity.TOP }
        val b = CheckBox(this).apply { text = "Termux টার্মিনাল স্ক্রিনে দেখাও (ঐচ্ছিক — না দিলে ব্যাকগ্রাউন্ডে চলবে)"; isChecked = cmd?.background == false }
        l.addView(t); l.addView(s); l.addView(b)
        val d = AlertDialog.Builder(this).setTitle(if (cmd == null) "নতুন কমান্ড" else "কমান্ড সম্পাদনা").setView(l)
            .setPositiveButton("সেভ") { _, _ ->
                val title = t.text.toString().trim(); val script = s.text.toString().trim()
                if (title.isEmpty() || script.isEmpty()) return@setPositiveButton
                if (cmd == null) list.add(Cmd("c${System.currentTimeMillis()}", title, script, !b.isChecked))
                else list.firstOrNull { it.id == cmd.id }?.let { it.title = title; it.script = script; it.background = !b.isChecked }
                Store.save(this, list); refreshHomes()
            }.setNegativeButton("বাতিল", null)
        if (cmd != null) d.setNeutralButton("মুছুন") { _, _ -> list.removeAll { it.id == cmd.id }; Store.save(this, list); refreshHomes() }
        d.show()
    }

    // ---------- ওয়ার্কস্পেস (যেকোনো সাইট, আলাদা লগইন) ----------
    private var limitDialogOpen = false
    private var autoSwitch = true
    /** যে ওয়ার্কস্পেসের লিমিট শেষ হয়েছে সেটা কতক্ষণ আবার বাছা হবে না (ওয়ার্কস্পেস-আইডি → সময়) */
    private val siteLimited = HashMap<String, Long>()

    // ---------- ব্রাউজারের সাধারণ ফিচার (Chrome-এর মতো) ----------
    private var customView: View? = null
    private var customCb: WebChromeClient.CustomViewCallback? = null
    private var pendingGeo: Pair<String, GeolocationPermissions.Callback>? = null
    private lateinit var findBar: LinearLayout
    private lateinit var findInput: EditText
    private lateinit var findCount: TextView

    /** সেভ করা লেখার আকার ট্যাবে প্রয়োগ করে */
    private fun siteOn(k: String, def: Boolean = true) = Store.prefs(this).getBoolean("site_$k", def)
    /** Chrome-এর Site settings: ক্যামেরা/মাইক/লোকেশন বন্ধ রাখলে সাইট চাইলেও মানা; পপ-আপ শুরুতে বন্ধ */
    private fun showSiteSettings() {
        fun row(icon: String, title: String, key: String, def: Boolean, onText: String, offText: String) =
            ChromeSettings.Row(icon, title, if (siteOn(key, def)) onText else offText) {
                Store.prefs(this).edit().putBoolean("site_$key", !siteOn(key, def)).apply()
                tabs.forEach { applyView(it) }; showSiteSettings()
            }
        val rows = listOf(
            row(ChromeUi.LENS, "Camera", "cam", true, "Ask first", "Blocked"),
            row(ChromeUi.MIC, "Microphone", "mic", true, "Ask first", "Blocked"),
            row(ChromeUi.GLOBE, "Location", "geo", true, "Ask first", "Blocked"),
            row(ChromeUi.ADD_BOX, "Pop-ups and redirects", "popup", false, "Allowed", "Blocked"),
            row(ChromeUi.TUNE, "JavaScript", "js", true, "Allowed", "Blocked"),
            row(ChromeUi.SHIELD, "Third-party cookies", "cookie3", false, "Allowed", "Blocked"),
            ChromeSettings.Row(ChromeUi.DELETE, "Reset site permissions", "${Store.prefs(this).all.keys.count { it.startsWith("perm_") }} saved choices") {
                val p = Store.prefs(this); p.edit().apply { p.all.keys.filter { it.startsWith("perm_") }.forEach { remove(it) } }.apply(); showSiteSettings()
            },
            ChromeSettings.Row(ChromeUi.INFO, "App permissions", "Android settings") { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) })
        hideChromePage()
        val p = ChromeSettings(this, rows, { showSettingsPage() }, Cs.siteSettings)
        chromeSettings = p
        findViewById<ViewGroup>(android.R.id.content).addView(p.root, FrameLayout.LayoutParams(-1, -1))
    }
    /** খোলা ট্যাব-গ্রুপের নাম (null হলে মূল গ্রিড) */
    private var openGroup: String? = null
    private val groupColors = listOf("#5F6368", "#1A73E8", "#D93025", "#F9AB00", "#188038", "#D01884", "#9334E6", "#007B83", "#FA903E")
    private fun groupColorIndex(g: String) = Store.prefs(this).getInt("gc_$g", 1 + Math.floorMod(g.hashCode(), groupColors.size - 1))
    private fun groupColor(g: String) = Color.parseColor(groupColors[groupColorIndex(g).coerceIn(0, groupColors.size - 1)])

    private fun regroup() {
        val order = tabs.toList().groupBy { it.group ?: it.aid }.values.flatten()   // একই গ্রুপ পাশাপাশি
        tabs.clear(); tabs.addAll(order)
    }

    /** গুটানো গ্রুপ: এক কার্ডে রঙিন নাম, সংখ্যা আর প্রথম চারটি ট্যাবের ছোট ছবি */
    private fun groupCard(g: String, members: List<Tab>): LinearLayout {
        val color = groupColor(g)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = bg(if (cur?.group == g) ChromeUi.PRIMARY else ChromeUi.TAB_CARD, 22)
            setPadding(dp(4), 0, dp(4), dp(4)); setOnClickListener { openGroup = g; showSwitcher() }
        }
        val fg = if (cur?.group == g) Color.WHITE else ChromeUi.ON_SURFACE
        val hd = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), 0, dp(4), 0) }
        hd.addView(View(this).apply { background = bg(color, 8) }, LinearLayout.LayoutParams(dp(16), dp(16)))
        hd.addView(TextView(this).apply { text = "$g · ${members.size}"; textSize = 16f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setTextColor(fg); setPadding(dp(8), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        hd.addView(FrameLayout(this).apply {
            addView(ChromeUi.PathIcon(this@MainActivity, ChromeUi.CLOSE, fg, 20), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
            setOnClickListener { members.forEach { closeTab(it) } }
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        card.addView(hd, LinearLayout.LayoutParams(-1, dp(40)))
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = bg(ChromeUi.SURFACE, 12); setPadding(dp(2), dp(2), dp(2), dp(2)) }
        for (row in 0..1) {
            val line = LinearLayout(this)
            for (c in 0..1) {
                val i = row * 2 + c
                val m = members.getOrNull(i)
                val more = i == 3 && members.size > 4
                val th = if (more) null else m?.let { thumbOf(it) }
                val cell: View = if (th != null) ImageView(this).apply { setImageBitmap(th); scaleType = ImageView.ScaleType.CENTER_CROP }
                    else TextView(this).apply {
                        text = if (more) "+${members.size - 3}" else m?.let { if (it.isHome) Cs.newTab else it.title }.orEmpty()
                        textSize = 11f; gravity = Gravity.CENTER; maxLines = 3; setTextColor(ChromeUi.ON_VAR)
                        if (m != null) background = bg(ChromeUi.CONTAINER, 8)
                    }
                line.addView(cell, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
            }
            grid.addView(line, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        card.addView(grid, LinearLayout.LayoutParams(-1, dp(200)))
        return card
    }

    /** খোলা গ্রুপের মাথা: ফেরা, রং, নাম বদল */
    private fun groupHeader(g: String): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        fun label(t: String, size: Float, color: Int, click: () -> Unit) = TextView(this).apply {
            text = t; textSize = size; setTextColor(color); setPadding(dp(8), dp(12), dp(8), dp(12)); setOnClickListener { click() }
        }
        line.addView(label("←", 22f, ChromeUi.ON_SURFACE) { openGroup = null; showSwitcher() })
        line.addView(View(this).apply { background = bg(groupColor(g), 10); contentDescription = "Group color"; setOnClickListener { pickGroupColor(g) } },
            LinearLayout.LayoutParams(dp(20), dp(20)).apply { leftMargin = dp(4); rightMargin = dp(4) })
        line.addView(label(g, 18f, ChromeUi.ON_SURFACE) { groupTabs(tabs.filter { it.group == g }) }, LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(line)
        box.addView(label("+ ${Cs.newTab}", 15f, ChromeUi.PRIMARY) { newTab(null); openHome(); cur?.group = g; regroup(); save() })
        return box
    }

    private fun pickGroupColor(g: String) {
        val names = arrayOf("Grey", "Blue", "Red", "Yellow", "Green", "Pink", "Purple", "Cyan", "Orange")
        AlertDialog.Builder(this).setTitle("Group color").setSingleChoiceItems(names, groupColorIndex(g)) { d, i ->
            Store.prefs(this).edit().putInt("gc_$g", i).apply(); d.dismiss(); showSwitcher()
        }.show()
    }

    /** গ্রিডের বাছাই-মোড: null হলে সাধারণ অবস্থা */
    private var picked: MutableSet<Tab>? = null
    private fun selectionBar(sel: MutableSet<Tab>): View {
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(8)) }
        fun btn(t: String, click: () -> Unit) = TextView(this).apply {
            text = t; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; setTextColor(ChromeUi.PRIMARY); setPadding(dp(8), dp(12), dp(8), dp(12)); setOnClickListener { click() }
        }
        fun chosen() = tabs.filter { it in sel }
        fun links() = chosen().filter { it.url.startsWith("http") }
        val count = TextView(this).apply { text = "${chosen().size} selected"; textSize = 16f; setTextColor(ChromeUi.ON_SURFACE); setPadding(0, dp(8), 0, 0) }
        bar.addView(btn("Group") { val c = chosen(); if (c.isNotEmpty()) groupTabs(c) })
        bar.addView(btn("Close") { val c = chosen(); picked = null; if (c.isEmpty()) showSwitcher() else c.forEach { closeTab(it) } })
        bar.addView(btn("Share") { val u = links().joinToString("\n") { it.url }; if (u.isNotEmpty()) shareText(u) })
        bar.addView(btn("Bookmark") {
            val add = links().filter { !it.incognito && !Bookmarks.has(this, it.url) }
            add.forEach { Bookmarks.add(this, it.title, it.url) }
            Toast.makeText(this, "${add.size} bookmarked", Toast.LENGTH_SHORT).show(); refreshHomes()
            picked = null; showSwitcher()
        })
        bar.addView(btn("Done") { picked = null; showSwitcher() })
        return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(count); addView(bar) }
    }

    /** বাছাই করা ট্যাবগুলোকে নাম দিয়ে গ্রুপ করে পাশাপাশি আনা; Ungroup চাপলে গ্রুপ থেকে বের হয় */
    private fun groupTabs(chosen: List<Tab>) {
        val name = android.widget.EditText(this).apply { setSingleLine(); hint = "Group name"; setText(chosen.firstNotNullOfOrNull { it.group }.orEmpty()) }
        fun done(g: String?) {
            chosen.forEach { it.group = g }
            val old = openGroup
            if (old != null && g != null && g != old && Store.prefs(this).contains("gc_$old"))
                Store.prefs(this).edit().putInt("gc_$g", groupColorIndex(old)).apply()   // নাম বদলালেও রং থাকে
            if (old != null) openGroup = g
            regroup()
            picked = null; save(); showSwitcher()
        }
        AlertDialog.Builder(this).setTitle("Tab group").setView(name)
            .setPositiveButton("OK") { _, _ -> done(name.text.toString().trim().ifEmpty { "Group" }) }
            .setNeutralButton("Ungroup") { _, _ -> done(null) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun permKey(origin: String, what: String) = "perm_${what}_${origin.trimEnd('/')}"
    private fun applyJs(t: Tab, u: String) {
        val web = (u.startsWith("http://") || u.startsWith("https://")) && !u.startsWith(Home.BASE) && !u.startsWith("https://appassets.androidplatform.net")
        t.web.settings.javaScriptEnabled = !web || t.site != null || t.jobKey != null || siteOn("js", true)
    }
    private fun applyView(t: Tab) {
        if (android.os.Build.VERSION.SDK_INT >= 26) t.web.importantForAutofill = if (Store.prefs(this).getBoolean("autofill", true)) View.IMPORTANT_FOR_AUTOFILL_YES else View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
       
        applyJs(t, t.url)
        try { CookieManager.getInstance().setAcceptThirdPartyCookies(t.web, siteOn("cookie3", false)) } catch (_: Exception) {}
        try { t.web.settings.javaScriptCanOpenWindowsAutomatically = siteOn("popup", false) } catch (_: Exception) {}
        try { t.web.settings.textZoom = Store.prefs(this).getInt("textzoom", 100) } catch (_: Exception) {}
    }

    private fun urlOk(t: Tab?) = t != null && !t.isHome && t.jobKey == null && t.url.startsWith("http")

    /** চলতি ট্যাবে (কাজের ট্যাব হলে নতুন ট্যাবে) ঠিকানা খোলে */
    private fun openUrl(u: String) {
        val t = cur
        if (t == null || t.jobKey != null) newTab(u) else t.web.loadUrl(u)
    }

    // JS alert/confirm/prompt: না দেখালে অনেক সাইটের লগইন/ফর্ম ঠিকমতো চলে না
    private fun jsAlert(url: String?, msg: String?, r: JsResult): Boolean = try {
        AlertDialog.Builder(this).setTitle(Uri.parse(url ?: "").host ?: "পেজ").setMessage(msg ?: "")
            .setPositiveButton("ঠিক আছে") { _, _ -> r.confirm() }.setOnCancelListener { r.cancel() }.show(); true
    } catch (_: Exception) { r.cancel(); true }

    private fun jsConfirm(url: String?, msg: String?, r: JsResult): Boolean = try {
        AlertDialog.Builder(this).setTitle(Uri.parse(url ?: "").host ?: "পেজ").setMessage(msg ?: "")
            .setPositiveButton("ঠিক আছে") { _, _ -> r.confirm() }.setNegativeButton("বাতিল") { _, _ -> r.cancel() }
            .setOnCancelListener { r.cancel() }.show(); true
    } catch (_: Exception) { r.cancel(); true }

    private fun jsPrompt(url: String?, msg: String?, def: String?, r: JsPromptResult): Boolean = try {
        val e = EditText(this).apply { setText(def ?: ""); setSingleLine() }
        val l = LinearLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(e) }
        AlertDialog.Builder(this).setTitle(Uri.parse(url ?: "").host ?: "পেজ").setMessage(msg ?: "").setView(l)
            .setPositiveButton("ঠিক আছে") { _, _ -> r.confirm(e.text.toString()) }
            .setNegativeButton("বাতিল") { _, _ -> r.cancel() }.setOnCancelListener { r.cancel() }.show(); true
    } catch (_: Exception) { r.cancel(); true }

    // পূর্ণ-পর্দা ভিডিও (YouTube ইত্যাদি)
    private fun showFullscreen(v: View, cb: WebChromeClient.CustomViewCallback) {
        if (customView != null) { cb.onCustomViewHidden(); return }
        customView = v; customCb = cb
        refreshUpdBtn()
        v.setBackgroundColor(Color.BLACK)
        (window.decorView as ViewGroup).addView(v, ViewGroup.LayoutParams(-1, -1))
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    private fun hideFullscreen() {
        val v = customView ?: return
        (window.decorView as ViewGroup).removeView(v)
        customView = null
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        customCb?.onCustomViewHidden(); customCb = null
        refreshUpdBtn()
    }

    // সাইট অবস্থান চাইলে: আগে ব্যবহারকারীকে জিজ্ঞেস, তারপর Android-এর অনুমতি
    private fun askGeo(origin: String, cb: GeolocationPermissions.Callback) {
        if (!siteOn("geo")) { cb.invoke(origin, false, false); return }
        val key = permKey(origin, "geo"); val priv = cur?.incognito == true
        val saved = if (priv) null else Store.prefs(this).getString(key, null)
        if (saved == "block") { cb.invoke(origin, false, false); return }
        fun remember(v: String) { if (!priv) Store.prefs(this).edit().putString(key, v).apply() }
        fun allow() {
            if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED) cb.invoke(origin, true, false)
            else { pendingGeo = Pair(origin, cb); requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION), 4713) }
        }
        if (saved == "allow") { allow(); return }
        AlertDialog.Builder(this).setTitle("অবস্থান জানতে চায়")
            .setMessage("${Uri.parse(origin).host ?: origin} আপনার অবস্থান জানতে চায়। দেবেন?")
            .setPositiveButton("দিন") { _, _ -> remember("allow"); allow() }
            .setNegativeButton("না") { _, _ -> remember("block"); cb.invoke(origin, false, false) }
            .setOnCancelListener { cb.invoke(origin, false, false) }.show()
    }

    // লিংক/ছবিতে লম্বা চাপ: Chrome-এর মতো মেনু
    private fun handleLongPress(t: Tab): Boolean {
        val h = t.web.hitTestResult
        when (h.type) {
            WebView.HitTestResult.SRC_ANCHOR_TYPE, WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                val msg = Message.obtain(object : android.os.Handler(android.os.Looper.getMainLooper()) {
                    override fun handleMessage(m: Message) { linkMenu(t, m.data?.getString("url") ?: h.extra, m.data?.getString("src")) }
                })
                t.web.requestFocusNodeHref(msg); return true
            }
            WebView.HitTestResult.IMAGE_TYPE -> { linkMenu(t, null, h.extra); return true }
        }
        return false
    }

    private fun linkMenu(t: Tab, link: String?, img: String?) {
        val items = mutableListOf<Pair<String, () -> Unit>>()
        if (!link.isNullOrBlank()) {
            items.add(Pair(Cs.openNewTab) { newTab(link, t.site, t.incognito, t.profileName).opener = t })
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) items.add(Pair("Open in Incognito tab") { newTab(link, null, true).opener = t })
            if (t.site == null && !t.incognito && link.startsWith("http")) items.add(Pair("Preview page") { previewPage(t, link) })
            items.add(Pair(Cs.copyLinkAddress) { copyText(link) })
            items.add(Pair("Copy link text") { t.web.evaluateJavascript("(function(u){var a=[].slice.call(document.links).filter(function(e){return e.href===u})[0];return a?(a.innerText||a.title||'').trim():''})(${org.json.JSONObject.quote(link)})") { r -> val x = Sites.unquote(r); if (x.isNotBlank()) copyText(x) else Toast.makeText(this, "লিংকের লেখা পাওয়া যায়নি", Toast.LENGTH_SHORT).show() } })
            items.add(Pair("Download link") { enqueueDownload(t, link, t.web.settings.userAgentString, null, null) })
            items.add(Pair(Cs.shareLink) { shareText(link) })
        }
        if (!img.isNullOrBlank()) {
            items.add(Pair(Cs.downloadImage) { enqueueDownload(t, img, t.web.settings.userAgentString, null, null) })
            items.add(Pair(Cs.openImageNewTab) { newTab(img, t.site, t.incognito, t.profileName) })
            items.add(Pair("Copy image") { fetchImage(t, img) { u -> (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newUri(contentResolver, "image", u)); Toast.makeText(this, "Image copied", Toast.LENGTH_SHORT).show() } })
            items.add(Pair("Share image") { fetchImage(t, img) { u ->
                val i = Intent(Intent.ACTION_SEND).setType(contentResolver.getType(u)).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                i.clipData = android.content.ClipData.newUri(contentResolver, "image", u)
                startActivity(Intent.createChooser(i, "Share image")) } })
            if (img.startsWith("http")) {
                items.add(Pair("Share image link") { shareText(img) })
                // ছবির ঠিকানা Google-এ যায়, তাই শুধু আপনি বাছলে
                items.add(Pair("Search image with Google Lens") { newTab("https://lens.google.com/uploadbyurl?url=" + Uri.encode(img), null, t.incognito).let { openTabNow(it) } })
            }
        }
        if (items.isEmpty()) return
        AlertDialog.Builder(this).setTitle((link ?: img ?: "").take(80))
            .setItems(items.map { it.first }.toTypedArray()) { _, i -> items[i].second() }.show()
    }

    /** ছবিটা অ্যাপের ক্যাশে নামিয়ে content:// ঠিকানা দেয় (কপি/শেয়ারের জন্য) */
    private fun fetchImage(t: Tab, src: String, done: (Uri) -> Unit) {
        val ua = t.web.settings.userAgentString
        val cookie = if (src.startsWith("http")) cookiesFor(t, src) else null
        Thread {
            val uri = try {
                val type: String; val bytes: ByteArray
                if (src.startsWith("data:")) {
                    type = src.substringAfter("data:").substringBefore(";")
                    bytes = android.util.Base64.decode(src.substringAfter("base64,"), android.util.Base64.DEFAULT)
                } else {
                    val c = java.net.URL(src).openConnection() as java.net.HttpURLConnection
                    c.connectTimeout = 15000; c.readTimeout = 20000
                    c.setRequestProperty("User-Agent", ua); if (cookie != null) c.setRequestProperty("Cookie", cookie)
                    type = c.contentType?.substringBefore(";")?.trim().orEmpty()
                    bytes = c.inputStream.use { it.readBytes() }
                }
                require(type.startsWith("image/"))
                val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: "png"
                val dir = java.io.File(cacheDir, "share").apply { mkdirs() }
                dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3600_000L) it.delete() }
                val f = java.io.File(dir, "image_${System.currentTimeMillis()}.$ext").apply { writeBytes(bytes) }
                ApkShareProvider.fileUri(this, f.name)
            } catch (_: Exception) { null }
            runOnUiThread { if (uri != null) try { done(uri) } catch (_: Exception) {} else Toast.makeText(this, "Couldn't get the image", Toast.LENGTH_SHORT).show() }
        }.start()
    }

    /** Chrome-এর "Preview page": ট্যাব না খুলে পাতা দেখা */
    private fun previewPage(t: Tab, link: String) {
        val w = WebView(this).apply {
            settings.javaScriptEnabled = siteOn("js", true); settings.domStorageEnabled = true
            webViewClient = WebViewClient(); loadUrl(link)
        }
        val box = FrameLayout(this).apply { addView(w, FrameLayout.LayoutParams(-1, resources.displayMetrics.heightPixels * 6 / 10)) }
        AlertDialog.Builder(this).setTitle(Uri.parse(link).host ?: link).setView(box)
            .setPositiveButton("Open in new tab") { _, _ -> newTab(link).opener = t }
            .setNegativeButton("Close", null)
            .setOnDismissListener { box.removeAllViews(); w.destroy() }.show()
    }

    private fun copyText(s: String) {
        (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("link", s))
        Toast.makeText(this, "কপি হয়েছে", Toast.LENGTH_SHORT).show()
    }

    private fun shareText(s: String, subject: String? = null) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s)
        if (subject != null) i.putExtra(Intent.EXTRA_SUBJECT, subject)
        try { startActivity(Intent.createChooser(i, "শেয়ার করুন")) } catch (_: Exception) {}
    }

    /** ওয়ার্কস্পেস/ইনকগনিটো প্রোফাইলের কুকি (লগইন করা সাইট থেকে ডাউনলোডে লাগে) */
    private fun cookiesFor(t: Tab?, u: String): String? = try {
        val sid = t?.site; val pn = t?.profileName
        val cm: CookieManager = (if (sid != null) ghProfile(sid)?.cookieManager
            else if (pn != null) ProfileStore.getInstance().getProfile(pn)?.cookieManager else null) ?: CookieManager.getInstance()
        cm.getCookie(u)
    } catch (_: Exception) { null }

    /** ডাউনলোড: ফোনের পাবলিক Downloads ফোল্ডারে (না পারলে অ্যাপের নিজস্ব ফোল্ডারে), লগইন-কুকিসহ */
    private fun enqueueDownload(t: Tab?, u: String, ua: String?, cd: String?, mime: String?) {
        if (u.startsWith("data:")) { blobBridge.saveData(u, cd, mime); return }
        if (u.startsWith("blob:")) {
            val wv = t?.web
            if (wv == null) Toast.makeText(this, "ডাউনলোড ব্যর্থ", Toast.LENGTH_SHORT).show() else blobBridge.start(wv, u, cd, mime)
            return
        }
        try {
            // MIME "octet-stream" হলে Android নিজে .xml-কে .bin বানিয়ে দেয়; তাই আসল নামের এক্সটেনশন থাকলে সেটাই রাখা
            val guessed = URLUtil.guessFileName(u, cd, mime)
            val plain = URLUtil.guessFileName(u, cd, null)
            val name = if (guessed.endsWith(".bin", true) && !plain.endsWith(".bin", true) && plain.contains('.')) plain else guessed
            val ck = cookiesFor(t, u)
            val noExt = name.endsWith(".bin", true) || !name.contains('.')
            if (noExt && (u.startsWith("http://") || u.startsWith("https://"))) {
                // নামে আসল এক্সটেনশন নেই (.bin) → ফাইলের প্রথম অংশ দেখে ধরন (mp4/mp3/pdf…) ঠিক করে তবেই নামানো
                Toast.makeText(this, "ডাউনলোড শুরু হচ্ছে…", Toast.LENGTH_SHORT).show()
                Thread {
                    var fixed = name; var fixedMime = mime
                    try {
                        val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
                        c.connectTimeout = 15000; c.readTimeout = 15000
                        c.setRequestProperty("Range", "bytes=0-1023")
                        if (!ua.isNullOrBlank()) c.setRequestProperty("User-Agent", ua)
                        if (!ck.isNullOrBlank()) c.setRequestProperty("Cookie", ck)
                        val buf = ByteArray(1024); var n = 0
                        try {
                            c.inputStream.use { ins -> while (n < buf.size) { val r = ins.read(buf, n, buf.size - n); if (r <= 0) break; n += r } }
                        } finally { c.disconnect() }
                        val ext = FileSniff.ext(buf, n)
                        if (ext != null) {
                            val base = name.substringBeforeLast('.', name).ifBlank { "download_" + System.currentTimeMillis() }
                            fixed = "$base.$ext"
                            FileSniff.mime(ext)?.let { fixedMime = it }
                        }
                    } catch (_: Exception) { /* পরীক্ষা ব্যর্থ হলে আগের নামেই নামবে */ }
                    runOnUiThread { runDownload(u, ua, ck, fixedMime, fixed) }
                }.start()
            } else runDownload(u, ua, ck, mime, name)
        } catch (e: Exception) { Toast.makeText(this, "ডাউনলোড ব্যর্থ", Toast.LENGTH_SHORT).show() }
    }

    /** DownloadManager-এ আসল নাম ও MIME-সহ লাইনে দেওয়া */
    private fun runDownload(u: String, ua: String?, ck: String?, mime: String?, name: String) {
        try {
            val useMime = if (mime.isNullOrBlank() || mime.startsWith("application/octet-stream", true))
                FileSniff.mime(name.substringAfterLast('.', "")) ?: mime else mime
            fun build(pub: Boolean): DownloadManager.Request {
                val rq = DownloadManager.Request(Uri.parse(u))
                if (!useMime.isNullOrBlank()) rq.setMimeType(useMime)
                if (!ua.isNullOrBlank()) rq.addRequestHeader("User-Agent", ua)
                if (!ck.isNullOrBlank()) rq.addRequestHeader("Cookie", ck)
                rq.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                if (pub) rq.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                else rq.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, name)
                return rq
            }
            val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            try { dm.enqueue(build(true)) } catch (_: Exception) { dm.enqueue(build(false)) }
            Toast.makeText(this, "ডাউনলোড শুরু হয়েছে: $name", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) { Toast.makeText(this, "ডাউনলোড ব্যর্থ", Toast.LENGTH_SHORT).show() }
    }

    // পেজে খুঁজুন
    private fun showFind() {
        topBar.visibility = View.GONE; findBar.visibility = View.VISIBLE; findInput.requestFocus()
        (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(findInput, 0)
    }

    private fun closeFind() {
        cur?.web?.clearMatches(); findBar.visibility = View.GONE; findCount.text = ""
        if (overlay == null) topBar.visibility = View.VISIBLE
        (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(findInput.windowToken, 0)
    }

    private fun runFind(q: String) {
        val w = cur?.web ?: return
        if (q.isEmpty()) { w.clearMatches(); findCount.text = "" } else w.findAllAsync(q)
    }

    // বুকমার্ক ও ইতিহাস
    private var chromePage: ChromePage? = null
    private fun hideChromePage() { hideClearPage(); chromePage?.let { (it.root.parent as? ViewGroup)?.removeView(it.root) }; chromePage = null; chromeSettings?.let { (it.root.parent as? ViewGroup)?.removeView(it.root) }; chromeSettings = null }
    private fun showChromePage(p: ChromePage) {
        hideChromePage(); chromePage = p
        findViewById<ViewGroup>(android.R.id.content).addView(p.root, FrameLayout.LayoutParams(-1, -1))
    }


    private fun showDownloads() {
        val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val mimes = HashMap<String, String>()
        var dlBytes = 0L
        fun loadAll(): List<ChromePage.Item> {
            val out = ArrayList<ChromePage.Item>(); dlBytes = 0L
            try {
                dm.query(DownloadManager.Query().setFilterByStatus(DownloadManager.STATUS_SUCCESSFUL)).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID))
                        val t = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)).orEmpty()
                        val ms = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP))
                        val sz = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        mimes["dl:$id"] = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE)).orEmpty()
                        dlBytes += maxOf(sz, 0L); val mt = mimes["dl:$id"].orEmpty(); val host = try { Uri.parse(c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_URI))).host?.removePrefix("www.") } catch (_: Exception) { null }
                        out.add(ChromePage.Item(t, "dl:$id", ms, android.text.format.Formatter.formatShortFileSize(this, sz) + (if (host != null) " • $host" else ""), if (mt.startsWith("audio")) 1 else if (mt.startsWith("image")) 2 else 3))
                    }
                }
            } catch (_: Exception) {}
            return out.sortedByDescending { it.whenMs }
        }
        showChromePage(ChromePage(this, Cs.downloads, Cs.downloadsEmpty, null,
            load = { loadAll() },
            onOpen = { u ->
                try {
                    val id = u.removePrefix("dl:").toLong()
                    val uri = dm.getUriForDownloadedFile(id)
                    startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimes[u]?.ifBlank { null } ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) { try { startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
            },
            onRemove = { i -> try { dm.remove(i.url.removePrefix("dl:").toLong()) } catch (_: Exception) {} },
            onClear = null, onClose = { hideChromePage() }, downloads = true,
            onSelection = { sel, done ->
                if (sel.isNotEmpty()) AlertDialog.Builder(this).setTitle("${sel.size} selected").setItems(arrayOf("Share", "Delete")) { _, n ->
                    if (n == 0) try {
                        val uris = ArrayList(sel.mapNotNull { dm.getUriForDownloadedFile(it.url.removePrefix("dl:").toLong()) })
                        if (uris.isNotEmpty()) startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share"))
                        done()
                    } catch (_: Exception) { Toast.makeText(this, "শেয়ার করা যায়নি", Toast.LENGTH_SHORT).show() }
                    else AlertDialog.Builder(this).setMessage("Delete ${sel.size} downloaded file(s) from the phone?")
                        .setPositiveButton("Delete") { _, _ -> sel.forEach { try { dm.remove(it.url.removePrefix("dl:").toLong()) } catch (_: Exception) {} }; done() }
                        .setNegativeButton("Cancel", null).show()
                }.show()
            },
            onShare = { i -> try {
                val id = i.url.removePrefix("dl:").toLong()
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mimes[i.url]?.ifBlank { null } ?: "*/*").putExtra(Intent.EXTRA_STREAM, dm.getUriForDownloadedFile(id)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
            } catch (_: Exception) {} },
            onGear = { showSettingsPage() },
            storage = { try {
                val st = android.os.StatFs(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS).path)
                "Using " + android.text.format.Formatter.formatShortFileSize(this, dlBytes) + " of " + android.text.format.Formatter.formatShortFileSize(this, st.totalBytes)
            } catch (_: Exception) { "" } }))
    }

    private val engines = listOf("Google" to "https://www.google.com/search?q=", "Bing" to "https://www.bing.com/search?q=", "DuckDuckGo" to "https://duckduckgo.com/?q=")
    private fun engineIndex() = Store.prefs(this).getInt("engine", 0).coerceIn(0, engines.size - 1)
    private fun pickEngine() {
        AlertDialog.Builder(this).setTitle("Search engine")
            .setSingleChoiceItems(engines.map { it.first }.toTypedArray(), engineIndex()) { d, i ->
                Store.prefs(this).edit().putInt("engine", i).apply(); d.dismiss(); hideChromePage(); showSettingsPage()
            }.setNegativeButton("Cancel", null).show()
    }
    /** Chrome-এর পূর্ণ-পর্দা "Delete browsing data" */
    private var clearPage: ClearData? = null
    private fun hideClearPage() { clearPage?.let { (it.root.parent as? ViewGroup)?.removeView(it.root) }; clearPage = null }
    /** সময়সীমার ভেতরে ব্যবহৃত সাধারণ ট্যাব; ওয়ার্কস্পেস ও কাজের ট্যাব বন্ধ হয় না */
    private fun tabsSince(since: Long) = tabs.filter { it.site == null && it.jobKey == null && !it.incognito && (it === cur || it.lastUsed >= since) }
    private fun deleteBrowsingData(after: () -> Unit = {}) {
        hideClearPage()
        val p = ClearData(this, { History.all(this).map { it.third } }, { tabsSince(it).size }, { hideClearPage() }) { since, on ->
            fun run(cookies: Boolean) {
                hideClearPage()
                if (on[0]) History.clearSince(this, since)
                if (cookies) { CookieManager.getInstance().removeAllCookies(null); WebStorage.getInstance().deleteAllData() }
                if (on[2]) cur?.web?.clearCache(true)
                if (on[4]) { val sp = Store.prefs(this); sp.edit().apply { sp.all.keys.filter { it.startsWith("perm_") }.forEach { remove(it) } }.apply() }
                after()
                if (on[3]) tabsSince(since).forEach { closeTab(it) }
                if (on[0] && since == 0L) closedTabs.clear()
                refreshHomes(); Toast.makeText(this, Cs.dataDeleted, Toast.LENGTH_SHORT).show()
            }
            // WebView সময় ধরে কুকি মুছতে পারে না — না জানিয়ে সব সাইট থেকে লগ-আউট করা হয় না
            if (on[1] && since > 0L) AlertDialog.Builder(this).setTitle(Cs.cookiesAndSiteData).setMessage(Cs.cookiesConfirm)
                .setPositiveButton(Cs.deleteAllCookies) { _, _ -> run(true) }
                .setNeutralButton(Cs.keepCookies) { _, _ -> run(false) }
                .setNegativeButton(Cs.cancel, null).show()
            else run(on[1])
        }
        clearPage = p
        findViewById<ViewGroup>(android.R.id.content).addView(p.root, FrameLayout.LayoutParams(-1, -1))
    }

    /** Chrome-এর Homepage সেটিং: হোম বোতাম কোথায় যাবে */
    private fun editHomepage() {
        val box = EditText(this).apply { setText(Store.prefs(this@MainActivity).getString("homepage", "")); hint = "Enter web address"; setSingleLine() }
        fun save(v: String) { Store.prefs(this).edit().putString("homepage", v).apply(); hideChromePage(); showSettingsPage() }
        AlertDialog.Builder(this).setTitle("Homepage").setView(box)
            .setPositiveButton("Save") { _, _ -> save(box.text.toString().trim()) }
            .setNeutralButton("New tab page") { _, _ -> save("") }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showSettingsPage() {
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
        fun open(action: String, pkg: Boolean = false) = try {
            startActivity(Intent(action).apply { if (pkg) putExtra("android.provider.extra.APP_PACKAGE", packageName) })
        } catch (_: Exception) { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) }
        // ক্রম ও আইকনহীন সারি: Chromium-এর main_preferences.xml অনুযায়ী
        val rows = listOf(
            ChromeSettings.Row("", Cs.basics, null) {},
            ChromeSettings.Row(ChromeUi.SEARCH, "Search engine", engines[engineIndex()].first) { pickEngine() },
            ChromeSettings.Row(ChromeUi.TUNE, "Address bar", if (barAtBottom()) "Bottom" else "Top") { pickBarPosition() },
            ChromeSettings.Row(ChromeUi.SHIELD, Cs.privacy, Cs.clearBrowsingData) { deleteBrowsingData() },
            ChromeSettings.Row(ChromeUi.SHIELD, "Safety check", null) { safetyCheck() },
            ChromeSettings.Row(ChromeUi.GLOBE, Cs.defaultBrowser, null) { open("android.settings.MANAGE_DEFAULT_APPS_SETTINGS") },
            ChromeSettings.Row(ChromeUi.KEY, "Autofill and passwords", null) { showAutofillPage() },
            ChromeSettings.Row("", Cs.advanced, null) {},
            ChromeSettings.Row(ChromeUi.TUNE, "Tabs", "Inactive tabs") { showTabsPage() },
            ChromeSettings.Row(ChromeUi.HOME, "Homepage", Store.prefs(this).getString("homepage", "").orEmpty().ifEmpty { "New tab page" }) { editHomepage() },
            ChromeSettings.Row(ChromeUi.BELL, Cs.notifications, null) { open("android.settings.APP_NOTIFICATION_SETTINGS", true) },
            ChromeSettings.Row(ChromeUi.TUNE, "Appearance", "Theme") { showAppearancePage() },
            ChromeSettings.Row(ChromeUi.DESKTOP, Cs.siteSettings, null) { showSiteSettings() },
            ChromeSettings.Row(ChromeUi.TRANSLATE, Cs.languages, null) { open(android.provider.Settings.ACTION_LOCALE_SETTINGS) },
            ChromeSettings.Row(ChromeUi.ROBOT, "ওয়ার্কস্পেস ও অটোমেশন", null) { showAutomationPage() },
            ChromeSettings.Row(ChromeUi.INFO, Cs.aboutApp, ver) {
                val wv = try { androidx.webkit.WebViewCompat.getCurrentWebViewPackage(this)?.versionName } catch (_: Exception) { null } ?: "?"
                val info = "Application version: Daily Browser $ver\nOperating system: Android ${android.os.Build.VERSION.RELEASE}\nWebView: $wv"
                AlertDialog.Builder(this).setTitle(Cs.aboutApp).setMessage(info).setPositiveButton("OK", null).setNeutralButton("Copy") { _, _ -> copyText(info) }.show()
            })
        showSettingsList(rows, Cs.settings, false) { hideChromePage() }
    }

    /** সাইডবার থেকে সরানো সেটিং ও মাঝেমধ্যের কাজ */
    private fun showAutomationPage() {
        fun onOff(b: Boolean) = if (b) "চালু" else "বন্ধ"
        fun run(id: Int) { val m = buildMenu(); m.items.firstOrNull { it.itemId == id }?.let { m.click?.invoke(it) } }
        fun toggle(icon: String, title: String, id: Int, on: Boolean) = ChromeSettings.Row(icon, title, onOff(on)) { run(id); showAutomationPage() }
        fun action(icon: String, title: String, id: Int) = ChromeSettings.Row(icon, title, null) { hideChromePage(); run(id) }
        showSettingsList(listOf(
            toggle(ChromeUi.BOLT, "লিমিটে স্বয়ংক্রিয় সুইচ", 10, autoSwitch),
            toggle(ChromeUi.SEND, "কাজ নিজে থেকে এজেন্টকে পাঠানো", 51, agentAuto()),
            toggle(ChromeUi.BUILD, "অটো-ক্লিক", 44, clickOn()),
            action(ChromeUi.CLOSE, "সব অটো-কাজ এখনই থামান", 45),
            action(ChromeUi.GROUP, "একসাথে ওয়ার্কস্পেস যোগ করুন", 62),
            action(ChromeUi.RECORD, if (Macro.isRecording()) "রেকর্ডার বন্ধ করুন" else "রেকর্ডার চালু করুন", 82),
            action(ChromeUi.CODE, "GitHub", 91),
            action(ChromeUi.BUILD, "ডেভেলপার ও ডিবাগ", 92)),
            "ওয়ার্কস্পেস ও অটোমেশন", true) { showSettingsPage() }
    }

    private fun showSettingsList(rows: List<ChromeSettings.Row>, heading: String, icons: Boolean, back: () -> Unit) {
        hideChromePage()
        val p = ChromeSettings(this, rows, back, heading, icons)
        chromeSettings = p
        findViewById<ViewGroup>(android.R.id.content).addView(p.root, FrameLayout.LayoutParams(-1, -1))
    }

    private fun showAutofillPage() {
        val on = Store.prefs(this).getBoolean("autofill", true)
        showSettingsList(listOf(
            ChromeSettings.Row(ChromeUi.KEY, Cs.passwords, null) { hideChromePage(); AutoLogin.credsDialog(this) },
            ChromeSettings.Row(ChromeUi.KEY, "Autofill forms", if (on) "On" else "Off") {
                Store.prefs(this).edit().putBoolean("autofill", !on).apply()
                tabs.forEach { applyView(it) }; showAutofillPage()
            }), "Autofill and passwords", false) { showSettingsPage() }
    }

    // Settings → Tabs → Inactive tabs (Chrome-এর মতো)
    private val inactiveDays = intArrayOf(0, 7, 14, 21)
    private val inactiveLabels = arrayOf("Never", "After 7 days", "After 14 days", "After 21 days")
    private var inactiveOpen = false
    private fun inactiveAfter() = Store.prefs(this).getInt("inactive_days", 21)
    /** অনেকদিন না-খোলা ট্যাব; বর্তমান, গ্রুপের, ওয়ার্কস্পেস, কাজের ও ইনকগনিটো ট্যাব বাদ */
    private fun inactiveTabs(): List<Tab> {
        val d = inactiveAfter(); if (d <= 0) return emptyList()
        val limit = System.currentTimeMillis() - d * 86400000L
        return tabs.filter { it !== cur && it.group == null && it.site == null && it.jobKey == null && !it.incognito && it.lastUsed < limit }
    }

    private fun showTabsPage() {
        val i = maxOf(0, inactiveDays.indexOf(inactiveAfter()))
        showSettingsList(listOf(
            ChromeSettings.Row(ChromeUi.TUNE, "Inactive tabs", inactiveLabels[i]) {
                AlertDialog.Builder(this).setTitle("Move to inactive section")
                    .setSingleChoiceItems(inactiveLabels, i) { d, k ->
                        Store.prefs(this).edit().putInt("inactive_days", inactiveDays[k]).apply(); d.dismiss(); showTabsPage()
                    }.show()
            }), "Tabs", false) { showSettingsPage() }
    }

    private fun showAppearancePage() {
        showSettingsList(listOf(
            ChromeSettings.Row(ChromeUi.TUNE, "Theme", themes[Store.prefs(this).getInt("theme", 1)]) { pickTheme() }
        ), "Appearance", false) { showSettingsPage() }
    }
    private var chromeSettings: ChromeSettings? = null

    private val themes = arrayOf("System default", "Light", "Dark")

    private fun pickTheme() {
        AlertDialog.Builder(this).setTitle("Theme")
            .setSingleChoiceItems(themes, Store.prefs(this).getInt("theme", 1)) { d, i ->
                Store.prefs(this).edit().putInt("theme", i).apply(); d.dismiss()
                Toast.makeText(this, "Close and reopen the app to apply", Toast.LENGTH_LONG).show()
                showAppearancePage()
            }.show()
    }

    private fun safetyCheck() {
        val safe = android.os.Build.VERSION.SDK_INT >= 26 && cur?.web?.settings?.safeBrowsingEnabled == true
        val wv = try { androidx.webkit.WebViewCompat.getCurrentWebViewPackage(this)?.versionName } catch (_: Exception) { null } ?: "?"
        AlertDialog.Builder(this).setTitle("Safety check")
            .setMessage("Safe Browsing: ${if (safe) "On" else "Off or unknown"}\nWebView version: $wv\nUpdate WebView from Play Store to get security fixes.")
            .setPositiveButton("OK", null).show()
    }

    private fun barAtBottom() = Store.prefs(this).getBoolean("bar_bottom", false)

    /** Chrome-এর Address bar সেটিং: ঠিকানা-বার (ও তার কপি/পেস্ট সারি) উপরে বা নিচে */
    private fun applyBarPosition() {
        val root = topBar.parent as? LinearLayout ?: return
        root.removeView(addrActions); root.removeView(topBar)
        if (barAtBottom()) { root.addView(addrActions); root.addView(topBar) }
        else { root.addView(topBar, 0); root.addView(addrActions, root.indexOfChild(progress)) }
        // ভাসমান আপডেট বোতাম যেন নিচের বার ঢেকে না দেয়
        (updBtn.layoutParams as? FrameLayout.LayoutParams)?.let { it.bottomMargin = dp(if (barAtBottom()) 84 else 27); updBtn.layoutParams = it }
    }

    private fun pickBarPosition() {
        AlertDialog.Builder(this).setTitle("Address bar")
            .setSingleChoiceItems(arrayOf("Top", "Bottom"), if (barAtBottom()) 1 else 0) { d, i ->
                Store.prefs(this).edit().putBoolean("bar_bottom", i == 1).apply()
                applyBarPosition(); d.dismiss(); hideChromePage(); showSettingsPage()
            }.show()
    }

    private fun showBookmarks(folder: String? = null) {
        val page = ChromePage(this, folder ?: Cs.bookmarks, Cs.bookmarksEmpty, null,
            load = {
                val all = Bookmarks.all(this)
                val dirs = if (folder != null) emptyList() else Bookmarks.folders(this).map { d ->
                    ChromePage.Item(d, FOLDER + d, sub = Cs.itemCount(all.count { Bookmarks.folderOf(this, it.second) == d })) }
                dirs + all.filter { Bookmarks.folderOf(this, it.second) == folder.orEmpty() }.map { ChromePage.Item(it.first, it.second) }
            },
            onOpen = { u -> if (u.startsWith(FOLDER)) showBookmarks(u.removePrefix(FOLDER)) else { hideChromePage(); openUrl(u) } },
            onRemove = { i -> if (i.url.startsWith(FOLDER)) Bookmarks.removeFolder(this, i.title) else Bookmarks.remove(this, i.url); refreshHomes() },
            onClear = null, onClose = { hideChromePage() }, onSelection = { sel, done -> selectionMenu(sel, true, done) })
        if (folder != null) page.onBack = { showBookmarks() }
        showChromePage(page)
    }
    private val FOLDER = "folder:"
    private fun moveBookmarks(urls: List<String>, done: () -> Unit) {
        val names = listOf(Cs.bookmarks) + Bookmarks.folders(this) + "New folder…"
        AlertDialog.Builder(this).setTitle("Move to").setItems(names.toTypedArray()) { _, n ->
            when (n) {
                0 -> { Bookmarks.move(this, urls, ""); done() }
                names.size - 1 -> {
                    val box = EditText(this).apply { hint = "Folder name"; setSingleLine() }
                    AlertDialog.Builder(this).setTitle("New folder").setView(box).setPositiveButton("Save") { _, _ ->
                        val name = box.text.toString().trim()
                        if (name.isNotEmpty()) { Bookmarks.move(this, urls, name); done() }
                    }.setNegativeButton("Cancel", null).show()
                }
                else -> { Bookmarks.move(this, urls, names[n]); done() }
            }
        }.show()
    }

    /** বুকমার্ক/ইতিহাসে বাছাই করা সারিগুলোর কাজ */
    private fun selectionMenu(sel: List<ChromePage.Item>, bookmark: Boolean, done: () -> Unit) {
        if (sel.isEmpty()) return
        val urls = sel.map { it.url }.filter { !it.startsWith(FOLDER) }.distinct()
        if (urls.isEmpty()) {
            AlertDialog.Builder(this).setTitle("${sel.size} selected").setItems(arrayOf("Delete folder")) { _, _ -> sel.forEach { Bookmarks.removeFolder(this, it.title) }; done() }.show()
            return
        }
        val items = mutableListOf<Pair<String, () -> Unit>>()
        items.add("Open in new tab" to { hideChromePage(); urls.forEach { newTab(it) } })
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) items.add("Open in Incognito tab" to { hideChromePage(); urls.forEach { newTab(it, null, true) } })
        items.add("Copy link" to { copyText(urls.joinToString("\n")); done() })
        items.add("Share" to { shareText(urls.joinToString("\n")); done() })
        if (bookmark) items.add("Move to…" to { moveBookmarks(urls, done) })
        if (bookmark && sel.size == 1) items.add("Edit" to { editBookmark(sel[0], done) })
        items.add("Delete" to { urls.forEach { if (bookmark) Bookmarks.remove(this, it) else History.remove(this, it) }; if (bookmark) refreshHomes(); done() })
        AlertDialog.Builder(this).setTitle("${sel.size} selected").setItems(items.map { it.first }.toTypedArray()) { _, n -> items[n].second() }.show()
    }
    private fun editBookmark(i: ChromePage.Item, refresh: () -> Unit) {
        val name = EditText(this).apply { setText(i.title); hint = "Name"; setSingleLine() }
        val link = EditText(this).apply { setText(i.url); hint = "URL"; setSingleLine() }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0); addView(name); addView(link) }
        AlertDialog.Builder(this).setTitle("Edit bookmark").setView(box).setPositiveButton("Save") { _, _ ->
            val u = link.text.toString().trim()
            if (u.isNotEmpty()) { Bookmarks.edit(this, i.url, name.text.toString().trim(), u); refreshHomes(); refresh() }
        }.setNegativeButton("Cancel", null).show()
    }

    private fun showHistory() {
        showChromePage(ChromePage(this, Cs.history, Cs.historyEmpty, Cs.clearBrowsingData,
            load = { History.all(this).take(300).map { ChromePage.Item(it.first, it.second, it.third) } },
            onOpen = { u -> hideChromePage(); openUrl(u) },
            onRemove = { i -> History.remove(this, i.url) },
            onClear = { deleteBrowsingData { if (chromePage != null) showHistory() } }, onClose = { hideChromePage() }, onSelection = { sel, done -> selectionMenu(sel, false, done) }))
    }

    private fun printCur() {
        val t = cur ?: return
        try {
            val pm = getSystemService(PRINT_SERVICE) as android.print.PrintManager
            val n = t.title.ifBlank { "page" }
            pm.print(n, t.web.createPrintDocumentAdapter(n), android.print.PrintAttributes.Builder().build())
        } catch (_: Exception) { Toast.makeText(this, "প্রিন্ট চালু করা যায়নি", Toast.LENGTH_SHORT).show() }
    }

    /** ইনকগনিটো: আলাদা সাময়িক প্রোফাইল — কুকি/লগইন/ক্যাশ আলাদা, ট্যাব বন্ধ করলে মুছে যায়, ইতিহাসে আসে না */
    private fun newIncognito() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            Toast.makeText(this, "এই ফোনের WebView পুরনো — Play Store থেকে Android System WebView আপডেট করুন", Toast.LENGTH_LONG).show(); return
        }
        val t = newTab(null, null, true)
        if (t.incognito) t.web.loadDataWithBaseURL("about:blank", Browse.incognitoHtml(), "text/html", "utf-8", null)
    }

    private fun pickTextSize() {
        val opts = arrayOf("৮০%", "১০০% (সাধারণ)", "১২০%", "১৫০%", "২০০%"); val vals = intArrayOf(80, 100, 120, 150, 200)
        AlertDialog.Builder(this).setTitle("লেখার আকার").setItems(opts) { _, i ->
            Store.prefs(this).edit().putInt("textzoom", vals[i]).apply(); tabs.forEach { applyView(it) }
        }.show()
    }

    // ---------- ওয়ার্কস্পেসের নাম = লগইন করা জিমেইল ----------
    private val emailOk = HashSet<String>()                 // এই চালুতে যে ওয়ার্কস্পেসের ইমেইল পাওয়া গেছে
    private val emailTries = HashMap<String, Int>()         // চেষ্টার সংখ্যা (লগইন না থাকলে অকারণে বারবার না ডাকতে)
    private val emailLast = HashMap<String, Long>()         // শেষ চেষ্টার সময়

    private fun autoName(id: String) = Store.prefs(this).getBoolean("autoname_$id", true)

    /** ওয়ার্কস্পেসে লগইন করা অ্যাকাউন্টের ইমেইল সাইটের নিজের API থেকে পড়ে ওয়ার্কস্পেসের নাম বসায়।
     *  ব্যবহারকারী হাতে নাম দিলে (autoname=false) বা ইমেইল আগেই পাওয়া গেলে কিছু করে না */
    private fun detectEmail(t: Tab, sid: String, force: Boolean) {
        if (!autoName(sid) || emailOk.contains(sid)) return
        val now = System.currentTimeMillis()
        val n = emailTries[sid] ?: 0
        if ((n >= 25 && now - (emailLast[sid] ?: 0L) < 120000L) || (!force && now - (emailLast[sid] ?: 0L) < 20000L) || now - (emailLast[sid] ?: 0L) < 4000L) return
        emailTries[sid] = n + 1; emailLast[sid] = now
        t.web.evaluateJavascript(Sites.EMAIL_JS, null)
        // ধীর নেটে ফল দেরিতে আসে: ৩ ও ১২ সেকেন্ডে দুবার পড়ি
        for (wait in longArrayOf(3000L, 12000L)) handler.postDelayed({
            if (!tabs.contains(t) || emailOk.contains(sid)) return@postDelayed
            t.web.evaluateJavascript(Sites.EMAIL_READ_JS) { raw ->
                val em = Sites.unquote(raw).trim()
                if (em.contains("@") && em.length < 120) applyEmail(sid, em)
            }
        }, wait)
    }

    private fun applyEmail(sid: String, em: String) {
        emailOk.add(sid)
        val list = Sites.all(this)
        val s = list.firstOrNull { it.id == sid } ?: return
        if (Sites.isReserve(this, s) && !em.equals(Sites.RESERVE_EMAIL, true)) {
            // রিজার্ভে ভুল অ্যাকাউন্ট লগইন: নাম অন্য ইমেইল হতে দিই না; একবার জিজ্ঞেস করে লগআউট করে সঠিকটায় লগইন
            if (s.name != Sites.RESERVE_NAME) { s.name = Sites.RESERVE_NAME; Sites.save(this, list); refreshHomes() }
            askFixReserve(sid, em); return
        }
        if (s.name != em) { s.name = em; Sites.save(this, list); refreshHomes() }
    }

    private var reserveAsked = false
    private fun askFixReserve(sid: String, wrong: String) {
        if (reserveAsked) return
        reserveAsked = true
        try {
            AlertDialog.Builder(this).setTitle("Reserve-এ ভুল অ্যাকাউন্ট")
                .setMessage("Reserve-এ এখন $wrong লগইন আছে, কিন্তু Reserve হওয়ার কথা ${Sites.RESERVE_EMAIL}। লগআউট করে সঠিকটায় লগইন করব? (শুধু Reserve-এর সেশন মুছবে, অন্য ওয়ার্কস্পেস নয়)")
                .setPositiveButton("হ্যাঁ, বদলাও") { _, _ -> resetReserveAccount(sid) }
                .setNegativeButton("পরে", null).show()
        } catch (_: Exception) { reserveAsked = false }
    }

    private fun resetReserveAccount(sid: String) {
        tabs.filter { it.site == sid }.forEach { closeTab(it) }
        try { ProfileStore.getInstance().deleteProfile(Sites.profile(sid)) } catch (_: Exception) {}
        AutoLogin.setEmail(this, sid, Sites.RESERVE_EMAIL); AutoLogin.reset(sid)
        emailOk.remove(sid); emailTries.remove(sid)
        val list = Sites.all(this)
        list.firstOrNull { it.id == sid }?.let { it.name = Sites.RESERVE_NAME; Sites.save(this, list) }
        refreshHomes(); loginOpen(sid)
        Toast.makeText(this, "Reserve-এ ${Sites.RESERVE_EMAIL} দিয়ে লগইন করুন (পাসওয়ার্ড সংরক্ষিত থাকলে নিজে বসবে)", Toast.LENGTH_LONG).show()
    }

    /** ওয়ার্কস্পেস খোলে (আগে খোলা থাকলে সেটাতেই যায়); fresh=true হলে নতুন চ্যাট লোড করে */
    private fun openSite(id: String, fresh: Boolean = false, url: String? = null): Tab? {
        val site = Sites.all(this).firstOrNull { it.id == id } ?: return null
        if (ApiAgent.isApiSite(site)) { ApiAgent.show(this, site); return null }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            AlertDialog.Builder(this).setTitle("আলাদা লগইন চালু করা যাচ্ছে না")
                .setMessage("এই ফোনের Android System WebView পুরনো। Play Store থেকে \"Android System WebView\" (ও Chrome) আপডেট করে আবার চেষ্টা করুন। নইলে সব সাইটের লগইন মিশে যেত, তাই খোলা হচ্ছে না।")
                .setPositiveButton("ঠিক আছে", null).show()
            return null
        }
        val ex = tabs.firstOrNull { it.site == id }
        if (ex != null) { select(ex); if (fresh) ex.web.loadUrl(url ?: site.url); return ex }
        val from = cur
        return newTab(url ?: site.url, id).also { n -> if (from != null && from !== n && from.jobKey == null) n.opener = from }
    }

    /** AI-এজেন্টের জন্য (UI থ্রেডে ডাকুন): খোলা ওয়ার্কস্পেস-ট্যাবের পাতার অবস্থা (লগইন-ফর্ম আছে কিনা) */
    fun agInspect(cb: (Map<String, String>) -> Unit) {
        val ts = tabs.filter { it.site != null && it.sleepUrl.isEmpty() }
        if (ts.isEmpty()) { cb(emptyMap()); return }
        val out = java.util.concurrent.ConcurrentHashMap<String, String>()
        val left = java.util.concurrent.atomic.AtomicInteger(ts.size)
        val js = "(function(){try{var t=((document.body&&document.body.innerText)||'').slice(0,5000).toLowerCase();return JSON.stringify({pw:!!document.querySelector('input[type=password]'),li:/sign in|log in|login|লগইন|সাইন ইন|continue with google/.test(t),out:/log out|logout|sign out|new chat|নতুন চ্যাট|লগ আউট/.test(t),u:location.href,t:document.title})}catch(e){return '{}'}})()"
        for (t in ts) {
            try {
                t.web.evaluateJavascript(js) { raw -> out[t.site!!] = Sites.unquote(raw ?: ""); if (left.decrementAndGet() == 0) cb(out) }
            } catch (e: Exception) { out[t.site!!] = ""; if (left.decrementAndGet() == 0) cb(out) }
        }
    }

    /** AI-এজেন্টের জন্য: ওয়ার্কস্পেসগুলো একে একে খোলে (reload=true হলে খোলা থাকলে রিলোড, যাতে অটো-লগইন চলে) */
    fun agOpenMany(ids: List<String>, reload: Boolean, gapMs: Long) {
        ids.forEachIndexed { k, id ->
            handler.postDelayed({ try { if (reload) loginOpen(id) else { openSite(id); refreshHomes() } } catch (_: Exception) {} }, gapMs * (k + 1))
        }
    }

    /** আগে-থেকে-বানানো ওয়ার্কস্পেসে লগইনের জন্য: খোলা থাকলে রিলোড (যাতে অটো-লগইন চলে), না থাকলে নতুন ট্যাবে খোলে */
    fun loginOpen(id: String) {
        if (Sites.all(this).firstOrNull { it.id == id }?.let { ApiAgent.isApiSite(it) } == true) return
        AutoLogin.reset(id)
        val had = tabs.firstOrNull { it.site == id }
        val t = openSite(id) ?: return
        if (had != null) try { t.web.reload() } catch (_: Exception) {}
        refreshHomes()
    }

    /** খোলা যেকোনো সাইটকে এক চাপে ওয়ার্কস্পেস বানায় (নাম = সাইটের ডোমেইন) এবং আলাদা লগইনে নতুন ট্যাবে খোলে */
    private fun makeWorkspace(t: Tab) {
        val host = (Uri.parse(t.url).host ?: return).removePrefix("www.")
        val list = Sites.all(this)
        val site = list.firstOrNull { (Uri.parse(it.url).host ?: "").removePrefix("www.") == host }
            ?: Site("s${System.currentTimeMillis()}", host, t.url).also { list.add(it); Sites.save(this, list) }
        refreshHomes()
        val nt = openSite(site.id) ?: return
        if (nt !== t) closeTab(t)
        Toast.makeText(this, "“${site.name}” আলাদা লগইনে খোলা হয়েছে — এখানে নতুন করে লগইন করুন (নাম বদলাতে হোমে ✎)", Toast.LENGTH_LONG).show()
    }

    private fun editSite(site: Site?) {
        val list = Sites.all(this)
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val n = EditText(this).apply { hint = "নাম (খালি রাখলে লগইন করা জিমেইল নিজে বসবে)"; setText(site?.name ?: "") }
        val u = EditText(this).apply { hint = "ওয়েবসাইট (যেমন claude.ai) — বা Gemini API key (AIza…) দিলে API এজেন্ট হবে"; setText(site?.url ?: ""); inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI }
        val catKeys = listOf("", "audio", "image", "video", "none")
        val catSp = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("ক্যাটাগরি: স্বয়ংক্রিয়", "অডিও এজেন্ট", "ইমেজ এজেন্ট", "ভিডিও এজেন্ট", "অন্যান্য (এজেন্ট নয়)"))
            setSelection(catKeys.indexOf(site?.let { Store.prefs(this@MainActivity).getString("agcat_${it.id}", "") } ?: "").coerceAtLeast(0))
        }
        l.addView(n); l.addView(u); l.addView(catSp)
        val d = AlertDialog.Builder(this).setTitle(if (site == null) "নতুন ওয়ার্কস্পেস" else "ওয়ার্কস্পেস সম্পাদনা").setView(l)
            .setPositiveButton("সেভ") { _, _ ->
                val typed = n.text.toString().trim(); val rawU = u.text.toString().trim()
                if (ApiAgent.isOtherKey(rawU)) { Toast.makeText(this, "এখনো শুধু Gemini API key (AIza… দিয়ে শুরু) সমর্থিত", Toast.LENGTH_LONG).show(); return@setPositiveButton }
                val newId = "s${System.currentTimeMillis()}"
                val apiKey = ApiAgent.isKey(rawU)
                val url = if (apiKey) ApiAgent.store(this, if (site == null) newId else site.id, rawU)
                    else if (rawU.startsWith(ApiAgent.PREFIX)) rawU else Sites.normalizeUrl(rawU)
                if (url.isEmpty()) return@setPositiveButton
                val sp = Store.prefs(this)
                val catKey = catKeys[catSp.selectedItemPosition]
                if (site == null) {
                    val id = newId
                    val host = if (apiKey) ApiAgent.DEFAULT_NAME else (Uri.parse(url).host ?: url).removePrefix("www.")
                    val ns = Site(id, typed.ifEmpty { host }, url); list.add(ns)
                    sp.edit().putBoolean("autoname_$id", typed.isEmpty() && !apiKey).apply()
                    sp.edit().putString("agcat_$id", catKey).apply()
                    AgentBus.agentOf(ns)?.let { ag -> Toast.makeText(this, "${AgentBus.label(ag)} এজেন্ট হিসেবে ধরা হয়েছে — হোমে “${AgentBus.label(ag)}” হেডিংয়ের নিচে দেখাবে", Toast.LENGTH_LONG).show() }
                } else list.firstOrNull { it.id == site.id }?.let { s ->
                    sp.edit().putString("agcat_${s.id}", catKey).apply()
                    // নতুন নাম লিখলে সেটাই থাকবে (আর জিমেইল বসবে না); খালি রাখলে আবার জিমেইল বসবে
                    if (typed.isNotEmpty() && typed != s.name) { s.name = typed; sp.edit().putBoolean("autoname_${s.id}", false).apply() }
                    else if (typed.isEmpty() && !url.startsWith(ApiAgent.PREFIX)) { sp.edit().putBoolean("autoname_${s.id}", true).apply(); emailOk.remove(s.id); emailTries.remove(s.id) }
                    s.url = url
                }
                Sites.save(this, list); refreshHomes()
            }.setNegativeButton("বাতিল", null)
        if (site != null) d.setNeutralButton("মুছুন") { _, _ ->
            AlertDialog.Builder(this).setTitle("“${site.name}” মুছবেন?")
                .setMessage("এই ওয়ার্কস্পেসের লগইন ও সেশনও মুছে যাবে।")
                .setPositiveButton("মুছুন") { _, _ ->
                    tabs.filter { it.site == site.id }.forEach { closeTab(it) }
                    list.removeAll { it.id == site.id }; Sites.save(this, list)
                    try { ProfileStore.getInstance().deleteProfile(Sites.profile(site.id)) } catch (_: Exception) {}
                    ApiAgent.forget(this, site.id)
                    refreshHomes()
                }.setNegativeButton("না", null).show()
        }
        d.show()
    }

    /** সামনের ওয়ার্কস্পেস ট্যাবে "লিমিট শেষ" ধরনের লেখা এসেছে কিনা প্রতি ৬ সেকেন্ডে দেখে (যেকোনো সাইটে একই নিয়ম)।
     *  ভুল শনাক্ত এড়াতে পরপর ২ বার দেখা যেতে হয় এবং একই ট্যাবে ১০ মিনিটে একবারের বেশি চলে না */
    private val siteWatcher = object : Runnable {
        override fun run() {
            // কোনো ত্রুটি হলেও নিজেকে আবার নির্ধারণ করে — নইলে একবার ব্যর্থ হলে ওয়াচার চিরতরে থেমে যেত
            try {
                val t = cur
                // চ্যাটের লেখার ব্যাকআপ: সামনের ও কাজে-থাকা ওয়ার্কস্পেস ট্যাবের চ্যাট ৪৫ সেকেন্ডে একবার সংরক্ষণ (লিমিটে হ্যান্ডঅফের সময় লাইভ পড়া ব্যর্থ হলে এটাই যাবে)
                val nowS = System.currentTimeMillis()
                if (overlay == null && nowS - lastSnapAt > 45000L) {
                    lastSnapAt = nowS
                    tabs.filter { it.site != null && it.sleepUrl.isEmpty() && (it === t || nowS < it.busyUntil) }.forEach { snapChat(it) }
                }
                if (t != null && t.site != null && overlay == null) detectEmail(t, t.site!!, false)
                // নেট ধীর হয়ে সাইট "Checking for a response…" দেখিয়ে আটকে গেলে নিজে সারায়: আগে নরম চেষ্টা, না হলে চ্যাট রিলোড
                if (t != null && t.jobKey == null && !t.isHome && t.url.startsWith("http") && overlay == null && gcTab == null) checkStuck(t)
                if (t != null && t.site != null && overlay == null && !limitDialogOpen && System.currentTimeMillis() - t.limitAt > 600000L) {
                    t.web.evaluateJavascript(Sites.LIMIT_JS) { raw ->
                        val hit = Sites.unquote(raw)
                        if (hit.isBlank() || t !== cur) t.limitHits = 0
                        else {
                            t.limitHits++
                            // আপগ্রেড পপআপের লেখা স্পষ্ট সংকেত — সাথে সাথে সুইচ; অন্যগুলো পরপর ২ বার দেখলে
                            val strong = Regex("hit your|upgrade to keep chatting|keep chatting with|free messages until", RegexOption.IGNORE_CASE).containsMatchIn(hit)
                            if ((strong || t.limitHits >= 2) && !limitDialogOpen && System.currentTimeMillis() - t.limitAt > 600000L) {
                                t.limitHits = 0; t.limitAt = System.currentTimeMillis(); onLimit(t, hit)
                            }
                        }
                        if (clickOn()) t.web.evaluateJavascript(Sites.DISMISS_JS, null)
                    }
                } else if (t != null && t.site != null && overlay == null && clickOn()) {
                    t.web.evaluateJavascript(Sites.DISMISS_JS, null)
                }
                // Claude বলছে GitHub টুল/কানেকশন নেই → নিজে কানেক্ট করার চেষ্টা (সেটিংসে চালু ও ইমেইল/পাসওয়ার্ড দেওয়া থাকলে)
                if (t != null && t.site != null && overlay == null && gcTab == null && autoSwitch && gcAuto() && GitCred.has(this@MainActivity)
                    && (t.web.url ?: "").startsWith("https://claude.ai/") && System.currentTimeMillis() - gcLastRun > 20 * 60000L) {
                    t.web.evaluateJavascript(GitConnect.DETECT_JS) { raw ->
                        val hit = Sites.unquote(raw)
                        if (hit.isNotBlank() && t === cur && gcTab == null && hit != gcLastHit) { gcLastHit = hit; gcBegin(t) }
                    }
                }
            } catch (_: Exception) {
            } finally {
                handler.postDelayed(this, 6000L)
            }
        }
    }

    // ---------- GitHub অটো-কানেক্ট ----------
    private var gcTab: Tab? = null
    private var gcOrigin: Tab? = null    // Install-এ নতুন উইন্ডো খুললে মূল (কানেক্টর-পাতার) ট্যাব; শেষে এটাকে চ্যাটে ফেরানো হয়
    private var gcStartAt = 0L
    private var gcLastRun = 0L
    private var gcLastHit = ""
    private var gcBack = ""
    private var gcLogins = 0
    private var gcInstalled = false
    private var gcInstallClicks = 0      // 'Install on GitHub' কতবার চাপা হয়েছে (সর্বোচ্চ ৩)
    private var gcRepoDone = false       // GitHub-এ All repositories সেভ হয়ে গেছে কিনা
    private var gcConnectClicks = 0
    private var gcPending: String? = null   // switch-er por box-e boshano lekha; connect check er por abar boshiye pathano hobe
    private var gcPendSend = false
    private var gcCodeTries = 0
    private var gcAskedNotif = false
    /** সব অটো-ক্লিক/অটো-পাঠানোর মাস্টার সুইচ (মেনু) ও চলমান চেইন বাতিলের সংখ্যা: বাড়লে আগে শুরু হওয়া সব ফিল/সেন্ড চেইন থেমে যায় */
    private var autoEpoch = 0
    private fun clickOn() = Store.prefs(this).getBoolean("auto_click", true)
    private fun autoStopAll(why: String) { autoEpoch++; gcStop(why) }
    private var gcCoolUntil = 0L          // ব্যর্থ/থামানোর পর এই সময় পর্যন্ত নিজে থেকে আর শুরু হয় না
    private val gcStarts = ArrayList<Long>() // নিজে-শুরুর সময়ের তালিকা (ঘণ্টায় সর্বোচ্চ ৩)
    private var gcReloads = 0             // কানেক্টর পাতা ফের লোডের সংখ্যা (সর্বোচ্চ ২)
    private var gcWrong = 0               // ভুল পাতা শনাক্তের সংখ্যা (সর্বোচ্চ ৩)
    private var gcLastLoad = 0L
    private var gcLastTick = 0L        // শেষ টিকের সময়; বড় ফাঁক মানে অ্যাপ থেমে ছিল (পর্দা বন্ধ/ব্যাকগ্রাউন্ড)
    private var gcSeenPage = false     // আসল GitHub কানেক্টর পাতা অন্তত একবার চিনেছি
    private var gcLoads = 0            // এই চেষ্টায় কানেক্টর ঠিকানা মোট কতবার লোড করেছি (কখনো শূন্য হয় না)
    private var gcSawConn = false      // কানেক্টর পাতায় 'Connected' একবার দেখা গেছে (পরে ভুল পাতায় ঘুরলেও লুপ না করে চ্যাটে ফেরা)
    private fun gcAuto() = Store.prefs(this).getBoolean("gc_auto", true)

    private val gcTrail = ArrayList<String>()
    private fun gcNote(s: String) {
        if (gcTrail.lastOrNull() == s) return
        gcTrail.add(s); if (gcTrail.size > 30) gcTrail.removeAt(0)
    }
    /** এখন নিজে থেকে অটো-কানেক্ট শুরু করা যাবে কিনা (বিরতি ও ঘণ্টার সীমা মেনে, যাতে লুপ না হয়) */
    private fun gcCanAutoStart(): Boolean {
        val now = System.currentTimeMillis()
        gcStarts.removeAll { now - it > 3600000L }
        return gcTab == null && autoSwitch && clickOn() && gcAuto() && GitCred.has(this)
            && now >= gcCoolUntil && gcStarts.size < 3 && now - gcLastRun > 20 * 60000L
    }
    /** রিপোর্টের জন্য: সুইচ/লগইন-তথ্যের অবস্থা ও শেষ চেষ্টার বিবরণ (ইমেইল-পাসওয়ার্ড নিজে কখনো লেখা হয় না) */
    private fun gcSummary(): String = buildString {
        fun yn(b: Boolean) = if (b) "হ্যাঁ" else "না"
        append("GitHub অটো-কানেক্টের অবস্থা:\n")
        append("- সুইচ চালু: ").append(yn(gcAuto())).append(", অটো-সুইচ: ").append(yn(autoSwitch))
        append(", ইমেইল/পাসওয়ার্ড অ্যাপে সেভ আছে: ").append(yn(GitCred.has(this@MainActivity))).append("\n")
        if (gcStartAt == 0L) append("- অ্যাপ চালুর পর অটো-কানেক্ট একবারও চেষ্টা করেনি\n")
        else {
            append("- শেষ চেষ্টা শুরু হয়েছিল ").append((System.currentTimeMillis() - gcStartAt) / 1000).append(" সেকেন্ড আগে\n")
            append("- ইমেইল/পাসওয়ার্ড দিয়ে লগইনের চেষ্টা: ").append(if (gcLogins > 0) "হ্যাঁ, $gcLogins বার ফর্ম জমা দিয়েছে" else "না (ফর্ম জমা দেয়নি)").append("\n")
            append("- ইমেইল-কোড বসানো: ").append(gcCodeTries).append(" বার; Connect চাপা: ").append(gcConnectClicks)
            append(" বার; Install চাপা: ").append(gcInstallClicks).append(" বার\n")
            append("- ধাপগুলো: ").append(if (gcTrail.isEmpty()) "কিছু রেকর্ড হয়নি" else gcTrail.joinToString(" → ")).append("\n")
        }
    }

    private fun gcBegin(t: Tab, pending: String? = null, pendSend: Boolean = false, back: String? = null, manual: Boolean = false) {
        val nowB = System.currentTimeMillis()
        if (!manual) {
            gcStarts.removeAll { nowB - it > 3600000L }
            if (nowB < gcCoolUntil || gcStarts.size >= 3) {
                // বারবার চেষ্টা বন্ধ: শুধু চ্যাটের লেখাটুকু বসিয়ে দিই, কানেক্টে যাই না
                if (pending != null && tabs.contains(t)) fillInput(t, pending, 0, pendSend)
                return
            }
            gcStarts.add(nowB)
        }
        gcReloads = 0; gcWrong = 0; gcLastLoad = nowB
        gcTab = t; gcOrigin = null; gcStartAt = System.currentTimeMillis(); gcLastRun = gcStartAt
        gcBack = (t.web.url ?: t.url).takeIf { it.contains("/chat/") || it.contains("/code") } ?: t.chatUrl
        gcLogins = 0; gcInstalled = false; gcInstallClicks = 0; gcRepoDone = false; gcConnectClicks = 0
        gcSawConn = false; gcSeenPage = false; gcLoads = 0
        gcPending = pending; gcPendSend = pendSend; gcCodeTries = 0; gcAskedNotif = false
        gcTrail.clear(); gcNote(if (manual) "হাতে চালু" else "নিজে চালু")
        gcLastTick = gcStartAt
        if (!back.isNullOrBlank()) gcBack = back
        Toast.makeText(this, "Claude-এ GitHub কানেক্ট নেই — নিজে কানেক্ট করা হচ্ছে…", Toast.LENGTH_LONG).show()
        t.web.loadUrl(GitConnect.CONNECTORS)
        handler.postDelayed(gcTick, 5000L)
    }

    /** আপনি হাতে নিলে/মেনু থেকে থামালে: কোনো নেভিগেশন বা ক্লিক ছাড়া সাথে সাথে থামে, ২ ঘণ্টা নিজে থেকে আর শুরু হয় না */
    private fun gcStop(reason: String) {
        if (gcTab == null) return
        handler.removeCallbacks(gcTick)
        gcTab = null; gcOrigin = null; gcPending = null; gcPendSend = false
        gcLastRun = System.currentTimeMillis(); gcCoolUntil = gcLastRun + 2 * 3600000L
        Toast.makeText(this, reason, Toast.LENGTH_LONG).show()
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        // GitHub অটো-কানেক্ট চলার সময় পর্দায় যেকোনো ট্যাপ = আপনি নিয়ন্ত্রণ নিয়েছেন → অটো-ক্লিক থামে (অটো-ক্লিক নিজে টাচ-ইভেন্ট বানায় না)
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN && gcTab != null && System.currentTimeMillis() - gcStartAt > 3000L)
            gcStop("আপনি হাতে নিয়েছেন — GitHub অটো-কানেক্ট থামানো হলো (চ্যাট ক্লিপবোর্ডে আছে)")
        return super.dispatchTouchEvent(ev)
    }

    /**
     * কানেক্টর/Plugins পাতা থেকে বেরোনো (আপনার বলা সহজ পথ): ১) বাম-উপরের '← Plugins' তীরে চাপি, ২) ফোনের Back-এর মতো goBack (সর্বোচ্চ ৫ বার, /customize থেকে বেরোনো পর্যন্ত),
     * ৩) তাতেও না হলে সরাসরি চ্যাটের ঠিকানা। শেষে then() চলে (যেমন লেখা বসানো)। /customize-এ না থাকলে সরাসরি backUrl (alwaysLoad=true হলে) বা কিছুই না।
     */
    private fun gcLeave(t: Tab, backUrl: String, alwaysLoad: Boolean, then: () -> Unit) {
        if (!tabs.contains(t)) return
        if (!(t.web.url ?: "").contains("/customize")) { if (alwaysLoad) t.web.loadUrl(backUrl); then(); return }
        t.web.evaluateJavascript(GitConnect.BACK_ARROW_JS, null)
        var n = 0
        val step = object : Runnable {
            override fun run() {
                if (!tabs.contains(t)) return
                if (!(t.web.url ?: "").contains("/customize")) { then(); return }
                if (n++ < 5 && t.web.canGoBack()) { t.web.goBack(); handler.postDelayed(this, 1200L) }
                else { t.web.loadUrl(backUrl); then() }
            }
        }
        handler.postDelayed(step, 1200L)
    }

    private fun gcFinish(t: Tab, ok: Boolean, msg: String) {
        handler.removeCallbacks(gcTick)
        gcTab = null; gcLastRun = System.currentTimeMillis()
        if (!ok) gcCoolUntil = gcLastRun + 2 * 3600000L
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        if (!ok) { gcNote("ব্যর্থ"); reportToReserve(if (t.site != null) t else gcOrigin ?: t, "github", msg) }
        val pend = gcPending; val ps = gcPendSend; gcPending = null; gcPendSend = false
        // কখনও কানেক্টর/সেটিংস পাতায় আটকে রাখা নয়: ফেরার ঠিকানা না থাকলে শেষ চ্যাট, তাও না থাকলে নতুন চ্যাট
        val backUrl = gcBack.takeIf { it.startsWith("http") && !it.contains("/customize") }
            ?: t.chatUrl.takeIf { it.startsWith("http") && !it.contains("/customize") }
            ?: "https://claude.ai/new"
        // Install-এর নতুন উইন্ডো খুলে থাকলে মূল ট্যাবটা কানেক্টর পাতায় পড়ে থাকে; ওটাকেও চ্যাটে ফেরাই
        val org = gcOrigin; gcOrigin = null
        if (org != null && org !== t && tabs.contains(org) && (org.web.url ?: "").contains("/customize")) org.web.loadUrl(backUrl)
        if (pend != null) {
            //  workspace switch flow: chat-e fire giye lekha abar boshao; GitHub connected hole (ok) tobei send
            if (tabs.contains(t)) gcLeave(t, backUrl, true) {
                fillInput(t, pend, 0, ps)   // কানেক্ট ব্যর্থ/সময় শেষ হলেও পাঠাই — নইলে মেসেজ বসে থাকত, সেন্ড হতো না
            }
        } else if (ok && tabs.contains(t)) {
            gcLeave(t, backUrl, true) {
                if (gcBack.startsWith("http")) fillInput(t, "GitHub এখন কানেক্ট হয়েছে। এই চ্যাটে আগের কাজটা GitHub টুল দিয়ে চালিয়ে যাও।", 0, true)
            }
        } else if (!ok && tabs.contains(t) && (t.web.url ?: "").contains("/customize")) {
            // ব্যর্থ হলেও কানেক্টর/Plugins পাতায় আটকে রাখি না: চ্যাটে ফিরি (আর নিজে থেকে চেষ্টা ২ ঘণ্টা বন্ধ)
            gcLeave(t, backUrl, false) {}
        }
    }

    /** ব্যর্থ ঘোষণার আগে শেষবার পাতা পড়ে দেখি (শুধু-পড়া): GitHub সত্যিই কানেক্টেড দেখালে ব্যর্থ নয়, সফল ধরে চ্যাটে ফিরি */
    private fun gcProbeFinish(t: Tab, failMsg: String) {
        gcTab = null
        val where = try { Uri.parse(t.web.url ?: "").path ?: "" } catch (_: Exception) { "" }
        t.web.evaluateJavascript(GitConnect.claudeJs(false, true)) { raw0 ->
            val r0 = Sites.unquote(raw0)
            if (r0 == "connected" || r0 == "listed") gcFinish(t, true, "GitHub কানেক্ট হয়েছে ✔ — চ্যাটে ফিরছি")
            else gcFinish(t, false, failMsg + " [পাতা: " + where.take(60) + ", জবাব: " + r0.take(20) + "]")
        }
    }

    private val gcTick = object : Runnable {
        override fun run() {
            val t = gcTab ?: return
            try {
                // Handler-এর দেরি ঘুমের সময় গোনে না, কিন্তু ঘড়ি গোনে: থেমে থাকা সময় ৩ মিনিটের সীমা থেকে বাদ দিই,
                // নইলে ফিরে আসার প্রথম টিকেই কোনো চেষ্টা ছাড়া "সময় শেষ" হয়ে যেত
                val nowT = System.currentTimeMillis()
                val gap = nowT - gcLastTick; gcLastTick = nowT
                if (gap > 15000L) {
                    gcStartAt += gap - 3000L; gcLastLoad += gap - 3000L
                    gcNote("অ্যাপ থেমে ছিল ${gap / 1000} সেকেন্ড")
                }
                if (!tabs.contains(t)) {
                    // GitHub-এর নতুন উইন্ডো নিজে বন্ধ হলে (ইনস্টল শেষে) মূল ট্যাবে ফিরে কানেক্ট যাচাই; না থাকলে থামি (finally পরের টিক বসায়)
                    val o = gcOrigin
                    if (o != null && tabs.contains(o)) { gcOrigin = null; gcTab = o; gcRepoDone = true; select(o); o.web.loadUrl(GitConnect.CONNECTORS) }
                    else gcTab = null
                    return
                }
                // পাকা বাঁধ: কানেক্টর ঠিকানা মোট ৪ বারের বেশি লোড হলে বা 'Connected' দেখার পর ৪০ সেকেন্ড পেরোলে আর ঘোরা নয়
                if (gcLoads > 4 || (gcSawConn && System.currentTimeMillis() - gcStartAt > 40000L)) {
                    if (gcSawConn) gcFinish(t, true, "GitHub কানেক্ট হয়েছে ✔ — চ্যাটে ফিরছি")
                    else gcProbeFinish(t, "অটো-কানেক্ট ঘুরছিল — থামিয়ে চ্যাটে ফিরছি, হাতে করুন")
                    return
                }
                if (System.currentTimeMillis() - gcStartAt > 3 * 60000L) {
                    val hh = Uri.parse(t.web.url ?: "").host ?: ""
                    if (hh == "claude.ai" || hh == "www.claude.ai") {
                        // সময় শেষ হলেও পাতায় 'Connected' দেখালে সফল ধরে চ্যাটে ফিরি (আগে এখানে ব্যর্থ ধরে পাতায় ফেলে রাখা হতো)
                        gcTab = null
                        t.web.evaluateJavascript(GitConnect.claudeJs(false, true)) { raw0 ->
                            val r0 = Sites.unquote(raw0)
                            if (r0 == "connected" || r0 == "listed") gcFinish(t, true, "GitHub কানেক্ট হয়েছে ✔ — চ্যাটে ফিরছি")
                            else gcFinish(t, false, "GitHub কানেক্ট: সময় শেষ — হাতে শেষ করুন")
                        }
                    } else gcFinish(t, false, "GitHub কানেক্ট: সময় শেষ — হাতে শেষ করুন")
                    return
                }
                val u = t.web.url ?: ""
                val uri = Uri.parse(u); val host = uri.host ?: ""; val path = uri.path ?: ""
                if (host.isNotEmpty()) gcNote(host + path.take(60))
                when {
                    host == "github.com" -> {
                        val isLogin = (path == "/login" || path == "/session") && gcLogins < 2
                        val cred = if (isLogin) GitCred.get(this@MainActivity) else null
                        val js = GitConnect.githubJs(cred?.first, cred?.second, CodeBox.peek(10 * 60000L))
                        t.web.evaluateJavascript(js) { raw ->
                            val r = Sites.unquote(raw)
                            if (r.isNotEmpty() && r != "waiting") gcNote(r.take(40))
                            when (r) {
                                "login" -> gcLogins++
                                "needcode" -> gcNeedCode()
                                "codefilled" -> { CodeBox.clear(); gcLastRun = System.currentTimeMillis(); if (++gcCodeTries > 3) gcFinish(t, false, "GitHub কোড মেলেনি, নিজে দিন") }
                                "manual" -> gcFinish(t, false, "GitHub ২-ধাপ যাচাই/ক্যাপচা চাইছে — এই পাতায় আপনি হাতে শেষ করুন")
                                "nocred" -> gcFinish(t, false, if (gcLogins > 0) "ইমেইল/পাসওয়ার্ড দিয়ে $gcLogins বার চেষ্টা করেও GitHub-এ লগইন হয়নি — পাসওয়ার্ড ভুল বা পাতা ধীর হতে পারে" else "GitHub ইমেইল/পাসওয়ার্ড পাওয়া যায়নি — মেনু থেকে দিন")
                                // রিপোজিটরি অ্যাক্সেস: Only select → All → Save হয়ে গেছে; claude.ai-তে ফিরে কানেক্ট যাচাই
                                "repodone" -> { gcRepoDone = true; gcLastRun = System.currentTimeMillis(); Toast.makeText(this@MainActivity, "All repositories সেভ হয়েছে — কানেক্ট যাচাই হচ্ছে…", Toast.LENGTH_SHORT).show(); t.web.loadUrl(GitConnect.CONNECTORS) }
                                else -> if (r.startsWith("clicked:")) { gcLastRun = System.currentTimeMillis() }
                            }
                        }
                    }
                    host == "claude.ai" || host == "www.claude.ai" -> {
                        // পাতার নাম/ঠিকানা বদলায় (connectors/github ↔ plugins/UUID ↔ অন্য পথ): ঠিকানা নয়, পাতার ভেতরের লেখা দেখে JS GitHub চিনে নেয়
                        t.web.evaluateJavascript(GitConnect.claudeJs(!gcRepoDone && gcInstallClicks < 3)) { raw ->
                            val r = Sites.unquote(raw)
                            if (r == "loading") return@evaluateJavascript
                            if (r != "waiting") gcNote(r.take(40))
                            if (r == "listed") { gcSawConn = true; gcFinish(t, true, "GitHub কানেক্ট আছে ✔ — চ্যাটে ফিরছি"); return@evaluateJavascript }
                            if (r == "waiting:conn" || r == "connected") gcSawConn = true
                            if (r != "wrongpage" && r != "loading") gcSeenPage = true
                            if (r == "wrongpage") {
                                if (!path.startsWith("/customize")) {
                                    // কানেক্টর/Plugins পাতার বাইরে (চ্যাট ইত্যাদি): সর্বোচ্চ ২ বার কানেক্টর পাতা খুলি, তারপর শেষবার পড়ে দেখে সিদ্ধান্ত
                                    val nw = System.currentTimeMillis()
                                    if (nw - gcStartAt > 8000L && nw - gcLastLoad > 12000L) {
                                        if (++gcReloads > 2) { gcProbeFinish(t, "Claude-এর GitHub কানেক্টর পাতা খোলা যায়নি (পাতা বদলে গেছে?) — হাতে GitHub কানেক্ট করুন"); return@evaluateJavascript }
                                        gcLastLoad = nw; gcLoads++; t.web.loadUrl(if (gcReloads % 2 == 1) GitConnect.CONNECTORS_ALT else GitConnect.CONNECTORS)
                                    }
                                    return@evaluateJavascript
                                }
                                // আগে আসল পাতা চিনে থাকলে, এখন অন্য পাতায় (Plugins তালিকা) গেছি মানে claude.ai নিজে সরিয়েছে → আর কানেক্টর খুলে ঘোরা নয়, চ্যাটে ফিরি
                                if (gcSawConn || (gcSeenPage && gcConnectClicks == 0 && !gcInstalled)) { gcFinish(t, true, "GitHub কানেক্ট হয়েছে ✔ — চ্যাটে ফিরছি"); return@evaluateJavascript }
                                if (++gcWrong > 2) { gcProbeFinish(t, "ভুল পাতায় আছি — অটো-কানেক্ট থামিয়ে চ্যাটে ফিরছি, হাতে করুন"); return@evaluateJavascript }
                                val nw2 = System.currentTimeMillis()
                                if (nw2 - gcLastLoad > 6000L) { gcLastLoad = nw2; gcLoads++; t.web.loadUrl(if (gcWrong % 2 == 1) GitConnect.CONNECTORS else GitConnect.CONNECTORS_ALT) }
                                return@evaluateJavascript
                            }
                            if (r == "clicked:Install") { gcInstalled = true; gcInstallClicks++ }
                            if (r == "clicked:Connect" && ++gcConnectClicks > 4) gcFinish(t, false, "GitHub Connect বারবার চেপেও হয়নি — হাতে করুন")
                            else if (r == "connected") gcFinish(t, true, "GitHub কানেক্ট হয়েছে ✔ — চ্যাটে ফিরছি")
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                if (gcTab != null) handler.postDelayed(this, 3000L)
            }
        }
    }

    /** GitHub ইমেইলে কোড চেয়েছে: নোটিফিকেশন-অ্যাক্সেস না থাকলে একবার সেটিংস খুলে দেয়; কোড এলে পরের টিকে নিজে বসে যায় */
    private fun gcNeedCode() {
        val on = try { android.provider.Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true } catch (_: Exception) { false }
        if (!on && !gcAskedNotif) {
            gcAskedNotif = true
            Toast.makeText(this, "নোটিফিকেশন অ্যাক্সেস চালু করুন, তাহলে GitHub-এর কোড নিজে বসে যাবে", Toast.LENGTH_LONG).show()
            try { startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        }
    }

    private fun editGitCred() {
        val cur = GitCred.get(this)
        val e = EditText(this).apply { hint = "GitHub ইমেইল/ইউজারনেম"; setText(cur?.first ?: ""); inputType = android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS }
        val pw = EditText(this).apply { hint = if (cur != null) "পাসওয়ার্ড (বদলাতে নতুনটা লিখুন)" else "GitHub পাসওয়ার্ড"; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val sw = android.widget.CheckBox(this).apply { text = "Claude GitHub নেই বললে নিজে কানেক্ট করুক"; isChecked = gcAuto() || cur == null }
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0); addView(e); addView(pw); addView(sw) }
        AlertDialog.Builder(this).setTitle("GitHub অটো-কানেক্ট")
            .setMessage("ইমেইল ও পাসওয়ার্ড ফোনের Keystore-এ এনক্রিপ্ট হয়ে থাকে এবং শুধু github.com-এর লগইন পাতায় বসে। ২-ধাপ যাচাই চালু থাকলে লগইনে আপনাকেই কোড দিতে হবে।\nখালি রেখে সেভ করলে মুছে যাবে।")
            .setView(l)
            .setPositiveButton("সেভ") { _, _ ->
                val em = e.text.toString().trim(); val pp = pw.text.toString().ifEmpty { cur?.second ?: "" }
                GitCred.put(this, em, if (em.isBlank()) "" else pp)
                Store.prefs(this).edit().putBoolean("gc_auto", sw.isChecked && em.isNotBlank()).apply()
                Toast.makeText(this, if (em.isBlank()) "মুছে ফেলা হয়েছে" else "সেভ হয়েছে", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("এখনই চালান") { _, _ ->
                val t = cur2()
                if (t == null || t.site == null) Toast.makeText(this, "আগে একটা Claude ওয়ার্কস্পেস ট্যাব খুলুন", Toast.LENGTH_LONG).show()
                else gcBegin(t, manual = true)
            }
            .setNegativeButton("বাতিল", null).show()
    }
    private fun cur2(): Tab? = cur

    private fun checkStuck(t: Tab) {
        val u = t.url
        if (u.contains("/chat/") || u.contains("/code/")) t.chatUrl = u
        t.web.evaluateJavascript(Sites.STUCK_JS) { raw ->
            val hit = Sites.unquote(raw)
            if (hit.isBlank() || t !== cur) { t.stuckHits = 0; if (hit.isBlank() && t.stuckReloads > 0 && System.currentTimeMillis() - t.stuckReloadAt > 120000L) t.stuckReloads = 0; return@evaluateJavascript }
            t.stuckHits++
            if (t.stuckHits == 1) { t.web.evaluateJavascript(Sites.STUCK_SOFT_JS, null); return@evaluateJavascript }
            val now = System.currentTimeMillis()
            if (t.stuckHits >= 3 && now - t.stuckReloadAt > 40000L && t.stuckReloads < 6) {
                t.stuckHits = 0; t.stuckReloadAt = now; t.stuckReloads++
                val target = if (u.contains("/chat/") || u.contains("/code/")) null else t.chatUrl.ifBlank { null }
                if (!u.contains("/chat/") && !u.contains("/code/") && target == null) return@evaluateJavascript
                Toast.makeText(this, "নেট ধীর ছিল — চ্যাট আবার লোড হচ্ছে", Toast.LENGTH_SHORT).show()
                if (target == null) t.web.reload() else t.web.loadUrl(target)
            }
        }
    }

    /** তালিকায় এর পরের সেই ওয়ার্কস্পেস যার লিমিট সম্প্রতি শেষ হয়নি; না থাকলে null (দুটো সাইটের মধ্যে অনন্ত দৌড় এড়ায়) */
    private fun nextAvailable(all0: List<Site>, id: String?): Site? {
        // রিজার্ভ অটো সুইচের বাইরে: তাতে সুইচ হয় না, আর রিজার্ভের নিজের লিমিটে অন্যটায় যাওয়াও নয়
        if (all0.firstOrNull { it.id == id }?.let { Sites.isReserve(this, it) } == true) return null
        val list = all0.filter { !Sites.isReserve(this, it) }
        if (list.size < 2) return null
        val i = list.indexOfFirst { it.id == id }; val now = System.currentTimeMillis()
        val ck = list.getOrNull(i)?.let { AgentBus.kindOf(it) } ?: "text"
        for (k in 1 until list.size) {
            val s = list[((i + k) % list.size + list.size) % list.size]
            //  অডিও/ইমেজ/ভিডিও এজেন্ট আর টেক্সট এজেন্ট একে অপরের বদলি নয়: লিমিটে শুধু নিজের ক্যাটাগরিতে যাবে
            if (AgentBus.kindOf(s) != ck) continue
            if ((siteLimited[s.id] ?: 0L) < now) return s
        }
        return null
    }

    // ---------- এজেন্ট স্বয়ংক্রিয় পাঠানো: সারিতে কাজ থাকলে ওয়ার্কস্পেসের চ্যাটে নির্দেশ বসিয়ে পাঠায় ----------
    private var agBusy = false
    private var agLastLimitAt = 0L
    private var agNoTokWarned = false
    private val agSent = HashMap<Int, Long>()
    private val agTries = HashMap<Int, Int>()
    private val agWarned = HashSet<Int>()
    /** কাজ #id-র জন্য এজেন্টের সাইট নিজে খোলার চেষ্টা কতবার হয়েছে (সর্বোচ্চ ২, অনন্ত খোলা এড়াতে) */
    private val agOpened = HashMap<Int, Int>()
    private fun agentAuto() = Store.prefs(this).getBoolean("agent_auto", true)
    // কাজ-সচেতন ঘুম: যে ট্যাবে কাজ চলছে (busyUntil) সেটা কখনো ঘুমায় না। অলস ট্যাব ঘুমায় (ঠিকানা মনে থাকে, WebView খালি; ফিরলে/কাজ এলে আবার জাগে)।
    // • Reserve ওয়ার্কস্পেস: ২ মিনিট অলস থাকলেই ঘুম • অন্যগুলো: সচল ট্যাব ৪টির বেশি হলে পুরনো অলস ট্যাব (ওয়ার্কস্পেস ৫ মিনিট, সাধারণ ১০ মিনিট)
    private val sleeper = object : Runnable {
        override fun run() {
            try {
                val now = System.currentTimeMillis()
                val sites = Sites.all(this@MainActivity)
                var awake = tabs.count { it.sleepUrl.isEmpty() && !it.isHome && it.jobKey == null }
                val cands = tabs.filter { it !== cur && it !== gcTab && it.jobKey == null && !it.isHome && !it.incognito && it.sleepUrl.isEmpty()
                    && it.errUrl == null && it.url.startsWith("http") && now > it.busyUntil }.sortedBy { it.lastUsed }
                for (t in cands) {
                    val idle = now - t.lastUsed
                    val reserve = t.site != null && sites.firstOrNull { it.id == t.site }?.let { Sites.isReserve(this@MainActivity, it) } == true
                    val doSleep = if (reserve) idle > 2 * 60000L else (awake > 4 && idle > (if (t.site != null) 5 else 10) * 60000L)
                    if (!doSleep) continue
                    t.sleepUrl = t.web.url?.takeIf { u -> u.startsWith("http") } ?: t.url
                    t.web.loadUrl("about:blank"); awake--
                }
            } catch (_: Exception) {
            } finally {
                handler.postDelayed(this, 60000L)
            }
        }
    }

    private val agentTick = object : Runnable {
        override fun run() {
            // আগে ব্রাউজার নিজে করার মতো কাজ (ওয়ার্কস্পেস কমান্ড) সেরে নেয়, তারপর বাকিগুলো এজেন্টকে পাঠায়
            try { RemoteRules.refresh(this@MainActivity) } catch (_: Exception) {}
            try {
                val tk = Secret.get(this@MainActivity)
                if (tk.isNotEmpty()) Thread {
                    try { AutoLogin.syncSites(this@MainActivity, tk) { refreshHomes() } } catch (_: Exception) {}
                    try { AutoLogin.pollTasks(this@MainActivity, tk) { st -> openSite(st.id); refreshHomes() } } catch (_: Exception) {}
                    try { AutoLogin.pollBus(this@MainActivity, tk) { st -> openSite(st.id); refreshHomes() } } catch (_: Exception) {}
                    runOnUiThread { try { if (agentAuto() && !agBusy && overlay == null) agentDispatch() } catch (_: Exception) {} }
                }.start()
                else if (agentAuto() && !agBusy && overlay == null) agentDispatch()
            } catch (_: Exception) {}
            handler.postDelayed(this, 30000L)
        }
    }

    private fun agentDispatch() {
        val tok = Secret.get(this)
        if (tok.isBlank()) {
            if (!agNoTokWarned && tabs.any { it.site != null }) { agNoTokWarned = true; Toast.makeText(this, "এজেন্ট স্বয়ংক্রিয় পাঠানোর জন্য মেনুতে GitHub টোকেন সেট করুন", Toast.LENGTH_LONG).show() }
            return
        }
        if (System.currentTimeMillis() - agLastLimitAt < 120000L) return
        val sites = Sites.all(this).filter { !Sites.isReserve(this, it) }   // রিজার্ভে কাজ পাঠানো হয় না
        val cands = tabs.filter { it.site != null }.mapNotNull { t ->
            val s = sites.firstOrNull { it.id == t.site } ?: return@mapNotNull null
            val a = AgentBus.agentOf(s) ?: return@mapNotNull null
            if ((siteLimited[s.id] ?: 0L) > System.currentTimeMillis()) null else Triple(t, s, a)
        }
        // ট্যাব খোলা নেই এমন এজেন্ট-সাইট: কাজ এলে নিজে খুলবে (অটো-ওপেন)
        val nowMs = System.currentTimeMillis()
        val closed = sites.filter { s -> AgentBus.agentOf(s) != null && tabs.none { it.site == s.id } && (siteLimited[s.id] ?: 0L) <= nowMs }
        if (cands.isEmpty() && closed.isEmpty()) return
        agBusy = true
        Thread {
            try {
                // ওয়ার্কস্পেস বানানো/লগইন ব্রাউজারের নিজের কাজ: আগে সেগুলো সেরে নিই, কোনোভাবেই এজেন্টকে (Claude) পাঠাই না
                try { AutoLogin.pollTasks(this, tok) { st -> openSite(st.id); refreshHomes() } } catch (_: Exception) {}
                val d = (AgentBus.load(tok) ?: return@Thread).d
                val now = System.currentTimeMillis()
                val ok = cands.filter { !AgentBus.inLimit(d, it.third) }
                var task: org.json.JSONObject? = null
                var pickX: Triple<Tab, Site, String>? = null
                for (tk0 in AgentBus.queuedAll(d)) {
                    val id0 = tk0.optInt("id")
                    if (AutoLogin.isBrowserTask(this, tk0.optString("text"))) continue   // ব্রাউজারের কাজ — এজেন্টকে নয়
                    if (AutoLogin.aiPending(this, id0)) continue   // AI এখনো কাজটা দেখেনি — আগে সে ঠিক করুক
                    // একই কাজ ১০ মিনিটের মধ্যে আবার নয়; একই কাজে সর্বোচ্চ ৩ বার (এজেন্ট না ধরলে অনন্ত পাঠানো এড়াতে)
                    if (now - (agSent[id0] ?: 0L) < 600000L || (agTries[id0] ?: 0) >= 3) return@Thread
                    // হাবে বেছে নেওয়া এজেন্ট (target) থাকলে শুধু তার ওয়ার্কস্পেসে; তার লিমিট শেষ হলে অন্য এজেন্টে যেতে পারে
                    val want = tk0.optString("target")
                    val pool = when {
                        want.isNotEmpty() && !AgentBus.inLimit(d, want) -> ok.filter { it.third == want }
                        AgentBus.isMedia(want) -> emptyList()
                        else -> ok.filter { AgentBus.groupOf(it.third) == "text" }
                    }
                    if (pool.isEmpty()) {
                        // এই কাজের এজেন্টের সাইট খোলা না থাকলে নিজে খুলি, কয়েক সেকেন্ড পর আবার পাঠানোর চেষ্টা
                        val cs = closed.firstOrNull { c ->
                            val a = AgentBus.agentOf(c) ?: return@firstOrNull false
                            !AgentBus.inLimit(d, a) && (if (want.isNotEmpty()) a == want else AgentBus.groupOf(a) == "text")
                        }
                        if (cs != null && (agOpened[id0] ?: 0) < 2) {
                            agOpened[id0] = (agOpened[id0] ?: 0) + 1
                            runOnUiThread {
                                Toast.makeText(this, "কাজ #$id0 — ${cs.name} খোলা হচ্ছে…", Toast.LENGTH_LONG).show()
                                openSite(cs.id)
                                handler.postDelayed({ if (!agBusy && overlay == null) agentDispatch() }, 9000L)
                            }
                            return@Thread
                        }
                        if (want.isNotEmpty() && agWarned.add(id0)) runOnUiThread { Toast.makeText(this, "কাজ #$id0 ${AgentBus.label(want)}-এর জন্য — ${AgentBus.label(want)}-এর ওয়ার্কস্পেস ট্যাব খুলুন", Toast.LENGTH_LONG).show() }
                        continue
                    }
                    task = tk0; pickX = pool.firstOrNull { it.first === cur } ?: pool.firstOrNull { it.first.sleepUrl.isEmpty() } ?: pool.first(); break
                }
                val tkF = task ?: return@Thread
                val pick = pickX ?: return@Thread
                if (pick.first.sleepUrl.isNotEmpty()) {   // ঘুমন্ত ওয়ার্কস্পেস: আগে জাগাই, লোড হলে (৯ সেকেন্ড পর) কাজ পাঠাই
                    runOnUiThread { wakeTab(pick.first); handler.postDelayed({ if (!agBusy && overlay == null) agentDispatch() }, 9000L) }
                    return@Thread
                }
                val id = tkF.optInt("id")
                val text = if (AgentBus.isMedia(pick.third) || AgentBus.isChat(pick.third)) AgentBus.mediaPrompt(tkF.optString("text"), tkF.optString("note")) else AgentBus.prompt(pick.third, id, tkF.optString("text"), tkF.optString("note"), tkF.optInt("progress"), tok)
                agSent[id] = now; agTries[id] = (agTries[id] ?: 0) + 1
                AgentBus.mutate(tok, "dispatch") { dd ->
                    AgentBus.ev(dd, "টাস্ক #$id ${pick.third}-কে পাঠানো হয়েছে")
                    //  মিডিয়া এজেন্ট bus.sh চালায় না, তাই পাঠানোর পরই টাস্কটা হাতে-দেওয়া হিসেবে শেষ ধরা হয় (নইলে বারবার পাঠাত)
                    if (AgentBus.isMedia(pick.third) || AgentBus.isChat(pick.third)) dd.optJSONArray("tasks")?.let { a ->
                        for (q in 0 until a.length()) { val t = a.getJSONObject(q); if (t.optInt("id") == id) t.put("status", "done").put("agent", pick.third).put("progress", 100).put("note", "এজেন্টকে পাঠানো হয়েছে").put("updated", AgentBus.now()) }
                    }
                    true
                }
                runOnUiThread {
                    if (tabs.contains(pick.first)) {
                        Toast.makeText(this, "কাজ #$id ${pick.second.name}-এর চ্যাটে পাঠানো হচ্ছে…", Toast.LENGTH_LONG).show()
                        fillInput(pick.first, text, 0, true)
                    }
                }
            } finally { agBusy = false }
        }.start()
    }

    private fun onLimit(t: Tab, hit: String) {
        agLastLimitAt = System.currentTimeMillis()
        t.site?.let { sid -> Sites.all(this).firstOrNull { it.id == sid }?.let { AgentBus.agentOf(it) }?.let { ag ->
            val tk = Secret.get(this); if (tk.isNotBlank()) Thread { AgentBus.limit(tk, ag, hit) }.start() } }
        t.site?.let { siteLimited[it] = System.currentTimeMillis() + 5 * 3600 * 1000L }
        val nx = nextAvailable(Sites.all(this), t.site)
        if (nx == null) {
            val isRsv = Sites.all(this).firstOrNull { it.id == t.site }?.let { Sites.isReserve(this, it) } == true
            Toast.makeText(this, if (isRsv) "Reserve-এর লিমিট শেষ মনে হচ্ছে — Reserve অটো সুইচ করে না; চাইলে মেনু › “এই চ্যাট অন্য ওয়ার্কস্পেসে নিন” থেকে নিজে বেছে নিন" else "সব ওয়ার্কস্পেসের লিমিট শেষ মনে হচ্ছে — পরে আবার চেষ্টা করুন", Toast.LENGTH_LONG).show()
            return
        }
        if (autoSwitch) {
            Toast.makeText(this, "লিমিট শেষ (“$hit”) — ${nx.name}-এ নেওয়া হচ্ছে", Toast.LENGTH_LONG).show()
            handoff(t, nx, true)
        } else askSwitch(t, hit, nx)
    }

    private fun askSwitch(t: Tab, hit: String, nx: Site) {
        val from = Sites.all(this).firstOrNull { it.id == t.site }?.name ?: "এই সাইট"
        limitDialogOpen = true
        AlertDialog.Builder(this).setTitle("লিমিট শেষ মনে হচ্ছে")
            .setMessage("$from-এ পাওয়া গেছে: “$hit”\n\n${nx.name}-এ যাবেন? এই চ্যাটের শেষ অংশ কপি হয়ে নতুন চ্যাটের ঘরে বসানোর চেষ্টা হবে।")
            .setPositiveButton("${nx.name}-এ যান") { _, _ -> handoff(t, nx) }
            .setNeutralButton("অন্যটি বেছে নিন") { _, _ -> pickHandoff(t) }
            .setNegativeButton("না", null)
            .setOnDismissListener { limitDialogOpen = false }.show()
    }

    /** এই চ্যাট কোন ওয়ার্কস্পেসে নেবেন তা বেছে নেওয়ার তালিকা */
    private fun pickHandoff(t: Tab) {
        val others = Sites.all(this).filter { it.id != t.site }   // হাতে বেছে নেওয়ায় Reserve-ও থাকে (শুধু অটো সুইচে বাদ)
        if (others.isEmpty()) { Toast.makeText(this, "আর কোনো ওয়ার্কস্পেস নেই — হোম থেকে নতুন যোগ করুন", Toast.LENGTH_LONG).show(); return }
        AlertDialog.Builder(this).setTitle("এই চ্যাট কোথায় নেবেন?")
            .setItems(others.map { it.name }.toTypedArray()) { _, i -> handoff(t, others[i]) }
            .setNegativeButton("বাতিল", null).show()
    }

    private var lastSnapAt = 0L

    private fun chatPath(u: String?): String = try { Uri.parse(u ?: "").path.orEmpty() } catch (_: Exception) { "" }

    /** চ্যাটের লেখা পড়ে ট্যাবে (ও ডিস্কে, গোপন-মুক্ত করে) রাখে; ৬০ অক্ষরের কম হলে (খালি/লোডিং পাতা) আগের ভালো ব্যাকআপ রেখে দেয় */
    private fun snapChat(t: Tab) {
        val u = t.web.url ?: return
        if (t.site == null || t.sleepUrl.isNotEmpty() || t.isHome || !u.startsWith("http")) return
        try {
            t.web.evaluateJavascript(Sites.EXTRACT_JS) { raw ->
                val c = Sites.cleanChat(Sites.parseExtract(raw).first)
                if (c.length >= 60) {
                    t.lastChat = c; t.lastChatUrl = chatPath(u); t.lastChatAt = System.currentTimeMillis()
                    try { Store.prefs(this).edit().putString("lastchat_" + t.site, JSONObject().put("t", c).put("u", t.lastChatUrl).put("at", t.lastChatAt).toString()).apply() } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}
    }

    /** এই ট্যাবের এই পাতার (একই ঠিকানার পথ) ১২ ঘণ্টার মধ্যের ব্যাকআপ চ্যাট; ট্যাবের স্মৃতিতে না থাকলে ডিস্ক থেকে; নইলে খালি */
    private fun cachedChat(t: Tab, url: String?): String {
        val p = chatPath(url); val now = System.currentTimeMillis()
        if (p.isNotEmpty() && t.lastChat.isNotEmpty() && t.lastChatUrl == p && now - t.lastChatAt < 12 * 3600000L) return t.lastChat
        try {
            val o = JSONObject(Store.prefs(this).getString("lastchat_" + t.site, null) ?: return "")
            if (p.isNotEmpty() && o.optString("u") == p && now - o.optLong("at") < 12 * 3600000L) return o.optString("t")
        } catch (_: Exception) {}
        return ""
    }

    /** চ্যাটের লেখা তোলে: ১) লাইভ পাতা থেকে, ৬০ অক্ষরের কম এলে ১.৫ সেকেন্ড পর পর আরও ৩ বার ২) তবু না পেলে (বা ট্যাব ঘুমন্ত হলে) সংরক্ষিত ব্যাকআপ।
     *  cb(লেখা, কারণ/তথ্য) — লেখা খালি হলে কারণ দেখে ঠিক কেন ব্যর্থ হলো বোঝা যায় */
    private fun extractChat(t: Tab, attempt: Int = 0, cb: (String, String) -> Unit) {
        if (t.sleepUrl.isNotEmpty()) { val k = cachedChat(t, t.sleepUrl); cb(k, if (k.isEmpty()) "ট্যাব ঘুমন্ত, ব্যাকআপও নেই" else "ট্যাব ঘুমন্ত, ব্যাকআপ থেকে"); return }
        val liveUrl = t.web.url
        // প্রথম চেষ্টায় আগে গুটানো সারি ("Ran N commands" ইত্যাদি) খুলে নেয়, তারপর ১.৫ সেকেন্ড পর পড়ে — যাতে কাজের বিবরণও কপিতে যায়
        if (attempt == 0) {
            try { t.web.evaluateJavascript(Sites.EXPAND_JS, null) } catch (_: Exception) {}
            handler.postDelayed({ if (tabs.contains(t)) extractChat(t, 1, cb) else cb("", "ট্যাব বন্ধ") }, 1500L)
            return
        }
        try {
            t.web.evaluateJavascript(Sites.EXTRACT_JS) { raw ->
                val (txt, d) = Sites.parseExtract(raw)
                val c = Sites.cleanChat(txt)
                if (c.length >= 60) {
                    t.lastChat = c; t.lastChatUrl = chatPath(liveUrl); t.lastChatAt = System.currentTimeMillis()
                    cb(c, d)
                } else if (attempt < 4 && tabs.contains(t)) {
                    handler.postDelayed({ extractChat(t, attempt + 1, cb) }, 1500L)
                } else {
                    val k = cachedChat(t, liveUrl)
                    if (k.length > c.length) cb(k, "লাইভ পড়া ব্যর্থ, ব্যাকআপ থেকে | " + d) else cb(c, "চেষ্টা " + (attempt + 1) + " বার | " + d)
                }
            }
        } catch (e: Exception) { cb(cachedChat(t, liveUrl), "evaluateJavascript ত্রুটি: " + e.message) }
    }

    /** চলতি চ্যাটের শেষ অংশ ক্লিপবোর্ডে কপি করে অন্য ওয়ার্কস্পেসের নতুন চ্যাটে খুলে ইনপুট ঘরে বসায়।
     *  send=true (স্বয়ংক্রিয় সুইচ) হলে নিজেই পাঠিয়ে দেয়; হাতে বেছে নিলে শুধু বসায়, পাঠায় না। আগের ট্যাব খোলা থাকে */
    private fun handoff(from: Tab, to: Site, send: Boolean = false) {
        val fromName = Sites.all(this).firstOrNull { it.id == from.site }?.name ?: "আগের সাইট"
        // আগের ট্যাব Claude Code চ্যাট হলে গন্তব্যেও সাধারণ চ্যাট নয়, Claude Code (/code) পেজ খোলে এবং রিপোর নাম সাথে পাঠায়
        val fromUrl = from.web.url ?: from.url
        val isCode = Sites.isCodeHandoff(fromUrl, to)
        val destUrl = Sites.handoffUrl(fromUrl, to)
        extractChat(from) { chatRaw, why ->
            val chat = chatRaw.trim()
            Store.prefs(this).edit().putString("handoff_diag", java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date()) + " | " + (if (chat.isBlank()) "ব্যর্থ" else "সফল " + chat.length + " অক্ষর") + " | " + why).apply()
            if (chat.isBlank()) Toast.makeText(this, "চ্যাটের লেখা পড়া যায়নি — কারণ: " + why.take(160), Toast.LENGTH_LONG).show()
            fun deliver(repo: String, cands: List<String>) {
                // সংরক্ষিত GitHub টোকেন শুধু তখনই যায় যখন কাজটা GitHub/Claude Code-সংক্রান্ত (রিপো জানা আছে বা চ্যাটে github আছে)
                // টোকেন + GitHub ইমেইল/পাসওয়ার্ড (যা সংরক্ষিত আছে) প্রতিটি সুইচে সবসময় যায়: চ্যাট GitHub-সংক্রান্ত মনে হোক বা না হোক, চ্যাটের লেখা না পাওয়া গেলেও
                val tok = Secret.get(this)
                val cred = GitCred.get(this)
                val useTok = tok.isNotBlank() || cred != null
                val payload = if (chat.isBlank() && !useTok) "" else Sites.handoffText(fromName, chat, repo, tok, cands, cred)
                if (payload.isNotEmpty()) {
                    val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    val clip = android.content.ClipData.newPlainText("chat", payload)
                    if (useTok) {
                        // টোকেন থাকলে ক্লিপবোর্ডে "সংবেদনশীল" চিহ্ন (Android ১৩+ এ পর্দায় দেখায় না) এবং ২ মিনিট পর মুছে ফেলা
                        try { if (android.os.Build.VERSION.SDK_INT >= 33) clip.description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) } } catch (_: Exception) {}
                        handler.postDelayed({ try { if (android.os.Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip() } catch (_: Exception) {} }, 120000L)
                    }
                    cm.setPrimaryClip(clip)
                }
                val tab = openSite(to.id, true, destUrl)
                if (tab != null) {
                    if (payload.isEmpty()) Toast.makeText(this, "কপি করার মতো লেখা পাওয়া যায়নি — শুধু ${to.name} খোলা হয়েছে", Toast.LENGTH_LONG).show()
                    else {
                        if (!send) Toast.makeText(this, "চ্যাট কপি হয়েছে — ${to.name}-এর ঘরে বসানোর চেষ্টা চলছে (না বসলে পেস্ট করুন)", Toast.LENGTH_LONG).show()
                        //  workspace switch: age box-e lekha boshao, tarpor settings-e giye GitHub connected kina dekho (na thakle connect), shesh hole abar boshiye (send hole) pathao
                        val toClaude = (Uri.parse(destUrl).host ?: "").endsWith("claude.ai")
                        if (toClaude && send && autoSwitch && gcAuto() && GitCred.has(this) && gcTab == null)
                            fillInput(tab, payload, 0, false, onFilled = { if (tabs.contains(tab) && gcTab == null) gcBegin(tab, payload, send, destUrl) })
                        else fillInput(tab, payload, 0, send)
                    }
                }
            }
            // রিপো কোনটা: ১) চ্যাটের লেখায় উল্লেখ ২) (Claude Code পেজে) পাতার GitHub লিংক ৩) মেনুর ডিফল্ট। কিছুই না মিললে (কিন্তু কাজটা GitHub-সংক্রান্ত ও টোকেন আছে) GitHub থেকে সাম্প্রতিক রিপোর তালিকা এনে বার্তায় দেয়
            val prefs = Store.prefs(this)
            val saved = prefs.getString("gitrepo", "")?.trim().orEmpty()
            fun proceed(repo: String) {
                val tok = Secret.get(this)
                if (repo.isBlank() && tok.isNotBlank()) {
                    Thread { val c = Sites.recentRepos(tok); runOnUiThread { deliver("", c) } }.start()
                } else deliver(repo, emptyList())
            }
            val fromChat = Sites.repoFromChat(chat)
            when {
                fromChat.isNotEmpty() -> proceed(fromChat)
                isCode -> from.web.evaluateJavascript(Sites.REPO_JS) { r -> proceed(Sites.unquote(r).trim().ifEmpty { saved }) }
                else -> proceed(saved)
            }
        }
    }

    /** GitHub টোকেন একবার দিলে এনক্রিপ্ট হয়ে ফোনে থাকে; লিমিটে অন্য AI-তে সুইচের সময় (GitHub-সংক্রান্ত কাজে) চ্যাটের সাথে আপনা-আপনি যায় */
    private fun editToken() {
        val e = EditText(this).apply {
            hint = "ghp_… বা github_pat_…"; setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val l = LinearLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(e) }
        val b = AlertDialog.Builder(this).setTitle("GitHub টোকেন")
            .setMessage("টোকেন ফোনের Keystore দিয়ে এনক্রিপ্ট হয়ে থাকে। লিমিট শেষে অন্য AI-তে (যেমন Claude) সুইচের সময় কাজটা GitHub/Claude Code-সংক্রান্ত হলে এটা চ্যাটের বার্তায় নিজে থেকে যোগ হবে, যাতে সে রিপোতে কাজ চালাতে পারে।\n\n⚠ মনে রাখুন: বার্তাটা ওই সাইটের চ্যাট ইতিহাসে জমা থাকবে। তাই শুধু একটি রিপোর জন্য সীমিত (fine-grained), স্বল্প মেয়াদের টোকেন দিন এবং কাজ শেষে বাতিল করুন। পুরো অ্যাকাউন্টের ক্ষমতাওয়ালা টোকেন দেবেন না।")
            .setView(l)
            .setPositiveButton("সেভ") { _, _ ->
                val v = e.text.toString().trim()
                when {
                    v.isEmpty() -> Toast.makeText(this, "কিছু লেখা হয়নি", Toast.LENGTH_SHORT).show()
                    v.length < 20 || v.any { it.isWhitespace() } -> Toast.makeText(this, "টোকেনটা ঠিক মনে হচ্ছে না (ফাঁকা বা খুব ছোট)", Toast.LENGTH_LONG).show()
                    Secret.put(this, v) -> Toast.makeText(this, "টোকেন এনক্রিপ্ট হয়ে সংরক্ষিত হয়েছে", Toast.LENGTH_SHORT).show()
                    else -> Toast.makeText(this, "সংরক্ষণ করা যায়নি", Toast.LENGTH_LONG).show()
                }
            }.setNegativeButton("বাতিল", null)
        if (Secret.has(this)) b.setNeutralButton("মুছুন") { _, _ -> Secret.put(this, ""); Toast.makeText(this, "টোকেন মুছে ফেলা হয়েছে", Toast.LENGTH_SHORT).show() }
        b.show()
    }

    /** মেনু থেকে ডিফল্ট GitHub রিপো (মালিক/রিপো) সেট করা — Claude Code হ্যান্ডঅফে এটাই সাথে যায় */
    private fun editRepo() {
        val e = EditText(this).apply { hint = "মালিক/রিপো (যেমন name/project)"; setText(Store.prefs(this@MainActivity).getString("gitrepo", "") ?: "") }
        val l = LinearLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(e) }
        AlertDialog.Builder(this).setTitle("ডিফল্ট GitHub রিপো")
            .setMessage("Claude Code চ্যাট অন্য ওয়ার্কস্পেসে নিলে এই রিপোর নাম চ্যাটের সাথে যাবে, নতুন সেশন নিজেই রিপো যোগ করে নেবে। খালি রাখলে পাতার GitHub লিংক থেকে খুঁজে নেওয়া হবে। কোনো টোকেন বা পাসওয়ার্ড এখানে দেবেন না।")
            .setView(l)
            .setPositiveButton("সেভ") { _, _ -> Store.prefs(this).edit().putString("gitrepo", e.text.toString().trim().removePrefix("https://github.com/").trim('/')).apply() }
            .setNegativeButton("বাতিল", null).show()
    }

    /** ট্যাবের সাইট কোন এজেন্ট (claude/gemini/grok/audio/image/video); সাইট না হলে/অচেনা হলে null → সাধারণ আচরণ */
    private fun agentOfTab(t: Tab): String? =
        t.site?.let { sid -> Sites.all(this).firstOrNull { it.id == sid }?.let { AgentBus.agentOf(it) } }
            ?: (if (t.site != null) RemoteRules.agentForHost(AutoLogin.hostOf(t.web.url ?: t.url)) else null)   // অচেনা সাইট: রিপোর নিয়ম শিখিয়ে দিলে

    private fun fillInput(t: Tab, text: String, n: Int, send: Boolean, onFilled: (() -> Unit)? = null, ep: Int = autoEpoch) {
        if (send) t.busyUntil = System.currentTimeMillis() + 20 * 60000L   // কাজ পাঠানো হলে ২০ মিনিট এই ট্যাব ঘুমাবে না
        if (t.sleepUrl.isNotEmpty()) wakeTab(t)
        if (ep != autoEpoch) return
        if (n >= 12) { if (send) giveUp(t, "ঘরে বসানো যায়নি — চ্যাট ক্লিপবোর্ডে আছে, পেস্ট করে পাঠান"); onFilled?.invoke(); return }
        handler.postDelayed({
            if (!tabs.contains(t) || ep != autoEpoch) return@postDelayed
            // কানেক্টর/সেটিংস পাতায় চ্যাটের ঘর নেই: ওখানে খুঁজে ব্যর্থ না হয়ে আগে চ্যাট পাতায় ফিরি (প্রতি ৪ চেষ্টায় একবার লোড, মাঝে অপেক্ষা)
            val curUrl = t.web.url ?: ""
            if (gcTab == null && Regex("claude\\.ai/customize").containsMatchIn(curUrl)) {
                if (send && onFilled == null && curUrl.contains("integration-github") && gcCanAutoStart()) {
                    val back = listOf(t.chatUrl, t.url).firstOrNull { it.startsWith("http") && !it.contains("/customize") } ?: "https://claude.ai/code"
                    gcBegin(t, text, send, back)
                    return@postDelayed
                }
                if (n % 4 == 0) {
                    val back = when {
                        gcBack.startsWith("http") && !gcBack.contains("/customize") -> gcBack
                        t.chatUrl.isNotBlank() -> t.chatUrl
                        else -> "https://claude.ai/new"
                    }
                    t.web.loadUrl(back)
                }
                fillInput(t, text, n + 1, send, onFilled, ep)
                return@postDelayed
            }
            // লিমিট/আপগ্রেড পপআপ ঘর ঢেকে রাখলে আগে সরাই
            if (clickOn()) t.web.evaluateJavascript(Sites.DISMISS_JS, null)
            t.web.evaluateJavascript(AutoClick.fillJs(agentOfTab(t), text)) { r ->
                if (r == null || !r.contains("ok")) {
                    // ইনপুট ঘর নেই: ১) মিডিয়া/অচেনা সাইটে "Create new dialog"-জাতীয় শুরুর বোতাম চাপি; ২) নইলে প্ল্যান/স্বাগত পেজ আটকালে "Use Claude for free" বা ← চেপে পার করি; তারপর আবার চেষ্টা
                    if (!clickOn()) { fillInput(t, text, n + 1, send, onFilled, ep); return@evaluateJavascript }
                    t.web.evaluateJavascript(AutoClick.prepJs(agentOfTab(t))) { pr ->
                        if (pr != null && pr.contains("clicked")) fillInput(t, text, n + 1, send, onFilled, ep)
                        else t.web.evaluateJavascript(Sites.PASS_JS) { _ -> fillInput(t, text, n + 1, send, onFilled, ep) }
                    }
                } else if (send && clickOn()) sendInput(t, 0, text, 0, ep) else onFilled?.invoke()
            }
        }, if (n == 0) 4000L else 3000L)
    }

    /** বসানো লেখা পাঠায়: বোতাম চেপে, না পেলে Enter দিয়ে (সাইটভেদে বোতাম তৈরি হতে একটু সময় লাগে, তাই কয়েকবার চেষ্টা)।
     *  পাঠানোর পর যাচাই করে ঘর খালি হয়েছে কিনা (verifySent); না হলে পপআপ সরিয়ে আবার চাপে, শেষে লিমিট দেখে পরের অ্যাকাউন্টে যায় */
    private fun sendInput(t: Tab, n: Int, text: String = "", round: Int = 0, ep: Int = autoEpoch) {
        if (ep != autoEpoch || !clickOn()) return
        // বসানোর পর পাঠানোর বোতাম চালু হতে সময় লাগে (লেখা লম্বা হলে আরও) — তাই চালু বোতাম পাওয়া পর্যন্ত ১২ বার চেষ্টা; শেষে Enter
        if (n > 12) { giveUp(t, "স্বয়ংক্রিয় পাঠানো যায়নি — লেখা চ্যাট বক্সে আছে, নিজে পাঠান"); return }
        handler.postDelayed({
            if (!tabs.contains(t) || ep != autoEpoch || !clickOn()) return@postDelayed
            val ag = agentOfTab(t)
            t.web.evaluateJavascript(Sites.DISMISS_JS, null)
            val js = if (n == 12) AutoClick.fallbackJs(ag) else AutoClick.sendJs(ag)
            t.web.evaluateJavascript(js) { r ->
                if (r == null || !r.contains("clicked") && !r.contains("enter")) sendInput(t, n + 1, text, round, ep)
                else verifySent(t, text, round, ep)
            }
        }, if (n == 0) 2500L else 1500L)
    }

    /** পাঠানোর বোতাম চাপার ৪ সেকেন্ড পর ঘর এখনো ভরা থাকলে মানে যায়নি: পপআপ সরিয়ে আবার চেষ্টা (সর্বোচ্চ ২ বার বাড়তি)।
     *  শুধু চ্যাট-ধরনের এজেন্টে (Claude/Gemini/Grok) — মিডিয়া টুলে Run-এর পরও প্রম্পট ঘরে থেকে যায়, তাই সেখানে নয় */
    private fun verifySent(t: Tab, text: String, round: Int, ep: Int = autoEpoch) {
        val ag = agentOfTab(t)
        if (ag != "claude" && ag != "gemini" && ag != "grok") return
        handler.postDelayed({
            if (!tabs.contains(t) || ep != autoEpoch || !clickOn()) return@postDelayed
            t.web.evaluateJavascript(AutoClick.inputStateJs(ag)) { r ->
                if (r == null || !r.contains("full")) return@evaluateJavascript   // খালি = গেছে
                if (clickOn()) t.web.evaluateJavascript(Sites.DISMISS_JS, null)
                if (round >= 2) { giveUp(t, "পাঠানো নিশ্চিত হয়নি — লেখা চ্যাট বক্সে আছে, দেখে নিজে পাঠান"); return@evaluateJavascript }
                // অ্যাকাউন্টটাই লিমিটে থাকলে আর চেষ্টা নয়, পরেরটায় যাই
                t.web.evaluateJavascript(Sites.LIMIT_JS) { lr ->
                    val hit = Sites.unquote(lr)
                    if (hit.isNotBlank() && t.site != null) cascadeLimit(t, hit)
                    else sendInput(t, 0, text, round + 1, ep)
                }
            }
        }, 4000L)
    }


    // ---------- অটো-ক্লিক রিপোর্ট: নতুন সাইট বা ব্যর্থতায় স্ক্রিনশট + ঘর/বোতামের তালিকা রিজার্ভ ওয়ার্কস্পেসের চ্যাটে ----------
    private var reportBusy = false

    /** ওয়ার্কস্পেস-সাইটের জন্য কোনো নিয়ম (কোডে বা রিপোর ফাইলে) নেই হলে রিজার্ভকে জানায় */
    private fun checkNewSite(t: Tab) {
        val sid = t.site ?: return
        val s = Sites.all(this).firstOrNull { it.id == sid } ?: return
        if (Sites.isReserve(this, s) || AgentBus.agentOf(s) != null) return
        val host = AutoLogin.hostOf(t.web.url ?: t.url)
        if (host.isBlank() || host == "accounts.google.com" || host == "gds.google.com" || RemoteRules.agentForHost(host) != null) return
        reportToReserve(t, "new", "এই সাইটের জন্য অটো-ক্লিকের কোনো নিয়ম নেই (নতুন ওয়ার্কস্পেস)")
    }

    private fun shotB64(t: Tab): String = try {
        val w = t.web.width; val h = t.web.height
        if (w <= 0 || h <= 0) "" else {
            val sc = minOf(1f, 720f / w)
            val b = Bitmap.createBitmap(maxOf(1, (w * sc).toInt()), maxOf(1, (h * sc).toInt()), Bitmap.Config.RGB_565)
            val c = Canvas(b); c.drawColor(Color.WHITE); c.scale(sc, sc); t.web.draw(c)
            val bo = java.io.ByteArrayOutputStream()
            b.compress(Bitmap.CompressFormat.JPEG, 60, bo); b.recycle()
            android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP)
        }
    } catch (_: Exception) { "" }

    /** সব রিপোর্ট শুধু রিজার্ভের চ্যাটে (ব্যক্তিগত); GitHub-এ স্ক্রিনশট যায় না। একই সাইট ৩ ঘণ্টায় একবার, সব মিলিয়ে ৫ মিনিটে একবার */
    private fun reportToReserve(t: Tab, kind: String, reason: String) {
        try {
            if (!clickOn() || reportBusy) return
            val rs = Sites.reserve(this) ?: return
            if (t.site == null || t.site == rs.id) return
            val url = t.web.url ?: t.url
            val host = AutoLogin.hostOf(url)
            if (host.isBlank() || !url.startsWith("http")) return
            val p = Store.prefs(this); val now = System.currentTimeMillis()
            val gh = kind == "github"
            val key = if (gh) "rep_github_${t.site}" else "rep_${kind}_$host"
            // GitHub ব্যর্থতা অন্য রিপোর্টের ৫ মিনিটের বিরতিতে হারায় না
            if (now - p.getLong(key, 0L) < 3 * 3600 * 1000L || (!gh && now - p.getLong("rep_last", 0L) < 5 * 60 * 1000L)) return
            p.edit().putLong(key, now).putLong("rep_last", now).apply()
            reportBusy = true
            handler.postDelayed({ reportBusy = false }, 90000L)   // কোনো কারণে আটকে গেলেও ফ্ল্যাগ ছেড়ে দেয়
            // GitHub-এর পাতায় ইমেইল/কোড দেখা যেতে পারে, তাই সেখানকার স্ক্রিনশট যায় না
            val shot = if (host == "github.com") "" else shotB64(t)
            val ghInfo = if (gh || url.contains("integration-github")) gcSummary() else ""
            val wsName = Sites.all(this).firstOrNull { it.id == t.site }?.name ?: ""
            val ag = agentOfTab(t) ?: "generic"
            t.web.evaluateJavascript(AutoClick.REPORT_JS) { raw ->
                val dom = Sites.unquote(raw).take(6000)
                val msg = buildString {
                    append("🛠 Daily-Browser অটো-ক্লিক রিপোর্ট (").append(if (kind == "new") "নতুন সাইট" else if (gh) "GitHub কানেক্ট ব্যর্থ" else "ব্যর্থতা").append(")\n")
                    append("ওয়ার্কস্পেস: ").append(wsName).append("\nসাইট: ").append(url.substringBefore('?').substringBefore('#')).append("\nপ্রোফাইল: ").append(ag).append("\nনিয়ম-সংস্করণ: ").append(RemoteRules.version).append("\nকারণ: ").append(reason).append("\n\n")
                    if (ghInfo.isNotEmpty()) append(ghInfo).append("\n")
                    append("পাতার দৃশ্যমান ঘর ও বোতাম:\n").append(dom).append("\n\n")
                    if (gh) {
                        append("তোমার কাজ (তুমি Daily-Browser-এর রিজার্ভ এজেন্ট):\n")
                        append("১) রিপো alamgirabdullahgh/Daily-Browser-এর CLAUDE.md ও AGENT_NOTES.md পড়ো।\n")
                        append("২) উপরের কারণ ও ধাপ দেখে GitConnect.kt এবং MainActivity.kt-র অটো-কানেক্টে সমস্যা খোঁজো।\n")
                        append("৩) কোডের দোষ হলে ঠিক করো। ক্যাপচা, ২-ধাপ যাচাই বা ভুল পাসওয়ার্ড হলে পাশ কাটাবে না, মালিককে বাংলায় জানাও কী করতে হবে।")
                        append(Sites.tokenLine(Secret.get(this@MainActivity)))
                    } else {
                    append("তোমার কাজ (তুমি Daily-Browser-এর রিজার্ভ এজেন্ট):\n")
                    append("১) রিপো alamgirabdullahgh/Daily-Browser সেশনে যোগ করো; AGENT_NOTES.md-র 'রিজার্ভ এজেন্ট' অংশ পড়ো।\n")
                    append("২) সংযুক্ত স্ক্রিনশট (না থাকলে শুধু উপরের তালিকা) দেখে বের করো কোন ঘরে লেখা বসবে ও কোন বোতাম চাপলে যাবে।\n")
                    append("৩) শুধু autoclick-rules.json ঠিক করো (profiles / hosts), version ১ বাড়াও। অন্য কোনো ফাইল ছোঁবে না।\n")
                    append("৪) main-এ commit ও push করো, তারপর বাংলায় সংক্ষেপে জানাও কী বদলালে ও কেন। পাসওয়ার্ড/টোকেন কোথাও লিখবে না।")
                    append(Sites.secretsBlock(this@MainActivity))
                    }
                }
                deliverReport(rs, msg, shot)
            }
        } catch (_: Exception) { reportBusy = false }
    }

    private fun attachShotJs(b64: String) = """(function(b){try{var s=atob(b),u=new Uint8Array(s.length);for(var i=0;i<s.length;i++)u[i]=s.charCodeAt(i);
var f=new File([u],'screenshot.jpg',{type:'image/jpeg'});var dt=new DataTransfer();dt.items.add(f);
var el=document.querySelector('div.ProseMirror[contenteditable="true"]')||document.querySelector('[contenteditable="true"]')||document.querySelector('textarea');
if(!el)return 'no';el.focus();el.dispatchEvent(new ClipboardEvent('paste',{clipboardData:dt,bubbles:true,cancelable:true}));return 'ok'}catch(e){return 'err'}})(${org.json.JSONObject.quote(b64)})"""

    /** রিজার্ভের নতুন চ্যাটে লেখা বসায়, স্ক্রিনশট জোড়ে, তারপর পাঠায় */
    private fun deliverReport(rs: Site, msg: String, shot: String) {
        val tab = openSite(rs.id, true, rs.url)
        if (tab == null) { reportBusy = false; return }
        Toast.makeText(this, "অটো-ক্লিক রিপোর্ট Reserve-এ পাঠানো হচ্ছে…", Toast.LENGTH_LONG).show()
        fillInput(tab, msg, 0, false, onFilled = {
            if (shot.isNotEmpty() && tabs.contains(tab)) tab.web.evaluateJavascript(attachShotJs(shot), null)
            handler.postDelayed({
                if (tabs.contains(tab) && clickOn()) sendInput(tab, 0, msg, 0)
                reportBusy = false
            }, if (shot.isNotEmpty()) 6000L else 500L)
        })
    }

    /** নতুন অ্যাকাউন্টেই লিমিট পাওয়া গেলে (বা পাঠানো আটকে গেলে) আবার পরের অ্যাকাউন্টে নেয়; ওয়াচার আগেই ধরে থাকলে দ্বিতীয়বার নয় */
    private fun cascadeLimit(t: Tab, hit: String) {
        val now = System.currentTimeMillis()
        if (limitDialogOpen || now - t.limitAt < 15000L) return
        t.limitAt = now
        onLimit(t, hit)
    }

    /** শেষ ভরসা: কারণ লিমিট হলে পরের অ্যাকাউন্টে, নইলে ব্যবহারকারীকে জানায় (চুপচাপ থেমে যায় না) */
    private fun giveUp(t: Tab, msg: String) {
        if (!tabs.contains(t)) return
        t.web.evaluateJavascript(Sites.LIMIT_JS) { lr ->
            val hit = Sites.unquote(lr)
            if (hit.isNotBlank() && t.site != null) cascadeLimit(t, hit)
            else { Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); reportToReserve(t, "failure", msg) }
        }
    }

    /** লিমিট/আপগ্রেড পপআপ প্রতি ২ সেকেন্ডে দেখে সরায় (পপআপ ঘর ঢেকে রাখলে সুইচ/পাঠানো আটকে যেত)।
     *  সরানো পপআপের লেখা লিমিটের কথা বললে সাথে সাথে পরের অ্যাকাউন্টে সুইচ */
    private val popWatcher = object : Runnable {
        override fun run() {
            try {
                val t = cur
                if (t != null && t.site != null && overlay == null && t.url.startsWith("http") && clickOn() && gcTab == null) {
                    t.web.evaluateJavascript(Sites.DISMISS_JS) { raw ->
                        val r = Sites.unquote(raw)
                        if (r.startsWith("closed")) {
                            val txt = r.substringAfter('|', "")
                            val limited = Regex("keep chatting|hit your|free messages|usage limit|message limit|limit (reached|resets)", RegexOption.IGNORE_CASE).containsMatchIn(txt)
                            val now = System.currentTimeMillis()
                            if (limited && t === cur && !limitDialogOpen && now - t.limitAt > 600000L) {
                                t.limitAt = now; t.limitHits = 0
                                onLimit(t, txt.ifBlank { "Keep chatting" })
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                handler.postDelayed(this, 2000L)
            }
        }
    }

    // ---------- GitHub লগইন: প্রতিটি ওয়ার্কস্পেসে আলাদা। নিজে থেকে কখনো কপি হয় না (আগে হতো, তাই লগআউটের পর পুরনো অ্যাকাউন্ট ফিরে আসত) ----------
    private fun ghProfile(id: String, create: Boolean = false) = try {
        if (create) ProfileStore.getInstance().getOrCreateProfile(Sites.profile(id)) else ProfileStore.getInstance().getProfile(Sites.profile(id))
    } catch (_: Exception) { null }

    /** id = ওয়ার্কস্পেস; null = সাধারণ (ওয়ার্কস্পেস নয় এমন) ট্যাবের প্রোফাইল */
    private fun ghManager(id: String?, create: Boolean = false): CookieManager? = try {
        if (id == null) CookieManager.getInstance() else ghProfile(id, create)?.cookieManager
    } catch (_: Exception) { null }

    /** এখানে GitHub-এ লগইন থাকলে তার কুকি-স্ট্রিং, নইলে null */
    private fun ghCookies(id: String?): String? = try {
        ghManager(id)?.getCookie("https://github.com")?.takeIf { it.contains("logged_in=yes") }
    } catch (_: Exception) { null }

    /** GitHub-এর সব কুকি মুছে ফেলে (লগআউট)। Claude ইত্যাদি অন্য সাইটের লগইন অক্ষত থাকে */
    private fun ghClear(id: String?) {
        try {
            val cm = ghManager(id) ?: return
            val raw = cm.getCookie("https://github.com") ?: return
            val names = raw.split(";").map { it.trim().substringBefore("=") }.filter { it.isNotEmpty() }
            for (n in names) for (attr in listOf("", "; Domain=github.com", "; Domain=.github.com"))
                cm.setCookie("https://github.com", "$n=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/; Secure$attr")
            cm.flush()
        } catch (_: Exception) {}
    }

    private fun ghClearAll() {
        ghClear(null); Sites.all(this).forEach { ghClear(it.id) }
    }

    /** আগে গন্তব্যের পুরনো GitHub কুকি মুছে, তারপর নতুনগুলো বসায় (দুই অ্যাকাউন্টের কুকি মিশে যাওয়া এড়াতে) */
    private fun ghCopy(raw: String, toId: String) {
        try {
            val cm = ghManager(toId, true) ?: return
            ghClear(toId)
            raw.split(";").map { it.trim() }.filter { it.contains("=") }
                .forEach { cm.setCookie("https://github.com", "$it; Path=/; Secure; HttpOnly; Max-Age=1209600") }
            cm.flush()
        } catch (_: Exception) {}
    }

    /** হাতে বেছে: বর্তমান জায়গার GitHub লগইন অন্য কোন কোন ওয়ার্কস্পেসে কপি হবে */
    private fun ghShareDialog(srcId: String?) {
        val raw = ghCookies(srcId)
        if (raw == null) { Toast.makeText(this, "এখানে GitHub-এ লগইন নেই — আগে লগইন করুন", Toast.LENGTH_LONG).show(); return }
        val targets = Sites.all(this).filter { it.id != srcId }
        if (targets.isEmpty()) { Toast.makeText(this, "কপি করার মতো অন্য ওয়ার্কস্পেস নেই", Toast.LENGTH_SHORT).show(); return }
        val checked = BooleanArray(targets.size)
        AlertDialog.Builder(this).setTitle("এই GitHub লগইন কোথায় কপি করবেন?")
            .setMultiChoiceItems(targets.map { it.name }.toTypedArray(), checked) { _, i, b -> checked[i] = b }
            .setPositiveButton("কপি করুন") { _, _ ->
                var n = 0
                targets.forEachIndexed { i, s -> if (checked[i]) { ghCopy(raw, s.id); n++ } }
                Toast.makeText(this, "$n টি ওয়ার্কস্পেসে কপি হয়েছে — সেখানে পেজ রিলোড করুন", Toast.LENGTH_LONG).show()
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun ghClearAllAsk() {
        AlertDialog.Builder(this).setTitle("সব জায়গার GitHub লগইন মুছবেন?")
            .setMessage("সব ওয়ার্কস্পেস ও সাধারণ ট্যাব থেকে GitHub-এর লগআউট হবে। Claude-সহ অন্য সাইটের লগইন থাকবে। এরপর প্রতিটি জায়গায় নিজের ইচ্ছামতো অ্যাকাউন্টে লগইন করতে পারবেন।")
            .setPositiveButton("মুছুন") { _, _ ->
                ghClearAll()
                tabs.forEach { if (it.web.url?.contains("github.com") == true) it.web.reload() }
                Toast.makeText(this, "সব জায়গার GitHub লগইন মোছা হয়েছে", Toast.LENGTH_LONG).show()
            }.setNegativeButton("না", null).show()
    }

    private fun refreshHomes() { tabs.filter { it.isHome }.forEach { loadHome(it) }; pushAgents() }

    // ---------- ট্যাব তালিকা ----------
    private fun hideSwitcher() {
        picked = null
        openGroup = null
        inactiveOpen = false
        if (::swSearch.isInitialized && swSearch.text.isNotEmpty()) swSearch.setText("")
        overlay?.let { content.removeView(it) }; overlay = null
        if (::topBar.isInitialized) { topBar.visibility = View.VISIBLE; swBar.visibility = View.GONE }
        refreshUpdBtn()
    }

    private fun switcherMenu(anchor: View) {
        val es = listOf<ChromeUi.E>(
            ChromeUi.E.Row(27, Cs.newIncognito, ChromeUi.INCOGNITO),
            ChromeUi.E.Row(904, "Select tabs", ChromeUi.ADD_BOX), ChromeUi.E.Row(902, Cs.closeAllTabs, ChromeUi.CLOSE), ChromeUi.E.Row(6, Cs.settings, ChromeUi.SETTINGS))
        ChromeUi.showMenu(this, anchor, emptyList(), es) { id ->
            when (id) {
                1 -> { newTab(null); openHome() }
                27 -> newIncognito()
                904 -> { picked = mutableSetOf(); showSwitcher() }
                902 -> tabs.toList().forEach { closeTab(it) }
                903 -> deleteBrowsingData()
                6 -> showSettingsPage()
            }
        }
    }

    /** ট্যাব কার্ডে লং-প্রেস করে টেনে জায়গা বদল: ছাড়লে যে কার্ডের ওপর ছাড়া হয় তার জায়গায় বসে; সবার নিচে ফাঁকা জায়গায় ছাড়লে শেষে যায় */
    private fun attachTabDrag(card: View, row: View, t: Tab, sv: ScrollView, all: List<Pair<View, Tab>>) {
        var dragging = false; var sx = 0f; var sy = 0f; var s0 = 0
        var hover: View? = null
        val slop = android.view.ViewConfiguration.get(this).scaledTouchSlop
        val lp = Runnable {
            dragging = true; s0 = sv.scrollY
            card.parent.requestDisallowInterceptTouchEvent(true); sv.requestDisallowInterceptTouchEvent(true)
            card.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            row.translationZ = dp(16).toFloat(); card.alpha = 0.85f; card.scaleX = 1.04f; card.scaleY = 1.04f
        }
        fun hit(x: Float, y: Float): Pair<View, Tab>? = all.firstOrNull { (v, _) ->
            if (v === card) return@firstOrNull false
            val l = IntArray(2); v.getLocationOnScreen(l)
            x >= l[0] && x <= l[0] + v.width && y >= l[1] && y <= l[1] + v.height }
        card.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; handler.postDelayed(lp, android.view.ViewConfiguration.getLongPressTimeout().toLong()); false }
                android.view.MotionEvent.ACTION_MOVE -> {
                    if (!dragging) {
                        if (Math.hypot((e.rawX - sx).toDouble(), (e.rawY - sy).toDouble()) > slop) handler.removeCallbacks(lp)
                        false
                    } else {
                        val loc = IntArray(2); sv.getLocationOnScreen(loc)
                        if (e.rawY < loc[1] + dp(90)) sv.scrollBy(0, -dp(12)) else if (e.rawY > loc[1] + sv.height - dp(90)) sv.scrollBy(0, dp(12))
                        v.translationX = e.rawX - sx; v.translationY = e.rawY - sy + (sv.scrollY - s0)
                        val h = hit(e.rawX, e.rawY)?.first
                        if (h !== hover) { hover?.alpha = 1f; hover = h; hover?.alpha = 0.55f }
                        true
                    }
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(lp)
                    if (!dragging) false else {
                        dragging = false
                        val target = if (e.actionMasked == android.view.MotionEvent.ACTION_UP) hit(e.rawX, e.rawY)?.second else null
                        val last = all.lastOrNull()?.first
                        val ll = IntArray(2); last?.getLocationOnScreen(ll)
                        val toEnd = e.actionMasked == android.view.MotionEvent.ACTION_UP && target == null && last != null && e.rawY > ll[1] && e.rawY < ll[1] + last.height + dp(20)
                        val tv = hit(e.rawX, e.rawY)?.first
                        val onCenter = target != null && tv != null && IntArray(2).also { tv.getLocationOnScreen(it) }.let { l ->
                            e.rawX > l[0] + tv.width * 0.25f && e.rawX < l[0] + tv.width * 0.75f && e.rawY > l[1] + tv.height * 0.25f && e.rawY < l[1] + tv.height * 0.75f }
                        val whole = if (openGroup == null) t.group else null   // গুটানো গ্রুপ-কার্ড টানলে সবগুলো যায়
                        val moving = if (whole != null) tabs.filter { it.group == whole } else listOf(t)
                        if (target != null && target !in moving) {
                            val tg = target.group
                            if (onCenter && openGroup == null) {
                                val g = tg ?: whole ?: generateSequence(1) { it + 1 }.map { "Group $it" }.first { n -> tabs.none { it.group == n } }
                                target.group = g; moving.forEach { it.group = g }
                                regroup()
                            } else {
                                val forward = tabs.indexOf(t) < tabs.indexOf(target)
                                tabs.removeAll(moving)
                                val block = if (openGroup == null && tg != null) tabs.filter { it.group == tg } else listOf(target)
                                val at = if (forward) tabs.indexOf(block.last()) + 1 else tabs.indexOf(block.first())
                                tabs.addAll(at.coerceIn(0, tabs.size), moving)
                            }
                        } else if (toEnd && openGroup == null) { tabs.removeAll(moving); tabs.addAll(moving) }
                        save()
                        showSwitcher()
                        true
                    }
                }
                else -> false
            }
        }
    }

    private fun showSwitcher() {
        handler.post { refreshUpdBtn() }   // তালিকা সাজানো শেষ হলে বোতাম লুকাই
        val keep = (overlay as? ScrollView)?.scrollY ?: 0
        lastOverlay = System.currentTimeMillis()
        overlay?.let { content.removeView(it) }
        topBar.visibility = View.GONE; swBar.visibility = View.VISIBLE
        val sv = ScrollView(this).apply { setBackgroundColor(ChromeUi.SURFACE); isClickable = true; clipChildren = false; clipToPadding = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(24)); clipChildren = false }
        val dragCards = mutableListOf<Pair<View, Tab>>()
        sv.addView(col)
        picked?.let { col.addView(selectionBar(it)) }
        fun head(t: String) = TextView(this).apply {
            text = t; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(ChromeUi.ON_VAR); setPadding(dp(2), dp(10), 0, dp(8))
        }
        fun round(v: View, r: Int) { v.clipToOutline = true; v.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(vw: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, vw.width, vw.height, dp(r).toFloat()) } } }
        if (keep == 0 && overlay == null) cur?.let { snap(it) }
        val shown = if (switchQuery.isBlank()) tabs.toList() else tabs.filter { it.title.contains(switchQuery, true) || it.url.contains(switchQuery, true) || it.group?.contains(switchQuery, true) == true }
        if (openGroup != null && tabs.none { it.group == openGroup }) openGroup = null
        val flat = picked != null || switchQuery.isNotBlank()
        val og = if (flat) null else openGroup
        og?.let { col.addView(groupHeader(it)) }
        val old = if (!flat && og == null) inactiveTabs() else emptyList()
        if (old.isEmpty()) inactiveOpen = false
        if (inactiveOpen) {
            col.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(head("←  Inactive tabs").apply { setOnClickListener { inactiveOpen = false; showSwitcher() } }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(head("Close all").apply { setTextColor(ChromeUi.PRIMARY); setOnClickListener { inactiveOpen = false; old.forEach { closeTab(it) } } })
            })
        } else if (old.isNotEmpty()) {
            col.addView(TextView(this).apply {
                text = "${old.size} inactive ${if (old.size == 1) "tab" else "tabs"}  ›"; textSize = 16f; setTextColor(ChromeUi.ON_SURFACE)
                background = bg(ChromeUi.TAB_CARD, 16); setPadding(dp(16), dp(16), dp(16), dp(16))
                setOnClickListener { inactiveOpen = true; showSwitcher() }
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })
        }
        val cells = if (flat) shown else if (og != null) shown.filter { it.group == og }
            else if (inactiveOpen) shown.filter { it in old } else shown.filter { it !in old }.distinctBy { it.group ?: it.aid }
        for (r in cells.chunked(2)) {
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) }; clipChildren = false }
            for (k in 0..1) {
                val t = r.getOrNull(k)
                if (t == null) { line.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)); continue }
                val tg = t.group
                if (!flat && og == null && tg != null) {
                    val gc = groupCard(tg, tabs.filter { it.group == tg })
                    dragCards.add(gc to t); attachTabDrag(gc, line, t, sv, dragCards)
                    line.addView(gc, LinearLayout.LayoutParams(0, -2, 1f).apply { if (k == 0) rightMargin = dp(8) else leftMargin = dp(8) })
                    continue
                }
                val pick = picked
                val sel = if (pick != null) t in pick else t === cur
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = bg(if (sel) ChromeUi.PRIMARY else ChromeUi.TAB_CARD, 22)
                    setPadding(dp(4), 0, dp(4), dp(4)); setOnClickListener { if (pick == null) select(t) else { if (!pick.remove(t)) pick.add(t); showSwitcher() } }
                }
                val fg = if (sel) Color.WHITE else ChromeUi.ON_SURFACE
                val hd = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), 0, 0, 0) }
                val logo = if (t.isHome || t.incognito) null else Fav.host(t.url)?.let { Fav.get(this, it) }
                if (logo != null) hd.addView(ImageView(this).apply { setImageBitmap(logo) }, LinearLayout.LayoutParams(dp(20), dp(20)))
                else hd.addView(TextView(this).apply {
                    text = ((if (t.isHome) Cs.newTab else t.title).firstOrNull { it.isLetterOrDigit() } ?: '•').toString(); textSize = 11f; gravity = Gravity.CENTER
                    typeface = Typeface.DEFAULT_BOLD; setTextColor(if (sel) ChromeUi.PRIMARY else ChromeUi.SURFACE)
                    background = bg(if (sel) Color.WHITE else ChromeUi.ON_VAR, 10)
                }, LinearLayout.LayoutParams(dp(20), dp(20)))
                hd.addView(TextView(this).apply { text = if (t.isHome) Cs.newTab else t.title; textSize = 16f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setTextColor(fg); setPadding(dp(8), 0, dp(4), 0) }, LinearLayout.LayoutParams(0, -2, 1f))
                hd.addView(FrameLayout(this).apply {
                    addView(ChromeUi.PathIcon(this@MainActivity, ChromeUi.CLOSE, fg, 20), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
                    setOnClickListener { closeTab(t) }
                    if (pick != null) visibility = View.INVISIBLE   // বাছাই-মোডে ✕ নেই
                }, LinearLayout.LayoutParams(dp(40), dp(40)))
                card.addView(hd, LinearLayout.LayoutParams(-1, dp(40)))
                t.group?.let { g -> card.addView(TextView(this).apply { text = "● $g"; textSize = 12f; maxLines = 1; typeface = Typeface.DEFAULT_BOLD; setTextColor(if (sel) Color.WHITE else groupColor(g)); setPadding(dp(8), 0, dp(8), dp(4)) }) }
                val st = t.jobKey?.let { jk -> Jobs.find(jk)?.let { j -> if (j.status == "running") "চলছে…" else if (j.status == "ok") "সম্পন্ন ✓" else if (j.status == "stopped") "বন্ধ ■" else "ব্যর্থ ✗" } }
                val th = thumbOf(t)
                if (th != null && st == null) {
                    card.addView(ImageView(this).apply { setImageBitmap(th); scaleType = ImageView.ScaleType.CENTER_CROP; round(this, 12) }, LinearLayout.LayoutParams(-1, dp(200)))
                } else {
                    card.addView(TextView(this).apply { text = st ?: (if (t.isHome) Cs.newTab else t.url); textSize = 13f; gravity = Gravity.CENTER
                        setTextColor(ChromeUi.ON_VAR); background = bg(ChromeUi.SURFACE, 12) }, LinearLayout.LayoutParams(-1, dp(200)))
                }
                if (pick == null) { dragCards.add(card to t); attachTabDrag(card, line, t, sv, dragCards) }
                line.addView(card, LinearLayout.LayoutParams(0, -2, 1f).apply { if (k == 0) rightMargin = dp(8) else leftMargin = dp(8) })
            }
            col.addView(line)
        }
        if (Jobs.list.isNotEmpty()) col.addView(head("Termux-এ ব্যাকগ্রাউন্ডে কাজ (${Jobs.running()} চলছে)"))
        if (Jobs.list.any { it.status != "running" }) col.addView(TextView(this).apply {
            text = "শেষ হওয়া কাজ মুছুন"; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; setTextColor(ChromeUi.PRIMARY)
            setPadding(dp(2), dp(8), dp(16), dp(12)); setOnClickListener { clearFinishedJobs() }
        })
        Jobs.list.asReversed().forEach { j ->
            val c = when (j.status) { "running" -> "#F59E0B"; "ok" -> "#16A34A"; "stopped" -> "#6B7280"; else -> "#DC2626" }
            val st = when (j.status) { "running" -> "চলছে…"; "ok" -> "সম্পন্ন"; "stopped" -> "বন্ধ করা হয়েছে"; else -> "ব্যর্থ" }
            val item = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = bg(ChromeUi.CONTAINER, 16); setPadding(dp(16), dp(12), dp(16), dp(12)); setOnClickListener { openJobTab(j) } }
            item.addView(View(this).apply { background = bg(Color.parseColor(c), 5) }, LinearLayout.LayoutParams(dp(10), dp(10)).apply { rightMargin = dp(12) })
            item.addView(TextView(this).apply { text = "${j.title} — $st · ${j.elapsed()} সেকেন্ড"; textSize = 14f; setTextColor(ChromeUi.ON_SURFACE) }, LinearLayout.LayoutParams(0, -2, 1f))
            col.addView(item, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
        overlay = sv
        content.addView(sv, FrameLayout.LayoutParams(-1, -1))
        sv.post { sv.scrollTo(0, keep) }
    }

    // ---------- এজেন্ট হাব (Claude/Gemini/Grok-এর কাজের তালিকা) ----------
    private val agentLoader by lazy {
        androidx.webkit.WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", androidx.webkit.WebViewAssetLoader.AssetsPathHandler(this)).build()
    }
    private val AGENT = "https://appassets.androidplatform.net/assets/agent-hub.html"

    /** হাবের চ্যাট-বক্সের এজেন্ট বাছাইয়ের তালিকা: হোমপেজের ওয়ার্কস্পেস থেকে (Claude → Gemini → Grok), জানা থাকলে সংস্করণ সহ */
    private fun pushAgents() {
        val hub = tabs.filter { it.url.startsWith(AGENT) }
        if (hub.isEmpty()) return
        val arr = org.json.JSONArray()
        // শুধু যে এজেন্টের API key যুক্ত আছে সে-ই তালিকায় (key দেখে চেনা হয়)
        if (AiRouter.hasKey(this)) arr.put(org.json.JSONObject().put("id", "gemini").put("label", "Gemini").put("cat", "api").put("catLabel", "").put("ver", AiRouter.lastModel(this)))
        hub.forEach { it.web.evaluateJavascript("if(window.setAgents)setAgents($arr)", null) }
    }

    /** খোলা ওয়ার্কস্পেস-ট্যাব থেকে প্রতিটি এজেন্টের বর্তমান মডেল/সংস্করণ পড়ার চেষ্টা (পাতা বদলালে না-ও মিলতে পারে; তখন আগের জানা মান থাকে) */
    private fun detectAgentVersions() {
        val sites = Sites.all(this)
        for (ag in AgentBus.agentsIn(sites)) {
            val tb = tabs.firstOrNull { x -> x.site != null && x.sleepUrl.isEmpty() && sites.firstOrNull { it.id == x.site }?.let { AgentBus.agentOf(it) } == ag } ?: continue
            tb.web.evaluateJavascript(AgentBus.verJs(ag)) { raw ->
                val v = Sites.unquote(raw).trim()
                if (v.isNotEmpty() && v != (Store.prefs(this).getString("agver_$ag", "") ?: "")) {
                    Store.prefs(this).edit().putString("agver_$ag", v).apply(); pushAgents()
                }
            }
        }
    }

    /** হাবের "＋ এজেন্ট যোগ": নতুন ওয়ার্কস্পেস (Claude/Gemini/Grok ইত্যাদি) একসাথে বানানোর ডায়ালগ */
    private fun addAgentFlow() { AutoLogin.bulkDialog(this) { st -> openSite(st.id); refreshHomes() } }

    private fun openAgentHub() {
        tabs.firstOrNull { it.url.startsWith(AGENT) }?.let { select(it); pushAgents(); detectAgentVersions(); return }
        val t = newTab(AGENT)
        t.title = "এজেন্ট"
        select(t)
    }

    // ───────── AI Studio ওয়ার্কস্পেস থেকে API key তুলে API এজেন্ট বানানো ─────────
    // ওয়ার্কস্পেসে Gmail লগইন আগে থেকেই হয়; সেই লগইনে aistudio.google.com/apikey খুলে পাতায় থাকা (বা "Create API key" চেপে আসা) key ধরে,
    // চালু কিনা যাচাই করে, লগইন-ইমেইলের নামে API এজেন্ট ওয়ার্কস্পেস বানায়। একই ওয়ার্কস্পেস আবার চালালে ওই এজেন্টের key নতুন করে।
    private fun isStudio(s: Site): Boolean = AutoLogin.hostOf(s.url) == "aistudio.google.com"
    private val grabQ = mutableListOf<String>()
    private var grabBusy = false
    private val grabBad = HashSet<String>()
    private val GRAB_FIND_JS = "(function(){try{var a=[];function add(x){if(x&&a.indexOf(x)<0)a.push(x)}" +
        "var re=/AIza[0-9A-Za-z_\\-]{35}/g;var t=(document.body&&document.body.innerText)||'';(t.match(re)||[]).forEach(add);" +
        "[].slice.call(document.querySelectorAll('input,textarea')).forEach(function(e){((e.value||'').match(re)||[]).forEach(add)});" +
        "(document.documentElement.outerHTML.match(re)||[]).forEach(add);return a.join(',')}catch(e){return ''}})()"
    private val GRAB_CLICK_JS = "(function(){try{var want=['create api key in new project','create api key','create key'];" +
        "var els=[].slice.call(document.querySelectorAll('button,[role=button],a'));" +
        "for(var w=0;w<want.length;w++){for(var i=0;i<els.length;i++){var t=((els[i].innerText||els[i].getAttribute('aria-label')||'')+'').trim().toLowerCase();" +
        "if(t.indexOf(want[w])>=0&&!els[i].disabled){els[i].click();return t}}}return ''}catch(e){return ''}})()"

    private val GRAB_STEP_JS = """(function(){try{
var h=location.hostname,p=location.pathname;
if(!/(^|\.)google\.com$/.test(h))return 'other';
function vis(e){var r=e.getBoundingClientRect();if(r.width<=0||r.height<=0)return false;var s=getComputedStyle(e);return s.visibility!=='hidden'&&s.display!=='none'}
function tx(e){return ((e.innerText||e.textContent||'')+'').replace(/\s+/g,' ').trim()||((e.getAttribute('aria-label')||'')+'').trim()}
function R(a,e){try{var o={a:a,b:((document.body&&document.body.innerText)||'').replace(/\s+/g,' ').slice(0,90)};if(e){var r=e.getBoundingClientRect(),v=window.visualViewport||{};o.x=r.left+r.width/2;o.y=r.top+r.height/2;o.vx=v.offsetLeft||0;o.vy=v.offsetTop||0}return JSON.stringify(o)}catch(x){return a}}
function clk(b){try{var o={bubbles:true,cancelable:true,view:window};b.dispatchEvent(new MouseEvent('mousedown',o));b.dispatchEvent(new MouseEvent('mouseup',o))}catch(e){}try{b.click()}catch(e){}}
function find(res,sel){var l=document.querySelectorAll(sel||'button,[role=button],a,[role=option],[role=menuitem],[tabindex],div,span');for(var k=0;k<res.length;k++){for(var i=0;i<l.length;i++){var e=l[i];if(e.disabled||!vis(e))continue;var t=tx(e);if(t.length<60&&res[k].test(t))return e}}return null}
var W=window.__gk=window.__gk||{l:0,cr:0};
var sk=find([/^skip${'$'}/i,/^not now${'$'}/i,/^no thanks${'$'}/i,/^maybe later${'$'}/i]);
if(sk){clk(sk);return R('skip',sk)}
if(h==='accounts.google.com')return 'acc';
if(h!=='aistudio.google.com')return 'wait';
if(/I acknowledge that I am at least 18/i.test((document.body&&document.body.innerText)||'')){
var cbs=[].slice.call(document.querySelectorAll('input[type=checkbox],[role=checkbox]'));
var f0=cbs[0];
if(f0){var on=f0.checked===true||f0.getAttribute('aria-checked')==='true';
if(!on&&(W.t||0)<4){W.t=(W.t||0)+1;clk(f0.closest('label,mat-checkbox')||f0);return R('tick',f0.closest('label,mat-checkbox')||f0)}}
else if(!W.t2){var ls=document.querySelectorAll('label,span,div,p');for(var q=0;q<ls.length;q++){var x=ls[q];if(vis(x)&&/^\*?\s*I acknowledge that I am at least 18/i.test(tx(x))&&tx(x).length<250){W.t2=1;clk(x);return R('tick2',x)}}}
var ct=find([/^continue/i]);
if(ct){clk(ct);return R('continue',ct)}
return 'terms-wait'}
var ok=find([/^(got it|accept|i agree|agree|agree and continue)${'$'}/i]);
if(ok){clk(ok);return R('ok',ok)}
if(p.indexOf('/welcome')===0){var gs=find([/get started/i]);if(gs){clk(gs);return R('start',gs)}return 'welcome-wait'}
var bd0=((document.body&&document.body.innerText)||'');
var onKey=/api-?keys?/i.test(p)||(/Create API key/i.test(bd0)&&/API Keys/.test(bd0));
if(!onKey){
var n=0;try{n=parseInt(sessionStorage.getItem('gk_nav')||'0')||0}catch(e){}
if(n<3){try{sessionStorage.setItem('gk_nav',''+(n+1))}catch(e){}location.href='https://aistudio.google.com/apikey';return 'nav'}
var key=find([/api key/i],'button,[role=button],a');
if(key){clk(key);return R('keyicon',key)}
var bs=[].slice.call(document.querySelectorAll('button,[role=button]')).filter(vis).sort(function(a,b){var x=a.getBoundingClientRect(),y=b.getBoundingClientRect();return (x.top+x.left)-(y.top+y.left)});
if(bs[0]){clk(bs[0]);return R('menu',bs[0])}
return 'nomenu'}
var dlg=document.querySelector('[role=dialog],mat-dialog-container,.mat-mdc-dialog-container');
if(dlg){var op=find([/./],'[role=option]');if(op){clk(op);return R('opt',op)}
var cb=dlg.querySelector('[role=combobox],mat-select');if(cb&&/select|choose/i.test(tx(cb))&&!W.cb){W.cb=1;clk(cb);return R('combo',cb)}}
var cr=find([/^create key${'$'}/i,/create api key in new project/i]);
if(cr&&W.cr<10){W.cr++;clk(cr);return R('create-confirm',cr)}
var cp=find([/copy/i],'button,[role=button]');if(cp&&(W.cp||0)<3){W.cp=(W.cp||0)+1;clk(cp);return R('copy',cp)}
var link=find([/^\.\.\.[A-Za-z0-9_-]{3,6}${'$'}/]);
if(link&&W.l<3){W.l++;clk(link);return R('open-key',link)}
var c2=find([/^create api key${'$'}/i,/create api key/i]);
if(c2&&W.cr<10){W.cr++;clk(c2);return R('create',c2)}
return R('idle',null)}catch(e){return 'err'}})()"""

    fun grabKeys(ids: List<String>) {
        ids.forEach { if (!grabQ.contains(it)) grabQ.add(it) }
        Toast.makeText(this, "AI Studio থেকে API key নেওয়া শুরু — ওয়ার্কস্পেসের ট্যাব খুলবে (লগইন না থাকলে অটো-লগইন চলবে)", Toast.LENGTH_LONG).show()
        if (!grabBusy) grabNext()
    }

    private fun grabNext() {
        if (grabQ.isEmpty()) { grabBusy = false; return }
        grabBusy = true
        val id = grabQ.removeAt(0)
        val site = Sites.all(this).firstOrNull { it.id == id }
        if (site == null || !isStudio(site)) { grabNext(); return }
        val t = openSite(id, true, "https://aistudio.google.com/apikey")
        if (t == null) { grabNext(); return }
        grabPoll(site, t, 0)
    }

    private val grabLast = HashMap<String, String>()
    private val grabRep = HashMap<String, Int>()

    private fun grabPoll(site: Site, t: Tab, n: Int) {
        if (n > 90) {
            Toast.makeText(this, "“${site.name}”: key পাওয়া গেল না — লগইন/পাতা দেখে আবার চেষ্টা করুন", Toast.LENGTH_LONG).show()
            grabNext(); return
        }
        handler.postDelayed({
            try {
                t.web.evaluateJavascript(GRAB_FIND_JS) { raw ->
                    val found = Sites.unquote(raw ?: "").split(",").map { it.trim() }.filter { ApiAgent.isKey(it) && it !in grabBad }
                    if (found.isNotEmpty()) {
                        grabTry(site, found)
                    } else {
                        t.web.evaluateJavascript(GRAB_STEP_JS) { r2 ->
                            try { grabAct(site, t, Sites.unquote(r2 ?: "")) } catch (_: Exception) {}
                            grabPoll(site, t, n + 1)
                        }
                    }
                }
            } catch (_: Exception) { grabNext() }
        }, 3000L)
    }

    /** ধাপের ফল দেখায়; একই ধাপ ২য় বার এলে (জেএস-ক্লিকে কাজ হয়নি) আসল স্পর্শ পাঠায়; কপি-আইকনে চেপে ক্লিপবোর্ড থেকে key পড়ে */
    private fun grabAct(site: Site, t: Tab, r: String) {
        var a = r; var o: JSONObject? = null
        if (r.startsWith("{")) { try { o = JSONObject(r); a = o.optString("a") } catch (_: Exception) {} }
        val k = site.id
        val rep = if (grabLast[k] == a) (grabRep[k] ?: 0) + 1 else 0
        grabLast[k] = a; grabRep[k] = rep
        if (a.isEmpty()) return
        if (rep == 0 || (a == "idle" && rep % 5 == 4)) {
            val b = if (a == "idle") " — পাতা: " + (o?.optString("b") ?: "") else ""
            Toast.makeText(this, "“${site.name}”: ধাপ $a$b", Toast.LENGTH_SHORT).show()
        }
        val tapActs = setOf("open-key", "create", "create-confirm", "opt", "combo", "copy", "continue", "tick", "tick2", "start", "skip", "ok", "keyicon", "menu")
        if (o == null || a !in tapActs || !o.has("x")) return
        if (!(rep >= 1 || a == "copy")) return
        val web = t.web
        @Suppress("DEPRECATION") val sc = web.scale
        val px = ((o.optDouble("x") - o.optDouble("vx", 0.0)) * sc).toFloat()
        val py = ((o.optDouble("y") - o.optDouble("vy", 0.0)) * sc).toFloat()
        val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        if (a == "copy") try { cm.setPrimaryClip(android.content.ClipData.newPlainText("", "")) } catch (_: Exception) {}
        val t0 = android.os.SystemClock.uptimeMillis()
        val d = android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, px, py, 0)
        web.dispatchTouchEvent(d)
        handler.postDelayed({
            val u = android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_UP, px, py, 0)
            web.dispatchTouchEvent(u); d.recycle(); u.recycle()
        }, 70L)
        if (a == "copy") handler.postDelayed({
            try {
                val txt = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString() ?: ""
                val keys = Regex("AIza[0-9A-Za-z_\\-]{35}").findAll(txt).map { it.value }.filter { it !in grabBad }.toList()
                if (keys.isNotEmpty()) grabTry(site, keys)
            } catch (_: Exception) {}
        }, 900L)
    }

    /** পাওয়া প্রার্থী key-গুলো একে একে যাচাই (পাতায় Google-এর নিজের অন্য AIza… মানও থাকতে পারে); প্রথম চালু key-টাই নেয় */
    private fun grabTry(site: Site, cands: List<String>) {
        Thread {
            var good = ""
            for (k in cands) { if (ApiAgent.check(k)) { good = k; break } else grabBad.add(k) }
            runOnUiThread {
                if (good.isEmpty()) {
                    val t = tabs.firstOrNull { it.site == site.id }
                    if (t != null) grabPoll(site, t, 20) else grabNext()
                } else {
                    val sp = Store.prefs(this)
                    val list = Sites.all(this)
                    val em = AutoLogin.emailOf(this, site.id)
                    val nm = if (em.isNotBlank()) em else ApiAgent.DEFAULT_NAME
                    val ex = list.firstOrNull { ApiAgent.isApiSite(it) && sp.getString("apisrc_${it.id}", "") == site.id }
                    if (ex != null) {
                        ApiAgent.store(this, ex.id, good)
                        Toast.makeText(this, "“${ex.name}”-এর API key নতুন করা হলো", Toast.LENGTH_LONG).show()
                    } else {
                        val id = "s${System.currentTimeMillis()}"
                        list.add(Site(id, nm, ApiAgent.store(this, id, good)))
                        sp.edit().putString("apisrc_$id", site.id).putBoolean("autoname_$id", false).apply()
                        Sites.save(this, list)
                        Toast.makeText(this, "API এজেন্ট তৈরি হয়েছে: $nm", Toast.LENGTH_LONG).show()
                    }
                    refreshHomes()
                    grabNext()
                }
            }
        }.start()
    }

    // ---------- মেনু ----------
    private fun menu(anchor: View) = showMenuSheet(buildMenu(), anchor)

    private fun buildMenu(): SheetMenu {
        val m = SheetMenu()
        if (upd != null) m.menu.add(0, 8, 0, "⬆ অ্যাপ আপডেট করুন")
        if (cur?.web?.canGoForward() == true) m.menu.add(0, 12, 1, "এগিয়ে যান →")
        cur?.let { ct -> m.menu.add(0, 70, 2, "এই ট্যাবে ডেস্কটপ সাইট (🖥 বোতামেও)").apply { isCheckable = true; isChecked = deskOf(ct) } }
        m.menu.add(0, 71, 2, "🔍 ডেস্কটপ মোড পরীক্ষা (পেজ কী দেখছে)")
        m.menu.add(0, 72, 2, "📄 এই পাতার পুরো লেখা পড়ে GitHub-এ পাঠাও (Claude পড়বে)")
        m.menu.add(0, 60, 2, "Google লগইন মোড: " + listOf("০ WebView", "১ Chrome-সদৃশ", "২ Chrome-সদৃশ+")[Store.prefs(this).getInt("gmode", 0).coerceIn(0, 2)] + (if (cur?.let { deskOf(it) } == true) " (এই ট্যাবে ডেস্কটপ চালু — প্রযোজ্য নয়)" else ""))
        m.menu.add(0, 61, 3, "লগইন তথ্য (ইমেইল-পাসওয়ার্ড)")
        m.menu.add(0, 62, 3, "একসাথে ওয়ার্কস্পেস বানান + অটো-লগইন")
                m.menu.add(0, 82, 0, if (Macro.isRecording()) "⏹ রেকর্ডার বন্ধ করুন (সেভ হবে)" else "🔴 রেকর্ডার চালু করুন")
        m.menu.add(0, 6, 5, "অ্যাপ অনুমতি (সেটিংস)")
        cur?.takeIf { it.site != null }?.let { m.menu.add(0, 9, 0, "🔁 এই চ্যাট অন্য ওয়ার্কস্পেসে নিন") }
        cur?.takeIf { it.site == null && it.jobKey == null && !it.isHome && it.url.startsWith("http") }?.let { m.menu.add(0, 11, 1, "🌐 এই সাইটকে ওয়ার্কস্পেস বানান (আলাদা লগইন)") }
        cur?.site?.let { sid -> Sites.all(this).firstOrNull { it.id == sid }?.takeIf { isStudio(it) }?.let { m.menu.add(0, 80, 1, "🔑 এই AI Studio থেকে API key নিয়ে এজেন্ট বানান") } }
        if (Sites.all(this).count { isStudio(it) } > 1) m.menu.add(0, 81, 1, "🔑 সব AI Studio ওয়ার্কস্পেস থেকে API key নিয়ে এজেন্ট বানান")
        m.menu.add(0, 45, 0, "🛑 সব অটো-কাজ এখনই থামান")
        m.menu.add(0, 44, 7, "🖱 অটো-ক্লিক (পপআপ বন্ধ, অনুমতি-কার্ড, পাঠানো)").apply { isCheckable = true; isChecked = clickOn() }
        if (gcTab != null) m.menu.add(0, 43, 0, "⛔ GitHub অটো-কানেক্ট এখনই থামান")
        m.menu.add(0, 18, 8, if (GitCred.has(this)) "🔗 GitHub অটো-কানেক্ট: " + (if (gcAuto()) "চালু" else "বন্ধ") else "🔗 GitHub অটো-কানেক্ট (ইমেইল/পাসওয়ার্ড)")
        m.menu.add(0, 10, 7, "⚡ লিমিটে স্বয়ংক্রিয় সুইচ").apply { isCheckable = true; isChecked = autoSwitch }
        m.menu.add(0, 46, 8, "🩺 শেষ চ্যাট-কপির রিপোর্ট (কেন ব্যর্থ)")
        m.menu.add(0, 13, 8, "🔗 ডিফল্ট GitHub রিপো (Claude Code)")
        m.menu.add(0, 16, 8, if (Secret.has(this)) "🔑 GitHub টোকেন: সেট আছে (বদল/মুছুন)" else "🔑 GitHub টোকেন (হ্যান্ডঅফে সাথে যাবে)")
        m.menu.add(0, 40, 9, "🐙 GitHub লগইন মুছুন (এই ওয়ার্কস্পেস/ট্যাব)")
        m.menu.add(0, 41, 9, "🐙 GitHub লগইন অন্য ওয়ার্কস্পেসে কপি")
        m.menu.add(0, 42, 9, "🐙 সব জায়গার GitHub লগইন মুছুন")
        m.menu.add(0, 50, 2, "🤖 এজেন্ট")
        m.menu.add(0, 51, 2, "📤 কাজ নিজে থেকে এজেন্টকে পাঠানো").apply { isCheckable = true; isChecked = agentAuto() }
        m.menu.add(0, 22, 2, "🕘 ইতিহাস")
        m.menu.add(0, 27, 2, "🕶 নতুন ইনকগনিটো ট্যাব")
        m.menu.add(0, 30, 2, "⬇ ডাউনলোড তালিকা")
        m.menu.add(0, 1, 0, "নতুন ট্যাব"); m.menu.add(0, 2, 0, "রিলোড"); m.menu.add(0, 20, 0, "বুকমার্ক"); m.menu.add(0, 21, 0, "বুকমার্ক তালিকা")
        m.menu.add(0, 23, 0, "পাতায় খুঁজুন"); m.menu.add(0, 24, 0, "শেয়ার"); m.menu.add(0, 26, 0, "পাতা সেভ (PDF)"); m.menu.add(0, 73, 0, "সাইটের তথ্য")
        if (cur?.web?.canGoForward() == true && m.items.none { it.itemId == 12 }) m.menu.add(0, 12, 1, "এগিয়ে যান")
        m.menu.add(0, 91, 9, "GitHub…")
        m.menu.add(0, 92, 9, "ডেভেলপার ও ডিবাগ…")
        m.setOnMenuItemClickListener {
            when (it.itemId) {
                91 -> subMenu("GitHub", listOf(18, 13, 16, 40, 41, 42), m)
                92 -> subMenu("ডেভেলপার ও ডিবাগ", listOf(71, 72, 60, 46, 14, 80, 81), m)
                50 -> openAgentHub()
                51 -> { val on = !agentAuto(); Store.prefs(this).edit().putBoolean("agent_auto", on).apply(); if (!on) autoEpoch++
                    Toast.makeText(this, if (on) "সারিতে কাজ এলে খোলা ওয়ার্কস্পেসের চ্যাটে নিজে থেকে পাঠানো হবে" else "স্বয়ংক্রিয় পাঠানো বন্ধ — কাজ হাতে পাঠাতে হবে", Toast.LENGTH_LONG).show() }
                13 -> editRepo()
                16 -> editToken()
                40 -> { ghClear(cur?.site); cur?.let { t -> if (t.web.url?.contains("github.com") == true) t.web.reload() }
                    Toast.makeText(this, "এখানকার GitHub লগইন মোছা হয়েছে", Toast.LENGTH_SHORT).show() }
                41 -> ghShareDialog(cur?.site)
                42 -> ghClearAllAsk()
                20 -> cur?.let { t ->
                    if (Bookmarks.has(this, t.url)) { Bookmarks.remove(this, t.url); Toast.makeText(this, "বুকমার্ক সরানো হয়েছে", Toast.LENGTH_SHORT).show() }
                    else { Bookmarks.add(this, t.title, t.url); Toast.makeText(this, "বুকমার্ক যোগ হয়েছে", Toast.LENGTH_SHORT).show() }
                    refreshHomes()
                }
                21 -> showBookmarks()
                22 -> showHistory()
                23 -> showFind()
                24 -> cur?.let { t -> shareText(t.url, t.title) }
                25 -> cur?.let { t -> copyText(t.url) }
                26 -> printCur()
                27 -> newIncognito()
                29 -> pickTextSize()
                30 -> showDownloads()
                8 -> startUpdate()
                9 -> cur?.let { t -> pickHandoff(t) }
                46 -> AlertDialog.Builder(this).setTitle("শেষ চ্যাট-কপির রিপোর্ট").setMessage(Store.prefs(this).getString("handoff_diag", null) ?: "এখনো কোনো হ্যান্ডঅফ হয়নি").setPositiveButton("ঠিক আছে", null).show()
                14 -> cur?.let { t -> t.web.evaluateJavascript(Sites.LIMIT_DEBUG_JS) { raw ->
                    AlertDialog.Builder(this).setTitle("লিমিট শনাক্তকরণ").setMessage(Sites.unquote(raw).ifBlank { "উত্তর পাওয়া যায়নি" }).setPositiveButton("ঠিক আছে", null).show() } }
                11 -> cur?.let { t -> makeWorkspace(t) }
                80 -> cur?.site?.let { grabKeys(listOf(it)) }
                81 -> grabKeys(Sites.all(this).filter { isStudio(it) }.map { it.id })
                43 -> gcStop("GitHub অটো-কানেক্ট থামানো হলো")
                45 -> { autoStopAll("সব অটো-কাজ থামানো হলো"); handler.removeCallbacks(gcTick); Toast.makeText(this, "চলমান সব অটো-ক্লিক/পাঠানো/কানেক্ট থামানো হলো", Toast.LENGTH_LONG).show() }
                44 -> { val on = !clickOn(); Store.prefs(this).edit().putBoolean("auto_click", on).apply(); if (!on) autoStopAll("অটো-ক্লিক বন্ধ")
                    Toast.makeText(this, if (on) "অটো-ক্লিক চালু" else "অটো-ক্লিক সম্পূর্ণ বন্ধ — কোনো বোতাম নিজে চাপা হবে না", Toast.LENGTH_LONG).show() }
                18 -> editGitCred()
                17 -> cur?.let { t -> t.web.evaluateJavascript("(function(){try{if(location.hostname.indexOf('claude.ai')<0)return 'এটা claude.ai ট্যাব নয়';return window.__rcDbg?window.__rcDbg():'স্ক্রিপ্ট লোড হয়নি (পেজ রিলোড করুন)'}catch(e){return 'ERR '+e}})()") { raw ->
                    AlertDialog.Builder(this).setTitle("অনুমতি-কার্ড পরীক্ষা").setMessage(Sites.unquote(raw).ifBlank { "উত্তর পাওয়া যায়নি" }).setPositiveButton("ঠিক আছে", null).show() } }
                15 -> { val on = !Store.prefs(this).getBoolean("keep_web", true); Store.prefs(this).edit().putBoolean("keep_web", on).apply()
                    Toast.makeText(this, if (on) "অন্য অ্যাপে গেলেও ট্যাব সচল থাকবে (নোটিফিকেশন দেখাবে)" else "অন্য অ্যাপে গেলে ট্যাব থেমে যেতে পারে", Toast.LENGTH_LONG).show() }
                10 -> { autoSwitch = !autoSwitch; Store.prefs(this).edit().putBoolean("autoswitch", autoSwitch).apply(); autoEpoch++; if (!autoSwitch) gcStop("স্বয়ংক্রিয় সুইচ বন্ধ — চলমান অটো-পাঠানো ও GitHub অটো-কানেক্টও থামল")
                    Toast.makeText(this, if (autoSwitch) "স্বয়ংক্রিয় সুইচ চালু" else "স্বয়ংক্রিয় সুইচ বন্ধ — শুধু প্রস্তাব আসবে", Toast.LENGTH_SHORT).show() }
                1 -> { newTab(null); openHome() }
                2 -> reloadCur()
                12 -> cur?.web?.goForward()
                3 -> { desktop = !desktop; Store.prefs(this).edit().putBoolean("desktop", desktop).apply()
                    tabs.forEach { t -> t.desk = desktop; applyDesktop(t) }; cur?.let { t -> if (!t.isHome) t.web.reload() }; refreshDeskBtn() }
                70 -> toggleDeskCur()
                71 -> deskDiag()
                73 -> cur?.let { t -> AlertDialog.Builder(this).setTitle(Uri.parse(t.url).host ?: "পেজ")
                    .setMessage(t.url + "\n\n" + (if (t.url.startsWith("https")) "সংযোগ নিরাপদ (HTTPS)" else "সংযোগ নিরাপদ নয়")).setPositiveButton("ঠিক আছে", null).show() }
                72 -> cur?.let { t -> if (!t.isHome) PageDump.run(this, t.web) else Toast.makeText(this, "আগে কোনো পাতা খুলুন", Toast.LENGTH_SHORT).show() }
                60 -> { val n = (Store.prefs(this).getInt("gmode", 0) + 1) % 3; Store.prefs(this).edit().putInt("gmode", n).apply()
                    tabs.forEach { t -> applyDesktop(t) }
                    Toast.makeText(this, listOf("মোড ০: WebView-এর নিজস্ব অবস্থা", "মোড ১: Chrome-সদৃশ (UA + হিন্ট + হেডার মিলানো)", "মোড ২: মোড ১ + window.chrome ইত্যাদি")[n] + "\nএখন নতুন ট্যাবে সাইন-ইন চেষ্টা করুন", Toast.LENGTH_LONG).show() }
                61 -> AutoLogin.credsDialog(this)
                62 -> AutoLogin.bulkDialog(this) { st -> openSite(st.id); refreshHomes() }
                63 -> AiRouter.dialog(this)
                82 -> if (Macro.isRecording()) Macro.stopRecording(this, cur?.web) else Macro.startRecording(this, cur?.web)
                4 -> manage()
                5 -> status()
                6 -> showSettingsPage()
            }
            true
        }
        return m
    }

    /** মেনুর কম-ব্যবহৃত সারিগুলো একটা তালিকা-ডায়ালগে: বেছে নিলে আগের মতোই কাজ করে */
    private fun subMenu(title: String, ids: List<Int>, m: SheetMenu) {
        val its = ids.mapNotNull { id -> m.items.firstOrNull { it.itemId == id } }
        if (its.isEmpty()) return
        AlertDialog.Builder(this).setTitle(title)
            .setItems(its.map { it.title.replace(Regex("^[^\\p{L}\\p{N}]+"), "") }.toTypedArray()) { _, i -> m.click?.invoke(its[i]) }
            .setNegativeButton("বন্ধ", null).show()
    }

    class MI(val itemId: Int, val title: String) { var isCheckable = false; var isChecked = false }
    class SheetMenu {
        val items = mutableListOf<MI>()
        val menu = this
        var click: ((MI) -> Boolean)? = null
        fun add(@Suppress("UNUSED_PARAMETER") g: Int, id: Int, @Suppress("UNUSED_PARAMETER") order: Int, title: String): MI = MI(id, title).also { items.add(it) }
        fun setOnMenuItemClickListener(l: (MI) -> Boolean) { click = l }
    }

    // অ্যাপের APK "Daily Browser.apk" নামে শেয়ার (ফাইলের নাম ApkShareProvider ঠিক করে)
    private fun shareApp() {
        try {
            val u = ApkShareProvider.uri(this)
            val i = Intent(Intent.ACTION_SEND)
            i.type = "application/vnd.android.package-archive"
            i.putExtra(Intent.EXTRA_STREAM, u)
            i.putExtra(Intent.EXTRA_SUBJECT, "Daily Browser")
            i.clipData = android.content.ClipData.newRawUri(ApkShareProvider.NAME, u)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, "Daily Browser শেয়ার করুন"))
        } catch (e: Exception) {
            Toast.makeText(this, "শেয়ার করা যায়নি", Toast.LENGTH_LONG).show()
        }
    }

    private val closedTabs = ArrayList<Pair<String, String>>()

    private fun openTabNow(t: Tab) { select(t) }

    /** পাতাটা ফোনের অন্য ব্রাউজার/অ্যাপে খোলা (নিজেকে বাদ দিয়ে) */
    private fun openWith() {
        val u = curPageUrl() ?: return
        val pick = Intent.createChooser(Intent(Intent.ACTION_VIEW, Uri.parse(u)), "Open with")
        if (android.os.Build.VERSION.SDK_INT >= 24) pick.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(componentName))
        try { startActivity(pick) } catch (_: Exception) { Toast.makeText(this, "খোলার মতো অ্যাপ পাওয়া যায়নি", Toast.LENGTH_SHORT).show() }
    }

    private fun showRecentTabs() {
        if (closedTabs.isEmpty()) { Toast.makeText(this, Cs.recentTabs, Toast.LENGTH_SHORT).show(); return }
        val items = closedTabs.map { it.first.ifBlank { it.second } }.toTypedArray()
        AlertDialog.Builder(this).setTitle(Cs.recentTabs).setItems(items) { _, i -> openTabNow(newTab(closedTabs[i].second)) }.show()
    }

    private fun translatePage() {
        val u = cur?.url ?: return
        val tl = java.util.Locale.getDefault().language.ifBlank { "en" }
        cur?.web?.loadUrl("https://translate.google.com/translate?sl=auto&tl=$tl&u=" + Uri.encode(u))
    }

    private fun addToHomeScreen() {
        val t = cur ?: return
        if (!androidx.core.content.pm.ShortcutManagerCompat.isRequestPinShortcutSupported(this)) return
        val label = t.title.ifBlank { Uri.parse(t.url).host ?: "Web" }.take(24)
        val bmp = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(ChromeUi.PRIMARY)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 110f; textAlign = android.graphics.Paint.Align.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD }
        c.drawText(label.first().uppercase(), 96f, 134f, p)
        val intent = Intent(this, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse(t.url))
        val info = androidx.core.content.pm.ShortcutInfoCompat.Builder(this, "web_" + t.url.hashCode())
            .setShortLabel(label).setIcon(androidx.core.graphics.drawable.IconCompat.createWithBitmap(bmp)).setIntent(intent).build()
        androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(this, info, null)
    }

    /** ডান পাশ থেকে খোলা সাইডবার মেনু */
    private fun showMenuSheet(m: SheetMenu, anchor: View) {
        fun has(id: Int) = m.items.any { it.itemId == id }
        val ct = cur
        val onPage = urlOk(ct)
        val bm = onPage && ct != null && Bookmarks.has(this, ct.url)
        val btns = listOf(
            ChromeUi.Btn(12, ChromeUi.FORWARD, ct?.web?.canGoForward() == true),
            ChromeUi.Btn(20, if (bm) ChromeUi.STAR else ChromeUi.STAR_BORDER, onPage),
            ChromeUi.Btn(26, ChromeUi.DOWNLOAD, onPage),
            ChromeUi.Btn(73, ChromeUi.INFO, onPage),
            ChromeUi.Btn(2, ChromeUi.REFRESH, ct != null))
        val es = mutableListOf<ChromeUi.E>()
        if (has(8)) es.add(ChromeUi.E.Row(8, Cs.updateApp, ChromeUi.DOWNLOAD, null, null, true))
        es.add(ChromeUi.E.Row(27, Cs.newIncognito, ChromeUi.INCOGNITO))
        if (ct != null && ct.jobKey == null && ct.site == null) es.add(ChromeUi.E.Row(38, if (ct.group == null) Cs.addToGroup else Cs.moveToGroup, ChromeUi.GROUP))
        es.add(ChromeUi.E.Sep)
        es.add(ChromeUi.E.Row(22, Cs.history, ChromeUi.HISTORY))
        es.add(ChromeUi.E.Row(30, Cs.downloads, ChromeUi.DOWNLOAD_DONE))
        es.add(ChromeUi.E.Row(21, Cs.bookmarks, ChromeUi.STAR))
        es.add(ChromeUi.E.Row(31, Cs.recentTabs, ChromeUi.RECENT))
        es.add(ChromeUi.E.Sep)
        if (onPage) { es.add(ChromeUi.E.Row(36, "Zoom", ChromeUi.FIND)); es.add(ChromeUi.E.Sep) }
        if (onPage) es.add(ChromeUi.E.Row(24, Cs.share, ChromeUi.SHARE))
        if (onPage) es.add(ChromeUi.E.Row(23, Cs.findInPage, ChromeUi.FIND))
        if (onPage) es.add(ChromeUi.E.Row(32, Cs.translate, ChromeUi.TRANSLATE))
        if (onPage) es.add(ChromeUi.E.Row(37, "Open with…", ChromeUi.SHARE))
        if (onPage) es.add(ChromeUi.E.Row(33, Cs.addToHome, ChromeUi.ADD_TO_HOME))
        if (ct != null) es.add(ChromeUi.E.Row(70, Cs.desktopSite, ChromeUi.DESKTOP, null, deskOf(ct)))
        es.add(ChromeUi.E.Sep)
        es.add(ChromeUi.E.Row(6, Cs.settings, ChromeUi.SETTINGS))
        es.add(ChromeUi.E.Row(34, Cs.help, ChromeUi.HELP))
        val icons = mapOf(82 to ChromeUi.RECORD, 50 to ChromeUi.ROBOT, 51 to ChromeUi.SEND, 9 to ChromeUi.SWAP, 11 to ChromeUi.GLOBE, 10 to ChromeUi.BOLT,
            62 to ChromeUi.GROUP, 61 to ChromeUi.KEY, 91 to ChromeUi.CODE, 92 to ChromeUi.BUILD, 7 to ChromeUi.DELETE)
        // নিজস্ব ফাংশন: Chrome-এর সারির ধাঁচেই (আইকন + লেখা), দল আলাদা করতে শুধু দাগ
        // মেনুতে শুধু রোজকার কাজ; বাকি সব Settings → "ওয়ার্কস্পেস ও অটোমেশন"-এ। রেকর্ডার চলার সময় থামানোর সারি থাকে
        for (ids in listOf(if (Macro.isRecording()) listOf(82) else emptyList(), listOf(50, 9, 11))) {
            val its = ids.mapNotNull { id -> m.items.firstOrNull { it.itemId == id } }
            if (its.isEmpty()) continue
            es.add(ChromeUi.E.Sep)
            for (it in its) {
                val clean = it.title.replace(Regex("^[^\\p{L}\\p{N}]+"), "")
                es.add(ChromeUi.E.Row(it.itemId, clean, icons[it.itemId], null, if (it.isCheckable) it.isChecked else null))
            }
        }
        @Suppress("DEPRECATION")
        val vName = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "0.1" } catch (_: Exception) { "0.1" }
        es.add(ChromeUi.E.Sep)
        es.add(ChromeUi.E.Row(900, "Daily Browser v$vName.${Updater.curVer(this)}", ChromeUi.SHARE))
        ChromeUi.showMenu(this, anchor, btns, es) { id ->
            when (id) { 900 -> shareApp(); 6 -> showSettingsPage(); 30 -> showDownloads(); 31 -> showRecentTabs(); 32 -> translatePage(); 33 -> addToHomeScreen(); 36 -> pickTextSize(); 37 -> openWith(); 38 -> cur?.let { groupTabs(listOf(it)) }; 34 -> newTab("https://support.google.com/chrome/?p=help&ctx=settings").let { openTabNow(it) }; else -> m.items.firstOrNull { it.itemId == id }?.let { mi -> m.click?.invoke(mi) } }
        }
    }

    // ---------- কম্পিউটার মোড: VNC + noVNC (অ্যাপের ট্যাবে) ----------
    /** VNC পাসওয়ার্ড: ৮ অক্ষর (VNC-র সীমা), ওয়েব-টার্মিনালের পাসওয়ার্ড থেকেই; শুধু 127.0.0.1-এ চলে */
    private fun vncPw() = webPw().take(8)
    private fun vncUrl() = "http://127.0.0.1:6080/vnc.html?autoconnect=true&resize=remote&reconnect=true&password=${vncPw()}"
    /** ডেস্কটপের মাপ ফোনের পর্দার অনুপাতে (resize=remote)। খাড়া ফোনে ৭২০, আড়াআড়িতে ১২৮০ চওড়া — নইলে ফোনের সরু মাপে উইন্ডো আঁটে না */
    private val VNC_FIT_JS = "(function(){if(window.__dbFit)return;window.__dbFit=1;" +
        "function f(){var m=document.querySelector('meta[name=viewport]');if(!m)return;" +
        "var w=screen.width<screen.height?720:1280;var c='width='+w+', user-scalable=no';if(m.content!==c)m.content=c}" +
        "f();window.addEventListener('resize',f)})()"
    /** noVNC-র পাতা (৬০৮০) আর তার পেছনের VNC সার্ভার (৫৯০১) দুটোই সাড়া দিলে "চালু" — নইলে পাতা খুলে "connect failed" দেখাত */
    private fun vncUp(): Boolean = try {
        val c = java.net.URL("http://127.0.0.1:6080/vnc.html").openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 500; c.readTimeout = 800
        val web = try { c.responseCode == 200 } finally { c.disconnect() }
        web && java.net.Socket().use { s -> s.connect(java.net.InetSocketAddress("127.0.0.1", 5901), 500); true }
    } catch (_: Exception) { false }
    private fun openVncTab() {
        val ex = tabs.firstOrNull { it.url.startsWith("http://127.0.0.1:6080") }
        if (ex != null) { select(ex); ex.web.loadUrl(vncUrl()); ex.web.reload() } else { newTab(null); go(vncUrl()) }
    }
    private var vncWaiting = false
    /** ডেস্কটপ চালু হলে (৬০৮০ খুললে) ট্যাবে খোলে। ইনস্টল ঘণ্টাখানেক লাগতে পারে, তাই অপেক্ষা দীর্ঘ; অ্যাপ সামনে আসার পর খোলে */
    private fun waitVnc() {
        if (vncWaiting) return
        vncWaiting = true
        Thread {
            var up = false
            val end = System.currentTimeMillis() + 3 * 3600_000L
            while (System.currentTimeMillis() < end) {
                if (vncUp()) { up = true; break }
                try { Thread.sleep(2000) } catch (_: Exception) {}
            }
            vncWaiting = false
            if (up) runOnUiThread { openVncTab() }
        }.start()
    }

    // ---------- Termux:X11 (কম্পিউটার মোডের পর্দা) ----------
    private val X11_PKG = "com.termux.x11"
    private val X11_URL = "https://github.com/termux/termux-x11/releases/download/nightly/termux-x11-universal-debug.apk"
    private fun x11Installed() = try { packageManager.getPackageInfo(X11_PKG, 0); true } catch (_: Exception) { false }

    private fun openX11() {
        try { packageManager.getLaunchIntentForPackage(X11_PKG)?.let { it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(it) } } catch (_: Exception) {}
    }

    /** কম্পিউটার মোডের সার্ভার চালু হয়েছে বোঝা গেলে (আউটপুটের চিহ্ন দেখে) Termux:X11 অ্যাপ নিজেই খুলে দেয় */
    private fun openX11WhenReady(job: Job) {
        var n = 0
        val r = object : Runnable {
            override fun run() {
                if (job.text().contains("ডেস্কটপ সার্ভার চালু")) { openX11(); return }
                if (job.status != "running" || ++n > 450) return
                handler.postDelayed(this, 2000L)
            }
        }
        handler.postDelayed(r, 2000L)
    }

    private fun installX11() {
        if (!packageManager.canRequestPackageInstalls()) {
            Toast.makeText(this, "\"Allow from this source\" চালু করে ফিরে এসে আবার চাপুন", Toast.LENGTH_LONG).show()
            startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        Toast.makeText(this, "Termux:X11 নামানো হচ্ছে… শেষ হলে ইনস্টল নিশ্চিত করুন", Toast.LENGTH_LONG).show()
        Thread {
            val err = Updater.install(this, X11_URL, false) { }
            if (err != null) runOnUiThread { Toast.makeText(this, "নামানো যায়নি ($err)", Toast.LENGTH_LONG).show() }
        }.start()
    }

    private fun manage() {
        val list = Store.all(this)
        val names = list.map { it.title }.toTypedArray()
        AlertDialog.Builder(this).setTitle("কমান্ড (চাপলে সম্পাদনা)")
            .setItems(names) { _, i -> edit(list[i]) }
            .setPositiveButton("নতুন") { _, _ -> edit(null) }.setNegativeButton("বন্ধ", null).show()
    }

    private fun status() {
        val msg = buildString {
            append(if (Runner.installed(this@MainActivity)) "✓ Termux ইনস্টল আছে\n" else "✗ Termux ইনস্টল নেই (F-Droid থেকে নিন)\n")
            append(if (Runner.hasPermission(this@MainActivity)) "✓ RUN_COMMAND অনুমতি আছে\n\n" else "✗ RUN_COMMAND অনুমতি নেই (⋮ › অ্যাপ অনুমতি)\n\n")
            append(if (Runner.verified(this@MainActivity)) "✓ Termux থেকে সাড়া পাওয়া গেছে — সংযোগ ঠিক আছে\n\n" else "✗ এখনো সংযোগ নিশ্চিত হয়নি — নিচের \"এক চাপে সেটআপ\" চাপুন, Termux-এ Paste করে Enter দিন, তারপর যেকোনো কমান্ড চালান\n\n")
            append("Termux-এ ওয়েব সার্ভার চালালে (যেমন code-server) এখানে localhost:পোর্ট লিখে ব্রাউজারেই ব্যবহার করুন।")
        }
        AlertDialog.Builder(this).setTitle("Termux অবস্থা").setMessage(msg).setPositiveButton("ঠিক আছে", null)
            .setNeutralButton("এক চাপে সেটআপ") { _, _ -> setupTermux() }.show()
    }

    // ---------- সেশন ----------
    private fun save(sync: Boolean = false) {
        val a = JSONArray()
        val keep = tabs.filter { it.jobKey == null && !it.incognito }
        // ওয়েবভিউয়ের আসল বর্তমান URL (claude.ai-র মতো সিঙ্গেল-পেজ সাইটে চ্যাট বদলালেও সঠিক চ্যাটেই ফিরতে)
        keep.forEach { a.put(if (it.sleepUrl.isNotEmpty()) it.sleepUrl else if (it.isHome || it.url.isBlank()) "home" else (it.web.url?.takeIf { u -> u.startsWith("http") } ?: it.url)) }
        val sa = JSONArray(); keep.forEach { sa.put(it.site ?: "") }
        val jt = JSONArray(); tabs.forEach { t -> t.jobKey?.let { jt.put(it) } }
        Store.prefs(this).edit().putString("tabs", a.toString()).putInt("cur", maxOf(0, keep.indexOf(cur))).putString("jobtabs", jt.toString()).putString("tabsite", sa.toString()).putString("tabgroup", JSONArray().also { g -> keep.forEach { g.put(it.group ?: "") } }.toString()).putString("tabused", JSONArray().also { u -> keep.forEach { u.put(it.lastUsed) } }.toString()).let { if (sync) it.commit() else it.apply() }
        Jobs.save(this, sync)
    }

    private fun restore() {
        try {
            val a = JSONArray(Store.prefs(this).getString("tabs", "[]"))
            val sa = JSONArray(Store.prefs(this).getString("tabsite", "[]"))
            val ua = JSONArray(Store.prefs(this).getString("tabused", "[]"))
            val used = ArrayList<Pair<Tab, Long>>()
            for (i in 0 until a.length()) {
                val u = a.getString(i)
                val sid = sa.optString(i, "").ifBlank { null }
                val t = newTab(null, sid)
                used.add(t to ua.optLong(i, System.currentTimeMillis()))
                t.group = JSONArray(Store.prefs(this).getString("tabgroup", "[]")).optString(i, "").ifBlank { null }
                // ওয়ার্কস্পেস ট্যাবের আলাদা প্রোফাইল ফিরিয়ে আনা না গেলে সাইট লোড করি না (লগইন মিশে যেত)
                if (u == "home" || (sid != null && t.site == null)) loadHome(t) else { t.url = u; if (i == Store.prefs(this).getInt("cur", 0) || !u.startsWith("http")) t.web.loadUrl(u) else t.sleepUrl = u }   // শুধু বর্তমান ট্যাব এখনই লোড; বাকিগুলো ট্যাবে গেলে (শুরুতে ৮টা একসাথে লোড হয়ে হ্যাং হওয়া এড়াতে)
            }
            val c = Store.prefs(this).getInt("cur", 0)
            if (tabs.isNotEmpty()) select(tabs[c.coerceIn(0, tabs.size - 1)])
            used.forEach { if (it.first !== cur) it.first.lastUsed = it.second }
        } catch (_: Exception) {}
        // কাজের ট্যাব ও চলমান কাজ ফিরিয়ে আনি: লগ থেকে আবার লাইভ স্ট্রিম শুরু
        try {
            Jobs.load(this)
            val keepCur = cur
            val jt = JSONArray(Store.prefs(this).getString("jobtabs", "[]"))
            for (i in 0 until jt.length()) Jobs.find(jt.getString(i))?.let { openJobTab(it) }
            keepCur?.let { select(it) }
            Jobs.list.filter { it.status == "running" }.forEach { it.reattach = true; Runner.attach(this, it) }
            // Termux ৩ মিনিটেও (প্রতি ১৫ সেকেন্ডে আবার চেষ্টার পরেও) সাড়া না দিলে কাজটা আর চলছে না ধরে নিই — নইলে চিরকাল "চলছে…" দেখাত আর ফোরগ্রাউন্ড সার্ভিস/ওয়েকলক ছাড়ত না
            handler.postDelayed({
                var changed = false
                Jobs.list.filter { it.status == "running" && it.reattach && it.links.get() == 0 && it.attaches >= 4 }.forEach {
                    it.status = "fail"; it.end = System.currentTimeMillis(); it.reattach = false
                    it.out = (it.out + "\n(Termux থেকে সাড়া মেলেনি — কাজটি সম্ভবত আর চলছে না)").trim(); changed = true
                }
                if (changed) { Jobs.save(this); scheduleRefresh() }
            }, 180000L)
            if (Jobs.running() > 0) KeepAliveService.start(this)
        } catch (_: Exception) {}
    }

    private var cookieTick = 0
    private val jobSaver = object : Runnable {
        override fun run() {
            Jobs.save(this@MainActivity)
            if (++cookieTick % 6 == 0) flushCookies()  // প্রতি ~৩০ সেকেন্ডে লগইন-কুকি ডিস্কে
            handler.postDelayed(this, 5000L)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (address.hasFocus()) { closeUrlFocus(); return }
        val t = cur
        when {
            customView != null -> hideFullscreen()
            clearPage != null -> hideClearPage()
            chromeSettings != null -> chromeSettings?.onClose?.invoke() ?: Unit
            chromePage != null -> { if (chromePage?.handleBack() != true) hideChromePage() }
            findBar.visibility == View.VISIBLE -> closeFind()
            overlay != null && picked != null -> { picked = null; showSwitcher() }
            overlay != null && openGroup != null -> { openGroup = null; showSwitcher() }
            overlay != null && inactiveOpen -> { inactiveOpen = false; showSwitcher() }
            overlay != null -> hideSwitcher()
            t != null && t.web.canGoBack() -> t.web.goBack()
            // ক্রোমের মতো: ইতিহাস শেষ হলে, যে ট্যাব থেকে খুলেছিল সেখানে ফেরা (ওয়ার্কস্পেস ট্যাব বন্ধ না করে রাখি, কাজ চলতে পারে)
            t != null && t.opener != null && tabs.contains(t.opener!!) && t.opener !== t -> { val o = t.opener!!; t.opener = null; if (t.site != null || t.busyUntil > System.currentTimeMillis()) select(o) else { closeTab(t); if (tabs.contains(o)) select(o) } }
            // তা না থাকলে ক্রোমের মতো অ্যাপ ব্যাকগ্রাউন্ডে যায়; হোমে ফিরে যায় না, ট্যাবও বন্ধ হয় না
            else -> moveTaskToBack(true)
        }
    }
}
