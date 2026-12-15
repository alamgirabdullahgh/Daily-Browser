package com.rahcare.termuxbrowser

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Base64
import android.webkit.WebView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 📄 "পাতার লেখা পড়ে পাঠাও": যে পাতা খোলা আছে (যেমন JavaScript-এ লোড হওয়া শেয়ার-করা Claude Code সেশন) তার পুরো লেখা
 * নিজে স্ক্রল করে সংগ্রহ করে (অলস-লোড/ভার্চুয়াল লিস্টও), ক্লিপবোর্ডে কপি করে আর daily-ruqyah রিপোর media-inbox ব্রাঞ্চে
 * inbox/page-dumps/ এ জমা রাখে, যাতে Claude রিপো থেকে পড়তে পারে। কোনো JavaScript-ব্রিজ খোলা হয় না (পেজ থেকে ডাকার পথ নেই);
 * অ্যাপ নিজে পোলিং করে ফল পড়ে। টোকেন শুধু অ্যাপের Keystore থেকে, কোথাও লেখা হয় না।
 */
object PageDump {
    const val REPO = "alamgirabdullahgh/daily-ruqyah"
    const val BRANCH = "media-inbox"

    /** পেজে async চলে, ফল window.__pd-তে রাখে; ডলার-চিহ্ন নেই (Kotlin raw string) */
    private const val START = """(function(){
  var pd=window.__pd={done:false,text:'',steps:0};
  var seen={},order=[];
  function addText(t){
    var ls=String(t||'').split('\n');
    for(var i=0;i<ls.length;i++){var l=ls[i].replace(/\s+$/,'');if(!l.trim())continue;
      if(!seen[l]){seen[l]=1;order.push(l);}}
  }
  function snap(){
    try{addText(document.body?document.body.innerText:'');}catch(e){}
    try{var all=document.querySelectorAll('*'),n=0;
      for(var i=0;i<all.length&&n<400;i++){var sr=all[i].shadowRoot;if(sr){n++;addText(sr.textContent);}}}catch(e){}
    try{var fr=document.querySelectorAll('iframe');
      for(var j=0;j<fr.length;j++){try{var d=fr[j].contentDocument;if(d&&d.body)addText(d.body.innerText);}catch(e){}}}catch(e){}
  }
  function scroller(){
    var best=document.scrollingElement||document.documentElement,bh=best.scrollHeight;
    try{var all=document.querySelectorAll('*');
      for(var i=0;i<all.length&&i<6000;i++){var e=all[i];
        if(e.scrollHeight>e.clientHeight+80&&e.clientHeight>150){
          var o=getComputedStyle(e).overflowY;
          if((o==='auto'||o==='scroll'||o==='overlay')&&e.scrollHeight>bh){best=e;bh=e.scrollHeight;}}}}catch(e){}
    return best;
  }
  var sc=scroller(),orig=sc.scrollTop,pos=0,stuck=0,last=-1;
  sc.scrollTop=0;
  function step(){
    snap();pd.steps++;
    var h=sc.clientHeight||600,mx=sc.scrollHeight-sc.clientHeight;
    if(pos>=mx-2){ if(stuck>=2||sc.scrollHeight===last){finish();return;} stuck++; }
    last=sc.scrollHeight;
    pos=Math.min(pos+Math.floor(h*0.7),Math.max(mx,0));
    sc.scrollTop=pos;
    if(pd.steps>600){finish();return;}
    setTimeout(step,380);
  }
  function finish(){
    snap();try{sc.scrollTop=orig;}catch(e){}
    pd.text=order.join('\n');pd.done=true;
  }
  setTimeout(step,250);
  return 'started';
})()"""

    private const val READ = """(function(){var p=window.__pd;
  if(!p||!p.done)return '';
  return JSON.stringify({u:location.href,t:document.title,x:p.text,s:p.steps});})()"""

    fun run(act: Activity, web: WebView) {
        Toast.makeText(act, "📄 পাতা স্ক্রল করে পড়ছি… (পুরো পাতা শেষ হওয়া পর্যন্ত অপেক্ষা করুন)", Toast.LENGTH_LONG).show()
        web.evaluateJavascript(START, null)
        poll(act, web, 0)
    }

    private fun poll(act: Activity, web: WebView, n: Int) {
        web.postDelayed({
            web.evaluateJavascript(READ) { raw ->
                val s = Sites.unquote(raw)
                if (s.isEmpty()) {
                    if (n < 400) poll(act, web, n + 1)
                    else Toast.makeText(act, "📄 সময় শেষ — পাতা শেষ পর্যন্ত পড়া গেল না", Toast.LENGTH_LONG).show()
                } else done(act, s)
            }
        }, 700)
    }

    private fun done(act: Activity, json: String) {
        val j = try { JSONObject(json) } catch (_: Exception) { Toast.makeText(act, "📄 ফল পড়তে ভুল", Toast.LENGTH_LONG).show(); return }
        val text = j.optString("x").take(2_500_000)
        val doc = "# " + j.optString("t") + "\n" + j.optString("u") + "\n\n" + text + "\n"
        try {
            (act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("page", doc.take(900_000)))
        } catch (_: Exception) {}
        val tok = Secret.get(act)
        if (tok.isBlank()) {
            Toast.makeText(act, "📄 ${text.length} অক্ষর কপি হয়েছে (GitHub টোকেন সেট নেই, তাই রিপোতে যায়নি)", Toast.LENGTH_LONG).show(); return
        }
        Thread {
            val path = "inbox/page-dumps/" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date()) + ".md"
            val ok = try {
                val body = JSONObject().put("message", "page-dump: " + j.optString("t").take(60)).put("branch", BRANCH)
                    .put("content", Base64.encodeToString(doc.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
                val cn = URL("https://api.github.com/repos/$REPO/contents/$path").openConnection() as HttpURLConnection
                cn.requestMethod = "PUT"; cn.connectTimeout = 15000; cn.readTimeout = 60000; cn.doOutput = true
                cn.setRequestProperty("Authorization", "Bearer $tok")
                cn.setRequestProperty("Accept", "application/vnd.github+json")
                cn.setRequestProperty("Content-Type", "application/json")
                cn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val c = cn.responseCode; cn.disconnect(); c == 200 || c == 201
            } catch (_: Exception) { false }
            act.runOnUiThread {
                Toast.makeText(act, if (ok) "📄 ${text.length} অক্ষর পাঠানো হলো: $BRANCH/$path (কপিও হয়েছে)" else "📄 কপি হয়েছে, কিন্তু GitHub-এ যায়নি", Toast.LENGTH_LONG).show()
            }
        }.start()
    }
}
