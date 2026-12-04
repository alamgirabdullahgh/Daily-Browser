# Daily Agent — নোট (প্রতি নতুন সেশনের শুরুতে এটা পড়ুন)

লক্ষ্য: Daily Browser-এর ভেতরের এজেন্ট হাবকে জারভিসের মতো সহকারী বানানো।

## নাম
- হাবের দৃশ্যমান নাম: **Daily Agent** (agent-hub.html-এর title ও header)।
- ফাইল/ক্লাসের নাম (AgentBus, AiAgent, AiRouter) বদলানো হয়নি, যাতে কিছু না ভাঙে।

## এখন যা আছে (কোড দেখে)
- agent-hub.html: চ্যাট-বক্স, এজেন্ট বাছাই (Claude/Gemini/Grok), `@gemini @image @audio` দিয়ে একাধিক কাজ।
- AiAgent.kt: Gemini function-calling; ওয়ার্কস্পেস দেখা/খোলা/লগইন/বানানো। পাসওয়ার্ড Gemini-কে যায় না।
- AiRouter.kt: হাব-চ্যাটের কথা বুঝে ব্রাউজারকে কাজ দেয় (Gemini API কী লাগে)।
- AgentBus.kt: কাজের তালিকা (bus.json)।

## জারভিস-রোডম্যাপ (এক সেশনে একটাই ধাপ)
1. [x] নাম Daily Agent + এই নোট ফাইল
2. [x] কান/মুখ (কোড লেখা, ফোনে পরীক্ষা বাকি): Voice.kt — কান = SpeechRecognizer (bn-BD/en-US), মুখ = Gemini TTS (voice Charon; ব্যর্থ হলে ফোনের TTS)। হাবে 🎙 মাইক, 🗣 চলমান কথোপকথন, বাং/EN, 🔊/🔇। VoiceBridge.ask() সরাসরি AiAgent.run ডাকে (GitHub বাস ছাড়া, দ্রুত)। 'তৈরি ও শোনা' হাবের Gemini কী লাগে।
3. [ ] ব্রাউজার টুল: পেজ খোলা, সার্চ, বর্তমান পেজের সারাংশ, ট্যাব/বুকমার্ক নিয়ন্ত্রণ (AiAgent-এর tools()-এ যোগ)
4. [ ] স্মৃতি: পছন্দ ও আগের কথা মনে রাখা (ফোনে এনক্রিপ্টেড)
5. [ ] "Hey Daily" ডাক

## নিয়ম
- একটা ধাপ পুরো চলার আগে পরেরটায় যাবেন না।
- কোনো ত্রুটি হলে এরর মেসেজ হুবহু দিন।

## অফলাইন (LocalBrain.kt) — লেখা, ফোনে পরীক্ষা বাকি
- ইন্টারনেট নেই বা Gemini ব্যর্থ → VoiceBridge.ask() অফলাইন মস্তিষ্কে যায়।
- স্তর ১ (মডেল ছাড়াই): সময়, তারিখ, ব্যাটারি, হিসাব, টাইমার, কল-নম্বর (ডায়াল), অ্যাপ/ওয়ার্কস্পেস খোলা, পরিচয়/অভিবাদন।
- স্তর ২: MediaPipe tasks-genai + Gemma .task ফাইল (মেনু › 🧠 অফলাইন মস্তিষ্ক থেকে ফাইল বাছা; filesDir/offline_model.task)। Gemma টেমপ্লেট ব্যবহার হয়েছে, অন্য মডেলে বদলাতে হবে।
- অফলাইন কান: SpeechRecognizer EXTRA_PREFER_OFFLINE; ফোনে ভাষার অফলাইন ভয়েস-প্যাক লাগে (এরর 12/13 → offline_pack বার্তা)।
- অফলাইন মুখ: Gemini TTS বাদ, ফোনের নিজস্ব TTS (বাংলা কণ্ঠ ফোনভেদে নাও থাকতে পারে)।
- বাকি: ব্রাউজার টুল (ধাপ ৩), স্মৃতি (ধাপ ৪), "Hey Daily" (ধাপ ৫), অফলাইনে ব্রাউজার-কাজ (ট্যাব/বুকমার্ক) নিয়ম হিসেবে যোগ।

## রিজার্ভ এজেন্ট ও অটো-ক্লিকের নিয়ম (autoclick-rules.json)
- রিজার্ভ = ওয়ার্কস্পেস `alamgirabdullahmail@gmail.com` (হোমে একদম উপরে "Reserve" নামে; পুরনো বাংলা নাম নিজে ইংরেজি হয়ে যায়)। অটো সুইচ ও কাজ-পাঠানোর বাইরে (হাতে মেনু › "এই চ্যাট অন্য ওয়ার্কস্পেসে নিন" দিয়ে এখানে/এখান থেকে নেওয়া যায়; অটো-ক্লিক/অটো-পাঠানো এখানেও চলে); শুধু অন্য ওয়ার্কস্পেসের অটো-ক্লিক সমস্যা মেরামত করে।
- ব্রাউজার নতুন (নিয়ম-না-থাকা) সাইটে ঢুকলে বা অটো-ক্লিক ব্যর্থ হলে রিজার্ভের নতুন চ্যাটে রিপোর্ট পাঠায়: সাইটের ঠিকানা, কারণ, পাতার দৃশ্যমান ঘর/বোতামের তালিকা ও স্ক্রিনশট। স্ক্রিনশট GitHub-এ রাখা হয় না (রিপো পাবলিক)।
- রিজার্ভের কাজ: রিপোর্ট দেখে **শুধু `autoclick-rules.json`** ঠিক করা, `version` ১ বাড়ানো, main-এ push। অ্যাপ ফাইলটা নিজে নামিয়ে নেয় (অ্যাপ চালুর সময় ও প্রতি ~১০ মিনিটে); নতুন APK লাগে না, আর এই ফাইল push করলে বিল্ড চলে না।
- ফাইলের গঠন:
```json
{
  "version": 2,
  "profiles": {
    "claude": { "fillSel": ["css…"], "sendSel": ["css…"], "sendRe": "send|submit", "notRe": "stop|cancel", "largest": false, "modEnter": false, "prepRe": "^(new chat)$" },
    "mysite": { "fillSel": ["textarea"], "sendRe": "generate|run" }
  },
  "hosts": { "example.com": "mysite" }
}
```
- `profiles.<নাম>`: নাম = claude / gemini / grok / image / audio / video / generic (অচেনা সাইটের ডিফল্ট) অথবা নিজের দেওয়া নাম। যে ঘরগুলো লেখা থাকবে শুধু সেগুলো কোডের নিয়মের উপরে বসবে; বাকিগুলো আগের মতোই থাকবে। রেজেক্স ভুল হলে অ্যাপ ওই ঘর উপেক্ষা করে।
- `hosts.<ডোমেইন>`: ওই সাইটে কোন প্রোফাইল চলবে (www ছাড়া)। এটা দিলে সাইটটা আর "নতুন" ধরা পড়ে না।
- সিলেক্টরে `aria-label`, `data-testid`, `role`-এর মতো স্থির গুণ আগে ধরো; কম্পাইল-করা বা বারবার-বদলানো class এড়াও। পিক্সেল স্থানাঙ্ক ব্যবহার করো না।
- পাসওয়ার্ড, টোকেন বা কারও ব্যক্তিগত লেখা কোথাও (ফাইলে, কমিটে) লিখবে না।

## অটো-রেকর্ডার (Macro.kt) — লেখা, ফোনে পরীক্ষা বাকি
- মেনু › "🎬 অটো-রেকর্ডার": 🔴 নতুন রেকর্ড → সাইটে কাজ → পেজের লাল "থামান" → নাম দিয়ে সেভ। সেভ হয় `filesDir/macros/<নাম>.json` (ধাপের তালিকা = "কোড")।
- রিপ্লে: মেনু থেকে ▶ বা Daily Agent-এ "চালাও <নাম>" (Voice.kt ask → Macro.command)।
- ফাইল: রেকর্ডে ফাইল-ধাপ (file) থাকলে চালানোর সময় ফোল্ডার/ফাইল বাছা হয়; নম্বর অনুযায়ী সাজিয়ে সাইটের ফাইল-বাছাইয়ে দেওয়া হয় (Macro.fileChooser ← MainActivity.onShowFileChooser)। ইনপুটে multiple থাকলে সব ফাইল একবারে, নইলে প্রতি ফাইলে একবার করে পুরো কাজ।
- ফাইল-বাছাই/ডাউনলোডের জন্য আসল আঙুলের চাপ (MotionEvent) লাগে, তাই ক্লিক ধাপে macro-run.js জায়গা বের করে Kotlin tap() দেয়।
- assets/macro-rec.js (রেকর্ডার), assets/macro-run.js (ধাপ চালক)।
- বাকি (ধাপ ২): এক সাইটের ডাউনলোড করা ফাইল নিজে নিজে পরের সাইটে দেওয়া (ডাউনলোড ধরা); ড্র্যাগ-ড্রপ আপলোড; পপআপ/iframe; ঠিকানা-বারে মাঝপথে লেখা ঠিকানা।

## AI CLI বাটন (CliAgents.kt + assets/cliw.sh) — লেখা, ফোনে পরীক্ষা বাকি
- Gemini / Claude Code / ChatGPT (Codex) / Qwen / Copilot CLI-র বাটন (কমান্ড তালিকার ডিফল্টে: "… — চালু (অটো-সুইচ)", "… — ＋ অ্যাকাউন্ট যোগ (লগইন)", "📋 CLI অ্যাকাউন্ট তালিকা")। লগইন-ভিত্তিক, API কী নয়।
- প্রতিটি অ্যাকাউন্ট = Termux-এ আলাদা HOME (`~/.tb/cli/p/<cli>/<নাম>`), একটা CLI-তে যত খুশি অ্যাকাউন্ট (ওয়ার্কস্পেস-প্রোফাইলের মতো)। git/ssh পরিচয় symlink-এ শেয়ার।
- সীমা শেষ: `script`-এ আউটপুট লগ দেখে regex (`~/.tb/cli/limit.re` দিয়ে বদলানো যায়) মিললে CLI থামিয়ে পরের প্রস্তুত অ্যাকাউন্টে নতুন সেশন (হ্যান্ডঅফ-প্রম্পটসহ); ব্যর্থ অ্যাকাউন্ট ৫ ঘণ্টা (CLIW_COOL) বিশ্রামে। নতুন অ্যাকাউন্টে আগের চ্যাটের কথোপকথন যায় না, শুধু ফোল্ডারের ফাইল।
- headless: `cliw task <cli> "কাজ"`; ফোল্ডার: `cliw project <পথ>`; `cliw ls|use|rm|reset`।
- Runner.run স্ক্রিপ্টে `@@CLIW@@` থাকলে cliw ইনস্টল-অংশ বসায়। ফ্ল্যাগ (-p, -i, exec, login) gemini/qwen/copilot/codex --help থেকে যাচাই; claude-র ফ্ল্যাগ (-p) যাচাই হয়নি।
- ঝুঁকি: Claude Code ও Codex নেটিভ বাইনারি দেয়, Termux (Android)-এ চলবে কিনা ফোনে দেখা বাকি; Gemini/Qwen/Copilot জাভাস্ক্রিপ্ট-ভিত্তিক।

## CLI বাটনের প্রবাহ (সর্বশেষ সিদ্ধান্ত — মালিকের নির্দেশে)
- মালিক টার্মিনাল (ttyd) চান না — চান Claude-চ্যাটের মতো পর্দা: লেখার ঘর, বাবলে উত্তর, লগইনের লিংক চাপলে ব্রাউজারে খোলে।
- প্রবাহ: বাটন চাপলে **আগের মতো Termux-পর্দায়** গিয়ে `cliw web run|add <cli> 7690 <pw>` → Node.js/util-linux/CLI ইনস্টল (দৃশ্যমান) → `assets/cliweb.js` সার্ভার (শুধু 127.0.0.1, বেসিক-অথ tb:pw) চালু → `am start` দিয়ে **নিজে ব্রাউজারে ফেরা** → অ্যাপ ট্যাবে `http://127.0.0.1:7690/#<cli>[+login]` খোলে।
- cliweb.js: `/api/send` (cliw task চালায়, আগের ৮ বার্তা প্রম্পটে জুড়ে কথোপকথন চালু রাখে), `/api/login` (pty/`script` দিয়ে cliw add; লিংক বের করে বাটন করে; কোড ঢোকানো, "লগইন হয়ে গেছে" = Ctrl+C), `/api/state`। চ্যাট ইতিহাস ব্রাউজারের localStorage-এ।
- cliw.sh: `runbin` — "#!/usr/bin/env node" শিবাং Termux-এ "bad interpreter" দিত, এখন `node <ফাইল>` দিয়ে চালায়। নেটিভ বাইনারি (claude/codex) Termux-এ চলবে কিনা ফোনে দেখা বাকি।
- কমান্ড `background=false`; Store মাইগ্রেশন ver 24। পোর্ট ৭৬৯০ সব CLI-র জন্য একটাই। ফোনে পরীক্ষা বাকি (কনটেইনারে নকল cliw/gemini দিয়ে সার্ভার-প্রবাহ যাচাই হয়েছে)।
- চ্যাট-পর্দা সংস্করণ ৫: চ্যাট-ঘর একটাই (লগইনের কোডও নিচের একই ঘরে লেখা হয়; আলাদা ইনপুট নেই)। লগইনে লিংক বোতাম আসে, লগইনের ফাইল (oauth_creds/credentials/auth.json) তৈরি হলে সার্ভার নিজে CLI থেকে বেরিয়ে অ্যাকাউন্ট `order.<cli>`-এ তোলে; অসমাপ্ত হলে ফাঁকা ফোল্ডার সাফ। সার্ভার ক্র্যাশ-রোধ (stdin EPIPE ইত্যাদি) — আগে "Failed to fetch" এই কারণে হতে পারত। অ্যাপ `/ver` দেখে (CliAgents.WEB_VER = cliweb.js VER) নতুন সার্ভার না আসা পর্যন্ত ট্যাব খোলে না।
- অ্যাপে আগে থেকেই Daily Agent হাব (assets/agent-hub.html, AgentBus/bus.json) আছে; CLI এজেন্ট সেই হাবের চ্যাটে জোড়া হবে কিনা — মালিকের উত্তর বাকি।
- সংস্করণ ৬ (লগইন বিকল্প): চ্যাট-পাতার "＋ লগইন" এখন দুই পথ দেখায় — (১) Google দিয়ে (অ্যাপে সংরক্ষিত জিমেইলের বোতাম; চাপলে পাসওয়ার্ড নিজে বসে), (২) জিমেইল+পাসওয়ার্ড লিখে (অ্যাপের Creds-এ জমা)। কোড: `CliLogin.kt` (CliBridge = JS ইন্টারফেস `DailyCli`, শুধু ট্যাবের ঠিকানা 127.0.0.1:7690 হলে সক্রিয়; CliLogin.onPage → accounts.google.com-এ AutoLogin.runGoogle)। পাসওয়ার্ড শুধু accounts.google.com-এ বসে।
- অ্যাকাউন্ট `ok` = আসল লগইন-ফাইল আছে (credFound); নইলে ⚠ ও "ফাঁকা মুছুন" বোতাম (/api/prune, দুবার চাপ)। আগের সংস্করণে লগইন না হয়েও নাম তালিকায় উঠত — সেটাই সংখ্যা বাড়ার কারণ। ওপরের সারি এখন র‍্যাপ হয়, লগইন বোতাম আর বেরিয়ে যায় না।
- সংস্করণ ৭ (লগইনের আসল ফিক্স, AntiGem-এর কোড পড়ে): (ক) Gemini CLI-র লগইন TUI-তে মেনু আসে, সার্ভার Enter দিত না বলে লিংকই আসত না — এখন নতুন অ্যাকাউন্টের `.gemini/settings.json`-এ `oauth-personal` আগে থেকে বসে (cliw add) ও `GOOGLE_GENAI_USE_GCA=true` (runbin), তাই লিংক+কোড-ঘর সঙ্গে সঙ্গে আসে (আসল gemini-cli দিয়ে যাচাই: ২ সেকেন্ডে URL)। (খ) Google কোড-পাতার ঠিকানা (codeassist.google.com/authcode?code=…) থেকে অ্যাপ (CliLogin.onPage) কোড তুলে `POST /api/authcode`-এ পাঠায় → CLI-র stdin; তারপর চ্যাট-ট্যাবে ফেরে — কপি-পেস্ট লাগে না। (গ) CliBridge-এ WebView.url UI থ্রেডে পড়া (আগে JavaBridge থ্রেডে পড়ায় save()/emails() ব্যর্থ — "পাসওয়ার্ড জমা হয়নি" এই কারণে)।
- AntiGem (Santoshkurmi/antigem, GPL-3) পড়ে শেখা: Claude Code-এর লগইন TUI-তে নয়, `claude -p --input-format stream-json --output-format stream-json` কন্ট্রোল প্রোটোকলে — `initialize` → `claude_authenticate {loginWithClaudeAi}` → manualUrl/automaticUrl → `claude_oauth_callback {authorizationCode,state}` → `claude_oauth_wait_for_completion` (agy_ide_bridge/pkg/claude/account.go)। Claude-র লগইন এখনো আমাদের এখানে TUI-ভিত্তিক (cliw add) — এটাই পরের কাজ।
- অটো-হিল (সংস্করণ ৭-এর পর): অ্যাপ আপডেট হলেও Termux-এ পুরনো cliweb চলতে পারে (শুধু CLI বাটন চাপলে নতুনটা ওঠে)। এখন চ্যাট-পাতা (127.0.0.1:7690) লোড হলে MainActivity.healStaleCliServer /ver দেখে; WEB_VER না মিললে ওই CLI-র "চালু" কমান্ড নিজে চালায় (cliw web পুরনো সার্ভার pkill করে নতুন তোলে, ব্রাউজারে ফেরে)। ২ মিনিটে একবারের বেশি নয়। ফোনে পরীক্ষা বাকি।
- সংস্করণ ৮: Gemini লগইনে ফোনে লিংক আসছিল না (কনটেইনারে আসে)। ফোনের কারণ অজানা, তাই: GEMINI_CLI_NO_RELAUNCH=true, ১২ সেকেন্ডে লিংক না এলে Enter, CLI-র কাঁচা আউটপুট ROOT/login.log-এ (GET /api/loginlog, বেসিক-অথ), ২৫ সেকেন্ডে লিংক না এলে চ্যাটে সেই আউটপুট দেখায়। অ্যাপ চালু থাকলে /ver ৮ না হলে সার্ভার নিজে নতুন করে ওঠে (healStaleCliServer)।

## Browser MCP (AgentBrowser.kt) — লেখা, ফোনে পরীক্ষা বাকি (ধাপ ১ ও ২)
- লক্ষ্য: CLI-রা (Gemini/Claude/Codex/Qwen/Copilot) নিজে এজেন্ট নয়; cliw-এর মাধ্যমে এগুলো অ্যাপের ব্রাউজার ট্যাব মানুষের মতো চালায়।
- AgentBrowser.kt: শুধু 127.0.0.1:7691, ঠিকানায় গোপন চাবি (`/mcp/<চাবি>`, প্রথম চালুতে বানিয়ে prefs `agent_browser`-এ)। MCP Streamable-HTTP (JSON-RPC)। টুল: browser_list_tabs, open_url, switch_tab, read_page, find, get_page_text, form_input, computer (screenshot/left_click/double_click/type/key/scroll/scroll_to/wait)।
- পেজ বোঝা: assets/browser-mcp/page-agent.js (AntiGem থেকে, GPL-3; licenses/ দেখুন) — ref_N। ক্লিক = আসল MotionEvent, স্ক্রিনশট = WebView আঁকা (≤১৫৬৮px)।
- MainActivity: Tab.aid (tab_N), `agentHost` (AgentHost), onCreate-এ AgentBrowser.start।
- CliAgents.snippet `$HOME/.tb/cli/browser-mcp.url` লেখে; cliw.sh `mcp_setup` (runbin-এর শুরুতে) প্রতিটি CLI-র কনফিগে সার্ভার বসায়: gemini/qwen `settings.json` httpUrl; copilot `mcp-config.json`; claude `.claude.json`; codex `config.toml` url।
- বাকি/অজানা: কোন CLI-র কোন সংস্করণ HTTP MCP নেয় তা ফোনে দেখা; file upload টুল নেই; browser_lock/ওভারলে নেই; এই পরিবেশে Android SDK নেই বলে কম্পাইল যাচাই CI-তে।
- সংস্করণ ৯: v8-এ cliweb.js-এর পাতা-স্ক্রিপ্টে `\n` টেমপ্লেট-লিটারেলে আসল নতুন লাইন হয়ে JS স্ট্রিং ভেঙে দিত ("চ্যাট-পাতার স্ক্রিপ্ট চালু হয়নি") — `\\n` করা হয়েছে। শিক্ষা: cliweb.js বদলালে সার্ভার চালিয়ে পাতার <script> `node --check` ও playwright-এ `window.__ok` যাচাই করো। Termux-এর node ভাঙা হলে cliw `node_fix` নিজে pkg upgrade করে।
- সংস্করণ ১১ + Termux-লগইন (মালিকের সিদ্ধান্ত): ব্রাউজারের ভেতরে লগইন ফোনে আটকাচ্ছিল, তাই CLI বাটন চাপলে অ্যাকাউন্ট না থাকলে **Termux-এর পর্দাতেই** লগইন (cliw.sh `term_login`): CLI চালু → লিংক ট্যাপ করে ব্রাউজারে সাইন-ইন → কোড কপি করে Termux-এ পেস্ট → `credfound` লগইন-ফাইল ধরলে নিজে CLI বন্ধ (watcher) ও অ্যাকাউন্ট `order.<cli>`-এ → চ্যাট-সার্ভার চালু → ব্রাউজারে ফেরা। অ্যাকাউন্ট থাকলে লগইন ধাপ বাদ। চ্যাট-পর্দার "＋ লগইন" (ব্রাউজারে লগইন) এখনো আছে, বাড়তি অ্যাকাউন্টের জন্য। নকল gemini দিয়ে কনটেইনারে যাচাই হয়েছে; ফোনে বাকি।
- লগইন-পর্দার লাইভ আউটপুট বক্স (#lgo): ফাঁকা লাইন আগের লেখা মুছত — এখন জমা হয়।
