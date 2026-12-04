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
        return "mkdir -p \"\$HOME/.tb/cli\"\necho '$b64' | base64 -d > $W\nchmod +x $W\n"
    }

    private val clis = listOf(
        Triple("gemini", "💎 Gemini CLI", "Gemini"),
        Triple("claude", "🟠 Claude Code", "Claude"),
        Triple("codex", "🟢 ChatGPT (Codex CLI)", "ChatGPT"),
        Triple("qwen", "🟣 Qwen Code", "Qwen"),
        Triple("copilot", "🐙 GitHub Copilot CLI", "Copilot"),
    )

    /** ডিফল্ট বাটন: প্রতিটির জন্য চালু + অ্যাকাউন্ট যোগ (Termux-এর পর্দায়), আর একটা অ্যাকাউন্ট-তালিকা (ব্যাকগ্রাউন্ডে) */
    val cmds: List<Cmd> = clis.flatMap { (id, title, _) ->
        listOf(
            Cmd("cli_${id}_run", "$title — চালু (অটো-সুইচ)", "$MARK\n$W run $id", false),
            Cmd("cli_${id}_add", "$title — ＋ অ্যাকাউন্ট যোগ (লগইন)", "$MARK\n$W add $id", false),
        )
    } + Cmd("cli_ls", "📋 CLI অ্যাকাউন্ট তালিকা ও অবস্থা", "$MARK\n$W ls")
}
