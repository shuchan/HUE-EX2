// Nhận báo lỗi ẩn danh của HUE-EX2, đếm số xe đang dùng và lượt mở trang web. Đếm chỉ lưu tổng số mỗi ngày.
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

const FILES = { 'HUE-EX2.apk': 'App', 'HUE-EX2-cai-lan-dau-xe-1111.zip': 'Gói 1111', 'HUE-EX2-cai-lan-dau-xe-1114-1121.zip': 'Gói 1114, 1121',
  'HUE-EX2-cai-lan-dau-xe-1114.zip': 'Gói 1114', 'HUE-EX2-cai-lan-dau-xe-1121.zip': 'Gói 1121', 'HUE-EX2-cai-lan-dau-xe-1136.zip': 'Gói 1136', 'HUE-EX2-cai-lan-dau-xe-1141.zip': 'Gói 1141' };
const BOT = /bot|crawl|spider|slurp|headless|preview|externalhit|lighthouse|python|curl|wget|scan|monitor/i;

/** Các tổng cần cộng thêm 1 cho một lượt mở trang hoặc một lần bấm tải; null nếu sai định dạng. Nơi ở do Cloudflare ước lượng, không lưu IP. */
function tally(o, ua, cf) {
  if (!o || typeof o !== 'object' || typeof o.tu !== 'string') return null;
  const from = SOURCES.includes(o.tu) ? o.tu : 'khac';
  if (o.tai !== undefined) return Object.hasOwn(FILES, o.tai) ? [['tai', `${FILES[o.tai]} · ${from}`]] : null;
  const place = [cf?.city || cf?.region, cf?.country].filter(Boolean).join(', ').slice(0, 80) || 'Không rõ';
  return [['nguon', from], ['noi', place], ['may', /Mobi|Android|iPhone|iPad/i.test(ua) ? 'Điện thoại, máy tính bảng' : 'Máy tính']];
}

async function visit(req, env) {
  const ua = req.headers.get('user-agent') || '';
  if (!ua || BOT.test(ua)) return new Response('ok');
  const { success } = await env.LIMIT.limit({ key: 'web' + (req.headers.get('cf-connecting-ip') || '?') });
  if (!success) return new Response('cham lai', { status: 429 });
  const raw = await req.text();
  let rows = null;
  try { rows = raw.length < 200 ? tally(JSON.parse(raw), ua, req.cf) : null; } catch { /* trả 400 bên dưới */ }
  if (!rows) return new Response('sai dinh dang', { status: 400 });
  await env.DB.batch(rows.map(([kind, key]) => env.DB.prepare(
    'INSERT INTO web (day, kind, key, n) VALUES (?, ?, ?, 1) ON CONFLICT (day, kind, key) DO UPDATE SET n = n + 1').bind(day(), kind, key)));
  return new Response('ok');
}

/** Ngày đầu của kỳ đang đếm: hôm nay, thứ Hai tuần này, mùng 1 tháng này. */
const PERIODS = { ngay: () => day(), tuan: () => day((new Date().getUTCDay() + 6) % 7), thang: () => day().slice(0, 8) + '01', moi: () => day() };

/** Một xe báo đang dùng app. Chỉ cộng vào tổng số, không lưu gì về xe đó. */
async function used(req, env) {
  const { success } = await env.LIMIT.limit({ key: 'dem' + (req.headers.get('cf-connecting-ip') || '?') });
  if (!success) return new Response('cham lai', { status: 429 });
  const raw = await req.text();
  let o = null;
  try { o = raw.length < 200 ? JSON.parse(raw) : null; } catch { /* trả 400 bên dưới */ }
  const kinds = Array.isArray(o?.dem) ? [...new Set(o.dem)] : [];
  if (!Number.isInteger(o?.v) || o.v < 1 || o.v > 1000 || !kinds.length || !kinds.every(k => Object.hasOwn(PERIODS, k))) return new Response('sai dinh dang', { status: 400 });
  await env.DB.batch(kinds.map(k => env.DB.prepare(
    'INSERT INTO dung (day, kind, v, n) VALUES (?, ?, ?, 1) ON CONFLICT (day, kind, v) DO UPDATE SET n = n + 1').bind(PERIODS[k](), k, o.v)));
  return new Response('ok');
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
  const { results: sums } = await env.DB.prepare('SELECT kind, key, SUM(n) n, SUM(CASE WHEN day >= ? THEN n ELSE 0 END) week, SUM(CASE WHEN day = ? THEN n ELSE 0 END) today FROM web GROUP BY kind, key ORDER BY n DESC').bind(day(6), day()).all();
  const { results: days } = await env.DB.prepare("SELECT day, SUM(CASE kind WHEN 'nguon' THEN n ELSE 0 END) views, SUM(CASE kind WHEN 'tai' THEN n ELSE 0 END) taps FROM web GROUP BY day ORDER BY day DESC LIMIT 60").all();
  const total = sums.reduce((t, r) => t + (r.kind === 'nguon' ? r.n : 0), 0);
  const part = (title, kind) => `<h2>${title}</h2>${table(['', 'Hôm nay', '7 ngày', 'Tất cả'], sums.filter(r => r.kind === kind).map(r => [r.key, r.today, r.week, r.n]))}`;
  const { results: cars } = await env.DB.prepare("SELECT day, kind, v, SUM(n) n FROM dung WHERE kind != 'ngay' OR day >= ? GROUP BY day, kind, v ORDER BY day DESC, v DESC").bind(day(59)).all();
  const sum = (kind, at) => cars.filter(r => r.kind === kind && (!at || r.day === at)).reduce((t, r) => t + r.n, 0);
  const periods = kind => [...new Set(cars.filter(r => r.kind === kind).map(r => r.day))].map(d => [d, sum(kind, d)]);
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
  const html = `<!doctype html><html lang="vi"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>HUE-EX2: số xe, báo lỗi và lượt mở web</title>
<style>:root{color-scheme:light dark}body{font:16px system-ui;max-width:1000px;margin:24px auto;padding:0 16px}table{border-collapse:collapse;width:100%}td,th{text-align:left;padding:6px 10px;border-bottom:1px solid #8884;overflow-wrap:anywhere}pre{overflow:auto;background:#8882;padding:12px}</style>
<h1>Xe đang dùng HUE-EX2</h1>${table(['Hôm nay', 'Tuần này', 'Tháng này', 'Tất cả từ trước tới nay'], [[sum('ngay', PERIODS.ngay()), sum('tuan', PERIODS.tuan()), sum('thang', PERIODS.thang()), sum('moi')]])}
<p>Mỗi xe có bản 0.27.0 trở lên và có mạng được tính một lần trong mỗi kỳ. Gỡ rồi cài lại thì tính thêm một lần.</p>
<h2>Bản app trong tuần này</h2>${table(['Mã bản', 'Số xe'], cars.filter(r => r.kind === 'tuan' && r.day === PERIODS.tuan()).map(r => [r.v, r.n]))}
<h2>Theo tháng</h2>${table(['Tháng bắt đầu', 'Số xe'], periods('thang'))}
<h2>Theo tuần</h2>${table(['Tuần bắt đầu', 'Số xe'], periods('tuan').slice(0, 26))}
<h2>Số xe từng ngày</h2>${table(['Ngày', 'Số xe'], periods('ngay'))}
<h1>Lượt mở trang web: ${total}</h1><p>Ngày tính theo giờ UTC, đổi lúc 7 giờ sáng Việt Nam. Đã bỏ máy quét web. Nơi ở là ước lượng.</p>
${part('Nguồn', 'nguon')}${part('Bấm tải trên web', 'tai')}${part('Nơi ở', 'noi')}${part('Loại máy', 'may')}
<h2>Theo ngày</h2>${table(['Ngày', 'Lượt mở', 'Bấm tải'], days.map(r => [r.day, r.views, r.taps]))}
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
    if (path === '/dem' && req.method === 'POST') return used(req, env);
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
