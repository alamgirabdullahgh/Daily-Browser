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
    claude)  PKG=@anthropic-ai/claude-code; BIN=claude; HL=(--allowedTools=mcp__daily-browser -p);     IA=();     LOGIN=();;
    codex)   PKG=@openai/codex;          BIN=codex;   HL=(exec --skip-git-repo-check);     IA=();     LOGIN=(login);;
    qwen)    PKG=@qwen-code/qwen-code;   BIN=qwen;    HL=(-p);       IA=(-i);   LOGIN=();;
    copilot) PKG=@github/copilot;        BIN=copilot; HL=(--allow-tool=daily-browser -p);       IA=(-);    LOGIN=(login);;
    *) die "অচেনা CLI: $CLI (gemini claude codex qwen copilot)";;
  esac
}

ensure() {
  command -v "$BIN" >/dev/null 2>&1 && return 0
  command -v npm >/dev/null 2>&1 || { echo "▸ Node.js ইনস্টল"; pkg install -y nodejs || die "Node.js ইনস্টল হয়নি"; }
  echo "▸ $BIN ইনস্টল ($PKG)"
  npm install -g "$PKG" || die "$PKG ইনস্টল হয়নি"
  command -v "$BIN" >/dev/null 2>&1 || die "$BIN ইনস্টলের পরও পাওয়া যায়নি (এই CLI এই ফোনে চলে না হতে পারে)"
}

# Termux-এ "#!/usr/bin/env node" শিবাং কখনো "bad interpreter" দেয় — তাই node দিয়ে সরাসরি চালাই
binlaunch() { local f; f=$(command -v "$BIN"); if [ -f "$f" ] && head -n1 "$f" 2>/dev/null | grep -q '^#!.*env node'; then echo "node $f"; else echo "$f"; fi; }
runbin() { local BL; read -ra BL <<<"$(binlaunch)"; if [ "$CLI" = gemini ]; then export GOOGLE_GENAI_USE_GCA=true; fi; "${BL[@]}" "$@"; }

pdir()  { echo "$ROOT/p/$CLI/$1"; }

# ---- ব্রাউজার-নিয়ন্ত্রণ (অ্যাপের MCP সার্ভার): প্রতিটি অ্যাকাউন্টের কনফিগে একবার বসে; টোকেন বদলালে আবার ----
MCP_URL="http://127.0.0.1:7691/mcp"
mcpsetup() {
  local d="$1" t; t=$(cat "$ROOT/mcp.token" 2>/dev/null); [ -n "$t" ] || return 0
  export DAILY_MCP_TOKEN="$t"
  [ "$(cat "$d/.daily-mcp" 2>/dev/null)" = "1 $t" ] && return 0
  local h="Authorization: Bearer $t" ok=1
  case "$CLI" in
    gemini|qwen) HOME="$d" runbin mcp remove -s user daily-browser >/dev/null 2>&1
                 HOME="$d" runbin mcp add -s user -t http --trust -H "$h" daily-browser "$MCP_URL" >/dev/null 2>&1 || ok=0;;
    claude)      HOME="$d" runbin mcp remove -s user daily-browser >/dev/null 2>&1
                 HOME="$d" runbin mcp add -s user --transport http daily-browser "$MCP_URL" --header "$h" >/dev/null 2>&1 || ok=0;;
    copilot)     HOME="$d" runbin mcp remove daily-browser >/dev/null 2>&1
                 HOME="$d" runbin mcp add --transport http --header "$h" daily-browser "$MCP_URL" >/dev/null 2>&1 || ok=0;;
    codex)       HOME="$d" runbin mcp remove daily-browser >/dev/null 2>&1
                 HOME="$d" runbin mcp add daily-browser --url "$MCP_URL" --bearer-token-env-var DAILY_MCP_TOKEN >/dev/null 2>&1 || ok=0
                 # exec মোডে অনুমতি চাইতে পারে না, তাই শুধু এই সার্ভারের টুল আগে থেকে অনুমোদিত
                 [ "$ok" = 1 ] && sed -i '/^\[mcp_servers\.daily-browser\]/a default_tools_approval_mode = "approve"' "$d/.codex/config.toml";;
  esac
  if [ "$ok" = 1 ]; then ( umask 077; echo "1 $t" > "$d/.daily-mcp" ); else echo "(ব্রাউজার-নিয়ন্ত্রণ এই CLI-তে বসানো যায়নি)" >&2; fi
}
ordf()  { echo "$ROOT/order.$CLI"; }
names() { [ -f "$(ordf)" ] && grep -v '^$' "$(ordf)" | while read -r n; do [ -d "$(pdir "$n")" ] && echo "$n"; done; }
coolf() { echo "$ROOT/cool/$CLI.$1"; }
until_of() { cat "$(coolf "$1")" 2>/dev/null || echo 0; }
mark_limit() { echo $(( $(date +%s) + COOL )) > "$(coolf "$1")"; echo "⚠ অ্যাকাউন্ট '$1' এর সীমা শেষ — $((COOL/3600)) ঘণ্টা বিশ্রামে" >&2; }

link_shared() {   # git/ssh পরিচয় সব প্রোফাইলে একই থাকুক
  for f in .gitconfig .ssh .git-credentials; do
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
  for c in ${1:-gemini claude codex qwen copilot}; do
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
    mcpsetup "$(pdir "$n")"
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
    mcpsetup "$(pdir "$n")"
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
cmd_web() {
  local mode="$1" cli="$2" port="$3" pw="$4"
  [ -n "$pw" ] || die "পাসওয়ার্ড নেই"
  setcli "$cli"
  ( umask 077; printf '%s\n' "$pw" > "$ROOT/mcp.token" )
  termux-wake-lock 2>/dev/null
  command -v node >/dev/null 2>&1 || { echo "▸ Node.js ইনস্টল"; pkg install -y nodejs || die "Node.js ইনস্টল হয়নি"; }
  command -v script >/dev/null 2>&1 || { echo "▸ util-linux (script) ইনস্টল"; pkg install -y util-linux || die "util-linux ইনস্টল হয়নি"; }
  ensure   # CLI ইনস্টল না থাকলে এখানে (Termux-এর পর্দায়) ইনস্টল হয়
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
