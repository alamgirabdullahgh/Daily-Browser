package com.rahcare.termuxbrowser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.view.KeyEvent
import android.view.MotionEvent
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** AgentBrowser-কে অ্যাপের ট্যাবগুলো দেয় (MainActivity বানায়; সব কল মেইন থ্রেডে হয়) */
class AgentTab(val id: String, val title: String, val url: String, val active: Boolean, val sleeping: Boolean)

interface AgentHost {
    fun snapshot(): List<AgentTab>
    fun webOf(id: String?): WebView?
    /** ঠিকানা খোলে; নতুন ট্যাব হলে সেটাই চলতি হয়। ট্যাবের আইডি ফেরত দেয় */
    fun open(url: String, fresh: Boolean): String?
    fun activate(id: String)
}

/**
 * Browser MCP: Gemini/Claude/Codex/Qwen/Copilot CLI-কে অ্যাপের ব্রাউজার ট্যাব মানুষের মতো চালাতে দেয়।
 * "Claude in Chrome"-এর আদলে (ধারণা ও assets/browser-mcp/page-agent.js AntiGem থেকে, GPL-3 — licenses/ দেখুন)।
 *
 * - সার্ভার শুধু 127.0.0.1:[PORT], ঠিকানার পথে গোপন চাবি: http://127.0.0.1:7691/mcp/<চাবি> (Streamable HTTP, JSON-RPC)।
 * - পেজ বোঝা: page-agent.js ঢুকিয়ে ref_N দিয়ে ঘর/বোতাম চেনা (read_page, find, form_input, get_page_text)।
 * - ক্লিক/টাইপ/কী: আসল আঙুলের চাপ (MotionEvent) ও KeyEvent WebView-তে; লেখা বসানো page-agent দিয়ে।
 * - স্ক্রিনশট: WebView আঁকা, লম্বা দিক ≤ ১৫৬৮ px; স্ক্রিনশটের স্থানাঙ্ক ট্যাবভেদে মনে রাখা হয়।
 */
object AgentBrowser {
    const val PORT = 7691
    private const val AGENT_VERSION = 11
    private const val MAX_SHOT = 1568

    private class ToolError(msg: String) : Exception(msg)
    private class Box<T> { var v: T? = null; var e: Throwable? = null }
    private class Frame(val shotW: Int, val shotH: Int)

    private val main = Handler(Looper.getMainLooper())
    private val ids = AtomicInteger(0)
    private val frames = java.util.concurrent.ConcurrentHashMap<String, Frame>()
    @Volatile private var host: AgentHost? = null
    @Volatile private var server: ServerSocket? = null
    @Volatile private var agentSrc: String? = null
    @Volatile var token: String = ""
        private set

    fun nextId(): String = "tab_" + ids.incrementAndGet()

    const val INSTRUCTIONS = "Controls the app's built-in browser (Android WebView tabs) like a person. Look, then act: open a page with " +
        "browser_open_url, get element refs (ref_12) from browser_find (one element by description) or browser_read_page (page structure), " +
        "then act on refs with browser_computer (left_click, type, key, scroll, scroll_to) or browser_form_input (fill fields, pick options, " +
        "tick boxes). Take a screenshot (browser_computer action=screenshot) to see the page; coordinates are pixels of the latest screenshot " +
        "of that tab. Read articles with browser_get_page_text. Refs stay valid until the page changes; read again if unsure. " +
        "Omit tab_id to use the active tab; browser_list_tabs lists tabs."

    // ============================ চালু ============================

    fun start(c: Context, h: AgentHost) {
        host = h
        if (server != null) return
        val sp = c.getSharedPreferences("agent_browser", Context.MODE_PRIVATE)
        var t = sp.getString("token", "") ?: ""
        if (t.length < 16) {
            val b = ByteArray(16); java.security.SecureRandom().nextBytes(b)
            t = b.joinToString("") { "%02x".format(it) }
            sp.edit().putString("token", t).apply()
        }
        token = t
        agentSrc = try { c.assets.open("browser-mcp/page-agent.js").use { String(it.readBytes(), Charsets.UTF_8) } } catch (_: Exception) { null }
        Thread {
            try {
                val ss = ServerSocket(PORT, 16, InetAddress.getByName("127.0.0.1"))
                server = ss
                while (true) {
                    val s = ss.accept()
                    Thread { try { serve(s) } catch (_: Exception) { } finally { try { s.close() } catch (_: Exception) { } } }.start()
                }
            } catch (_: Exception) { server = null }   // পোর্ট দখল থাকলে চুপচাপ বাদ; অ্যাপের বাকি অংশ চলে
        }.apply { isDaemon = true; name = "agent-browser" }.start()
    }

    // ============================ HTTP ============================

    private fun serve(s: Socket) {
        s.soTimeout = 120000
        val inp = s.getInputStream()
        val out = s.getOutputStream()
        fun readLine(): String? {
            val sb = StringBuilder()
            while (true) {
                val b = inp.read()
                if (b < 0) return if (sb.isEmpty()) null else sb.toString()
                if (b == '\n'.code) return sb.toString().trimEnd('\r')
                sb.append(b.toChar())
                if (sb.length > 16384) return null
            }
        }
        val reqLine = readLine() ?: return
        val parts = reqLine.split(" ")
        if (parts.size < 2) return
        val method = parts[0]; val path = parts[1].substringBefore('?')
        var len = 0
        while (true) {
            val l = readLine() ?: return
            if (l.isEmpty()) break
            if (l.lowercase().startsWith("content-length:")) len = l.substringAfter(':').trim().toIntOrNull() ?: 0
        }
        fun reply(code: Int, body: String, type: String = "application/json") {
            val bytes = body.toByteArray(Charsets.UTF_8)
            val msg = when (code) { 200 -> "OK"; 202 -> "Accepted"; 401 -> "Unauthorized"; 404 -> "Not Found"; 405 -> "Method Not Allowed"; else -> "Error" }
            out.write(("HTTP/1.1 $code $msg\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray())
            out.write(bytes); out.flush()
        }
        if (token.isEmpty() || path != "/mcp/$token") { reply(if (path.startsWith("/mcp")) 401 else 404, "{}"); return }
        if (method == "DELETE") { reply(200, "{}"); return }
        if (method != "POST") { reply(405, "{}"); return }
        if (len <= 0 || len > 8_000_000) { reply(202, ""); return }
        val buf = ByteArray(len)
        var got = 0
        while (got < len) { val n = inp.read(buf, got, len - got); if (n < 0) break; got += n }
        val body = String(buf, 0, got, Charsets.UTF_8)
        val resp = try { rpc(body) } catch (e: Exception) { errorJson(null, -32603, "internal error: ${e.message}") }
        if (resp == null) reply(202, "") else reply(200, resp)
    }

    private fun errorJson(id: Any?, code: Int, msg: String): String =
        JSONObject().put("jsonrpc", "2.0").put("id", id ?: JSONObject.NULL).put("error", JSONObject().put("code", code).put("message", msg)).toString()

    /** JSON-RPC; সাড়া না লাগলে (notification) null */
    private fun rpc(body: String): String? {
        val trimmed = body.trim()
        if (trimmed.startsWith("[")) {   // ব্যাচ
            val arr = JSONArray(trimmed); val res = JSONArray()
            for (i in 0 until arr.length()) one(arr.getJSONObject(i))?.let { res.put(JSONObject(it)) }
            return if (res.length() == 0) null else res.toString()
        }
        return one(JSONObject(trimmed))
    }

    private fun one(req: JSONObject): String? {
        val method = req.optString("method")
        val hasId = req.has("id")
        val id = if (hasId) req.get("id") else null
        if (!hasId) return null
        val result: Any = when (method) {
            "initialize" -> JSONObject()
                .put("protocolVersion", req.optJSONObject("params")?.optString("protocolVersion").takeUnless { it.isNullOrEmpty() } ?: "2025-03-26")
                .put("capabilities", JSONObject().put("tools", JSONObject()))
                .put("serverInfo", JSONObject().put("name", "daily-browser").put("version", "1"))
                .put("instructions", INSTRUCTIONS)
            "ping" -> JSONObject()
            "tools/list" -> JSONObject().put("tools", toolList())
            "tools/call" -> {
                val p = req.optJSONObject("params") ?: JSONObject()
                callTool(p.optString("name"), p.optJSONObject("arguments") ?: JSONObject())
            }
            else -> return errorJson(id, -32601, "method not found: $method")
        }
        return JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", result).toString()
    }

    // ============================ টুল তালিকা ============================

    private fun prop(type: String, desc: String, vararg enum: String) = JSONObject().put("type", type).put("description", desc).apply {
        if (enum.isNotEmpty()) put("enum", JSONArray(enum.toList()))
    }

    private fun tool(name: String, desc: String, required: List<String>, vararg props: Pair<String, JSONObject>) = JSONObject()
        .put("name", name).put("description", desc)
        .put("inputSchema", JSONObject().put("type", "object")
            .put("properties", JSONObject().apply { props.forEach { (k, v) -> put(k, v) } })
            .apply { if (required.isNotEmpty()) put("required", JSONArray(required)) })

    private val tabIdP = "tab_id" to prop("string", "Tab id from browser_list_tabs; omit for the active tab")

    private fun toolList(): JSONArray = JSONArray().apply {
        put(tool("browser_list_tabs", "List the browser's tabs (id, title, url, which is active).", emptyList()))
        put(tool("browser_open_url", "Open a URL in the active tab, or in a new tab with new_tab=true. Returns the tab id.", listOf("url"),
            "url" to prop("string", "Address to open (https://… or a search-free host name)"),
            "new_tab" to prop("boolean", "Open in a new tab instead of the active one")))
        put(tool("browser_switch_tab", "Make a tab the active (visible) tab.", listOf("tab_id"), tabIdP))
        put(tool("browser_read_page", "Read the page as an indented accessibility-style tree; elements get refs like ref_12 you can act on.", emptyList(),
            tabIdP,
            "filter" to prop("string", "interactive = only buttons, links and fields; all = everything", "all", "interactive"),
            "ref_id" to prop("string", "Read only the part inside this ref"),
            "depth" to prop("number", "Max tree depth"),
            "max_chars" to prop("number", "Output limit (default 50000)")))
        put(tool("browser_find", "Find elements by words describing them (e.g. 'search box', 'blue login button'). Returns refs, best first.", listOf("query"),
            tabIdP, "query" to prop("string", "What to look for")))
        put(tool("browser_get_page_text", "Get the page's readable text (articles, results).", emptyList(),
            tabIdP,
            "max_chars" to prop("number", "Output limit (default 50000)"),
            "format" to prop("string", "text (default), markdown, or links", "text", "markdown", "links")))
        put(tool("browser_form_input", "Set a form field by ref: type text, pick an option, tick or untick a box.", listOf("ref", "value"),
            tabIdP, "ref" to prop("string", "Element ref, e.g. ref_12"),
            "value" to JSONObject().put("description", "Text, option name, or true/false for checkboxes")))
        put(tool("browser_computer", "Look at and operate the page: screenshot, left_click, double_click, type, key, scroll, scroll_to, wait. " +
            "Click by ref (best) or by coordinate from the latest screenshot.", listOf("action"),
            tabIdP,
            "action" to prop("string", "What to do", "screenshot", "left_click", "double_click", "type", "key", "scroll", "scroll_to", "wait"),
            "ref" to prop("string", "Target element ref for left_click/double_click/scroll_to"),
            "coordinate" to JSONObject().put("type", "array").put("items", JSONObject().put("type", "number")).put("description", "[x, y] pixels in the latest screenshot"),
            "text" to prop("string", "For type: text to insert. For key: key names like Enter, Tab, Escape, ArrowDown, Backspace (space-separated)"),
            "scroll_direction" to prop("string", "For scroll", "up", "down", "left", "right"),
            "scroll_amount" to prop("number", "Scroll steps (default 3)"),
            "duration" to prop("number", "Seconds to wait (max 10)")))
    }

    // ============================ টুল চালানো ============================

    private class Out { val content = JSONArray()
        fun text(s: String) = apply { content.put(JSONObject().put("type", "text").put("text", s)) }
        fun image(b64: String) = apply { content.put(JSONObject().put("type", "image").put("data", b64).put("mimeType", "image/jpeg")) }
        fun json(err: Boolean) = JSONObject().put("content", content).apply { if (err) put("isError", true) } }

    private fun callTool(name: String, a: JSONObject): JSONObject {
        val o = Out()
        return try {
            when (name) {
                "browser_list_tabs" -> listTabs(o)
                "browser_open_url" -> openUrl(o, a)
                "browser_switch_tab" -> { val id = a.optString("tab_id"); val h = host ?: throw ToolError("browser not ready")
                    onMain { h.activate(id) }; o.text("Active tab: $id") }
                "browser_read_page" -> agentText(o, a, "tree", JSONObject().apply {
                    put("filter", a.optString("filter", "all")); a.optString("ref_id").takeIf { it.isNotEmpty() }?.let { put("refId", it) }
                    if (a.has("depth")) put("depth", a.optInt("depth")); if (a.has("max_chars")) put("maxChars", a.optInt("max_chars")) })
                "browser_find" -> agentText(o, a, "find", JSONObject.quote(a.optString("query")))
                "browser_get_page_text" -> agentText(o, a, "pageText", null, listOf(
                    if (a.has("max_chars")) a.optInt("max_chars").toString() else "50000", "false", JSONObject.quote(a.optString("format", "text"))))
                "browser_form_input" -> {
                    val v = a.opt("value"); val vj = if (v is String) JSONObject.quote(v) else (v?.toString() ?: "null")
                    agentText(o, a, "formInput", null, listOf(JSONObject.quote(a.optString("ref")), vj))
                }
                "browser_computer" -> computer(o, a)
                else -> throw ToolError("unknown tool: $name")
            }
            o.json(false)
        } catch (e: ToolError) {
            Out().text(e.message ?: "error").json(true)
        } catch (e: Exception) {
            Out().text("error: ${e.javaClass.simpleName}: ${e.message}").json(true)
        }
    }

    private fun listTabs(o: Out) {
        val h = host ?: throw ToolError("browser not ready")
        val list = onMain { h.snapshot() }
        if (list.isEmpty()) { o.text("(no tabs)"); return }
        o.text(list.joinToString("\n") { "${it.id}${if (it.active) " [active]" else ""}${if (it.sleeping) " [sleeping]" else ""} — ${it.title.take(80)} — ${it.url.take(200)}" })
    }

    private fun openUrl(o: Out, a: JSONObject) {
        var u = a.optString("url").trim()
        if (u.isEmpty()) throw ToolError("url is empty")
        if (!u.contains("://") && !u.startsWith("about:")) u = "https://$u"
        val h = host ?: throw ToolError("browser not ready")
        val id = onMain { h.open(u, a.optBoolean("new_tab", false)) } ?: throw ToolError("could not open the tab")
        Thread.sleep(1200)
        o.text("Opened $u in $id. Use browser_read_page or browser_get_page_text to see it (the page may still be loading).")
    }

    /** ট্যাবের WebView; ঘুমন্ত হলে জাগিয়ে নেয় */
    private fun tabWeb(a: JSONObject, activate: Boolean = false): Pair<String, WebView> {
        val h = host ?: throw ToolError("browser not ready")
        val want = a.optString("tab_id").takeIf { it.isNotEmpty() }
        val snap = onMain { h.snapshot() }
        val t = (if (want == null) snap.firstOrNull { it.active } else snap.firstOrNull { it.id == want })
            ?: throw ToolError(if (want == null) "no active tab" else "no tab $want (see browser_list_tabs)")
        if (activate || t.sleeping) { onMain { h.activate(t.id) }; if (t.sleeping) Thread.sleep(1500) }
        val w = onMain { h.webOf(t.id) } ?: throw ToolError("tab ${t.id} has no page")
        return t.id to w
    }

    // ============================ JS ============================

    private fun evalJs(w: WebView, js: String, timeoutMs: Long = 20000): String {
        val latch = CountDownLatch(1); val out = arrayOfNulls<String>(1)
        main.post {
            try { w.evaluateJavascript(js) { r -> out[0] = r; latch.countDown() } } catch (_: Exception) { latch.countDown() }
        }
        if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) throw ToolError("the page did not answer (still loading or busy)")
        return out[0] ?: "null"
    }

    /** evaluateJavascript-এর ফল (JSON-এ মোড়া স্ট্রিং) → স্ট্রিং */
    private fun unq(raw: String): String = try { JSONArray("[$raw]").optString(0, "") } catch (_: Exception) { raw }

    private fun ensureAgent(w: WebView) {
        val ok = evalJs(w, "(function(){var a=window.__antigemAgent;return !!(a&&a.version===$AGENT_VERSION)})()")
        if (ok == "true") return
        val src = agentSrc ?: throw ToolError("page helper (assets/browser-mcp/page-agent.js) missing in the app")
        evalJs(w, src)
        if (evalJs(w, "(function(){return !!window.__antigemAgent})()") != "true") throw ToolError("could not inject the page helper (this page may block scripts)")
    }

    /** page-agent-এর ফাংশন ডেকে JSON ফল ফেরত; argJs = এক আর্গুমেন্ট (JS লিটারেল), argsList = একাধিক */
    private fun agentCall(w: WebView, fn: String, argJs: Any?, argsList: List<String>? = null): JSONObject {
        ensureAgent(w)
        val args = argsList?.joinToString(",") ?: (argJs?.toString() ?: "")
        val raw = evalJs(w, "(function(){try{return JSON.stringify(window.__antigemAgent.$fn($args))}catch(e){return JSON.stringify({ok:false,error:String(e&&e.message||e)})}})()")
        val s = unq(raw)
        return try { JSONObject(s) } catch (_: Exception) { JSONObject().put("ok", false).put("error", "no answer from the page helper") }
    }

    private fun agentText(o: Out, a: JSONObject, fn: String, argJs: Any?, argsList: List<String>? = null) {
        val (_, w) = tabWeb(a)
        val r = agentCall(w, fn, argJs, argsList)
        if (!r.optBoolean("ok", false)) throw ToolError(r.optString("error", "failed"))
        o.text(r.optString("text", r.toString()))
    }

    // ============================ ক্লিক / টাইপ / কী / স্ক্রিনশট ============================

    private fun tap(w: WebView, x: Float, y: Float, double: Boolean = false) {
        repeat(if (double) 2 else 1) {
            val t = SystemClock.uptimeMillis()
            onMain {
                val d = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0); w.dispatchTouchEvent(d); d.recycle() }
            Thread.sleep(60)
            onMain {
                val t2 = SystemClock.uptimeMillis()
                val u = MotionEvent.obtain(t, t2, MotionEvent.ACTION_UP, x, y, 0); w.dispatchTouchEvent(u); u.recycle() }
            if (double) Thread.sleep(70)
        }
    }

    private val keyMap = mapOf(
        "enter" to KeyEvent.KEYCODE_ENTER, "return" to KeyEvent.KEYCODE_ENTER, "tab" to KeyEvent.KEYCODE_TAB,
        "escape" to KeyEvent.KEYCODE_ESCAPE, "esc" to KeyEvent.KEYCODE_ESCAPE, "backspace" to KeyEvent.KEYCODE_DEL,
        "delete" to KeyEvent.KEYCODE_FORWARD_DEL, "space" to KeyEvent.KEYCODE_SPACE,
        "arrowup" to KeyEvent.KEYCODE_DPAD_UP, "up" to KeyEvent.KEYCODE_DPAD_UP, "arrowdown" to KeyEvent.KEYCODE_DPAD_DOWN, "down" to KeyEvent.KEYCODE_DPAD_DOWN,
        "arrowleft" to KeyEvent.KEYCODE_DPAD_LEFT, "left" to KeyEvent.KEYCODE_DPAD_LEFT, "arrowright" to KeyEvent.KEYCODE_DPAD_RIGHT, "right" to KeyEvent.KEYCODE_DPAD_RIGHT,
        "home" to KeyEvent.KEYCODE_MOVE_HOME, "end" to KeyEvent.KEYCODE_MOVE_END, "pageup" to KeyEvent.KEYCODE_PAGE_UP, "pagedown" to KeyEvent.KEYCODE_PAGE_DOWN,
    )

    private fun pressKey(w: WebView, code: Int, meta: Int = 0) {
        onMain {
            val t = SystemClock.uptimeMillis()
            w.dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0, meta))
            w.dispatchKeyEvent(KeyEvent(t, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, code, 0, meta))
        }
    }

    private fun computer(o: Out, a: JSONObject) {
        val action = a.optString("action")
        when (action) {
            "wait" -> { Thread.sleep((a.optDouble("duration", 1.0).coerceIn(0.0, 10.0) * 1000).toLong()); o.text("Waited."); return }
            "screenshot" -> {
                val (id, w) = tabWeb(a, activate = true)
                Thread.sleep(150)
                shot(o, id, w); return
            }
            "type" -> {
                val (_, w) = tabWeb(a)
                val txt = a.optString("text"); if (txt.isEmpty()) throw ToolError("text is empty")
                val r = agentCall(w, "insertText", JSONObject.quote(txt))
                if (!r.optBoolean("ok", false)) throw ToolError(r.optString("error", "no text field is focused; click the field first"))
                o.text("Typed into ${r.optString("desc")}."); return
            }
            "key" -> {
                val (_, w) = tabWeb(a, activate = true)
                val seq = a.optString("text").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (seq.isEmpty()) throw ToolError("text is empty: name the key(s), e.g. Enter")
                for (k in seq) {
                    val parts = k.split('+'); val last = parts.last().lowercase()
                    var meta = 0
                    parts.dropLast(1).forEach { when (it.lowercase()) { "ctrl", "control" -> meta = meta or KeyEvent.META_CTRL_ON; "shift" -> meta = meta or KeyEvent.META_SHIFT_ON; "alt" -> meta = meta or KeyEvent.META_ALT_ON } }
                    val code = keyMap[last] ?: if (last.length == 1 && last[0].isLetterOrDigit()) KeyEvent.keyCodeFromString("KEYCODE_" + last.uppercase())
                        else throw ToolError("unknown key \"$k\" (use Enter, Tab, Escape, Backspace, ArrowDown, PageDown, ctrl+a …; for text use action=type)")
                    pressKey(w, code, meta); Thread.sleep(40)
                }
                o.text("Pressed ${a.optString("text")}."); return
            }
            "scroll_to" -> {
                val (_, w) = tabWeb(a)
                val r = agentCall(w, "scrollIntoViewRef", JSONObject.quote(a.optString("ref")))
                if (!r.optBoolean("ok", false)) throw ToolError(r.optString("error", "failed"))
                o.text("Scrolled to ${r.optString("desc")}."); return
            }
            "left_click", "double_click" -> {
                val (id, w) = tabWeb(a, activate = true)
                val dbl = action == "double_click"
                val ref = a.optString("ref")
                if (ref.isNotEmpty()) {
                    val r = agentCall(w, "resolve", JSONObject.quote(ref))
                    if (!r.optBoolean("ok", false)) throw ToolError(r.optString("error", "cannot find $ref"))
                    if (r.optBoolean("fileInput", false)) throw ToolError("$ref opens a file picker; file upload is not supported here yet")
                    val vw = r.optDouble("vw", 0.0)
                    val ww = onMain { w.width }
                    if (vw <= 0 || ww <= 0) throw ToolError("page is not visible; try again")
                    val k = ww / vw
                    tap(w, (r.optDouble("x") * k).toFloat(), (r.optDouble("y") * k).toFloat(), dbl)
                    val cov = r.optString("coveredBy")
                    Thread.sleep(400)
                    o.text("Clicked ${r.optString("desc")}." + (if (cov.isNotEmpty()) " Note: it may be covered by $cov." else "") + " Read the page again to see what changed.")
                    return
                }
                val c = a.optJSONArray("coordinate") ?: throw ToolError("give a ref or a coordinate [x, y]")
                val f = frames[id] ?: throw ToolError("take a screenshot of this tab first; coordinates refer to it")
                val ww = onMain { w.width }; val hh = onMain { w.height }
                val x = (c.optDouble(0) * ww / f.shotW).toFloat(); val y = (c.optDouble(1) * hh / f.shotH).toFloat()
                tap(w, x, y, dbl)
                Thread.sleep(400)
                o.text("Clicked at (${c.optInt(0)}, ${c.optInt(1)}). Take a screenshot or read the page to see what changed.")
                return
            }
            "scroll" -> {
                val (id, w) = tabWeb(a, activate = true)
                val dir = a.optString("scroll_direction", "down"); val n = a.optInt("scroll_amount", 3).coerceIn(1, 30)
                val dy = when (dir) { "down" -> 1; "up" -> -1; else -> 0 }; val dx = when (dir) { "right" -> 1; "left" -> -1; else -> 0 }
                val c = a.optJSONArray("coordinate"); val f = frames[id]
                val ww = onMain { w.width }; val hh = onMain { w.height }
                val vx = if (c != null && f != null) c.optDouble(0) * ww / f.shotW else ww / 2.0
                val vy = if (c != null && f != null) c.optDouble(1) * hh / f.shotH else hh / 2.0
                // पেজের CSS px-এ (দৃশ্যমান এলাকার সাপেক্ষে)
                val vp = agentCall(w, "viewport", null)
                val css = if (vp.optDouble("w", 0.0) > 0) vp.optDouble("w") / ww else 1.0
                val step = hh * css / 3.0
                val r = agentCall(w, "scrollAt", null, listOf((vx * css).toString(), (vy * css).toString(), (dx * step * n).toString(), (dy * step * n).toString()))
                if (!r.optBoolean("ok", false)) throw ToolError(r.optString("error", "scroll failed"))
                val sc = r.optString("scrolled")
                o.text(if (sc.isEmpty()) "Nothing scrolled (already at the end?)." else "Scrolled $sc $dir.")
                return
            }
            else -> throw ToolError("unknown action \"$action\"")
        }
    }

    private fun shot(o: Out, id: String, w: WebView) {
        val b64 = onMain {
            val ww = w.width; val hh = w.height
            if (ww <= 0 || hh <= 0) null else {
                val full = Bitmap.createBitmap(ww, hh, Bitmap.Config.ARGB_8888)
                w.draw(Canvas(full))
                val k = minOf(1.0, MAX_SHOT.toDouble() / maxOf(ww, hh))
                val sw = maxOf(1, (ww * k).toInt()); val sh = maxOf(1, (hh * k).toInt())
                val bmp = if (k < 1.0) Bitmap.createScaledBitmap(full, sw, sh, true) else full
                val bos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 70, bos)
                if (bmp !== full) bmp.recycle(); full.recycle()
                frames[id] = Frame(sw, sh)
                Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
            }
        } ?: throw ToolError("the tab is not visible; try browser_switch_tab first")
        val f = frames[id]!!
        o.text("Screenshot of $id (${f.shotW}x${f.shotH}); coordinates for clicks are pixels of this image.")
        o.image(b64)
    }

    // ============================ মেইন থ্রেড ============================

    private fun <T> onMain(timeoutMs: Long = 15000, f: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return f()
        val box = Box<T>(); val latch = CountDownLatch(1)
        main.post { try { box.v = f() } catch (e: Throwable) { box.e = e } finally { latch.countDown() } }
        if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) throw ToolError("the app did not respond in time")
        box.e?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return box.v as T
    }
}
