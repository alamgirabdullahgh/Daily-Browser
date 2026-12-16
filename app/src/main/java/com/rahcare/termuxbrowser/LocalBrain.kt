package com.rahcare.termuxbrowser

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import java.util.Calendar

/**
 * ইন্টারনেট না থাকলে বা Gemini ব্যর্থ হলে নিয়মভিত্তিক ছোট কাজ — সময়, তারিখ, ব্যাটারি, হিসাব, টাইমার, কল-ডায়াল, অ্যাপ/ওয়ার্কস্পেস খোলা।
 * কোনো AI মডেল নেই; প্রশ্নের উত্তর দেয় অনলাইন Gemini।
 */
object LocalBrain {
    fun online(c: Context): Boolean = try {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val nc = cm.getNetworkCapabilities(cm.activeNetwork)
        nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    } catch (_: Exception) { true }

    // ───────── ছোট সহায়ক ─────────
    private val BN = "০১২৩৪৫৬৭৮৯"
    private fun bn(n: Int) = n.toString().map { BN[it - '0'] }.joinToString("")
    private fun en(s: String) = s.map { if (it in BN) ('0' + BN.indexOf(it)) else it }.joinToString("")
    private val DAYS = listOf("রবিবার", "সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার", "শনিবার")
    private val MONTHS = listOf("জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন", "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর")

    private fun has(t: String, vararg w: String) = w.any { t.contains(it) }

    private fun period(h: Int) = when (h) { in 4..5 -> "ভোর"; in 6..11 -> "সকাল"; in 12..14 -> "দুপুর"; in 15..16 -> "বিকেল"; in 17..18 -> "সন্ধ্যা"; else -> "রাত" }

    private fun timeText(): String {
        val c = Calendar.getInstance(); val h = c.get(Calendar.HOUR_OF_DAY); val m = c.get(Calendar.MINUTE)
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "এখন " + period(h) + " " + bn(h12) + "টা" + (if (m > 0) " " + bn(m) + " মিনিট" else "")
    }

    private fun dateText(): String {
        val c = Calendar.getInstance()
        return "আজ " + DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + ", " + bn(c.get(Calendar.DAY_OF_MONTH)) + " " + MONTHS[c.get(Calendar.MONTH)] + " " + bn(c.get(Calendar.YEAR))
    }

    private fun calc(t0: String): String? {
        var t = en(t0).lowercase()
        t = t.replace("প্লাস", "+").replace("যোগ", "+").replace("plus", "+").replace("বিয়োগ", "-").replace("minus", "-")
            .replace("গুণ", "*").replace("times", "*").replace("multiplied by", "*").replace("×", "*").replace("x", "*")
            .replace("ভাগ", "/").replace("divided by", "/").replace("÷", "/")
        val m = Regex("(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)").find(t) ?: return null
        val a = m.groupValues[1].toDouble(); val b = m.groupValues[3].toDouble()
        val r = when (m.groupValues[2]) { "+" -> a + b; "-" -> a - b; "*" -> a * b; else -> if (b == 0.0) return "শূন্য দিয়ে ভাগ করা যায় না।" else a / b }
        val s = if (r == Math.floor(r) && Math.abs(r) < 1e15) r.toLong().toString() else String.format("%.4f", r).trimEnd('0').trimEnd('.')
        return "উত্তর " + s.map { if (it in '0'..'9') BN[it - '0'] else if (it == '-') 'ঋ' else it }.joinToString("").replace("ঋ", "মাইনাস ")
    }

    private val APP_ALIAS = mapOf(
        "ইউটিউব" to "youtube", "ফেসবুক" to "facebook", "হোয়াটসঅ্যাপ" to "whatsapp", "হোয়াটসঅ্যাপ" to "whatsapp", "ক্যামেরা" to "camera",
        "সেটিংস" to "settings", "গ্যালারি" to "gallery", "ছবি" to "photos", "ক্রোম" to "chrome", "ক্যালকুলেটর" to "calculator",
        "ঘড়ি" to "clock", "টেলিগ্রাম" to "telegram", "ইমো" to "imo", "মেসেঞ্জার" to "messenger", "ম্যাপ" to "maps", "গুগল" to "google",
        "প্লে স্টোর" to "play store", "বিকাশ" to "bkash", "নগদ" to "nagad", "ফোন" to "phone", "মেসেজ" to "messages", "কন্টাক্ট" to "contacts")

    private fun openApp(a: Activity, t: String): String? {
        val pm = a.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
        val lower = t.lowercase()
        var want = APP_ALIAS.entries.firstOrNull { lower.contains(it.key) }?.value
        val hit = apps.firstOrNull { want != null && it.first.lowercase().contains(want!!) }
            ?: apps.firstOrNull { lower.contains(it.first.lowercase()) && it.first.length >= 3 } ?: return null
        val li = pm.getLaunchIntentForPackage(hit.second) ?: return null
        a.runOnUiThread { try { a.startActivity(li) } catch (_: Exception) {} }
        return hit.first + " খুলছি।"
    }

    private fun openWorkspace(a: Activity, t: String): String? {
        val m = a as? MainActivity ?: return null
        val lower = t.lowercase()
        val s = Sites.all(a).firstOrNull { it.name.isNotBlank() && lower.contains(it.name.lowercase()) } ?: return null
        a.runOnUiThread { m.agOpenMany(listOf(s.id), false, 1000L) }
        return s.name + " ওয়ার্কস্পেস খুলছি।"
    }

    /** নিয়মে মিললে উত্তর/কাজের নিশ্চিতকরণ, নইলে null */
    fun rules(a: Activity, raw: String): String? {
        val t = raw.removePrefix("[ভয়েস]").trim()
        val l = t.lowercase()
        // টাইমার
        if (has(l, "টাইমার", "timer", "অ্যালার্ম", "অ্যালার্ট", "রিমাইন্ড")) {
            val num = Regex("(\\d+)").find(en(l))?.groupValues?.get(1)?.toIntOrNull()
            if (num != null) {
                val secs = if (has(l, "ঘণ্টা", "ঘন্টা", "hour")) num * 3600 else if (has(l, "সেকেন্ড", "second")) num else num * 60
                val i = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, secs).putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return try { a.runOnUiThread { a.startActivity(i) }; "টাইমার সেট করলাম, " + bn(num) + (if (secs % 3600 == 0 && num * 3600 == secs) " ঘণ্টা" else if (has(l, "সেকেন্ড", "second")) " সেকেন্ড" else " মিনিট") + "।" } catch (e: Exception) { null }
            }
        }
        // কল (ডায়াল পর্দা খোলে, নিজে কল করে না)
        if (has(l, "কল", "ফোন করো", "dial", "call")) {
            val d = en(t).filter { it.isDigit() || it == '+' }
            if (d.length >= 5) {
                a.runOnUiThread { a.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$d")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                return "ডায়াল পর্দায় নম্বরটা বসিয়ে দিলাম, কল বোতাম চাপুন।"
            }
        }
        if (has(l, "ব্যাটারি", "battery", "চার্জ কত")) {
            val b = a.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            return "ব্যাটারি এখন " + bn(b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)) + " শতাংশ" + (if (b.isCharging) ", চার্জ হচ্ছে।" else "।")
        }
        if (has(l, "সময়", "কয়টা", "কটা বাজে", "what time", "time now")) return timeText() + "।"
        if (has(l, "তারিখ", "কি বার", "কী বার", "কত তারিখ", "today", "date")) return dateText() + "।"
        calc(t)?.let { return it }
        if (has(l, "খোলো", "খুলো", "চালু কর", "open", "ওপেন")) {
            openWorkspace(a, t)?.let { return it }
            openApp(a, t)?.let { return it }
        }
        if (has(l, "তুমি কে", "তোমার নাম", "who are you", "your name")) return "আমি ডেইলি এজেন্ট, আপনার ব্রাউজারের সহকারী। ইন্টারনেট থাকলে আমি আরও অনেক কিছু পারি, আর ইন্টারনেট ছাড়াও সময়, হিসাব, টাইমার আর অ্যাপ খোলার মতো কাজ করতে পারি।"
        if (Regex("^(হ্যালো|হাই|হেলো|আসসালামু|সালাম|hello|hi|hey)").containsMatchIn(l)) return "জি, বলুন। আমি শুনছি।"
        if (has(l, "ধন্যবাদ", "thanks", "thank you")) return "আপনাকে স্বাগতম।"
        return null
    }

    /** নিয়মে মিললে উত্তর, নইলে সৎ অপারগতা */
    fun answer(a: Activity, raw: String): String = rules(a, raw)
        ?: "এটার উত্তর দিতে অনলাইন Gemini লাগবে। ইন্টারনেট আর মেনুর Gemini কী দেখে আবার বলুন।"
}
