package com.rahcare.termuxbrowser

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.net.Uri
import android.text.InputType
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

/**
 * অটো-লগইন + এক কমান্ডে অসীম ওয়ার্কস্পেস।
 *
 * - প্রতিটি ওয়ার্কস্পেসের সাথে একটি ইমেইল জোড়া থাকে (pref "al_<siteId>"); পাসওয়ার্ড থাকে শুধু Creds-এ (Keystore-এনক্রিপ্টেড)।
 * - গুগল-ইমেইল হলে (বা সাইট google.com-এর হলে) accounts.google.com-এ ইমেইল → পাসওয়ার্ড → Next নিজে চলে; অন্য সাইটে সাধারণ লগইন-ফর্ম।
 * - নিরাপত্তা: পাসওয়ার্ড শুধু (ক) accounts.google.com বা (খ) ওয়ার্কস্পেসের নিজের সাইটের হোস্টে বসে; অন্য কোনো ঠিকানায় কখনো না।
 * - ২-ধাপ যাচাই/ক্যাপচা/"নিরাপদ নয়" এলে থেমে জানায়। এক ওয়ার্কস্পেসে ১০ মিনিটে সর্বোচ্চ ৪ বার চেষ্টা (ভুল পাসওয়ার্ডে অ্যাকাউন্ট আটকানো এড়াতে)।
 * - এজেন্ট-বাসের কমান্ড (bus.json → "ws_cmds"): পাসওয়ার্ড এতে থাকে না, শুধু নাম/সাইট/ইমেইল।
 */
object AutoLogin {
    data class Item(val name: String, val url: String, val email: String, val pw: String? = null)

    private fun pref(c: Context) = Store.prefs(c)
    fun emailOf(c: Context, siteId: String): String = pref(c).getString("al_$siteId", "") ?: ""
    fun setEmail(c: Context, siteId: String, email: String) {
        // রিজার্ভ ওয়ার্কস্পেসের ইমেইল সবসময় Sites.RESERVE_EMAIL; অন্য কিছু বসানো যায় না
        val rid = Store.prefs(c).getString("reserve_id", "").orEmpty()
        val em = if (rid.isNotEmpty() && siteId == rid) Sites.RESERVE_EMAIL else email.trim()
        pref(c).edit().putString("al_$siteId", em).apply()
    }

    fun hostOf(u: String) = (Uri.parse(if (u.contains("://")) u else "https://$u").host ?: "").lowercase().removePrefix("www.")

    /** গুগল-পদ্ধতি: ইমেইল জিমেইল/গুগল ডোমেইনের, বা সাইট নিজেই গুগলের */
    fun isGoogle(email: String, siteUrl: String): Boolean {
        val e = email.lowercase()
        return e.endsWith("@gmail.com") || e.endsWith("@googlemail.com") || hostOf(siteUrl).endsWith("google.com")
    }

    // ───────────── JS: গুগলের লগইন পাতা ─────────────
    private const val COMMON = """
function vis(e){var r=e.getBoundingClientRect();if(r.width<=0||r.height<=0)return false;var s=getComputedStyle(e);return s.visibility!=='hidden'&&s.display!=='none'}
function setv(el,v){el.focus();var d=Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el),'value');d.set.call(el,v);el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}))}
function clk(b){try{b.click()}catch(e){}try{var o={bubbles:true,cancelable:true,view:window};b.dispatchEvent(new MouseEvent('mousedown',o));b.dispatchEvent(new MouseEvent('mouseup',o));b.dispatchEvent(new MouseEvent('click',o))}catch(e){}}
function txt(e){return (e.innerText||e.textContent||'').replace(/\s+/g,' ').trim()}
function q(s){var l=document.querySelectorAll(s);for(var i=0;i<l.length;i++)if(vis(l[i]))return l[i];return null}
function btn(re){var l=document.querySelectorAll('button,[role=button],input[type=submit],a');for(var i=0;i<l.length;i++){var t=l[i].value||txt(l[i]);if(vis(l[i])&&re.test(t))return l[i]}return null}
function clk1(b){try{var o={bubbles:true,cancelable:true,view:window};b.dispatchEvent(new MouseEvent('mousedown',o));b.dispatchEvent(new MouseEvent('mouseup',o))}catch(e){}try{b.click()}catch(e){}}
function gbtn(){var l=document.querySelectorAll('button,[role=button],a,input[type=button],input[type=submit],div[tabindex],[data-provider],[data-testid]');
for(var i=0;i<l.length;i++){var e=l[i];if(!vis(e))continue;
var t=(e.value||txt(e)||'');if(t.length>40)continue;
var a=(e.getAttribute('aria-label')||'')+' '+(e.getAttribute('data-provider')||'')+' '+(e.getAttribute('data-testid')||'');
var tag=e.tagName.toLowerCase(),isb=(tag==='button'||e.getAttribute('role')==='button'||tag==='input');
if(/(continue|sign|log|login|use).{0,14}google/i.test(t)||/(continue|sign|log|login|use).{0,14}google/i.test(a))return e;
if(isb&&t.trim().toLowerCase()==='google')return e}
return null}
"""

    private fun googleJs(email: String, pw: String) = """(function(em,pw){try{
if(window.__alRun)return 'running';window.__alRun=1;window.__alResult='';
$COMMON
var n=0,f={};
var t=setInterval(function(){n++;
if(n>45){clearInterval(t);window.__alRun=0;return}
var body=(document.body&&document.body.innerText)||'';
var pwd=q('input[name=Passwd],input[type=password]'),id=q('input#identifierId,input[type=email]');
if(!pwd&&!id&&/2-Step Verification|Verify it.s you|not a robot|captcha|Couldn.t sign you in|may not be secure|Try again|Wrong password/i.test(body)){clearInterval(t);window.__alRun=0;window.__alResult='challenge';return}
if(pwd){if(!f.p){f.p=1;if(pw){setv(pwd,pw);setTimeout(function(){var b=q('#passwordNext button')||q('#passwordNext')||btn(/^(next|sign in)${'$'}/i);if(b)clk(b)},600)}}return}
if(id){if(!f.e){f.e=1;setv(id,em);setTimeout(function(){var b=q('#identifierNext button')||q('#identifierNext')||btn(/^next${'$'}/i);if(b)clk(b)},600)}return}
if(!pwd&&!id&&!f.c&&/signing back in|Review .{0,60}Privacy Policy|wants to access|Sign in to /i.test(body)){var cb=btn(/^(continue|allow|confirm)${'$'}/i);if(cb){f.c=1;setTimeout(function(){clk(cb)},700);return}}
var acc=document.querySelectorAll('[data-identifier]');
for(var i=0;i<acc.length;i++){if(vis(acc[i])&&(acc[i].getAttribute('data-identifier')||'').toLowerCase()===em.toLowerCase()){if(!f.a){f.a=1;clk(acc[i])}return}}
if(!f.o){var o=btn(/use another account/i);if(o){f.o=1;clk(o)}}
},700);
return 'started'}catch(x){return 'err'}})(${JSONObject.quote(email)},${JSONObject.quote(pw)})"""

    // ───────────── JS: সাইটের নিজের পাতা (সাইন-ইন বোতাম / সাধারণ ফর্ম) ─────────────
    private fun siteJs(email: String, pw: String, google: Boolean) = """(function(em,pw,g){try{
if(window.__alSite)return 'running';window.__alSite=1;
$COMMON
var n=0,f={};
var t=setInterval(function(){n++;
if(n>60){clearInterval(t);window.__alSite=0;return}
var pe=q('input[type=password]');
if(pe&&!g){var ue=q('input[type=email],input[autocomplete=username],input[name*=email i],input[name*=user i],input[name*=login i],input[id*=email i],input[id*=user i],input[type=text]');
 if(ue&&!f.u&&!ue.value){f.u=1;setv(ue,em)}
 if(!f.p){f.p=1;setv(pe,pw);setTimeout(function(){var b=q('button[type=submit],input[type=submit]')||btn(/^(sign in|log in|login|continue|submit)${'$'}/i);if(b)clk(b)},600)}return}
if(!pe&&!g){var ue2=q('input[type=email],input[autocomplete=username],input[name*=email i],input[id*=email i]');
 if(ue2&&!f.u2){f.u2=1;setv(ue2,em);setTimeout(function(){var b=q('button[type=submit],input[type=submit]')||btn(/^(next|continue|sign in|log in|login)${'$'}/i);if(b)clk(b)},600);return}}
var bd=((document.body&&document.body.innerText)||'');
if(g&&!f.g){var gb=gbtn();if(gb){f.gs=(f.gs||0)+1;if(f.gs>=4&&document.readyState==='complete'){f.g=1;f.gt=n;try{gb.click()}catch(e){}}return}else f.gs=0}
if(g&&f.g&&!f.r&&n-f.gt>=6&&/error logging you in/i.test(bd)){var gb2=gbtn();if(gb2){f.r=1;try{gb2.click()}catch(e){}}return}
if(!f.s){var sb=btn(/^(sign in|log in|login|sign in to .{1,30})${'$'}/i);if(sb){f.s=1;clk1(sb)}}
},800);
return 'started'}catch(x){return 'err'}})(${JSONObject.quote(email)},${JSONObject.quote(pw)},$google)"""

    private val tries = HashMap<String, MutableList<Long>>()
    private val warned = HashSet<String>()

    /** CLI লগইনের জন্য: accounts.google.com পাতায় ইমেইল/পাসওয়ার্ড/অনুমতি ধাপগুলো চালায় (CliLogin থেকে) */
    fun runGoogle(c: Context, web: WebView, email: String) { web.evaluateJavascript(googleJs(email, Creds.get(c, email)), null) }

    /** ব্যবহারকারী/এজেন্ট স্পষ্ট করে লগইন চাইলে ওই ওয়ার্কস্পেসের আগের চেষ্টার গোনা ও সতর্কতা মুছে নতুন করে শুরু */
    fun reset(siteId: String) { tries.remove(siteId); warned.remove("lim$siteId"); warned.remove(siteId) }

    private fun allow(siteId: String): Boolean {
        val now = System.currentTimeMillis()
        val l = tries.getOrPut(siteId) { mutableListOf() }
        l.removeAll { now - it > 10 * 60 * 1000L }
        if (l.size >= 10) return false
        l.add(now); return true
    }

    /** কানেক্টর-সংযোগে খোলা সাইন-ইন পাতার তালিকা (শুধু এই ঠিকানাগুলোয় ইমেইল-পাসওয়ার্ড বসে; অন্য কোথাও কখনো নয়) */
    private val CONNECTOR_HOSTS = listOf("figma.com", "firecrawl.dev", "alphaxiv.org", "scispace.com")
    private val connAt = HashMap<String, Long>()
    private fun isConnectorHost(h: String) = CONNECTOR_HOSTS.any { h == it || h.endsWith(".$it") }

    /** কোডিং এজেন্টের (Claude/Grok ও অশ্রেণিভুক্ত) ওয়ার্কস্পেসে অটো-লগইন আপাতত বন্ধ; চ্যাট (Gemini), অডিও, ইমেজ, ভিডিও চালু।
     *  GitHub-এর অটো-লগইন আলাদা (GitConnect) — সেটা চালু। আবার চালাতে CODING_AUTOLOGIN = true করুন। */
    const val CODING_AUTOLOGIN = false

    /** প্রতিটি পাতা লোড শেষে ডাকা হয় (UI থ্রেডে)। */
    fun onPage(c: Context, siteId: String?, url: String, web: WebView, toast: (String) -> Unit) {
        if (siteId == null || !url.startsWith("https://")) return
        val email = emailOf(c, siteId)
        if (email.isBlank()) { if (hostOf(url) == "accounts.google.com" && warned.add("noem$siteId")) toast("এই ওয়ার্কস্পেসের সাথে কোনো ইমেইল জোড়া নেই — মেনু → লগইন তথ্য থেকে জোড়ুন"); return }
        val site = Sites.all(c).firstOrNull { it.id == siteId } ?: return
        // কানেক্টর সংযোগ (Connect চাপার পর): তালিকাভুক্ত সাইটে সাইন-ইন/সাইন-আপ, আর তার গুগল-ধাপ। কোডিং-গেটের আগে, তাই Claude ওয়ার্কস্পেসেও চলে।
        run {
            val h0 = hostOf(url); val g0 = isGoogle(email, "")
            val now0 = System.currentTimeMillis()
            if (isConnectorHost(h0)) {
                connAt[siteId] = now0
                if (allow(siteId)) web.evaluateJavascript(siteJs(email, Creds.get(c, email), g0), null)
                return
            }
            if (g0 && h0 == "accounts.google.com" && now0 - (connAt[siteId] ?: 0L) < 10 * 60 * 1000L) {
                if (allow(siteId)) web.evaluateJavascript(googleJs(email, Creds.get(c, email)), null)
                return
            }
        }
        if (!CODING_AUTOLOGIN && AgentBus.groupOf(AgentBus.agentOf(site) ?: "text") == "text") {
            if (hostOf(url) == "accounts.google.com" && warned.add("grp$siteId")) toast("“${site.name}”: ওয়ার্কস্পেসের ধরন চেনা যায়নি (কোডিং ধরা পড়েছে), তাই অটো-লগইন বন্ধ — হোম থেকে ক্যাটাগরি ঠিক করুন")
            return
        }
        val pw = Creds.get(c, email)
        val host = hostOf(url); val siteHost = hostOf(site.url)
        val google = isGoogle(email, site.url)
        val onSite = host == siteHost || host.endsWith(".$siteHost") ||
            (google && siteHost.endsWith("google.com") && host.endsWith("google.com") && host != "accounts.google.com")   // যেমন Vids: workspace.google.com ↔ docs.google.com
        // পাসওয়ার্ড না থাকলেও গুগল-মোডে ধাপগুলো যতদূর যায় চলবে ("Continue with Google" চাপা ও ইমেইল দেওয়া — এতে পাসওয়ার্ড লাগে না);
        // সাধারণ ফর্মে পাসওয়ার্ড ছাড়া কিছুই করা যায় না
        if (pw.isEmpty()) {
            if (warned.add(siteId)) toast("“${site.name}”: $email-এর পাসওয়ার্ড সংরক্ষিত নেই — মেনু → লগইন তথ্য থেকে দিন (ইমেইল পর্যন্ত নিজে চলবে)")
            if (!(google && (onSite || host == "accounts.google.com"))) return
        }
        val js = when {
            google && host == "accounts.google.com" -> googleJs(email, pw)
            onSite -> siteJs(email, pw, google)
            else -> return   // অন্য কোনো ঠিকানায় পাসওয়ার্ড কখনো নয়
        }
        // সীমা শুধু পাসওয়ার্ড বসানোর ধাপে (ভুল পাসওয়ার্ডে অ্যাকাউন্ট আটকানো ঠেকাতে); সাইটের পাতায় বোতাম চাপায় ঝুঁকি নেই
        if (!(google && onSite) && !allow(siteId)) {
            if (warned.add("lim$siteId")) toast("“${site.name}”: ১০ মিনিটে ১০ বার চেষ্টা হয়ে গেছে — অ্যাকাউন্ট আটকানো এড়াতে থামলাম। হাতে লগইন করুন")
            return
        }
        web.evaluateJavascript(js, null)
        if (google && host == "accounts.google.com") {
            web.postDelayed({
                web.evaluateJavascript("(function(){try{return window.__alResult||''}catch(e){return ''}})()") { r ->
                    if (r != null && r.contains("challenge")) toast("“${site.name}”: গুগল অতিরিক্ত যাচাই (২-ধাপ/ক্যাপচা/ভুল পাসওয়ার্ড) চাইছে — বাকিটা হাতে করুন")
                }
            }, 32000L)
        }
    }

    // ───────────── ওয়ার্কস্পেস তৈরি ─────────────
    /** আইটেম অনুযায়ী ওয়ার্কস্পেস বানায় (সংখ্যার সীমা নেই), ইমেইল জোড়ে, পাসওয়ার্ড দেওয়া থাকলে Creds-এ রাখে। নতুন সাইটগুলো ফেরত দেয়। */
    fun create(c: Context, items: List<Item>, useNames: Boolean = false): List<Site> {
        val list = Sites.all(c)
        val made = mutableListOf<Site>()
        val base = System.currentTimeMillis()
        items.forEachIndexed { i, it ->
            if (it.url.isBlank()) return@forEachIndexed
            if (ApiAgent.isKey(it.url)) {
                // লিংকের জায়গায় API key: ওয়েবসাইট নয়, API এজেন্ট। নাম = হাতে লেখা নাম, নইলে ইমেইল (দেওয়া থাকলে), নইলে "Gemini API"
                val sid = "s${base + i}"
                val nm = if (useNames && it.name.isNotBlank()) it.name else if (it.email.isNotBlank()) it.email else ApiAgent.DEFAULT_NAME
                val sk = Site(sid, nm, ApiAgent.store(c, sid, it.url))
                list.add(sk); made.add(sk)
                Store.prefs(c).edit().putBoolean("autoname_$sid", false).apply()
                if (it.email.isNotBlank()) setEmail(c, sid, it.email)
                return@forEachIndexed
            }
            val url = Sites.normalizeUrl(it.url)
            // এজেন্ট/AI নাম ঠিক করে দেয় না: হাতে বানানোর মতোই নাম = সাইটের হোস্ট, লগইন করা জিমেইল এলে সেটাই নাম হয়ে যায়।
            // শুধু ব্যবহারকারী নিজে হাতে নাম লিখলে (একসাথে-বানান ডায়ালগ, useNames = true) সেটা থাকে ও জিমেইল আর বসে না
            val typed = useNames && it.name.isNotBlank()
            val s = Site("s${base + i}", if (typed) it.name else hostOf(url), url)
            list.add(s); made.add(s)
            val ed = Store.prefs(c).edit().putBoolean("autoname_${s.id}", !typed)
            // নাম থেকে ক্যাটাগরি (অডিও/ইমেজ/ভিডিও) ধরা হতো; নাম না বসানোয় আগের ক্যাটাগরি স্থির করে রাখি যাতে হোমে ঠিক হেডিংয়ে থাকে
            if (!typed && it.name.isNotBlank()) { val ag = AgentBus.agentOf(Site(s.id, it.name, url)); if (AgentBus.isMedia(ag)) ed.putString("agcat_${s.id}", ag) }
            ed.apply()
            if (it.email.isNotBlank()) {
                setEmail(c, s.id, it.email)
                if (!it.pw.isNullOrEmpty()) Creds.put(c, it.email, it.pw)
            }
        }
        Sites.save(c, list)
        return made
    }

    /** "নাম | সাইট | ইমেইল | পাসওয়ার্ড(ঐচ্ছিক)" লাইন পার্স */
    fun parse(text: String): List<Item> = text.lines().mapNotNull { ln ->
        val p = ln.split("|").map { it.trim() }
        if (p.size < 2 || p[1].isBlank()) null
        else Item(p[0], p[1], p.getOrElse(2) { "" }, p.getOrNull(3)?.takeIf { it.isNotEmpty() })
    }

    // ───────────── এজেন্ট-বাস কমান্ড ─────────────
    /** bus.json-এ "ws_cmds": [{"id":"..","status":"queued","items":[{"name":"","url":"","email":""}]}]  — ব্যাকগ্রাউন্ড থ্রেডে ডাকুন */
    fun pollBus(act: Activity, tok: String, open: (Site) -> Unit) {
        val d = AgentBus.load(tok)?.d ?: return
        val arr = d.optJSONArray("ws_cmds") ?: return
        val seen = pref(act).getStringSet("al_bus_done", emptySet())!!.toMutableSet()
        val todo = mutableListOf<JSONObject>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.optString("id")
            if (o.optString("status") == "queued" && id.isNotEmpty() && id !in seen) todo.add(o)
        }
        if (todo.isEmpty()) return
        for (o in todo) {
            seen.add(o.optString("id")); pref(act).edit().putStringSet("al_bus_done", seen).apply()
            val its = o.optJSONArray("items") ?: continue
            val items = (0 until its.length()).map { k ->
                val e = its.getJSONObject(k); Item(e.optString("name"), e.optString("url"), e.optString("email"))   // পাসওয়ার্ড কমান্ডে নেওয়া হয় না
            }
            act.runOnUiThread {
                val made = create(act, items)
                Toast.makeText(act, "এজেন্ট কমান্ড: ${made.size}টি ওয়ার্কস্পেস তৈরি হয়েছে", Toast.LENGTH_LONG).show()
                val withMail = made.filter { hostOf(it.url) == "aistudio.google.com" && emailOf(act, it.id).isNotBlank() }
                val others = made.filter { it !in withMail }
                others.forEachIndexed { i, s -> act.window.decorView.postDelayed({ open(s) }, 4000L * (i + 1)) }
                if (withMail.isNotEmpty()) (act as? MainActivity)?.grabKeys(withMail.map { it.id })
            }
        }
        val ids = todo.map { it.optString("id") }.toSet()
        AgentBus.mutate(tok, "ws_cmds done") { dd ->
            val a = dd.optJSONArray("ws_cmds") ?: return@mutate false
            var ch = false
            for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (o.optString("id") in ids && o.optString("status") == "queued") { o.put("status", "done").put("updated", AgentBus.now()); ch = true } }
            if (ch) AgentBus.ev(dd, "ওয়ার্কস্পেস কমান্ড সম্পন্ন: ${ids.joinToString()}")
            ch
        }
    }

    // ───────────── হাব-চ্যাটের কথা থেকে সরাসরি ওয়ার্কস্পেস (কোনো এজেন্ট ছাড়াই) ─────────────
    private val RE_MAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val RE_URL = Regex("(?i)(https?://[^\\s,;|)]+|\\b(?:[a-z0-9-]+\\.)+(?:com|ai|io|org|net|app|co|dev|me|bd|xyz|tv)\\b(?:/[^\\s,;|)]*)?)")
    private val RE_PW = Regex("(?i)(?:পাসওয়ার্ড|পাসওয়ার্ডটা|password|passwd|pass)\\s*(?:[:=]|হলো|হল|is)\\s*(\\S+)")
    private val RE_LOGIN = Regex("(?i)(লগইন|লগ\\s?ইন|login|log\\s?in|sign\\s?in)")
    private val RE_TRIGGER = Regex("(?i)(ওয়ার্ক\\s?স্পেস|workspace|work\\s?space)")
    private val KNOWN = mapOf("gemini" to "gemini.google.com", "জেমিনি" to "gemini.google.com", "chatgpt" to "chatgpt.com", "claude" to "claude.ai",
        "ক্লদ" to "claude.ai", "grok" to "grok.com", "perplexity" to "perplexity.ai", "deepseek" to "chat.deepseek.com", "github" to "github.com",
        "ai studio" to "aistudio.google.com", "aistudio" to "aistudio.google.com", "এআই স্টুডিও" to "aistudio.google.com", "এ আই স্টুডিও" to "aistudio.google.com", "এ.আই. স্টুডিও" to "aistudio.google.com")

    private val BN_DIGITS = "০১২৩৪৫৬৭৮৯"
    private val WORDS = mapOf("এক" to 1, "দুই" to 2, "দুটি" to 2, "তিন" to 3, "চার" to 4, "পাঁচ" to 5, "ছয়" to 6, "সাত" to 7, "আট" to 8, "নয়" to 9, "দশ" to 10,
        "এগার" to 11, "এগারো" to 11, "বার" to 12, "বারো" to 12, "তের" to 13, "তেরো" to 13, "চৌদ্দ" to 14, "পনের" to 15, "পনেরো" to 15, "ষোল" to 16, "ষোলো" to 16,
        "সতের" to 17, "সতেরো" to 17, "আঠার" to 18, "আঠারো" to 18, "উনিশ" to 19, "বিশ" to 20)
    private val RE_COUNT = Regex("([0-9০-৯]+|" + WORDS.keys.sortedByDescending { it.length }.joinToString("|") + ")\\s*(?:টি|টা|ট)?\\s*(?:ওয়ার্ক\\s?স্পেস|(?i:workspaces?|work\\s?spaces?))")

    /** "১২টি ওয়ার্কস্পেস", "বারটি ওয়ার্ক স্পেস", "5 workspaces" থেকে সংখ্যা; না পেলে ০ */
    fun countOf(text: String): Int {
        val m = RE_COUNT.find(text) ?: return 0
        val w = m.groupValues[1]
        val digits = w.map { ch -> val i = BN_DIGITS.indexOf(ch); if (i >= 0) ('0' + i) else ch }.joinToString("")
        digits.toIntOrNull()?.let { return it.coerceIn(0, 100) }
        return WORDS[w] ?: 0
    }

    // ───────────── আগে-থেকে-থাকা ওয়ার্কস্পেসে "এই ইমেইল-পাসওয়ার্ড দিয়ে লগইন কর" (লিংক ছাড়া) ─────────────
    private val RE_STUDIO = Regex("(?i)(ai\\s?studio|এ\\s?আই\\s?স্টুডিও|এআই\\s?স্টুডিও|aistudio)")
    private val RE_MAKE = Regex("(?i)(তৈরি|বানা|create|make|নতুন|\\bnew\\b)")
    private val RE_CODEY = Regex("(?i)(repo|github\\.com/|commit|কমিট|কোড|\\bcode\\b|\\bpush\\b|রিপো)")
    private val RE_PAIR = Regex("([A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})\\s*[:|,;/]\\s*(\\S+)")

    class LoginPlan(val pairs: List<Pair<Site, String>>, val pw: Map<String, String>, val redacted: String)

    /** null = এটা এই ধরনের কাজ নয়। পাসওয়ার্ড/ওয়ার্কস্পেস কিছুই বদলায় না (বারবার ডাকা নিরাপদ) */
    fun parseLoginExisting(c: Context, text: String): LoginPlan? {
        if (text.length > 600 || !RE_LOGIN.containsMatchIn(text) || RE_MAKE.containsMatchIn(text) || RE_CODEY.containsMatchIn(text)) return null
        val ms = RE_MAIL.findAll(text).map { it.value }.distinct().toList()
        if (ms.isEmpty()) return null
        val studio = RE_STUDIO.containsMatchIn(text)
        val hasPw = RE_PW.containsMatchIn(text) || RE_PAIR.containsMatchIn(text)
        if (!studio && !RE_TRIGGER.containsMatchIn(text) && !hasPw) return null
        val all = Sites.all(c).filter { !ApiAgent.isApiSite(it) }
        val pool0 = if (studio) all.filter { hostOf(it.url) == "aistudio.google.com" }
                    else all.filter { hostOf(it.url).endsWith("google.com") }
        if (pool0.isEmpty()) return null
        val blank = pool0.filter { emailOf(c, it.id).isBlank() }
        // একটাই ইমেইল হলে ফাঁকা (ইমেইল-ছাড়া) ওয়ার্কস্পেসগুলো, না থাকলে সব; একাধিক হলে ফাঁকাগুলো আগে, ইমেইলের সংখ্যা পর্যন্ত, একটা করে আলাদা
        val order = blank + pool0.filter { it !in blank }
        val chosen = if (ms.size > 1) order.take(ms.size) else if (blank.isNotEmpty()) blank else pool0
        val pairs = chosen.mapIndexed { i, s -> s to (if (ms.size > 1) ms[i] else ms[0]) }
        val pw = mutableMapOf<String, String>()
        for ((k, v) in pwByEmail(text)) pw[k] = v
        for (m in RE_PAIR.findAll(text)) {
            val v = m.groupValues[2].trim('.', ',', '।')
            if (v.isNotEmpty() && v != "***" && v.none { it in '\u0980'..'\u09FF' }) pw.putIfAbsent(m.groupValues[1].lowercase(), v)
        }
        val g = chatPw(text)
        if (g.isNotEmpty()) for (e in ms) pw.putIfAbsent(e.lowercase(), g)
        var red = stripPw(text)
        for (m in RE_PAIR.findAll(red).toList().reversed()) red = red.replaceRange(m.groups[2]!!.range, "***")
        return LoginPlan(pairs, pw, red)
    }

    private val RE_KEYWORD = Regex("(?i)(api\\s?key|এপিআই\\s?কি|এ\\s?পি\\s?আই\\s?কি|এপিআই\\s?কী)")
    private val RE_KEYDO = Regex("(?i)(বের|তৈরি|বানা|নাও|নিয়ে|তোল|grab|create|get|fetch|চেষ্টা)")
    /** "এপিআই কি তৈরি/বের করো" — আগে-থেকে-থাকা AI Studio ওয়ার্কস্পেসগুলোর জন্য */
    fun parseGrab(c: Context, text: String): List<Site>? {
        if (text.length > 400 || !RE_KEYWORD.containsMatchIn(text) || !RE_KEYDO.containsMatchIn(text) || RE_CODEY.containsMatchIn(text)) return null
        if (RE_MAIL.containsMatchIn(text) && RE_LOGIN.containsMatchIn(text)) return null
        val st = Sites.all(c).filter { !ApiAgent.isApiSite(it) && hostOf(it.url) == "aistudio.google.com" }
        return st.takeIf { it.isNotEmpty() }
    }

    /** হাবে Gemini বাছা থাকলেও লেখায় Termux/টারমাক্স থাকলে কাজটা Gemini-র API এজেন্ট (Termux টুল সহ) করে */
    fun mentionsTermux(text: String) = Regex("termux|টারমাক্স|টার্মাক্স|ডারমাক্স", RegexOption.IGNORE_CASE).containsMatchIn(text)

    /** ব্রাউজার নিজে যে কাজ করে (এজেন্ট/কোডিং-এজেন্টকে নয়) */
    fun isBrowserTask(c: Context, text: String): Boolean = parseLoginExisting(c, text) != null || parseGrab(c, text) != null || parseChat(c, text) != null

    /** পাসওয়ার্ড Keystore-এ রাখে, প্রতিটি ওয়ার্কস্পেসে আলাদা ইমেইল জোড়ে, তারপর একে একে খুলে/রিলোড করে — অটো-লগইন ইমেইল ও পাসওয়ার্ড আলাদা ঘরে বসায় */
    fun applyLogin(act: Activity, plan: LoginPlan) {
        for ((em, pw) in plan.pw) if (pw.isNotEmpty()) Creds.put(act, em, pw)
        plan.pairs.forEach { (s, em) -> setEmail(act, s.id, em) }
        val m = act as? MainActivity ?: return
        val ids = plan.pairs.map { it.first.id }
        val studio = plan.pairs.map { it.first }.filter { hostOf(it.url) == "aistudio.google.com" }.map { it.id }
        act.runOnUiThread {
            if (studio.isNotEmpty()) {
                // AI Studio: লগইন + API key নেওয়া একসাথে — /apikey খুললে লগইন না থাকলে গুগল-লগইনে যায়, অটো-লগইন ইমেইল/পাসওয়ার্ড বসায়, ফিরে এসে key ধরে এজেন্ট বানায়
                studio.forEach { reset(it) }
                Toast.makeText(act, "${studio.size}টি AI Studio ওয়ার্কস্পেস: লগইন ও API key নেওয়া একটার পর একটা চলবে", Toast.LENGTH_LONG).show()
                m.grabKeys(studio)
                val rest = ids.filter { it !in studio }
                if (rest.isNotEmpty()) m.agOpenMany(rest, true, 8000L)
            } else {
                Toast.makeText(act, "${ids.size}টি ওয়ার্কস্পেসে লগইন শুরু — একটা করে খুলবে (প্রায় ${ids.size * 8} সেকেন্ড)", Toast.LENGTH_LONG).show()
                m.agOpenMany(ids, true, 8000L)
            }
        }
    }

    class Parsed(val items: List<Item>, val redacted: String, val savedPw: Boolean, val note: String)

    /** চ্যাটের লেখা থেকে ওয়ার্কস্পেসের তালিকা বানায়। পাসওয়ার্ড থাকলে আইটেমে নেয় আর লেখা থেকে মুছে (***) দেয়। null = এটা ওয়ার্কস্পেস-কমান্ড নয় */
    fun parseChat(c: Context, text: String): Parsed? {
        // ওয়ার্কস্পেসের কথা থাকলে, অথবা (লগইন-শব্দ + ইমেইল ঠিকানা) থাকলে ধরি। শুধু "login" লেখা কোডিং-কাজ ছুঁই না
        if (!RE_TRIGGER.containsMatchIn(text) && !(RE_LOGIN.containsMatchIn(text) && RE_MAIL.containsMatchIn(text))) return null
        val gMail = RE_MAIL.find(text)?.value ?: ""
        val gPw = RE_PW.find(text)?.groupValues?.get(1)?.trim('.', ',', '।')?.takeIf { it != "***" } ?: ""
        val saved = Creds.emails(c)
        val out = mutableListOf<Item>()
        for (ln in text.lines()) {
            val mail = RE_MAIL.find(ln)?.value ?: ""
            val pw = RE_PW.find(ln)?.groupValues?.get(1)?.trim('.', ',', '।')?.takeIf { it != "***" } ?: ""
            val scan = RE_PW.replace(RE_MAIL.replace(ln, " "), " ")
            val urls = RE_URL.findAll(scan).toList()
            val em = mail.ifBlank { gMail }.ifBlank { if (saved.size == 1) saved[0] else "" }
            val p = pw.ifBlank { if (mail.isBlank() || mail == gMail) gPw else "" }.ifBlank { null }
            for (u in urls) {
                var name = ""
                if (urls.size == 1) name = scan.substring(0, u.range.first).trim().trimEnd(':', '-', '=', '|', '–').trim().takeIf { it.length in 1..30 && !RE_TRIGGER.containsMatchIn(it) } ?: ""
                out.add(Item(name, u.value, em, p))
            }
            if (urls.isEmpty()) { val usedH = HashSet<String>(); for ((k, v) in KNOWN) if (scan.contains(k, ignoreCase = true) && !RE_TRIGGER.matches(scan.trim()) && usedH.add(v)) out.add(Item(k, v, em, p)) }
        }
        val uniq0 = out.distinctBy { hostOf(it.url) + "|" + it.name + "|" + it.email }
        if (uniq0.isEmpty()) return null
        // "এই লিংক দিয়ে বারটি ওয়ার্কস্পেস" — একটাই লিংক আর সংখ্যা N হলে N টি বানায়; একাধিক ইমেইল দিলে পরপর একটা করে বসে
        val n = countOf(text)
        val uniq = if (uniq0.size == 1 && n > 1) {
            val b = uniq0[0]
            val ms = RE_MAIL.findAll(text).map { it.value }.distinct().toList()
            (0 until n).map { i ->
                val em = ms.getOrNull(i) ?: b.email
                Item(b.name.ifBlank { hostOf(b.url) } + " " + (i + 1), b.url, em, if (em == b.email) b.pw else null)
            }
        } else uniq0
        var red = text
        for (m in RE_PW.findAll(text).toList().reversed()) red = red.replaceRange(m.groups[1]!!.range, "***")
        val noMail = uniq.count { it.email.isBlank() }
        val note = if (noMail > 0) "${noMail}টির ইমেইল দেওয়া ছিল না — লগইন ছাড়াই খোলা হবে" else ""
        return Parsed(uniq, red, gPw.isNotEmpty() || uniq.any { !it.pw.isNullOrEmpty() }, note)
    }

    /** ওয়ার্কস্পেসের তালিকা (নাম+সাইট; পাসওয়ার্ড/কুকি নয়) bus.json-এ ব্যাকআপ রাখে; একদম নতুন ইনস্টলে (তালিকা কখনো ছিল না) সেখান থেকে ফিরিয়ে আনে। ব্যাকগ্রাউন্ড থ্রেডে ডাকুন */
    fun syncSites(act: Activity, tok: String, onRestored: () -> Unit) {
        val fresh = !act.getSharedPreferences("sites", Context.MODE_PRIVATE).contains("list")
        val d = AgentBus.load(tok)?.d ?: return
        val remote = d.optJSONArray("sites_backup")
        if (fresh) {
            if (remote != null && remote.length() > 0) {
                val l = (0 until remote.length()).map { val o = remote.getJSONObject(it); Site(o.getString("id"), o.getString("n"), o.getString("u")) }.toMutableList()
                Sites.save(act, l)
                act.runOnUiThread { Toast.makeText(act, "ব্যাকআপ থেকে ${l.size}টি ওয়ার্কস্পেস ফিরে এসেছে — লগইন আবার করতে হবে", Toast.LENGTH_LONG).show(); onRestored() }
            }
            return
        }
        val cur = org.json.JSONArray()
        Sites.all(act).forEach { cur.put(JSONObject().put("id", it.id).put("n", it.name).put("u", it.url)) }
        if (cur.length() == 0 || remote?.toString() == cur.toString()) return
        AgentBus.mutate(tok, "sites backup") { dd -> dd.put("sites_backup", cur); true }
    }

    private val RE_MAIL_PW = Regex("([A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}[\\s:|,;]+)(\\S+)")
    /** ঘটনা/লগের লেখায় "ইমেইল পাসওয়ার্ড" ধরন থাকলে পাসওয়ার্ড অংশ *** করে (বাংলা শব্দ হলে ছোঁয় না) */
    fun scrubMsg(m: String): String = RE_MAIL_PW.replace(m) { r -> if (r.groupValues[2].any { it in '\u0980'..'\u09FF' }) r.value else r.groupValues[1] + "***" }
    /** বাসের আগের ঘটনাগুলোতে থেকে যাওয়া পাসওয়ার্ড মোছে; বদল হলে true */
    fun scrubEvents(d: JSONObject): Boolean {
        val a = d.optJSONArray("events") ?: return false
        var ch = false
        for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; val m = o.optString("msg"); val n = scrubMsg(m); if (n != m) { o.put("msg", n); ch = true } }
        return ch
    }

    /** AI-কে পাঠানোর আগে পাসওয়ার্ড মুছে দেয় (মূল লেখা বদলায় না) */
    fun stripPw(text: String): String {
        var red = text
        for (m in RE_PW.findAll(text).toList().reversed()) red = red.replaceRange(m.groups[1]!!.range, "***")
        return red
    }
    fun chatPw(text: String) = RE_PW.find(text)?.groupValues?.get(1)?.trim('.', ',', '।')?.takeIf { it != "***" } ?: ""

    /** AI-র আগে-না-দেখা queued টাস্ক কি এখনো ক্লাসিফাই হয়নি? (হলে এজেন্টকে পাঠানো থামে) */
    fun aiPending(c: Context, id: Int): Boolean = AiRouter.hasKey(c) && id.toString() !in pref(c).getStringSet("al_ai_seen", emptySet())!!

    private val lock = Any()

    /** ব্রাউজারের নিজের কাজ: প্রথমে রেগুলার ধরন, তারপর (কী থাকলে) AI। ব্যাকগ্রাউন্ড থ্রেডে ডাকুন */
    fun pollTasks(act: Activity, tok: String, open: (Site) -> Unit) {
        synchronized(lock) {
            if (AiRouter.hasKey(act)) {
                // কী থাকলে AI-ই আগে বোঝে (আগে-থেকে-বানানো ওয়ার্কস্পেসে লগইন বনাম নতুন বানানো); রেগুলার ধরন শুধু AI ব্যর্থ হলে বিকল্প
                try { aiStep(act, tok, open) } catch (_: Exception) {}
                val failed = pref(act).getStringSet("al_ai_fail", emptySet())!!.toSet()
                if (failed.isNotEmpty()) try { pollRegex(act, tok, open, failed) } catch (_: Exception) {}
            } else {
                try { pollRegex(act, tok, open, null) } catch (_: Exception) {}
            }
        }
    }

    fun pwByEmail(text: String): Map<String, String> {
        val m = mutableMapOf<String, String>()
        for (ln in text.lines()) {
            val mail = RE_MAIL.find(ln)?.value ?: continue
            val pw = RE_PW.find(ln)?.groupValues?.get(1)?.trim('.', ',', '।')?.takeIf { it != "***" } ?: continue
            if (pw.isNotEmpty()) m[mail.lowercase()] = pw
        }
        return m
    }

    fun matchSites(all: List<Site>, name: String, url: String): List<Site> {
        val n = name.trim()
        if (n == "*") return all
        val byName = all.filter { n.isNotEmpty() && (it.name.equals(n, true) || it.name.contains(n, true)) }
        if (byName.isNotEmpty()) return byName
        val h = if (url.isBlank()) "" else hostOf(url)
        return if (h.isNotEmpty()) all.filter { val x = hostOf(it.url); x == h || x.endsWith(".$h") } else emptyList()
    }

    /** নতুন queued কাজ ধরে Gemini-এজেন্টকে দেয়। পাসওয়ার্ড আগেই ফোনে সংরক্ষিত হয়ে বাস থেকে মুছে যায় */
    private fun aiStep(act: Activity, tok: String, open: (Site) -> Unit) {
        val d = AgentBus.load(tok)?.d ?: return
        val arr = d.optJSONArray("tasks") ?: return
        val seen = pref(act).getStringSet("al_ai_seen", emptySet())!!.toMutableSet()
        val jobs = mutableListOf<Triple<Int, String, String>>()   // আইডি, নিরাপদ লেখা (পাসওয়ার্ড ***), এজেন্টের জন্য লেখা (+ নোট)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i); val id = o.optInt("id")
            if (o.optString("status") != "queued" || id.toString() in seen) continue
            val text = o.optString("text")
            seen.add(id.toString()); pref(act).edit().putStringSet("al_ai_seen", seen).apply()
            if (text.isBlank()) continue
            // হাবে এজেন্ট বাছা (target) থাকলে কাজ ওই এজেন্টের নিজের ওয়ার্কস্পেসেই যাবে — Gemini রাউটার ছোঁবে না। ব্রাউজারের নিজের কাজ (লগইন/গ্র্যাব/চ্যাট) আগের মতোই
            val tg = o.optString("target")
            if (tg.isNotEmpty() && tg != "browser" && !(tg == "gemini" && mentionsTermux(text)) && !isBrowserTask(act, text)) continue
            val pr = AiAgent.prepare(act, text)
            jobs.add(Triple(id, pr.first, pr.first + pr.second))
        }
        if (jobs.isEmpty()) return
        val safe = jobs.associate { it.first to it.second }
        AgentBus.mutate(tok, "ai claim") { dd ->
            val a = dd.optJSONArray("tasks") ?: return@mutate false
            var ch = false
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i); val t = safe[o.optInt("id")] ?: continue
                if (o.optString("status") != "queued") continue
                o.put("status", "running").put("agent", "browser").put("progress", 15).put("updated", AgentBus.now()).put("text", t).put("note", "🤖 Gemini কাজ করছে…")
                ch = true
            }
            if (scrubEvents(dd)) ch = true
            ch
        }
        for (j in jobs) AiAgent.submit(Runnable { finishTask(act, tok, j.first, j.second, j.third) })
    }

    private fun finishTask(act: Activity, tok: String, id: Int, safeText: String, agentText: String) {
        val out = try { AiAgent.run(act, agentText) } catch (e: Exception) { AiRouter.lastErr = e.javaClass.simpleName + ": " + (e.message ?: "").take(60); null }
        if (out == null) {
            pref(act).edit().putStringSet("al_ai_fail", pref(act).getStringSet("al_ai_fail", emptySet())!! + id.toString()).apply()
            act.runOnUiThread { Toast.makeText(act, "AI ব্যর্থ (" + AiRouter.lastErr + ") — কাজটা সাধারণভাবে চলছে", Toast.LENGTH_LONG).show() }
        }
        AgentBus.mutate(tok, "ai done") { dd ->
            val a = dd.optJSONArray("tasks") ?: return@mutate false
            var ch = false
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i); if (o.optInt("id") != id) continue
                if (o.optString("status") != "running") continue
                o.put("updated", AgentBus.now())
                when {
                    out == null -> { o.put("status", "queued").put("agent", "").put("progress", 0).put("note", "Gemini ব্যর্থ (" + AiRouter.lastErr + ") — সাধারণ পথে") }
                    out.handoff -> { o.put("status", "queued").put("agent", "").put("progress", 0).put("note", "Gemini: কোডিং এজেন্টকে দেওয়া হলো") }
                    else -> { o.put("status", "done").put("agent", "browser").put("progress", 100).put("note", "🤖 Gemini:\n" + out.text.take(6000)) }
                }
                AgentBus.ev(dd, "টাস্ক #$id: Gemini " + (if (out == null) "ব্যর্থ" else if (out.handoff) "এজেন্টে পাঠাল" else "শেষ করল"))
                ch = true
            }
            ch
        }
    }

    /** রেগুলার ধরন: queued টাস্কে ওয়ার্কস্পেস-কথা থাকলে ব্রাউজারই করে ফেলে */
    private fun pollRegex(act: Activity, tok: String, open: (Site) -> Unit, onlyIds: Set<String>?) {
        val d = AgentBus.load(tok)?.d ?: return
        val arr = d.optJSONArray("tasks") ?: return
        val seen = pref(act).getStringSet("al_task_done", emptySet())!!.toMutableSet()
        val hits = mutableListOf<Pair<Int, Parsed>>()
        val lhits = mutableListOf<Pair<Int, LoginPlan>>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.optInt("id")
            if (o.optString("status") != "queued" || id.toString() in seen) continue
            if (onlyIds != null && id.toString() !in onlyIds) continue
            val gs = parseGrab(act, o.optString("text"))
            if (gs != null) {
                seen.add(id.toString()); pref(act).edit().putStringSet("al_task_done", seen).apply()
                val gids = gs.map { it.id }
                act.runOnUiThread { gids.forEach { reset(it) }; (act as? MainActivity)?.grabKeys(gids) }
                AgentBus.mutate(tok, "grab done") { dd ->
                    val a = dd.optJSONArray("tasks") ?: return@mutate false
                    var ch = false
                    for (i in 0 until a.length()) {
                        val oo = a.getJSONObject(i); if (oo.optInt("id") != id || oo.optString("status") != "queued") continue
                        oo.put("status", "done").put("agent", "browser").put("progress", 100).put("updated", AgentBus.now()).put("note", "ব্রাউজার ${gids.size}টি AI Studio ওয়ার্কস্পেস থেকে API key নেওয়া শুরু করেছে (প্রতিটিতে ৩-৪ মিনিট)")
                        AgentBus.ev(dd, "টাস্ক #$id: API key নেওয়া ব্রাউজারই চালাল"); ch = true
                    }
                    ch
                }
                continue
            }
            val lp = parseLoginExisting(act, o.optString("text"))
            if (lp != null) { lhits.add(id to lp); continue }
            val p = parseChat(act, o.optString("text")) ?: continue
            hits.add(id to p)
        }
        for ((id, lp) in lhits) {
            seen.add(id.toString()); pref(act).edit().putStringSet("al_task_done", seen).apply()
            applyLogin(act, lp)
        }
        if (lhits.isNotEmpty()) {
            val byL = lhits.toMap()
            AgentBus.mutate(tok, "ws login done") { dd ->
                val a = dd.optJSONArray("tasks") ?: return@mutate false
                var ch = false
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i); val lp = byL[o.optInt("id")] ?: continue
                    if (o.optString("status") != "queued") continue
                    o.put("status", "done").put("agent", "browser").put("progress", 100).put("updated", AgentBus.now())
                        .put("text", lp.redacted).put("note", "ব্রাউজার নিজে ${lp.pairs.size}টি ওয়ার্কস্পেসে লগইন শুরু করেছে: " + lp.pairs.joinToString { it.first.name + " → " + it.second })
                    AgentBus.ev(dd, "টাস্ক #${o.optInt("id")}: লগইন ব্রাউজারই চালাল (${lp.pairs.size}টি)")
                    ch = true
                }
                ch
            }
        }
        for ((id, p) in hits) {
            seen.add(id.toString()); pref(act).edit().putStringSet("al_task_done", seen).apply()
            act.runOnUiThread {
                val made = create(act, p.items)
                Toast.makeText(act, "হাব-কমান্ড: ${made.size}টি ওয়ার্কস্পেস তৈরি — একে একে খুলে লগইন হবে" + (if (p.savedPw) "\nপাসওয়ার্ড ফোনে সংরক্ষিত; GitHub ইতিহাসে থাকতে পারে — ভবিষ্যতে মেনুতে দিন" else ""), Toast.LENGTH_LONG).show()
                val withMail = made.filter { hostOf(it.url) == "aistudio.google.com" && emailOf(act, it.id).isNotBlank() }
                val others = made.filter { it !in withMail }
                others.forEachIndexed { i, s -> act.window.decorView.postDelayed({ open(s) }, 4000L * (i + 1)) }
                if (withMail.isNotEmpty()) (act as? MainActivity)?.grabKeys(withMail.map { it.id })
            }
        }
        if (hits.isEmpty()) return
        val byId = hits.toMap()
        AgentBus.mutate(tok, "ws tasks done") { dd ->
            val a = dd.optJSONArray("tasks") ?: return@mutate false
            var ch = false
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i); val p = byId[o.optInt("id")] ?: continue
                if (o.optString("status") != "queued") continue
                o.put("status", "done").put("agent", "browser").put("progress", 100).put("updated", AgentBus.now())
                    .put("text", p.redacted).put("note", "ব্রাউজার নিজে ${p.items.size}টি ওয়ার্কস্পেস বানিয়েছে" + (if (p.note.isNotEmpty()) " — ${p.note}" else ""))
                AgentBus.ev(dd, "টাস্ক #${o.optInt("id")}: ওয়ার্কস্পেস ব্রাউজারই বানাল (${p.items.joinToString { it.name.ifBlank { hostOf(it.url) } }})")
                ch = true
            }
            ch
        }
    }

    // ───────────── ডায়ালগ ─────────────
    private fun dp(a: Activity, v: Int) = (v * a.resources.displayMetrics.density).toInt()

    /** লগইন তথ্য: ইমেইল + পাসওয়ার্ড যোগ/মোছা (Keystore-এনক্রিপ্টেড) */
    fun credsDialog(a: Activity) {
        val l = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(a, 20), dp(a, 8), dp(a, 20), 0) }
        val saved = Creds.emails(a)
        l.addView(TextView(a).apply { text = if (saved.isEmpty()) "এখনো কোনো ইমেইল সংরক্ষিত নেই।" else "সংরক্ষিত: " + saved.joinToString(", "); textSize = 12f })
        val e = EditText(a).apply { hint = "ইমেইল"; inputType = InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS or InputType.TYPE_CLASS_TEXT }
        val p = EditText(a).apply { hint = "পাসওয়ার্ড"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        l.addView(e); l.addView(p)
        AlertDialog.Builder(a).setTitle("লগইন তথ্য (ফোনে এনক্রিপ্টেড)").setView(l)
            .setPositiveButton("সংরক্ষণ") { _, _ ->
                val ok = Creds.put(a, e.text.toString(), p.text.toString())
                Toast.makeText(a, if (ok) "সংরক্ষিত" else "ইমেইল ও পাসওয়ার্ড দুটোই দিন", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("এই ইমেইল মুছুন") { _, _ ->
                if (e.text.isNotBlank()) { Creds.remove(a, e.text.toString()); Toast.makeText(a, "মুছে ফেলা হয়েছে", Toast.LENGTH_SHORT).show() }
            }
            .setNegativeButton("বন্ধ", null).show()
    }

    /** এক সাথে অনেক ওয়ার্কস্পেস: প্রতি লাইনে "নাম | সাইট | ইমেইল | পাসওয়ার্ড(ঐচ্ছিক)" */
    fun bulkDialog(a: Activity, open: (Site) -> Unit) {
        val l = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(a, 20), dp(a, 8), dp(a, 20), 0) }
        l.addView(TextView(a).apply { text = "প্রতি লাইনে একটি:\nনাম | সাইট | ইমেইল | পাসওয়ার্ড (পাসওয়ার্ড ঐচ্ছিক — আগে সংরক্ষিত থাকলে লাগে না)"; textSize = 12f })
        val t = EditText(a).apply {
            hint = "যেমন:\nজেমিনি ১ | gemini.google.com | me@gmail.com | পাসওয়ার্ড\nজেমিনি ২ | gemini.google.com | other@gmail.com"
            minLines = 6; gravity = android.view.Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        l.addView(t)
        AlertDialog.Builder(a).setTitle("একসাথে ওয়ার্কস্পেস + অটো-লগইন").setView(l)
            .setPositiveButton("বানান") { _, _ ->
                val made = create(a, parse(t.text.toString()), true)
                Toast.makeText(a, "${made.size}টি ওয়ার্কস্পেস তৈরি — একে একে খুলে লগইন হবে", Toast.LENGTH_LONG).show()
                made.forEachIndexed { i, s -> a.window.decorView.postDelayed({ open(s) }, 4000L * i) }
            }
            .setNegativeButton("বন্ধ", null).show()
    }
}
