#!/usr/bin/env bash
# সবার সাধারণ অংশ। GH_TOKEN থাকলে শুধু ওই কমান্ডের জন্য ব্যবহার হয়; কোথাও লেখা/সংরক্ষণ হয় না।
ROOT="$(git rev-parse --show-toplevel)"; cd "$ROOT" || exit 1
HD="$ROOT/.handoff"; LOG="$HD/WORKLOG.md"; WIP="wip"
mkdir -p "$HD"
gitp() {
  if [ -n "${GH_TOKEN:-}" ]; then
    git -c "http.https://github.com/.extraheader=Authorization: Basic $(printf 'x-access-token:%s' "$GH_TOKEN" | base64 -w0)" "$@"
  else git "$@"; fi
}
scrub() { sed -E 's/github_pat_[A-Za-z0-9_]+/***/g; s/ghp_[A-Za-z0-9]{20,}/***/g'; }
