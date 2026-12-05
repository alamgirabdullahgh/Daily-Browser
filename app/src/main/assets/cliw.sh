#!/data/data/com.termux/files/usr/bin/bash
# cliw — AI CLI (Gemini/Claude/Codex/Qwen/Copilot) অ্যাকাউন্ট-প্রোফাইল ও অটো-সুইচ। লগইন-ভিত্তিক, API কী নয়।
# প্রতিটি অ্যাকাউন্ট = আলাদা HOME ফোল্ডার, তাই প্রতিটির লগইন/সেশন আলাদা থাকে (ডেইলি ব্রাউজারের ওয়ার্কস্পেস-প্রোফাইলের মতো)।
#   cliw run  <cli>            চালু (ইন্টারাক্টিভ); সীমা শেষ হলে নিজে পরের অ্যাকাউন্টে সুইচ
#   cliw task <cli> "কাজ"      একবারের কাজ (headless); সীমা শেষ হলে পরের অ্যাকাউন্টে আবার
#   cliw add  <cli> [নাম]      নতুন অ্যাকাউন্ট যোগ + লগইন
#   cliw web <run|add> <cli> <পোর্ট> <পাসওয়ার্ড>   ব্রাউজারের ট্যাবে চ্যাট-পর্দা (cliweb.js) চালু করে
#   cliw ls [cli] | use <cli> <নাম> | rm <cli> <নাম> | reset <cli> [নাম] | project [পথ]
REAL_HOME="${CLIW_REAL_HOME:-$HOME}"
ROOT="$REAL_HOME/.tb/cli"
COOL="${CLIW_COOL:-18000}"     # সীমা-শেষ ধরা অ্যাকাউন্ট কত সেকেন্ড বিশ্রামে (ডিফল্ট ৫ ঘণ্টা)
mkdir -p "$ROOT/p" "$ROOT/cool"
DEFRE='usage limit|rate.?limit|quota (exceeded|exhausted)|RESOURCE_EXHAUSTED|limit reached|hit your limit|reached your .*limit|too many requests|out of (credits|usage)|insufficient_quota|TerminalQuotaError|exceeded your'
limre() { if [ -s "$ROOT/limit.re" ]; then cat "$ROOT/limit.re"; else printf '%s' "$DEFRE"; fi; }
HANDOFF="The previous account hit its usage limit and this account took over. Look at this folder (git status, git diff, recent files) and continue the unfinished work from where it stopped."

die() { echo "✗ $*" >&2; exit 1; }

# ---- CLI তালিকা: PKG BIN এবং হেডলেস/ইন্টারাক্টিভ-সহ-প্রম্পটের ধরন ----
setcli() {
  CLI="$1"
  case "$CLI" in
    gemini)  PKG=@google/gemini-cli;     BIN=gemini;  HL=(-p);       IA=(-i);   LOGIN=();;
    claude)  PKG=@anthropic-ai/claude-code; BIN=claude; HL=(-p);     IA=();     LOGIN=();;
    codex)   PKG=@openai/codex;          BIN=codex;   HL=(exec --skip-git-repo-check); IA=();     LOGIN=(login --device-auth);;
    qwen)    PKG=@qwen-code/qwen-code;   BIN=qwen;    HL=(-p);       IA=(-i);   LOGIN=();;
    agy)     PKG=@bash0816/agy-termux;   BIN=agy;     HL=(--print-timeout 5m -p); IA=(); LOGIN=();;
    copilot) PKG=@github/copilot;        BIN=copilot; HL=(-p);       IA=(-);    LOGIN=(login);;
    *) die "অচেনা CLI: $CLI (gemini claude codex qwen copilot agy)";;
  esac
}

# node চলে কিনা (Termux-এ nodejs নতুন কিন্তু libc++ পুরনো হলে "CANNOT LINK EXECUTABLE node" দেয়) — না চললে নিজে মেরামত
node_fix() {
  node -v >/dev/null 2>&1 && return 0
  echo "▸ Node.js চলছে না — Termux প্যাকেজ আপডেট করে মেরামত হচ্ছে (কয়েক মিনিট লাগতে পারে)"
  export DEBIAN_FRONTEND=noninteractive
  pkg update -y -o Dpkg::Options::="--force-confnew" >/dev/null 2>&1 || apt-get update -y >/dev/null 2>&1
  pkg upgrade -y -o Dpkg::Options::="--force-confnew" || apt-get -y -o Dpkg::Options::="--force-confnew" upgrade
  pkg install -y libc++ nodejs >/dev/null 2>&1
  node -v >/dev/null 2>&1 && { echo "✓ Node.js ঠিক হয়েছে ($(node -v))"; return 0; }
  pkg reinstall -y nodejs libc++ >/dev/null 2>&1
  node -v >/dev/null 2>&1 || die "Node.js মেরামত হয়নি: $(node -v 2>&1 | head -1)"
  echo "✓ Node.js ঠিক হয়েছে ($(node -v))"
}

# CLI সত্যিই চলছে কিনা (শুধু আছে কিনা নয়)
bin_ok() { local BL; command -v "$BIN" >/dev/null 2>&1 || return 1; read -ra BL <<<"$(binlaunch)"; timeout 60 "${BL[@]}" --version >/dev/null 2>&1; }
# Codex-এর নেটিভ বাইনারি (linux-arm64, স্ট্যাটিক) Termux-এর npm "android" ভেবে নামায় না — তাই প্ল্যাটফর্ম জোর করে দেওয়া হয়
npmflags() { [ "$CLI" = codex ] && echo "--os=linux --cpu=arm64"; }
ensure() {
  if command -v node >/dev/null 2>&1; then node_fix; fi
  if [ "$CLI" = agy ] && ! [ -e "${PREFIX:-/data/data/com.termux/files/usr}/glibc" ]; then
    echo "▸ glibc ইনস্টল (Antigravity-র জন্য)"; pkg install -y glibc-repo >/dev/null 2>&1; pkg install -y glibc >/dev/null 2>&1 || die "glibc ইনস্টল হয়নি"
  fi
  if [ "$CLI" = codex ] && ! command -v proot >/dev/null 2>&1; then echo "▸ proot ইনস্টল (Codex-এর ইন্টারনেট-সংযোগের জন্য)"; pkg install -y proot >/dev/null 2>&1 || echo "(proot বসানো যায়নি — Codex ইন্টারনেটে পৌঁছাতে নাও পারে)"; fi
  if command -v "$BIN" >/dev/null 2>&1; then
    case "$CLI" in codex|agy) ;; *) return 0;; esac
    bin_ok && return 0
    echo "▸ $BIN চলছে না — নেটিভ অংশসহ আবার ইনস্টল হচ্ছে"
  else
    command -v npm >/dev/null 2>&1 || { echo "▸ Node.js ইনস্টল"; pkg install -y nodejs || die "Node.js ইনস্টল হয়নি"; }
    node_fix
    echo "▸ $BIN ইনস্টল ($PKG)"
  fi
  npm install -g "$PKG" $(npmflags) || die "$PKG ইনস্টল হয়নি"
  command -v "$BIN" >/dev/null 2>&1 || die "$BIN ইনস্টলের পরও পাওয়া যায়নি (এই CLI এই ফোনে চলে না হতে পারে)"
  if [ "$CLI" = agy ] && ! bin_ok; then
    if [ -t 0 ]; then
      echo ""; echo "⚠ সতর্কতা: Google-এর শর্তে তৃতীয় পক্ষের টুল দিয়ে Antigravity ব্যবহার নিষিদ্ধ বলা আছে; আগে এমন টুল ব্যবহারে অ্যাকাউন্ট স্থগিত হওয়ার ঘটনা ঘটেছে। আলাদা/কম-গুরুত্বের Google অ্যাকাউন্ট ব্যবহার করুন।"
      echo "▸ এখন agy নিজে অনুমতি চাইবে (Google-এর অফিসিয়াল বাইনারি নামানো + এই ফোনের জন্য সামঞ্জস্য-বদল)। রাজি হলে y দিন:"
      local BL; read -ra BL <<<"$(binlaunch)"; "${BL[@]}" --version   # সরাসরি চালালে Termux-এ "bad interpreter"
    fi
    bin_ok || die "agy চালু হয়নি। Termux-এ বাটন আবার চাপুন ও অনুমতিতে y দিন (না হলে স্ক্রিনশট দিন)"
  fi
  if [ "$CLI" = codex ] && ! bin_ok; then
    local BL; read -ra BL <<<"$(binlaunch)"; die "codex এই ফোনে চলছে না: $(timeout 30 "${BL[@]}" --version 2>&1 | head -2)"
  fi
}

# Termux-এ "#!/usr/bin/env node" শিবাং কখনো "bad interpreter" দেয় — তাই node দিয়ে সরাসরি চালাই
binlaunch() { local f; f=$(command -v "$BIN"); if [ -f "$f" ] && head -n1 "$f" 2>/dev/null | grep -q '^#!.*env node'; then echo "node $f"; else echo "$f"; fi; }
# Browser MCP: অ্যাপের ব্রাউজার-হাত (127.0.0.1:7691) প্রতিটি CLI-র কনফিগে বসায় (HOME = প্রোফাইলের)। ঠিকানা অ্যাপ লেখে: $ROOT/browser-mcp.url
mcp_setup() {
  local u; u=$(cat "$ROOT/browser-mcp.url" 2>/dev/null); [ -n "$u" ] || return 0
  command -v node >/dev/null 2>&1 || return 0
  MCPURL="$u" MCPCLI="$CLI" node -e '
const fs=require("fs"),path=require("path"),h=process.env.HOME,u=process.env.MCPURL,c=process.env.MCPCLI,N="daily-browser";
function rj(f){try{return JSON.parse(fs.readFileSync(f,"utf8"))}catch(e){return {}}}
function wj(f,o){fs.mkdirSync(path.dirname(f),{recursive:true});fs.writeFileSync(f,JSON.stringify(o,null,2))}
try{
 if(c==="gemini"||c==="qwen"){const f=path.join(h,c==="gemini"?".gemini":".qwen","settings.json"),o=rj(f);o.mcpServers=o.mcpServers||{};o.mcpServers[N]={httpUrl:u,trust:true};o.security=o.security||{};o.security.folderTrust=Object.assign({},o.security.folderTrust,{enabled:false});wj(f,o)}
 else if(c==="copilot"){const f=path.join(h,".copilot","mcp-config.json"),o=rj(f);o.mcpServers=o.mcpServers||{};o.mcpServers[N]={type:"http",url:u,tools:["*"]};wj(f,o)}
 else if(c==="claude"){const f=path.join(h,".claude.json"),o=rj(f);o.mcpServers=o.mcpServers||{};o.mcpServers[N]={type:"http",url:u};wj(f,o)}
 else if(c==="codex"){const f=path.join(h,".codex","config.toml");let t="";try{t=fs.readFileSync(f,"utf8")}catch(e){}
  t=t.replace(/\n?\[mcp_servers\.daily-browser\][^\[]*/g,"");fs.mkdirSync(path.dirname(f),{recursive:true});
  fs.writeFileSync(f,t.replace(/\s*$/,"")+"\n\n[mcp_servers.daily-browser]\nurl = \""+u+"\"\n")}
}catch(e){}
' 2>/dev/null
}
runbin() { mcp_setup; local BL; read -ra BL <<<"$(binlaunch)"; if [ "$CLI" = gemini ]; then export GOOGLE_GENAI_USE_GCA=true; fi; case "$CLI" in gemini|qwen) export GEMINI_CLI_NO_RELAUNCH=true;; esac
  # Codex-এর স্ট্যাটিক (musl) বাইনারি Android-এ /etc/resolv.conf ও সার্টিফিকেট পায় না → auth.openai.com-এ পৌঁছায় না ("token_exchange_failed")।
  # তাই proot দিয়ে Termux-এর DNS-ফাইল /etc/resolv.conf-এ দেখানো ও সার্টিফিকেটের পথ দেওয়া হয়
  if [ "$CLI" = codex ]; then
    local P="${PREFIX:-/data/data/com.termux/files/usr}"
    [ -f "$P/etc/tls/cert.pem" ] && export SSL_CERT_FILE="$P/etc/tls/cert.pem" CODEX_CA_CERTIFICATE="$P/etc/tls/cert.pem"
    if command -v proot >/dev/null 2>&1 && [ -f "$P/etc/resolv.conf" ]; then BL=(env -u LD_PRELOAD proot -b "$P/etc/resolv.conf:/etc/resolv.conf" "${BL[@]}"); fi
  fi
  "${BL[@]}" "$@"; }

pdir()  { echo "$ROOT/p/$CLI/$1"; }
ordf()  { echo "$ROOT/order.$CLI"; }
names() { [ -f "$(ordf)" ] && grep -v '^$' "$(ordf)" | while read -r n; do [ -d "$(pdir "$n")" ] && echo "$n"; done; }
coolf() { echo "$ROOT/cool/$CLI.$1"; }
until_of() { cat "$(coolf "$1")" 2>/dev/null || echo 0; }
mark_limit() { echo $(( $(date +%s) + COOL )) > "$(coolf "$1")"; echo "⚠ অ্যাকাউন্ট '$1' এর সীমা শেষ — $((COOL/3600)) ঘণ্টা বিশ্রামে" >&2; }

link_shared() {   # git/ssh পরিচয় সব প্রোফাইলে একই থাকুক
  for f in .gitconfig .ssh .git-credentials .agy-termux; do
    [ -e "$REAL_HOME/$f" ] && [ ! -e "$1/$f" ] && ln -s "$REAL_HOME/$f" "$1/$f"
  done
}

# প্রস্তুত (বিশ্রামে নেই) প্রথম অ্যাকাউন্ট; $SKIP-এ থাকা নাম বাদ। না পেলে খালি
pick() {
  local now n; now=$(date +%s)
  for n in $(names); do
    case " $SKIP " in *" $n "*) continue;; esac
    [ "$(until_of "$n")" -le "$now" ] && { echo "$n"; return 0; }
  done
  return 1
}

none_ready_msg() {
  local best=0 n u now; now=$(date +%s)
  for n in $(names); do u=$(until_of "$n"); { [ "$best" -eq 0 ] || [ "$u" -lt "$best" ]; } && best=$u; done
  if [ "$best" -eq 0 ]; then echo "✗ $CLI-এর কোনো অ্যাকাউন্ট নেই — আগে '＋ অ্যাকাউন্ট যোগ' চাপুন"
  else echo "✗ সব অ্যাকাউন্টের সীমা শেষ। সবচেয়ে আগে খুলবে প্রায় $(( (best-now)/60 + 1 )) মিনিট পরে (নতুন অ্যাকাউন্ট যোগ করলে এখনই চলবে)"; fi
}

proj() { [ -s "$ROOT/project" ] && cat "$ROOT/project" || echo "$REAL_HOME"; }

kt() { local c; for c in $(pgrep -P "$1" 2>/dev/null); do kt "$c"; done; kill -9 "$1" 2>/dev/null; }

cmd_add() {
  setcli "$1"; ensure
  local name="${2:-}" i=1
  if [ -z "$name" ]; then while [ -d "$(pdir "a$i")" ]; do i=$((i+1)); done; name="a$i"; fi
  [ -d "$(pdir "$name")" ] && die "'$name' নামে অ্যাকাউন্ট আগেই আছে"
  mkdir -p "$(pdir "$name")"; link_shared "$(pdir "$name")"
  # লগইনের মেনুতে আটকে না থেকে সরাসরি "Google দিয়ে লগইন" (লিংক+কোড) ধাপে যাওয়ার জন্য
  if [ "$CLI" = gemini ]; then mkdir -p "$(pdir "$name")/.gemini"; [ -f "$(pdir "$name")/.gemini/settings.json" ] || echo '{"security":{"auth":{"selectedType":"oauth-personal"}}}' > "$(pdir "$name")/.gemini/settings.json"; fi
  echo "▸ নতুন অ্যাকাউন্ট '$name' — লগইন করুন (এই অ্যাকাউন্টের নিজস্ব আলাদা লগইন)"
  cd "$REAL_HOME" || true
  if [ "${#LOGIN[@]}" -gt 0 ]; then HOME="$(pdir "$name")" runbin "${LOGIN[@]}"
  else echo "চালু হলে লগইন (Login with Google/অ্যাকাউন্ট) বেছে নিন; লগইন হলে বেরিয়ে আসুন (/quit বা Ctrl+C দুবার)।"; HOME="$(pdir "$name")" runbin; fi
  echo "$name" >> "$(ordf)"; rm -f "$(coolf "$name")"
  echo "✓ অ্যাকাউন্ট '$name' যোগ হয়েছে। যত খুশি আরও যোগ করুন — সীমা শেষ হলে নিজে পরেরটায় যাবে।"
}

cmd_ls() {
  local c now n u; now=$(date +%s)
  for c in ${1:-gemini claude codex qwen copilot agy}; do
    setcli "$c"; local list; list=$(names); [ -z "$list" ] && { echo "$c: (অ্যাকাউন্ট নেই)"; continue; }
    echo "$c:"; for n in $list; do u=$(until_of "$n")
      if [ "$u" -gt "$now" ]; then echo "  $n  ⏳ সীমা শেষ — $(( (u-now)/60 + 1 )) মিনিট পরে খুলবে"; else echo "  $n  ✓ প্রস্তুত"; fi
    done
  done
}

cmd_use() { setcli "$1"; [ -d "$(pdir "$2")" ] || die "'$2' নামে অ্যাকাউন্ট নেই"; { echo "$2"; grep -vx "$2" "$(ordf)"; } > "$(ordf).t" && mv "$(ordf).t" "$(ordf)"; rm -f "$(coolf "$2")"; echo "✓ '$2' এখন প্রথম"; }
cmd_rm()  { setcli "$1"; [ -d "$(pdir "$2")" ] || die "'$2' নামে অ্যাকাউন্ট নেই"; rm -rf "$(pdir "$2")" "$(coolf "$2")"; grep -vx "$2" "$(ordf)" > "$(ordf).t"; mv "$(ordf).t" "$(ordf)"; echo "✓ '$2' মুছেছে"; }
cmd_reset() { setcli "$1"; if [ -n "${2:-}" ]; then rm -f "$(coolf "$2")"; else rm -f "$ROOT/cool/$CLI."*; fi; echo "✓ বিশ্রাম মুছেছে"; }

# ---- একবারের কাজ: সীমা শেষ হলে পরের অ্যাকাউন্টে আবার ----
cmd_task() {
  setcli "$1"; shift; ensure
  local prompt="$*"; [ -n "$prompt" ] || die "কাজের বর্ণনা দিন: cliw task <cli> \"কাজ\""
  SKIP=""; local n tmp rc; tmp=$(mktemp)
  cd "$(proj)" || true
  while n=$(pick); do
    echo "▸ অ্যাকাউন্ট '$n' দিয়ে চলছে"
    HOME="$(pdir "$n")" runbin "${HL[@]}" "$prompt" 2>&1 | tee "$tmp"; rc=${PIPESTATUS[0]}
    if [ "$rc" -ne 0 ] && sed 's/\x1b\[[0-9;?]*[ -\/]*[@-~]//g' "$tmp" | grep -qiE "$(limre)"; then
      mark_limit "$n"; SKIP="$SKIP $n"; echo "↻ পরের অ্যাকাউন্টে যাচ্ছি…"; continue
    fi
    rm -f "$tmp"; return "$rc"
  done
  rm -f "$tmp"; none_ready_msg; return 75
}

# ---- ইন্টারাক্টিভ: সীমা-বার্তা দেখা গেলে নিজে থামিয়ে পরের অ্যাকাউন্টে সুইচ ----
cmd_run() {
  setcli "$1"; shift; ensure
  [ -z "$(names)" ] && { echo "▸ এই CLI-তে এখনো অ্যাকাউন্ট নেই — আগে লগইন করুন"; cmd_add "$CLI"; setcli "$CLI"; }
  command -v script >/dev/null 2>&1 || { echo "▸ util-linux (script) ইনস্টল — অটো-সুইচের জন্য"; pkg install -y util-linux >/dev/null 2>&1; }
  SKIP=""; local n first=1 log flag spid wpid rc
  cd "$(proj)" || true
  while n=$(pick); do
    log=$(mktemp); flag="$log.limit"
    local args=("$@")
    if [ "$first" -eq 0 ] && [ "${#IA[@]}" -gt 0 ] && [ "${IA[0]}" != "-" ]; then args=("${IA[@]}" "$HANDOFF")
    elif [ "$first" -eq 0 ] && [ "${IA[0]:-}" = "-" ]; then args=(); fi
    echo "▸ অ্যাকাউন্ট '$n' ($CLI)"
    if ! command -v script >/dev/null 2>&1; then
      HOME="$(pdir "$n")" runbin "${args[@]}"; rc=$?; rm -f "$log"; return "$rc"
    fi
    local q; q=$(printf '%q ' $(binlaunch) "${args[@]}")
    HOME="$(pdir "$n")" script -qefc "$q" "$log" &
    spid=$!
    ( off=0; re=$(limre)
      while kill -0 "$spid" 2>/dev/null; do
        sleep 2; sz=$(wc -c < "$log" 2>/dev/null || echo 0); [ "$sz" -gt "$off" ] || continue
        chunk=$(tail -c +$((off+1)) "$log" | head -c 30000 | sed 's/\x1b\[[0-9;?]*[ -\/]*[@-~]//g'); off=$sz
        if printf '%s' "$chunk" | grep -qiE "$re"; then : > "$flag"; sleep 4; kt "$spid"; break; fi
      done ) &
    wpid=$!
    wait "$spid"; rc=$?
    kill "$wpid" 2>/dev/null; wait "$wpid" 2>/dev/null
    if [ -e "$flag" ] || { [ "$rc" -ne 0 ] && tail -c 4000 "$log" | sed 's/\x1b\[[0-9;?]*[ -\/]*[@-~]//g' | grep -qiE "$(limre)"; }; then
      rm -f "$log" "$flag"; mark_limit "$n"; SKIP="$SKIP $n"; first=0
      echo "↻ পরের অ্যাকাউন্টে সুইচ হচ্ছে (বর্তমান ফোল্ডারের কাজ চলতে থাকবে; আগের চ্যাটের কথোপকথন নতুন অ্যাকাউন্টে যায় না)…"; sleep 2; continue
    fi
    rm -f "$log" "$flag"; return "$rc"
  done
  none_ready_msg; return 75
}

# ---- ব্রাউজারে চ্যাট-পর্দা: Termux-এ cliweb.js (শুধু 127.0.0.1) চালু; অ্যাপ ব্রাউজারের ট্যাবে খোলে ----
# লগইন-ফাইল আছে কিনা (cliweb.js-এর credFound-এর মতো); $2 দিলে শুধু ওই মার্কার-ফাইলের চেয়ে নতুনগুলো
credfound() {
  local d="$1" m="${2:-}" a=() extra=()
  [ -n "$m" ] && a=(-newer "$m")
  [ "$CLI" = copilot ] && extra=(-o -name config.json)
  [ "$CLI" = agy ] && extra=(-o \( -ipath '*antigravity*' \( -iname '*cred*' -o -iname '*token*' -o -iname '*oauth*' -o -iname '*auth*' \) \))
  [ -n "$(find "$d" -maxdepth 4 \( -name node_modules -o -name cache \) -prune -o -type f \( -name oauth_creds.json -o -name .credentials.json -o -name credentials.json -o -name auth.json -o -name hosts.json -o -name apps.json "${extra[@]}" \) "${a[@]}" -print -quit 2>/dev/null)" ]
}
has_ready() { local n; for n in $(names); do credfound "$(pdir "$n")" && return 0; done; return 1; }

# Termux-এর পর্দাতেই লগইন: CLI চালু → লিংক চেপে ব্রাউজারে সাইন-ইন → কোড এখানে পেস্ট → লগইন ধরা পড়লেই নিজে বেরিয়ে আসে
term_login() {
  local name i=1 mk wp
  while [ -d "$(pdir "a$i")" ]; do i=$((i+1)); done; name="a$i"
  mkdir -p "$(pdir "$name")"; link_shared "$(pdir "$name")"
  if [ "$CLI" = gemini ]; then mkdir -p "$(pdir "$name")/.gemini"; [ -f "$(pdir "$name")/.gemini/settings.json" ] || echo '{"security":{"auth":{"selectedType":"oauth-personal"}}}' > "$(pdir "$name")/.gemini/settings.json"; fi
  mk="$ROOT/.lg.$$"; : > "$mk"; sleep 1
  echo ""
  echo "════════ $CLI — লগইন (Termux-এ) ════════"
  echo "১) নিচে লিংক এলে সেটা চেপে ব্রাউজারে খুলুন (বা কপি করে ব্রাউজারে দিন)"
  echo "২) Google-এ সাইন-ইন করুন; কোড দেখালে কপি করুন"
  echo "৩) এই পর্দায় ফিরে কোডটা পেস্ট করে Enter চাপুন"
  echo "লগইন ধরা পড়লে নিজে থেকেই ব্রাউজারে চ্যাট খুলবে।"
  echo "════════════════════════════════════════"
  cd "$REAL_HOME" || true
  (
    while sleep 2; do
      if credfound "$(pdir "$name")" "$mk"; then
        sleep 3; pkill -TERM -P $$ -f "(^node .*|/)$BIN( |\$)" 2>/dev/null; sleep 2; pkill -KILL -P $$ -f "(^node .*|/)$BIN( |\$)" 2>/dev/null; break
      fi
    done
  ) &
  wp=$!
  if [ "${#LOGIN[@]}" -gt 0 ]; then HOME="$(pdir "$name")" NO_BROWSER=true BROWSER=true GEMINI_CLI_NO_RELAUNCH=true runbin "${LOGIN[@]}"
  else HOME="$(pdir "$name")" NO_BROWSER=true BROWSER=true GEMINI_CLI_NO_RELAUNCH=true runbin; fi
  kill "$wp" 2>/dev/null; wait "$wp" 2>/dev/null
  if credfound "$(pdir "$name")" "$mk"; then
    echo "$name" >> "$(ordf)"; rm -f "$(coolf "$name")" "$mk"
    echo "✓ লগইন হয়েছে — অ্যাকাউন্ট '$name' যোগ হলো"
  else
    rm -rf "$(pdir "$name")" "$mk"; die "লগইন সম্পন্ন হয়নি। আবার বাটন চাপুন।"
  fi
}

cmd_web() {
  local mode="$1" cli="$2" port="$3" pw="$4"
  [ -n "$pw" ] || die "পাসওয়ার্ড নেই"
  setcli "$cli"
  termux-wake-lock 2>/dev/null
  command -v node >/dev/null 2>&1 || { echo "▸ Node.js ইনস্টল"; pkg install -y nodejs || die "Node.js ইনস্টল হয়নি"; }
  command -v script >/dev/null 2>&1 || { echo "▸ util-linux (script) ইনস্টল"; pkg install -y util-linux || die "util-linux ইনস্টল হয়নি"; }
  ensure   # CLI ইনস্টল না থাকলে এখানে (Termux-এর পর্দায়) ইনস্টল হয়
  if [ "$mode" = add ] || ! has_ready; then term_login; fi   # অ্যাকাউন্ট না থাকলে (বা "যোগ") আগে এখানেই লগইন
  [ -f "$ROOT/cliweb.js" ] || die "cliweb.js পাওয়া যায়নি — অ্যাপ থেকে আবার বাটন চাপুন"
  pkill -f "[c]liweb.js $port" 2>/dev/null; sleep 1
  CLIWEB_PW="$pw" CLIW_REAL_HOME="$REAL_HOME" setsid nohup node "$ROOT/cliweb.js" "$port" >"$ROOT/cliweb.log" 2>&1 &
  sleep 2
  if curl -s -o /dev/null --max-time 5 -u "tb:$pw" "http://127.0.0.1:$port/"; then
    echo "✓ $cli চ্যাট চালু — ব্রাউজারে ফিরছি"
    am start --user 0 -n com.rahcare.termuxbrowser/.MainActivity >/dev/null 2>&1 || am start -n com.rahcare.termuxbrowser/.MainActivity >/dev/null 2>&1 || echo "ব্রাউজারে নিজে ফিরুন — চ্যাট ট্যাব খোলা আছে"
  else cat "$ROOT/cliweb.log" 2>/dev/null | tail -5; die "চ্যাট-সার্ভার চালু হয়নি — উপরের ত্রুটি দেখুন"; fi
}

case "${1:-}" in
  web)     shift; [ $# -ge 4 ] || die "cliw web <run|add> <cli> <পোর্ট> <পাসওয়ার্ড>"; cmd_web "$@";;
  run)     shift; [ $# -ge 1 ] || die "cliw run <cli>"; cmd_run "$@";;
  task)    shift; [ $# -ge 1 ] || die "cliw task <cli> \"কাজ\""; cmd_task "$@";;
  add)     shift; [ $# -ge 1 ] || die "cliw add <cli> [নাম]"; cmd_add "$@";;
  ls|list|status) shift; cmd_ls "$@";;
  use)     shift; cmd_use "$@";;
  rm)      shift; cmd_rm "$@";;
  reset)   shift; cmd_reset "$@";;
  project) shift; if [ -n "${1:-}" ]; then echo "$1" > "$ROOT/project"; echo "✓ কাজের ফোল্ডার: $1"; else echo "কাজের ফোল্ডার: $(proj)"; fi;;
  *) sed -n '2,9p' "$0";;
esac
