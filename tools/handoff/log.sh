#!/usr/bin/env bash
# প্রতিটি ধাপ শেষে: ./tools/handoff/log.sh "কী হলো | এরপর কী"
# খাতায় লেখে, সব বদল wip ব্রাঞ্চে কমিট করে পুশ করে (main-এ বিল্ড চলে না)।
. "$(dirname "$0")/_common.sh"
msg="$(printf '%s' "${*:-ধাপ শেষ}" | scrub)"
printf -- '- %s — %s\n' "$(date -u '+%Y-%m-%d %H:%M UTC')" "$msg" >> "$LOG"
[ "$(git rev-parse --abbrev-ref HEAD)" = "$WIP" ] || git checkout -q -B "$WIP"
git add -A; git add -f "$LOG"
git -c user.name="${GIT_AUTHOR_NAME:-handoff}" -c user.email="${GIT_AUTHOR_EMAIL:-handoff@local}" commit -q --allow-empty -m "wip: $msg"
if gitp push -q origin "$WIP" 2>/dev/null || gitp push -q --force-with-lease origin "$WIP" 2>/dev/null; then
  echo "✓ জমা হয়েছে (origin/$WIP): $msg"
else echo "✗ পুশ ব্যর্থ — টোকেন (export GH_TOKEN=…) ও নেট দেখে আবার চালাও; কাজ লোকাল wip-এ কমিট আছে"; exit 1; fi
