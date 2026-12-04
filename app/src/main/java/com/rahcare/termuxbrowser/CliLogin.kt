package com.rahcare.termuxbrowser

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * CLI চ্যাট-পাতার (127.0.0.1) লগইন সাহায্যকারী।
 * ১) চ্যাট-পাতা সংরক্ষিত জিমেইল দেখায়/নতুন জিমেইল+পাসওয়ার্ড জমা দেয় (Keystore-এনক্রিপ্টেড Creds-এ)।
 * ২) CLI-র লগইন-লিংক খোলা ট্যাবে accounts.google.com এলে ইমেইল → পাসওয়ার্ড → অনুমতি নিজে চলে (AutoLogin-এর একই স্ক্রিপ্ট)।
 * ৩) শেষে Google কোড-পাতায় (codeassist.google.com/authcode?code=…) পৌঁছালে ঠিকানা থেকে কোড তুলে চ্যাট-সার্ভারে (CLI-র কাছে) পাঠায় —
 *    কপি-পেস্ট লাগে না; তারপর চ্যাট-ট্যাবে ফেরে।
 * নিরাপত্তা: পাসওয়ার্ড শুধু accounts.google.com-এ বসে; ১০ মিনিট পরে/৮ বার চেষ্টার পর নিজে বন্ধ।
 */
object CliLogin {
    @Volatile private var armed = false
    @Volatile private var email: String = ""
    @Volatile private var until = 0L
    @Volatile private var tries = 0

    fun arm(e: String) { armed = true; email = e.trim(); until = System.currentTimeMillis() + 10 * 60 * 1000L; tries = 0 }
    fun disarm() { armed = false; email = ""; until = 0L }

    /** প্রতিটি পাতা লোড শেষে (UI থ্রেডে) ডাকা হয়। কোড চ্যাট-সার্ভারে পাঠালে true (তখন অ্যাপ চ্যাট-ট্যাবে ফেরে) */
    fun onPage(c: Context, url: String, web: WebView, pw: String, toast: (String) -> Unit): Boolean {
        if (!armed || System.currentTimeMillis() > until || !url.startsWith("https://")) return false
        val host = AutoLogin.hostOf(url)
        if (host == "codeassist.google.com" && url.contains("/authcode")) {
            val code = Uri.parse(url).getQueryParameter("code").orEmpty()
            if (code.isEmpty()) return false
            Thread {
                val ok = postCode(code, pw)
                web.post { toast(if (ok) "✓ লগইন কোড CLI-তে পাঠানো হয়েছে — চ্যাটে ফিরুন" else "কোড পাঠানো যায়নি — কোডটা কপি করে চ্যাট-ঘরে লিখুন") }
            }.start()
            return true
        }
        val em = email
        if (em.isEmpty() || host != "accounts.google.com") return false
        tries++
        if (tries > 8) { toast("CLI লগইন: ৮ বার চেষ্টা হয়ে গেছে — থামলাম, বাকিটা হাতে করুন"); disarm(); return false }
        if (Creds.get(c, em).isEmpty()) toast("$em-এর পাসওয়ার্ড সংরক্ষিত নেই — ইমেইল পর্যন্ত নিজে চলবে")
        AutoLogin.runGoogle(c, web, em)
        return false
    }

    private fun postCode(code: String, pw: String): Boolean = try {
        val cn = URL("http://127.0.0.1:${CliAgents.WEB_PORT}/api/authcode").openConnection() as HttpURLConnection
        cn.requestMethod = "POST"; cn.doOutput = true; cn.connectTimeout = 3000; cn.readTimeout = 5000
        cn.setRequestProperty("Authorization", "Basic " + Base64.encodeToString("tb:$pw".toByteArray(), Base64.NO_WRAP))
        cn.outputStream.use { it.write(JSONObject().put("code", code).toString().toByteArray()) }
        val r = cn.responseCode == 200; cn.disconnect(); r
    } catch (_: Exception) { false }
}

/** শুধু যখন ট্যাবের ঠিকানা CLI চ্যাট-পাতা তখনই কাজ করে। ঠিকানা (WebView.url) UI থ্রেডেই পড়তে হয়, তাই যাচাই UI থ্রেডে করে ফল নিই */
class CliBridge(private val act: Activity, private val ok: () -> Boolean) {
    private fun okUi(): Boolean {
        val l = CountDownLatch(1); var r = false
        act.runOnUiThread { r = try { ok() } catch (_: Exception) { false }; l.countDown() }
        return try { l.await(2, TimeUnit.SECONDS) && r } catch (_: Exception) { false }
    }
    @JavascriptInterface fun emails(): String = if (!okUi()) "[]" else JSONArray(Creds.emails(act)).toString()
    @JavascriptInterface fun hasPw(email: String): Boolean = okUi() && Creds.has(act, email)
    @JavascriptInterface fun save(email: String, pw: String): Boolean = okUi() && Creds.put(act, email, pw)
    @JavascriptInterface fun arm(email: String) { if (okUi()) CliLogin.arm(email) }
    @JavascriptInterface fun disarm() { if (okUi()) CliLogin.disarm() }
}
