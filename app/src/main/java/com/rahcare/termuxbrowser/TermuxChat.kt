package com.rahcare.termuxbrowser

import android.app.Activity
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Daily Agent-এর Termux টুল: চ্যাটে বলা কাজ Gemini নিজে কমান্ড বানিয়ে Termux-এ চালায় এবং আউটপুট দেখে পরের ধাপ ঠিক করে।
 * নিরাপত্তা: (১) গোপন ফাইল/টোকেন ছোঁয়া বা সিস্টেম-ধ্বংসী কমান্ড কখনোই চলে না, (২) শুধু পড়ার কমান্ড সরাসরি চলে,
 * বাকি সব (মোছা, সরানো, ইনস্টল, লেখা) চলার আগে ফোনের পর্দায় হ্যাঁ/না আসে, (৩) আউটপুটে টোকেন-সদৃশ লেখা *** হয়ে Gemini-তে যায়।
 */
object TermuxChat {
    @Volatile private var last: Job? = null

    private val BLOCK = Regex(
        "(termux-bridge|\\.ssh|id_rsa|id_ed25519|\\.git-credentials|\\.netrc|logins\\.md|daily-browser-secrets|\\.tb/|shared_prefs|github_pat_|ghp_[A-Za-z0-9]|\\bprintenv\\b|\\benv\\b|\\bexport\\s+-p\\b|\\bGH_TOKEN\\b|\\bmkfs|\\bdd\\s+[^|;&]*of=/dev|:\\(\\)\\s*\\{|\\brm\\s+(-[a-zA-Z]+\\s+)+(/|~|\\\$HOME|/sdcard|/storage/emulated/0|/storage/emulated)/?(\\s|\$))",
        RegexOption.IGNORE_CASE)

    private val SAFE_FIRST = setOf("ls", "pwd", "df", "du", "date", "uname", "whoami", "uptime", "free", "which", "stat", "id", "hostname", "getprop", "wc", "echo", "find", "termux-battery-status",
        "termux-torch", "termux-volume", "termux-brightness", "termux-vibrate", "termux-toast")
    private val PIPE_OK = setOf("sort", "uniq", "head", "tail", "wc", "grep")
    private val META = Regex("[;&<>`\\\$(){}\\\\\\n\\r]")
    private val FIND_BAD = Regex("(^|\\s)-(delete|exec|execdir|ok|okdir|fprint\\w*|fls)\\b")
    private val SECRET = Regex("(github_pat_[A-Za-z0-9_]{20,}|gh[pousr]_[A-Za-z0-9]{20,}|AIza[0-9A-Za-z_\\-]{30,}|sk-[A-Za-z0-9_\\-]{20,}|eyJ[A-Za-z0-9_\\-]{20,}\\.[A-Za-z0-9_\\-]{10,})")

    /** এসব থাকলে "সবসময়" মনে রাখা হয় না — প্রতিবার জিজ্ঞেস করে */
    private val RISKY = Regex("(>|\\b(rm|rmdir|mv|cp|dd|shred|truncate|delete|uninstall|remove|purge|pkg|apt|pip|npm|curl|wget|ssh|scp|su|chmod|chown|kill|pkill|bash|sh|python\\d?|node|eval|am|pm|termux-sms\\S*|termux-telephony\\S*)\\b)")

    fun mask(s: String): String = SECRET.replace(s, "***")

    /** true = চালানোর আগে ব্যবহারকারীর অনুমতি লাগবে (শুধু-পড়া সহজ কমান্ড ছাড়া সবই) */
    fun needsApproval(cmd: String): Boolean {
        if (META.containsMatchIn(cmd.replace("|", ""))) return true
        val segs = cmd.split('|').map { it.trim() }
        if (segs.any { it.isEmpty() }) return true
        for ((i, s) in segs.withIndex()) {
            val w = s.substringBefore(' ')
            val ok = if (i == 0) w in SAFE_FIRST else w in PIPE_OK
            if (!ok) return true
        }
        if (segs[0].startsWith("find") && FIND_BAD.containsMatchIn(segs[0])) return true
        return false
    }

    private fun confirm(act: Activity, cmd: String, why: String): Boolean {
        val saved = Store.prefs(act).getStringSet("tx_always", emptySet()) ?: emptySet()
        val rememberable = !RISKY.containsMatchIn(cmd)
        if (rememberable && cmd in saved) return true
        val latch = CountDownLatch(1)
        var ok = false
        act.runOnUiThread {
            try {
                android.app.AlertDialog.Builder(act)
                    .setTitle("Daily Agent → Termux")
                    .setMessage("এই কমান্ড চালাব?\n\n" + cmd.take(600) + (if (why.isNotBlank()) "\n\nকারণ: " + why.take(200) else ""))
                    .setPositiveButton("চালাও") { _, _ -> ok = true; latch.countDown() }
                    .setNegativeButton("না") { _, _ -> latch.countDown() }
                    .setOnCancelListener { latch.countDown() }
                    .apply {
                        if (rememberable) setNeutralButton("সবসময় চালাও") { _, _ ->
                            Store.prefs(act).edit().putStringSet("tx_always", saved + cmd).apply()
                            ok = true; latch.countDown()
                        }
                    }
                    .show()
            } catch (_: Exception) { latch.countDown() }
        }
        try { latch.await(180, TimeUnit.SECONDS) } catch (_: InterruptedException) {}
        return ok
    }

    fun run(act: Activity, args: JSONObject): JSONObject {
        val cmd = args.optString("command").trim()
        val why = args.optString("why").trim()
        if (cmd.isEmpty()) return JSONObject().put("error", "command খালি")
        if (cmd.length > 4000) return JSONObject().put("error", "কমান্ড বেশি লম্বা; ছোট ছোট ধাপে ভাগ করো")
        if (BLOCK.containsMatchIn(cmd))
            return JSONObject().put("blocked", true).put("note", "এই কমান্ড গোপন তথ্য ছোঁয় বা সিস্টেম নষ্ট করতে পারে, তাই চালানো যাবে না। ব্যবহারকারীকে এক লাইনে জানাও।")
        if (!Runner.installed(act)) return JSONObject().put("error", "Termux ইনস্টল করা নেই (F-Droid থেকে ইনস্টল করতে হবে)")
        if (needsApproval(cmd) && !confirm(act, cmd, why))
            return JSONObject().put("denied", true).put("note", "ব্যবহারকারী অনুমতি দেননি (বা সময় শেষ)। কমান্ডটা আবার পাঠিও না; ব্যবহারকারীকে জানাও।")
        val title = "🤖 " + cmd.replace('\n', ' ').take(40)
        val (job, err) = Runner.run(act, Cmd("agent", title, cmd, true))
        if (job == null) return JSONObject().put("error", err ?: "Termux-এ পাঠানো যায়নি")
        last = job
        return report(job, 90)
    }

    fun check(args: JSONObject): JSONObject {
        val j = last ?: return JSONObject().put("error", "এখনো কোনো Termux কাজ চালানো হয়নি")
        return report(j, args.optInt("wait_seconds", 15).coerceIn(1, 25))
    }

    private fun report(job: Job, waitSec: Int): JSONObject {
        val end = System.currentTimeMillis() + waitSec * 1000L
        while (job.status == "running" && System.currentTimeMillis() < end) {
            try { Thread.sleep(700) } catch (_: InterruptedException) { break }
        }
        val txt = mask(job.text()).trim()
        val tail = if (txt.length > 3500) "…(আগের অংশ বাদ)\n" + txt.takeLast(3500) else txt
        val o = JSONObject().put("status", job.status).put("seconds", job.elapsed()).put("output", tail)
        if (job.status == "running") o.put("note", "এখনো চলছে — termux_check দিয়ে আবার দেখো (প্রতিবার সর্বোচ্চ ২৫ সেকেন্ড অপেক্ষা)")
        else o.put("ok", job.status == "ok")
        return o
    }
}
