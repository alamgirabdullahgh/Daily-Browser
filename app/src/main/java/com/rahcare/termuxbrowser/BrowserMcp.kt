package com.rahcare.termuxbrowser

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.view.KeyEvent
import android.view.MotionEvent
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * CLI এজেন্টদের "ব্রাউজারের হাত": MCP টুল দিয়ে অ্যাপের ট্যাব চালায়। পাতা বোঝে assets/browser-mcp/page-agent.js
 * (AntiGem থেকে, GPL-3.0 — licenses/ দেখুন)। ইনকগনিটো, হোম, এজেন্ট-হাব, কমান্ড-ট্যাব ও CLI চ্যাট-পাতা এজেন্টের নাগালের বাইরে।
 */
class BrowserMcp(private val act: Activity, private val host: Host, token: () -> String) {
    /** সব ফাংশন UI থ্রেডে ডাকা হয় */
    interface Host {
        fun tabs(): List<Tab>
        fun current(): Tab?
        fun open(url: String): Tab
        fun show(t: Tab)
        fun close(t: Tab)
    }

    companion object {
        const val PORT = 7691
        private const val AGENT_VERSION = 11
    }

    private class ToolError(message: String) : Exception(message)

    private val server = McpHttp(PORT, token, { toolList() }, { name, args -> run(name, args) })
    private var target: Tab? = null                 // এজেন্ট শেষ যে ট্যাবে কাজ করেছে
    private val shotScale = HashMap<String, Float>() // স্ক্রিনশট পিক্সেল → ভিউ পিক্সেল
    private val agentJs by lazy { act.assets.open("browser-mcp/page-agent.js").bufferedReader().use { it.readText() } }

    fun start() { try { server.start() } catch (_: Exception) {} }
    fun stop() = server.stop()

    // ---------- থ্রেড ----------
    private fun <T> ui(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val done = CountDownLatch(1)
        val result = AtomicReference<Result<T>>()
        act.runOnUiThread { result.set(runCatching(block)); done.countDown() }
        if (!done.await(10, TimeUnit.SECONDS)) throw ToolError("The app did not answer. Is Daily Browser open on screen?")
        return result.get().getOrThrow()
    }

    private fun eval(t: Tab, js: String): String {
        val done = CountDownLatch(1)
        val result = AtomicReference("null")
        ui { t.web.evaluateJavascript(js) { r -> result.set(r ?: "null"); done.countDown() } }
        if (!done.await(10, TimeUnit.SECONDS)) throw ToolError("The page did not answer within 10 s (busy, loading, or a dialog is open).")
        return result.get()
    }

    private fun agent(t: Tab, fn: String, vararg args: Any): JSONObject {
        val list = JSONArray()
        args.forEach { list.put(it) }
        val code = "(function(){try{var a=window.__antigemAgent;if(!a||a.version!==$AGENT_VERSION)return JSON.stringify({missing:true});" +
            "return JSON.stringify(a.$fn.apply(a,$list));}catch(e){return JSON.stringify({ok:false,error:String(e&&e.message||e)});}})()"
        repeat(3) {
            val text = JSONTokener(eval(t, code)).nextValue() as? String
            if (text != null) {
                val o = JSONObject(text)
                if (!o.optBoolean("missing")) {
                    if (!o.optBoolean("ok")) throw ToolError(o.optString("error", "Failed"))
                    return o
                }
            }
            eval(t, agentJs + "\n;true")
            Thread.sleep(150)
        }
        throw ToolError("Could not read this page. It may still be loading; try again or take a screenshot.")
    }

    // ---------- ট্যাব ----------
    private fun id(t: Tab) = "t" + System.identityHashCode(t.web)

    private fun privatePort(u: Uri): Boolean =
        (u.host == "127.0.0.1" || u.host == "localhost" || u.host == "0.0.0.0" || u.host == "[::1]") && u.port in listOf(7681, CliAgents.WEB_PORT, PORT)

    private fun allowed(t: Tab): Boolean {
        if (t.incognito || t.jobKey != null || t.isHome) return false
        val url = t.sleepUrl.ifEmpty { t.url }
        if (url.isEmpty() || url == "about:blank") return true
        val u = Uri.parse(url)
        if (u.scheme != "http" && u.scheme != "https") return false
        return u.host != "appassets.androidplatform.net" && u.host != "termux.home" && !privatePort(u)
    }

    /** tab_id দিলে সেটা, নইলে শেষ ব্যবহৃত বা সামনের ট্যাব; না থাকলে null */
    private fun pick(args: JSONObject): Tab? = ui {
        val want = args.optString("tab_id")
        val all = host.tabs()
        if (want.isNotEmpty()) all.firstOrNull { id(it) == want && allowed(it) } ?: throw ToolError("No tab $want. See browser_list_tabs.")
        else target?.takeIf { it in all && allowed(it) } ?: host.current()?.takeIf { allowed(it) }
    }

    private fun need(args: JSONObject): Tab {
        val t = pick(args) ?: throw ToolError("No tab to work in. Open one with browser_open_url.")
        target = t
        ui { if (t.sleepUrl.isNotEmpty()) host.show(t) }
        return t
    }

    /** ছোঁয়া ও স্ক্রিনশটের জন্য ট্যাবটা পর্দায় থাকা লাগে */
    private fun front(t: Tab) {
        val moved = ui { if (host.current() !== t || t.web.parent == null) { host.show(t); true } else false }
        if (moved) Thread.sleep(400)
        if (ui { t.web.width <= 0 || t.web.height <= 0 }) throw ToolError("The tab is not visible. Bring Daily Browser to the screen.")
    }

    private fun waitLoad(t: Tab) {
        Thread.sleep(500)
        for (i in 0 until 40) {
            if (ui { t.web.progress } >= 100) break
            Thread.sleep(250)
        }
    }

    private fun where(t: Tab) = ui { "tab ${id(t)}: ${t.web.title ?: ""} — ${t.web.url ?: t.url}" }

    // ---------- টুল ----------
    private fun text(s: String, error: Boolean = false): JSONObject {
        val o = JSONObject().put("content", JSONArray().put(JSONObject().put("type", "text").put("text", s)))
        if (error) o.put("isError", true)
        return o
    }

    @Synchronized
    private fun run(name: String, a: JSONObject): JSONObject = try {
        // কাজ চলাকালে CLI চ্যাট-ট্যাব যেন ঘুমিয়ে সংযোগ না হারায়
        ui { host.tabs().filter { it.url.startsWith("http://127.0.0.1:${CliAgents.WEB_PORT}/") }.forEach { it.busyUntil = System.currentTimeMillis() + 10 * 60000L } }
        when (name) {
            "browser_list_tabs" -> text(ui {
                host.tabs().filter { allowed(it) }.joinToString("\n") { "${id(it)}${if (it === host.current()) " (on screen)" else ""}: ${it.title} — ${it.sleepUrl.ifEmpty { it.url }}" }
            }.ifEmpty { "No tabs available. Open one with browser_open_url." })
            "browser_open_url" -> open(a)
            "browser_switch_tab" -> need(a).let { front(it); text(where(it)) }
            "browser_close_tab" -> {
                if (a.optString("tab_id").isEmpty()) throw ToolError("tab_id is required")
                val t = need(a); ui { host.close(t) }; target = null; text("Closed")
            }
            "browser_read_page" -> text(agent(need(a), "tree", JSONObject().put("filter", a.optString("filter", "all")).put("maxChars", a.optInt("max_chars", 30000))).optString("text"))
            "browser_find" -> text(agent(need(a), "find", a.getString("query")).optString("text"))
            "browser_get_page_text" -> text(agent(need(a), "pageText", a.optInt("max_chars", 30000), false, "text").optString("text"))
            "browser_click" -> click(a)
            "browser_form_input" -> need(a).let { text(agent(it, "formInput", a.getString("ref"), a.get("value")).optString("text")) }
            "browser_type" -> need(a).let { text("Typed into " + agent(it, "insertText", a.getString("text")).optString("desc")) }
            "browser_press_key" -> key(a)
            "browser_scroll" -> {
                val t = need(a)
                val sign = if (a.optString("direction", "down") == "up") -1 else 1
                eval(t, "window.scrollBy(0, $sign * Math.round(innerHeight * 0.8))")
                Thread.sleep(300); text("Scrolled")
            }
            "browser_screenshot" -> screenshot(need(a))
            else -> text("Unknown tool: $name", true)
        }
    } catch (e: Exception) {
        text(e.message ?: e.javaClass.simpleName, true)
    }

    private fun open(a: JSONObject): JSONObject {
        var url = a.getString("url").trim()
        if (!url.contains("://")) url = if (url.contains('.') && !url.contains(' ')) "https://$url" else "https://www.google.com/search?q=" + Uri.encode(url)
        val u = Uri.parse(url)
        if ((u.scheme != "http" && u.scheme != "https") || privatePort(u) || u.host == "termux.home" || u.host == "appassets.androidplatform.net")
            throw ToolError("This address is not available to agents.")
        val old = if (a.optBoolean("new_tab")) null else pick(a)
        val t = if (old != null) { ui { old.sleepUrl = ""; old.web.loadUrl(url) }; old } else ui { host.open(url) }
        target = t
        front(t); waitLoad(t)
        return text(where(t))
    }

    private fun click(a: JSONObject): JSONObject {
        val t = need(a)
        front(t)
        var note = ""
        val x: Float
        val y: Float
        if (a.has("ref")) {
            val r = agent(t, "resolve", a.getString("ref"), true)
            Thread.sleep(200)
            val w = ui { t.web.width }
            val k = w / r.getDouble("vw")
            x = (r.getDouble("x") * k).toFloat()
            y = (r.getDouble("y") * k).toFloat()
            note = r.optString("desc")
            if (r.optString("coveredBy").isNotEmpty()) note += " (covered by ${r.optString("coveredBy")})"
        } else {
            if (!a.has("x") || !a.has("y")) throw ToolError("Give ref, or x and y from the latest screenshot.")
            val s = shotScale[id(t)] ?: throw ToolError("Take a screenshot of this tab first.")
            x = a.getDouble("x").toFloat() * s
            y = a.getDouble("y").toFloat() * s
        }
        if (ui { x < 0 || y < 0 || x >= t.web.width || y >= t.web.height }) throw ToolError("That point is outside the visible page.")
        val down = SystemClock.uptimeMillis()
        fun touch(action: Int) = ui {
            val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
            t.web.dispatchTouchEvent(e)
            e.recycle()
        }
        touch(MotionEvent.ACTION_DOWN)
        Thread.sleep(60)
        touch(MotionEvent.ACTION_UP)
        waitLoad(t)
        return text("Clicked $note\n" + where(t))
    }

    private fun key(a: JSONObject): JSONObject {
        val t = need(a)
        front(t)
        val code = when (a.getString("key")) {
            "Enter" -> KeyEvent.KEYCODE_ENTER
            "Tab" -> KeyEvent.KEYCODE_TAB
            "Escape" -> KeyEvent.KEYCODE_ESCAPE
            "Backspace" -> KeyEvent.KEYCODE_DEL
            "ArrowUp" -> KeyEvent.KEYCODE_DPAD_UP
            "ArrowDown" -> KeyEvent.KEYCODE_DPAD_DOWN
            "back" -> { ui { if (t.web.canGoBack()) t.web.goBack() }; waitLoad(t); return text(where(t)) }
            else -> throw ToolError("Unsupported key")
        }
        ui {
            t.web.requestFocus()
            t.web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            t.web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
        waitLoad(t)
        return text(where(t))
    }

    private fun screenshot(t: Tab): JSONObject {
        front(t)
        val data = ui {
            val w: WebView = t.web
            val scale = minOf(1f, 1280f / maxOf(w.width, w.height))
            val b = Bitmap.createBitmap(maxOf(1, (w.width * scale).toInt()), maxOf(1, (w.height * scale).toInt()), Bitmap.Config.RGB_565)
            val c = Canvas(b)
            c.drawColor(Color.WHITE)
            c.scale(scale, scale)
            c.translate(-w.scrollX.toFloat(), -w.scrollY.toFloat())
            w.draw(c)
            shotScale[id(t)] = 1f / scale
            val out = ByteArrayOutputStream()
            b.compress(Bitmap.CompressFormat.JPEG, 70, out)
            b.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
        return JSONObject().put("content", JSONArray().put(JSONObject().put("type", "image").put("data", data).put("mimeType", "image/jpeg")))
    }

    private fun toolList(): JSONArray {
        val list = JSONArray()
        fun tool(name: String, about: String, required: List<String>, vararg props: Pair<String, String>) {
            val p = JSONObject().put("tab_id", JSONObject().put("type", "string").put("description", "Tab id; omit for the current one"))
            props.forEach { (k, type) -> p.put(k, JSONObject().put("type", type)) }
            val schema = JSONObject().put("type", "object").put("properties", p)
            if (required.isNotEmpty()) { val r = JSONArray(); required.forEach { r.put(it) }; schema.put("required", r) }
            list.put(JSONObject().put("name", name).put("description", about).put("inputSchema", schema))
        }
        tool("browser_list_tabs", "List open browser tabs.", emptyList())
        tool("browser_open_url", "Open a URL (or search words) and wait for it to load.", listOf("url"), "url" to "string", "new_tab" to "boolean")
        tool("browser_switch_tab", "Bring a tab to the screen.", listOf("tab_id"))
        tool("browser_close_tab", "Close a tab.", listOf("tab_id"))
        tool("browser_read_page", "Page elements as a tree with refs. filter: all or interactive.", emptyList(), "filter" to "string", "max_chars" to "integer")
        tool("browser_find", "Find elements by words, e.g. 'search box'. Returns refs.", listOf("query"), "query" to "string")
        tool("browser_get_page_text", "Main text of the page.", emptyList(), "max_chars" to "integer")
        tool("browser_click", "Tap an element by ref, or at x,y of the latest screenshot.", emptyList(), "ref" to "string", "x" to "number", "y" to "number")
        tool("browser_form_input", "Set a field, select or checkbox by ref.", listOf("ref", "value"), "ref" to "string", "value" to "string")
        tool("browser_type", "Type text into the focused field.", listOf("text"), "text" to "string")
        tool("browser_press_key", "Press Enter, Tab, Escape, Backspace, ArrowUp, ArrowDown, or back (history).", listOf("key"), "key" to "string")
        tool("browser_scroll", "Scroll the page: direction up or down.", emptyList(), "direction" to "string")
        tool("browser_screenshot", "Image of the visible page.", emptyList())
        return list
    }
}
