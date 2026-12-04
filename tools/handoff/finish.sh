#!/usr/bin/env bash
# কাজ শেষ ও যাচাই হলে: wip-এর সব বদল (খাতা ছাড়া) একটা কমিটে main-এ পুশ। ব্যবহার: finish.sh "কমিট বার্তা"
. "$(dirname "$0")/_common.sh"
msg="${*:-কাজ শেষ}"
./tools/handoff/log.sh "শেষ করছি: $msg" || exit 1
git checkout -q main && gitp pull -q --ff-only origin main || { echo "✗ main আপডেট হয়নি"; exit 1; }
git merge --squash "$WIP" >/dev/null 2>&1 || { echo "✗ মার্জ দ্বন্দ্ব — হাতে মেটাও"; exit 1; }
git rm -rq --cached .handoff 2>/dev/null
git -c user.name="${GIT_AUTHOR_NAME:-handoff}" -c user.email="${GIT_AUTHOR_EMAIL:-handoff@local}" commit -q -m "$msg" && gitp push -q origin main && echo "✓ main-এ পুশ হয়েছে: $msg" || echo "✗ main পুশ ব্যর্থ"
