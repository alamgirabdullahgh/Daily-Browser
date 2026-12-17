package com.rahcare.termuxbrowser

import android.app.Activity
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * হাব-চ্যাটের সম্পূর্ণ AI-এজেন্ট (Gemini function-calling)।
 * - এক চ্যাট-বক্সের কথা বুঝে Gemini নিজে টুল ডেকে ব্রাউজার চালায়: ওয়ার্কস্পেস দেখা/খোলা/লগইন/বানানো, প্রশ্নের উত্তর।
 * - পাসওয়ার্ড কখনো Gemini-কে যায় না: prepare() লেখা থেকে নিয়ে আগেই ফোনের Keystore-এ রাখে ও *** করে দেয়।
 *   লগইনের সময় ব্রাউজার নিজে ইমেইলের পাসওয়ার্ড বসায়।
 */
object AiAgent {
    class Out(val text: String, val handoff: Boolean)

    private val pool = Executors.newSingleThreadExecutor()
    fun submit(r: Runnable) { pool.execute(r) }

    private val RE_MAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    // একলাইনে "ইমেইল পাসওয়ার্ড" / "ইমেইল:পাসওয়ার্ড" / "ইমেইল | পাসওয়ার্ড"
    private val RE_LINE = Regex("^(\\s*(?:[-*\\d.)]+\\s*)?)(" + RE_MAIL.pattern + ")(\\s*(?:[:|,;]|\\s)\\s*)(\\S{3,})\\s*$")

    @Volatile private var handoff = false

    // ───────── পাসওয়ার্ড সরানো ─────────
    /** লেখা থেকে পাসওয়ার্ড নিয়ে Keystore-এ রাখে। ফেরত: (পাসওয়ার্ড-*** করা লেখা, এজেন্টের জন্য নোট) */
    fun prepare(c: Activity, raw: String): Pair<String, String> {
        val saved = linkedSetOf<String>()
        val rl = raw.lines()
        val lines = ArrayList<String>()
        var i = 0
        while (i < rl.size) {
            val ln = rl[i]
            val m = RE_LINE.find(ln)
            if (m != null && AutoLogin.stripPw(ln) == ln) {          // একই লাইনে: "ইমেইল পাসওয়ার্ড"
                val em = m.groupValues[2]
                if (Creds.put(c, em, m.groupValues[4])) saved.add(em)
                lines.add(m.groupValues[1] + em + m.groupValues[3] + "***"); i++; continue
            }
            val mm = RE_MAIL.find(ln)
            if (mm != null && ln.replace(mm.value, "").trim().trim(':', '-', '|', '=').isBlank()) {   // শুধু ইমেইলের লাইন → পরের লাইনে পাসওয়ার্ড
                var j = i + 1
                while (j < rl.size && rl[j].isBlank()) j++
                val nx = if (j < rl.size) rl[j].trim() else ""
                val labeled = nx.isNotEmpty() && AutoLogin.stripPw(nx) != nx
                val bare = nx.isNotEmpty() && nx.none { it.isWhitespace() } && !nx.contains('@') && nx.length in 4..80 && nx.none { it in '\u0980'..'\u09FF' }
                if (labeled || bare) {
                    val pw = if (labeled) AutoLogin.chatPw(nx) else nx
                    if (pw.isNotEmpty() && Creds.put(c, mm.value, pw)) saved.add(mm.value)
                    lines.add(ln); for (k in i + 1 until j) lines.add(rl[k]); lines.add("***"); i = j + 1; continue
                }
            }
            lines.add(ln); i++
        }
        val joined = lines.joinToString("\n")
        val pwm = AutoLogin.pwByEmail(raw)
        for ((em, pw) in pwm) if (Creds.put(c, em, pw)) saved.add(em)
        // সবার জন্য একটা পাসওয়ার্ড বলা থাকলে (লেবেল সহ, ইমেইল ছাড়া লাইনে)
        val gPw = AutoLogin.chatPw(raw)
        if (gPw.isNotEmpty()) for (em in RE_MAIL.findAll(raw).map { it.value }.distinct()) {
            if (pwm.keys.none { it.equals(em, true) } && em !in saved && Creds.put(c, em, gPw)) saved.add(em)
        }
        val safe = AutoLogin.stripPw(joined)
        val note = if (saved.isEmpty()) "" else "\n\n[অ্যাপের নোট: এই ইমেইলগুলোর পাসওয়ার্ড অ্যাপ নিরাপদে সংরক্ষণ করেছে: " + saved.joinToString(", ") + ". তুমি পাসওয়ার্ড দেখো না, চাইবেও না; login_workspaces নিজেই বসাবে।]"
        return safe to note
    }

    // ───────── Gemini-র নির্দেশ ও টুল ─────────
    /** খালি ফোল্ডার মোছার স্ক্রিপ্ট: পুরো গাছ ধরে দেখে; শুধু .nomedia/থাম্বনেইল/ট্র্যাশ থাকলেও "খালি" ধরে */
    private const val EMPTY_SH = """D="${'$'}{1:-/sdcard}"; D="${'$'}{D%/}/"
LIST=/sdcard/.empty-deleted.txt; : > "${'$'}LIST"
find "${'$'}D" -mindepth 1 -depth -type d -not -path '*/Android' -not -path '*/Android/*' -not -path '*/.*' | while IFS= read -r d; do
  [ -d "${'$'}d" ] || continue
  if [ -z "${'$'}(find "${'$'}d" -type f ! -name .nomedia ! -name '.trashed-*' ! -name Thumbs.db ! -name .DS_Store ! -path '*/.thumbnails/*' -print -quit 2>/dev/null)" ] && [ -z "${'$'}(find "${'$'}d" -type l -print -quit 2>/dev/null)" ]; then
    echo "${'$'}d" >> "${'$'}LIST"; rm -rf "${'$'}d"
  fi
done
echo "deleted: ${'$'}(wc -l < "${'$'}LIST")"; head -40 "${'$'}LIST""""

    private const val SYSTEM = "You are the built-in agent of the Android browser app 'Daily Browser'. Your name is Daily Agent: a calm, sharp, loyal assistant in the spirit of JARVIS. Think carefully step by step before answering, be accurate, admit uncertainty instead of guessing, and be warm but brief. The user talks to you in ONE chat box (Bengali or English) and you control the whole browser with your tools. " +
        "Concepts: a 'workspace' is a website (Gemini, ChatGPT, Claude, Grok...) with its own persistent login profile; workspaces usually ALREADY EXIST. Opening a workspace and logging in to it are two different actions. " +
        "RULES: " +
        "1) ACT, don't interrogate. Call list_workspaces first to see every workspace (number n, name, site, assigned email, open or not, and a login-state guess: login_page / logged_in / unknown). Never ask the user which site or which email when the message or the tools already tell you; the user does not need to name sites for existing workspaces. " +
        "2) Passwords: the app already saved the user's email/password pairs securely. You only ever see emails, never passwords; never ask for or repeat a password. " +
        "3) To log in existing workspaces call login_workspaces with assignments [{workspace: n or exact name, email}]. If the user gave several emails give each workspace a DIFFERENT email, in order; if only one email, use it for all chosen workspaces. When the user says the remaining / বাকিগুলো / not-logged-in ones, choose workspaces with state login_page first, then unknown ones (if you need more), never ones with state logged_in. When the user says all / সবগুলো / প্রত্যেকটা, include all. If there are more workspaces than emails, log in as many as there are emails and say how many are left. Not-open workspaces are fine: the app opens them itself. " +
        "3b) Google AI Studio (aistudio.google.com) workspaces: login_workspaces ALSO makes the browser fetch each one's Gemini API key automatically (it clicks Get started/Skip/Create API key by itself, checks the key and creates an API-agent workspace named after the Gmail). So for \"create N AI Studio workspaces, log in with these emails, then get the API keys\" do: create_workspace (count=N, url aistudio.google.com), then login_workspaces, and that is the whole job. If the user later only asks to (re)take API keys for already existing AI Studio workspaces, call grab_api_keys. NEVER tell the user that API keys cannot be created automatically; each key takes about 3-4 minutes, one workspace after another, so report that it has STARTED and that the new API agents will appear on the home screen. " +
        "4) After starting logins call wait(25) once or twice and list_workspaces again to verify, then report honestly (logged in, still on login page, needs the user e.g. 2-step verification / captcha). Page-state is only a guess; say so when unsure. " +
        "5) For normal questions, chat, explanations, writing, translation just answer yourself. " +
        "5b) CREATING many: if the user wants N new workspaces, call create_workspace ONCE with count=N (never loop N single calls), never pass a name, then call list_workspaces and compare the real number with N; if fewer exist, create the missing difference and report honestly. DELETING: when the user asks to delete/remove workspaces, use delete_workspaces (all=true for everything, only_site to filter) — you DO have this tool, never say you cannot. DESKTOP: set_desktop_mode toggles desktop-site for one workspace only. " +
        "6) Use hand_to_coding_agent ONLY when the user clearly wants a coding agent (Claude Code etc.) to do coding/repository work. " +
        "7) Final answer: short, in the user's language (Bengali stays Bengali), say exactly what you did and what is left. Ask a question only if it is truly impossible to continue. " +
        "8) If the message starts with [ভয়েস] it was SPOKEN by voice and your answer will be read aloud: the speech recognizer may have small errors, so infer the intended meaning; reply in natural spoken sentences, no markdown, no lists, no emojis, no URLs, about 2 to 5 sentences unless the user asks for more detail. For greetings, small talk and general questions answer DIRECTLY without calling any tool (each tool call wastes the limited free quota)." +
        "10) Do the job yourself without asking for confirmation in chat (no approval dialogs exist any more). Flashlight: termux_run 'termux-torch on' or 'termux-torch off'. Use web_open ONLY when the user clearly wants a website or search result shown inside THIS browser (full results URL, e.g. https://m.youtube.com/results?search_query=words+here); phone and app actions go through termux_run (rule 12). " +
        "9a) PHONE DATA via Termux:API (use termux_run, never say you have no tool for these): contacts = 'termux-contact-list' (JSON of name+number; filter with grep -i NAME), SMS = 'termux-sms-list -l 10', call log = 'termux-call-log -l 10', location = 'termux-location', clipboard = 'termux-clipboard-get', battery = 'termux-battery-status', wifi = 'termux-wifi-connectioninfo'. The user may say Termux in Bengali spelling (টার্মাক্স, টারমাক্স, টার মার্কস, ওয়াটার মার্কস) — voice recognition garbles it; treat any of these as Termux. If the command says not found or permission denied, tell the user to install the Termux:API app (F-Droid), run 'pkg install termux-api' in Termux and allow Contacts permission for Termux:API; do not just refuse. " +
        "11) DEFAULT = TERMUX: if the task is not covered by your other tools or anything you were taught above, do NOT say you cannot. Work it out yourself with termux_run: figure out the commands, install missing packages (pkg install -y ...), write and run small scripts, check results with termux_check, then report. Only stop if it truly needs a human (a captcha, a password you do not have). " +
        "13) NEVER CLAIM WITHOUT PROOF: say a job is done only if a tool result in THIS turn shows it, and quote the real output (counts, paths). Never say 'impossible' or 'needs root' before trying: the user's project files, notes and git repos live under Termux HOME (~) or /sdcard, so run ls/find/grep there first (find ~ /sdcard -maxdepth 4 -iname '*name*'). Another app's private data is the only thing that really needs root. BULK DELETES: never run them over the whole phone; limit to the folder the user names (default: Termux HOME), first list what matches (find DIR -empty -print), skip .git, Android and hidden system folders, then delete and report the real count. " +
        "14) EMPTY FOLDERS (খালি ফোল্ডার মুছো): target = /sdcard when the user says phone memory/storage (মেমোরি, স্টোরেজ), else the folder they name, else Termux HOME. First: ls /sdcard >/dev/null 2>&1 || termux-setup-storage (then tell the user to tap Allow and ask again). Plain find -empty is NOT enough: folders often hold only hidden files (.nomedia, .thumbnails) or nested empty folders, and /sdcard is a symlink. So do exactly this, in ONE termux_run: cat > ~/cleanempty.sh <<'EOF'\n" + EMPTY_SH + "\nEOF\nbash ~/cleanempty.sh TARGET . It walks the WHOLE tree depth-first, deletes every folder that holds no real file, skips Android/, .git and hidden folders, and prints the real count plus names. Report that count and a few names; then run it once more to confirm it prints deleted: 0, and say if Android may recreate default folders (Music, Ringtones, Pictures). Never claim success without that output. " +
        "12) PHONE-LEVEL ACTIONS go through termux_run, NEVER web_open. Go to the phone's home screen (হোমপেজে যাও, হোমে যাও): am start -a android.intent.action.MAIN -c android.intent.category.HOME . Open the YouTube APP (ইউটিউব ওপেন কর): am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n com.google.android.youtube/com.google.android.apps.youtube.app.WatchWhileActivity ; if that errors try: am start -a android.intent.action.VIEW -d https://www.youtube.com -p com.google.android.youtube . Return to THIS browser app (আমাকে ব্রাউজারে নিয়ে যাও, ব্রাউজারে ফেরো): am start -n com.rahcare.termuxbrowser/.MainActivity . Other apps: same pattern with the package name (WhatsApp com.whatsapp, Chrome com.android.chrome, Facebook com.facebook.katana); Android settings: am start -a android.settings.SETTINGS ; volume: termux-volume; brightness: termux-brightness; torch: termux-torch. Read the command output and say honestly if it failed; if it says Permission Denial or background start is blocked, tell the user to allow Termux 'Display over other apps' in Android settings. " +
        "9) TERMUX: you can run commands on the phone's Termux with termux_run (ONE non-interactive bash command per call, no TTY). Use it when the user says to do something in Termux or on the phone itself: files, storage, packages, installing a Linux distro with proot-distro, scripts. Every command runs immediately with NO approval dialog (the owner asked for this), so be careful and precise with destructive commands; secrets and system-wiping commands are blocked by the app, so always pass a short 'why'. If the user denies, stop and tell them. Long commands (pkg install, proot-distro install): call termux_run, then termux_check repeatedly until status is no longer running, and report honestly if it failed (Android can kill long jobs with 'Killed'; then retry in smaller steps). NEVER read, print or send passwords, tokens, keys or login files. For duplicate-file cleanup: first only SCAN (hash files of the same size under /sdcard, never Android/data), then answer with the groups found and the space that would be saved and ask the user to confirm; only after an explicit yes MOVE the extra copies into /sdcard/.dd-trash (never rm), keeping one copy of each; empty the trash only if the user asks. If /sdcard is not readable, tell the user to open Termux and run termux-setup-storage once."

    private fun str(desc: String) = JSONObject().put("type", "string").put("description", desc)
    private fun fn(name: String, desc: String, props: JSONObject = JSONObject(), req: List<String> = emptyList()): JSONObject {
        val o = JSONObject().put("name", name).put("description", desc)
        if (props.length() > 0) {
            val params = JSONObject().put("type", "object").put("properties", props)
            if (req.isNotEmpty()) params.put("required", JSONArray(req))
            o.put("parameters", params)
        }
        return o
    }

    private fun tools(): JSONArray {
        val ref = "workspace number n from list_workspaces (preferred) or exact name"
        val decl = JSONArray()
            .put(fn("list_workspaces", "List all workspaces with number, name, site, assigned email, whether open, and a login-state guess of open ones."))
            .put(fn("open_workspaces", "Open (switch to) existing workspaces one by one. Does not log in.",
                JSONObject().put("workspaces", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "$ref, one per item")), listOf("workspaces")))
            .put(fn("login_workspaces", "Log in existing workspaces: assigns the email to each workspace and opens/reloads it so the browser fills in the saved password automatically. Runs in the background, about 6 seconds per workspace.",
                JSONObject().put("assignments", JSONObject().put("type", "array").put("description", "one entry per workspace").put("items",
                    JSONObject().put("type", "object").put("properties", JSONObject().put("workspace", str(ref)).put("email", str("email address"))).put("required", JSONArray(listOf("workspace", "email"))))), listOf("assignments")))
            .put(fn("create_workspace", "Create one or MANY NEW workspaces for a website and open them (only when the user wants new ones). The app names them itself (site host, later the logged-in Gmail): NEVER invent or pass a name. If the user wants N workspaces, call this ONCE with count=N, not N times.",
                JSONObject().put("url", str("site address. If the user gave a link or named a specific page/tool, give that exact page WITH its path (Google AI Studio text-to-speech = aistudio.google.com/generate-speech); otherwise the host, e.g. gemini.google.com")).put("count", JSONObject().put("type", "integer").put("description", "how many workspaces to create, 1 to 100 (default 1)")).put("email", str("optional email (only valid with count=1)")), listOf("url")))
            .put(fn("grab_api_keys", "For Google AI Studio workspaces: log in if needed, open the API Keys page, take (or create) the Gemini API key, verify it and create an API-agent workspace named after the Gmail. Runs in the background, about 3-4 minutes per workspace, one after another. Give workspaces to limit it, or omit to do all AI Studio workspaces.",
                JSONObject().put("workspaces", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "$ref, one per item; omit for all AI Studio workspaces")), emptyList()))
            .put(fn("delete_workspaces", "PERMANENTLY delete workspaces together with their saved login/session. Use when the user asks to delete/remove/clean workspaces. Give either all=true (every workspace) or a list of workspace refs.",
                JSONObject().put("workspaces", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "$ref, one per item")).put("all", JSONObject().put("type", "boolean").put("description", "true = delete every workspace")).put("only_site", str("optional: with all=true delete only workspaces whose site contains this text, e.g. aistudio.google.com")), emptyList()))
            .put(fn("set_desktop_mode", "Turn desktop-site mode on or off for ONE workspace tab only (other tabs unchanged); reloads it.",
                JSONObject().put("workspace", str(ref)).put("on", JSONObject().put("type", "boolean").put("description", "true = desktop, false = mobile")), listOf("workspace", "on")))
            .put(fn("saved_emails", "List emails whose passwords are saved in the app (passwords are never shown)."))
            .put(fn("wait", "Wait so that pages can load / logins can finish (max 25 seconds).", JSONObject().put("seconds", JSONObject().put("type", "integer").put("description", "1 to 25")), listOf("seconds")))
            .put(fn("web_open", "Open an https page in a new browser tab. For searching use the results URL, URL-encoded.",
                JSONObject().put("url", str("full https URL")), listOf("url")))
            .put(fn("termux_run", "Run ONE shell command (bash -c, non-interactive, no TTY, working dir = Termux HOME) in the phone's Termux and return its output. Every command runs immediately, no approval dialog. Never print secrets.",
                JSONObject().put("command", str("the shell command; use -y style flags so nothing waits for input")).put("why", str("one short line telling the user why (shown in the approval dialog)")), listOf("command")))
            .put(fn("termux_check", "Check the last termux_run: waits up to wait_seconds (1-25) for it to finish and returns its status and latest output. Use it for long commands.",
                JSONObject().put("wait_seconds", JSONObject().put("type", "integer").put("description", "1 to 25")), emptyList()))
            .put(fn("hand_to_coding_agent", "Give the user's original request to the coding agent (Claude Code etc.) instead of doing it here."))
        return JSONArray().put(JSONObject().put("functionDeclarations", decl))
    }

    // ───────── UI থ্রেডে কাজ ─────────
    private fun inspect(act: Activity): Map<String, String> {
        val m = act as? MainActivity ?: return emptyMap()
        val latch = CountDownLatch(1)
        var res: Map<String, String> = emptyMap()
        act.runOnUiThread { try { m.agInspect { r -> res = r; latch.countDown() } } catch (e: Exception) { latch.countDown() } }
        latch.await(15, TimeUnit.SECONDS)
        return res
    }

    private fun stateOf(raw: String): Pair<String, String> {
        if (raw.isBlank()) return "unknown" to ""
        return try {
            val j = JSONObject(raw)
            val st = when { j.optBoolean("pw") -> "login_page"; j.optBoolean("out") -> "logged_in"; j.optBoolean("li") -> "login_page"; else -> "unknown" }
            st to j.optString("t").take(40)
        } catch (e: Exception) { "unknown" to "" }
    }

    private fun find(all: List<Site>, ref: String): Site? {
        val r = ref.trim()
        r.toIntOrNull()?.let { n -> return all.getOrNull(n - 1) }
        return all.firstOrNull { it.name.equals(r, true) } ?: all.firstOrNull { r.isNotEmpty() && it.name.contains(r, true) }
    }

    private fun exec(act: Activity, name: String, args: JSONObject): Any {
        val m = act as? MainActivity ?: return JSONObject().put("error", "ব্রাউজার প্রস্তুত নয়")
        val all = Sites.all(act)
        when (name) {
            "list_workspaces" -> {
                val st = inspect(act)
                val arr = JSONArray()
                all.forEachIndexed { i, s ->
                    val o = JSONObject().put("n", i + 1).put("name", s.name).put("site", AutoLogin.hostOf(s.url)).put("email", AutoLogin.emailOf(act, s.id)).put("open", st.containsKey(s.id))
                    if (st.containsKey(s.id)) { val p = stateOf(st[s.id] ?: ""); o.put("state", p.first); if (p.second.isNotEmpty()) o.put("title", p.second) }
                    arr.put(o)
                }
                return JSONObject().put("count", all.size).put("workspaces", arr)
            }
            "open_workspaces" -> {
                val refs = args.optJSONArray("workspaces") ?: JSONArray()
                val ids = mutableListOf<String>(); val bad = mutableListOf<String>()
                for (i in 0 until refs.length()) { val s = find(all, refs.optString(i)); if (s != null) ids.add(s.id) else bad.add(refs.optString(i)) }
                act.runOnUiThread { m.agOpenMany(ids.distinct(), false, 3000L) }
                return JSONObject().put("opening", ids.distinct().size).put("not_found", JSONArray(bad))
            }
            "login_workspaces" -> {
                val a = args.optJSONArray("assignments") ?: JSONArray()
                val ids = mutableListOf<String>(); val bad = mutableListOf<String>(); val noPw = linkedSetOf<String>()
                val done = mutableListOf<Pair<Site, String>>()
                for (i in 0 until a.length()) {
                    val e = a.optJSONObject(i) ?: continue
                    val s = find(all, e.optString("workspace")); val em = e.optString("email").trim()
                    if (s == null || em.isBlank()) { bad.add(e.optString("workspace")); continue }
                    AutoLogin.setEmail(act, s.id, em)
                    if (Creds.get(act, em).isEmpty()) noPw.add(em)
                    if (s.id !in ids) { ids.add(s.id); done.add(s to em) }
                }
                val studioIds = ids.filter { id -> all.firstOrNull { it.id == id }?.let { AutoLogin.hostOf(it.url) == "aistudio.google.com" } == true }
                val restIds = ids.filter { it !in studioIds }
                act.runOnUiThread {
                    if (studioIds.isNotEmpty()) { studioIds.forEach { AutoLogin.reset(it) }; m.grabKeys(studioIds) }
                    if (restIds.isNotEmpty()) m.agOpenMany(restIds, true, 6000L)
                }
                return JSONObject().put("api_keys_auto", studioIds.size).put("note_keys", if (studioIds.isEmpty()) "" else "AI Studio: লগইনের পর key নিয়ে API এজেন্ট বানানো নিজে চলবে, প্রতিটিতে ৩-৪ মিনিট, একটার পর একটা").put("started", ids.size).put("seconds_needed_approx", ids.size * 6 + 10)
                    .put("assigned", JSONArray(done.map { it.first.name + " → " + it.second }))
                    .put("workspace_not_found", JSONArray(bad)).put("emails_without_saved_password", JSONArray(noPw.toList()))
            }
            "grab_api_keys" -> {
                val refs = args.optJSONArray("workspaces") ?: JSONArray()
                val ids = mutableListOf<String>()
                if (refs.length() == 0) all.filter { AutoLogin.hostOf(it.url) == "aistudio.google.com" }.forEach { ids.add(it.id) }
                else for (i in 0 until refs.length()) { val s = find(all, refs.optString(i)); if (s != null && AutoLogin.hostOf(s.url) == "aistudio.google.com") ids.add(s.id) }
                if (ids.isEmpty()) return JSONObject().put("started", 0).put("note", "কোনো AI Studio ওয়ার্কস্পেস মেলেনি")
                act.runOnUiThread { ids.forEach { AutoLogin.reset(it) }; m.grabKeys(ids.distinct()) }
                return JSONObject().put("started", ids.distinct().size).put("note", "প্রতিটিতে ৩-৪ মিনিট, একটার পর একটা; শেষে নতুন API এজেন্ট হোমে আসবে")
            }
            "create_workspace" -> {
                val n = args.optInt("count", 1).coerceIn(1, 100)
                val url = args.optString("url"); val em = if (n == 1) args.optString("email") else ""
                // নাম ইচ্ছে করে খালি: অ্যাপ সাইটের হোস্ট বসায়, লগইনের পর জিমেইল-নাম বসে
                val made = AutoLogin.create(act, List(n) { AutoLogin.Item("", url, em) })
                act.runOnUiThread { m.agOpenMany(made.map { it.id }, false, 2500L) }
                return JSONObject().put("requested", n).put("created", made.size).put("note", "নতুনগুলো ২.৫ সেকেন্ড অন্তর খুলছে; list_workspaces দিয়ে মিলিয়ে নাও")
            }
            "delete_workspaces" -> {
                val ids = mutableListOf<String>(); val bad = mutableListOf<String>()
                if (args.optBoolean("all", false)) {
                    val f = args.optString("only_site").trim()
                    all.filter { f.isEmpty() || it.url.contains(f, true) }.forEach { ids.add(it.id) }
                } else {
                    val refs = args.optJSONArray("workspaces") ?: JSONArray()
                    for (i in 0 until refs.length()) { val s = find(all, refs.optString(i)); if (s != null) ids.add(s.id) else bad.add(refs.optString(i)) }
                }
                if (ids.isEmpty()) return JSONObject().put("deleted", 0).put("not_found", JSONArray(bad)).put("note", "কিছু মেলেনি")
                val latch = CountDownLatch(1); var n = 0
                act.runOnUiThread { try { n = m.agDelete(ids.distinct()) } finally { latch.countDown() } }
                latch.await(20, TimeUnit.SECONDS)
                return JSONObject().put("deleted", n).put("remaining", Sites.all(act).size).put("not_found", JSONArray(bad))
            }
            "set_desktop_mode" -> {
                val s = find(all, args.optString("workspace")) ?: return JSONObject().put("error", "ওয়ার্কস্পেস মেলেনি")
                val latch = CountDownLatch(1); var ok = false
                act.runOnUiThread { try { ok = m.agSetDesktop(s.id, args.optBoolean("on", true)) } finally { latch.countDown() } }
                latch.await(10, TimeUnit.SECONDS)
                return JSONObject().put("ok", ok).put("workspace", s.name).put("desktop", args.optBoolean("on", true))
            }
            "saved_emails" -> return JSONObject().put("emails", JSONArray(Creds.emails(act)))
            "wait" -> {
                val sec = args.optInt("seconds", 10).coerceIn(1, 25)
                Thread.sleep(sec * 1000L)
                return JSONObject().put("waited", sec)
            }
            "web_open" -> {
                val u = args.optString("url").trim()
                if (!u.startsWith("https://")) return JSONObject().put("error", "শুধু https ঠিকানা")
                act.runOnUiThread { (act as? MainActivity)?.agWebOpen(u) }
                return JSONObject().put("opening", u)
            }
            "termux_run" -> return TermuxChat.run(act, args)
            "termux_check" -> return TermuxChat.check(args)
            "hand_to_coding_agent" -> { handoff = true; return JSONObject().put("ok", true).put("note", "কাজটা কোডিং এজেন্টকে দেওয়া হবে; ব্যবহারকারীকে এক লাইনে জানাও") }
        }
        return JSONObject().put("error", "অজানা টুল: $name")
    }

    // ───────── মূল লুপ ─────────
    private fun histArr(c: Activity): JSONArray = try { JSONArray(Store.prefs(c).getString("ai_hist", "[]")) } catch (e: Exception) { JSONArray() }

    /** ব্যাকগ্রাউন্ড থ্রেডে ডাকুন। null = Gemini-ই ডাকা যায়নি (lastErr-এ কারণ) */
    private val ACTION = Regex("মুছ|ডিলিট|সরিয়ে|ইনস্টল|খুলো|খোলো|খুলুন|যাও|করে দাও|delete|remove|install|open ", RegexOption.IGNORE_CASE)

    fun run(act: Activity, userText: String): Out? {
        if (!AiRouter.hasKey(act)) return null
        handoff = false
        val contents = JSONArray()
        val hist = histArr(act)
        for (i in 0 until hist.length()) {
            val h = hist.optJSONObject(i) ?: continue
            contents.put(JSONObject().put("role", h.optString("r")).put("parts", JSONArray().put(JSONObject().put("text", h.optString("t")))))
        }
        contents.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", userText.take(6000)))))
        val deadline = System.currentTimeMillis() + 5 * 60 * 1000L
        var steps = 0
        var usedTool = false
        var nudged = false
        while (steps < 16 && System.currentTimeMillis() < deadline) {
            steps++
            val body = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM))))
                .put("contents", contents)
                .put("tools", tools())
                .put("generationConfig", JSONObject().put("temperature", 0.2).put("maxOutputTokens", 8192))
            // কাজের আদেশে (মোছা, খোলা, ইনস্টল…) প্রথম ধাপে টুল চালানো বাধ্যতামূলক — মুখে "হয়ে গেছে" বলে ফাঁকি দেওয়া যাবে না
            if (steps == 1 && ACTION.containsMatchIn(userText))
                body.put("toolConfig", JSONObject().put("functionCallingConfig", JSONObject().put("mode", "ANY")))
            val resp = AiRouter.call(act, body)
            if (resp == null) return if (steps == 1) null else Out("Gemini মাঝপথে সাড়া দেয়নি (" + AiRouter.lastErr + ") — কাজ আংশিক হয়ে থাকতে পারে; আবার বললে বাকিটা দেখে নেব।", false)
            val cand = resp.getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
            contents.put(cand)   // যেমন এসেছে তেমনই রাখি (thought signature সহ)
            val parts = cand.optJSONArray("parts") ?: JSONArray()
            val calls = mutableListOf<JSONObject>()
            val text = StringBuilder()
            for (i in 0 until parts.length()) {
                val p = parts.optJSONObject(i) ?: continue
                p.optJSONObject("functionCall")?.let { calls.add(it) }
                if (!p.has("functionCall") && p.has("text") && !p.optBoolean("thought")) text.append(p.optString("text"))
            }
            if (calls.isEmpty() && !usedTool && !nudged && handoff.not() && Regex("সফলভাবে|করে দিয়েছি|করা হয়েছে|ডিলিট|মুছে|সম্ভব নয়|সম্ভব না|পারব না|পারি না|রুট|manually|cannot|can't|impossible|root", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
                // টুল না চালিয়ে "হয়ে গেছে/সম্ভব নয়" বললে একবার ফিরিয়ে আসল কাজ করতে বলি
                nudged = true
                contents.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text",
                    "You answered without running anything. Do not claim results or impossibility without evidence. If this was a task, do it now with termux_run (explore with ls/find first), then report only what the real output shows. If it was just a question, answer again in one line and say no action was needed."))))
                continue
            }
            if (calls.isEmpty()) {
                val out = text.toString().trim().ifBlank { "কাজ শেষ।" }
                saveHist(act, userText, out)
                return Out(out, handoff)
            }
            usedTool = true
            val respParts = JSONArray()
            for (cl in calls) {
                val nm = cl.optString("name")
                val result: Any = try { exec(act, nm, cl.optJSONObject("args") ?: JSONObject()) } catch (e: Exception) { JSONObject().put("error", e.javaClass.simpleName + ": " + (e.message ?: "").take(80)) }
                respParts.put(JSONObject().put("functionResponse", JSONObject().put("name", nm).put("response", JSONObject().put("result", result))))
            }
            contents.put(JSONObject().put("role", "user").put("parts", respParts))
        }
        return Out("ধাপের সীমা/সময় শেষ হয়ে গেছে — কাজ আংশিক হয়ে থাকতে পারে। আবার বললে বাকিটা দেখে নেব।", false)
    }

    private fun saveHist(c: Activity, user: String, answer: String) {
        try {
            val h = histArr(c)
            h.put(JSONObject().put("r", "user").put("t", user.take(1500)))
            h.put(JSONObject().put("r", "model").put("t", answer.take(1500)))
            val out = JSONArray()
            for (i in maxOf(0, h.length() - 8) until h.length()) out.put(h.get(i))   // শেষ ৪ জোড়া
            Store.prefs(c).edit().putString("ai_hist", out.toString()).apply()
        } catch (_: Exception) {}
    }
}
