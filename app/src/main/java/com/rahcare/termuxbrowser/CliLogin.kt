package com.rahcare.termuxbrowser

import android.app.Activity
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray

/**
 * CLI চ্যাট-পাতার (127.0.0.1) লগইন সাহায্যকারী।
 * চ্যাট-পাতা সংরক্ষিত জিমেইল দেখায়/নতুন জিমেইল+পাসওয়ার্ড জমা দেয় (Keystore-এনক্রিপ্টেড Creds-এ), তারপর CLI-র
 * লগইন-লিংক খোলা ট্যাবে accounts.google.com এলে ইমেইল → পাসওয়ার্ড → অনুমতি নিজে চলে (AutoLogin-এর একই স্ক্রিপ্ট)।
 * নিরাপত্তা: পাসওয়ার্ড শুধু accounts.google.com-এ বসে; ১০ মিনিট পরে/৮ বার চেষ্টার পর নিজে বন্ধ।
 */
object CliLogin {
    @Volatile private var email: String = ""
    @Volatile private var until = 0L
    @Volatile private var tries = 0

    fun arm(e: String) { email = e.trim(); until = System.currentTimeMillis() + 10 * 60 * 1000L; tries = 0 }
    fun disarm() { email = ""; until = 0L }

    /** প্রতিটি পাতা লোড শেষে (UI থ্রেডে) ডাকা হয় */
    fun onPage(c: Context, url: String, web: WebView, toast: (String) -> Unit) {
        val em = email
        if (em.isEmpty() || System.currentTimeMillis() > until) return
        if (!url.startsWith("https://") || AutoLogin.hostOf(url) != "accounts.google.com") return
        tries++
        if (tries > 8) { toast("CLI লগইন: ৮ বার চেষ্টা হয়ে গেছে — থামলাম, বাকিটা হাতে করুন"); disarm(); return }
        if (Creds.get(c, em).isEmpty()) toast("$em-এর পাসওয়ার্ড সংরক্ষিত নেই — ইমেইল পর্যন্ত নিজে চলবে")
        AutoLogin.runGoogle(c, web, em)
    }
}

/** শুধু যখন ট্যাবের ঠিকানা CLI চ্যাট-পাতা (ok() সত্য) তখনই কাজ করে — অন্য কোনো পাতা এগুলো ডাকতে পারে না */
class CliBridge(private val act: Activity, private val ok: () -> Boolean) {
    @JavascriptInterface fun emails(): String = if (!ok()) "[]" else JSONArray(Creds.emails(act)).toString()
    @JavascriptInterface fun hasPw(email: String): Boolean = ok() && Creds.has(act, email)
    @JavascriptInterface fun save(email: String, pw: String): Boolean = ok() && Creds.put(act, email, pw)
    @JavascriptInterface fun arm(email: String) { if (ok()) CliLogin.arm(email) }
    @JavascriptInterface fun disarm() { if (ok()) CliLogin.disarm() }
}
