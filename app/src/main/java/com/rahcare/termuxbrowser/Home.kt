package com.rahcare.termuxbrowser

import android.content.Context

/** ব্রাউজারের হোম পেজ: Termux কমান্ড বাটন + চলমান কাজ */
object Home {
    const val BASE = "https://termux.home/"
    const val JOB = BASE + "job/"

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun mark(j: Job) = when (j.status) { "running" -> "চলছে…"; "ok" -> "সম্পন্ন"; "stopped" -> "বন্ধ করা হয়েছে"; else -> "ব্যর্থ" }

    /** একটি কাজের বর্তমান অবস্থা (JSON) — কাজের ট্যাবের পাতা এটা দিয়ে নিজেকে আঁকে */
    fun state(j: Job): String = org.json.JSONObject().put("s", j.status).put("p", j.progress()).put("tot", j.total).put("o", j.text())
        .put("t0", j.time).put("t1", j.end).toString()

    /** হোম পেজের কাজের তালিকা: প্রতিটিতে চাপলে সেই কাজের ট্যাব খোলে */
    fun jobsHtml(): String {
        if (Jobs.list.isEmpty()) return "<div class=empty>এখনো কিছু চালানো হয়নি।</div>"
        val more = if (Jobs.list.size > 10) "<p class=m>…আরও ${Jobs.list.size - 10}টি পুরনো কাজ আছে (ওপরের 🗑 দিয়ে শেষ হওয়াগুলো মুছুন)</p>" else ""
        return Jobs.list.asReversed().take(10).joinToString("") { j ->
            val dot = when (j.status) { "running" -> "#f59e0b"; "ok" -> "#16a34a"; "stopped" -> "#6b7280"; else -> "#dc2626" }
            val bar = when {
                j.status == "ok" -> "<div class=mb><i class=okb></i></div>"
                j.status == "stopped" -> "<div class=mb><i class=sb></i></div>"
                j.status != "running" -> "<div class=mb><i class=fb></i></div>"
                j.progress() >= 0 -> "<div class=mb><i style='width:${j.progress()}%'></i></div>"
                else -> "<div class=mb><i class=ind></i></div>"
            }
            val last = j.lastLine()
            "<div class=jw><a class='job${if (j.status == "running") " r" else ""}' href='termux://job/${j.key}'><b><span class=dot style='background:$dot'></span>${esc(j.title)}</b> " +
                "<span class=m>${mark(j)} · ${j.elapsed()} সেকেন্ড${if (j.status == "running" && j.stepCount() > 0) " · ধাপ ${j.stepCount()}/${maxOf(j.total, j.stepCount())}" else ""}</span>$bar" +
                (if (last.isNotBlank()) "<div class=ll>${esc(last)}</div>" else "") + "</a>" +
                (if (j.status == "running") "<a class=kl href='termux://kill/${j.key}'>⏹ থামান</a>" else "") + "</div>"
        } + more
    }

    /** একটি কাজের নিজস্ব ট্যাব: শিরোনাম, অবস্থা, মোট প্রগ্রেস বার, ধাপ-গণনা, আর প্রতিটি ধাপ হেডিং হিসেবে — চাপলে ভেতরের আউটপুট খোলে */
    fun jobHtml(j: Job): String = """<!doctype html><html><head><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1">
<style>
:root{--bg:#f3f4f6;--card:#fff;--tx:#111827;--mu:#6b7280;--ln:#e5e7eb;--code:#0b1220;--cx:#d1fae5}
@media(prefers-color-scheme:dark){:root{--bg:#0b1020;--card:#151b2e;--tx:#e5e7eb;--mu:#94a3b8;--ln:#232b45;--code:#05080f;--cx:#bbf7d0}}
body{font-family:system-ui,-apple-system,"Noto Sans Bengali",sans-serif;margin:0;padding:14px;background:var(--bg);color:var(--tx)}
.top{display:flex;align-items:center;gap:10px}h1{font-size:18px;margin:0;flex:1;word-break:break-word}
.chip{font-size:12px;font-weight:700;padding:4px 10px;border-radius:99px;background:#fef3c7;color:#92400e;white-space:nowrap}
.chip.ok{background:#dcfce7;color:#166534}.chip.fail{background:#fee2e2;color:#991b1b}.chip.stopped{background:#e5e7eb;color:#374151}
.sum{display:flex;justify-content:space-between;color:var(--mu);font-size:13px;margin:10px 0 4px}.sum b{color:var(--tx)}
.bar{height:9px;background:var(--ln);border-radius:5px;overflow:hidden;margin:2px 0 14px}
.bar i{display:block;height:100%;background:#2563eb;border-radius:5px;transition:width .35s}
.bar i.ind{width:30%;animation:mv 1.1s ease-in-out infinite}
@keyframes mv{0%{margin-left:-30%}100%{margin-left:100%}}
.bar.ok i{background:#16a34a}.bar.fail i{background:#dc2626}.bar.stopped i{background:#9ca3af}
details.cmd{margin-bottom:12px}details.cmd summary{font-size:12px;color:var(--mu);cursor:pointer}
code.c{display:block;background:var(--ln);border-radius:8px;padding:8px;font-size:11.5px;word-break:break-all;margin-top:6px;max-height:140px;overflow:auto;white-space:pre-wrap}
.step{background:var(--card);border:1px solid var(--ln);border-radius:12px;margin-bottom:8px;overflow:hidden}
.step summary{list-style:none;display:flex;gap:10px;align-items:flex-start;padding:11px 12px;cursor:pointer;-webkit-tap-highlight-color:transparent}
.step summary::-webkit-details-marker{display:none}
.ic{flex:none;width:22px;height:22px;border-radius:50%;display:flex;align-items:center;justify-content:center;font-size:12px;font-weight:800;color:#fff;background:#16a34a;margin-top:1px}
.ic.run{background:#f59e0b;animation:sp 1.2s linear infinite}.ic.fail{background:#dc2626}.ic.stopped{background:#9ca3af}
@keyframes sp{0%{opacity:1}50%{opacity:.45}100%{opacity:1}}
.tt{flex:1;min-width:0}.tt b{font-size:14px;font-weight:600;word-break:break-word}
.hint{display:block;color:var(--mu);font:11.5px ui-monospace,monospace;margin-top:3px;overflow:hidden;white-space:nowrap;text-overflow:ellipsis}
.chev{flex:none;color:var(--mu);font-size:12px;margin-top:3px;transition:transform .15s}details[open]>summary .chev{transform:rotate(90deg)}
.step pre{background:var(--code);color:var(--cx);margin:0;padding:10px 12px;font-size:12px;line-height:1.45;white-space:pre-wrap;word-break:break-all;max-height:300px;overflow:auto}
.pend{color:var(--mu);font-size:13px;padding:6px 4px}
</style></head><body>
<div class=top><h1>${esc(j.title)}</h1><span id=st class=chip>চলছে…</span></div>
<div class=sum><span id=sc></span><span><b id=pc></b> <span id=el></span></span></div>
<div class=bar id=bar><i id=pb class=ind></i></div>
<details class=cmd><summary>কমান্ডের কোড দেখুন</summary><code class=c>${esc(j.script)}</code></details>
<div id=steps></div>
<script>
var S=${state(j)},OPEN={};
function two(n){return n<10?'0'+n:n}
function fmt(s){s=Math.floor(s);return Math.floor(s/60)+':'+two(s%60)}
function esc(x){return String(x).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;')}
function tick(){document.getElementById('el').textContent='· '+fmt(((S.t1||Date.now())-S.t0)/1000)}
function upd(x){S=x;draw()}
function parse(t){var L=(t||'').split('\n'),st=[],c=null;
 for(var i=0;i<L.length;i++){var l=L[i];
  if(l.indexOf('▸ ')===0){c={t:l.slice(2).trim(),b:[]};st.push(c)}
  else{if(!c){if(!l.trim())continue;c={t:'শুরু',b:[]};st.push(c)}c.b.push(l)}}
 return st}
function lastLine(b){for(var i=b.length-1;i>=0;i--){if(b[i].trim())return b[i].trim()}return ''}
function draw(){
 var run=S.s==='running',steps=parse(S.o),T=Math.max(S.tot||0,steps.length,1);
 var st=document.getElementById('st'),bar=document.getElementById('bar'),pb=document.getElementById('pb');
 var cls=S.s==='ok'?' ok':S.s==='fail'?' fail':S.s==='stopped'?' stopped':'';
 st.className='chip'+cls;
 st.textContent=run?'চলছে…':S.s==='ok'?'সম্পন্ন ✓':S.s==='stopped'?'বন্ধ করা হয়েছে ■':'ব্যর্থ ✗';
 bar.className='bar'+cls;
 var done=S.s==='ok'?T:Math.max(0,steps.length-1);
 if(run&&S.p<0){pb.className='ind';pb.style.width=''}
 else{pb.className='';pb.style.width=(S.s==='ok'?100:(S.p<0?(steps.length?Math.round(done/T*100):0):S.p))+'%'}
 document.getElementById('sc').textContent=S.s==='ok'?'সব ধাপ সম্পন্ন ('+T+'/'+T+')':'ধাপ: '+done+'/'+T+' সম্পন্ন';
 document.getElementById('pc').textContent=S.s==='ok'?'100%':(S.p>=0?S.p+'%':'');
 var h='';
 for(var i=0;i<steps.length;i++){
  var last=i===steps.length-1,ic,k;
  if(!last||S.s==='ok'){ic='✓';k=''}else if(run){ic='●';k=' run'}else if(S.s==='fail'){ic='✕';k=' fail'}else{ic='■';k=' stopped'}
  var body=steps[i].b.join('\n').trim();
  var open=OPEN[i]!==undefined?OPEN[i]:(last&&S.s==='fail');
  var hint=(last&&run)?lastLine(steps[i].b):'';
  h+='<details class=step'+(open?' open':'')+' ontoggle="OPEN['+i+']=this.open"><summary><span class="ic'+k+'">'+ic+'</span><span class=tt><b>'+esc(steps[i].t)+'</b>'+(hint&&!open?'<span class=hint>'+esc(hint)+'</span>':'')+'</span><span class=chev>▶</span></summary><pre>'+(body?esc(body):'(এখনো আউটপুট নেই)')+'</pre></details>';
 }
 if(!steps.length)h='<div class=pend>শুরু হচ্ছে…</div>';
 else if(run&&T>steps.length)h+='<div class=pend>○ আরও '+(T-steps.length)+'টি ধাপ বাকি</div>';
 document.getElementById('steps').innerHTML=h;
 tick()
}
setInterval(function(){if(S.s==='running')tick()},1000);
draw();
</script></body></html>"""

    private fun mono(s: String): String = if (s.isBlank()) "•" else esc(String(Character.toChars(s.trim().codePointAt(0))).uppercase())

    /** ওয়ার্কস্পেসের নাম জিমেইল হলে শেষের @gmail.com বাদ দিয়ে দেখায় (অন্য ডোমেইনের ইমেইল পুরোটাই) */
    private fun shortName(n: String): String = if (n.endsWith("@gmail.com", ignoreCase = true)) n.dropLast("@gmail.com".length) else n

    fun html(c: Context): String {
        val ready = Runner.installed(c) && Runner.hasPermission(c)
        val cmds = Store.all(c)
        val sites0 = Sites.all(c)
        val rsv = sites0.firstOrNull { Sites.isReserve(c, it) }
        val sites = sites0.filter { it !== rsv }
        val cards = cmds.joinToString("") { d ->
            "<div class=card><a class=run href='termux://run/${d.id}'><span class=mo>${mono(d.title)}</span><span class=nm>${esc(d.title)}</span></a>" +
                "<a class=ed href='termux://edit/${d.id}'>✎</a></div>"
        }
        fun siteCard(s: Site) =
            "<div class=card><a class=run href='termux://site/${s.id}'><span class='mo w'>${mono(shortName(s.name))}</span><span class=nm>${esc(shortName(s.name))}</span></a>" +
                "<a class=ed href='termux://siteedit/${s.id}'>✎</a></div>"
        // ওয়ার্কস্পেস বড় ক্যাটাগরিতে (কোডিং/অডিও/ইমেজ/ভিডিও এজেন্ট), প্রতিটা ক্লিকে খোলে (<details>); ভেতরে এজেন্ট অনুযায়ী উপ-হেডিং (Claude/Gemini/Grok)
        val siteSection = if (sites.isEmpty()) "<h2>ওয়ার্কস্পেস</h2><div class=empty>এখনো কোনো ওয়ার্কস্পেস নেই। যেকোনো সাইট খুলে মেনু › ওয়ার্কস্পেস থেকে যোগ করুন, বা নিচের বোতামে ঠিকানা দিন।</div>" else {
            val b = StringBuilder()
            for (cat in AgentBus.CATEGORIES) {
                val agentsInCat = AgentBus.ORDER.filter { AgentBus.groupOf(it) == cat }
                val l = sites.filter { val a = AgentBus.agentOf(it); a != null && AgentBus.groupOf(a) == cat }
                if (l.isEmpty()) continue
                val inner = if (agentsInCat.size > 1) {
                    agentsInCat.joinToString("") { ag ->
                        val la = sites.filter { AgentBus.agentOf(it) == ag }
                        if (la.isEmpty()) "" else "<h3>${esc(AgentBus.label(ag))}<span class=m>${la.size}</span></h3><div class=g>${la.joinToString("") { siteCard(it) }}</div>"
                    }
                } else "<div class=g>${l.joinToString("") { siteCard(it) }}</div>"
                b.append("<details class=cat><summary>${esc(AgentBus.categoryLabel(cat))}<span class=m>${l.size}</span></summary>$inner</details>")
            }
            val rest = sites.filter { AgentBus.agentOf(it) == null }
            if (rest.isNotEmpty()) b.append("<details class=cat open><summary>${if (rest.size == sites.size) "ওয়ার্কস্পেস" else "অন্যান্য ওয়ার্কস্পেস"}<span class=m>${rest.size}</span></summary><div class=g>${rest.joinToString("") { siteCard(it) }}</div></details>")
            b.toString()
        }
        val rsvRow = if (rsv == null) "" else "<div class=rsv><a class=run href='termux://site/${rsv.id}'><span class='mo w'>R</span><span class=nm>Reserve</span><span class=m>অটো-ক্লিক মেরামত</span></a><a class=ed href='termux://siteedit/${rsv.id}'>✎</a></div>"
        val setupBtn = "<a class=add href='termux://setup'>⚡ এক চাপে সেটআপ</a>"
        val bm = Bookmarks.all(c).take(12)
        val bmSection = if (bm.isEmpty()) "" else "<h2>বুকমার্ক</h2><div class=g>" + bm.joinToString("") { b ->
            "<div class=card><a class=run href=\"${esc(b.second)}\"><span class='mo b'>${mono(b.first)}</span><span class=nm>${esc(b.first.take(30))}</span></a></div>" } + "</div>"
        val warn = if (ready && Runner.verified(c)) "" else if (ready)
            "<div class=warn><b>Termux সংযোগ বাকি</b><span>নিচের বোতামে চাপলে কমান্ড কপি হয়ে Termux খুলবে। সেখানে লম্বা চেপে Paste করে Enter দিন।</span>$setupBtn</div>"
        else
            "<div class=warn><b>সেটআপ দরকার</b><span>Termux (F-Droid) ইনস্টল করে মেনু › অ্যাপ › অনুমতি থেকে \"Run commands in Termux environment\" দিন, তারপর নিচের বোতাম চাপুন।</span>$setupBtn</div>"
        // Chrome-এর "মোস্ট ভিজিটেড"-এর জায়গায়: বুকমার্ক, তারপর ওয়ার্কস্পেস (সর্বোচ্চ ৮টি)
        val tileList = Bookmarks.all(c).map { Pair(it.first, esc(it.second)) } + sites.map { Pair(shortName(it.name), "termux://site/${it.id}") }
        val defaults = listOf("YouTube" to "https://www.youtube.com/", "Google" to "https://www.google.com/", "Wikipedia" to "https://www.wikipedia.org/", "GitHub" to "https://github.com/",
            "Facebook" to "https://www.facebook.com/", "Instagram" to "https://www.instagram.com/", "X" to "https://x.com/", "Amazon" to "https://www.amazon.com/")
        val tileAll = tileList + defaults.filter { d -> tileList.none { it.second == d.second } }
        val tilesHtml = tileAll.take(7).joinToString("") { t ->
            // ওয়েবসাইটের টাইলে সাইটের লোগো (না পেলে অক্ষরটাই থাকে); ওয়ার্কস্পেসে অক্ষরই থাকে, নইলে সব claude.ai একরকম দেখাত
            val host = if (t.second.startsWith("https://")) t.second.removePrefix("https://").substringBefore('/') else ""
            val logo = if (host.isEmpty()) "" else "<img alt='' src=\"https://$host/favicon.ico\" onerror='this.remove()'>"
            "<a class=sc href=\"${t.second}\"><span class=ci>${mono(t.first)}$logo</span><span class=lb>${esc(t.first.take(18))}</span></a>"
        }
        return """<!doctype html><html><head><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1">
<style>
:root{--bg:#E8E8E8;--card:#F9F9F9;--tx:#1B1B1B;--mu:#474747;--ln:#DBDBDB;--pr:#0E6D35;--pc:#D2E8D3;--on:#00210B;--btn:#fff;--sbg:#C8D5CC}
@media(prefers-color-scheme:dark){:root{--bg:#131313;--card:#1F1F1F;--tx:#E2E2E2;--mu:#C6C6C6;--ln:#444746;--pr:#7ADB8F;--pc:#00522A;--on:#D2E8D3;--btn:#003919;--sbg:#2B3A30}}
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
body{font-family:Roboto,system-ui,-apple-system,"Noto Sans Bengali",sans-serif;margin:0;padding:0 16px 32px;background:var(--bg);color:var(--tx);-webkit-font-smoothing:antialiased}
.logo{text-align:center;font-size:40px;line-height:80px;height:80px;font-weight:500;letter-spacing:-1.2px;margin:28px 0 28px;color:var(--tx)}
.sb{display:flex;align-items:center;margin:0 0;height:62px;border-radius:31px;background:var(--sbg);padding:0 18px;color:var(--tx);text-decoration:none;font-size:16px;gap:14px}.sb .t{flex:1;color:var(--mu)}.sb svg{width:24px;height:24px;fill:var(--tx);flex:none}
.qa{display:flex;gap:12px;margin:14px 0 0}.qa a{flex:1;height:56px;border-radius:28px;background:var(--sbg);display:flex;align-items:center;justify-content:center;gap:10px;color:var(--tx);text-decoration:none;font-size:16px}.qa svg{width:24px;height:24px;fill:var(--tx)}
.shc{background:var(--card);border-radius:24px;margin-top:14px;padding:18px 8px 14px}
.sg{display:grid;grid-template-columns:repeat(4,1fr);gap:16px 0;margin:0}
.sc{display:flex;flex-direction:column;align-items:center;text-decoration:none;color:var(--tx);min-width:0}
.ci{width:56px;height:56px;border-radius:50%;background:var(--bg);display:flex;align-items:center;justify-content:center;font-weight:500;font-size:20px;color:var(--pr);position:relative;overflow:hidden}
.ci img{position:absolute;left:12px;top:12px;width:32px;height:32px;background:var(--bg)}
.lb{font-size:13px;margin-top:8px;max-width:86px;overflow:hidden;white-space:nowrap;text-overflow:ellipsis;color:var(--mu)}
.dh{display:flex;align-items:center;justify-content:space-between;margin:38px 0 8px;font-size:16px;color:var(--mu)}
.stats{display:flex;gap:8px;flex-wrap:wrap;margin:4px 0 4px}
.stat{background:var(--card);border-radius:100px;padding:6px 14px;font-size:12.5px;color:var(--mu)}.stat b{margin-right:4px;color:var(--tx);font-weight:500}
h2{font-size:14px;font-weight:500;color:var(--mu);margin:26px 4px 10px;display:flex;align-items:center;justify-content:space-between}
.m{color:var(--mu);font-size:13px}
details.cat{margin:12px 0 0;background:var(--card);border-radius:16px;overflow:hidden}
details.cat summary{list-style:none;cursor:pointer;padding:14px 16px;font-size:15px;font-weight:500;display:flex;align-items:center;justify-content:space-between;gap:8px}
details.cat summary::-webkit-details-marker{display:none}
details.cat summary::after{content:'▸';color:var(--mu);font-size:13px;margin-left:auto;transition:transform .15s}
details.cat[open] summary::after{transform:rotate(90deg)}
details.cat summary .m{margin-left:auto;margin-right:4px}
details.cat>.g,details.cat>h3,details.cat>h3+.g{padding-left:12px;padding-right:12px}
details.cat>.g:last-child,details.cat>h3+.g:last-child{padding-bottom:12px}
details.cat h3{font-size:12px;font-weight:500;color:var(--mu);margin:4px 12px 8px}
details.cat h3 .m{margin-left:6px}
.ib{padding:0 12px 12px}.ib .add{margin-top:8px}
.g{display:grid;grid-template-columns:repeat(2,1fr);gap:10px;margin-bottom:10px}@media(min-width:560px){.g{grid-template-columns:repeat(3,1fr)}}
.card{position:relative;background:var(--bg);border-radius:16px;overflow:hidden}
.run{display:flex;align-items:center;gap:10px;min-height:62px;padding:11px 28px 11px 11px;color:var(--tx);text-decoration:none}
.mo{flex:none;width:36px;height:36px;border-radius:50%;display:flex;align-items:center;justify-content:center;font-weight:500;font-size:16px;color:var(--on);background:var(--pc)}
.nm{font-size:14px;font-weight:500;line-height:1.3;overflow-wrap:anywhere}
.ed{position:absolute;top:2px;right:2px;padding:6px 9px;color:var(--mu);text-decoration:none;font-size:12px;opacity:.7}
.rsv{position:relative;background:var(--card);border-radius:16px;margin-top:16px}.rsv .run{min-height:48px;padding-top:6px;padding-bottom:6px}.rsv .nm{flex:none}.rsv .m{margin-left:auto;font-size:11.5px}
.add{display:flex;align-items:center;justify-content:center;gap:6px;padding:13px;background:var(--bg);color:var(--pr);border:1px solid var(--ln);border-radius:100px;text-decoration:none;font-size:14px;font-weight:500;margin-top:12px}
.warn{background:var(--card);color:var(--tx);border-radius:16px;padding:16px;margin:20px 0 0;font-size:14px;line-height:1.5}
.warn b{display:block;font-size:15px;font-weight:500;margin-bottom:4px}.warn span{display:block;margin-bottom:12px;color:var(--mu)}
.warn .add{background:var(--pr);color:var(--btn);border:0;margin-top:0}
.job{display:block;text-decoration:none;color:inherit;background:var(--card);border-radius:16px;padding:12px 14px;margin-bottom:9px}
.job b{font-size:14px;font-weight:500}.job .m{display:block;margin-top:3px;font-size:12px}
.mb{height:4px;background:var(--ln);border-radius:2px;overflow:hidden;margin:8px 0 2px}.mb i{display:block;height:100%;background:var(--pr);border-radius:2px}.mb i.ind{width:30%;animation:mv 1.1s ease-in-out infinite}.mb i.okb{width:100%;background:#16a34a}.mb i.fb{width:100%;background:#dc2626}.mb i.sb{width:100%;background:#9ca3af}
.jw{position:relative}.job.r{padding-right:92px}.kl{position:absolute;right:10px;top:10px;font-size:12px;font-weight:500;color:#991b1b;background:#fee2e2;border-radius:100px;padding:5px 12px;text-decoration:none}
.clr{font-size:12px;font-weight:500;color:#dc2626;text-decoration:none}
@keyframes mv{0%{margin-left:-30%}100%{margin-left:100%}}
.ll{color:var(--mu);font:11.5px ui-monospace,monospace;margin-top:5px;overflow:hidden;white-space:nowrap;text-overflow:ellipsis}.dot{display:inline-block;width:8px;height:8px;border-radius:50%;margin-right:7px}
.empty{background:var(--card);border-radius:16px;padding:14px;color:var(--mu);font-size:13px;margin-bottom:10px;line-height:1.5}
</style></head><body>
<div class=logo>Daily Browser</div>
<a class=sb href='termux://search'><svg viewBox='0 0 24 24'><path d='M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z'/></svg><span class=t>Search Google or type URL</span><svg viewBox='0 0 24 24'><path d='M12,14c1.66,0 3,-1.34 3,-3V5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3zM17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11H5c0,3.41 2.72,6.23 6,6.72V21h2v-3.28c3.28,-0.48 6,-3.3 6,-6.72h-1.7z'/></svg><svg viewBox='0 0 24 24'><path d='M20,4h-3.17L15,2H9L7.17,4H4C2.9,4 2,4.9 2,6v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6C22,4.9 21.1,4 20,4zM20,18H4V6h4.05l1.83,-2h4.24l1.83,2H20V18zM12,7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5 5,-2.24 5,-5S14.76,7 12,7zM12,15c-1.66,0 -3,-1.34 -3,-3s1.34,-3 3,-3 3,1.34 3,3S13.66,15 12,15z'/></svg></a>
<div class=qa><a href='https://www.google.com/search?udm=50'><svg viewBox='0 0 24 24'><path d='M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 11.99,14 9.5,14z'/></svg>AI Mode</a><a href='termux://incognito'><svg viewBox='0 0 24 24'><path d='M17.06,13c-1.86,0 -3.42,1.33 -3.82,3.1 -0.95,-0.41 -1.82,-0.3 -2.48,-0.01C10.35,14.31 8.79,13 6.94,13c-2.22,0 -4,1.78 -4,4s1.78,4 4,4c2.02,0 3.66,-1.49 3.94,-3.43 0.34,-0.28 1.06,-0.62 2.24,0.01C13.4,19.51 15.04,21 17.06,21c2.22,0 4,-1.78 4,-4s-1.78,-4 -4,-4zM6.94,19.86c-1.56,0 -2.81,-1.26 -2.81,-2.81s1.26,-2.81 2.81,-2.81 2.81,1.26 2.81,2.81 -1.25,2.81 -2.81,2.81zM17.06,19.86c-1.56,0 -2.81,-1.26 -2.81,-2.81s1.26,-2.81 2.81,-2.81 2.81,1.26 2.81,2.81 -1.26,2.81 -2.81,2.81zM22,10.5H2V12h20v-1.5zM15.5,2.5h-7L7,9.5h10l-1.5,-7z'/></svg>Incognito</a></div>
<div class=shc><div class=sg>$tilesHtml<a class=sc href='termux://siteedit/new'><span class=ci><svg viewBox='0 0 24 24' width=24 height=24 style='fill:var(--tx)'><path d='M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z'/></svg></span><span class=lb>Add new</span></a></div></div>
<div class=dh><span>আপনার কাজ</span></div>
<div class=stats><div class=stat><b>${sites.size}</b>ওয়ার্কস্পেস</div><div class=stat><b>${cmds.size}</b>কমান্ড</div><div class=stat><b>${Jobs.list.count { it.status == "running" }}</b>চলছে</div></div>
$warn
$rsvRow$siteSection<a class=add href='termux://siteedit/new'>＋ নতুন ওয়ার্কস্পেস</a>
<details class=cat id=tcmd><summary>Termux Command<span class=m>${cmds.size}</span></summary><div class=g>$cards</div><div class=ib><a class=add href='termux://edit/new'>＋ নতুন কমান্ড</a><a class=add href='termux://chain/x'>▶ কয়েকটা কমান্ড ক্রমানুসারে চালান</a></div></details>
<h2>কাজ <a class=clr href='termux://clear/all'>শেষ হওয়াগুলো মুছুন</a></h2><div id=jobs>${jobsHtml()}</div>
</body></html>"""
    }
}
