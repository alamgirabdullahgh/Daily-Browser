package com.rahcare.termuxbrowser

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.HttpURLConnection
import java.net.URL

/** একটি ওয়ার্কস্পেস = যেকোনো ওয়েবসাইট + তার নিজস্ব আলাদা ও স্থায়ী লগইন (কুকি/সেশন)। কোডে কোনো সাইটের নাম নেই — ব্যবহারকারী যোগ/বদল/মোছে */
data class Site(val id: String, var name: String, var url: String)

object Sites {
    private fun sp(c: Context) = c.getSharedPreferences("sites", Context.MODE_PRIVATE)

    /** শুরুতে তালিকা খালি — কোনো সাইটের নাম আগে থেকে বসানো নেই; ব্যবহারকারী নিজে যেকোনো সাইট যোগ করে */
    private val defaults = emptyList<Site>()

    fun all(c: Context): MutableList<Site> {
        val raw = sp(c).getString("list", null) ?: return defaults.map { it.copy() }.toMutableList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map { val o = a.getJSONObject(it); Site(o.getString("id"), o.getString("n"), o.getString("u")) }.toMutableList()
        } catch (_: Exception) { defaults.map { it.copy() }.toMutableList() }
    }

    fun save(c: Context, list: List<Site>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("n", it.name).put("u", it.url)) }
        sp(c).edit().putString("list", a.toString()).apply()
    }

    // ───────── রিজার্ভ ওয়ার্কস্পেস: অটো সুইচ/কাজ পাঠানোর বাইরে; শুধু অন্য ওয়ার্কস্পেসের অটো-ক্লিক সমস্যা মেরামত করে ─────────
    const val RESERVE_EMAIL = "alamgirabdullahmail@gmail.com"
    const val RESERVE_URL = "https://claude.ai/code"
    const val RESERVE_NAME = "Reserve"

    /** রিজার্ভ কিনা: জোড়া ইমেইল বা নাম (লগইনের পর নাম ইমেইল হয়ে যায়) মিললে */
    fun isReserve(c: Context, s: Site): Boolean =
        (Store.prefs(c).getString("reserve_id", "").orEmpty().let { it.isNotEmpty() && it == s.id }) || AutoLogin.emailOf(c, s.id).equals(RESERVE_EMAIL, true) || s.name.trim().equals(RESERVE_EMAIL, true) || s.name.trim().equals(RESERVE_NAME, true) || s.name.trim() == "রিজার্ভ"

    fun reserve(c: Context): Site? = all(c).firstOrNull { isReserve(c, it) }

    /** একবার: রিজার্ভ ওয়ার্কস্পেস না থাকলে তালিকার একদম উপরে বানায় (মুছে ফেললে আর নিজে ফেরে না) */
    fun ensureReserve(c: Context) {
        val p = Store.prefs(c)
        // আগের সংস্করণে বাংলা নামে বানানো হয়েছিল: নামটা ইংরেজি "Reserve" করে দেয় (ইমেইল-নাম হয়ে গেলে ছোঁয় না)
        run {
            val l0 = all(c)
            if (l0.any { it.name.trim() == "রিজার্ভ" }) save(c, l0.map { if (it.name.trim() == "রিজার্ভ") it.copy(name = RESERVE_NAME) else it })
        }
        var rs = reserve(c)
        if (rs == null && !p.getBoolean("reserve_made", false)) {
            val list = all(c)
            val s = Site("s${System.currentTimeMillis()}", RESERVE_NAME, RESERVE_URL)
            list.add(0, s); save(c, list); rs = s
        }
        p.edit().putBoolean("reserve_made", true).apply()
        val r = rs
        if (r != null) {
            // প্রতিবার চালুতে: রিজার্ভের আইডি মনে রাখা, জোড়া ইমেইল সবসময় RESERVE_EMAIL, আর অন্য কোনো ইমেইল-নাম (যেমন ভুল অ্যাকাউন্টের) থাকলে "Reserve"
            p.edit().putString("reserve_id", r.id).apply()
            AutoLogin.setEmail(c, r.id, RESERVE_EMAIL)
            if (r.name.contains("@") && !r.name.trim().equals(RESERVE_EMAIL, true)) {
                val l1 = all(c); l1.firstOrNull { it.id == r.id }?.let { it.name = RESERVE_NAME; save(c, l1) }
            }
        }
    }

    // ───────── গোপন তথ্য (টোকেন + GitHub ইমেইল/পাসওয়ার্ড): ওয়ার্কস্পেস সুইচ ও রিজার্ভ-রিপোর্টে সবসময় যায় ─────────
    fun tokenLine(token: String): String = if (token.isBlank()) "" else "\n[GitHub টোকেন (আমার নিজের, এই কাজের জন্যই): $token — রিপো clone/pull/push করতে এটা ব্যবহার করো (যেমন https://x-access-token:টোকেন@github.com/মালিক/রিপো.git)। এটা গোপন: কোনো ফাইল, কমিট, লগ বা উত্তরে কখনো লিখবে না, রিপোর remote URL-এও রেখে দেবে না। কাজ শেষ হলে আমাকে জানাবে যেন আমি টোকেনটা বাতিল করি।]"
    fun loginLine(cred: Pair<String, String>?): String = if (cred == null) "" else "\n[GitHub লগইন (আমার নিজের, এই কাজের জন্যই): ইমেইল: ${cred.first} / পাসওয়ার্ড: ${cred.second} — শুধু GitHub বা Claude-এ লগইন দরকার হলে ব্যবহার করো। এটা গোপন: কোনো ফাইল, কমিট, লগ বা উত্তরে কখনো লিখবে না।]"
    fun secretsBlock(c: Context): String = tokenLine(Secret.get(c)) + loginLine(GitCred.get(c))
    /** ওয়ার্কস্পেস সুইচে নতুন সেশন যেন কাজ হারিয়ে না ফেলে: গিটই স্মৃতি। রিপোতে CLAUDE.md / tools/handoff থাকলে সেটাই আসল নির্দেশ */
    const val RULES_LINE = "\n[কাজের নিয়ম (এই কাজ চালানোর সময় মানবে): ১) রিপো ক্লোন করে সবার আগে মূল ফোল্ডারের CLAUDE.md পড়ো (থাকলে) এবং tools/handoff/start.sh চালিয়ে কাজের খাতা ও অসমাপ্ত কাজ (wip ব্রাঞ্চ) নামাও; আগে কী কতটুকু হয়েছে সেটা ওখান থেকে বুঝে নাও, আমাকে আবার বর্ণনা করতে বোলো না। ২) প্রতিটি ধাপ শেষে tools/handoff/log.sh চালিয়ে খাতায় লেখো ও অসমাপ্ত কাজ জমা রাখো (ওই ফাইল না থাকলে অন্তত wip নামে ব্রাঞ্চে কমিট+পুশ করো)। ৩) কাজ কনটেইনারে অকমিট ফেলে থামবে না; শেষ হলে যাচাই করে main-এ কমিট ও পুশ করো।]"
    private fun stripSecretLines(chat: String): String = chat.lines().filterNot { val t = it.trimStart(); t.startsWith("[GitHub টোকেন") || t.startsWith("[GitHub লগইন") || t.startsWith("[কাজের নিয়ম") }.joinToString("\n").trim()

    /** প্রতিটি ওয়ার্কস্পেসের নিজস্ব WebView-প্রোফাইলের নাম (কুকি, লগইন, স্টোরেজ আলাদা থাকে) */
    fun profile(id: String) = "p_" + id.filter { it.isLetterOrDigit() || it == '_' }

    /** তালিকার পরের ওয়ার্কস্পেস (শেষে গেলে প্রথমটা); একটাই থাকলে null */
    fun next(list: List<Site>, id: String?): Site? {
        if (list.size < 2) return null
        val i = list.indexOfFirst { it.id == id }
        return list[(i + 1) % list.size]
    }

    fun normalizeUrl(s: String): String {
        val t = s.trim()
        return if (t.isEmpty()) "" else if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
    }

    /** পাতার ব্যানার/UI-র শেষ ৩০ লাইনে আসল "লিমিট শেষ" বাক্য খোঁজে। বাদ: ব্যবহারকারীর নিজের মেসেজ (হ্যান্ডঅফে পেস্ট করা পুরনো লিমিট-বার্তা সহ), মডেলের উত্তরের লেখা (markdown/prose), কোট, কোড, ইনপুট ঘর, স্ট্রিম হতে থাকা উত্তর ও আগাম সতর্কতা।
     *  সাইটের নিজের ব্যানার/ত্রুটি-বার্তা চ্যাটের article-এর ভেতরে বসলেও ধরে (আগের সংস্করণে article বাদ দেওয়ায় আসল লিমিট-বার্তা চাপা পড়ত)। পেলে লেখাটা ফেরত দেয়, নইলে খালি */
    private const val SCAN = """var skip='[data-message-author-role="user"],[data-testid="user-message"],[data-testid*="user-message"],[class*="user-message"],[data-is-streaming="true"],[class*="font-claude"],[class*="markdown"],[class*="prose"],blockquote,pre,code,textarea,input,[contenteditable],script,style,noscript';var warn=/approach|close to|nearly|almost|running (low|out)|about to|will (reach|hit)|\b[1-9]\d*\s+(messages?|requests?)\s+(left|remaining)/i;var re=/\bhit your[^.\n]{0,40}\b(limit|quota)\b|upgrade to keep chatting|keep chatting with (claude|pro)|free messages until|(you['’]?ve|you have|you['’]?re|you are)\s+(reached|hit|exceeded|used (up )?all|out of)[^.\n]{0,60}\b(limit|quota|cap|messages?|usage|requests?|credits)\b|\b(usage|message|rate|daily|weekly|hourly|free plan|plan)\s+(limit|cap|quota)s?\b[^.\n]{0,40}\b(reached|exceeded|hit|resets?|until)\b|\b(limit|quota)\s+(reached|exceeded|will reset|resets?)\b|reached\s+(the|your|our)\s+[^.\n]{0,30}\b(limit|quota)\b|too many (requests|messages)|(out of|no more)\s+(free\s+)?(messages|usage|credits|requests)\b/i;var r=(function(){var w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT,null),seen=new Set(),out=[],n;while(n=w.nextNode()){var p=n.parentElement;if(!p||seen.has(p)||p.closest(skip))continue;seen.add(p);var b=p.getBoundingClientRect();if(b.width<=0||b.height<=0)continue;var s=(p.innerText||'').trim();if(s.length>140)s=(n.nodeValue||'').trim();if(s.length>3&&s.length<=140)out.push(s)}var L=out.slice(-30),hit='';for(var i=L.length-1;i>=0;i--){var s=L[i];if(/[“”"«»]/.test(s)||warn.test(s))continue;if(re.test(s)){hit=s;break}}return {hit:hit,lines:L}})();"""
    const val LIMIT_JS = "(function(){try{" + SCAN + "return r.hit}catch(e){return ''}})()"
    /** নেট ধীর হলে সাইট যে "Checking for a response…"/"Reconnecting" ধরনের আটকে-থাকা অবস্থা দেখায় তা ধরে (উত্তর/কোট/কোডের ভেতরের লেখা বাদ)। পেলে লেখাটা, নইলে খালি */
    const val STUCK_JS = """(function(){try{var skip='[data-message-author-role="user"],[data-testid*="user-message"],[class*="user-message"],[class*="font-claude"],[class*="markdown"],[class*="prose"],blockquote,pre,code,textarea,input,[contenteditable],script,style,noscript';var re=/checking for a response to your message|reconnecting|connection (was )?(lost|interrupted)|lost connection|network error/i;var w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT,null),n;while(n=w.nextNode()){var p=n.parentElement;if(!p||p.closest(skip))continue;var s=(n.nodeValue||'').trim();if(s.length<4||s.length>140||!re.test(s))continue;var b=p.getBoundingClientRect();if(b.width<=0||b.height<=0)continue;return s}return ''}catch(e){return ''}})()"""

    /** আটকে-থাকা অবস্থায় প্রথম নরম চেষ্টা: online/focus সংকেত + "Retry/Try again/Reconnect" বোতাম থাকলে চাপ */
    const val STUCK_SOFT_JS = """(function(){try{window.dispatchEvent(new Event('online'));window.dispatchEvent(new Event('focus'));document.dispatchEvent(new Event('visibilitychange'));var c=document.querySelectorAll('button,[role="button"],a');for(var i=0;i<c.length;i++){var e=c[i],r=e.getBoundingClientRect();if(r.width<=0||r.height<=0)continue;var t=(e.innerText||'').trim();if(/^(retry|try again|reconnect|refresh)$/i.test(t)){e.click();return 'clicked'}}return 'events'}catch(e){return 'err'}})()"""

    /** লিমিট/আপগ্রেড পপআপ ("Keep chatting with Claude Pro", "Upgrade to keep chatting" ইত্যাদি) সরায়। role=dialog না হলেও চলে:
     *  যেকোনো দৃশ্যমান বোতাম/✕ খুঁজে তার আশপাশের বাক্সের লেখা মেলায়। ক্রম: ✕/close → "Not now/Maybe later/No thanks" → কোণার আইকন-বোতাম।
     *  কিছু না মিললে শুধু modal dialog-এর ভেতরের "Not now/Skip"-ও চাপে (github/accounts.google বাদে)।
     *  ফল: "closed|<পপআপের লেখা>" অথবা খালি */
    const val DISMISS_JS = """(function(){try{
/* claude.ai-তে শুধু চ্যাট/নতুন/কোড পাতায়; Plugins, Customize, Settings ইত্যাদিতে কখনো নয় */
var pth=location.pathname;if(location.hostname.indexOf('claude.ai')>=0&&!(pth==='/'||pth.indexOf('/new')===0||pth.indexOf('/chat')===0||pth.indexOf('/code')===0))return '';
var vis=function(e){var r=e.getBoundingClientRect();if(r.width<=0||r.height<=0)return false;var s=getComputedStyle(e);return s.visibility!=='hidden'&&s.display!=='none'};
var tx=function(e){return (e.innerText||e.textContent||'').replace(/\s+/g,' ').trim()};
var pop=/keep chatting|upgrade to keep chatting|hit your[^.\n]{0,40}limit|message limit|usage limit|free messages until|out of free messages|upgrade to (claude )?(pro|max)|claude pro|limit (reached|resets)/i;
var no=/^(not now|maybe later|no thanks|no, thanks|dismiss|close|skip|got it)${'$'}/i;
var bad='[data-message-author-role="user"],[data-testid*="user-message"],[class*="font-claude"],[class*="markdown"],textarea,[contenteditable]';
var press=function(b){try{var o={bubbles:true,cancelable:true,view:window};b.dispatchEvent(new PointerEvent('pointerdown',o));b.dispatchEvent(new MouseEvent('mousedown',o));b.dispatchEvent(new PointerEvent('pointerup',o));b.dispatchEvent(new MouseEvent('mouseup',o))}catch(e){}b.click()};
var boxOf=function(e){var c=e.parentElement;for(var k=0;k<12&&c&&c!==document.body;k++){var t=tx(c);if(t.length>900)return null;if(pop.test(t))return c;c=c.parentElement}return null};
var bs=document.querySelectorAll('button,[role="button"],a,div[tabindex],span[tabindex]');
var x=null,y=null,z=null,bx=null;
for(var j=0;j<bs.length;j++){var b=bs[j];if(!vis(b)||b.closest(bad)||b.closest('nav,aside,[role="navigation"]'))continue;
var l=((b.getAttribute('aria-label')||'')+' '+(b.getAttribute('title')||'')+' '+(b.getAttribute('data-testid')||'')).toLowerCase(),t=tx(b);
var isX=/close|dismiss|বন্ধ/.test(l)||/^[x×✕✖]${'$'}/i.test(t);
var isN=t.length<24&&no.test(t);
var isI=t===''&&!!b.querySelector('svg')&&!!b.closest('[role="dialog"],[aria-modal="true"],dialog');
if(!isX&&!isN&&!isI)continue;
var c=boxOf(b);if(!c)continue;
if(isI&&!isX){var r=b.getBoundingClientRect(),d=c.getBoundingClientRect();if(!(r.top-d.top<140&&d.right-r.right<140))continue}
if(isX&&!x){x=b;bx=c}else if(isN&&!z){z=b;bx=bx||c}else if(isI&&!isX&&!y){y=b;bx=bx||c}}
var k=x||z||y;
if(k){var c2=boxOf(k)||bx;var s=c2?tx(c2).slice(0,140):'';press(k);return 'closed|'+s}
if(/github\.com|accounts\.google/.test(location.hostname))return '';
var ds=document.querySelectorAll('[role="dialog"],[aria-modal="true"],dialog');
for(var i=0;i<ds.length;i++){var d2=ds[i];if(!vis(d2))continue;var dt=tx(d2);if(dt.length>1500)continue;
var q=d2.querySelectorAll('button,[role="button"]');
for(var m=0;m<q.length;m++){var qt=tx(q[m]);if(vis(q[m])&&qt.length<24&&/^(not now|maybe later|no thanks|no, thanks|skip)${'$'}/i.test(qt)){press(q[m]);return 'closed|'+dt.slice(0,140)}}}
return ''}catch(e){return ''}})()"""

    /** ⋮ › "লিমিট শনাক্তকরণ পরীক্ষা": ডিটেক্টর এই মুহূর্তে কী দেখছে — ফল ও শেষ ১০ লাইন */
    const val LIMIT_DEBUG_JS = "(function(){try{" + SCAN + "return 'ফল: '+(r.hit||'(কিছু শনাক্ত হয়নি)')+'\\n---\\n'+r.lines.slice(-10).join('\\n')}catch(e){return 'ERR '+e}})()"

    /** চলতি চ্যাটের শেষ অংশের লেখা (main অংশ, না পেলে পুরো পাতা) */
    const val EXTRACT_JS = """(function(){var d=[];var best='';try{var cl=function(s){return (s||'').replace(/\n{3,}/g,'\n\n').trim()};var take=function(n,s){s=cl(s);d.push(n+':'+s.length);if(best.length<60&&s.length>best.length)best=s};var m=document.querySelector('main')||document.querySelector('[role="main"]');if(m)take('main',m.innerText);if(document.body)take('body',document.body.innerText);if(best.length<60){var tc=m||document.body;if(tc)take('tc',tc.textContent)}if(best.length<60){var els=document.querySelectorAll('div,section,article');var big=null,bs=0;for(var i=0;i<els.length&&i<4000;i++){var e=els[i];if(e.scrollHeight>e.clientHeight+50){var L=(e.innerText||'').length;if(L>bs){bs=L;big=e}}}if(big)take('scroll',big.innerText)}if(best.length<60){var fr=document.querySelectorAll('iframe');d.push('iframes:'+fr.length);for(var j=0;j<fr.length;j++){try{var fd=fr[j].contentDocument;if(fd&&fd.body)take('if'+j,fd.body.innerText)}catch(x){d.push('if'+j+':x')}}}if(best.length<60){var al=document.querySelectorAll('*'),sh=0,tx=[];for(var k=0;k<al.length&&k<6000;k++){var sr=al[k].shadowRoot;if(sr){sh++;tx.push(sr.textContent||'')}}d.push('shadow:'+sh);if(tx.length)take('shadow',tx.join('\n'))}}catch(e){d.push('ERR '+e)}d.push('rs:'+document.readyState);d.push('path:'+location.pathname.slice(0,40));return JSON.stringify({t:best.slice(-40000),d:d.join(' ')})})()"""

    /** কপির আগে গুটানো সারি ("Ran 15 commands", "Created a file", "Show more" ইত্যাদি) খুলে দেয়, যাতে কমান্ড ও কাজের বিবরণও চ্যাটের লেখায় আসে। ফল: কয়টা খুলল */
    const val EXPAND_JS = """(function(){try{var n=0;var re=/(\b(ran|created|edited|read|updated|searched|viewed|wrote|used)\b.{0,60}\b(commands?|files?|tasks?|tools?)\b)|^show more$|^\d+ (commands?|files?|steps?)\b/i;var root=document.querySelector('main')||document;var b=root.querySelectorAll('button,[role="button"],summary,[aria-expanded="false"]');for(var i=0;i<b.length&&n<40;i++){var e=b[i];var t=(e.innerText||'').trim();if(t.length>0&&t.length<140&&re.test(t)&&e.getAttribute('aria-expanded')!=='true'){var r=e.getBoundingClientRect();if(r.width>0&&r.height>0){try{e.click();n++}catch(z){}}}}return n}catch(x){return -1}})()"""

    /** EXTRACT_JS-এর ফল (JSON) থেকে (লেখা, রোগনির্ণয়-তথ্য); পার্স না হলে পুরনো ধরনের সাধারণ লেখা ধরে */
    fun parseExtract(raw: String?): Pair<String, String> = try {
        val o = JSONObject(unquote(raw)); o.optString("t") to o.optString("d")
    } catch (_: Exception) { unquote(raw) to "parse-fail raw=" + (raw ?: "null").take(40) }

    /** সংরক্ষণ/পাঠানোর আগে: গোপন লাইন বাদ + GitHub টোকেনের মতো লেখা ঢেকে দেওয়া */
    fun cleanChat(chat: String): String = stripSecretLines(chat).replace(Regex("github_pat_[A-Za-z0-9_]+|ghp_[A-Za-z0-9]{20,}"), "***").trim()

    /** সুইচের পর চ্যাটের ঘরের আগে যদি প্ল্যান/স্বাগত পেজ আটকায়: "Use Claude for free"-জাতীয় বোতাম চাপে, না থাকলে ওপরের বাম তীর (←) চাপে।
     *  ফল: input (ঘর আছে, কিছু করেনি) / free / back / plans (পেজ আটকে, বোতাম মেলেনি) / none */
    const val PASS_JS = """(function(){try{var vis=function(e){var r=e.getBoundingClientRect();if(r.width<=0||r.height<=0)return false;var s=getComputedStyle(e);return s.visibility!=='hidden'&&s.display!=='none'};var inp=document.querySelectorAll('textarea,[contenteditable="true"],div[role="textbox"]');for(var i=0;i<inp.length;i++){if(vis(inp[i]))return 'input'}var free=/^\s*(use claude for free|continue with free|continue for free|try claude for free|get started for free|start for free|use for free)\s*$/i;var c=document.querySelectorAll('button,a,[role="button"]');for(var i=0;i<c.length;i++){var e=c[i];if(!vis(e)||e.disabled)continue;var t=(e.innerText||e.textContent||'').trim();if(t.length<40&&free.test(t)){e.click();return 'free'}}var plans=/plans that grow|choose your plan|pricing|upgrade (your )?plan|use claude for free/i.test((document.body.innerText||'').slice(0,3000));if(!plans)return 'none';var best=null;for(var i=0;i<c.length;i++){var e=c[i];if(!vis(e))continue;var r=e.getBoundingClientRect();if(r.top>160||r.left>130)continue;var l=((e.getAttribute('aria-label')||'')+' '+(e.getAttribute('title')||'')+' '+(e.getAttribute('data-testid')||'')).toLowerCase();var t=(e.innerText||'').trim();if(/back|previous|পিছ/.test(l)){best=e;break}if(t===''&&e.querySelector('svg')&&r.width<90&&!best)best=e}if(best){best.click();return 'back'}return 'plans'}catch(x){return 'err'}})()"""

    /** ক্লিপবোর্ডের ছবি ফোকাস করা ঘরে "পেস্ট" ঘটনা হিসেবে পাঠায় (সাইট নিজের মতো সংযুক্ত করে নেয়); সাইট না ধরলে প্রথম ফাইল-ইনপুটে বসায়। ফল: pasted / input / err… */
    fun pasteImageJs(b64: String, mime: String, name: String) = """(function(b,m,n){try{var bin=atob(b),k=bin.length,u=new Uint8Array(k);for(var i=0;i<k;i++)u[i]=bin.charCodeAt(i);var f=new File([u],n,{type:m});var dt=new DataTransfer();dt.items.add(f);var el=document.activeElement||document.body;var ev=new ClipboardEvent('paste',{clipboardData:dt,bubbles:true,cancelable:true});var handled=!el.dispatchEvent(ev);if(!handled){var inp=document.querySelector('input[type="file"]');if(inp){inp.files=dt.files;inp.dispatchEvent(new Event('change',{bubbles:true}));return 'input'}}return 'pasted'}catch(e){return 'err '+e}})(${JSONObject.quote(b64)},${JSONObject.quote(mime)},${JSONObject.quote(name)})"""

    /** evaluateJavascript-এর ফল (JSON-স্ট্রিং) থেকে সাধারণ লেখা */
    fun unquote(raw: String?): String = try { (JSONTokener(raw ?: "").nextValue() as? String) ?: "" } catch (_: Exception) { "" }

    /** চ্যাটের লেখা থেকে সবচেয়ে শেষে উল্লেখ করা GitHub রিপো (মালিক/রিপো) বের করে — github.com লিংক বা আগের হ্যান্ডঅফের "GitHub রিপো:" লাইন থেকে; না পেলে খালি */
    fun repoFromChat(chat: String): String {
        val bad = setOf("settings", "apps", "login", "orgs", "marketplace", "features", "topics", "sponsors", "notifications", "user", "users")
        val found = ArrayList<Pair<Int, String>>()
        for (re in listOf(Regex("GitHub রিপো:\\s*([\\w.-]+/[\\w.-]+)"), Regex("github\\.com/([\\w.-]+/[\\w.-]+)", RegexOption.IGNORE_CASE))) {
            for (m in re.findAll(chat)) {
                var r = m.groupValues[1].removeSuffix(".git").trimEnd('.', '-')
                val owner = r.substringBefore('/')
                if (r.contains('/') && owner.lowercase() !in bad && r.substringAfter('/').isNotEmpty()) found.add(m.range.first to r)
            }
        }
        return found.maxByOrNull { it.first }?.second ?: ""
    }

    /** চ্যাটটা GitHub/রিপোর কাজ নিয়ে কিনা (টোকেন ও রিপো-তথ্য শুধু তখনই যায়) */
    fun looksGit(chat: String): Boolean {
        val t = chat.lowercase()
        return listOf("github", "repo", "রিপো", "commit", "কমিট", "clone", "git push", "বিল্ড", "apk", "workflow").any { t.contains(it) }
    }

    /** টোকেনধারীর সাম্প্রতিক পুশ-করা রিপোর তালিকা (নতুন থেকে পুরনো, সর্বোচ্চ ৬)। নেটওয়ার্ক-কাজ, তাই ব্যাকগ্রাউন্ড থ্রেডে ডাকতে হবে; ব্যর্থ হলে খালি */
    fun recentRepos(token: String): List<String> = try {
        val cn = URL("https://api.github.com/user/repos?per_page=6&sort=pushed").openConnection() as HttpURLConnection
        cn.connectTimeout = 6000; cn.readTimeout = 6000
        cn.setRequestProperty("Authorization", "Bearer $token")
        cn.setRequestProperty("Accept", "application/vnd.github+json")
        if (cn.responseCode != 200) emptyList() else {
            val a = JSONArray(cn.inputStream.bufferedReader().readText())
            (0 until a.length()).map { a.getJSONObject(it).getString("full_name") }
        }
    } catch (_: Exception) { emptyList() }

    /** repo জানা থাকলে বার্তায় রিপোর নাম যায়; জানা না থাকলে (কিন্তু টোকেন আছে) cands-এর সাম্প্রতিক রিপোর তালিকা যায়, যাতে নতুন সেশন নিজেই ঠিক রিপোটা বেছে নেয় */
    fun handoffText(from: String, chat: String, repo: String = "", token: String = "", cands: List<String> = emptyList(), cred: Pair<String, String>? = null): String {
        val head = "[এটা আগের কথোপকথন ($from থেকে নেওয়া)। এটা পড়ে কাজ যেখানে থেমেছিল সেখান থেকেই চালিয়ে যাও। আমার সর্বশেষ প্রশ্নের উত্তর যদি না পেয়ে থাকি, সেটারই উত্তর দাও।]"
        val gh = when {
            repo.isNotBlank() -> "\n[GitHub রিপো: $repo — এই কাজ এই রিপোতেই। এই সেশনে রিপোটা যোগ (add_repo) করে ক্লোন করে নাও, তারপর কাজ চালাও।]"
            cands.isNotEmpty() -> "\n[GitHub রিপো নির্দিষ্ট করা নেই। আমার সাম্প্রতিক পুশ-করা রিপো (নতুন থেকে পুরনো): ${cands.joinToString(", ")} — চ্যাটের কাজ যে রিপোর, সেটা এখান থেকে বেছে নিয়ে ক্লোন করো; মিল না পেলে আমাকে জিজ্ঞেস করো।]"
            else -> ""
        }
        val cc = cleanChat(chat).let { if (it.length > 40000) it.take(4000) + "\n…[মাঝের অংশ বাদ — খুব লম্বা]…\n" + it.takeLast(36000) else it }
        val body = cc.ifBlank { "[আগের চ্যাটের লেখা কপি করা যায়নি — আমার কাছ থেকে জেনে নাও কাজ কোথায় থেমেছিল।]" }
        val rules = if (repo.isNotBlank() || cands.isNotEmpty() || token.isNotBlank()) RULES_LINE else ""
        return "$head$gh$rules${tokenLine(token)}${loginLine(cred)}\n\n$body"
    }

    /** আগের ট্যাবটা Claude Code চ্যাট (ঠিকানার পথ /code দিয়ে শুরু) এবং গন্তব্য একই সাইটের (যেমন claude.ai) অন্য ওয়ার্কস্পেস কিনা */
    fun isCodeHandoff(fromUrl: String?, to: Site): Boolean = try {
        val f = Uri.parse(fromUrl ?: ""); val t = Uri.parse(to.url)
        val fh = (f.host ?: "").removePrefix("www."); val th = (t.host ?: "").removePrefix("www.")
        fh.isNotEmpty() && fh == th && (f.path ?: "").startsWith("/code")
    } catch (_: Exception) { false }

    /** গন্তব্যে খোলার ঠিকানা: Claude Code চ্যাট হলে ওই সাইটের /code, নইলে ওয়ার্কস্পেসের নিজের ঠিকানা */
    fun handoffUrl(fromUrl: String?, to: Site): String =
        if (isCodeHandoff(fromUrl, to)) "https://" + (Uri.parse(to.url).host ?: "") + "/code" else to.url

    /** লগইন করা অ্যাকাউন্টের ইমেইল ওই সাইটের নিজের (একই ডোমেইনের) API থেকে আনতে শুরু করে; ফল window.__tbEmail-এ বসে (কিছুক্ষণ পর EMAIL_READ_JS দিয়ে পড়তে হয়) */
    const val EMAIL_JS = """(function(){try{window.__tbEmail=window.__tbEmail||'';var ep=['/api/account','/api/bootstrap','/api/auth/session','/api/me','/api/user','/api/users/me','/api/v1/me'];var re=/"(?:email_address|email|emailAddress|user_email)"\s*:\s*"([^"@\s\\]+@[^"\s\\]+\.[^"\s\\]+)"/;var dom=function(){try{if(location.hostname.indexOf('google.')<0)return;var els=document.querySelectorAll('[aria-label*="@"],[title*="@"]');var r2=/([A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,})/;for(var k=0;k<els.length;k++){var tx=els[k].getAttribute('aria-label')||els[k].getAttribute('title')||'';var mm=r2.exec(tx);if(mm){window.__tbEmail=mm[1];return}}}catch(e){}};var txt=function(){try{if(window.__tbEmail)return;var bt=(document.body&&document.body.innerText)||'';var m=/e-?mail address\s*([A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,})/i.exec(bt);if(m)window.__tbEmail=m[1]}catch(e){}};var idb=function(){try{if(window.__tbEmail||!indexedDB.databases)return;indexedDB.databases().then(function(l){var ok=false;for(var q=0;q<l.length;q++){if(l[q].name==='firebaseLocalStorageDb')ok=true}if(!ok)return;var rq=indexedDB.open('firebaseLocalStorageDb');rq.onsuccess=function(){try{var db=rq.result;if(!db.objectStoreNames.contains('firebaseLocalStorage')){db.close();return}var g=db.transaction('firebaseLocalStorage','readonly').objectStore('firebaseLocalStorage').getAll();g.onsuccess=function(){try{var a=g.result||[];for(var k=0;k<a.length;k++){var v=a[k]&&a[k].value;if(v&&v.email&&!window.__tbEmail)window.__tbEmail=v.email}}catch(e){}db.close()}}catch(e){}}}).catch(function(){})}catch(e){}};var ls=function(){try{if(window.__tbEmail)return;for(var q=0;q<localStorage.length;q++){var k=localStorage.key(q)||'';if(k.indexOf('firebase:authUser:')!==0)continue;var v=JSON.parse(localStorage.getItem(k)||'{}');if(v.email){window.__tbEmail=v.email;return}}}catch(e){}};ls();idb();var go=function(i){if(window.__tbEmail)return;if(i>=ep.length){dom();txt();return}fetch(ep[i],{credentials:'include',headers:{'Accept':'application/json'}}).then(function(r){return r.ok?r.text():''}).then(function(t){var m=re.exec(t||'');if(m)window.__tbEmail=m[1];else go(i+1)}).catch(function(){go(i+1)})};go(0);return 'started'}catch(e){return 'err'}})()"""
    const val EMAIL_READ_JS = """(function(){try{return window.__tbEmail||''}catch(e){return ''}})()"""

    /** পাতায় থাকা প্রথম GitHub রিপোর লিংক থেকে "মালিক/রিপো" বের করে (সেটিংসে রিপো না দেওয়া থাকলে চেষ্টা করে); না পেলে খালি */
    const val REPO_JS = """(function(){try{var bad=['settings','apps','login','orgs','marketplace','features','topics','sponsors','notifications'];var a=document.querySelectorAll('a[href*="github.com/"]');for(var i=0;i<a.length;i++){var m=(a[i].href||'').match(/^https:\/\/github\.com\/([\w.-]+)\/([\w.-]+)/);if(m&&bad.indexOf(m[1])<0)return m[1]+'/'+m[2]}return ''}catch(e){return ''}})()"""
}
