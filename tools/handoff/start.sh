#!/usr/bin/env bash
# নতুন সেশনের শুরুতে: আগের কাজের খাতা ও অসমাপ্ত কাজ (wip ব্রাঞ্চ) নামায়।
. "$(dirname "$0")/_common.sh"
gitp fetch -q origin 2>/dev/null || echo "(সতর্কতা: fetch ব্যর্থ — টোকেন/নেট দেখুন)"
if git rev-parse -q --verify "origin/$WIP" >/dev/null; then
  ahead=$(git rev-list --count "origin/main..origin/$WIP" 2>/dev/null || echo 0)
  echo "== wip ব্রাঞ্চ পাওয়া গেছে: main-এর চেয়ে $ahead কমিট এগিয়ে =="
  git checkout -q -B "$WIP" "origin/$WIP" 2>&1 | tail -2
  [ -f "$LOG" ] && { echo "== কাজের খাতা (শেষ ৬০ লাইন) =="; tail -n 60 "$LOG"; }
  echo "== অসমাপ্ত কাজের ফাইল (main-এর তুলনায) =="; git diff --stat "origin/main...HEAD" | tail -25
  echo ">> এখান থেকেই চালিয়ে যাও; আবার গোড়া থেকে শুরু কোরো না।"
else
  echo "== wip ব্রাঞ্চ নেই: নতুন কাজ। main থেকে শুরু =="
  git checkout -q main 2>/dev/null; git pull -q --ff-only 2>/dev/null
  git checkout -q -B "$WIP"
fi
if [ -f CLAUDE.md ]; then echo "== CLAUDE.md আছে — পড়ে নাও =="; fi
exit 0
