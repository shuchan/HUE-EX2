// Nhận báo lỗi ẩn danh của HUE-EX2 và đếm lượt mở trang web. Đếm chỉ lưu tổng số mỗi ngày.
// Báo lỗi chỉ lưu các mục liệt kê trong clean(), không lưu IP, tự xóa sau 90 ngày.
const MAX_BYTES = 32 * 1024, MAX_PER_DAY = 3000, KEEP_DAYS = 90;

const day = (back = 0) => new Date(Date.now() - back * 864e5).toISOString().slice(0, 10);
const text = (x, max) => (typeof x === 'string' ? x.slice(0, max) : '');
const esc = s => String(s).replace(/[&<>"']/g, c => '&#' + c.charCodeAt(0) + ';');

/** Chỉ giữ các mục đã biết; null nếu không phải báo lỗi của app. */
function clean(o) {
  if (!o || typeof o !== 'object' || !Number.isInteger(o.v) || o.v < 1 || o.v > 1e6) return null;
  const cmds = {};
  if (o.cmds && typeof o.cmds === 'object') {
    for (const [k, n] of Object.entries(o.cmds).slice(0, 100)) {
      if (/^[A-Z_]{1,24}:(ok|khong-doi|tu-choi)$/.test(k) && Number.isInteger(n) && n > 0) cmds[k] = Math.min(n, 1e6);
    }
  }
  return {
    v: o.v, sw: text(o.sw, 120), model: text(o.model, 60), car: o.car === true, cmds,
    missing: (Array.isArray(o.missing) ? o.missing : []).filter(s => /^[A-Z0-9_]{1,24}$/.test(s)).slice(0, 150),
    crash: text(o.crash, 16000), note: text(o.note, 1000),
  };
}

async function receive(req, env) {
  const { success } = await env.LIMIT.limit({ key: req.headers.get('cf-connecting-ip') || '?' });
  if (!success) return new Response('cham lai', { status: 429 });
  if (Number(req.headers.get('content-length') || 0) > MAX_BYTES) return new Response('qua lon', { status: 413 });
  const raw = await req.arrayBuffer();
  if (raw.byteLength > MAX_BYTES) return new Response('qua lon', { status: 413 });
  let r = null;
  try { r = clean(JSON.parse(new TextDecoder().decode(raw))); } catch { /* sai định dạng, trả 400 bên dưới */ }
  if (!r) return new Response('sai dinh dang', { status: 400 });
  const { n } = await env.DB.prepare('SELECT COUNT(*) n FROM reports WHERE day = ?').bind(day()).first();
  if (n >= MAX_PER_DAY) return new Response('day', { status: 503 });
  await env.DB.prepare('INSERT INTO reports (day, v, sw, body) VALUES (?, ?, ?, ?)').bind(day(), r.v, r.sw, JSON.stringify(r)).run();
  return new Response('ok');
}

const SOURCES = ['tiktok', 'facebook', 'zalo', 'youtube', 'google', 'github'];

/** Đếm một lượt mở trang web, chỉ cộng vào tổng số của ngày theo nguồn. Trả về tổng số lượt để trang hiện ra. */
async function visit(req, env) {
  const { success } = await env.LIMIT.limit({ key: 'web' + (req.headers.get('cf-connecting-ip') || '?') });
  if (!success) return new Response('cham lai', { status: 429 });
  const raw = await req.text();
  let from = null;
  try { from = raw.length < 200 ? JSON.parse(raw).tu : null; } catch { /* trả 400 bên dưới */ }
  if (typeof from !== 'string') return new Response('sai dinh dang', { status: 400 });
  await env.DB.prepare('INSERT INTO visits (day, source, n) VALUES (?, ?, 1) ON CONFLICT (day, source) DO UPDATE SET n = n + 1')
    .bind(day(), SOURCES.includes(from) ? from : 'khac').run();
  const { n } = await env.DB.prepare('SELECT SUM(n) n FROM visits').first();
  return new Response(String(n), { headers: { 'access-control-allow-origin': 'https://shuchan.github.io', 'cache-control': 'no-store' } });
}

async function allowed(req, env) {
  const m = /^Basic (.+)$/.exec(req.headers.get('authorization') || '');
  if (!env.ADMIN_TOKEN || !m) return false;
  let given;
  try { given = atob(m[1]).replace(/^[^:]*:/, ''); } catch { return false; }
  const hash = s => crypto.subtle.digest('SHA-256', new TextEncoder().encode(s));
  const [a, b] = await Promise.all([hash(given), hash(env.ADMIN_TOKEN)]);
  return crypto.subtle.timingSafeEqual(a, b);
}

const table = (head, rows) => rows.length
  ? `<table><tr>${head.map(h => `<th>${h}</th>`).join('')}</tr>${rows.map(r => `<tr>${r.map(c => `<td>${esc(c)}</td>`).join('')}</tr>`).join('')}</table>`
  : '<p>Chưa có.</p>';
const top = o => Object.entries(o).sort((a, b) => b[1] - a[1]);

async function page(env) {
  // shortcut: chỉ gộp 1000 báo cáo mới nhất, đủ cho vài chục xe; nhiều hơn thì gộp bằng SQL.
  const { results } = await env.DB.prepare('SELECT day, body FROM reports ORDER BY id DESC LIMIT 1000').all();
  const { results: visits } = await env.DB.prepare('SELECT day, source, n FROM visits ORDER BY day DESC, n DESC LIMIT 200').all();
  const by = {}, crash = {}, cmds = {}, missing = {}, notes = [];
  for (const { day, body } of results) {
    const r = JSON.parse(body), who = `${r.v} · ${r.sw || '?'}${r.car ? '' : ' (không phải xe)'}`;
    by[who] = (by[who] || 0) + 1;
    if (r.crash) {
      const c = crash[r.crash] ||= { n: 0, who: new Set(), day };
      c.n++;
      c.who.add(who);
    }
    for (const [k, n] of Object.entries(r.cmds)) {
      const [name, how] = k.split(':');
      (cmds[`${name} · ${r.sw}`] ||= { 'ok': 0, 'khong-doi': 0, 'tu-choi': 0 })[how] += n;
    }
    if (r.car) for (const s of r.missing) missing[`${s} · ${r.sw}`] = (missing[`${s} · ${r.sw}`] || 0) + 1;
    if (r.note) notes.push([day, who, r.note]);
  }
  const bad = c => c['khong-doi'] + c['tu-choi'];
  const html = `<!doctype html><html lang="vi"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>HUE-EX2: báo lỗi và lượt mở web</title>
<style>:root{color-scheme:light dark}body{font:16px system-ui;max-width:1000px;margin:24px auto;padding:0 16px}table{border-collapse:collapse;width:100%}td,th{text-align:left;padding:6px 10px;border-bottom:1px solid #8884;overflow-wrap:anywhere}pre{overflow:auto;background:#8882;padding:12px}</style>
<h1>Lượt mở trang web</h1>${table(['Ngày (UTC)', 'Nguồn', 'Lượt'], visits.map(r => [r.day, r.source, r.n]))}
<h1>Báo lỗi HUE-EX2</h1><p>${results.length} báo cáo gần nhất, tự xóa sau ${KEEP_DAYS} ngày.</p>
<h2>Bản app và phần mềm xe</h2>${table(['Bản', 'Số báo cáo'], top(by))}
<h2>Lỗi làm app dừng</h2>${Object.entries(crash).sort((a, b) => b[1].n - a[1].n).map(([t, c]) =>
    `<details><summary>${c.n} lần, mới nhất ${esc(c.day)}: ${esc(t.split('\n')[0])}</summary><p>${esc([...c.who].join(', '))}</p><pre>${esc(t)}</pre></details>`).join('') || '<p>Chưa có.</p>'}
<h2>Lệnh gửi tới xe</h2>${table(['Lệnh', 'Được', 'Xe không đổi', 'Xe từ chối'],
    Object.entries(cmds).sort((a, b) => bad(b[1]) - bad(a[1])).map(([k, c]) => [k, c.ok, c['khong-doi'], c['tu-choi']]))}
<h2>Tín hiệu không đọc được</h2>${table(['Tín hiệu', 'Số báo cáo'], top(missing))}
<h2>Lời nhắn</h2>${table(['Ngày', 'Bản', 'Nội dung'], notes)}</html>`;
  return new Response(html, { headers: {
    'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store', 'x-robots-tag': 'noindex',
    'content-security-policy': "default-src 'none'; style-src 'unsafe-inline'",
  } });
}

export default {
  async fetch(req, env) {
    const path = new URL(req.url).pathname;
    if (path === '/v1' && req.method === 'POST') return receive(req, env);
    if (path === '/web' && req.method === 'POST') return visit(req, env);
    if (path === '/' && req.method === 'GET') {
      if (await allowed(req, env)) return page(env);
      return new Response('Can mat khau', { status: 401, headers: { 'www-authenticate': 'Basic realm="HUE-EX2"' } });
    }
    return new Response('khong co', { status: 404 });
  },
  async scheduled(event, env) {
    await env.DB.prepare('DELETE FROM reports WHERE day < ?').bind(day(KEEP_DAYS)).run();
  },
};
