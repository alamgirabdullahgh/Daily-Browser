#!/usr/bin/env node
// cliweb — AI CLI-র চ্যাট-পর্দা (টার্মিনাল নয়)। Termux-এ চলে, শুধু 127.0.0.1; ব্রাউজারের ট্যাবে খোলে।
// ব্যবহার: CLIWEB_PW=পাসওয়ার্ড node cliweb.js <পোর্ট>      (cliw স্ক্রিপ্ট একই ফোল্ডারে)
const http = require('http'), fs = require('fs'), path = require('path'), cp = require('child_process');
const PORT = parseInt(process.argv[2] || '7690', 10), PW = process.env.CLIWEB_PW || '';
const HOME = process.env.CLIW_REAL_HOME || process.env.HOME, ROOT = path.join(HOME, '.tb/cli');
const CLIW = process.env.CLIW_BIN || path.join(ROOT, 'cliw');
const CLIS = { gemini: '💎 Gemini', claude: '🟠 Claude Code', codex: '🟢 ChatGPT (Codex)', qwen: '🟣 Qwen', copilot: '🐙 Copilot', agy: '🌌 Antigravity' };
const ANSI = /\x1b\[[0-9;?]*[ -\/]*[@-~]|\x1b\][^\x07]*(\x07|\x1b\\)|\x1b[()][0-9A-B]|\r/g;
const strip = s => s.replace(ANSI, '');
const logins = new Map(); let lid = 0;
process.on('uncaughtException', e => { try { console.error('uncaught:', e && e.stack || e); } catch (_) {} });
process.on('unhandledRejection', e => { try { console.error('rejection:', e); } catch (_) {} });

function accounts(cli) {
  let names = []; try { names = fs.readFileSync(path.join(ROOT, 'order.' + cli), 'utf8').split('\n').filter(Boolean); } catch (_) {}
  const now = Date.now() / 1000;
  return names.filter(n => fs.existsSync(path.join(ROOT, 'p', cli, n))).map(n => {
    let u = 0; try { u = parseInt(fs.readFileSync(path.join(ROOT, 'cool', cli + '.' + n), 'utf8'), 10) || 0; } catch (_) {}
    return { name: n, ready: u <= now, waitMin: u > now ? Math.ceil((u - now) / 60) : 0, ok: credFound(path.join(ROOT, 'p', cli, n), 0, cli) };
  });
}
function state() {
  let project = HOME; try { project = fs.readFileSync(path.join(ROOT, 'project'), 'utf8').trim() || HOME; } catch (_) {}
  const o = { project, clis: {} };
  for (const c of Object.keys(CLIS)) o.clis[c] = { title: CLIS[c], accounts: accounts(c) };
  return o;
}
function auth(req) {
  if (!PW) return false;
  const h = req.headers.authorization || '';
  if (!h.startsWith('Basic ')) return false;
  return Buffer.from(h.slice(6), 'base64').toString() === 'tb:' + PW;
}
function body(req) { return new Promise(r => { let b = ''; req.on('data', d => { b += d; if (b.length > 2e6) req.destroy(); }); req.on('end', () => { try { r(JSON.parse(b || '{}')); } catch (_) { r({}); } }); }); }
function ev(res, o) { try { res.write(JSON.stringify(o) + '\n'); } catch (_) {} }
function stream(res) { res.writeHead(200, { 'Content-Type': 'application/x-ndjson; charset=utf-8', 'Cache-Control': 'no-store', 'X-Accel-Buffering': 'no' }); }

function buildPrompt(text, history) {
  const h = (history || []).slice(-8).map(m => (m.role === 'user' ? 'User: ' : 'Assistant: ') + String(m.text).slice(0, 1500)).join('\n');
  return h ? 'Continue this conversation. Reply only to the last user message.\n\n' + h + '\nUser: ' + text : text;
}

// pid-র বংশের প্রক্রিয়াগুলোর নাম (/proc থেকে; Android-এও নিজের uid-র প্রক্রিয়া দেখা যায়)
function procTree(root) {
  let ents = []; try { ents = fs.readdirSync('/proc').filter(x => /^\d+$/.test(x)); } catch (_) { return '(/proc পড়া যায়নি)'; }
  const kids = new Map(), info = new Map();
  for (const pid of ents) {
    try {
      const st = fs.readFileSync('/proc/' + pid + '/stat', 'utf8'); const pp = st.slice(st.lastIndexOf(')') + 2).split(' ')[1];
      if (!kids.has(pp)) kids.set(pp, []); kids.get(pp).push(pid);
      let cl = ''; try { cl = fs.readFileSync('/proc/' + pid + '/cmdline', 'utf8').split('\0').filter(Boolean).slice(0, 3).map(x => path.basename(x)).join(' '); } catch (_) {}
      info.set(pid, cl.slice(0, 40) || '?');
    } catch (_) {}
  }
  const out = []; const walk = (pid, d) => { if (d > 6 || out.length > 8) return; if (d) out.push(info.get(pid) || pid); for (const k of kids.get(String(pid)) || []) walk(k, d + 1); };
  walk(String(root), 0);
  return out.length ? out.join(' › ') : '(কোনো প্রক্রিয়া নেই — শেষ হয়ে গেছে?)';
}
async function send(req, res) {
  const b = await body(req); const cli = String(b.cli || ''), text = String(b.text || '').trim();
  if (!CLIS[cli] || !text) { res.writeHead(400); return res.end('bad'); }
  stream(res);
  const env = Object.assign({}, process.env, { CLIW_REAL_HOME: HOME, NO_COLOR: '1', FORCE_COLOR: '0', TERM: 'dumb' });
  const p = cp.spawn(CLIW, ['task', cli, buildPrompt(text, b.history)], { env, stdio: ['ignore', 'pipe', 'pipe'] });
  const out = d => ev(res, { t: 'out', text: strip(d.toString()) });
  if (cli === 'gemini') ev(res, { t: 'out', text: '▸ ⚠ Google ১৮ জুন ২০২৬ থেকে Gemini CLI-তে ব্যক্তিগত Google লগইন বন্ধ করেছে, তাই উত্তর না-ও আসতে পারে। ChatGPT (Codex) বা Antigravity বেছে নিন।\n' });
  p.stdout.on('data', out); p.stderr.on('data', out);
  // প্রতি ৪ সেকেন্ডে জানায় কোন প্রক্রিয়া চলছে (দেরি কোথায় আটকাচ্ছে বোঝার জন্য)
  ev(res, { t: 'hb', text: 'সার্ভার বার্তা পেয়েছে ' + new Date().toTimeString().slice(0, 8) });
  const hbt = setInterval(() => { try { ev(res, { t: 'hb', text: 'চলছে: ' + procTree(p.pid) }); } catch (_) {} }, 4000);
  p.on('close', code => { clearInterval(hbt); ev(res, { t: 'end', code }); res.end(); });
  p.on('error', e => { ev(res, { t: 'out', text: '✗ ' + e.message }); ev(res, { t: 'end', code: 1 }); res.end(); });
  res.on('close', () => { clearInterval(hbt); try { p.kill('SIGTERM'); } catch (_) {} });
}

// লগইন: pty (script) দিয়ে cliw add চালায়; লিংক বের করে দেয়; কোড/উত্তর চ্যাটের একই ঘর থেকে /api/input দিয়ে ঢোকে;
// লগইনের ফাইল (তথ্য) তৈরি হলেই নিজে শেষ করে অ্যাকাউন্ট তালিকায় তুলে দেয় — হাতে কিছু চাপতে হয় না
function freeName(cli) {
  let used = []; try { used = fs.readdirSync(path.join(ROOT, 'p', cli)); } catch (_) {}
  let ord = []; try { ord = fs.readFileSync(path.join(ROOT, 'order.' + cli), 'utf8').split('\n'); } catch (_) {}
  let i = 1; while (used.includes('a' + i) || ord.includes('a' + i)) i++; return 'a' + i;
}
function credFound(dir, since, cli) {
  const rx = /^(oauth_creds|credentials|\.credentials|auth|hosts|apps|config)\.json$/;
  const walk = (d, depth) => {
    let es = []; try { es = fs.readdirSync(d); } catch (_) { return false; }
    for (const name of es) {
      if (name === 'node_modules' || name === 'cache') continue;
      const f = path.join(d, name); let st; try { st = fs.statSync(f); } catch (_) { continue; }
      if (st.isFile()) { if ((rx.test(name) || (cli === 'agy' && /antigravity/i.test(f) && /(cred|token|oauth|auth)/i.test(name))) && st.mtimeMs >= since - 1000) return true; }
      else if (st.isDirectory() && depth < 3 && walk(f, depth + 1)) return true;
    }
    return false;
  };
  return walk(dir, 0);
}
async function login(req, res) {
  const b = await body(req); const cli = String(b.cli || '');
  if (!CLIS[cli]) { res.writeHead(400); return res.end('bad'); }
  stream(res);
  const id = String(++lid), name = freeName(cli), started = Date.now(), dir = path.join(ROOT, 'p', cli, name);
  const env = Object.assign({}, process.env, { CLIW_REAL_HOME: HOME, NO_BROWSER: 'true', BROWSER: 'true', TERM: 'xterm', GEMINI_CLI_NO_RELAUNCH: 'true' });
  const rawLog = path.join(ROOT, 'login.log'); try { fs.writeFileSync(rawLog, ''); } catch (_) {}
  const p = cp.spawn('script', ['-qfc', 'stty cols 1000 rows 50 2>/dev/null; "' + CLIW + '" add ' + cli + ' ' + name, '/dev/null'], { env, stdio: ['pipe', 'pipe', 'pipe'] });
  p.stdin.on('error', () => {}); p.stdout.on('error', () => {}); p.stderr.on('error', () => {});
  const w = x => { try { p.stdin.write(x); } catch (_) {} };
  let finishing = false, okSent = false;
  const finish = () => { if (finishing) return; finishing = true; w('\x03'); setTimeout(() => w('\x03'), 500); setTimeout(() => w('/quit\r'), 1100); setTimeout(() => { try { p.kill('SIGTERM'); } catch (_) {} }, 9000); };
  logins.set(id, { p, w, finish }); ev(res, { t: 'id', id, name }); ev(res, { t: 'out', text: '▸ ' + CLIS[cli] + ' চালু হচ্ছে… (প্রথমবার ইনস্টলে কয়েক মিনিট লাগতে পারে)' });
  const seen = new Set(); let buf = '';
  const out = d => {
    try { fs.appendFileSync(rawLog, d); } catch (_) {}
    const s = strip(d.toString()); buf = (buf + s).slice(-6000);
    ev(res, { t: 'out', text: s.split('\n').map(x => x.trim()).filter(x => x && !/^[\u2500-\u257f\s]+$/.test(x)).slice(-10).join('\n') });
    for (const u of (buf.match(/https?:\/\/[^\s"'<>]+/g) || [])) if (!seen.has(u)) { seen.add(u); ev(res, { t: 'url', url: u }); }
    if (cli === 'codex') { const m = buf.match(/\b[A-Z0-9]{4}-[A-Z0-9]{4,6}\b/); if (m && !seen.has('code:' + m[0])) { seen.add('code:' + m[0]); ev(res, { t: 'code', code: m[0] }); } }
  };
  p.stdout.on('data', out); p.stderr.on('data', out);
  const timer = setInterval(() => { if (!okSent && !finishing && credFound(dir, started, cli)) { okSent = true; ev(res, { t: 'ok' }); setTimeout(finish, 2500); } }, 2000);
  const done = code => {
    clearInterval(timer); logins.delete(id);
    // cliw add শেষ হওয়ার আগে মারা গেলেও (সফল লগইন হলে) অ্যাকাউন্ট তালিকায় তুলে দিই
    let ok = credFound(dir, started, cli);
    if (ok) { let ord = ''; try { ord = fs.readFileSync(path.join(ROOT, 'order.' + cli), 'utf8'); } catch (_) {} if (!ord.split('\n').includes(name)) { try { fs.appendFileSync(path.join(ROOT, 'order.' + cli), name + '\n'); } catch (_) {} } }
    else { try { fs.rmSync(dir, { recursive: true, force: true }); } catch (_) {} }   // অসমাপ্ত লগইনের ফাঁকা ফোল্ডার সাফ
    ev(res, { t: 'end', code, ok }); try { res.end(); } catch (_) {}
  };
  p.on('close', done);
  p.on('error', e => { ev(res, { t: 'out', text: '✗ ' + e.message + ' (util-linux ইনস্টল আছে?)' }); done(1); });
  res.on('close', () => { setTimeout(() => { try { p.kill('SIGTERM'); } catch (_) {} }, 1500); });
}
async function input(req, res) {
  const b = await body(req); const l = logins.get(String(b.id));
  if (!l) { res.writeHead(404); return res.end('no'); }
  if (b.finish) l.finish(); else l.w(String(b.text || '') + '\r');
  res.writeHead(200); res.end('ok');
}
function prune(cli) {
  let ord = []; try { ord = fs.readFileSync(path.join(ROOT, 'order.' + cli), 'utf8').split('\n').filter(Boolean); } catch (_) {}
  const keep = ord.filter(n => credFound(path.join(ROOT, 'p', cli, n), 0, cli));
  for (const n of ord) if (!keep.includes(n)) { try { fs.rmSync(path.join(ROOT, 'p', cli, n), { recursive: true, force: true }); } catch (_) {} }
  try { fs.writeFileSync(path.join(ROOT, 'order.' + cli), keep.join('\n') + (keep.length ? '\n' : '')); } catch (_) {}
  let dirs = []; try { dirs = fs.readdirSync(path.join(ROOT, 'p', cli)); } catch (_) {}
  for (const d of dirs) if (!keep.includes(d) && !credFound(path.join(ROOT, 'p', cli, d), 0, cli)) { try { fs.rmSync(path.join(ROOT, 'p', cli, d), { recursive: true, force: true }); } catch (_) {} }
}
function cliwRun(args) { return new Promise(r => cp.execFile(CLIW, args, { env: Object.assign({}, process.env, { CLIW_REAL_HOME: HOME }), timeout: 20000 }, (e, o, er) => r(strip(String(o || '') + String(er || ''))))); }

const VER = 18; // CliAgents.WEB_VER-এর সাথে মিলিয়ে রাখুন — অ্যাপ এটা দেখে নতুন সার্ভার চালু হয়েছে কিনা বোঝে
http.createServer(async (req, res) => {
  if (req.method === 'GET' && req.url === '/ver') { res.writeHead(200, { 'Content-Type': 'text/plain', 'Cache-Control': 'no-store' }); return res.end(String(VER)); }
  if (!auth(req)) { res.writeHead(401, { 'WWW-Authenticate': 'Basic realm="cli"' }); return res.end(); }
  if (req.method === 'GET' && req.url.split('?')[0] === '/api/loginlog') { let t = ''; try { t = fs.readFileSync(path.join(ROOT, 'login.log'), 'utf8'); } catch (_) {} t = strip(t).replace(/[\u2500-\u257f]/g, '').replace(/\r/g, '\n').split('\n').map(x => x.trim()).filter(Boolean).slice(-15).join('\n'); res.writeHead(200, { 'Content-Type': 'text/plain; charset=utf-8', 'Cache-Control': 'no-store' }); return res.end(t || '(CLI থেকে কোনো আউটপুটই আসেনি)'); }
  const u = req.url.split('?')[0];
  try {
    if (req.method === 'GET' && u === '/') { res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store' }); return res.end(HTML); }
    if (req.method === 'GET' && u === '/api/state') { res.writeHead(200, { 'Content-Type': 'application/json' }); return res.end(JSON.stringify(state())); }
    if (req.method === 'POST' && u === '/api/send') return send(req, res);
    if (req.method === 'POST' && u === '/api/login') return login(req, res);
    if (req.method === 'POST' && u === '/api/input') return input(req, res);
    if (req.method === 'POST' && u === '/api/authcode') { const b = await body(req); const code = String(b.code || '').trim(); const ids = [...logins.keys()]; const l = ids.length ? logins.get(ids[ids.length - 1]) : null; if (!l || !code) { res.writeHead(404); return res.end('no'); } l.w(code + '\r'); res.writeHead(200); return res.end('ok'); }
    if (req.method === 'POST' && u === '/api/rm') { const b = await body(req); if (CLIS[b.cli] && /^[\w.-]+$/.test(b.name || '')) await cliwRun(['rm', b.cli, b.name]); res.writeHead(200); return res.end('ok'); }
    if (req.method === 'POST' && u === '/api/prune') { const b = await body(req); if (CLIS[b.cli]) prune(b.cli); res.writeHead(200); return res.end('ok'); }
    if (req.method === 'POST' && u === '/api/reset') { const b = await body(req); if (CLIS[b.cli]) await cliwRun(['reset', b.cli]); res.writeHead(200); return res.end('ok'); }
    res.writeHead(404); res.end();
  } catch (e) { try { res.writeHead(500); res.end(String(e)); } catch (_) {} }
}).listen(PORT, '127.0.0.1', () => console.log('cliweb চালু 127.0.0.1:' + PORT));

const HTML = `<!doctype html><html lang="bn"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><title>AI CLI চ্যাট</title>
<style>
:root{--bg:#fff;--fg:#1f1f1f;--mut:#777;--me:#efefef;--card:#f6f6f4;--line:#e3e3e0;--acc:#c96442;--ok:#2e7d32}
@media(prefers-color-scheme:dark){:root{--bg:#262624;--fg:#ececec;--mut:#9a9a96;--me:#3a3a37;--card:#30302e;--line:#434340;--acc:#e07a5a;--ok:#6fbf73}}
*{box-sizing:border-box}html,body{height:100%;margin:0}
body{background:var(--bg);color:var(--fg);font:16px/1.6 system-ui,"Noto Sans Bengali",sans-serif;display:flex;flex-direction:column}
header{display:flex;flex-wrap:wrap;gap:8px;align-items:center;padding:8px 10px;border-bottom:1px solid var(--line)}
select,button,textarea{font:inherit;color:inherit}
select{background:var(--card);border:1px solid var(--line);border-radius:10px;padding:6px 8px;max-width:48%}
.sp{flex:1}.pill{font-size:12px;color:var(--mut);white-space:nowrap}
#acc{order:9;flex:1 0 100%;overflow-x:auto;padding:0 2px}#acc .btn{padding:2px 8px;font-size:12px;margin-left:6px}
.row input{min-width:0}.chip{display:inline-block;margin:4px 6px 0 0}
.btn{background:var(--card);border:1px solid var(--line);border-radius:10px;padding:6px 10px;cursor:pointer}
.btn.pri{background:var(--acc);border-color:var(--acc);color:#fff}
#chat{flex:1;overflow-y:auto;padding:12px 12px 4px;scroll-behavior:smooth}
.m{max-width:100%;margin:0 0 14px;white-space:pre-wrap;word-wrap:break-word;overflow-wrap:anywhere}
.m.u{background:var(--me);border-radius:16px;padding:8px 14px;margin-left:auto;width:fit-content;max-width:88%}
.m.a{padding:0 2px}
.m pre{background:var(--card);border:1px solid var(--line);border-radius:10px;padding:8px 10px;overflow-x:auto;white-space:pre;font-size:13px}
.st{color:var(--mut);font-size:13px}.er{color:#c62828}
.card{background:var(--card);border:1px solid var(--line);border-radius:14px;padding:12px;margin:0 0 14px}
.card a{display:block;margin:8px 0;color:var(--acc);word-break:break-all;font-weight:600}
.row{display:flex;gap:8px;margin-top:8px}.row input{flex:1;background:var(--bg);border:1px solid var(--line);border-radius:10px;padding:8px;color:inherit;font:inherit}
.empty{color:var(--mut);text-align:center;margin-top:18vh;padding:0 20px}
footer{padding:8px 10px calc(8px + env(safe-area-inset-bottom,0px));border-top:1px solid var(--line)}
.box{display:flex;gap:8px;align-items:flex-end;background:var(--card);border:1px solid var(--line);border-radius:22px;padding:6px 6px 6px 14px}
textarea{flex:1;border:0;background:transparent;resize:none;outline:0;max-height:140px;padding:6px 0}
#go{width:38px;height:38px;border-radius:50%;border:0;background:var(--acc);color:#fff;font-size:18px;cursor:pointer}
#go:disabled{opacity:.4}
</style></head><body>
<header><select id="cli"></select><span class="pill" id="acc"></span><span class="sp"></span>
<button class="btn" id="login">＋ লগইন</button><button class="btn" id="clr" title="নতুন চ্যাট">🗑</button></header>
<div id="chat"><div class="empty">লোড হচ্ছে… (চ্যাট সংস্করণ ১৮)</div></div>
<footer><div class="box"><textarea id="t" rows="1" placeholder="কিছু লিখুন…"></textarea><button id="go">➤</button></div></footer>
<script>
window.onerror=(m)=>{const c=document.querySelector('#chat');if(c)c.insertAdjacentHTML('beforeend','<div class="m a er">✗ পাতায় ত্রুটি: '+String(m).replace(/</g,'&lt;')+'</div>')};
window.onunhandledrejection=e=>window.onerror(e.reason&&e.reason.message||e.reason);
const $=s=>document.querySelector(s);let S=null,busy=false,loginId=null;
const CK='clichat:';let H={};
function load(c){try{return JSON.parse(localStorage.getItem(CK+c)||'[]')}catch(e){return[]}}
function save(c){try{localStorage.setItem(CK+c,JSON.stringify(H[c].slice(-60)))}catch(e){}}
const cur=()=>$('#cli').value;
function esc(s){return s.replace(/[&<>]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;'}[c]))}
function fmt(t){const parts=t.split(/\`\`\`/);return parts.map((p,i)=>{if(i%2){return '<pre>'+esc(p.replace(/^[^\\n]*\\n/,''))+'</pre>'}
 return p.split('\\n').map(l=>/^[▸↻⚠]/.test(l)?'<span class="st">'+esc(l)+'</span>':/^✗/.test(l)?'<span class="er">'+esc(l)+'</span>':esc(l)).join('\\n')}).join('')}
function add(role,text){const d=document.createElement('div');d.className='m '+(role==='user'?'u':'a');d.innerHTML=fmt(text);$('#chat').appendChild(d);scroll();return d}
function scroll(){const c=$('#chat');c.scrollTop=c.scrollHeight}
function render(){const c=cur();H[c]=H[c]||load(c);$('#chat').innerHTML='';
 if(!H[c].length)$('#chat').innerHTML='<div class="empty">'+S.clis[c].title+'<br>এখানে লিখলেই উত্তর আসবে, ঠিক চ্যাটের মতো।<br><small>সংস্করণ ১৮</small></div>';
 H[c].forEach(m=>add(m.role,m.text));hdr()}
const okn=c=>S.clis[c].accounts.filter(x=>x.ok).length;
let pruneArm=false;
function hdr(){const k=S&&S.clis[cur()];if(!k)return;const a=k.accounts,bad=a.filter(x=>!x.ok).length,box=$('#acc');
 box.innerHTML=(a.length?a.map(x=>esc(x.name)+(!x.ok?' ⚠':x.ready?' ✓':' ⏳'+x.waitMin+'মি')).join(' · '):'অ্যাকাউন্ট নেই')+(bad?'<button class="btn" id="prune">'+(pruneArm?'নিশ্চিত? আবার চাপুন':'🧹 ফাঁকা '+bad+'টি মুছুন')+'</button>':'');
 const pb=$('#prune');if(pb)pb.onclick=async()=>{if(!pruneArm){pruneArm=true;hdr();setTimeout(()=>{pruneArm=false;hdr()},5000);return}pruneArm=false;await fetch('/api/prune',{method:'POST',credentials:'include',body:JSON.stringify({cli:cur()})}).catch(()=>{});await refresh().catch(()=>{});render()}}
async function refresh(){S=await (await fetch('/api/state',{credentials:'include'})).json();hdr()}
async function init(){await refresh();const sel=$('#cli');sel.innerHTML=Object.keys(S.clis).map(k=>'<option value="'+k+'">'+S.clis[k].title+'</option>').join('');
 const h=(location.hash||'').replace('#','').split('+');if(S.clis[h[0]])sel.value=h[0];render();window.__ok=1;
 if(h[1]==='login'||(!okn(cur())))setTimeout(startLogin,300)}
$('#cli').onchange=()=>{render();if(!okn(cur()))startLogin()};
async function ndjson(url,body,on){const r=await fetch(url,{method:'POST',credentials:'include',body:JSON.stringify(body)});const rd=r.body.getReader(),dc=new TextDecoder();let b='';
 for(;;){const x=await rd.read();if(x.done)break;b+=dc.decode(x.value,{stream:true});let i;while((i=b.indexOf('\\n'))>=0){const l=b.slice(0,i);b=b.slice(i+1);if(l)try{on(JSON.parse(l))}catch(e){}}}}
async function sendMsg(){const t=$('#t').value.trim();if(!t||busy)return;const c=cur();
 if(LG){if(!LG.id)return;$('#t').value='';grow();add('user','•••• (কোড পাঠানো হয়েছে)');scroll();fetch('/api/input',{method:'POST',credentials:'include',body:JSON.stringify({id:LG.id,text:t})}).catch(()=>{});return}
 if(!okn(c)){startLogin();return}
 busy=true;$('#go').disabled=true;$('#t').value='';grow();
 const hist=(H[c]||[]).slice();H[c]=H[c]||[];H[c].push({role:'user',text:t});if(H[c].length===1)$('#chat').innerHTML='';add('user',t);
 const d=add('a','▸ চলছে…');let acc='';const t0=Date.now();let tf=0;
 let hbx='';const shw=()=>{d.innerHTML=fmt(acc)+(tf?'':'<div class="st">⏳ CLI-র উত্তরের অপেক্ষা… '+Math.round((Date.now()-t0)/1000)+' সেকেন্ড<br><small>'+esc(hbx||'সার্ভারের সাড়া এখনো আসেনি')+'</small></div>')};
 const iv=setInterval(()=>{if(!tf)shw()},1000);
 try{await ndjson('/api/send',{cli:c,text:t,history:hist},e=>{if(e.t==='hb'){hbx=e.text;return}if(e.t==='out'){acc+=e.text;if(!tf&&/\\S/.test(e.text.replace(/^[▸↻⚠].*$/gm,'')))tf=Date.now()-t0;shw();scroll()}})}catch(e){acc+='\\n✗ সংযোগ কেটে গেছে'}
 clearInterval(iv);tf=tf||1;shw();
 d.insertAdjacentHTML('beforeend','<div class="st">⏱ প্রথম উত্তর '+(tf>1?(tf/1000).toFixed(1):'—')+' সে. · মোট '+((Date.now()-t0)/1000).toFixed(1)+' সে.</div>');
 const clean=acc.split('\\n').filter(l=>!/^[▸↻]/.test(l)).join('\\n').trim();
 H[c].push({role:'assistant',text:clean||acc.trim()});save(c);busy=false;$('#go').disabled=false;refresh()}
let LG=null,LGO=null;
function lgSet(){$('#t').placeholder=LG?'লগইনের কোড/উত্তর এখানে লিখুন…':'কিছু লিখুন…'}
const BR=()=>window.DailyCli||null;
function startLogin(){
 if(LG||(LGO&&document.body.contains(LGO))){const e=LG?LG.d:LGO;e.scrollIntoView();e.style.outline='2px solid var(--acc)';setTimeout(()=>{e.style.outline=''},1200);return}
 const c=cur(),d=document.createElement('div');d.className='m a';LGO=d;
 d.innerHTML='<b>'+esc(S.clis[c].title)+' — লগইন</b><div class="st">কোন পদ্ধতিতে লগইন করবেন?</div>'+
 '<div class="row"><button class="btn pri" id="lgg">🔵 Google দিয়ে লগইন</button></div><div id="lgs"></div>'+
 '<div class="st" style="margin-top:10px">অথবা জিমেইল ও পাসওয়ার্ড দিয়ে:</div>'+
 '<div class="row"><input id="lgem" type="email" autocomplete="off" placeholder="জিমেইল"></div>'+
 '<div class="row"><input id="lgpw" type="password" autocomplete="off" placeholder="পাসওয়ার্ড"></div>'+
 '<div class="row"><button class="btn pri" id="lgep">✉️ জিমেইল-পাসওয়ার্ড দিয়ে লগইন</button><button class="btn" id="lgx">বাদ</button></div><div class="st" id="lgnote"></div>';
 $('#chat').appendChild(d);scroll();
 const br=BR();let saved=[];try{saved=br?JSON.parse(br.emails()):[]}catch(e){}
 const box=d.querySelector('#lgs');
 if(saved.length){box.insertAdjacentHTML('beforeend','<div class="st" style="margin-top:6px">অ্যাপে সংরক্ষিত জিমেইল (চাপলে পাসওয়ার্ড নিজে বসবে):</div>');
  saved.forEach(em=>{const b=document.createElement('button');b.className='btn chip';b.textContent='👤 '+em;b.onclick=()=>run(d,c,em);box.appendChild(b)})}
 d.querySelector('#lgg').onclick=()=>run(d,c,'');
 d.querySelector('#lgx').onclick=()=>d.remove();
 d.querySelector('#lgep').onclick=()=>{const em=d.querySelector('#lgem').value.trim(),pw=d.querySelector('#lgpw').value,n=d.querySelector('#lgnote');
  if(!/^[^@\\s]+@[^@\\s]+$/.test(em)||!pw){n.textContent='✗ সঠিক জিমেইল ও পাসওয়ার্ড লিখুন';return}
  if(!br){n.textContent='✗ এটা Daily Browser অ্যাপের ভেতরে খুলতে হবে (পাসওয়ার্ড অ্যাপের নিরাপদ ভান্ডারে জমা হয়)';return}
  let ok=false;try{ok=br.save(em,pw)}catch(e){}
  d.querySelector('#lgpw').value='';if(!ok){n.textContent='✗ পাসওয়ার্ড জমা হয়নি';return}
  run(d,c,em)}}
async function run(d,c,email){
 const br=BR();if(br){try{br.arm(email||'')}catch(e){}}
 d.innerHTML='<b>'+esc(S.clis[c].title)+' — লগইন'+(email?' ('+esc(email)+')':' (Google)')+'</b>\\n<span class="st" id="lg1">শুরু হচ্ছে… (প্রথমবার ইনস্টলে কয়েক মিনিট লাগতে পারে)</span><pre id="lgo" style="white-space:pre-wrap;word-break:break-all;font-size:11px;line-height:1.4;max-height:170px;overflow:auto;margin:6px 0;color:#555"></pre><div id="lk"></div><div class="row"><button class="btn" id="lfin">লগইন হয়ে গেছে ✓</button><button class="btn" id="lcan">বাদ</button></div>';
 LG={id:null,d:d};lgSet();scroll();
 const post=o=>fetch('/api/input',{method:'POST',credentials:'include',body:JSON.stringify(Object.assign({id:LG&&LG.id},o))}).catch(()=>{});
 d.querySelector('#lfin').onclick=()=>{post({finish:true});d.querySelector('#lg1').textContent='শেষ করা হচ্ছে…'};
 d.querySelector('#lcan').onclick=()=>{post({finish:true});d.querySelector('#lg1').textContent='বাদ দেওয়া হলো'};
 let ok=false,hint=false,last='',LGL=[];
 const wd=setTimeout(()=>{if(!hint&&LG){const l=d.querySelector('#lg1');if(l)l.textContent='⏳ ২ মিনিটেও লিংক আসেনি। CLI-র আসল আউটপুট আনছি…';fetch('/api/loginlog',{credentials:'include'}).then(r=>r.text()).then(t=>{l.textContent='⏳ লিংক আসেনি। CLI-র আসল আউটপুট নিচে (স্ক্রিনশট পাঠান):';const lo=d.querySelector('#lgo');if(lo)lo.textContent=(t||'(লগ ফাঁকা — CLI কিছুই লেখেনি)').slice(-900)}).catch(er=>{l.textContent='✗ লগ আনা যায়নি: '+er.message})}},120000);
 try{await ndjson('/api/login',{cli:c},e=>{
  if(e.t==='id'){LG.id=e.id}
  else if(e.t==='out'){if(!e.text)return;last=e.text;e.text.split('\\n').forEach(x=>{if(x)LGL.push(x)});LGL=LGL.slice(-14);const lo=d.querySelector('#lgo');if(lo){lo.textContent=LGL.join('\\n');lo.scrollTop=lo.scrollHeight}if(!ok&&!hint)d.querySelector('#lg1').textContent=e.text.slice(-400)}
  else if(e.t==='url'){hint=true;const a=document.createElement('a');a.href=e.url;a.target='_blank';a.textContent='👉 Google লগইন পাতা খুলুন';d.querySelector('#lk').appendChild(a);
   d.querySelector('#lg1').textContent=(email?'লিংকে চাপুন — Google-এর পাতায় জিমেইল-পাসওয়ার্ড নিজে বসবে। ':'লিংকে চাপুন, Google-এ অ্যাকাউন্ট বেছে নিন। ')+'সাইন-ইন শেষে কোড নিজে চ্যাটে চলে আসবে; না এলে কোডটা কপি করে নিচের চ্যাট-ঘরে লিখে পাঠান।'}
  else if(e.t==='code'){const b=document.createElement('div');b.style.cssText='margin:8px 0;padding:10px;border:2px dashed #888;border-radius:10px;text-align:center';b.innerHTML='<div style="font-size:12px">এই কোডটা ওই পাতায় বসান:</div><div style="font-size:26px;font-weight:700;letter-spacing:2px">'+esc(e.code)+'</div>';const cb=document.createElement('button');cb.className='btn';cb.textContent='কপি';cb.onclick=()=>{try{navigator.clipboard.writeText(e.code);cb.textContent='কপি হয়েছে ✓'}catch(x){}};b.appendChild(cb);d.querySelector('#lk').appendChild(b);d.querySelector('#lg1').textContent='১) লিংকে চেপে সাইন-ইন করুন  ২) এই কোডটা বসান। শেষ হলে নিজে থেকেই ধরা পড়বে।'}
  else if(e.t==='ok'){ok=true;d.querySelector('#lg1').textContent='✓ লগইন ধরা পড়েছে — শেষ করা হচ্ছে…'}
 })}catch(e){d.querySelector('#lg1').textContent='✗ সংযোগ কেটে গেছে: '+e.message}
 clearTimeout(wd);if(br){try{br.disarm()}catch(e){}}
 LG=null;lgSet();await refresh().catch(()=>{});
 const n=S&&S.clis[c]?okn(c):0;
 d.querySelector('#lg1').textContent=ok||n?'✓ লগইন শেষ। চালু অ্যাকাউন্ট: '+S.clis[c].accounts.filter(x=>x.ok).map(x=>x.name).join(', ')+' — এখন লিখতে পারেন।':'লগইন সম্পূর্ণ হয়নি। আবার ＋ লগইন চাপুন।';
 d.querySelector('#lk').innerHTML='';const r=d.querySelector('.row');if(r)r.remove();scroll()}
$('#login').onclick=startLogin;
$('#clr').onclick=()=>{const c=cur();H[c]=[];save(c);render()};
$('#go').onclick=sendMsg;
function grow(){const t=$('#t');t.style.height='auto';t.style.height=Math.min(t.scrollHeight,140)+'px'}
$('#t').oninput=grow;
$('#t').onkeydown=e=>{if(e.key==='Enter'&&!e.shiftKey&&!/Android|iPhone/i.test(navigator.userAgent)){e.preventDefault();sendMsg()}};
init();
</script>
<script>
setTimeout(function(){if(!window.__ok){var c=document.getElementById('chat');
c.innerHTML='<div style="padding:16px;color:#c62828;line-height:1.7">✗ চ্যাট-পাতার স্ক্রিপ্ট চালু হয়নি।<br>অ্যাপ নতুন সংস্করণে হালনাগাদ করে Termux-এ গিয়ে CLI বাটন আবার চাপুন (পুরনো সার্ভার চলছে হতে পারে)। তবুও না হলে এই লেখার স্ক্রিনশট পাঠান।<br><small>ব্রাউজার: '+navigator.userAgent+'</small></div>'}},3000);
</script></body></html>`;
