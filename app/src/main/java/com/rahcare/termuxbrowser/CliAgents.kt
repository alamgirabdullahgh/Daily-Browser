package com.rahcare.termuxbrowser

import android.content.Context
import android.util.Base64

/**
 * AI CLI বাটন (Gemini, Claude, Codex/ChatGPT, Qwen, Copilot): লগইন-ভিত্তিক, API কী নয়।
 * প্রতিটি অ্যাকাউন্ট Termux-এ আলাদা HOME-প্রোফাইল (assets/cliw.sh), একটা CLI-তে যত খুশি অ্যাকাউন্ট;
 * সীমা শেষ হলে cliw নিজে পরের অ্যাকাউন্টে সুইচ করে। স্ক্রিপ্টে MARK থাকলে Runner সেটার জায়গায় cliw ইনস্টল-অংশ বসায়।
 */
object CliAgents {
    const val MARK = "@@CLIW@@"
    private const val W = "\"\$HOME/.tb/cli/cliw\""

    /** cliw স্ক্রিপ্ট Termux-এ লিখে দেয় (প্রতিবার অ্যাপের সংস্করণে হালনাগাদ) */
    fun snippet(c: Context): String {
        val b64 = Base64.encodeToString(c.assets.open("cliw.sh").use { it.readBytes() }, Base64.NO_WRAP)
        val w64 = Base64.encodeToString(c.assets.open("cliweb.js").use { it.readBytes() }, Base64.NO_WRAP)
        return "mkdir -p \"\$HOME/.tb/cli\"\necho '$b64' | base64 -d > $W\nchmod +x $W\necho '$w64' | base64 -d > \"\$HOME/.tb/cli/cliweb.js\"\n" +
            "echo 'http://127.0.0.1:${AgentBrowser.PORT}/mcp/${AgentBrowser.token}' > \"\$HOME/.tb/cli/browser-mcp.url\"\n"
    }

    private val clis = listOf(
        Triple("gemini", "💎 Gemini CLI", "Gemini"),
        Triple("claude", "🟠 Claude Code", "Claude"),
        Triple("codex", "🟢 ChatGPT (Codex CLI)", "ChatGPT"),
        Triple("qwen", "🟣 Qwen Code", "Qwen"),
        Triple("copilot", "🐙 GitHub Copilot CLI", "Copilot"),
        Triple("agy", "🌌 Antigravity CLI (Google)", "Antigravity"),
    )

    /** সব CLI-র একটাই ব্রাউজার-চ্যাট পোর্ট (শুধু 127.0.0.1); ট্যাবের ঠিকানার # অংশে কোন CLI আর লগইন লাগবে কিনা থাকে */
    const val WEB_PORT = 7690

    /** cliweb.js-এর VER-এর সাথে মেলাতে হবে; অ্যাপ নতুন সংস্করণের সার্ভার না আসা পর্যন্ত ট্যাব খোলে না (পুরনো সার্ভার চলতে থাকলে ভুল পাতা খুলত) */
    const val WEB_VER = 18

    /** কমান্ডের আইডি থেকে চ্যাট-পোর্ট (CLI বাটন না হলে null) */
    fun webPort(cmdId: String): Int? = if (cmdId.startsWith("cli_") && cmdId != "cli_ls") WEB_PORT else null

    /** কমান্ডের আইডি থেকে ট্যাবে খোলার পথ: #gemini অথবা #gemini+login */
    fun webPath(cmdId: String): String {
        if (!cmdId.startsWith("cli_")) return ""
        val p = cmdId.removePrefix("cli_"); val id = p.substringBeforeLast('_'); val kind = p.substringAfterLast('_')
        return "/#" + id + if (kind == "add") "+login" else ""
    }

    /** ডিফল্ট বাটন: চাপলে আগের মতো Termux-এর পর্দায় গিয়ে চ্যাট-সার্ভার চালু হয়, তারপর নিজে থেকে ব্রাউজারে ফিরে ট্যাবে চ্যাট-পর্দা (টার্মিনাল নয়) খোলে — লগইনের লিংক, লেখা ও উত্তর সব সেখানেই; পাসওয়ার্ড অ্যাপ বসায় (@@WEBPW@@) */
    val cmds: List<Cmd> = clis.flatMap { (id, title, _) ->
        val p = WEB_PORT
        // প্রতি CLI-র একটাই বাটন: অ্যাকাউন্ট না থাকলে চ্যাট-পর্দা নিজেই লগইন দেখায়; আরও অ্যাকাউন্ট চ্যাট-পর্দার "＋ লগইন" থেকে
        listOf(
            Cmd("cli_${id}_run", "$title (লগইন + চ্যাট, অটো-সুইচ)", "$MARK\n$W web run $id $p @@WEBPW@@", false),
        )
    } + Cmd("cli_ls", "📋 CLI অ্যাকাউন্ট তালিকা ও অবস্থা", "$MARK\n$W ls")
}
