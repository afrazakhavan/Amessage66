/* ============================================================
   Separe Payamak (سپر پیامک) — Admin Panel SPA v2.0.9
   Vanilla JS — no dependencies. Talks to admin/api.php.
   ============================================================ */
(function () {
'use strict';

/* ---------------- utils ---------------- */

const $ = function (s, r) { return (r || document).querySelector(s); };
const $$ = function (s, r) { return Array.prototype.slice.call((r || document).querySelectorAll(s)); };
const esc = function (v) {
  return String(v === null || v === undefined ? '' : v).replace(/[&<>"']/g, function (c) {
    return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
  });
};
const BOOT = window.PANEL_BOOT || {};
const CSRF = BOOT.csrf || '';
const API_BASE = 'admin/api.php?route=';

function ApiError(message) { const e = new Error(message); e.name = 'ApiError'; return e; }

async function api(path, opts) {
  opts = opts || {};
  const method = (opts.method || 'GET').toUpperCase();
  const headers = { 'X-CSRF-Token': CSRF };
  let body;
  if (opts.form) { body = opts.form; }
  else if (opts.body !== undefined) { headers['Content-Type'] = 'application/json'; body = JSON.stringify(opts.body); }
  const qIdx = path.indexOf('?');
  const routePath = qIdx >= 0 ? path.slice(0, qIdx) : path;
  const extraQs = qIdx >= 0 ? path.slice(qIdx + 1) : '';
  let res;
  try {
    res = await fetch(API_BASE + encodeURIComponent(routePath) + (extraQs ? '&' + extraQs : ''), { method: method, headers: headers, body: body });
  } catch (e) {
    if (!opts.silent) { toast('خطا در ارتباط با سرور.', 'error'); }
    const netErr = ApiError('خطا در ارتباط با سرور (' + (e && e.message ? e.message : 'network') + ').');
    netErr.httpStatus = 0;
    netErr.method = method;
    netErr.route = path;
    throw netErr;
  }
  const rawText = await res.text();
  let data = null;
  let snippet = '';
  try {
    data = JSON.parse(rawText);
  } catch (e) {
    snippet = String(rawText || '').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim().slice(0, 260);
    data = {
      ok: false,
      error: 'پاسخ نامعتبر از سرور (HTTP ' + res.status + ')' + (snippet ? ': ' + snippet : '.')
    };
  }
  if (!data || typeof data !== 'object') {
    data = { ok: false, error: 'پاسخ نامعتبر از سرور (HTTP ' + res.status + ').' };
  }
  if (res.status === 401) {
    const err = ApiError(data.error || 'نشست شما منقضی شده است.');
    err.unauthorized = true;
    err.httpStatus = 401;
    err.method = method;
    err.route = path;
    err.code = data.code || '';
    err.debug = data.debug || null;
    err.rawSnippet = snippet;
    if (!opts.silent) { toast(err.message, 'error'); }
    throw err;
  }
  if (!data.ok) {
    const err = ApiError(data.error || ('خطای سرور (HTTP ' + res.status + ').'));
    err.httpStatus = res.status;
    err.method = method;
    err.route = path;
    err.code = data.code || '';
    err.debug = data.debug || null;
    err.rawSnippet = snippet;
    if (!opts.silent) { toast(err.message, 'error'); }
    throw err;
  }
  return data.data;
}

/* ---------------- formatters ---------------- */

const FA_DIGITS = '۰۱۲۳۴۵۶۷۸۹';
function faDig(s) { return String(s === null || s === undefined ? '' : s).replace(/\d/g, function (d) { return FA_DIGITS[+d]; }); }
function faNum(n) { return faDig(Number(n || 0).toLocaleString('en-US')); }
function faToman(n) { return faNum(n) + ' تومان'; }
function faBytes(b) {
  b = Number(b || 0);
  if (b < 1024) { return faNum(b) + ' بایت'; }
  if (b < 1048576) { return faDig((b / 1024).toFixed(1)) + ' کیلوبایت'; }
  return faDig((b / 1048576).toFixed(1)) + ' مگابایت';
}
function parseDbDate(s) {
  if (!s) { return null; }
  const m = String(s).match(/^(\d{4})-(\d{2})-(\d{2})(?:[ T](\d{2}):(\d{2})(?::(\d{2}))?)?/);
  if (!m) { return null; }
  return new Date(Date.UTC(+m[1], +m[2] - 1, +m[3], +(m[4] || 0), +(m[5] || 0), +(m[6] || 0)));
}
function toJalaliParts(gy, gm, gd) {
  const gDim = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];
  const jDim = [31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29];
  const gy2 = gy - 1600, gm2 = gm - 1, gd2 = gd - 1;
  let gDayNo = 365 * gy2 + Math.floor((gy2 + 3) / 4) - Math.floor((gy2 + 99) / 100) + Math.floor((gy2 + 399) / 400);
  let i;
  for (i = 0; i < gm2; i++) { gDayNo += gDim[i]; }
  if (gm2 > 1 && ((gy % 4 === 0 && gy % 100 !== 0) || (gy % 400 === 0))) { gDayNo++; }
  gDayNo += gd2;
  let jDayNo = gDayNo - 79;
  const jNp = Math.floor(jDayNo / 12053);
  jDayNo = jDayNo % 12053;
  let jy = 979 + 33 * jNp + 4 * Math.floor(jDayNo / 1461);
  jDayNo = jDayNo % 1461;
  if (jDayNo >= 366) { jy += Math.floor((jDayNo - 1) / 365); jDayNo = (jDayNo - 1) % 365; }
  for (i = 0; i < 11 && jDayNo >= jDim[i]; i++) { jDayNo -= jDim[i]; }
  return [jy, i + 1, jDayNo + 1];
}
function faDate(s, withTime) {
  const d = parseDbDate(s);
  if (!d) { return '-'; }
  const t = new Date(d.getTime() + 3.5 * 3600 * 1000);
  const p = toJalaliParts(t.getUTCFullYear(), t.getUTCMonth() + 1, t.getUTCDate());
  let out = String(p[0]).padStart(4, '0') + '/' + String(p[1]).padStart(2, '0') + '/' + String(p[2]).padStart(2, '0');
  if (withTime) { out += ' ' + String(t.getUTCHours()).padStart(2, '0') + ':' + String(t.getUTCMinutes()).padStart(2, '0'); }
  return faDig(out);
}
function faRelative(s) {
  const d = parseDbDate(s);
  if (!d) { return '-'; }
  const diff = Math.floor((Date.now() - d.getTime()) / 1000);
  if (diff < 45) { return 'لحظه‌ای پیش'; }
  if (diff < 3600) { return faDig(Math.floor(diff / 60)) + ' دقیقه پیش'; }
  if (diff < 86400) { return faDig(Math.floor(diff / 3600)) + ' ساعت پیش'; }
  if (diff < 30 * 86400) { return faDig(Math.floor(diff / 86400)) + ' روز پیش'; }
  return faDate(s, false);
}
function faDaysLeft(s) {
  const d = parseDbDate(s);
  if (!d) { return ''; }
  const days = Math.ceil((d.getTime() - Date.now()) / 86400000);
  if (days <= 0) { return 'منقضی شده'; }
  if (days < 30) { return faDig(days) + ' روز مانده'; }
  return faDig(Math.floor(days / 30)) + ' ماه مانده';
}
function planLabel(code) {
  const map = { sub_1m: 'یک‌ماهه', sub_3m: 'سه‌ماهه', sub_6m: 'شش‌ماهه', sub_1y: 'یک‌ساله', admin_vip: 'اعطای مدیر' };
  if (map[code]) { return 'VIP ' + map[code]; }
  if (code) { return 'VIP ' + code; }
  return '';
}

/* ---------------- icons ---------------- */

const ICONS = {
  'dashboard': '<rect x="3" y="3" width="7" height="9" rx="1"/><rect x="14" y="3" width="7" height="5" rx="1"/><rect x="14" y="12" width="7" height="9" rx="1"/><rect x="3" y="16" width="7" height="5" rx="1"/>',
  'users': '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
  'gem': '<path d="M6 3h12l4 6-10 13L2 9z"/><path d="M11 3 8 9l4 13 4-13-3-6"/><path d="M2 9h20"/>',
  'gift': '<rect x="3" y="8" width="18" height="4" rx="1"/><path d="M12 8v13"/><path d="M19 12v7a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-7"/><path d="M7.5 8a2.5 2.5 0 0 1 0-5C11 3 12 8 12 8"/><path d="M16.5 8a2.5 2.5 0 0 0 0-5C13 3 12 8 12 8"/>',
  'receipt': '<path d="M4 2v20l2-1 2 1 2-1 2 1 2-1 2 1 2-1 2 1V2l-2 1-2-1-2 1-2-1-2 1-2-1-2 1z"/><path d="M8 7h8"/><path d="M8 11h8"/><path d="M8 15h8"/>',
  'bell': '<path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/>',
  'shield-alert': '<path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="M12 8v4"/><path d="M12 16h.01"/>',
  'database': '<ellipse cx="12" cy="5" rx="9" ry="3"/><path d="M3 5v14a9 3 0 0 0 18 0V5"/><path d="M3 12a9 3 0 0 0 18 0"/>',
  'lock': '<rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>',
  'refresh-cw': '<path d="M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8"/><path d="M21 3v5h-5"/><path d="M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16"/><path d="M8 16H3v5"/>',
  'zap': '<path d="M4 14a1 1 0 0 1-.78-1.63l9.9-10.2a.5.5 0 0 1 .86.46l-1.92 6.02A1 1 0 0 0 13 10h7a1 1 0 0 1 .78 1.63l-9.9 10.2a.5.5 0 0 1-.86-.46l1.92-6.02A1 1 0 0 0 11 14z"/>',
  'settings': '<path d="M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z"/><circle cx="12" cy="12" r="3"/>',
  'shield-check': '<path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m9 12 2 2 4-4"/>',
  'alert-triangle': '<path d="M21.73 18l-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3"/><path d="M12 9v4"/><path d="M12 17h.01"/>',
  'check-circle': '<path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"/><path d="m9 11 3 3L22 4"/>',
  'x-circle': '<circle cx="12" cy="12" r="10"/><path d="m15 9-6 6"/><path d="m9 9 6 6"/>',
  'clock': '<circle cx="12" cy="12" r="10"/><path d="M12 6v6l4 2"/>',
  'hash': '<path d="M4 9h16"/><path d="M4 15h16"/><path d="M10 3 8 21"/><path d="M16 3l-2 18"/>',
  'type': '<path d="M4 7V4h16v3"/><path d="M9 20h6"/><path d="M12 4v16"/>',
  'user-plus': '<path d="M2 21a8 8 0 0 1 13.292-6"/><circle cx="10" cy="8" r="5"/><path d="M19 8v6"/><path d="M22 11h-6"/>',
  'download': '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="m7 10 5 5 5-5"/><path d="M12 15V3"/>',
  'plus': '<path d="M5 12h14"/><path d="M12 5v14"/>',
  'save': '<path d="M19 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11l5 5v11a2 2 0 0 1-2 2z"/><path d="M17 21v-8H7v8"/><path d="M7 3v5h8"/>',
  'trash': '<path d="M3 6h18"/><path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6"/><path d="M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/><path d="M10 11v6"/><path d="M14 11v6"/>',
  'ban': '<circle cx="12" cy="12" r="10"/><path d="m4.9 4.9 14.2 14.2"/>',
  'crown': '<path d="M3 7l4 4 5-8 5 8 4-4v10H3z"/><path d="M5 21h14"/>',
  'smartphone': '<rect x="5" y="2" width="14" height="20" rx="2"/><path d="M12 18h.01"/>',
  'eye': '<path d="M2.06 12.35a1 1 0 0 1 0-.7 10.75 10.75 0 0 1 19.88 0 1 1 0 0 1 0 .7 10.75 10.75 0 0 1-19.88 0"/><circle cx="12" cy="12" r="3"/><path d="M1 1l22 22" opacity="0" />',
  'eye-off': '<path d="M9.88 9.88a3 3 0 1 0 4.24 4.24"/><path d="M10.73 5.08A10.43 10.43 0 0 1 12 5c7 0 10 7 10 7a13.16 13.16 0 0 1-1.67 2.68"/><path d="M6.61 6.61A13.526 13.526 0 0 0 2 12s3 7 10 7a9.74 9.74 0 0 0 5.39-1.61"/><path d="m2 2 20 20"/>',
  'more': '<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>',
  'search': '<circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/>',
  'x': '<path d="M18 6 6 18"/><path d="m6 6 12 12"/>',
  'chevron-left': '<path d="m15 18-6-6 6-6"/>',
  'chevron-down': '<path d="m6 9 6 6 6-6"/>',
  'log-out': '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><path d="m16 17 5-5-5-5"/><path d="M21 12H9"/>',
  'log-in': '<path d="M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4"/><path d="m10 17 5-5-5-5"/><path d="M15 12H3"/>',
  'key': '<path d="m21 2-2 2m-7.61 7.61a5.5 5.5 0 1 1-7.778 7.778 5.5 5.5 0 0 1 7.777-7.777zm0 0L15.5 7.5m0 0 3 3L22 7l-3-3m-3.5 3.5L19 4"/>',
  'monitor': '<rect x="2" y="3" width="20" height="14" rx="2"/><path d="M8 21h8"/><path d="M12 17v4"/>',
  'sun': '<circle cx="12" cy="12" r="4"/><path d="M12 2v2"/><path d="M12 20v2"/><path d="m4.93 4.93 1.41 1.41"/><path d="m17.66 17.66 1.41 1.41"/><path d="M2 12h2"/><path d="M20 12h2"/><path d="m6.34 17.66-1.41 1.41"/><path d="m19.07 4.93-1.41 1.41"/>',
  'moon': '<path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9z"/>',
  'upload': '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="m17 8-5-5-5 5"/><path d="M12 3v12"/>',
  'upload-cloud': '<path d="M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242"/><path d="M12 12v9"/><path d="m16 16-4-4-4 4"/>',
  'archive': '<rect x="2" y="3" width="20" height="5" rx="1"/><path d="M4 8v11a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8"/><path d="M10 12h4"/>',
  'history': '<path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/><path d="M12 7v5l3 3"/>',
  'rotate-ccw': '<path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/>',
  'check': '<path d="M20 6 9 17l-5-5"/>',
  'arrow-left-right': '<path d="M8 3 4 7l4 4"/><path d="M4 7h16"/><path d="m16 21 4-4-4-4"/><path d="M20 17H4"/>',
  'pencil': '<path d="M17 3a2.85 2.83 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5z"/>',
  'clipboard': '<rect width="8" height="4" x="8" y="2" rx="1" ry="1"/><path d="M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2"/><path d="M12 11h4"/><path d="M12 16h4"/><path d="M8 11h.01"/><path d="M8 16h.01"/>',
  'undo': '<path d="M9 14 4 9l5-5"/><path d="M4 9h10.5a5.5 5.5 0 0 1 5.5 5.5 5.5 5.5 0 0 1-5.5 5.5H11"/>',
  'power': '<path d="M18.36 6.64a9 9 0 1 1-12.73 0"/><path d="M12 2v10"/>',
  'bell-plus': '<path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/><path d="M15 3v4"/><path d="M13 5h4"/>',
  'message-plus': '<path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/><path d="M12 7v4"/><path d="M10 9h4"/>',
  'copy': '<rect x="8" y="8" width="14" height="14" rx="2"/><path d="M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2"/>',
  'package': '<path d="m12 2 9 5-9 5-9-5 9-5"/><path d="M3 12l9 5 9-5"/><path d="M3 17l9 5 9-5"/>',
  'hard-drive': '<path d="M22 12H2"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/><path d="M6 16h.01"/><path d="M10 16h.01"/>',
  'layers': '<path d="m12 2 9 5-9 5-9-5 9-5"/><path d="M3 12l9 5 9-5"/><path d="M3 17l9 5 9-5"/>',
  'file-text': '<path d="M14.5 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7.5L14.5 2z"/><path d="M14 2v6h6"/><path d="M16 13H8"/><path d="M16 17H8"/>',
  'calendar': '<rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4"/><path d="M8 2v4"/><path d="M3 10h18"/>',
  'shield-plus': '<path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="M12 8v4"/><path d="M10 10h4"/>',
  'shield-off': '<path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m2 2 20 20"/>',
  'inbox': '<path d="M22 12h-6l-2 3h-4l-2-3H2"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/>',
  'landmark': '<line x1="3" x2="21" y1="22" y2="22"/><line x1="6" x2="6" y1="18" y2="11"/><line x1="10" x2="10" y1="18" y2="11"/><line x1="14" x2="14" y1="18" y2="11"/><line x1="18" x2="18" y1="18" y2="11"/><polygon points="12 2 20 7 4 7"/>',
  'external-link': '<path d="M15 3h6v6"/><path d="M10 14 21 3"/><path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/>',
  'store': '<path d="m3 9 1-5h16l1 5"/><path d="M3 9v10a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V9"/><path d="M3 9a3 3 0 0 0 6 0 3 3 0 0 0 6 0 3 3 0 0 0 6 0"/>',
  'star': '<path d="M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01z"/>',
  'repeat': '<path d="m17 2 4 4-4 4"/><path d="M3 11v-1a4 4 0 0 1 4-4h14"/><path d="m7 22-4-4 4-4"/><path d="M21 13v1a4 4 0 0 1-4 4H3"/>',
  'shopping-bag': '<path d="M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4z"/><path d="M3 6h18"/><path d="M16 10a4 4 0 0 1-8 0"/>',
  'loader': '<path d="M21 12a9 9 0 1 1-6.219-8.56"/>',
  'user': '<path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/>',
  'sliders': '<path d="M21 4h-7"/><path d="M10 4H3"/><path d="M21 12h-9"/><path d="M8 12H3"/><path d="M21 20h-5"/><path d="M12 20H3"/><path d="M14 2v4"/><path d="M8 10v4"/><path d="M16 18v4"/>',
  'key-round': '<path d="M2.586 17.414A2 2 0 0 0 2 18.828V21a1 1 0 0 0 1 1h3a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1h1a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1h.172a2 2 0 0 0 1.414-.586l.814-.814a6.5 6.5 0 1 0-4-4z"/><circle cx="16.5" cy="7.5" r=".5" fill="currentColor"/>',
  'rocket': '<path d="M4.5 16.5c-1.5 1.26-2 5-2 5s3.74-.5 5-2c.71-.84.7-2.13-.09-2.91a2.18 2.18 0 0 0-2.91-.09z"/><path d="m12 15-3-3a22 22 0 0 1 2-3.95A12.88 12.88 0 0 1 22 2c0 2.72-.78 7.5-6 11a22.35 22.35 0 0 1-4 2z"/><path d="M9 12H4s.55-3.03 2-4c1.62-1.08 5 0 5 0"/><path d="M12 15v5s3.03-.55 4-2c1.08-1.62 0-5 0-5"/>',
  'folder-down': '<path d="M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z"/><path d="M12 10v6"/><path d="m9 13 3 3 3-3"/>',
  'book-open': '<path d="M12 7v14"/><path d="M3 18a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h5a4 4 0 0 1 4 4 4 4 0 0 1 4-4h5a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1h-5a4 4 0 0 0-4 4 4 4 0 0 0-4-4z"/>',
  'server': '<rect width="20" height="8" x="2" y="2" rx="2" ry="2"/><rect width="20" height="8" x="2" y="14" rx="2" ry="2"/><line x1="6" x2="6.01" y1="6" y2="6"/><line x1="6" x2="6.01" y1="18" y2="18"/>',
};

function ic(name, size, cls) {
  const p = ICONS[name] || ICONS['more'];
  const s = size || 16;
  return '<svg class="' + (cls || '') + '" viewBox="0 0 24 24" width="' + s + '" height="' + s + '" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">' + p + '</svg>';
}

/* ---------------- badges ---------------- */

const MARKETS = { bazaar: 'کافه‌بازار', myket: 'مایکت', direct: 'مستقیم', all: 'همه' };
const SCOPES = { all: 'همه کاربران', vip: 'کاربران VIP', trial: 'دوره هدیه', free: 'رایگان', guest: 'مهمان', user: 'کاربر مشخص' };
function scopeLabel(item) {
  const base = SCOPES[item.targetScope] || item.targetScope || '';
  if (item.targetScope === 'user') {
    const cnt = item.targetUserCount || (item.targetUserIds ? item.targetUserIds.length : 0);
    if (cnt) { return base + ' (' + faDig(cnt) + ' نفر)'; }
  }
  return base;
}
const NOTIF_TYPES = { info: 'اطلاع‌رسانی', offer: 'پیشنهاد ویژه', alert: 'هشدار امنیتی', update: 'به‌روزرسانی', vip_gift: 'هدیه VIP' };
const NOTIF_TONE = { info: 'b-sky', offer: 'b-violet', alert: 'b-rose', update: 'b-emerald', vip_gift: 'b-amber' };
const DIALOG_TYPES = { info: 'اطلاعیه', warning: 'هشدار', update: 'به‌روزرسانی' };
const DIALOG_TONE = { info: 'b-sky', warning: 'b-amber', update: 'b-emerald' };
const VERIF = {
  verified_active: ['تاییدشده — موفق (فعال)', 'b-emerald'],
  verified_expired: ['تاییدشده — منقضی', 'b-secondary'],
  invalid_receipt: ['ناموفق — رسید نامعتبر', 'b-destructive'],
  replay_blocked: ['ناموفق — مسدود', 'b-destructive'],
  bazaar_api_error: ['استعلام ناموفق (خطای موقت)', 'b-amber'],
  pending_verification: ['در انتظار تایید — رسید از اپ', 'b-sky'],
  refunded_revoked: ['ناموفق — بازگشت وجه', 'b-destructive'],
  sku_mismatch: ['ناموفق — عدم تطابق SKU', 'b-amber'],
  bazaar_successful: ['موفق — تایید کافه‌بازار', 'b-emerald'],
  bazaar_failed: ['ناموفق — پرداخت شکست خورده', 'b-destructive'],
  bazaar_canceled: ['لغوشده — انصراف کاربر', 'b-amber'],
  bazaar_refunded: ['بازگشت وجه — کافه‌بازار', 'b-destructive'],
  bazaar_pending: ['در انتظار — کافه‌بازار', 'b-sky'],
  bazaar_other: ['وضعیت دیگر — کافه‌بازار', 'b-violet'],
  app_reported_failed: ['ناموفق — گزارش اپ (بدون رسید)', 'b-destructive'],
  app_reported_canceled: ['لغوشده — گزارش اپ (بدون رسید)', 'b-amber'],
};
// وضعیت خام پرداخت از «گزارش‌های مالی» کافه‌بازار (چنان‌که خود بازار گزارش کرده)
const PAY_STATUS = {
  successful: ['موفق', 'b-emerald'],
  failed: ['ناموفق', 'b-destructive'],
  canceled: ['لغوشده', 'b-amber'],
  refunded: ['بازگشت وجه', 'b-destructive'],
  pending: ['در انتظار', 'b-sky'],
  other: ['نامشخص', 'b-secondary'],
};
function payStatusKey(raw) {
  if (!raw) { return ''; }
  const s = String(raw).toLowerCase().replace(/[-_\s]/g, '');
  if (['successful', 'success', 'succeeded', 'paid', 'ok'].indexOf(s) >= 0) { return 'successful'; }
  if (['failed', 'unsuccessful', 'failure', 'error'].indexOf(s) >= 0) { return 'failed'; }
  if (['canceled', 'cancelled', 'cancel'].indexOf(s) >= 0) { return 'canceled'; }
  if (['refunded', 'refund', 'chargeback', 'reversed'].indexOf(s) >= 0) { return 'refunded'; }
  if (['pending', 'waiting', 'inprogress', 'progress'].indexOf(s) >= 0) { return 'pending'; }
  return 'other';
}
function payStatusBadge(raw) {
  if (!raw) { return '<span class="cell-sub">—</span>'; }
  const k = payStatusKey(raw);
  const v = PAY_STATUS[k] || PAY_STATUS.other;
  return badge(v[0], v[1]) + (k === 'other' ? '<div class="cell-sub mono" style="font-size:10px">' + esc(String(raw)) + '</div>' : '');
}
const RULE_TYPES = { BLACKLIST: ['لیست سیاه', 'b-rose'], PREFIX_BLOCK: ['مسدودسازی پیش‌شماره', 'b-violet'], KEYWORD_BLOCK: ['مسدودسازی کلیدواژه', 'b-amber'] };
const SOURCES = { admin: 'ادمین', crowd: 'مردمی', manual_import: 'درون‌ریزی' };
// روش‌های ورود فعلی: فقط شماره موبایل (و مهمان). مقادیر قدیمی (bazaar/google/hybrid) به «شماره موبایل» نمایش داده می‌شوند.
const AUTH_PROVIDERS = { phone: 'شماره موبایل', otp: 'کد یکبارمصرف', guest: 'مهمان' };
function authProviderLabel(p) { return AUTH_PROVIDERS[p] || (p === 'guest' ? 'مهمان' : 'شماره موبایل'); }
const SUB_SOURCES = { bazaar: 'کافه‌بازار', myket: 'مایکت', trial: 'هدیه', admin_grant: 'اعطای مدیر', promo: 'کد تخفیف' };

function badge(text, tone) { return '<span class="badge ' + (tone || 'b-secondary') + '">' + esc(text) + '</span>'; }
function marketBadge(m) { return badge(MARKETS[m] || esc(m), m === 'bazaar' ? 'b-emerald' : m === 'myket' ? 'b-amber' : m === 'direct' ? 'b-violet' : 'b-outline'); }
function statusBadge(s) { return s === 'banned' ? badge('مسدود', 'b-destructive') : badge('فعال', 'b-primary'); }
function kindBadge(k) { return k === 'suspicious_fraud' ? badge('مشکوک/کلاهبرداری', 'b-rose') : badge('تبلیغات/اسپم', 'b-amber'); }

var SENDER_CATEGORIES = {
  CONTACTS: 'مخاطب‌ها',
  NON_CONTACTS: 'غیرمخاطب',
  BANK_IMPORTANT: 'بانکی و تراکنش',
  OTP_SECURITY: 'کد تایید و امنیتی',
  BILLS: 'قبوض و صورتحساب',
  SERVICE_BILL: 'خدماتی و دولتی',
  SUSPICIOUS: 'مشکوک و هشدار',
  AD_SPAM: 'تبلیغات و اسپم',
  PERSONAL: 'شخصی و عادی',
};
function catBadge(k) {
  var tone = k === 'CONTACTS' ? 'b-primary'
    : k === 'NON_CONTACTS' ? 'b-outline'
    : k === 'BANK_IMPORTANT' ? 'b-emerald'
    : k === 'BILLS' ? 'b-sky'
    : k === 'SERVICE_BILL' ? 'b-violet'
    : k === 'OTP_SECURITY' ? 'b-amber'
    : k === 'SUSPICIOUS' ? 'b-rose'
    : k === 'AD_SPAM' ? 'b-destructive'
    : 'b-secondary';
  return badge(SENDER_CATEGORIES[k] || k, tone);
}
var SUB_SOURCE_LABELS = {
  bazaar: 'خرید (بازار)', myket: 'خرید (مایکت)', trial: 'هدیه ورود', admin_grant: 'هدیه مدیر', promo: 'کد هدیه'
};
function subDaysLeftLine(s) {
  // «۳۰ روز اشتراک + ۱۰ روز هدیه» — تفکیک اعتبار کاربر (v2.0.23)
  if (!s || !s.expiresAt) { return ''; }
  const gift = parseInt(s.giftDays, 10) || 0;
  const paid = parseInt(s.paidDays, 10) || 0;
  if (gift > 0 && paid > 0) {
    return faDig(paid) + ' روز اشتراک + ' + faDig(gift) + ' روز هدیه';
  }
  if (gift > 0 && paid <= 0) {
    return faDig(gift) + ' روز هدیه';
  }
  return faDaysLeft(s.expiresAt);
}
function subBadge(u) {
  const s = u.subscription || {};
  if (s.kind === 'vip') {
    const label = SUB_SOURCE_LABELS[s.source] || 'VIP';
    return badge(label, 'b-emerald') + (s.viaDevice ? ' ' + badge('دستگاه', 'b-sky') : '');
  }
  if (s.kind === 'trial') { return badge(s.source === 'guest_trial' ? 'هدیه مهمان' : 'هدیه ورود', 'b-amber') + (s.viaDevice ? ' ' + badge('دستگاه', 'b-sky') : ''); }
  return badge('رایگان', 'b-secondary');
}
function verifBadge(s) { const v = VERIF[s] || [esc(s), 'b-secondary']; return badge(v[0], v[1]); }
function ruleTypeBadge(t) { const v = RULE_TYPES[t] || [esc(t), 'b-secondary']; return badge(v[0], v[1]); }
function updateStatusBadge(s) {
  const map = { success: ['موفق', 'b-primary'], failed: ['ناموفق', 'b-destructive'], rolled_back: ['بازگشت‌خورده', 'b-secondary'], manual_backup: ['بکاپ دستی', 'b-secondary'] };
  const v = map[s] || [esc(s), 'b-secondary']; return badge(v[0], v[1]);
}
function initials(name) { return String(name || '؟').trim().charAt(0) || '؟'; }
function avatar(name, tone) { return '<span class="avatar av-' + (tone || 'muted') + '">' + esc(initials(name)) + '</span>'; }

/* ---------------- toast ---------------- */

function toast(msg, type, durationMs) {
  let wrap = $('.toast-wrap');
  if (!wrap) {
    wrap = document.createElement('div');
    wrap.className = 'toast-wrap';
    document.body.appendChild(wrap);
  }
  const t = document.createElement('div');
  t.className = 'toast ' + (type || 'success');
  t.innerHTML = '<span class="t-ico">' + ic(type === 'error' ? 'x-circle' : type === 'info' ? 'alert-triangle' : 'check-circle', 17) + '</span><span>' + esc(msg) + '</span>';
  wrap.appendChild(t);
  const visibleMs = Math.max(3400, (parseInt(durationMs, 10) || 0));
  setTimeout(function () { t.style.opacity = '0'; t.style.transition = 'opacity .3s'; }, visibleMs);
  setTimeout(function () { if (t.parentNode) { t.parentNode.removeChild(t); } }, visibleMs + 400);
}

/* ---------------- modal / confirm / menu ---------------- */

function openModal(opts) {
  const overlay = document.createElement('div');
  overlay.className = 'modal-overlay';
  overlay.innerHTML =
    '<div class="modal' + (opts.wide ? ' wide' : '') + '" role="dialog" aria-modal="true">' +
      '<div class="modal-head">' +
        (opts.icon ? '<span class="card-ico ' + (opts.iconTone || 't-emerald') + '">' + ic(opts.icon, 19) + '</span>' : '') +
        '<h3 class="modal-title">' + esc(opts.title) + '</h3>' +
        '<button type="button" class="icon-btn modal-close" aria-label="بستن">' + ic('x', 16) + '</button>' +
      '</div>' +
      '<div class="modal-body">' + (opts.body || '') + '</div>' +
      (opts.footer ? '<div class="modal-foot">' + opts.footer + '</div>' : '') +
    '</div>';
  document.body.appendChild(overlay);
  function close() { if (overlay.parentNode) { overlay.parentNode.removeChild(overlay); } document.removeEventListener('keydown', onKey); }
  function onKey(e) { if (e.key === 'Escape') { close(); } }
  overlay.addEventListener('click', function (e) { if (e.target === overlay) { close(); } });
  $('.modal-close', overlay).addEventListener('click', close);
  document.addEventListener('keydown', onKey);
  const firstInput = $('input, select, textarea', overlay);
  if (firstInput) { setTimeout(function () { firstInput.focus(); }, 50); }
  return { root: overlay, close: close };
}

function confirmDialog(opts) {
  return new Promise(function (resolve) {
    const m = openModal({
      title: opts.title || 'تایید عملیات',
      icon: opts.icon || 'alert-triangle',
      iconTone: opts.danger ? 't-rose' : 't-amber',
      body: '<p style="margin:0;font-size:13.5px;line-height:2">' + (opts.html || esc(opts.message || '')) + '</p>',
      footer:
        '<button type="button" class="btn outline" data-act="no">انصراف</button>' +
        '<button type="button" class="btn ' + (opts.danger ? 'danger' : 'primary') + '" data-act="yes">' + esc(opts.confirmLabel || 'تایید و انجام') + '</button>',
    });
    $('[data-act="no"]', m.root).addEventListener('click', function () { m.close(); resolve(false); });
    $('[data-act="yes"]', m.root).addEventListener('click', function () { m.close(); resolve(true); });
  });
}

let activeMenuScrollHandler = null;
function closeAllMenus() {
  if (activeMenuScrollHandler) {
    window.removeEventListener('scroll', activeMenuScrollHandler, true);
    activeMenuScrollHandler = null;
  }
  $$('.row-dd-menu, .user-dd').forEach(function (m) { m.parentNode.removeChild(m); });
}
document.addEventListener('click', function (e) {
  if (!e.target.closest || !e.target.closest('.row-dd, .user-chip, .row-dd-menu, .user-dd')) { closeAllMenus(); }
});

function openRowMenu(anchorBtn, items) {
  closeAllMenus();
  // منو با position:fixed به body متصل می‌شود تا overflow جدول آن را ببُرد
  const rect = anchorBtn.getBoundingClientRect();
  const menu = document.createElement('div');
  menu.className = 'row-dd-menu';
  menu.setAttribute('role', 'menu');
  let html = '';
  items.forEach(function (it) {
    if (it === '-') { html += '<div class="dd-sep"></div>'; return; }
    html += '<button type="button" class="dd-item' + (it.danger ? ' danger' : '') + '" data-mi="' + esc(it.id) + '">' + ic(it.icon, 15) + '<span>' + esc(it.label) + '</span></button>';
  });
  menu.innerHTML = html;
  menu.style.visibility = 'hidden';
  document.body.appendChild(menu);
  const mw = menu.offsetWidth;
  const mh = menu.offsetHeight;
  let top = rect.bottom + 6;
  if (top + mh > window.innerHeight - 8) { top = Math.max(8, rect.top - mh - 6); }
  let left = rect.left;
  if (left + mw > window.innerWidth - 8) { left = window.innerWidth - mw - 8; }
  if (left < 8) { left = 8; }
  menu.style.top = Math.round(top) + 'px';
  menu.style.left = Math.round(left) + 'px';
  menu.style.visibility = '';
  $$('.dd-item', menu).forEach(function (btn) {
    btn.addEventListener('click', function () {
      const it = items.filter(function (x) { return x !== '-' && x.id === btn.getAttribute('data-mi'); })[0];
      closeAllMenus();
      if (it && it.onClick) { it.onClick(); }
    });
  });
  // روی موبایل بلافاصله پس از لمس، مرورگر ممکن است رویداد scroll ارسال کند؛
  // منو تا ۵۰۰ میلی‌ثانیه در برابر اسکرول مقاوم است تا خودبه‌خود بسته نشود (رفع مشکل «نمایش داده نمی‌شود»)
  const openedAt = (window.performance && typeof window.performance.now === 'function') ? window.performance.now() : Date.now();
  const onMenuScroll = function () {
    const now = (window.performance && typeof window.performance.now === 'function') ? window.performance.now() : Date.now();
    if (now - openedAt < 500) { return; }
    closeAllMenus();
  };
  activeMenuScrollHandler = onMenuScroll;
  window.addEventListener('scroll', onMenuScroll, { capture: true, passive: true });
  window.addEventListener('resize', closeAllMenus, { once: true });
}

function copyTextToClipboard(text, label, onResult) {
  const value = String(text === null || text === undefined ? '' : text);
  const doneMsg = !label
    ? 'کد یکتا کپی شد.'
    : (String(label).indexOf('کپی شد') >= 0 ? label : (label + ' کپی شد.'));
  const notifyOk = function (via) {
    toast(doneMsg);
    if (typeof onResult === 'function') { onResult(true, via || 'clipboard'); }
  };
  const notifyFail = function (reason) {
    toast('مرورگر اجازه کپی خودکار را نداد؛ متن را دستی انتخاب و کپی کنید.', 'error');
    if (typeof onResult === 'function') { onResult(false, reason || 'copy_failed'); }
  };
  const legacy = function (prevReason) {
    const ta = document.createElement('textarea');
    ta.value = value;
    ta.setAttribute('readonly', '');
    ta.style.position = 'fixed';
    ta.style.top = '0';
    ta.style.left = '-9999px';
    ta.style.opacity = '0';
    document.body.appendChild(ta);
    let copied = false;
    let execErr = '';
    try {
      ta.focus({ preventScroll: true });
      ta.select();
      ta.setSelectionRange(0, value.length);
      copied = !!document.execCommand('copy');
    } catch (e) {
      execErr = e && e.message ? e.message : String(e || '');
    }
    document.body.removeChild(ta);
    if (copied) {
      notifyOk('execCommand');
    } else {
      notifyFail((prevReason ? prevReason + ' | ' : '') + (execErr || 'execCommand returned false'));
    }
  };
  if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
    navigator.clipboard.writeText(value).then(
      function () { notifyOk('clipboard-api'); },
      function (err) { legacy(err && err.message ? err.message : String(err || 'clipboard-api rejected')); }
    );
  } else {
    legacy('navigator.clipboard unavailable (isSecureContext=' + String(window.isSecureContext) + ')');
  }
}

function bindCopyCodeButtons(scope) {
  $$('.copy-code', scope).forEach(function (b) {
    b.addEventListener('click', function (e) {
      e.stopPropagation();
      const code = b.getAttribute('data-code') || '';
      if (code) { copyTextToClipboard(code); }
    });
  });
}

/* ---------------- user picker (انتخاب کاربران هدف همراه با مشخصات) ---------------- */

function createUserPicker(container, opts) {
  opts = opts || {};
  const pstate = { q: '', page: 1, data: null, sel: new Set(), users: {}, timer: null };

  (opts.preselected || []).forEach(function (u) {
    if (u && u.id) {
      pstate.sel.add(u.id);
      pstate.users[u.id] = u;
    }
  });

  function selectedUsers() {
    return Array.from(pstate.sel).map(function (id) { return pstate.users[id]; }).filter(Boolean);
  }
  function selectedIds() { return Array.from(pstate.sel); }

  function renderChips() {
    const box = $('.picker-chips', container);
    if (!box) { return; }
    const users = selectedUsers();
    box.innerHTML = users.length
      ? '<div class="picker-selected">' + users.map(function (u) {
          return '<span class="picker-chip">' + esc(u.fullName || u.phone || ('#' + u.id)) +
            '<button type="button" data-rm="' + u.id + '" title="حذف از انتخاب" aria-label="حذف از انتخاب">' + ic('x', 12) + '</button></span>';
        }).join('') + '</div>'
      : '';
    $$('[data-rm]', box).forEach(function (b) {
      b.addEventListener('click', function () {
        pstate.sel.delete(parseInt(b.getAttribute('data-rm'), 10));
        renderChips(); renderRows();
        if (opts.onChange) { opts.onChange(selectedIds(), selectedUsers()); }
      });
    });
  }

  function renderRows() {
    const list = $('.picker-list', container);
    if (!list) { return; }
    $$('.picker-row input[type="checkbox"]', list).forEach(function (cb) {
      const id = parseInt(cb.getAttribute('data-id'), 10);
      cb.checked = pstate.sel.has(id);
    });
    const countEl = $('.picker-count', container);
    if (countEl) { countEl.textContent = pstate.sel.size ? faDig(pstate.sel.size) + ' کاربر انتخاب شده' : 'هیچ کاربری انتخاب نشده'; }
  }

  function renderList() {
    const list = $('.picker-list', container);
    const foot = $('.picker-foot', container);
    if (!list) { return; }
    if (!pstate.data || !pstate.data.users.length) {
      list.innerHTML = '<div class="picker-empty">' + (pstate.q ? 'کاربری با این جستجو یافت نشد.' : 'کاربری یافت نشد.') + '</div>';
      if (foot) { foot.innerHTML = ''; }
      return;
    }
    pstate.data.users.forEach(function (u) { pstate.users[u.id] = u; });
    list.innerHTML = pstate.data.users.map(function (u) {
      return '<label class="picker-row" for="pkrow_' + u.id + '">' +
        '<input type="checkbox" class="checkbox" id="pkrow_' + u.id + '" data-id="' + u.id + '"' + (pstate.sel.has(u.id) ? ' checked' : '') + '>' +
        avatar(u.fullName, u.status === 'banned' ? 'rose' : u.subscription && u.subscription.kind === 'vip' ? 'emerald' : u.subscription.kind === 'trial' ? 'amber' : 'violet') +
        '<div class="grow"><div class="name">' + esc(u.fullName || 'بی‌نام') + '</div>' +
        '<div class="sub mono">' + (u.phone ? esc(u.phone) : 'مهمان') + (u.guestCode ? ' · ' + esc(u.guestCode) : '') + '</div></div>' +
        '<div class="col-end">' + subBadge(u) + marketBadge(u.appMarket) + '</div>' +
        '</label>';
    }).join('');
    $$('.picker-row input[type="checkbox"]', list).forEach(function (cb) {
      cb.addEventListener('change', function () {
        const id = parseInt(cb.getAttribute('data-id'), 10);
        if (cb.checked) { pstate.sel.add(id); } else { pstate.sel.delete(id); }
        renderChips(); renderRows();
        if (opts.onChange) { opts.onChange(selectedIds(), selectedUsers()); }
      });
    });
    if (foot) {
      foot.innerHTML =
        '<button type="button" class="btn ghost sm" data-act="selpage">انتخاب همه این صفحه</button>' +
        '<div class="picker-pg">' +
        '<button type="button" data-act="prev"' + (pstate.page <= 1 ? ' disabled' : '') + ' title="صفحه قبل">' + ic('chevron-left', 13) + '</button>' +
        '<span style="font-size:11.5px;color:var(--muted-fg)">صفحه ' + faDig(pstate.page) + ' از ' + faDig(pstate.data.totalPages || 1) + ' · ' + faNum(pstate.data.total) + ' کاربر</span>' +
        '<button type="button" data-act="next"' + (pstate.page >= (pstate.data.totalPages || 1) ? ' disabled' : '') + ' title="صفحه بعد"><span style="display:inline-flex;transform:scaleX(-1)">' + ic('chevron-left', 13) + '</span></button>' +
        '</div>';
      $('[data-act="selpage"]', foot).addEventListener('click', function () {
        pstate.data.users.forEach(function (u) { pstate.sel.add(u.id); pstate.users[u.id] = u; });
        renderChips(); renderList();
        if (opts.onChange) { opts.onChange(selectedIds(), selectedUsers()); }
      });
      $('[data-act="prev"]', foot).addEventListener('click', function () { if (pstate.page > 1) { pstate.page--; load(); } });
      $('[data-act="next"]', foot).addEventListener('click', function () { if (pstate.page < (pstate.data.totalPages || 1)) { pstate.page++; load(); } });
    }
    renderRows();
  }

  async function load() {
    try {
      pstate.data = await api('users?tab=all&page=' + pstate.page + '&q=' + encodeURIComponent(pstate.q), { silent: true });
      renderList();
    } catch (e) {
      const list = $('.picker-list', container);
      if (list) { list.innerHTML = '<div class="picker-empty">خطا در دریافت فهرست کاربران.</div>'; }
    }
  }

  container.innerHTML =
    '<div class="picker-box">' +
    '<div class="picker-head">' +
    '<div class="search-box"><span class="search-ico">' + ic('search', 14) + '</span><input class="input" placeholder="جستجوی نام، شماره، ایمیل یا کد یکتا..." data-role="picker-q"></div>' +
    '<div class="picker-meta"><span class="picker-count"></span></div>' +
    '</div>' +
    '<div class="picker-list"><div class="picker-empty">در حال بارگذاری فهرست کاربران...</div></div>' +
    '<div class="picker-foot"></div>' +
    '<div class="picker-chips"></div>' +
    '</div>';

  $('input[data-role="picker-q"]', container).addEventListener('input', function () {
    const self = this;
    clearTimeout(pstate.timer);
    pstate.timer = setTimeout(function () { pstate.q = String(self.value || '').trim(); pstate.page = 1; load(); }, 350);
  });

  renderChips();
  load();

  return {
    getSelectedIds: selectedIds,
    getSelectedUsers: selectedUsers,
    reload: load,
  };
}

/* ساخت کد تصادفی امن در خود مرورگر (حالت خودکار) */
function generatePromoCodeClient() {
  const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let out = 'SP';
  for (let i = 0; i < 8; i++) { out += alphabet[Math.floor(Math.random() * alphabet.length)]; }
  return out;
}

function userDropdown(anchor) {
  closeAllMenus();
  const dd = document.createElement('div');
  dd.className = 'user-dd';
  dd.innerHTML =
    '<div style="padding:8px 10px;font-size:12px;color:var(--muted-fg)">' + esc(state.admin ? state.admin.username : '') + ' — ' + (state.admin && state.admin.role === 'super_admin' ? 'مدیر کل سیستم' : 'ناظر') + '</div>' +
    '<div class="dd-sep" style="height:1px;background:var(--border);margin:4px 6px"></div>' +
    '<button type="button" class="dd-item danger" data-act="logout">' + ic('log-out', 15) + '<span>خروج از حساب</span></button>';
  anchor.appendChild(dd);
  $('[data-act="logout"]', dd).addEventListener('click', async function () {
    closeAllMenus();
    try { await api('session', { method: 'DELETE', silent: true }); } catch (e) { /* ignore */ }
    window.location.reload();
  });
}

/* ---------------- shared UI helpers ---------------- */

function pageHead(title, desc, actionsHtml) {
  return '<div class="page-head"><div><h1 class="page-title">' + esc(title) + '</h1>' +
    (desc ? '<p class="page-desc">' + esc(desc) + '</p>' : '') + '</div>' +
    (actionsHtml ? '<div class="page-actions">' + actionsHtml + '</div>' : '') + '</div>';
}

function paginationHtml(page, totalPages, total, itemName) {
  let btns = '';
  const from = Math.max(1, Math.min(page - 2, totalPages - 4));
  const to = Math.min(totalPages, from + 4);
  btns += '<button type="button" class="page-btn" data-pg="' + (page - 1) + '"' + (page <= 1 ? ' disabled' : '') + '>' + ic('chevron-right', 14) + '</button>';
  for (let p = from; p <= to; p++) {
    btns += '<button type="button" class="page-btn' + (p === page ? ' active' : '') + '" data-pg="' + p + '">' + faDig(p) + '</button>';
  }
  btns += '<button type="button" class="page-btn" data-pg="' + (page + 1) + '"' + (page >= totalPages ? ' disabled' : '') + '>' + ic('chevron-left', 14) + '</button>';
  return '<div class="pagination"><span>صفحه ' + faDig(page) + ' از ' + faDig(totalPages) + ' — مجموع ' + faDig(total) + ' ' + esc(itemName) + '</span><div class="page-btns">' + btns + '</div></div>';
}
function bindPagination(root, onPage) {
  $$('.page-btn[data-pg]', root).forEach(function (b) {
    b.addEventListener('click', function () {
      const p = parseInt(b.getAttribute('data-pg'), 10);
      if (p >= 1 && !b.disabled) { onPage(p); }
    });
  });
}

function emptyHtml(icon, title, desc, actionHtml) {
  return '<div class="empty"><div class="empty-ico">' + ic(icon, 22) + '</div>' +
    '<p class="empty-title">' + esc(title) + '</p>' +
    (desc ? '<p class="empty-desc">' + esc(desc) + '</p>' : '') +
    (actionHtml || '') + '</div>';
}

function tableSkeleton(rows, cols) {
  let trs = '';
  for (let i = 0; i < rows; i++) {
    let tds = '';
    for (let j = 0; j < cols; j++) { tds += '<td><div class="skeleton" style="height:14px;width:' + (50 + ((i * 13 + j * 29) % 40)) + '%"></div></td>'; }
    trs += '<tr>' + tds + '</tr>';
  }
  return '<div class="table-wrap"><table class="table"><thead><tr>' +
    new Array(cols).fill('<th><div class="skeleton" style="height:12px;width:60%"></div></th>').join('') +
    '</tr></thead><tbody>' + trs + '</tbody></table></div>';
}

function pwInput(name, placeholder, required) {
  return '<div class="field"><span class="label">' + esc(placeholder) + (required ? ' *' : '') + '</span>' +
    '<div class="pw-box"><input class="input" type="password" name="' + name + '" dir="ltr"' + (required ? ' required' : '') + '>' +
    '<button type="button" class="pw-toggle" data-pw-toggle>' + ic('eye', 16) + '</button></div></div>';
}
function bindPwToggles(root) {
  $$('[data-pw-toggle]', root).forEach(function (b) {
    b.addEventListener('click', function () {
      const input = $('input', b.closest('.pw-box'));
      if (!input) { return; }
      input.type = input.type === 'password' ? 'text' : 'password';
      b.innerHTML = ic(input.type === 'password' ? 'eye' : 'eye-off', 16);
    });
  });
}

function field(label, inner, hint) {
  return '<div class="field"><span class="label">' + esc(label) + '</span>' + inner +
    (hint ? '<span class="hint">' + esc(hint) + '</span>' : '') + '</div>';
}
function inputField(label, name, opts) {
  opts = opts || {};
  return field(label, '<input class="input" name="' + name + '" dir="' + (opts.ltr ? 'ltr' : 'rtl') + '" type="' + (opts.type || 'text') + '" value="' + esc(opts.value || '') + '"' +
    (opts.placeholder ? ' placeholder="' + esc(opts.placeholder) + '"' : '') + (opts.required ? ' required' : '') + (opts.min !== undefined ? ' min="' + opts.min + '"' : '') + (opts.max !== undefined ? ' max="' + opts.max + '"' : '') + '>', opts.hint);
}
function selectField2(label, name, options, selected) {
  let inner = '<select class="select" name="' + name + '">';
  options.forEach(function (o) {
    inner += '<option value="' + esc(o[0]) + '"' + (o[0] === selected ? ' selected' : '') + '>' + esc(o[1]) + '</option>';
  });
  inner += '</select>';
  return field(label, inner);
}

function optList(pairs, selected) {
  return pairs.map(function (p) { return '<option value="' + esc(p[0]) + '"' + (p[0] === selected ? ' selected' : '') + '>' + esc(p[1]) + '</option>'; }).join('');
}

/* ---------------- app state ---------------- */

const state = { admin: null, pendingSpam: 0, view: null };

const NAV_GROUPS = [
  { label: 'مدیریت و اشتراک', items: [
    { key: 'dashboard', label: 'داشبورد کلی', icon: 'dashboard' },
    { key: 'users', label: 'کاربران و اشتراک‌ها', icon: 'users' },
    { key: 'plans', label: 'پلن‌ها و مارکت‌ها', icon: 'gem' },
    { key: 'discounts', label: 'تخفیف‌ها و کد هدیه', icon: 'gift' },
    { key: 'purchases', label: 'خریدها (بازار و مایکت)', icon: 'receipt' },
  ] },
  { label: 'ارتباط و ضداسپم', items: [
    { key: 'notifications', label: 'نوتیفیکیشن و دیالوگ', icon: 'bell' },
    { key: 'spam', label: 'بانک اسپم و کلاهبرداری', icon: 'shield-alert' },
  ] },
  { label: 'زیرساخت و امنیت', items: [
    { key: 'backups', label: 'بکاپ و بازیابی', icon: 'database' },
    { key: 'security', label: 'امنیت و مدیران', icon: 'lock' },
    { key: 'update', label: 'بروزرسانی پنل', icon: 'refresh-cw' },
    { key: 'settings', label: 'تنظیمات و لاگ‌ها', icon: 'settings' },
  ] },
];
const VIEW_LABELS = {};
NAV_GROUPS.forEach(function (g) { g.items.forEach(function (it) { VIEW_LABELS[it.key] = it.label; }); });
const VIEW_DESCRIPTIONS = {
  dashboard: 'نمایی زنده از کاربران، اشتراک‌ها، فروش و موارد نیازمند رسیدگی.',
  users: 'حساب‌ها، دستگاه‌ها و وضعیت اشتراک را از یک نمای واحد مدیریت کنید.',
  plans: 'پلن‌های اشتراک و اتصال کافه‌بازار را مدیریت کنید.',
  discounts: 'کدهای هدیه و تخفیف درصدی را بسازید و پیگیری کنید.',
  purchases: 'وضعیت واقعی استعلام و تراکنش‌های ثبت‌شده را پیگیری کنید.',
  notifications: 'پیام‌ها و اطلاعیه‌های اپ را برای مخاطبان تعیین‌شده مدیریت کنید.',
  spam: 'گزارش‌های مردمی ابتدا در صف انتظار قرار می‌گیرند و پس از تایید مدیر به بانک قواعد اضافه می‌شوند.',
  backups: 'نسخه‌های پشتیبان و بازیابی دیتابیس را مدیریت کنید.',
  security: 'تنظیمات امنیت حساب و نقش‌های مدیریتی را کنترل کنید.',
  update: 'فایل ZIP بسته جدید را نصب کنید، به نسخه قبلی بازگردید و تاریخچه را مدیریت کنید.',
  settings: 'پارامترهای عملیاتی و گزارش ممیزی پنل را مدیریت کنید.',
};

/* ---------------- theme ---------------- */

function applyTheme(t) {
  document.documentElement.setAttribute('data-theme', t);
  try { localStorage.setItem('separe_theme', t); } catch (e) { }
}
function currentTheme() {
  try { return localStorage.getItem('separe_theme') || 'light'; } catch (e) { return 'light'; }
}

/* ---------------- shell ---------------- */

function renderShell() {
  const isAdmin = !!state.admin;
  const pendingCount = Number(state.pendingSpam) || 0;
  const activeGroup = NAV_GROUPS.filter(function (g) { return g.items.some(function (it) { return it.key === state.view; }); })[0];
  const sidebarHtml =
    '<aside class="sidebar" id="sidebar">' +
      '<div class="side-header">' +
        '<div class="side-logo">' + ic('shield-check', 20) + '</div>' +
        '<div><div class="side-title">پنل مدیریت سپر پیامک</div><div class="side-subtitle">نسخه ' + faDig(BOOT.version || '2.0.9') + ' — cPanel Reimagined</div></div>' +
      '</div>' +
      '<nav class="side-nav">' +
        NAV_GROUPS.map(function (g) {
          return '<div class="side-label">' + esc(g.label) + '</div>' + g.items.map(function (it) {
            return '<button type="button" class="side-item' + (state.view === it.key ? ' active' : '') + '" data-view="' + it.key + '">' +
              '<span class="side-ico">' + ic(it.icon, 17) + '</span><span>' + esc(it.label) + '</span>' +
              (state.view === it.key ? '<span class="side-chev">' + ic('chevron-left', 15) + '</span>' : '') + '</button>';
          }).join('');
        }).join('') +
      '</nav>' +
      '<div class="side-footer">' +
        avatar(state.admin ? state.admin.username : '', 'emerald') +
        '<div class="side-user-info"><div class="side-username">' + esc(state.admin ? state.admin.username : '') + '</div>' +
        '<div class="side-role">' + (state.admin && state.admin.role === 'super_admin' ? 'مدیر کل سیستم' : 'ناظر') + '</div></div>' +
        '<button type="button" class="side-logout" id="sideLogout" aria-label="خروج از حساب" title="خروج از حساب">' + ic('log-out', 15) + '</button>' +
      '</div>' +
    '</aside>';

  $('#app').innerHTML =
    '<div class="app">' +
      (isAdmin ? sidebarHtml + '<button type="button" class="side-backdrop" id="sideBackdrop" aria-label="بستن منو"></button>' : '') +
      '<div class="main">' +
        '<header class="topbar"><div class="topbar-inner">' +
          (isAdmin ? '<button type="button" class="icon-btn outline mobile-toggle" id="mobileToggle" aria-label="منو">' + ic('more', 18) + '</button>' : '') +
          '<div class="topbar-heading"><div class="topbar-crumb"><span>پنل مدیریت</span>' + ic('chevron-left', 12) + '<span>' + esc(activeGroup ? activeGroup.label : '') + '</span></div>' +
          '<span class="topbar-title" id="topbarTitle">' + esc(VIEW_LABELS[state.view] || 'پنل مدیریت') + '</span></div>' +
          '<span class="topbar-spacer"></span>' +
          (isAdmin
            ? (pendingCount > 0 && state.view !== 'spam'
                ? '<button type="button" class="pending-pill" id="pendingPill" title="گزارش‌های در انتظار بررسی">' + ic('shield-alert', 14) + '<span id="pendingPillNum">' + faDig(pendingCount) + '</span> گزارش در انتظار بررسی</button>'
                : '') +
              '<button type="button" class="icon-btn" id="themeToggle" aria-label="تغییر تم">' + ic(currentTheme() === 'dark' ? 'sun' : 'moon', 17) + '</button>' +
              '<button type="button" class="user-chip" id="userChip" aria-label="منوی حساب کاربری">' + avatar(state.admin.username, 'emerald') + '<span class="user-chip-name">' + esc(state.admin.username) + '</span></button>'
            : '<button type="button" class="icon-btn" id="themeToggle" aria-label="تغییر تم">' + ic(currentTheme() === 'dark' ? 'sun' : 'moon', 17) + '</button>') +
        '</div></header>' +
        '<main class="content fade-in" id="viewContent"></main>' +
        '<footer class="footer"><div class="footer-inner"><span>پنل مدیریت سپر پیامک — نسخه ' + faDig(BOOT.version || '2.0.9') + '</span><span class="footer-brand">' + ic('shield-check', 13) + ' ساخته‌شده برای مدیریت هوشمند ضداسپم ایرانی</span></div></footer>' +
      '</div>' +
    '</div>';

  if (isAdmin) {
    $$('.side-item').forEach(function (b) {
      b.addEventListener('click', function () { navigate(b.getAttribute('data-view')); });
    });
    const sOut = $('#sideLogout');
    if (sOut) { sOut.addEventListener('click', function () { doLogout(); }); }
    const mt = $('#mobileToggle');
    if (mt) {
      mt.addEventListener('click', function () {
        $('#sidebar').classList.add('open');
        $('#sideBackdrop').style.display = 'block';
      });
    }
    const bd = $('#sideBackdrop');
    if (bd) {
      bd.addEventListener('click', function () {
        $('#sidebar').classList.remove('open');
        bd.style.display = 'none';
      });
    }
    $('#themeToggle').addEventListener('click', function () {
      const next = currentTheme() === 'dark' ? 'light' : 'dark';
      applyTheme(next);
      this.innerHTML = ic(next === 'dark' ? 'sun' : 'moon', 17);
    });
    $('#userChip').addEventListener('click', function (e) {
      e.stopPropagation();
      const existing = $('.user-dd');
      if (existing) { closeAllMenus(); return; }
      userDropdown($('#userChip'));
    });
    const pill = $('#pendingPill');
    if (pill) {
      pill.addEventListener('click', function () {
        state.spamInitialTab = 'reports';
        state.spamInitialStatus = 'pending';
        navigate('spam');
      });
    }
  } else {
    $('#themeToggle').addEventListener('click', function () {
      const next = currentTheme() === 'dark' ? 'light' : 'dark';
      applyTheme(next);
      this.innerHTML = ic(next === 'dark' ? 'sun' : 'moon', 17);
    });
  }
}

async function navigate(view) {
  if (!VIEW_LABELS[view]) { view = 'dashboard'; }
  state.view = view;
  renderShell();
  const c = $('#viewContent');
  const t = $('#topbarTitle');
  if (t) { t.textContent = VIEW_LABELS[view]; }
  const fn = views[view] || views.dashboard;
  try { await fn(c); } catch (e) {
    if (e && e.unauthorized) { return; }
    c.innerHTML = pageHead(VIEW_LABELS[view], '') +
      '<div class="card" style="text-align:center;padding:40px">' +
      '<div class="empty-ico" style="background:rgba(225,29,72,.1);color:var(--destructive)">' + ic('alert-triangle', 22) + '</div>' +
      '<p style="font-weight:700;margin:10px 0 4px">خطا در بارگذاری این بخش</p>' +
      '<p style="color:var(--muted-fg);font-size:12.5px;margin:0 0 14px">' + esc(e.message === 'network' ? 'ارتباط با سرور برقرار نشد.' : (e.message || '')) + '</p>' +
      '<button type="button" class="btn outline" onclick="window.PANEL_RELOAD_VIEW()">' + ic('refresh-cw', 15) + 'تلاش مجدد</button></div>';
  }
}
window.PANEL_RELOAD_VIEW = function () { navigate(state.view); };

/* ================================================================
   LOGIN / SETUP
   ================================================================ */

function showLogin() {
  state.admin = null;
  document.documentElement.setAttribute('data-theme', currentTheme());
  $('#app').innerHTML =
    '<div class="login-wrap"><div class="login-col fade-in">' +
      '<div class="login-head">' +
        '<div class="login-logo">' + ic('shield-check', 32) + '</div>' +
        '<h1 class="login-title">پنل مدیریت سپر پیامک</h1>' +
        '<p class="login-sub">برای ورود به پنل، حساب مدیر خود را وارد کنید</p>' +
      '</div>' +
      '<div class="login-card">' +
      '<div class="login-error" id="loginError" style="display:none"></div>' +
      '<form id="loginForm" novalidate>' +
        '<div class="field"><span class="label">نام کاربری</span>' +
          '<input class="input" name="username" dir="ltr" placeholder="admin" autocomplete="username" required></div>' +
        '<div style="height:16px"></div>' +
        pwInput('password', 'رمز عبور', true) +
        '<div style="height:20px"></div>' +
        '<button type="submit" class="btn primary" style="width:100%" id="loginBtn">' + ic('log-in', 16) + 'ورود به پنل</button>' +
      '</form>' +
      '<div class="login-version">نسخه ' + faDig(BOOT.version || '2.0.9') + ' — بازطراحی مدرن پنل cPanel سپر پیامک</div>' +
      '</div>' +
      '<p class="login-subtext">تمام تلاش خود را برای حفظ امنیت نشست شما می‌کنیم</p>' +
    '</div></div>';

  bindPwToggles($('#app'));
  $('#loginForm').addEventListener('submit', async function (e) {
    e.preventDefault();
    const btn = $('#loginBtn');
    const errBox = $('#loginError');
    errBox.style.display = 'none';
    const username = String($('[name="username"]').value || '').trim();
    const password = String($('[name="password"]').value || '');
    if (!username || !password) {
      errBox.textContent = 'نام کاربری و رمز عبور را وارد کنید.';
      errBox.style.display = 'block';
      return;
    }
    btn.disabled = true;
    btn.innerHTML = '<span class="spin" style="display:inline-flex">' + ic('loader', 16) + '</span>در حال ورود...';
    try {
      const me = await api('session', { method: 'POST', body: { username: username, password: password }, silent: true });
      state.admin = me;
      await refreshPendingPill();
      state.view = 'dashboard';
      navigate('dashboard');
    } catch (err) {
      errBox.textContent = err.message === 'network' ? 'ارتباط با سرور برقرار نشد.' : (err.message || 'خطا در ورود.');
      errBox.style.display = 'block';
      btn.disabled = false;
      btn.innerHTML = ic('log-in', 16) + 'ورود به پنل';
    }
  });
}

function showSetup() {
  document.documentElement.setAttribute('data-theme', currentTheme());
  $('#app').innerHTML =
    '<div class="login-wrap"><div class="login-col fade-in">' +
      '<div class="login-head">' +
        '<div class="login-logo">' + ic('rocket', 30) + '</div>' +
        '<h1 class="login-title">نصب اولیه پنل مدیریت</h1>' +
        '<p class="login-sub">اولین راه‌اندازی — حساب مدیر کل را بسازید</p>' +
      '</div>' +
      '<div class="login-card">' +
      '<p style="font-size:12.5px;color:var(--muted-fg);margin:0 0 18px;line-height:2">هنوز هیچ مدیری در پنل ثبت نشده است. با تکمیل فرم زیر، مدیر کل سیستم ایجاد می‌شود.</p>' +
      '<div class="login-error" id="setupError" style="display:none"></div>' +
      '<form id="setupForm" novalidate>' +
        '<div class="field"><span class="label">نام کاربری مدیر</span><input class="input" name="username" dir="ltr" placeholder="admin" required></div>' +
        '<div style="height:16px"></div>' +
        '<div class="field"><span class="label">ایمیل مدیر</span><input class="input" name="email" dir="ltr" type="email" placeholder="admin@example.com" required></div>' +
        '<div style="height:16px"></div>' +
        pwInput('password', 'رمز عبور', true) +
        '<div style="height:16px"></div>' +
        pwInput('password2', 'تکرار رمز عبور', true) +
        '<div style="height:20px"></div>' +
        '<button type="submit" class="btn primary" style="width:100%">' + ic('rocket', 16) + 'نصب پنل و ورود</button>' +
      '</form>' +
      '<div class="login-version">این فرم فقط تا زمانی نمایش داده می‌شود که هیچ مدیری در پنل وجود نداشته باشد.</div>' +
      '</div>' +
    '</div></div>';
  bindPwToggles($('#app'));
  $('#setupForm').addEventListener('submit', async function (e) {
    e.preventDefault();
    const errBox = $('#setupError');
    errBox.style.display = 'none';
    const f = e.target;
    const password = String(f.password.value || '');
    if (password !== String(f.password2.value || '')) {
      errBox.textContent = 'تکرار رمز عبور مطابقت ندارد.';
      errBox.style.display = 'block';
      return;
    }
    try {
      await api('setup', { method: 'POST', body: { username: f.username.value.trim(), email: f.email.value.trim(), password: password }, silent: true });
      toast('مدیر کل با موفقیت ایجاد شد. اکنون وارد شوید.');
      showLogin();
    } catch (err) {
      errBox.textContent = err.message || 'خطا در نصب.';
      errBox.style.display = 'block';
    }
  });
}

function showDbError() {
  $('#app').innerHTML =
    '<div class="login-wrap"><div class="login-card" style="text-align:center">' +
    '<div class="login-logo" style="background:rgba(225,29,72,.12);color:var(--destructive);box-shadow:none">' + ic('alert-triangle', 28) + '</div>' +
    '<h1 class="login-title">اتصال به پایگاه داده برقرار نشد</h1>' +
    '<p style="font-size:13px;color:var(--muted-fg);line-height:2">اطلاعات اتصال MySQL در فایل <span class="mono">.env</span> را بررسی کنید یا نصب را از <a href="install.php">نصب‌کننده</a> انجام دهید.</p>' +
    '</div></div>';
}

async function doLogout() {
  try { await api('session', { method: 'DELETE', silent: true }); } catch (e) { /* ignore */ }
  window.location.reload();
}

function updatePendingPill() {
  const n = Number(state.pendingSpam) || 0;
  const existing = $('#pendingPill');
  const shouldShow = n > 0 && state.view !== 'spam';
  if (existing && shouldShow) {
    const el = $('#pendingPillNum');
    if (el) { el.textContent = faDig(n); }
    return;
  }
  if (existing && !shouldShow) { existing.remove(); return; }
  if (!existing && shouldShow) {
    const anchor = $('#themeToggle');
    if (!anchor) { return; }
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'pending-pill';
    btn.id = 'pendingPill';
    btn.title = 'موارد در انتظار بررسی';
    btn.innerHTML = ic('shield-alert', 14) + '<span id="pendingPillNum">' + faDig(n) + '</span> در انتظار بررسی';
    btn.addEventListener('click', function () {
      state.spamInitialTab = 'reports';
      state.spamInitialStatus = 'pending';
      navigate('spam');
    });
    anchor.parentNode.insertBefore(btn, anchor);
  }
}

async function refreshPendingPill() {
  try {
    const d = await api('dashboard', { silent: true });
    state.pendingSpam = d.stats.pendingSpam;
  } catch (e) { /* dashboard may be unavailable for moderators — ignore */ }
  updatePendingPill();
}

/* ================================================================
   VIEWS
   ================================================================ */

const views = {};

/* ---------------- modals مشترک: ارسال به کاربران انتخابی + مدیریت روز اشتراک ---------------- */

function pickerSummaryHtml(users) {
  if (!users.length) { return ''; }
  const names = users.slice(0, 4).map(function (u) { return esc(u.fullName || u.phone || ('#' + u.id)); }).join('، ');
  return '<div class="warn-box" style="margin-bottom:14px">' + ic('users', 15) + ' گیرندگان فعلی: <strong>' + faDig(users.length) + ' کاربر</strong>' +
    (users.length <= 4 ? ' (' + names + ')' : ' (' + names + ' و ' + faDig(users.length - 4) + ' نفر دیگر)') +
    ' — در صورت نیاز می‌توانید لیست زیر را تغییر دهید.</div>';
}

function showGiftCodeResult(res, kindLabel) {
  const m = openModal({
    title: kindLabel + ' ایجاد شد', icon: 'check-circle', iconTone: 't-emerald',
    body: '<p style="font-size:13px;margin:0 0 12px;line-height:2">' + kindLabel + ' برای کاربران انتخاب‌شده ساخته شد. کد اختصاصی زیر فقط برای همین کاربران قابل استفاده است:</p>' +
      '<div class="ucode-box" style="justify-content:center;padding:10px"><span class="mono ucode-val" dir="ltr" style="font-size:15px;letter-spacing:1px">' + esc(res.code || '') + '</span></div>',
    footer: '<button type="button" class="btn outline" data-act="close">بستن</button><button type="button" class="btn primary" data-act="copy">' + ic('copy', 15) + 'کپی کد</button>',
  });
  $('[data-act="close"]', m.root).addEventListener('click', m.close);
  $('[data-act="copy"]', m.root).addEventListener('click', function () {
    copyTextToClipboard(res.code || '');
    toast('کد کپی شد.');
  });
}

/*
 * مودال ارسال نوتیفیکیشن / دیالوگ / کد هدیه / کد تخفیف به کاربران مشخص
 * kind: 'notif' | 'dialog' | 'gift' | 'discount'
 */
/* بخش محل‌های نمایش نوتیفیکیشن (گوشی / داشبورد / بخش اعلان‌های برنامه) */
function notifDisplayTargetsHtml(initial) {
  const init = initial || { showPush: true, showDashboard: true, showInApp: true };
  const p = init.showPush !== false;
  const d = init.showDashboard !== false;
  const i = init.showInApp !== false;
  return '<div class="warn-box" style="margin-top:10px">' +
    '<div style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:8px;margin-bottom:10px">' +
      '<strong style="font-size:13px">محل‌های نمایش نوتیفیکیشن</strong>' +
      '<div style="display:flex;gap:6px;flex-wrap:wrap">' +
        '<button type="button" class="btn outline sm notif-preset" data-preset="push_only">فقط نوتیفیکیشن گوشی</button>' +
        '<button type="button" class="btn outline sm notif-preset" data-preset="dash_only">فقط صفحه اصلی داشبورد</button>' +
        '<button type="button" class="btn outline sm notif-preset" data-preset="inapp_only">فقط بخش اعلان‌های برنامه</button>' +
        '<button type="button" class="btn outline sm notif-preset" data-preset="all">هر سه مورد</button>' +
      '</div>' +
    '</div>' +
    '<div style="display:grid;grid-template-columns:repeat(auto-fit,minmax(210px,1fr));gap:8px">' +
      '<label style="display:flex;align-items:center;gap:8px;cursor:pointer"><input type="checkbox" class="switch" name="showPush"' + (p ? ' checked' : '') + '><span>ارسال نوتیفیکیشن گوشی (Push)</span></label>' +
      '<label style="display:flex;align-items:center;gap:8px;cursor:pointer"><input type="checkbox" class="switch" name="showDashboard"' + (d ? ' checked' : '') + '><span>نمایش در صفحه اصلی داشبورد</span></label>' +
      '<label style="display:flex;align-items:center;gap:8px;cursor:pointer"><input type="checkbox" class="switch" name="showInApp"' + (i ? ' checked' : '') + '><span>نمایش در بخش اعلان‌های برنامه</span></label>' +
    '</div>' +
    '<div style="font-size:11.5px;color:var(--muted-fg);margin-top:6px">می‌توانید فقط یکی، دو مورد یا هر سه محل نمایش را هم‌زمان فعال کنید.</div>' +
  '</div>';
}

function wireNotifDisplayTargets(root) {
  const pushEl = $('[name="showPush"]', root);
  const dashEl = $('[name="showDashboard"]', root);
  const inAppEl = $('[name="showInApp"]', root);
  if (!pushEl || !dashEl || !inAppEl) { return; }
  $$('.notif-preset', root).forEach(function (btn) {
    btn.addEventListener('click', function () {
      const p = btn.getAttribute('data-preset');
      if (p === 'push_only') { pushEl.checked = true; dashEl.checked = false; inAppEl.checked = false; }
      else if (p === 'dash_only') { pushEl.checked = false; dashEl.checked = true; inAppEl.checked = false; }
      else if (p === 'inapp_only') { pushEl.checked = false; dashEl.checked = false; inAppEl.checked = true; }
      else { pushEl.checked = true; dashEl.checked = true; inAppEl.checked = true; }
    });
  });
}

function notifDisplayTargetsPayload(f) {
  return {
    showPush: !!(f.showPush && f.showPush.checked),
    showDashboard: !!(f.showDashboard && f.showDashboard.checked),
    showInApp: !!(f.showInApp && f.showInApp.checked),
  };
}

function notifDisplayTargetsValid(f) {
  const p = notifDisplayTargetsPayload(f);
  if (!p.showPush && !p.showDashboard && !p.showInApp) {
    toast('حداقل یکی از محل‌های نمایش اعلان را انتخاب کنید.', 'error');
    return false;
  }
  return true;
}

function notifTargetBadges(n) {
  const ch = n.deliveryChannel || 'both';
  const sp = typeof n.showPush === 'boolean' ? n.showPush : (ch !== 'in_app');
  const sd = typeof n.showDashboard === 'boolean' ? n.showDashboard : (ch !== 'push');
  const si = typeof n.showInApp === 'boolean' ? n.showInApp : (ch !== 'push');
  const out = [];
  if (sp) { out.push(badge('نوتیف گوشی', 'b-sky')); }
  if (sd) { out.push(badge('داشبورد', 'b-violet')); }
  if (si) { out.push(badge('بخش اعلان‌ها', 'b-emerald')); }
  return out.length ? '<div style="display:flex;gap:4px;flex-wrap:wrap">' + out.join('') + '</div>' : '—';
}

/* بخش مشترک فرم‌های نوتیفیکیشن/دیالوگ: مدت اعتبار + کد هدیه + عملکرد دکمه (نسخه 2.0.13) */
function notifExtrasHtml() {
  return '<div style="height:6px"></div>' +
    selectField2('مدت اعتبار نمایش', 'ttlHours', [['0', 'همیشه (تا اطلاع دیگر)'], ['6', '۶ ساعت'], ['24', '۱ روز'], ['72', '۳ روز'], ['168', '۱ هفته'], ['720', '۱ ماه']], '0') +
    '<div style="height:6px"></div>' +
    '<div class="warn-box"><label style="display:flex;align-items:center;gap:8px;cursor:pointer"><input type="checkbox" class="switch" name="giftEnabled">کد هدیه همراه پیام بساز و ارسال کن</label>' +
    '<div class="form-grid" id="giftFieldsBox" style="display:none;margin-top:8px">' +
    inputField('تعداد روز هدیه', 'giftDays', { ltr: true, type: 'number', value: '7', min: 1, max: 3650 }) +
    inputField('حداکثر دفعات استفاده', 'giftMaxUses', { ltr: true, type: 'number', value: '1000', min: 1, hint: 'چند نفر می‌توانند این کد را ثبت کنند' }) +
    '</div>' +
    '<div style="font-size:11.5px;color:var(--muted-fg);margin-top:6px">کد به‌صورت خودکار ساخته، داخل متن پیام درج و با دکمه «ثبت کد هدیه» در اپ قابل استفاده می‌شود.</div></div>' +
    '<div style="height:6px"></div>' +
    selectField2('عملکرد دکمه (باز شدن در اپ)', 'actionTarget', [
      ['none', '— بدون عملکرد —'],
      ['gift', 'دیالوگ ثبت کد هدیه'],
      ['subscription', 'صفحه اشتراک ویژه'],
      ['inbox', 'صندوق پیام‌ها'],
      ['blocked', 'تبلیغات مسدودشده'],
      ['reports', 'گزارش‌ها'],
      ['settings', 'تنظیمات'],
      ['account', 'حساب کاربری'],
      ['themes', 'تم‌ها'],
      ['rules', 'قوانین شخصی'],
      ['notifications', 'اعلان‌ها'],
      ['about', 'درباره برنامه'],
      ['custom', 'لینک سفارشی (https)']
    ], 'none') +
    '<div class="form-grid" id="customActionBox" style="display:none;margin-top:6px">' +
    inputField('لینک سفارشی دکمه', 'customActionUrl', { ltr: true, placeholder: 'https://example.com/offer' }) +
    '</div>';
}

function wireNotifExtras(root) {
  wireNotifDisplayTargets(root);
  const giftChk = $('[name="giftEnabled"]', root);
  if (giftChk && $('#giftFieldsBox', root)) {
    giftChk.addEventListener('change', function () {
      $('#giftFieldsBox', root).style.display = giftChk.checked ? '' : 'none';
    });
  }
  const targetSel = $('[name="actionTarget"]', root);
  if (targetSel && $('#customActionBox', root)) {
    targetSel.addEventListener('change', function () {
      $('#customActionBox', root).style.display = targetSel.value === 'custom' ? '' : 'none';
    });
  }
}

function notifExtrasPayload(f) {
  const payload = {
    ttlHours: parseInt(f.ttlHours.value, 10) || 0,
    actionTarget: f.actionTarget.value,
    customActionUrl: (f.customActionUrl ? String(f.customActionUrl.value || '').trim() : ''),
  };
  if (f.giftEnabled && f.giftEnabled.checked) {
    payload.giftDays = parseInt(f.giftDays.value, 10) || 0;
    payload.giftMaxUses = parseInt(f.giftMaxUses.value, 10) || 1000;
  }
  return payload;
}

function ttlLabel(expiresAt) {
  return expiresAt ? 'تا ' + faDate(expiresAt, false) : 'همیشه';
}

function openSendToUsersModal(kind, users) {
  const pickerRoot = document.createElement('div');
  let picker = null;
  const labels = {
    notif: ['نوتیفیکیشن برای کاربران انتخابی', 'bell-plus', 'نوتیفیکیشن'],
    dialog: ['دیالوگ برای کاربران انتخابی', 'message-plus', 'دیالوگ'],
    gift: ['کد هدیه VIP برای کاربران انتخابی', 'gift', 'کد هدیه'],
    discount: ['کد تخفیف برای کاربران انتخابی', 'receipt', 'کد تخفیف'],
  };
  const [title, icon, kindLabel] = labels[kind] || labels.notif;

  let formHtml = '';
  if (kind === 'notif') {
    formHtml = '<form id="sendUserForm"><div class="form-grid">' +
      inputField('عنوان *', 'title', { required: true }) +
      selectField2('نوع', 'notifType', Object.keys(NOTIF_TYPES).map(function (k) { return [k, NOTIF_TYPES[k]]; }), 'info') +
      inputField('کد تخفیف داخل پیام (اختیاری)', 'promoCode', { ltr: true }) +
      inputField('متن دکمه (اختیاری)', 'actionText', { ltr: true }) +
      '</div><div style="height:12px"></div>' +
      field('متن پیام *', '<textarea class="textarea" name="body" required></textarea>') +
      notifDisplayTargetsHtml() +
      notifExtrasHtml() + '</form>';
  } else if (kind === 'dialog') {
    formHtml = '<form id="sendUserForm"><div class="form-grid">' +
      inputField('عنوان *', 'title', { required: true }) +
      selectField2('نوع', 'dialogType', Object.keys(DIALOG_TYPES).map(function (k) { return [k, DIALOG_TYPES[k]]; }), 'info') +
      '</div><div style="height:12px"></div>' +
      field('متن *', '<textarea class="textarea" name="body" required></textarea>') +
      notifExtrasHtml() +
      '<label style="display:flex;align-items:center;gap:8px;margin-top:12px;cursor:pointer"><input type="checkbox" class="switch" name="isMandatory">نمایش اجباری</label></form>';
  } else if (kind === 'gift') {
    formHtml = '<form id="sendUserForm"><div class="form-grid">' +
      inputField('تعداد روز هدیه *', 'bonusDays', { ltr: true, type: 'number', value: '7', min: 1, max: 3650, hint: 'به هر کاربر انتخابی اعمال می‌شود' }) +
      inputField('تاریخ انقضا (اختیاری)', 'expiresAt', { ltr: true, type: 'date' }) +
      '</div>' +
      inputField('یادداشت', 'noteFa', { placeholder: 'اختیاری' }) + '</form>';
  } else {
    formHtml = '<form id="sendUserForm"><div class="form-grid">' +
      inputField('درصد تخفیف *', 'discountPercent', { ltr: true, type: 'number', value: '20', min: 1, max: 100 }) +
      inputField('تاریخ انقضا (اختیاری)', 'expiresAt', { ltr: true, type: 'date' }) +
      '</div>' +
      inputField('یادداشت', 'noteFa', { placeholder: 'اختیاری' }) + '</form>';
  }

  const m = openModal({
    title: title, icon: icon, wide: true,
    body: pickerSummaryHtml(users) + formHtml +
      '<div style="height:14px"></div>' +
      field('گیرندگان (کاربران هدف)', '<div id="sendUserPicker"></div>', 'جستجو کنید و کاربران را با کلیک انتخاب یا حذف کنید'),
    footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button>' +
      '<button type="button" class="btn primary" data-act="ok">' + ic('check', 15) + (kind === 'notif' || kind === 'dialog' ? 'ارسال به کاربران' : 'ساخت کد اختصاصی') + '</button>',
  });
  $('#sendUserPicker', m.root).appendChild(pickerRoot);
  picker = createUserPicker(pickerRoot, { preselected: users });
  wireNotifExtras(m.root);

  $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
  $('[data-act="ok"]', m.root).addEventListener('click', async function () {
    const f = $('#sendUserForm', m.root);
    const ids = picker.getSelectedIds();
    if (!ids.length) { toast('حداقل یک کاربر را انتخاب کنید.', 'error'); return; }
    const btn = this;
    btn.disabled = true;
    try {
      if (kind === 'notif') {
        if (!String(f.title.value || '').trim() || !String(f.body.value || '').trim()) { toast('عنوان و متن الزامی است.', 'error'); btn.disabled = false; return; }
        if (!notifDisplayTargetsValid(f)) { btn.disabled = false; return; }
        await api('notifications', { method: 'POST', body: Object.assign({ type: 'notif', title: f.title.value, body: f.body.value, notifType: f.notifType.value, targetScope: 'user', targetUserIds: ids, promoCode: f.promoCode.value, actionText: f.actionText.value }, notifDisplayTargetsPayload(f), notifExtrasPayload(f)) });
        m.close();
        toast('نوتیفیکیشن برای ' + faDig(ids.length) + ' کاربر ایجاد شد.');
      } else if (kind === 'dialog') {
        if (!String(f.title.value || '').trim() || !String(f.body.value || '').trim()) { toast('عنوان و متن الزامی است.', 'error'); btn.disabled = false; return; }
        await api('notifications', { method: 'POST', body: Object.assign({ type: 'dialog', title: f.title.value, body: f.body.value, dialogType: f.dialogType.value, targetScope: 'user', targetUserIds: ids, isMandatory: f.isMandatory.checked }, notifExtrasPayload(f)) });
        m.close();
        toast('دیالوگ برای ' + faDig(ids.length) + ' کاربر ایجاد شد.');
      } else if (kind === 'gift') {
        const days = parseInt(String(f.bonusDays.value || '0'), 10);
        if (!days || days < 1) { toast('تعداد روز هدیه معتبر نیست.', 'error'); btn.disabled = false; return; }
        const res = await api('discounts', { method: 'POST', body: { codeMode: 'auto', code: '', codeType: 'gift_days', bonusDays: days, maxUses: ids.length, expiresAt: f.expiresAt.value || null, noteFa: f.noteFa.value || 'هدیه اختصاصی ' + ids.length + ' کاربر', targetUserIds: ids } });
        m.close();
        showGiftCodeResult(res, 'کد هدیه');
      } else {
        const pct = parseInt(String(f.discountPercent.value || '0'), 10);
        if (!pct || pct < 1) { toast('درصد تخفیف معتبر نیست.', 'error'); btn.disabled = false; return; }
        const res = await api('discounts', { method: 'POST', body: { codeMode: 'auto', code: '', codeType: 'discount_percent', discountPercent: pct, maxUses: ids.length, expiresAt: f.expiresAt.value || null, noteFa: f.noteFa.value || 'تخفیف اختصاصی ' + ids.length + ' کاربر', targetUserIds: ids } });
        m.close();
        showGiftCodeResult(res, 'کد تخفیف');
      }
    } catch (e) { /* toast shown */ }
    btn.disabled = false;
  });
}

/*
 * مودال افزایش/کاهش روزهای اشتراک کاربر(ان)
 * users: [{id, fullName, phone, subscription:{expiresAt,...}}]
 */
function openAdjustDaysModal(users) {
  const single = users.length === 1 ? users[0] : null;
  const sub = single && single.subscription ? single.subscription : null;
  const m = openModal({
    title: single ? 'مدیریت روزهای اشتراک' : 'مدیریت روزهای اشتراک (' + faDig(users.length) + ' کاربر)', icon: 'repeat', iconTone: 't-emerald',
    body:
      (single ? '<p style="font-size:13px;margin:0 0 12px">' + esc(single.fullName || single.phone || 'کاربر') +
        (sub && sub.expiresAt ? ' — انقضای فعلی: <strong>' + faDate(sub.expiresAt, false) + '</strong> (' + faDaysLeft(sub.expiresAt) + ')' : ' — اشتراک فعالی ندارد') + '</p>'
        : '<p style="font-size:13px;margin:0 0 12px">برای ' + faDig(users.length) + ' کاربر انتخابی اعمال می‌شود.</p>') +
      '<form id="adjustDaysForm"><div class="form-grid">' +
      selectField2('عملیات', 'mode', [['inc', 'افزایش روز'], ['dec', 'کاهش روز']], 'inc') +
      inputField('تعداد روز *', 'days', { ltr: true, type: 'number', value: '5', min: 1, max: 3650 }) +
      '</div>' +
      inputField('یادداشت (اختیاری)', 'note', { placeholder: 'مثلاً: جبران اختلال سرور' }) +
      '</form>',
    footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button>' +
      '<button type="button" class="btn primary" data-act="ok">' + ic('check', 15) + 'اعمال تغییر</button>',
  });
  $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
  $('[data-act="ok"]', m.root).addEventListener('click', async function () {
    const f = $('#adjustDaysForm', m.root);
    const days = parseInt(String(f.days.value || '0'), 10);
    if (!days || days < 1) { toast('تعداد روز معتبر نیست.', 'error'); return; }
    const delta = f.mode.value === 'dec' ? -days : days;
    try {
      const res = await api('users', { method: 'PATCH', body: { action: 'adjust_days', ids: users.map(function (u) { return u.id; }), days: delta, note: f.note.value || '' } });
      m.close();
      const okCount = res.updated || 0;
      const failCount = (res.failed || []).length;
      if (single && okCount === 1 && res.results && res.results[0] && res.results[0].expiresAt && delta > 0) {
        toast('اشتراک ' + (single.fullName || 'کاربر') + ' تمدید شد. انقضای جدید: ' + faDate(res.results[0].expiresAt, false));
      } else if (okCount) {
        toast('اشتراک ' + faDig(okCount) + ' کاربر تغییر کرد (' + (delta > 0 ? '+' : '') + faDig(delta) + ' روز)' + (failCount ? ' — ' + faDig(failCount) + ' کاربر اشتراک فعال نداشت' : ''));
      } else {
        toast('هیچ کاربری اشتراک فعالی برای اعمال تغییر نداشت.', 'error');
      }
    } catch (e) { /* handled */ }
  });
}

/* ---------------- dashboard ---------------- */

views.dashboard = async function (root) {
  root.innerHTML =
    pageHead('داشبورد کلی', 'نمایی زنده از کاربران، اشتراک‌ها، فروش و موارد نیازمند رسیدگی.',
      '<button type="button" class="btn outline" id="dashRefresh">' + ic('refresh-cw', 15) + 'بروزرسانی</button>') +
    '<div id="dashBody">' +
      '<div class="stat-grid">' +
        new Array(4).fill('<div class="stat-card"><div class="skeleton" style="height:60px"></div></div>').join('') +
      '</div>' +
    '</div>';

  const load = async function () {
    const d = await api('dashboard');
    const s = d.stats;
    state.pendingSpam = s.pendingSpam;
    const el = $('#pendingPillNum');
    if (el) { el.textContent = faDig(s.pendingSpam); }

    const statCards =
      '<div class="stat-grid">' +
        '<div class="stat-card"><div class="stat-top"><span class="stat-label">کل کاربران ثبت‌نام‌شده</span><span class="stat-ico t-emerald">' + ic('users', 18) + '</span></div>' +
          '<div class="stat-value">' + faNum(s.totalUsers) + '</div>' +
          '<div class="stat-sub">نرخ تبدیل VIP: ' + faDig(s.vipConversion) + '٪ · امروز +' + faNum(s.todayUsers) + '</div></div>' +
        '<div class="stat-card"><div class="stat-top"><span class="stat-label">مشترکین فعال VIP</span><span class="stat-ico t-violet">' + ic('shield-alert', 18) + '</span></div>' +
          '<div class="stat-value">' + faNum(s.activeVip) + '</div>' +
          '<div class="stat-sub">بدون احتساب دوره هدیه (Trial)</div></div>' +
        '<div class="stat-card"><div class="stat-top"><span class="stat-label">فروش ۳۰ روز اخیر</span><span class="stat-ico t-sky">' + ic('check-circle', 18) + '</span></div>' +
          '<div class="stat-value">' + faToman(s.revenue30Days) + '</div>' +
          '<div class="stat-sub">کل: ' + faToman(s.revenueTotal) + '</div></div>' +
        '<div class="stat-card"><div class="stat-top"><span class="stat-label">دوره هدیه فعال (Trial)</span><span class="stat-ico t-amber">' + ic('inbox', 18) + '</span></div>' +
          '<div class="stat-value">' + faNum(s.activeTrials) + '</div>' +
          '<div class="stat-sub">هدیه ' + faDig(s.trialDays) + ' روزه فعال</div></div>' +
      '</div>' +
      '<div class="card" style="padding:16px"><div class="mini-grid">' +
        '<div class="mini-stat warn"><span class="stat-ico">' + ic('alert-triangle', 16) + '</span><div><div class="ms-label">در انتظار بررسی (گزارش: ' + faNum(s.pendingReports || 0) + ' · قاعده: ' + faNum(s.pendingRules || 0) + ')</div><div class="ms-value">' + faNum(s.pendingSpam) + '</div></div></div>' +
        '<div class="mini-stat"><span class="stat-ico">' + ic('shield-check', 16) + '</span><div><div class="ms-label">قواعد فعال بانک اسپم</div><div class="ms-value">' + faNum(s.activeRules) + '</div></div></div>' +
        '<div class="mini-stat"><span class="stat-ico">' + ic('bell', 16) + '</span><div><div class="ms-label">نوتیفیکیشن‌های فعال</div><div class="ms-value">' + faNum(s.activeNotifs) + '</div></div></div>' +
        '<div class="mini-stat"><span class="stat-ico">' + ic('database', 16) + '</span><div><div class="ms-label">نسخه بانک قواعد</div><div class="ms-value mono">' + faNum(s.blocklistVersion) + '</div></div></div>' +
        '<div class="mini-stat ' + (s.bazaarReady ? 'ok' : 'warn') + '"><span class="stat-ico">' + ic('store', 16) + '</span><div><div class="ms-label">اتصال کافه‌بازار</div><div class="ms-value bazaar-state">' + (s.bazaarReady ? '<span class="live-dot"></span> متصل' : '<span class="live-dot off"></span> تنظیم نشده') + '</div></div></div>' +
        '<div class="mini-stat ' + (s.myketReady ? 'ok' : 'warn') + '"><span class="stat-ico">' + ic('store', 16) + '</span><div><div class="ms-label">اتصال مایکت</div><div class="ms-value">' + (s.myketReady ? '<span class="live-dot"></span> متصل' : '<span class="live-dot off"></span> تنظیم نشده') + '</div></div></div>' +
      '</div></div>';

    const maxV = Math.max.apply(null, d.chart.map(function (c) { return Math.max(c.users, c.purchases); }).concat([1]));
    const chartH = 222;
    const step = Math.max(1, Math.ceil(maxV / 4));
    const topV = step * 4;
    const gridLines = [];
    const yLabels = [];
    for (let gi = 0; gi <= 4; gi++) {
      const y = Math.round((gi / 4) * chartH);
      const val = step * gi;
      if (val <= topV) {
        gridLines.push('<div class="bar-gridline" style="bottom:' + y + 'px"></div>');
        yLabels.push('<span class="bar-ylabel" style="bottom:' + Math.max(0, 30 + y - 5) + 'px">' + (val > 0 ? faDig(val) : '۰') + '</span>');
      }
    }
    const barChart =
      '<div class="card"><div class="card-head"><div class="grow"><h3 class="card-title">روند ۷ روز اخیر</h3><p class="card-sub">کاربران جدید و خریدهای ثبت‌شده در هفته گذشته</p></div>' +
        '<div class="legend"><span><span class="dot" style="background:#10b981"></span>کاربران جدید</span><span><span class="dot" style="background:#f59e0b"></span>خریدها</span></div></div>' +
        '<div class="bar-chart-wrap">' +
        '<div class="bar-yaxis">' + yLabels.join('') + '</div>' +
        '<div class="bar-chart">' +
        '<div class="bar-gridlines">' + gridLines.join('') + '</div>' +
        d.chart.map(function (c) {
          const uh = Math.max(2, Math.round((c.users / topV) * chartH));
          const ph = Math.max(2, Math.round((c.purchases / topV) * chartH));
          return '<div class="bar-group" title="' + esc(c.label) + (c.date ? ' — ' + esc(c.date) : '') + ' | کاربران: ' + faDig(c.users) + ' · خریدها: ' + faDig(c.purchases) + '"><div class="bar-pair">' +
            '<div class="bar users" style="height:' + uh + 'px"></div>' +
            '<div class="bar purchases" style="height:' + ph + 'px"></div>' +
            '</div><span class="bar-label">' + esc(c.label) + '</span></div>';
        }).join('') +
        '</div></div></div>';

    const us = d.stats.userSplit;
    const totalU = (us.vip || 0) + (us.trial || 0) + (us.free || 0);
    const segs = [
      { label: 'VIP', value: us.vip || 0, color: '#10b981' },
      { label: 'دوره هدیه', value: us.trial || 0, color: '#f59e0b' },
      { label: 'رایگان', value: us.free || 0, color: '#8b5cf6' },
    ];
    const R = 80;
    const C = 2 * Math.PI * R;
    let offset = 0;
    let arcs = '';
    segs.forEach(function (sg) {
      const frac = totalU > 0 ? sg.value / totalU : 0;
      const len = Math.max(0, frac * C - (totalU > 0 ? 5 : 0));
      arcs += '<circle cx="100" cy="100" r="' + R + '" fill="none" stroke="' + sg.color + '" stroke-width="28" stroke-linecap="butt" stroke-dasharray="' + len + ' ' + (C - len) + '" stroke-dashoffset="' + (-offset) + '" transform="rotate(-90 100 100)"></circle>';
      offset += frac * C;
    });
    const donut =
      '<div class="card"><div>' +
        '<h3 class="card-title">ترکیب کاربران</h3>' +
        '<p class="card-sub">سهم VIP، دوره هدیه و رایگان از کل کاربران</p></div>' +
      '<div class="donut-wrap"><div class="donut-box"><svg viewBox="0 0 200 200" width="200" height="200">' + arcs + '</svg>' +
      '<div class="donut-center"><span class="dc-num">' + faNum(totalU) + '</span><span class="dc-cap">کاربر</span></div></div>' +
      '<div class="donut-legend">' + segs.map(function (sg) {
        const pct = totalU > 0 ? Math.round((sg.value / totalU) * 100) : 0;
        return '<div class="dl-row"><span class="dl-name"><span class="dot" style="background:' + sg.color + '"></span>' + esc(sg.label) + '</span>' +
          '<span class="dl-val">' + faNum(sg.value) + ' نفر · ' + faDig(pct) + '٪</span></div>';
      }).join('') + '</div></div></div>';

    const recentUsers = d.recentUsers || [];
    const recentPurchases = d.recentPurchases || [];
    const pending = d.pendingSpam || [];
    const lists =
      '<div class="lists-grid">' +
      '<div class="list-card"><div class="list-card-head"><span class="list-card-title">کاربران تازه‌وارد</span>' + badge(faNum(recentUsers.length), 'b-secondary') + '</div><div class="list-rows">' +
        (recentUsers.length ? recentUsers.map(function (u) {
          return '<div class="list-row">' + avatar(u.fullName, 'emerald') +
            '<div class="grow"><div class="name">' + esc(u.fullName || 'مهمان') + '</div><div class="sub mono">' + (u.phone ? faDig(u.phone) : '—') + '</div></div>' +
            '<div class="col-end">' + marketBadge(u.appMarket) + '<span class="sub">' + faRelative(u.createdAt) + '</span></div></div>';
        }).join('') : '<div style="margin:6px 0">' + emptyHtml('inbox', 'کاربر تازه‌واردی نیست', 'به‌محض ثبت‌نام کاربران جدید، در این بخش نمایش داده می‌شوند.').replace('class="empty"', 'class="empty" style="margin:0"') + '</div>') +
      '</div></div>' +
      '<div class="list-card"><div class="list-card-head"><span class="list-card-title">خریدهای اخیر</span>' + badge(faNum(recentPurchases.length), 'b-secondary') + '</div><div class="list-rows">' +
        (recentPurchases.length ? recentPurchases.map(function (p) {
          const planName = planLabel(p.bazaarSku || p.planCode || '') || 'پلن';
          return '<div class="list-row"><div class="grow"><div class="name">' + esc(p.userName || 'کاربر ناشناس') + '</div>' +
            '<div class="sub">' + esc(planName) + ' · ' + faRelative(p.createdAt) + '</div></div>' +
            '<div class="col-end"><span class="name">' + faToman(p.amountToman) + '</span><div style="display:flex;gap:4px;align-items:center">' + marketBadge(p.appMarket || 'bazaar') + verifBadge(p.verificationStatus) + '</div></div></div>';
        }).join('') : '<div style="margin:6px 0">' + emptyHtml('inbox', 'خرید جدیدی ثبت نشده است', 'خریدهای اخیر کاربران به‌زودی اینجا دیده می‌شوند.').replace('class="empty"', 'class="empty" style="margin:0"') + '</div>') +
      '</div></div>' +
      '<div class="list-card"><div class="list-card-head"><span class="list-card-title">گزارش‌های در انتظار</span>' + badge(faNum(pending.length), 'b-secondary') + '</div><div class="list-rows">' +
        (pending.length ? pending.map(function (r) {
          return '<div class="list-row"><span class="chip mono" style="flex:1">' + faDig(r.sender) + '</span>' +
            badge(faNum(r.reportCount) + ' گزارش', 'b-rose') + '<span class="sub">' + faRelative(r.lastReportedAt) + '</span></div>';
        }).join('') : '<div style="margin:6px 0">' + emptyHtml('shield-check', 'گزارش در انتظاری وجود ندارد', 'همه گزارش‌های کاربران بررسی شده‌اند.').replace('class="empty"', 'class="empty" style="margin:0"') + '</div>') +
      '</div></div>' +
      '</div>';

    $('#dashBody').innerHTML = statCards + '<div class="charts-grid">' + barChart + donut + '</div>' + lists;
  };

  $('#dashRefresh').addEventListener('click', async function () {
    this.disabled = true;
    this.innerHTML = '<span class="spin" style="display:inline-flex">' + ic('loader', 15) + '</span>بروزرسانی';
    try { await load(); toast('داشبورد بروزرسانی شد.'); } catch (e) { /* handled */ }
    this.disabled = false;
    this.innerHTML = ic('refresh-cw', 15) + 'بروزرسانی';
  });
  await load();
};

/* ---------------- users ---------------- */

views.users = async function (root) {
  const v = { tab: 'all', market: '', q: '', page: 1, data: null, sel: new Set(), timer: null };

  root.innerHTML =
    pageHead('کاربران و اشتراک‌ها', 'حساب‌ها، دستگاه‌ها و وضعیت اشتراک را از یک نمای واحد مدیریت کنید.',
      '<button type="button" class="btn outline" id="usersCsv">' + ic('download', 15) + 'خروجی CSV</button>' +
      '<button type="button" class="btn primary" id="usersAdd">' + ic('user-plus', 15) + 'افزودن کاربر</button>') +
    '<div class="tabs full" id="usersTabs"></div>' +
    '<div class="filter-bar">' +
      '<div class="search-box"><span class="search-ico">' + ic('search', 15) + '</span><input class="input" id="usersQ" placeholder="جستجو بر اساس نام، شماره، ایمیل یا کد یکتا..."></div>' +
      '<select class="select" id="usersMarket" style="width:180px">' + optList([['', 'همه مارکت‌ها'], ['bazaar', 'کافه‌بازار'], ['myket', 'مایکت'], ['direct', 'مستقیم']], v.market) + '</select>' +
    '</div>' +
    '<div id="usersBulk"></div>' +
    '<div id="usersTable">' + tableSkeleton(8, 10) + '</div>' +
    '<div id="usersPagination"></div>';

  const tabsDef = [
    ['all', 'همه'], ['vip', 'VIP'], ['trial', 'دوره هدیه'], ['free', 'رایگان'], ['guest', 'مهمان'], ['banned', 'مسدود'],
  ];
  function renderTabs() {
    const st = v.data ? v.data.tabStats : null;
    $('#usersTabs').innerHTML = tabsDef.map(function (t) {
      const count = st ? st[t[0]] : '';
      return '<button type="button" class="tab' + (v.tab === t[0] ? ' active' : '') + '" data-tab="' + t[0] + '">' + t[1] +
        (st ? ' (' + faNum(count) + ')' : '') + '</button>';
    }).join('');
    $$('#usersTabs .tab').forEach(function (b) {
      b.addEventListener('click', function () { v.tab = b.getAttribute('data-tab'); v.page = 1; v.sel.clear(); renderTabs(); load(); });
    });
  }

  function selectedUserObjects() {
    // کاربران انتخابی: شیء کامل برای ردیف‌های صفحه فعلی و شناسه برای انتخاب‌های صفحات دیگر
    const rows = v.data ? v.data.users : [];
    const byId = {};
    rows.forEach(function (u) { byId[u.id] = u; });
    return Array.from(v.sel).map(function (id) { return byId[id] || { id: id, fullName: '', phone: '', subscription: null }; });
  }

  function renderBulk() {
    const box = $('#usersBulk');
    if (!v.sel.size) { box.innerHTML = ''; return; }
    const rows = v.data ? v.data.users : [];
    const hasBanned = rows.some(function (u) { return v.sel.has(u.id) && u.status === 'banned'; });
    box.innerHTML =
      '<div class="bulk-bar"><span class="bulk-info">' + ic('users', 16) + faDig(v.sel.size) + ' مورد انتخاب شد</span>' +
      '<button type="button" class="btn ghost sm" data-b="clear">' + ic('x', 14) + 'لغو انتخاب</button>' +
      '<span class="bulk-spacer"></span>' +
      '<button type="button" class="btn outline sm" data-b="days">' + ic('repeat', 14) + 'روزهای اشتراک</button>' +
      '<button type="button" class="btn outline sm" data-b="send">' + ic('bell-plus', 14) + 'ارسال به کاربران</button>' +
      (hasBanned ? '<button type="button" class="btn outline sm" data-b="unban">' + ic('undo', 14) + 'رفع مسدودی</button>' : '') +
      '<button type="button" class="btn outline sm" data-b="ban">' + ic('ban', 14) + 'مسدودسازی گروهی</button>' +
      '<button type="button" class="btn outline sm" data-b="vip">' + ic('crown', 14) + 'اعطای VIP</button>' +
      '<button type="button" class="btn outline sm" data-b="devices">' + ic('smartphone', 14) + 'لغو دسترسی دستگاه‌ها</button>' +
      '<button type="button" class="btn danger-outline sm" data-b="delete">' + ic('trash', 14) + 'حذف گروهی</button></div>';
    $$('[data-b]', box).forEach(function (btn) {
      btn.addEventListener('click', function (e) {
        const act = btn.getAttribute('data-b');
        if (act === 'clear') { v.sel.clear(); renderBulk(); renderRows(); return; }
        if (act === 'ban') { return banDialog(); }
        if (act === 'vip') { return vipDialog(); }
        if (act === 'days') { return openAdjustDaysModal(selectedUserObjects()); }
        if (act === 'devices') {
          confirmDialog({ message: 'همه دستگاه‌ها و توکن‌های ورود کاربران انتخاب‌شده باطل می‌شوند. مطمئن هستید؟', danger: true, confirmLabel: 'لغو دسترسی' }).then(function (ok) {
            if (ok) { bulkAction('revoke_devices'); }
          });
          return;
        }
        if (act === 'send') {
          // جلوگیری از بسته‌شدن فوری منوی باز‌شده توسط کلیک‌هندلر سراسری صفحه
          e.stopPropagation();
          return openSendMenu(btn);
        }
        bulkAction(act);
      });
    });
  }

  function openSendMenu(anchorBtn) {
    openRowMenu(anchorBtn, [
      { id: 'notif', label: 'نوتیفیکیشن', icon: 'bell', onClick: function () { openSendToUsersModal('notif', selectedUserObjects()); } },
      { id: 'dialog', label: 'دیالوگ ریموت', icon: 'message-plus', onClick: function () { openSendToUsersModal('dialog', selectedUserObjects()); } },
      { id: 'gift', label: 'کد هدیه VIP', icon: 'gift', onClick: function () { openSendToUsersModal('gift', selectedUserObjects()); } },
      { id: 'discount', label: 'کد تخفیف', icon: 'receipt', onClick: function () { openSendToUsersModal('discount', selectedUserObjects()); } },
    ]);
  }

  async function bulkAction(action, params) {
    const ids = Array.from(v.sel);
    try {
      await api('users', { method: 'PATCH', body: Object.assign({ action: action, ids: ids }, params || {}) });
      toast('عملیات با موفقیت روی ' + faDig(ids.length) + ' کاربر انجام شد.');
      v.sel.clear();
      await load();
    } catch (e) { /* toast shown */ }
  }

  function banDialog() {
    const m = openModal({
      title: 'مسدودسازی گروهی کاربران', icon: 'ban', iconTone: 't-rose',
      body: '<div class="field"><span class="label">دلیل مسدودسازی (اختیاری)</span><input class="input" name="reason" placeholder="مثلاً: نقض قوانین استفاده"></div>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn danger" data-act="ok">مسدودسازی ' + faDig(v.sel.size) + ' کاربر</button>',
    });
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const reason = String($('[name="reason"]', m.root).value || '').trim();
      m.close();
      await bulkAction('ban', { reason: reason });
    });
  }

  function vipDialog() {
    const m = openModal({
      title: 'اعطای اشتراک VIP گروهی', icon: 'crown', iconTone: 't-emerald',
      body: '<div class="field"><span class="label">مدت اشتراک (روز)</span><input class="input" name="days" type="number" dir="ltr" value="30" min="1" max="3650"><span class="hint">بین ۱ تا ۳۶۵۰ روز — برای همه ' + faDig(v.sel.size) + ' کاربر انتخابی اعمال می‌شود</span></div>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">اعطای VIP</button>',
    });
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const days = parseInt(String($('[name="days"]', m.root).value || '30'), 10);
      m.close();
      await bulkAction('grant_vip', { days: days });
    });
  }

  function rowMenuItems(u) {
    const items = [
      { id: 'detail', label: 'جزئیات کاربر', icon: 'eye', onClick: function () { showDetail(u.id); } },
      { id: 'days', label: 'مدیریت روزهای اشتراک...', icon: 'repeat', onClick: function () { openAdjustDaysModal([u]); } },
      { id: 'sendnot', label: 'ارسال نوتیفیکیشن به این کاربر', icon: 'bell', onClick: function () { openSendToUsersModal('notif', [u]); } },
      { id: 'senddlg', label: 'ارسال دیالوگ به این کاربر', icon: 'message-plus', onClick: function () { openSendToUsersModal('dialog', [u]); } },
      { id: 'sendgift', label: 'کد هدیه VIP اختصاصی', icon: 'gift', onClick: function () { openSendToUsersModal('gift', [u]); } },
      { id: 'senddisc', label: 'کد تخفیف اختصاصی', icon: 'receipt', onClick: function () { openSendToUsersModal('discount', [u]); } },
    ];
    if (u.status === 'banned') {
      items.push({ id: 'unban', label: 'رفع مسدودی', icon: 'undo', onClick: function () { singleAction({ action: 'unban', ids: [u.id] }); } });
    } else {
      items.push({ id: 'ban', label: 'مسدودسازی کاربر', icon: 'ban', onClick: function () {
        const mm = openModal({
          title: 'مسدودسازی کاربر', icon: 'ban', iconTone: 't-rose',
          body: '<p style="font-size:13px;margin:0 0 12px">' + esc(u.fullName || u.phone || 'کاربر') + '</p><div class="field"><span class="label">دلیل مسدودسازی (اختیاری)</span><input class="input" name="reason" placeholder="مثلاً: نقض قوانین استفاده"></div>',
          footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn danger" data-act="ok">مسدودسازی</button>',
        });
        $('[data-act="cancel"]', mm.root).addEventListener('click', mm.close);
        $('[data-act="ok"]', mm.root).addEventListener('click', async function () {
          const reason = String($('[name="reason"]', mm.root).value || '').trim();
          mm.close();
          await singleAction({ action: 'ban', ids: [u.id], reason: reason });
        });
      } });
    }
    items.push(
      { id: 'vip', label: 'اعطای اشتراک VIP...', icon: 'crown', onClick: function () {
        const mm = openModal({
          title: 'اعطای اشتراک VIP', icon: 'crown', iconTone: 't-emerald',
          body: '<p style="font-size:13px;margin:0 0 12px">' + esc(u.fullName || u.phone || 'کاربر') + '</p><div class="field"><span class="label">مدت اشتراک (روز)</span><input class="input" name="days" type="number" dir="ltr" value="30" min="1" max="3650"></div>',
          footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">اعطای VIP</button>',
        });
        $('[data-act="cancel"]', mm.root).addEventListener('click', mm.close);
        $('[data-act="ok"]', mm.root).addEventListener('click', async function () {
          const days = parseInt(String($('[name="days"]', mm.root).value || '30'), 10);
          mm.close();
          await singleAction({ action: 'grant_vip', ids: [u.id], days: days });
        });
      } },
      { id: 'devices', label: 'لغو دسترسی دستگاه‌ها', icon: 'smartphone', onClick: async function () {
        if (await confirmDialog({ message: 'همه دستگاه‌ها و توکن‌های ورود این کاربر باطل می‌شوند. مطمئن هستید؟', danger: true, confirmLabel: 'لغو دسترسی' })) {
          await singleAction({ action: 'revoke_devices', ids: [u.id] });
        }
      } },
      '-',
      { id: 'del', label: 'حذف کاربر', icon: 'trash', danger: true, onClick: async function () {
        if (await confirmDialog({ message: 'کاربر «' + (u.fullName || u.phone || u.id) + '» و تمام داده‌های وابسته حذف می‌شود. این عملیات بازگشت‌پذیر نیست.', danger: true, confirmLabel: 'حذف قطعی' })) {
          await singleAction({ action: 'delete', ids: [u.id] });
        }
      } }
    );
    return items;
  }

  async function singleAction(body) {
    try {
      await api('users', { method: 'PATCH', body: body });
      toast('عملیات با موفقیت انجام شد.');
      await load();
    } catch (e) { /* handled */ }
  }

  function renderRows() {
    const box = $('#usersTable');
    if (!v.data || !v.data.users.length) {
      box.innerHTML = emptyHtml('inbox', 'کاربری یافت نشد', 'با تغییر فیلترها یا عبارت جستجو دوباره تلاش کنید.');
      $('#usersPagination').innerHTML = '';
      return;
    }
    const allChecked = v.data.users.every(function (u) { return v.sel.has(u.id); });
    let rows = '';
    v.data.users.forEach(function (u) {
      const tone = (u.status === 'banned' || u.devicesRevoked) ? 'rose' : u.subscription.kind === 'vip' ? 'emerald' : u.subscription.kind === 'trial' ? 'amber' : 'violet';
      const uCode = String(u.guestCode || '');
      rows +=
        '<tr>' +
        '<td><input type="checkbox" class="checkbox row-sel" data-id="' + u.id + '"' + (v.sel.has(u.id) ? ' checked' : '') + '></td>' +
        '<td><div style="display:flex;align-items:center;gap:10px">' + avatar(u.fullName, tone) + '<div><div class="cell-main">' + esc(u.fullName || 'بی‌نام') + '</div><div class="cell-sub mono">' + (u.phone ? esc(u.phone) : (u.isGuest ? 'مهمان' : 'بدون شماره')) + '</div></div></div></td>' +
        '<td><div class="ucode-box">' + (uCode ? '<span class="mono ucode-val" dir="ltr">' + esc(uCode) + '</span><button type="button" class="copy-code" data-code="' + esc(uCode) + '" title="کپی کد یکتا" aria-label="کپی کد یکتا کاربر">' + ic('copy', 13) + '</button>' : '<span class="cell-sub">—</span>') + '</div></td>' +
        '<td>' + badge(authProviderLabel(u.authProvider), 'b-outline') + '</td>' +
        '<td>' + marketBadge(u.appMarket) + '</td>' +
        '<td>' + subBadge(u) + (u.subscription.expiresAt
        ? '<div class="cell-sub">' + subDaysLeftLine(u.subscription) + '</div>' +
          '<div class="cell-sub">شروع: ' + faDate(u.subscription.startsAt, false) + '</div>' +
          '<div class="cell-sub">پایان: ' + faDate(u.subscription.expiresAt, false) + '</div>'
        : '') + '</td>' +
        '<td>' + statusBadge(u.status) +
          (u.devicesRevoked
            ? '<div style="margin-top:4px">' + badge('دستگاه لغو دسترسی شده', 'b-rose') + '</div>'
            : (u.revokedDevicesCount > 0 ? '<div style="margin-top:4px">' + badge('لغو دسترسی (' + faDig(u.revokedDevicesCount) + ')', 'b-amber') + '</div>' : '')) +
          (u.status === 'banned' && u.banReason ? '<div class="cell-sub" style="color:var(--destructive)">' + esc(u.banReason) + '</div>' : '') + '</td>' +
        '<td>' + faDig(u.devicesCount) + (u.revokedDevicesCount > 0 ? '<div class="cell-sub" style="color:var(--destructive)">' + faDig(u.revokedDevicesCount) + ' لغو شده</div>' : '') + '</td>' +
        '<td>' + faDate(u.createdAt, false) + '</td>' +
        '<td><div class="td-actions"><div class="row-dd"><button type="button" class="row-dd-btn row-menu" aria-label="عملیات">' + ic('more', 16) + '</button></div></div></td>' +
        '</tr>';
    });
    box.innerHTML =
      '<div class="table-wrap"><table class="table"><thead><tr>' +
      '<th style="width:36px"><input type="checkbox" class="checkbox" id="selAll"' + (allChecked ? ' checked' : '') + '></th>' +
      '<th>کاربر</th><th>کد یکتا</th><th>روش ورود</th><th>مارکت</th><th>اشتراک</th><th>وضعیت</th><th>دستگاه‌ها</th><th>عضویت</th><th></th>' +
      '</tr></thead><tbody>' + rows + '</tbody></table></div>';

    bindCopyCodeButtons(box);

    $('#selAll').addEventListener('change', function () {
      const checked = this.checked;
      v.data.users.forEach(function (u) { if (checked) { v.sel.add(u.id); } else { v.sel.delete(u.id); } });
      renderRows(); renderBulk();
    });
    $$('.row-sel').forEach(function (cb) {
      cb.addEventListener('change', function () {
        const id = parseInt(cb.getAttribute('data-id'), 10);
        if (cb.checked) { v.sel.add(id); } else { v.sel.delete(id); }
        renderRows(); renderBulk();
      });
    });
    $$('.row-menu').forEach(function (btn, idx) {
      btn.addEventListener('click', function (e) {
        e.stopPropagation();
        openRowMenu(btn, rowMenuItems(v.data.users[idx]));
      });
    });
  }

  async function load() {
    try {
      v.data = await api('users?tab=' + encodeURIComponent(v.tab) + '&market=' + encodeURIComponent(v.market) + '&q=' + encodeURIComponent(v.q) + '&page=' + v.page);
      renderTabs(); renderRows(); renderBulk();
      const pg = $('#usersPagination');
      if (v.data.totalPages > 1) {
        pg.innerHTML = paginationHtml(v.data.page, v.data.totalPages, v.data.total, 'کاربر');
        bindPagination(pg, function (p) { v.page = p; load(); });
      } else { pg.innerHTML = ''; }
    } catch (e) { /* handled */ }
  }

  async function showDetail(id) {
    let d;
    try { d = await api('users/' + id); } catch (e) { return; }
    const u = d.user;
    const overlay = document.createElement('div');
    overlay.className = 'sheet-overlay';
    const sheet = document.createElement('div');
    sheet.className = 'sheet';
    sheet.innerHTML =
      '<div class="sheet-head">' + avatar(u.fullName, 'emerald') +
      '<div style="flex:1;min-width:0"><div style="font-weight:800;font-size:15px">' + esc(u.fullName || 'بی‌نام') + '</div>' +
      '<div style="display:flex;gap:6px;margin-top:6px;flex-wrap:wrap">' + statusBadge(u.status) + (u.devicesRevoked ? badge('دستگاه لغو دسترسی شده', 'b-rose') : (u.revokedDevicesCount > 0 ? badge(faDig(u.revokedDevicesCount) + ' دستگاه لغو‌شده', 'b-amber') : '')) + marketBadge(u.appMarket) + subBadge(u) + '</div></div>' +
      '<button type="button" class="icon-btn sheet-close" aria-label="بستن">' + ic('x', 16) + '</button></div>' +
      '<div class="kv-grid">' +
      '<div class="kv"><div class="k">شماره موبایل</div><div class="v mono">' + esc(u.phone || '—') + '</div></div>' +
      '<div class="kv"><div class="k">ایمیل</div><div class="v mono">' + esc(u.email || '—') + '</div></div>' +
      '<div class="kv"><div class="k">روش ورود</div><div class="v">' + esc(authProviderLabel(u.authProvider)) + '</div></div>' +
      '<div class="kv"><div class="k">مارکت</div><div class="v">' + esc(MARKETS[u.appMarket] || u.appMarket) + '</div></div>' +
      '<div class="kv"><div class="k">تاریخ عضویت</div><div class="v">' + faDate(u.createdAt, true) + '</div></div>' +
      '<div class="kv"><div class="k">آخرین ورود</div><div class="v">' + faDate(u.lastLoginAt, false) + '</div></div>' +
      '<div class="kv"><div class="k">کد یکتا</div><div class="v"><div class="ucode-box">' + (u.guestCode ? '<span class="mono ucode-val" dir="ltr">' + esc(u.guestCode) + '</span><button type="button" class="copy-code" data-code="' + esc(u.guestCode) + '" title="کپی کد یکتا" aria-label="کپی کد یکتا کاربر">' + ic('copy', 13) + '</button>' : '<span style="color:var(--muted-fg)">—</span>') + '</div></div></div>' +
      '<div class="kv"><div class="k">دلیل مسدودی</div><div class="v">' + esc(u.banReason || '—') + '</div></div>' +
      '</div>' +
      '<div class="card" style="margin-top:14px;padding:16px"><div class="card-head"><span class="card-ico t-sky">' + ic('smartphone', 17) + '</span><h3 class="card-title">دستگاه‌ها</h3>' + (u.devicesRevoked ? badge('دستگاه لغو دسترسی شده', 'b-rose') : '') + '</div>' +
      (u.devicesRevoked ? '<div class="warn-box" style="margin-bottom:10px;border-color:var(--destructive);color:var(--destructive)">دسترسی همه دستگاه‌های این کاربر توسط مدیر لغو شده است.</div>' : '') +
      (d.devices.length ? d.devices.map(function (dv) {
        return '<div class="list-row"><div class="grow"><div class="name" style="font-size:12.5px">' + esc(dv.deviceName) + '</div>' +
          '<div class="sub">v' + esc(dv.appVersion || '—') + ' • ' + esc(MARKETS[dv.appMarket] || dv.appMarket) + ' • آخرین فعالیت: ' + faRelative(dv.lastSeenAt) + '</div></div>' +
          (dv.isRevoked ? badge('لغو دسترسی شده', 'b-rose') : badge('فعال', 'b-emerald')) + '</div>';
      }).join('') : '<p style="font-size:12.5px;color:var(--muted-fg);margin:0">دستگاهی ثبت نشده است.</p>') + '</div>' +
      '<div class="card" style="margin-top:14px;padding:16px"><div class="card-head"><span class="card-ico t-violet">' + ic('repeat', 17) + '</span><h3 class="card-title">اشتراک‌ها</h3></div>' +
      (d.subscriptions.length ? d.subscriptions.map(function (s) {
        return '<div class="list-row"><div class="grow"><div class="name" style="font-size:12.5px">' + esc(planLabel(s.planCode) || s.planCode) + '</div>' +
          '<div class="sub">از ' + faDate(s.startsAt, false) + ' تا ' + faDate(s.expiresAt, false) + '</div>' +
          (s.note ? '<div class="sub" style="color:var(--muted-fg)">یادداشت: ' + esc(s.note) + '</div>' : '') + '</div>' +
          badge(SUB_SOURCES[s.source] || esc(s.source), 'b-teal') + (s.viaDevice ? badge('از طریق دستگاه', 'b-sky') : '') + (s.status === 'active' ? badge('فعال', 'b-emerald') : badge('پایان‌یافته', 'b-secondary')) + '</div>';
      }).join('') : '<p style="font-size:12.5px;color:var(--muted-fg);margin:0">اشتراکی ثبت نشده است.</p>') + '</div>' +
      '<div class="card" style="margin-top:14px;padding:16px"><div class="card-head"><span class="card-ico t-amber">' + ic('clipboard', 17) + '</span><h3 class="card-title">تاریخچه تغییرات اشتراک</h3></div>' +
      ((d.adjustments && d.adjustments.length) ? d.adjustments.map(function (a) {
        return '<div class="list-row"><div class="grow"><div class="name" style="font-size:12.5px">' + (a.deltaDays > 0 ? '+' : '') + faDig(a.deltaDays) + ' روز ' + (a.deltaDays > 0 ? 'افزایش' : 'کاهش') + '</div>' +
          '<div class="sub">' + faDate(a.createdAt, true) + ' • مدیر: ' + esc(a.adminUsername) + (a.note ? ' • یادداشت: ' + esc(a.note) : '') + '</div></div>' +
          badge(a.deltaDays > 0 ? 'افزایش' : 'کاهش', a.deltaDays > 0 ? 'b-emerald' : 'b-rose') + '</div>';
      }).join('') : '<p style="font-size:12.5px;color:var(--muted-fg);margin:0">تغییری توسط مدیر ثبت نشده است.</p>') + '</div>' +
      '<div class="card" style="margin-top:14px;padding:16px"><div class="card-head"><span class="card-ico t-amber">' + ic('shopping-bag', 17) + '</span><h3 class="card-title">خریدها</h3></div>' +
      (d.purchases.length ? d.purchases.map(function (p) {
        return '<div class="list-row"><div class="grow"><div class="name mono" style="font-size:12.5px">' + esc(p.bazaarSku) + '</div>' +
          '<div class="sub">' + faDate(p.createdAt, false) + '</div></div>' +
          '<div style="font-weight:700;font-size:12.5px">' + faToman(p.amountToman) + '</div>' + (p.viaDevice ? badge('از طریق دستگاه', 'b-sky') : '') + verifBadge(p.verificationStatus) + '</div>';
      }).join('') : '<p style="font-size:12.5px;color:var(--muted-fg);margin:0">خریدی ثبت نشده است.</p>') + '</div>';
    document.body.appendChild(overlay);
    document.body.appendChild(sheet);
    bindCopyCodeButtons(sheet);
    const close = function () { document.body.removeChild(overlay); document.body.removeChild(sheet); };
    overlay.addEventListener('click', close);
    $('.sheet-close', sheet).addEventListener('click', close);
  }

  $('#usersAdd').addEventListener('click', function () {
    const m = openModal({
      title: 'افزودن کاربر', icon: 'user-plus',
      body: '<form id="createUserForm"><div class="form-grid">' +
        inputField('نام کامل', 'fullName', { placeholder: 'مثلاً: سارا محمدی', required: true }) +
        inputField('شماره موبایل', 'phone', { ltr: true, placeholder: '09xxxxxxxxx', hint: 'برای ورود از اپ لازم است' }) +
        inputField('رمز عبور', 'password', { type: 'password', ltr: true, placeholder: 'حداقل ۶ کاراکتر', hint: 'با شماره موبایل + رمز از اپ وارد می‌شود (اختیاری)' }) +
        inputField('ایمیل (اختیاری)', 'email', { ltr: true, placeholder: 'name@example.com' }) +
        selectField2('مارکت', 'appMarket', [['bazaar', 'کافه‌بازار'], ['myket', 'مایکت'], ['direct', 'مستقیم']], 'bazaar') +
        '</div></form>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">' + ic('check', 15) + 'ثبت کاربر</button>',
    });
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const f = $('#createUserForm', m.root);
      const fullName = String(f.fullName.value || '').trim();
      if (!fullName) { toast('نام کامل الزامی است.', 'error'); return; }
      const password = String(f.password.value || '').trim();
      const phone = String(f.phone.value || '').trim();
      if (password && !phone) { toast('برای تعیین رمز عبور، شماره موبایل الزامی است.', 'error'); return; }
      if (password && password.length < 6) { toast('رمز عبور باید حداقل ۶ کاراکتر باشد.', 'error'); return; }
      try {
        await api('users', { method: 'POST', body: { fullName: fullName, phone: phone, password: password, email: String(f.email.value || '').trim(), appMarket: f.appMarket.value } });
        m.close();
        toast(phone && password ? 'کاربر با شماره موبایل و رمز عبور ثبت شد؛ از اپ با «ورود» وارد می‌شود.' : 'کاربر با موفقیت ثبت شد.');
        load();
      } catch (e) { /* handled */ }
    });
  });

  $('#usersCsv').addEventListener('click', function () {
    if (!v.data || !v.data.users.length) { toast('داده‌ای برای خروجی وجود ندارد.', 'error'); return; }
    const headers = ['شناسه', 'نام', 'کد یکتا', 'شماره', 'ایمیل', 'روش ورود', 'مارکت', 'وضعیت اشتراک', 'نوع اشتراک', 'شروع', 'انقضا', 'وضعیت', 'تاریخ عضویت'];
    const lines = [headers.join(',')];
    v.data.users.forEach(function (u) {
      lines.push([u.id, u.fullName, u.guestCode || '', u.phone, u.email, u.authProvider, u.appMarket, u.subscription.kind, SUB_SOURCE_LABELS[u.subscription.source] || u.subscription.source || '', u.subscription.startsAt || '', u.subscription.expiresAt || '', u.status, u.createdAt]
        .map(function (x) { return '"' + String(x === null || x === undefined ? '' : x).replace(/"/g, '""') + '"'; }).join(','));
    });
    const blob = new Blob(['\uFEFF' + lines.join('\n')], { type: 'text/csv;charset=utf-8' });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = 'users-page-' + v.page + '.csv';
    a.click();
    toast('فایل CSV دانلود شد.');
  });

  $('#usersQ').addEventListener('input', function () {
    clearTimeout(v.timer);
    v.timer = setTimeout(function () { v.q = String($('#usersQ').value || '').trim(); v.page = 1; load(); }, 400);
  });
  $('#usersMarket').addEventListener('change', function () { v.market = this.value; v.page = 1; load(); });

  renderTabs();
  await load();
};

/* ---------------- plans ---------------- */

views.plans = async function (root) {
  const v = { original: [], plans: [], bazaar: null, myket: null, bazaarStatus: null, myketStatus: null, sel: new Set() };

  root.innerHTML =
    pageHead('پلن‌ها و مارکت‌ها', 'پلن‌های اشتراک و اتصال هم‌زمان کافه‌بازار و مایکت را مدیریت کنید.',
      '<button type="button" class="btn outline" id="planAdd">' + ic('plus', 15) + 'افزودن پلن</button>' +
      '<button type="button" class="btn primary" id="planSaveAll">' + ic('save', 15) + 'ذخیره همه تغییرات</button>') +
    '<div id="plansBulk"></div>' +
    '<div id="plansGrid" style="margin-top:16px">' +
      '<div class="plan-grid">' + new Array(4).fill('<div class="plan-card"><div class="skeleton" style="height:380px;border-radius:0"></div></div>').join('') + '</div>' +
    '</div>' +
    '<div id="bazaarBox" style="margin-top:16px"></div>' +
    '<div id="myketBox" style="margin-top:16px"></div>';

  function dirtyCount() {
    return v.plans.filter(function (p, i) { return JSON.stringify(planDto(p)) !== JSON.stringify(planDto(v.original[i])); }).length;
  }
  function planDto(p) {
    return { code: p.code, titleFa: p.titleFa, subtitleFa: p.subtitleFa, durationDays: p.durationDays, bazaarSku: p.bazaarSku, basePriceToman: p.basePriceToman, discountPercent: p.discountPercent, badgeText: p.badgeText, features: p.features, targetMarket: p.targetMarket, isFeatured: p.isFeatured, isActive: p.isActive, sortOrder: p.sortOrder };
  }
  function updateSaveBtn() {
    const n = dirtyCount();
    const b = $('#planSaveAll');
    b.disabled = n === 0;
    b.innerHTML = ic('save', 15) + 'ذخیره همه تغییرات' + (n ? ' <span class="dirty-pill">' + faDig(n) + '</span>' : '');
  }

  function renderBulk() {
    const box = $('#plansBulk');
    if (!v.sel.size) { box.innerHTML = ''; return; }
    box.innerHTML =
      '<div class="bulk-bar"><span class="bulk-info">' + faDig(v.sel.size) + ' پلن انتخاب شده</span>' +
      '<button type="button" class="btn ghost sm" data-b="clear">لغو انتخاب</button><span class="bulk-spacer"></span>' +
      '<button type="button" class="btn outline sm" data-b="on">' + ic('power', 14) + 'فعال‌سازی</button>' +
      '<button type="button" class="btn outline sm" data-b="off">' + ic('power', 14) + 'غیرفعال‌سازی</button>' +
      '<button type="button" class="btn danger-outline sm" data-b="del">' + ic('trash', 14) + 'حذف انتخاب‌شده‌ها</button></div>';
    $$('[data-b]', box).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const act = btn.getAttribute('data-b');
        if (act === 'clear') { v.sel.clear(); renderBulk(); renderCards(); return; }
        const ids = Array.from(v.sel);
        try {
          if (act === 'del') {
            if (!(await confirmDialog({ message: 'پلن‌های انتخاب‌شده حذف شوند؟', danger: true, confirmLabel: 'حذف پلن‌ها' }))) { return; }
            await api('plans', { method: 'DELETE', body: { ids: ids } });
          } else {
            await api('plans', { method: 'PATCH', body: { ids: ids, isActive: act === 'on' } });
          }
          toast('عملیات انجام شد.');
          v.sel.clear();
          await load();
        } catch (e) { /* handled */ }
      });
    });
  }

  function renderCards() {
    const allPlansSel = v.plans.length && v.plans.every(function (p) { return v.sel.has(p.id); });
    $('#plansGrid').innerHTML =
      '<div style="display:flex;align-items:center;gap:10px;margin-bottom:12px"><label style="display:flex;align-items:center;gap:8px;cursor:pointer;font-size:12.5px"><input type="checkbox" class="checkbox" id="plansAll"' + (allPlansSel ? ' checked' : '') + '>انتخاب همه پلن‌ها</label><span style="font-size:12px;color:var(--muted-fg)">' + faDig(v.plans.length) + ' پلن</span></div>' +
      '<div class="plan-grid">' + v.plans.map(function (p, i) {
      const dirty = JSON.stringify(planDto(p)) !== JSON.stringify(planDto(v.original[i]));
      return '<div class="plan-card' + (p.isFeatured ? ' featured' : '') + '">' +
        (p.isFeatured ? '<div class="plan-ribbon">⭐ پلن پیشنهادی</div>' : '') +
        '<div class="plan-head">' +
          '<input type="checkbox" class="checkbox plan-sel" data-id="' + p.id + '"' + (v.sel.has(p.id) ? ' checked' : '') + '>' +
          '<span class="plan-code">' + esc(p.code) + '</span>' +
          (dirty ? '<span class="dirty-pill">ویرایش‌شده</span>' : '') +
          '<span style="flex:1"></span>' +
          '<button type="button" class="row-btn plan-star" data-i="' + i + '" title="پلن پیشنهادی">' + ic('star', 15) + '</button>' +
          '<button type="button" class="row-btn danger plan-del" data-i="' + i + '" title="حذف">' + ic('trash', 15) + '</button>' +
        '</div>' +
        '<div class="plan-body">' +
          '<div class="field"><span class="label">عنوان پلن</span><input class="input plan-f" data-i="' + i + '" data-k="titleFa" value="' + esc(p.titleFa) + '"></div>' +
          '<div class="field"><span class="label">زیرعنوان</span><input class="input plan-f" data-i="' + i + '" data-k="subtitleFa" value="' + esc(p.subtitleFa) + '"></div>' +
          '<div class="form-grid" style="gap:8px">' +
            '<div class="field"><span class="label">مدت (روز)</span><input class="input plan-f" type="number" dir="ltr" min="1" data-i="' + i + '" data-k="durationDays" value="' + esc(p.durationDays) + '"></div>' +
            '<div class="field"><span class="label">SKU مارکت (بازار/مایکت)</span><input class="input plan-f mono" dir="ltr" data-i="' + i + '" data-k="bazaarSku" value="' + esc(p.bazaarSku) + '" placeholder="separe_vip_1m"></div>' +
            '<div class="field"><span class="label">قیمت پایه (تومان)</span><input class="input plan-f" type="number" dir="ltr" min="0" data-i="' + i + '" data-k="basePriceToman" value="' + esc(p.basePriceToman) + '"></div>' +
            '<div class="field"><span class="label">درصد تخفیف</span><input class="input plan-f" type="number" dir="ltr" min="0" max="100" data-i="' + i + '" data-k="discountPercent" value="' + esc(p.discountPercent) + '"></div>' +
          '</div>' +
          '<div class="final-price-box"><span>قیمت نهایی</span><b class="plan-final" data-i="' + i + '">' + faToman(Math.round(p.basePriceToman * (100 - p.discountPercent) / 100)) + '</b></div>' +
          '<div class="form-grid" style="gap:8px">' +
            '<div class="field"><span class="label">نشان (Badge)</span><input class="input plan-f" data-i="' + i + '" data-k="badgeText" value="' + esc(p.badgeText) + '" placeholder="مثلاً پرفروش‌ترین"></div>' +
            '<div class="field"><span class="label">مارکت هدف</span><select class="select plan-f" data-i="' + i + '" data-k="targetMarket">' + optList([['all', 'همه مارکت‌ها'], ['bazaar', 'فقط کافه‌بازار'], ['myket', 'فقط مایکت'], ['direct', 'مستقیم']], p.targetMarket || 'all') + '</select></div>' +
          '</div>' +
          '<div class="field"><span class="label">ویژگی‌ها</span><div class="chips">' +
            p.features.map(function (ft, fi) {
              return '<span class="chip">' + esc(ft) + '<button type="button" class="feat-x" data-i="' + i + '" data-fi="' + fi + '">' + ic('x', 12) + '</button></span>';
            }).join('') +
            '</div><input class="input plan-feat-add" data-i="' + i + '" placeholder="ویژگی جدید + Enter" style="margin-top:6px"></div>' +
        '</div>' +
        '<div class="plan-foot"><label style="display:flex;align-items:center;gap:8px;cursor:pointer"><input type="checkbox" class="switch plan-f" data-i="' + i + '" data-k="isActive"' + (p.isActive ? ' checked' : '') + '>فعال</label>' +
        '<span>مشترکین فعال: ' + faDig(p.subscribersCount) + '</span></div>' +
      '</div>';
    }).join('') + '</div>';

    const plansAll = $('#plansAll');
    if (plansAll) {
      plansAll.addEventListener('change', function () {
        v.plans.forEach(function (p) { if (plansAll.checked) { v.sel.add(p.id); } else { v.sel.delete(p.id); } });
        renderBulk(); renderCards();
      });
    }
    $$('.plan-sel').forEach(function (cb) {
      cb.addEventListener('change', function () {
        const id = parseInt(cb.getAttribute('data-id'), 10);
        if (cb.checked) { v.sel.add(id); } else { v.sel.delete(id); }
        renderBulk();
      });
    });
    $$('.plan-f').forEach(function (inp) {
      const handler = function () {
        const i = parseInt(inp.getAttribute('data-i'), 10);
        const k = inp.getAttribute('data-k');
        if (k === 'isActive') { v.plans[i][k] = inp.checked; }
        else if (k === 'durationDays' || k === 'basePriceToman' || k === 'discountPercent') { v.plans[i][k] = parseInt(String(inp.value || '0'), 10) || 0; }
        else { v.plans[i][k] = String(inp.value || ''); }
        if (k === 'basePriceToman' || k === 'discountPercent') {
          const el = $$('.plan-final')[i];
          if (el) { el.textContent = faToman(Math.round(v.plans[i].basePriceToman * (100 - v.plans[i].discountPercent) / 100)); }
        }
        updateSaveBtn();
      };
      inp.addEventListener('input', handler);
      if (inp.tagName === 'SELECT' || inp.type === 'checkbox') {
        inp.addEventListener('change', handler);
      }
    });
    $$('.plan-star').forEach(function (btn) {
      btn.addEventListener('click', function () {
        const i = parseInt(btn.getAttribute('data-i'), 10);
        v.plans.forEach(function (pp, j) { pp.isFeatured = (j === i) ? !pp.isFeatured : false; });
        renderCards(); updateSaveBtn();
      });
    });
    $$('.plan-del').forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const i = parseInt(btn.getAttribute('data-i'), 10);
        const p = v.plans[i];
        if (!(await confirmDialog({ message: 'پلن «' + p.code + '» حذف شود؟', danger: true, confirmLabel: 'حذف پلن' }))) { return; }
        try {
          await api('plans', { method: 'DELETE', body: { ids: [p.id] } });
          toast('پلن حذف شد.');
          await load();
        } catch (e) { /* handled */ }
      });
    });
    $$('.feat-x').forEach(function (btn) {
      btn.addEventListener('click', function () {
        const i = parseInt(btn.getAttribute('data-i'), 10);
        const fi = parseInt(btn.getAttribute('data-fi'), 10);
        v.plans[i].features.splice(fi, 1);
        renderCards(); updateSaveBtn();
      });
    });
    $$('.plan-feat-add').forEach(function (inp) {
      inp.addEventListener('keydown', function (e) {
        if (e.key === 'Enter') {
          e.preventDefault();
          const i = parseInt(inp.getAttribute('data-i'), 10);
          const val = String(inp.value || '').trim();
          if (val) { v.plans[i].features.push(val); renderCards(); updateSaveBtn(); }
        }
      });
    });
  }

  function cleanCred(val) {
    return String(val || '')
      .replace(/[\s\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF\u00A0]+/g, '')
      .replace(/^["'`]+|["'`]+$/g, '');
  }

  function renderBazaar() {
    const b = v.bazaar || {};
    const st = v.bazaarStatus || {};
    const status = st.status || {};
    const chip = function (ok, label) { return badge(ok ? label + ' ✓' : label + ' ✗', ok ? 'b-emerald' : 'b-secondary'); };
    $('#bazaarBox').innerHTML =
      '<div class="card">' +
      '<div class="card-head"><span class="card-ico t-emerald">' + ic('store', 18) + '</span><div class="grow"><h3 class="card-title">اتصال کافه‌بازار (API پرداخت v2)</h3><p class="card-sub">تایید سرورساید خریدها و اشتراک‌ها با توکن پیشخان بازار</p></div>' +
      (b.configured ? badge('پیکربندی‌شده', 'b-emerald') : badge('ناقص', 'b-amber')) + '</div>' +

      '<div class="warn-box" style="margin-bottom:12px"><strong>نحوه دریافت توکن پیشخان بازار:</strong>' +
      '<ol style="margin:8px 18px 0 0;padding:0">' +
      '<li>وارد <b>پیشخان بازار</b> (pishkhan.cafebazaar.ir) شوید و روی <b>برنامهٔ خود</b> کلیک کنید.</li>' +
      '<li>از منوی سمت راست، روی <b>«API پیشخان بازار»</b> کلیک کنید و با <b>«دریافت توکن جدید»</b> برای برنامهٔ خود توکن بگیرید.</li>' +
      '<li>توکن را در کادر <b>«توکن API پیشخان بازار»</b> همین صفحه وارد کرده و «ذخیره تنظیمات» را بزنید.</li>' +
      '</ol>' +
      '<div style="margin-top:8px;font-size:12px;color:var(--muted-fg)">نکته: هر توکن مختص همان برنامه است و در صورت استفاده از <b>کارپرداز</b>، توکن باید از حساب <b>ناشر</b> دریافت شود.</div></div>' +

      '<div class="form-grid">' +
      inputField('توکن API پیشخان بازار', 'pishkhanSecret', { ltr: true, value: b.pishkhanSecret || '', placeholder: 'CAFEBAZAAR-PISHKHAN-API-SECRET', hint: 'پیشخان بازار ← برنامهٔ شما ← API پیشخان بازار ← دریافت توکن جدید' }) +
      inputField('نام پکیج', 'packageName', { ltr: true, value: b.packageName, placeholder: 'com.AMessage.apktak' }) +
      inputField('کلید JWT تخفیف پویا (اختیاری)', 'dynamicDiscountKey', { ltr: true, value: b.dynamicDiscountKey || '', placeholder: 'کلید تخفیف پویا از پیشخان بازار', hint: 'اگر تنظیم شود، تخفیف پلن‌ها هنگام پرداخت واقعاً در درگاه کافه‌بازار اعمال می‌شود — پیشخان بازار ← برنامهٔ شما ← تخفیف پویا' }) +
      '</div>' +

      '<div class="bulk-bar" style="margin-bottom:12px;flex-wrap:wrap">' +
      chip(!!status.has_pishkhan_secret, 'توکن پیشخان') +
      chip(!!b.dynamicDiscountKey, 'تخفیف پویا') +
      '</div>' +
      '<div class="modal-foot">' +
      '<button type="button" class="btn primary" id="bazaarSave">' + ic('save', 15) + 'ذخیره تنظیمات</button>' +
      '<button type="button" class="btn outline" id="bazaarTest">' + ic('zap', 15) + 'تست اتصال</button>' +
      '</div>' +
      '</div>';

    const g = function (k) { const el = $('[name="' + k + '"]', $('#bazaarBox')); return el ? String(el.value || '').trim() : ''; };

    $('#bazaarSave').addEventListener('click', async function () {
      try {
        await api('bazaar', {
          method: 'POST',
          body: {
            action: 'save_config',
            pishkhanSecret: cleanCred(g('pishkhanSecret')),
            packageName: g('packageName'),
            dynamicDiscountKey: cleanCred(g('dynamicDiscountKey'))
          }
        });
        toast('تنظیمات کافه‌بازار ذخیره شد.');
        await load();
      } catch (e) { /* handled */ }
    });
    $('#bazaarTest').addEventListener('click', async function () {
      const btn = $('#bazaarTest');
      btn.disabled = true;
      try {
        const res = await api('bazaar', { method: 'POST', body: { action: 'test' } });
        toast(res.message || 'اتصال به کافه‌بازار موفق است.', 'success');
        await load();
      } catch (e) { /* handled */ } finally { btn.disabled = false; }
    });
  }

  function renderMyket() {
    const mk = v.myket || {};
    const st = v.myketStatus || {};
    const status = st.status || {};
    const chip = function (ok, label) { return badge(ok ? label + ' ✓' : label + ' ✗', ok ? 'b-emerald' : 'b-secondary'); };
    $('#myketBox').innerHTML =
      '<div class="card">' +
      '<div class="card-head"><span class="card-ico t-amber">' + ic('store', 18) + '</span><div class="grow"><h3 class="card-title">اتصال مایکت (Myket Developer API v2)</h3><p class="card-sub">تایید سرورساید خریدها و اشتراک‌های سورس AndroidMyket با Access Token مایکت</p></div>' +
      (mk.configured ? badge('پیکربندی‌شده', 'b-emerald') : badge('ناقص', 'b-amber')) + '</div>' +

      '<div class="warn-box" style="margin-bottom:12px"><strong>نحوه دریافت Access Token مایکت:</strong>' +
      '<ol style="margin:8px 18px 0 0;padding:0">' +
      '<li>وارد <b>پنل توسعه‌دهندگان مایکت</b> (myket.ir/panel) شوید و وارد صفحهٔ برنامه خود شوید.</li>' +
      '<li>از بخش <b>پرداخت درون‌برنامه‌ای / کلیدهای API</b>، مقدار <b>Access Token (X-Access-Token)</b> را کپی کنید. (توجه: <b>RSA Public Key</b> را در تنظیمات اندروید <code>AndroidMyket/.env</code> قرار دهید و <b>Access Token</b> را اینجا وارد کنید.)</li>' +
      '<li>توکن و نام پکیج را ذخیره کرده و با دکمه «تست اتصال مایکت» ارتباط سرور را آزمایش کنید.</li>' +
      '</ol>' +
      '<div style="margin-top:8px;font-size:12px;color:var(--muted-fg)">نکته: شناسه‌های SKU در هر دو مارکت کافه‌بازار و مایکت می‌توانند یکسان باشند (مثلاً <code>separe_vip_1m</code>) تا هر دو نسخه از همین پنل پلن مشترک استفاده کنند.</div></div>' +

      '<div class="form-grid">' +
      inputField('توکن دسترسی مایکت (X-Access-Token)', 'myketAccessToken', { ltr: true, value: mk.accessToken || '', placeholder: 'MYKET-DEVELOPER-ACCESS-TOKEN', hint: 'پنل مایکت ← برنامه ← پرداخت درون‌برنامه‌ای / API ← Access Token' }) +
      inputField('نام پکیج مایکت', 'myketPackageName', { ltr: true, value: mk.packageName || '', placeholder: 'com.AMessage.apktak' }) +
      '</div>' +

      '<div class="bulk-bar" style="margin-bottom:12px;flex-wrap:wrap">' +
      chip(!!(status.has_access_token || mk.accessToken), 'Access Token مایکت') +
      chip(!!(status.package_name || mk.packageName), 'Package Name') +
      '</div>' +
      '<div class="modal-foot">' +
      '<button type="button" class="btn primary" id="myketSave">' + ic('save', 15) + 'ذخیره تنظیمات مایکت</button>' +
      '<button type="button" class="btn outline" id="myketTest">' + ic('zap', 15) + 'تست اتصال مایکت</button>' +
      '</div>' +
      '</div>';

    const gm = function (k) { const el = $('[name="' + k + '"]', $('#myketBox')); return el ? String(el.value || '').trim() : ''; };

    $('#myketSave').addEventListener('click', async function () {
      try {
        await api('myket', {
          method: 'POST',
          body: {
            action: 'save_config',
            accessToken: cleanCred(gm('myketAccessToken')),
            packageName: gm('myketPackageName')
          }
        });
        toast('تنظیمات مایکت ذخیره شد.');
        await load();
      } catch (e) { /* handled */ }
    });
    $('#myketTest').addEventListener('click', async function () {
      const btn = $('#myketTest');
      btn.disabled = true;
      try {
        const res = await api('myket', { method: 'POST', body: { action: 'test' } });
        toast(res.message || 'اتصال به مایکت موفق است.', 'success');
        await load();
      } catch (e) { /* handled */ } finally { btn.disabled = false; }
    });

    const appCfgNotice = document.createElement('div');
    appCfgNotice.className = 'card';
    appCfgNotice.style.marginTop = '16px';
    appCfgNotice.innerHTML =
      '<div class="card-head" style="margin-bottom:0">' +
      '<span class="card-ico t-sky">' + ic('smartphone', 18) + '</span>' +
      '<div class="grow"><h3 class="card-title">مقادیر اتصال هر دو سورس اندروید (کافه‌بازار و AndroidMyket)</h3>' +
      '<p class="card-sub">مقادیر BACKEND_BASE_URL و BACKEND_HMAC_SECRET برای هر دو سورس یکسان هستند و در بخش «تنظیمات و لاگ‌ها» آماده کپی قرار دارند.</p></div>' +
      '<button type="button" class="btn outline sm" id="goToAndroidCfg">' + ic('settings', 15) + 'مشاهده و کپی در تنظیمات</button>' +
      '</div>';
    $('#myketBox').appendChild(appCfgNotice);
    $('#goToAndroidCfg').addEventListener('click', function () { navigate('settings'); });
  }

  async function load() {
    const d = await api('plans');
    v.original = JSON.parse(JSON.stringify(d.plans));
    v.plans = d.plans;
    v.bazaar = d.bazaar;
    v.myket = d.myket || {};
    try {
      v.bazaarStatus = await api('bazaar', { silent: true });
    } catch (e) {
      v.bazaarStatus = { status: null };
    }
    try {
      v.myketStatus = await api('myket', { silent: true });
    } catch (e) {
      v.myketStatus = { status: null };
    }
    renderCards(); renderBulk(); renderBazaar(); renderMyket(); updateSaveBtn();
  }

  $('#planSaveAll').addEventListener('click', async function () {
    try {
      await api('plans', { method: 'PUT', body: { plans: v.plans } });
      toast('تمام تغییرات پلن‌ها ذخیره شد.');
      await load();
    } catch (e) { /* handled */ }
  });

  $('#planAdd').addEventListener('click', function () {
    const m = openModal({
      title: 'افزودن پلن جدید', icon: 'plus',
      body: '<form id="planCreateForm"><div class="form-grid">' +
        inputField('کد پلن', 'code', { ltr: true, required: true, placeholder: 'sub_2m', hint: 'فقط حروف کوچک لاتین، عدد، خط تیره و زیرخط' }) +
        inputField('عنوان پلن', 'titleFa', { required: true, placeholder: 'اشتراک دو ماهه' }) +
        inputField('مدت (روز)', 'durationDays', { ltr: true, type: 'number', value: '60', min: 1 }) +
        inputField('SKU مارکت (بازار / مایکت)', 'bazaarSku', { ltr: true, placeholder: 'separe_vip_2m' }) +
        inputField('قیمت پایه (تومان)', 'basePriceToman', { ltr: true, type: 'number', value: '0', min: 0 }) +
        inputField('درصد تخفیف', 'discountPercent', { ltr: true, type: 'number', value: '0', min: 0, max: 100 }) +
        selectField2('مارکت هدف', 'targetMarket', [['all', 'همه مارکت‌ها'], ['bazaar', 'فقط کافه‌بازار'], ['myket', 'فقط مایکت'], ['direct', 'مستقیم']], 'all') +
        '</div></form>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">ایجاد پلن</button>',
    });
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const f = $('#planCreateForm', m.root);
      try {
        await api('plans', { method: 'POST', body: { code: f.code.value, titleFa: f.titleFa.value, durationDays: parseInt(f.durationDays.value, 10) || 30, bazaarSku: f.bazaarSku.value, basePriceToman: parseInt(f.basePriceToman.value, 10) || 0, discountPercent: parseInt(f.discountPercent.value, 10) || 0, targetMarket: f.targetMarket.value } });
        m.close();
        toast('پلن ایجاد شد.');
        load();
      } catch (e) { /* handled */ }
    });
  });

  await load();
};

/* ---------------- discounts ---------------- */

views.discounts = async function (root) {
  const v = { q: '', market: '', page: 1, data: null, sel: new Set(), timer: null };

  root.innerHTML =
    pageHead('تخفیف‌ها و کد هدیه', 'کدهای هدیه و تخفیف درصدی را بسازید و پیگیری کنید.',
      '<button type="button" class="btn primary" id="promoAdd">' + ic('plus', 15) + 'کد جدید</button>') +
    '<div class="stat-grid" id="promoStats">' + new Array(4).fill('<div class="stat-card"><div class="skeleton" style="height:58px"></div></div>').join('') + '</div>' +
    '<div class="filter-bar">' +
      '<div class="search-box"><span class="search-ico">' + ic('search', 15) + '</span><input class="input" id="promoQ" placeholder="جستجو بر اساس کد..."></div>' +
      '<select class="select" id="promoMarket" style="width:170px">' + optList([['', 'همه مارکت‌ها'], ['bazaar', 'کافه‌بازار'], ['myket', 'مایکت'], ['direct', 'مستقیم']], '') + '</select>' +
    '</div>' +
    '<div id="promoBulk"></div>' +
    '<div id="promoTable">' + tableSkeleton(6, 8) + '</div>' +
    '<div id="promoPagination"></div>';

  function renderStats() {
    const s = v.data.stats;
    $('#promoStats').innerHTML =
      '<div class="stat-card"><div class="stat-top"><span class="stat-label">کدهای فعال</span><span class="stat-ico t-emerald">' + ic('gem', 16) + '</span></div><div class="stat-value">' + faNum(s.active) + '</div></div>' +
      '<div class="stat-card"><div class="stat-top"><span class="stat-label">کدهای روز هدیه</span><span class="stat-ico t-amber">' + ic('gift', 16) + '</span></div><div class="stat-value">' + faNum(s.giftCodes) + '</div></div>' +
      '<div class="stat-card"><div class="stat-top"><span class="stat-label">کدهای تخفیف درصدی</span><span class="stat-ico t-violet">' + ic('receipt', 16) + '</span></div><div class="stat-value">' + faNum(s.discountCodes) + '</div></div>' +
      '<div class="stat-card"><div class="stat-top"><span class="stat-label">مجموع استفاده‌ها</span><span class="stat-ico t-rose">' + ic('users', 16) + '</span></div><div class="stat-value">' + faNum(s.totalRedemptions) + '</div></div>';
  }

  function renderBulk() {
    const box = $('#promoBulk');
    if (!v.sel.size) { box.innerHTML = ''; return; }
    box.innerHTML =
      '<div class="bulk-bar"><span class="bulk-info">' + faDig(v.sel.size) + ' کد انتخاب شده است</span>' +
      '<button type="button" class="btn ghost sm" data-b="clear">لغو انتخاب</button><span class="bulk-spacer"></span>' +
      '<button type="button" class="btn outline sm" data-b="on">فعال‌سازی</button>' +
      '<button type="button" class="btn outline sm" data-b="off">غیرفعال‌سازی</button>' +
      '<button type="button" class="btn danger-outline sm" data-b="del">' + ic('trash', 14) + 'حذف انتخاب‌شده‌ها</button></div>';
    $$('[data-b]', box).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const act = btn.getAttribute('data-b');
        if (act === 'clear') { v.sel.clear(); renderBulk(); renderRows(); return; }
        const ids = Array.from(v.sel);
        try {
          if (act === 'del') {
            if (!(await confirmDialog({ message: 'کدهای انتخاب‌شده حذف شوند؟', danger: true, confirmLabel: 'حذف' }))) { return; }
            await api('discounts', { method: 'DELETE', body: { ids: ids } });
          } else {
            await api('discounts', { method: 'PATCH', body: { ids: ids, isActive: act === 'on' } });
          }
          toast('عملیات انجام شد.');
          v.sel.clear();
          await load();
        } catch (e) { /* handled */ }
      });
    });
  }

  function renderRows() {
    const box = $('#promoTable');
    if (!v.data.promos.length) { box.innerHTML = emptyHtml('inbox', 'کدی یافت نشد', ''); $('#promoPagination').innerHTML = ''; return; }
    let rows = '';
    v.data.promos.forEach(function (p) {
      const used = Math.min(p.usedCount, p.maxUses);
      const pct = Math.min(100, Math.round((used / Math.max(1, p.maxUses)) * 100));
      const cls = pct >= 90 ? 'danger' : pct >= 70 ? 'warn' : '';
      rows +=
        '<tr>' +
        '<td><input type="checkbox" class="checkbox row-sel" data-id="' + p.id + '"' + (v.sel.has(p.id) ? ' checked' : '') + '></td>' +
        '<td><button type="button" class="chip mono promo-copy" data-code="' + esc(p.code) + '" style="cursor:pointer">' + esc(p.code) + ' ' + ic('copy', 12) + '</button></td>' +
        '<td>' + (p.codeType === 'gift_days' ? badge('هدیه ' + faDig(p.bonusDays) + ' روز', 'b-amber') : badge('تخفیف ' + faDig(p.discountPercent) + '٪', 'b-violet')) + '</td>' +
        '<td style="max-width:220px;overflow:hidden;text-overflow:ellipsis">' + esc(p.noteFa || '—') + '</td>' +
        '<td>' + (p.targetMarket === 'all' ? 'همه' : marketBadge(p.targetMarket)) + (p.targetUserCount ? '<div class="cell-sub">' + badge('اختصاصی: ' + faDig(p.targetUserCount) + ' کاربر', 'b-sky') + '</div>' : '') + '</td>' +
        '<td><div style="display:flex;align-items:center;gap:8px"><div class="usage-bar"><div class="usage-fill ' + cls + '" style="width:' + pct + '%"></div></div><span style="font-size:11.5px;color:var(--muted-fg)">' + faDig(p.usedCount) + ' از ' + faDig(p.maxUses) + '</span></div></td>' +
        '<td>' + (p.expiresAt ? faDate(p.expiresAt, false) : 'بدون انقضا') + '</td>' +
        '<td><input type="checkbox" class="switch promo-toggle" data-id="' + p.id + '"' + (p.isActive ? ' checked' : '') + '></td>' +
        '<td><div class="td-actions"><button type="button" class="row-btn danger promo-del" data-id="' + p.id + '" title="حذف">' + ic('trash', 15) + '</button></div></td>' +
        '</tr>';
    });
    box.innerHTML =
      '<div class="table-wrap"><table class="table"><thead><tr>' +
      '<th style="width:36px"><input type="checkbox" class="checkbox" id="promoAll"' + (v.data.promos.every(function (p) { return v.sel.has(p.id); }) ? ' checked' : '') + '></th><th>کد</th><th>نوع</th><th>شرایط / یادداشت</th><th>مارکت</th><th>استفاده</th><th>انقضا</th><th>وضعیت</th><th></th>' +
      '</tr></thead><tbody>' + rows + '</tbody></table></div>';

    const promoAll = $('#promoAll', box);
    if (promoAll) {
      promoAll.addEventListener('change', function () {
        v.data.promos.forEach(function (p) { if (promoAll.checked) { v.sel.add(p.id); } else { v.sel.delete(p.id); } });
        renderRows(); renderBulk();
      });
    }
    $$('.row-sel', box).forEach(function (cb) {
      cb.addEventListener('change', function () {
        const id = parseInt(cb.getAttribute('data-id'), 10);
        if (cb.checked) { v.sel.add(id); } else { v.sel.delete(id); }
        renderBulk();
      });
    });
    $$('.promo-copy', box).forEach(function (b) {
      b.addEventListener('click', function () {
        const code = b.getAttribute('data-code');
        if (navigator.clipboard) { navigator.clipboard.writeText(code); }
        toast('کد «' + code + '» کپی شد.');
      });
    });
    $$('.promo-toggle', box).forEach(function (sw) {
      sw.addEventListener('change', async function () {
        const id = parseInt(sw.getAttribute('data-id'), 10);
        try {
          await api('discounts', { method: 'PATCH', body: { ids: [id], isActive: sw.checked } });
          toast('وضعیت کد تغییر کرد.');
          load();
        } catch (e) { load(); }
      });
    });
    $$('.promo-del', box).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const id = parseInt(btn.getAttribute('data-id'), 10);
        if (!(await confirmDialog({ message: 'این کد حذف شود؟', danger: true, confirmLabel: 'حذف' }))) { return; }
        try {
          await api('discounts', { method: 'DELETE', body: { ids: [id] } });
          toast('کد حذف شد.');
          load();
        } catch (e) { /* handled */ }
      });
    });
  }

  async function load() {
    try {
      v.data = await api('discounts?page=' + v.page + '&q=' + encodeURIComponent(v.q) + '&market=' + encodeURIComponent(v.market));
      renderStats(); renderRows(); renderBulk();
      const pg = $('#promoPagination');
      if (v.data.totalPages > 1) {
        pg.innerHTML = paginationHtml(v.data.page, v.data.totalPages, v.data.total, 'کد');
        bindPagination(pg, function (p) { v.page = p; load(); });
      } else { pg.innerHTML = ''; }
    } catch (e) { /* handled */ }
  }

  $('#promoAdd').addEventListener('click', function () {
    const pickerRoot = document.createElement('div');
    let picker = null;
    const m = openModal({
      title: 'ایجاد کد جدید', icon: 'gift', wide: true,
      body: '<form id="promoCreateForm"><div class="form-grid">' +
        selectField2('روش ساخت کد', 'codeMode', [['auto', 'خودکار (ساخت تصادفی)'], ['manual', 'دستی (خودم می‌نویسم)']], 'auto') +
        '<div class="field" id="codeFieldWrap"><span class="label">کد</span>' +
        '<div style="display:flex;gap:6px">' +
        '<input class="input" name="code" dir="ltr" value="' + esc(generatePromoCodeClient()) + '" placeholder="مثلاً: SPRING1404" style="flex:1">' +
        '<button type="button" class="btn outline sm" id="codeRegen" style="height:38px;white-space:nowrap" title="ساخت کد تصادفی جدید">' + ic('refresh-cw', 15) + 'کد جدید</button>' +
        '</div><span class="hint">در حالت «خودکار» کد تصادفی ساخته می‌شود؛ در حالت «دستی» کد دلخواه خود را بنویسید.</span></div>' +
        selectField2('نوع کد', 'codeType', [['gift_days', 'کد هدیه (روز VIP)'], ['discount_percent', 'تخفیف درصدی']], 'gift_days') +
        selectField2('مخاطبان کد', 'targetAudience', [['all', 'همه کاربران'], ['user', 'کاربران مشخص (اختصاصی)']], 'all') +
        selectField2('مارکت', 'targetMarket', [['all', 'همه مارکت‌ها'], ['bazaar', 'کافه‌بازار'], ['myket', 'مایکت'], ['direct', 'مستقیم']], 'all') +
        inputField('حداکثر استفاده', 'maxUses', { ltr: true, type: 'number', value: '100', min: 1 }) +
        inputField('تاریخ انقضا', 'expiresAt', { ltr: true, type: 'date', hint: 'اختیاری' }) +
        '</div>' +
        '<div id="promoUserPickerBox" style="display:none;margin-top:14px">' +
        field('کاربران مجاز به استفاده', '<div id="promoUserPicker"></div>', 'این کد فقط برای کاربران انتخاب‌شده قابل استفاده است') +
        '</div>' +
        '<div id="promoExtra"></div>' +
        inputField('یادداشت', 'noteFa', { placeholder: 'اختیاری' }) +
        '</form>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button>' +
        '<button type="button" class="btn primary" data-act="ok">' + ic('check', 15) + 'تایید و ساخت کد</button>',
    });
    const modeSel = $('[name="codeMode"]', m.root);
    const codeInput = $('[name="code"]', m.root);
    const audienceSel = $('[name="targetAudience"]', m.root);
    const pickerBox = $('#promoUserPickerBox', m.root);
    function syncCodeMode() {
      codeInput.readOnly = modeSel.value === 'auto';
      if (modeSel.value === 'auto') {
        codeInput.value = generatePromoCodeClient();
      }
    }
    function syncAudience() {
      if (audienceSel.value === 'user') {
        pickerBox.style.display = '';
        if (!picker) {
          $('#promoUserPicker', m.root).appendChild(pickerRoot);
          picker = createUserPicker(pickerRoot, {});
        }
      } else {
        pickerBox.style.display = 'none';
      }
    }
    modeSel.addEventListener('change', syncCodeMode);
    audienceSel.addEventListener('change', syncAudience);
    $('#codeRegen', m.root).addEventListener('click', function () { codeInput.value = generatePromoCodeClient(); });
    syncCodeMode();
    syncAudience();

    const extraBox = $('#promoExtra', m.root);
    function renderExtra() {
      const t = $('[name="codeType"]', m.root).value;
      if (t === 'gift_days') {
        extraBox.innerHTML = '<div class="form-grid">' + inputField('تعداد روز هدیه', 'bonusDays', { ltr: true, type: 'number', value: '7', min: 1 }) + '</div>';
      } else {
        extraBox.innerHTML = '<div class="form-grid">' +
          inputField('درصد تخفیف', 'discountPercent', { ltr: true, type: 'number', value: '20', min: 1, max: 100 }) +
          inputField('پلن هدف', 'discountPlanCode', { ltr: true, placeholder: 'خالی = همه پلن‌ها' }) + '</div>';
      }
    }
    $('[name="codeType"]', m.root).addEventListener('change', renderExtra);
    renderExtra();
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const f = $('#promoCreateForm', m.root);
      const body = {
        codeMode: f.codeMode.value,
        code: f.codeMode.value === 'manual' ? String(f.code.value || '').trim() : String(f.code.value || '').trim(),
        codeType: f.codeType.value, targetMarket: f.targetMarket.value,
        maxUses: parseInt(f.maxUses.value, 10) || 100, expiresAt: f.expiresAt.value || null,
        noteFa: f.noteFa.value,
      };
      if (body.codeMode === 'manual' && body.code.length < 3) {
        toast('کد باید حداقل ۳ کاراکتر باشد.', 'error');
        return;
      }
      if (f.targetAudience.value === 'user') {
        if (!picker || !picker.getSelectedIds().length) {
          toast('برای کد اختصاصی، حداقل یک کاربر از فهرست انتخاب کنید.', 'error');
          return;
        }
        body.targetUserIds = picker.getSelectedIds();
      }
      if (body.codeType === 'gift_days') { body.bonusDays = parseInt(f.bonusDays.value, 10) || 7; }
      else { body.discountPercent = parseInt(f.discountPercent.value, 10) || 20; body.discountPlanCode = f.discountPlanCode.value || ''; }
      try {
        await api('discounts', { method: 'POST', body: body });
        m.close();
        toast('کد جدید ایجاد شد.');
        load();
      } catch (e) { /* handled */ }
    });
  });

  $('#promoQ').addEventListener('input', function () {
    clearTimeout(v.timer);
    v.timer = setTimeout(function () { v.q = $('#promoQ').value.trim().toUpperCase(); v.page = 1; load(); }, 350);
  });
  $('#promoMarket').addEventListener('change', function () { v.market = this.value; v.page = 1; load(); });

  await load();
};

/* ---------------- purchases ---------------- */

views.purchases = async function (root) {
  const v = {
    q: '', status: '', market: '', page: 1, data: null, sel: new Set(), timer: null,
    blkQ: '', blkPage: 1, blkData: null, blkSel: new Set(), blkTimer: null, blkOpen: true, blkUserToggled: false
  };

  root.innerHTML =
    pageHead('خریدها (بازار و مایکت)', 'دفتر خریدها: استعلام رسمی رسیدها از سرورهای کافه‌بازار و مایکت + مشاهده و رفع مسدودی انتخابی توکن‌های بن‌بست‌شده.',
      '<button type="button" class="btn outline" id="purRefresh">' + ic('refresh-cw', 15) + 'بروزرسانی از بازار و مایکت</button>') +
    '<details class="warn-box" open style="margin-bottom:14px">' +
      '<summary style="cursor:pointer;display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;list-style:none">' +
        '<strong>راهنمای کامل بخش‌های این صفحه (بازار و مایکت) — هر بخش چه کاری انجام می‌دهد و مسدودی/رفع مسدودی چه اثری دارد؟</strong>' +
        badge('کافه‌بازار + مایکت', 'b-sky') +
      '</summary>' +
      '<div style="margin-top:10px;font-size:12.5px;line-height:2">' +
        '<ul style="margin:4px 18px 0 0;padding:0">' +
          '<li><b>۱. دکمه «بروزرسانی از بازار و مایکت»:</b> گزارش مالی کافه‌بازار و وضعیت تک‌تک رسیدهای ثبت‌شده در هر دو مارکت را مستقیماً از سرورهای رسمی بازار و مایکت استعلام می‌گیرد، وضعیت اشتراک‌ها را همگام می‌کند و خریدهای جاافتاده را می‌سازد. <u>نکته:</u> توکن‌های بن‌بست‌شده در این همگام‌سازی دوباره زنده نمی‌شوند.</li>' +
          '<li><b>۲. کارت‌های آمار بالای صفحه:</b> به‌ترتیب تعداد پرداخت‌های دریافت‌شده از گزارش مالی کافه‌بازار، جمع فروش موفق (به تومان)، تعداد خریدهای فعال استعلام‌شده و تعداد خریدهای ناموفق/لغو/بازگشت‌وجه را نمایش می‌دهند.</li>' +
          '<li><b>۳. جدول اصلی خریدها:</b> «وضعیت درگاه» نتیجه پرداخت در سمت مارکت و «استعلام رسید» نتیجه تایید نهایی توکن اشتراک روی سرور را نشان می‌دهد. با تیک‌زدن هر خرید می‌توانید یکی از عملیات زیر را بزنید: <b>لغو خرید</b> (وضعیت ردیف «بازگشت وجه / باطل» می‌شود، اشتراک VIP در اپ فوراً قطع می‌شود و توکن در لیست بن‌بست ثبت می‌گردد) یا <b>حذف خرید</b> (ردیف از جدول پاک می‌شود، اشتراک فوراً قطع می‌شود و توکن همچنان در لیست بن‌بست باقی می‌ماند).</li>' +
          '<li><b>۴. اگر توکنی مسدود (بن‌بست) شود چه اتفاقی می‌افتد؟</b> اشتراک VIP متصل به آن رسید <u>همان لحظه در اپ کاربر قطع می‌شود</u>؛ اگر کاربر در اپ «بازیابی خریدهای پیشین» را بزند خطای لغو/بازپرداخت دریافت می‌کند و هیچ همگام‌سازی خودکار یا کرون‌جابی نمی‌تواند آن را دوباره فعال کند (حتی اگر ردیف خرید یا حساب کاربر حذف شده باشد).</li>' +
          '<li><b>۵. بخش «مدیریت توکن‌های بن‌بست‌شده (مسدودشده)» و رفع مسدودی انتخابی:</b> در این جدول همه توکن‌های مسدودشده (حتی مواردی که ردیف خریدشان حذف شده) همراه با مشخصات خریدار، مارکت، پلن، شماره سفارش، پیش‌نمایش توکن و علت مسدودی قابل مشاهده هستند. می‌توانید <u>فقط توکن‌های دلخواه خود را تیک بزنید</u> و دکمه «رفع مسدودی انتخاب‌شده‌ها» (یا دکمه «رفع مسدودی» همان ردیف) را بزنید. با رفع مسدودی، توکن فوراً VIP نمی‌شود بلکه از بن‌بست خارج و به حالت «نیازمند استعلام» برمی‌گردد تا در «بازیابی خرید» اپ یا با دکمه «بروزرسانی از بازار و مایکت» اعتبار واقعی آن از مارکت استعلام شود.</li>' +
        '</ul>' +
      '</div>' +
    '</details>' +
    '<div class="stat-grid" id="purStats">' + new Array(4).fill('<div class="stat-card"><div class="skeleton" style="height:58px"></div></div>').join('') + '</div>' +
    '<div class="card" id="purBlockedCard" style="margin-bottom:16px">' +
      '<div class="card-head" style="flex-wrap:wrap">' +
        '<span class="card-ico t-amber">' + ic('key', 18) + '</span>' +
        '<div class="grow">' +
          '<div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">' +
            '<h3 class="card-title">مدیریت توکن‌های بن‌بست‌شده (مسدودشده)</h3>' +
            '<span id="purBlkCountBadge"></span>' +
          '</div>' +
          '<p class="card-sub">مشاهده همه توکن‌های مسدودشده (بازار و مایکت — حتی خریدهایی که ردیفشان حذف شده) و انتخاب تکی یا گروهی برای رفع مسدودی</p>' +
        '</div>' +
        '<div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center">' +
          '<button type="button" class="btn amber-outline sm" id="purUnblockAll" style="display:none">' + ic('key', 14) + 'رفع مسدودی همه</button>' +
          '<button type="button" class="btn outline sm" id="purBlkToggle">نمایش / بستن</button>' +
        '</div>' +
      '</div>' +
      '<div id="purBlockedBody" style="margin-top:12px">' +
        '<div style="padding:10px 12px;margin-bottom:10px;border:1px solid rgba(217,119,6,.3);background:rgba(245,158,11,.07);border-radius:10px;font-size:12px;line-height:1.85">' +
          '<b>تاثیر رفع مسدودی:</b> با انتخاب توکن‌های دلخواه و زدن <b>«رفع مسدودی انتخاب‌شده‌ها»</b> (یا دکمه رفع مسدودی روبه‌روی هر ردیف)، فقط همان توکن‌ها از بن‌بست خارج می‌شوند و کاربر می‌تواند دوباره در اپ «بازیابی خرید» بزند. پس از رفع مسدودی، وضعیت نهایی از خود سرور کافه‌بازار یا مایکت استعلام می‌شود.' +
        '</div>' +
        '<div class="filter-bar" style="margin-bottom:10px">' +
          '<div class="search-box"><span class="search-ico">' + ic('search', 14) + '</span><input class="input" id="purBlkQ" placeholder="جستجو در توکن‌های مسدود (نام، شماره، کد یکتا، مارکت، سفارش، SKU، علت یا پیش‌نمایش توکن)..."></div>' +
          '<button type="button" class="btn outline sm" id="purBlkRefresh">' + ic('refresh-cw', 14) + 'بروزرسانی لیست</button>' +
        '</div>' +
        '<div id="purBlkBulk"></div>' +
        '<div id="purBlkTable"><div class="skeleton" style="height:64px"></div></div>' +
        '<div id="purBlkPagination"></div>' +
      '</div>' +
    '</div>' +
    '<div class="filter-bar">' +
      '<div class="search-box"><span class="search-ico">' + ic('search', 15) + '</span><input class="input" id="purQ" placeholder="جستجو بر اساس سفارش، SKU، نام یا شماره..."></div>' +
      '<select class="select" id="purStatus" style="width:180px">' +
        '<option value="">همه وضعیت‌ها</option>' +
        Object.keys(VERIF).map(function (k) { return '<option value="' + k + '">' + VERIF[k][0] + '</option>'; }).join('') +
      '</select>' +
      '<select class="select" id="purMarket" style="width:140px">' + optList([['', 'همه مارکت‌ها'], ['bazaar', 'کافه‌بازار'], ['myket', 'مایکت'], ['direct', 'مستقیم']], '') + '</select>' +
      '<span class="hint" id="purSyncInfo" style="margin-inline-start:auto;align-self:center;white-space:nowrap"></span>' +
    '</div>' +
    '<div id="purBulk"></div>' +
    '<div id="purTable">' + tableSkeleton(6, 11) + '</div>' +
    '<div id="purPagination"></div>';

  function renderStats() {
    const s = v.data.stats;
    const rc = s.reportStatusCounts || {};
    const bazaarFailed = (rc.failed || 0) + (rc.canceled || 0) + (rc.refunded || 0);
    $('#purStats').innerHTML =
      '<div class="stat-card"><div class="stat-top"><span class="stat-label">پرداخت‌های کافه‌بازار (گزارش مالی)</span><span class="stat-ico t-violet">' + ic('landmark', 16) + '</span></div><div class="stat-value">' + faNum(s.reportTotal || 0) + '</div><div class="stat-sub">موفق: ' + faNum(rc.successful || 0) + ' · ناموفق/لغو/بازگشت: ' + faNum(bazaarFailed) + '</div></div>' +
      '<div class="stat-card"><div class="stat-top"><span class="stat-label">فروش کل (پرداخت موفق)</span><span class="stat-ico t-emerald">' + ic('receipt', 16) + '</span></div><div class="stat-value">' + faToman(s.totalRevenue) + '</div></div>' +
      '<div class="stat-card"><div class="stat-top"><span class="stat-label">خریدهای فعال (استعلام‌شده)</span><span class="stat-ico t-sky">' + ic('users', 16) + '</span></div><div class="stat-value">' + faNum(s.verifiedActive) + '</div><div class="stat-sub">رسید توکن‌دار سالم و فعال</div></div>' +
      '<div class="stat-card"><div class="stat-top"><span class="stat-label">خریدهای ناموفق / باطله</span><span class="stat-ico t-rose">' + ic('alert-triangle', 16) + '</span></div><div class="stat-value">' + faNum(s.failedCount) + '</div><div class="stat-sub">رسید نامعتبر، Replay، بازگشت وجه و پرداخت شکست‌خورده</div></div>';
  }

  function updateBlockedChrome() {
    const blocked = (v.blkData && typeof v.blkData.total === 'number' && !v.blkQ)
      ? v.blkData.total
      : ((v.data && v.data.bazaar && typeof v.data.bazaar.blockedTokens === 'number')
        ? v.data.bazaar.blockedTokens
        : ((v.blkData && v.blkData.total) || 0));
    if (!v.blkUserToggled) {
      v.blkOpen = blocked > 0;
    }
    const badgeBox = $('#purBlkCountBadge');
    if (badgeBox) {
      badgeBox.innerHTML = blocked > 0
        ? badge(faNum(blocked) + ' توکن بن‌بست‌شده', 'b-amber')
        : badge('۰ توکن مسدود', 'b-emerald');
    }
    const allBtn = $('#purUnblockAll');
    if (allBtn) {
      allBtn.style.display = blocked > 0 ? '' : 'none';
      allBtn.innerHTML = ic('key', 14) + 'رفع مسدودی همه (' + faNum(blocked) + ')';
    }
    const body = $('#purBlockedBody');
    const toggleBtn = $('#purBlkToggle');
    if (body) { body.style.display = v.blkOpen ? '' : 'none'; }
    if (toggleBtn) { toggleBtn.textContent = v.blkOpen ? 'بستن فهرست' : 'نمایش فهرست (' + faNum(blocked) + ')'; }
  }

  function renderBlockedBulk() {
    const box = $('#purBlkBulk');
    if (!box) { return; }
    if (!v.blkSel.size) { box.innerHTML = ''; return; }
    box.innerHTML =
      '<div class="bulk-bar" style="margin-bottom:10px;background:rgba(245,158,11,.08);border-color:rgba(217,119,6,.35)">' +
        '<span class="bulk-info">' + faDig(v.blkSel.size) + ' توکن انتخاب شده</span>' +
        '<button type="button" class="btn ghost sm" id="purBlkClear">لغو انتخاب</button>' +
        '<span class="bulk-spacer"></span>' +
        '<button type="button" class="btn primary sm" id="purBlkUnblockSel">' + ic('key', 14) + 'رفع مسدودی انتخاب‌شده‌ها</button>' +
      '</div>';
    $('#purBlkClear', box).addEventListener('click', function () {
      v.blkSel.clear();
      renderBlockedBulk();
      renderBlockedRows();
    });
    $('#purBlkUnblockSel', box).addEventListener('click', async function () {
      const ids = Array.from(v.blkSel);
      if (!ids.length) { return; }
      if (!(await confirmDialog({
        title: 'رفع مسدودی توکن‌های انتخاب‌شده',
        message: 'مسدودی ' + faNum(ids.length) + ' توکن انتخاب‌شده برداشته شود؟ دسترسی بازیابی خرید برای این رسیدها دوباره باز می‌شود و وضعیت واقعی آن‌ها در استعلام بعدی از مارکت مربوطه مشخص خواهد شد.',
        confirmLabel: 'رفع مسدودی انتخاب‌شده‌ها'
      }))) { return; }
      try {
        const r = await api('purchases', { method: 'POST', body: { action: 'unblock_blocked', blockIds: ids } });
        toast('مسدودی ' + faNum(r.unblocked || 0) + ' توکن انتخابی برداشته شد؛ کاربر می‌تواند دوباره «بازیابی خرید» بزند.', 'success');
        v.blkSel.clear();
        await Promise.all([load(), loadBlocked()]);
      } catch (e) { /* handled */ }
    });
  }

  function renderBlockedRows() {
    const box = $('#purBlkTable');
    const pg = $('#purBlkPagination');
    if (!box) { return; }
    const items = (v.blkData && Array.isArray(v.blkData.items)) ? v.blkData.items : [];
    if (!items.length) {
      box.innerHTML = '<div style="padding:14px;border:1px dashed var(--border);border-radius:10px;font-size:12.5px;color:var(--muted-fg);text-align:center">' +
        (v.blkQ ? 'هیچ توکن مسدودی مطابق جستجو یافت نشد.' : 'در حال حاضر هیچ توکن خریدی در لیست مسدودی (بن‌بست) قرار ندارد.') +
      '</div>';
      if (pg) { pg.innerHTML = ''; }
      return;
    }
    let rows = '';
    items.forEach(function (b) {
      const userHtml = (b.userName || b.userPhone || b.userGuestCode)
        ? '<div class="cell-main">' + esc(b.userName || 'کاربر بدون نام') + (b.viaDevice ? ' ' + badge('از روی دستگاه', 'b-sky') : '') + '</div>' +
          (b.userGuestCode ? '<div class="cell-sub mono">کد یکتا: <span dir="ltr">' + esc(b.userGuestCode) + '</span></div>' : '') +
          (b.userPhone ? '<div class="cell-sub mono">' + esc(b.userPhone) + '</div>' : '')
        : '<div class="cell-main">' + badge('کاربر یا ردیف حذف‌شده', 'b-secondary') + '</div>';
      const marketHtml = (b.appMarket ? marketBadge(b.appMarket) : badge('نامشخص', 'b-secondary')) +
        (b.planCode || b.bazaarSku ? '<div class="cell-sub">' + esc(planLabel(b.planCode) || b.bazaarSku) + '</div>' : '') +
        (b.amountToman > 0 ? '<div class="cell-sub" style="font-weight:600">' + faToman(b.amountToman) + '</div>' : '');
      const tokenHtml = (b.orderId ? '<div class="cell-main mono" style="font-size:12px">' + esc(b.orderId) + '</div>' : '') +
        '<div class="cell-sub mono" dir="ltr" style="font-size:11px" title="' + esc(b.tokenHash || '') + '">' + esc(b.tokenPreview || '—') + '</div>';
      const rowStateHtml = b.purchaseDeleted
        ? badge('ردیف خرید حذف شده', 'b-rose')
        : (badge('در فهرست خریدها', 'b-amber') + (b.verificationStatus ? '<div class="cell-sub">' + verifBadge(b.verificationStatus) + '</div>' : ''));

      rows +=
        '<tr>' +
          '<td><input type="checkbox" class="checkbox blk-sel" data-id="' + b.id + '"' + (v.blkSel.has(b.id) ? ' checked' : '') + '></td>' +
          '<td>' + userHtml + '</td>' +
          '<td>' + marketHtml + '</td>' +
          '<td>' + tokenHtml + '</td>' +
          '<td>' + rowStateHtml + '</td>' +
          '<td><div class="cell-main" style="font-size:12px">' + esc(b.reason || '—') + '</div>' +
            '<div class="cell-sub">توسط: ' + esc(b.adminUsername || 'سیستم') + ' · ' + faDate(b.blockedAt, true) + '</div></td>' +
          '<td style="white-space:nowrap"><button type="button" class="btn outline sm blk-unblock-one" data-id="' + b.id + '">' + ic('key', 13) + 'رفع مسدودی</button></td>' +
        '</tr>';
    });
    const allChecked = items.every(function (b) { return v.blkSel.has(b.id); });
    box.innerHTML =
      '<div class="table-wrap"><table class="table"><thead><tr>' +
      '<th style="width:36px"><input type="checkbox" class="checkbox" id="purBlkAll"' + (allChecked ? ' checked' : '') + '></th>' +
      '<th>خریدار</th><th>مارکت / پلن</th><th>سفارش / پیش‌نمایش توکن</th><th>وضعیت ردیف</th><th>علت و زمان مسدودی</th><th>عملیات</th>' +
      '</tr></thead><tbody>' + rows + '</tbody></table></div>';

    const blkAll = $('#purBlkAll', box);
    if (blkAll) {
      blkAll.addEventListener('change', function () {
        items.forEach(function (b) { if (blkAll.checked) { v.blkSel.add(b.id); } else { v.blkSel.delete(b.id); } });
        renderBlockedBulk();
        renderBlockedRows();
      });
    }
    $$('.blk-sel', box).forEach(function (cb) {
      cb.addEventListener('change', function () {
        const id = parseInt(cb.getAttribute('data-id'), 10);
        if (cb.checked) { v.blkSel.add(id); } else { v.blkSel.delete(id); }
        renderBlockedBulk();
      });
    });
    $$('.blk-unblock-one', box).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const id = parseInt(btn.getAttribute('data-id'), 10);
        if (!id) { return; }
        if (!(await confirmDialog({
          title: 'رفع مسدودی توکن',
          message: 'مسدودی این توکن برداشته شود؟ اشتراک مربوطه به حالت نیازمند استعلام برمی‌گردد و کاربر می‌تواند دوباره «بازیابی خرید» را در اپ بزند.',
          confirmLabel: 'رفع مسدودی'
        }))) { return; }
        btn.disabled = true;
        try {
          const r = await api('purchases', { method: 'POST', body: { action: 'unblock_blocked', blockIds: [id] } });
          v.blkSel.delete(id);
          toast('مسدودی ' + faNum(r.unblocked || 1) + ' توکن برداشته شد؛ برای استعلام مجدد دکمه «بروزرسانی از بازار و مایکت» را بزنید.', 'success');
          await Promise.all([load(), loadBlocked()]);
        } catch (e) {
          btn.disabled = false;
        }
      });
    });
    if (pg) {
      if (v.blkData.totalPages > 1) {
        pg.innerHTML = paginationHtml(v.blkData.page, v.blkData.totalPages, v.blkData.total, 'توکن مسدود');
        bindPagination(pg, function (p) { v.blkPage = p; loadBlocked(); });
      } else {
        pg.innerHTML = '';
      }
    }
  }

  async function loadBlocked() {
    try {
      v.blkData = await api('purchases?mode=blocked&page=' + v.blkPage + '&q=' + encodeURIComponent(v.blkQ));
      updateBlockedChrome();
      renderBlockedBulk();
      renderBlockedRows();
    } catch (e) {
      const box = $('#purBlkTable');
      if (box) {
        box.innerHTML = '<div class="warn-box"><strong>خطا در دریافت لیست توکن‌های بن‌بست‌شده:</strong> ' + esc((e && e.message) ? e.message : 'خطای نامشخص') + '</div>';
      }
    }
  }

  function renderSyncInfo() {
    const el = $('#purSyncInfo');
    if (!el || !v.data) { return; }
    const b = v.data.bazaar || {};
    const mk = v.data.myket || {};
    const statusParts = [];
    if (b.configured) {
      statusParts.push('کافه‌بازار: ' + (b.lastSyncAt ? faDate(b.lastSyncAt, true) : 'آماده استعلام'));
    } else {
      statusParts.push('<span style="color:var(--destructive)">کافه‌بازار تنظیم نشده</span>');
    }
    if (mk.configured) {
      statusParts.push('مایکت: ' + (mk.lastSyncAt ? faDate(mk.lastSyncAt, true) : 'آماده استعلام'));
    } else {
      statusParts.push('<span style="color:var(--amber)">مایکت تنظیم نشده</span>');
    }
    const blocked = b.blockedTokens || 0;
    el.innerHTML =
      '<span>' + statusParts.join(' · ') + '</span>' +
      (blocked > 0
        ? '<button type="button" class="btn amber-outline sm" id="purGoBlocked" title="مشاهده فهرست و انتخاب توکن‌های بن‌بست‌شده برای رفع مسدودی" style="margin-inline-start:10px">' + ic('key', 14) + 'انتخاب و رفع مسدودی (' + faNum(blocked) + ' توکن)</button>'
        : '');
    const goBlocked = $('#purGoBlocked', el);
    if (goBlocked) {
      goBlocked.addEventListener('click', function () {
        v.blkOpen = true;
        updateBlockedChrome();
        const card = $('#purBlockedCard');
        if (card && typeof card.scrollIntoView === 'function') {
          card.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
      });
    }
  }

  function renderBulk() {
    const box = $('#purBulk');
    if (!v.sel.size) { box.innerHTML = ''; return; }
    box.innerHTML =
      '<div class="bulk-bar rose"><span class="bulk-info">' + faDig(v.sel.size) + ' خرید انتخاب شده</span>' +
      '<button type="button" class="btn ghost sm" data-b="clear">لغو انتخاب</button><span class="bulk-spacer"></span>' +
      '<button type="button" class="btn outline sm" data-b="unblock">' + ic('key', 14) + 'رفع مسدودی رسید</button>' +
      '<button type="button" class="btn amber-outline sm" data-b="revoke">' + ic('shield-off', 14) + 'لغو خرید (بازپرداخت/تقلب)</button>' +
      '<button type="button" class="btn danger-outline sm" data-b="del">' + ic('trash', 14) + 'حذف انتخاب‌شده‌ها</button></div>';
    $$('[data-b]', box).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const act = btn.getAttribute('data-b');
        if (act === 'clear') { v.sel.clear(); renderBulk(); renderRows(); return; }
        if (act === 'unblock') {
          if (!(await confirmDialog({ message: 'مسدودی رسیدهای انتخاب‌شده برداشته شود؟ توکن خرید دوباره قابل بازیابی می‌شود و وضعیت واقعی آن در استعلام بعدی از مارکت مربوطه تعیین می‌شود.', confirmLabel: 'رفع مسدودی' }))) { return; }
          try {
            const r = await api('purchases', { method: 'POST', body: { action: 'unblock', ids: Array.from(v.sel) } });
            toast('مسدودی ' + faNum(r.unblocked || 0) + ' خرید انتخابی برداشته شد؛ کاربر می‌تواند دوباره «بازیابی خرید» بزند.', 'success');
            v.sel.clear();
            await Promise.all([load(), loadBlocked()]);
          } catch (e) { /* handled */ }
          return;
        }
        if (act === 'revoke') {
          if (!(await confirmDialog({ message: 'خریدهای انتخاب‌شده لغو شوند؟ اشتراک وصل به این خرید همان لحظه در اپ کاربر باطل می‌شود و این رسید خرید در لیست توکن‌های بن‌بست‌شده قرار می‌گیرد تا دیگر قابل بازیابی نباشد.', danger: true, confirmLabel: 'لغو خرید' }))) { return; }
          try {
            await api('purchases', { method: 'POST', body: { action: 'revoke', ids: Array.from(v.sel) } });
            toast('خریدهای انتخابی لغو شد؛ اشتراک کاربر در اپ فوراً باطل شد و توکن به فهرست بن‌بست اضافه گردید.');
            v.sel.clear();
            v.blkUserToggled = false;
            v.blkOpen = true;
            await Promise.all([load(), loadBlocked()]);
          } catch (e) { /* handled */ }
          return;
        }
        if (!(await confirmDialog({ message: 'رکوردهای خرید انتخاب‌شده حذف شوند؟ (ردیف از جدول پاک می‌شود، اشتراک متصل قطع می‌گردد و توکن در فهرست بن‌بست ثبت می‌شود تا قابل بازیابی نباشد)', danger: true, confirmLabel: 'حذف' }))) { return; }
        try {
          await api('purchases', { method: 'DELETE', body: { ids: Array.from(v.sel) } });
          toast('خریدهای انتخابی حذف شد و توکن آن‌ها در لیست بن‌بست قرار گرفت.');
          v.sel.clear();
          v.blkUserToggled = false;
          v.blkOpen = true;
          await Promise.all([load(), loadBlocked()]);
        } catch (e) { /* handled */ }
      });
    });
  }

  function renderRows() {
    const box = $('#purTable');
    if (!v.data.purchases.length) { box.innerHTML = emptyHtml('inbox', 'خریدی یافت نشد', ''); $('#purPagination').innerHTML = ''; return; }
    let rows = '';
    v.data.purchases.forEach(function (p) {
      rows +=
        '<tr>' +
        '<td><input type="checkbox" class="checkbox row-sel" data-id="' + p.id + '"' + (v.sel.has(p.id) ? ' checked' : '') + '></td>' +
        '<td><div class="cell-main">' + esc(p.userName || 'کاربر ناشناس') + '</div>' + (p.userGuestCode ? '<div class="cell-sub mono">کد یکتا: <span dir="ltr">' + esc(p.userGuestCode) + '</span></div>' : '') + '<div class="cell-sub mono">' + esc(p.userPhone || '') + '</div></td>' +
        '<td>' + marketBadge(p.appMarket || 'bazaar') + '</td>' +
        '<td><div class="cell-main">' + esc(planLabel(p.planCode) || '—') + '</div><div class="cell-sub mono">' + esc(p.bazaarSku) + '</div></td>' +
        '<td class="mono" style="font-size:12px">' + esc(p.orderId || '—') + '</td>' +
        '<td style="font-weight:700">' + faToman(p.amountToman) + '</td>' +
        '<td>' + payStatusBadge(p.bazaarPaymentStatus) + '</td>' +
        '<td>' + verifBadge(p.verificationStatus) + '</td>' +
        '<td>' + (p.autoRenewing ? badge('↗ فعال', 'b-emerald') : badge('غیرفعال', 'b-secondary')) + '</td>' +
        '<td>' + faDate(p.validUntilAt, false) + '</td>' +
        '<td>' + faDate(p.createdAt, true) + '</td>' +
        '</tr>';
    });
    box.innerHTML =
      '<div class="table-wrap"><table class="table"><thead><tr>' +
      '<th style="width:36px"><input type="checkbox" class="checkbox" id="purAll"' + (v.data.purchases.every(function (p) { return v.sel.has(p.id); }) ? ' checked' : '') + '></th><th>خریدار</th><th>مارکت</th><th>پلن</th><th>سفارش</th><th>مبلغ</th><th>وضعیت درگاه</th><th>استعلام رسید</th><th>تمدید خودکار</th><th>اعتبار</th><th>تاریخ خرید</th>' +
      '</tr></thead><tbody>' + rows + '</tbody></table></div>';
    const purAll = $('#purAll', box);
    if (purAll) {
      purAll.addEventListener('change', function () {
        v.data.purchases.forEach(function (p) { if (purAll.checked) { v.sel.add(p.id); } else { v.sel.delete(p.id); } });
        renderRows(); renderBulk();
      });
    }
    $$('.row-sel', box).forEach(function (cb) {
      cb.addEventListener('change', function () {
        const id = parseInt(cb.getAttribute('data-id'), 10);
        if (cb.checked) { v.sel.add(id); } else { v.sel.delete(id); }
        renderBulk();
      });
    });
  }

  async function load() {
    try {
      v.data = await api('purchases?page=' + v.page + '&q=' + encodeURIComponent(v.q) + '&status=' + encodeURIComponent(v.status) + '&market=' + encodeURIComponent(v.market));
      renderStats(); renderRows(); renderBulk(); renderSyncInfo(); updateBlockedChrome();
      const pg = $('#purPagination');
      if (v.data.totalPages > 1) {
        pg.innerHTML = paginationHtml(v.data.page, v.data.totalPages, v.data.total, 'خرید');
        bindPagination(pg, function (p) { v.page = p; load(); });
      } else { pg.innerHTML = ''; }
    } catch (e) {
      const msg = (e && e.message) ? e.message : 'خطای نامشخص در دریافت خریدها';
      const box = $('#purTable');
      if (box) {
        box.innerHTML = '<div class="warn-box" style="margin:12px 0"><strong>خطا در بارگذاری خریدها:</strong> ' + esc(msg) + '</div>';
      }
    }
  }

  $('#purBlkToggle').addEventListener('click', function () {
    v.blkUserToggled = true;
    v.blkOpen = !v.blkOpen;
    updateBlockedChrome();
  });
  $('#purBlkRefresh').addEventListener('click', function () { loadBlocked(); });
  $('#purBlkQ').addEventListener('input', function () {
    clearTimeout(v.blkTimer);
    v.blkTimer = setTimeout(function () { v.blkQ = $('#purBlkQ').value.trim(); v.blkPage = 1; loadBlocked(); }, 400);
  });
  $('#purUnblockAll').addEventListener('click', async function () {
    if (!(await confirmDialog({
      title: 'رفع مسدودی همه توکن‌ها',
      message: 'مسدودی «همه» توکن‌های بن‌بست‌شده (لغو/حذف خرید) برداشته شود؟ اشتراک‌های باطل‌شده به حالت استعلام‌مجدد برمی‌گردند و کاربران می‌توانند دوباره «بازیابی خرید» بزنند. وضعیت نهایی هر رسید در استعلام بعدی از مارکت مربوطه تعیین می‌شود.',
      danger: true,
      confirmLabel: 'رفع مسدودی همه'
    }))) { return; }
    try {
      const r = await api('purchases', { method: 'POST', body: { action: 'unblock_all' } });
      v.blkSel.clear();
      toast('مسدودی ' + faNum(r.unblocked || 0) + ' توکن برداشته شد؛ برای استعلام مجدد دکمه «بروزرسانی از بازار و مایکت» را بزنید.', 'success');
      await Promise.all([load(), loadBlocked()]);
    } catch (e) { /* handled */ }
  });

  $('#purRefresh').addEventListener('click', async function () {
    const btn = this;
    if (btn.disabled) { return; }
    btn.disabled = true;
    const originalHtml = btn.innerHTML;
    btn.innerHTML = '<span class="spin" style="display:inline-flex">' + ic('refresh-cw', 15) + '</span>در حال استعلام از بازار و مایکت...';
    try {
      const r = await api('purchases', { method: 'POST', body: { action: 'refresh_markets' } });
      const rep = r.report || {};
      const bz = r.bazaar || {};
      const mk = r.myket || {};
      if (r.errors > 0) {
        const parts = [];
        if (r.verifiedActive) { parts.push(faNum(r.verifiedActive) + ' فعال'); }
        if (r.invalid) { parts.push(faNum(r.invalid) + ' نامعتبر'); }
        parts.push(faNum(r.errors) + ' خطای استعلام');
        let errMsg = 'استعلام خریدها با خطا مواجه شد (' + parts.join('، ') + ')';
        if (r.lastError) { errMsg += ': ' + r.lastError; }
        toast(errMsg, 'error', 14000);
      } else {
        const parts = [];
        if (rep.fetched) {
          parts.push(faNum(rep.fetched) + ' پرداخت از بازار دریافت شد');
          if (rep.imported) { parts.push(faNum(rep.imported) + ' ردیف جدید'); }
          if (rep.matched) { parts.push(faNum(rep.matched) + ' مورد به خرید ثبت‌شده وصل شد'); }
        }
        if (r.bazaarConfigured && bz.checked) {
          parts.push('کافه‌بازار: ' + faNum(bz.checked) + ' بررسی (' + faNum(bz.verifiedActive || 0) + ' فعال)');
        }
        if (r.myketConfigured && mk.checked) {
          parts.push('مایکت: ' + faNum(mk.checked) + ' بررسی (' + faNum(mk.verifiedActive || 0) + ' فعال)');
        }
        if (r.invalid) { parts.push(faNum(r.invalid) + ' رسید نامعتبر'); }
        if (r.reconstructed) { parts.push(faNum(r.reconstructed) + ' رکورد جاافتاده بازسازی شد'); }
        let msg = 'همگام‌سازی خریدها انجام شد';
        if (parts.length) { msg += ' — ' + parts.join('، '); }
        if (r.remaining > 0) { msg += ' — ' + faNum(r.remaining) + ' خرید دیگر باقی است؛ برای ادامه دوباره بروزرسانی کنید.'; }
        toast(msg, 'success', 9000);
      }
    } catch (e) { /* handled */ }
    btn.disabled = false;
    btn.innerHTML = originalHtml;
    await Promise.all([load(), loadBlocked()]);
  });
  $('#purQ').addEventListener('input', function () {
    clearTimeout(v.timer);
    v.timer = setTimeout(function () { v.q = $('#purQ').value.trim(); v.page = 1; load(); }, 400);
  });
  $('#purStatus').addEventListener('change', function () { v.status = this.value; v.page = 1; load(); });
  $('#purMarket').addEventListener('change', function () { v.market = this.value; v.page = 1; load(); });

  await Promise.all([load(), loadBlocked()]);
};

/* ---------------- notifications ---------------- */

views.notifications = async function (root) {
  const v = { tab: 'notif', data: null, selN: new Set(), selD: new Set() };

  root.innerHTML =
    pageHead('نوتیفیکیشن و دیالوگ', 'پیام‌ها و اطلاعیه‌های اپ را برای مخاطبان تعیین‌شده مدیریت کنید.',
      '<button type="button" class="btn primary" id="notifAdd">' + ic('bell-plus', 15) + 'نوتیف جدید</button>' +
      '<button type="button" class="btn outline" id="dialogAdd">' + ic('message-plus', 15) + 'دیالوگ جدید</button>') +
    '<div class="tabs" id="notifTabs" style="margin-top:16px"></div>' +
    '<div id="notifBulk"></div>' +
    '<div id="notifBody">' + tableSkeleton(5, 8) + '</div>';

  function renderTabs() {
    const st = v.data || { notifStats: {}, dialogStats: {} };
    $('#notifTabs').innerHTML =
      '<button type="button" class="tab' + (v.tab === 'notif' ? ' active' : '') + '" data-t="notif">نوتیفیکیشن‌ها <span class="tab-count">' + faNum(st.notifStats.total || 0) + '</span></button>' +
      '<button type="button" class="tab' + (v.tab === 'dialog' ? ' active' : '') + '" data-t="dialog">دیالوگ‌های ریموت <span class="tab-count">' + faNum(st.dialogStats.total || 0) + '</span></button>';
    $$('#notifTabs .tab').forEach(function (b) {
      b.addEventListener('click', function () { v.tab = b.getAttribute('data-t'); renderTabs(); renderBulk(); renderRows(); });
    });
  }

  function renderBulk() {
    const box = $('#notifBulk');
    const sel = v.tab === 'notif' ? v.selN : v.selD;
    if (!sel.size) { box.innerHTML = ''; return; }
    box.innerHTML =
      '<div class="bulk-bar"><span class="bulk-info">' + faDig(sel.size) + ' مورد انتخاب شده</span>' +
      '<button type="button" class="btn ghost sm" data-b="clear">لغو انتخاب</button><span class="bulk-spacer"></span>' +
      '<button type="button" class="btn outline sm" data-b="on">فعال‌سازی گروهی</button>' +
      '<button type="button" class="btn outline sm" data-b="off">غیرفعال‌سازی گروهی</button>' +
      '<button type="button" class="btn danger-outline sm" data-b="del">' + ic('trash', 14) + 'حذف گروهی</button></div>';
    $$('[data-b]', box).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const act = btn.getAttribute('data-b');
        if (act === 'clear') {
          if (v.tab === 'notif') { v.selN.clear(); } else { v.selD.clear(); }
          renderBulk(); renderRows(); return;
        }
        const ids = Array.from(v.tab === 'notif' ? v.selN : v.selD);
        try {
          if (act === 'del') {
            if (!(await confirmDialog({ message: 'موارد انتخاب‌شده حذف شوند؟', danger: true, confirmLabel: 'حذف' }))) { return; }
            await api('notifications', { method: 'DELETE', body: { type: v.tab, ids: ids } });
          } else {
            await api('notifications', { method: 'PATCH', body: { type: v.tab, action: act === 'on' ? 'activate' : 'deactivate', ids: ids } });
          }
          toast('عملیات انجام شد.');
          await load();
        } catch (e) { /* handled */ }
      });
    });
  }

  function renderRows() {
    const box = $('#notifBody');
    if (v.tab === 'notif') {
      const items = v.data.notifications;
      if (!items.length) { box.innerHTML = emptyHtml('bell', 'نوتیفیکیشنی ثبت نشده است', '', ''); return; }
      let rows = '';
      items.forEach(function (n) {
        rows +=
          '<tr>' +
          '<td><input type="checkbox" class="checkbox row-sel" data-id="' + n.id + '"' + (v.selN.has(n.id) ? ' checked' : '') + '></td>' +
          '<td><div class="cell-main" style="max-width:200px;overflow:hidden;text-overflow:ellipsis">' + esc(n.title) + '</div>' + badge(NOTIF_TYPES[n.notifType] || n.notifType, NOTIF_TONE[n.notifType] || 'b-secondary') + '</td>' +
          '<td style="max-width:220px;overflow:hidden;text-overflow:ellipsis;color:var(--muted-fg)">' + esc(n.body) + '</td>' +
          '<td>' + notifTargetBadges(n) + '</td>' +
          '<td><div class="cell-main" style="font-size:12px">' + esc(scopeLabel(n)) + '</div><div class="cell-sub">' + (n.targetMarket === 'all' ? 'همه مارکت‌ها' : esc(MARKETS[n.targetMarket] || '')) + ' • ' + ttlLabel(n.expiresAt) + '</div></td>' +
          '<td>' + (n.promoCode ? '<span class="chip mono">' + esc(n.promoCode) + '</span>' : '—') + '</td>' +
          '<td><input type="checkbox" class="switch n-toggle" data-id="' + n.id + '"' + (n.isActive ? ' checked' : '') + '></td>' +
          '<td>' + faRelative(n.createdAt) + '</td>' +
          '<td><div class="td-actions">' +
            '<button type="button" class="row-btn n-edit" data-id="' + n.id + '" title="ویرایش متن و محل نمایش">' + ic('pencil', 15) + '</button>' +
            '<button type="button" class="row-btn danger n-del" data-id="' + n.id + '" title="حذف">' + ic('trash', 15) + '</button>' +
          '</div></td>' +
          '</tr>';
      });
      box.innerHTML = '<div class="table-wrap"><table class="table"><thead><tr><th style="width:36px"><input type="checkbox" class="checkbox" id="notifAll"' + (items.every(function (n) { return v.selN.has(n.id); }) ? ' checked' : '') + '></th><th>عنوان</th><th>متن</th><th>محل نمایش</th><th>مخاطبان</th><th>کد تخفیف</th><th>وضعیت</th><th>ایجاد</th><th></th></tr></thead><tbody>' + rows + '</tbody></table></div>';
      const notifAll = $('#notifAll', box);
      if (notifAll) {
        notifAll.addEventListener('change', function () {
          items.forEach(function (n) { if (notifAll.checked) { v.selN.add(n.id); } else { v.selN.delete(n.id); } });
          renderRows(); renderBulk();
        });
      }
      $$('.row-sel', box).forEach(function (cb) {
        cb.addEventListener('change', function () {
          const id = parseInt(cb.getAttribute('data-id'), 10);
          if (cb.checked) { v.selN.add(id); } else { v.selN.delete(id); }
          renderBulk();
        });
      });
      $$('.n-toggle', box).forEach(function (sw) {
        sw.addEventListener('change', async function () {
          const id = parseInt(sw.getAttribute('data-id'), 10);
          try {
            await api('notifications', { method: 'PATCH', body: { type: 'notif', action: sw.checked ? 'activate' : 'deactivate', ids: [id] } });
            toast('وضعیت تغییر کرد.');
            load();
          } catch (e) { load(); }
        });
      });
      $$('.n-edit', box).forEach(function (btn) {
        btn.addEventListener('click', function () {
          const id = parseInt(btn.getAttribute('data-id'), 10);
          const n = items.find(function (x) { return x.id === id; });
          if (!n) { return; }
          const ch = n.deliveryChannel || 'both';
          const em = openModal({
            title: 'ویرایش نوتیفیکیشن', icon: 'pencil', wide: true,
            body: '<form id="notifEditForm">' +
              inputField('عنوان *', 'title', { required: true, value: n.title }) +
              '<div style="height:12px"></div>' +
              field('متن *', '<textarea class="textarea" name="body" required>' + esc(n.body) + '</textarea>') +
              notifDisplayTargetsHtml({
                showPush: typeof n.showPush === 'boolean' ? n.showPush : (ch !== 'in_app'),
                showDashboard: typeof n.showDashboard === 'boolean' ? n.showDashboard : (ch !== 'push'),
                showInApp: typeof n.showInApp === 'boolean' ? n.showInApp : (ch !== 'push'),
              }) +
              '<label style="display:flex;align-items:center;gap:8px;margin-top:12px;cursor:pointer"><input type="checkbox" class="switch" name="isActive"' + (n.isActive ? ' checked' : '') + '>نوتیفیکیشن فعال باشد</label>' +
            '</form>',
            footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">' + ic('check', 15) + 'ذخیره تغییرات</button>',
          });
          wireNotifDisplayTargets(em.root);
          $('[data-act="cancel"]', em.root).addEventListener('click', em.close);
          $('[data-act="ok"]', em.root).addEventListener('click', async function () {
            const f = $('#notifEditForm', em.root);
            if (!String(f.title.value || '').trim() || !String(f.body.value || '').trim()) {
              toast('عنوان و متن الزامی است.', 'error');
              return;
            }
            if (!notifDisplayTargetsValid(f)) { return; }
            try {
              await api('notifications?id=' + id, {
                method: 'PATCH',
                body: Object.assign({ type: 'notif', title: f.title.value, body: f.body.value, isActive: f.isActive.checked }, notifDisplayTargetsPayload(f)),
              });
              em.close();
              toast('نوتیفیکیشن بروزرسانی شد.');
              load();
            } catch (e) { /* handled */ }
          });
        });
      });
      $$('.n-del', box).forEach(function (btn) {
        btn.addEventListener('click', async function () {
          const id = parseInt(btn.getAttribute('data-id'), 10);
          if (!(await confirmDialog({ message: 'این نوتیفیکیشن حذف شود؟', danger: true, confirmLabel: 'حذف' }))) { return; }
          try {
            await api('notifications', { method: 'DELETE', body: { type: 'notif', ids: [id] } });
            toast('حذف شد.');
            load();
          } catch (e) { /* handled */ }
        });
      });
    } else {
      const items = v.data.dialogs;
      if (!items.length) { box.innerHTML = emptyHtml('message-plus', 'دیالوگی ثبت نشده است', '', ''); return; }
      let rows = '';
      items.forEach(function (d) {
        rows +=
          '<tr>' +
          '<td><input type="checkbox" class="checkbox row-sel" data-id="' + d.id + '"' + (v.selD.has(d.id) ? ' checked' : '') + '></td>' +
          '<td><div class="cell-main" style="max-width:200px;overflow:hidden;text-overflow:ellipsis">' + esc(d.title) + '</div><div style="display:flex;gap:4px;margin-top:3px">' + badge(DIALOG_TYPES[d.dialogType] || d.dialogType, DIALOG_TONE[d.dialogType] || 'b-secondary') + (d.isMandatory ? badge('اجباری', 'b-rose') : '') + '</div></td>' +
          '<td style="max-width:240px;overflow:hidden;text-overflow:ellipsis;color:var(--muted-fg)">' + esc(d.body) + '</td>' +
          '<td><div class="cell-main" style="font-size:12px">' + esc(scopeLabel(d)) + '</div></td>' +
          '<td class="mono" style="font-size:11.5px">' + (d.maxVersionCode >= 999999 ? 'همه نسخه‌ها' : 'v' + faDig(d.minVersionCode || 1) + ' تا v' + faDig(d.maxVersionCode)) + '<div class="cell-sub">' + ttlLabel(d.endsAt) + '</div></td>' +
          '<td><input type="checkbox" class="switch d-toggle" data-id="' + d.id + '"' + (d.isActive ? ' checked' : '') + '></td>' +
          '<td>' + faDig(d.viewsCount) + ' بازدید</td>' +
          '<td><div class="td-actions"><button type="button" class="row-btn danger d-del" data-id="' + d.id + '">' + ic('trash', 15) + '</button></div></td>' +
          '</tr>';
      });
      box.innerHTML = '<div class="table-wrap"><table class="table"><thead><tr><th style="width:36px"><input type="checkbox" class="checkbox" id="dialogAll"' + (items.every(function (d) { return v.selD.has(d.id); }) ? ' checked' : '') + '></th><th>عنوان</th><th>متن</th><th>مخاطبان</th><th>نسخه‌ها</th><th>وضعیت</th><th>بازدید</th><th></th></tr></thead><tbody>' + rows + '</tbody></table></div>';
      const dialogAll = $('#dialogAll', box);
      if (dialogAll) {
        dialogAll.addEventListener('change', function () {
          items.forEach(function (d) { if (dialogAll.checked) { v.selD.add(d.id); } else { v.selD.delete(d.id); } });
          renderRows(); renderBulk();
        });
      }
      $$('.row-sel', box).forEach(function (cb) {
        cb.addEventListener('change', function () {
          const id = parseInt(cb.getAttribute('data-id'), 10);
          if (cb.checked) { v.selD.add(id); } else { v.selD.delete(id); }
          renderBulk();
        });
      });
      $$('.d-toggle', box).forEach(function (sw) {
        sw.addEventListener('change', async function () {
          const id = parseInt(sw.getAttribute('data-id'), 10);
          try {
            await api('notifications', { method: 'PATCH', body: { type: 'dialog', action: sw.checked ? 'activate' : 'deactivate', ids: [id] } });
            toast('وضعیت تغییر کرد.');
            load();
          } catch (e) { load(); }
        });
      });
      $$('.d-del', box).forEach(function (btn) {
        btn.addEventListener('click', async function () {
          const id = parseInt(btn.getAttribute('data-id'), 10);
          if (!(await confirmDialog({ message: 'این دیالوگ حذف شود؟', danger: true, confirmLabel: 'حذف' }))) { return; }
          try {
            await api('notifications', { method: 'DELETE', body: { type: 'dialog', ids: [id] } });
            toast('حذف شد.');
            load();
          } catch (e) { /* handled */ }
        });
      });
    }
  }

  async function load() {
    try {
      v.data = await api('notifications');
      renderTabs(); renderBulk(); renderRows();
    } catch (e) { /* handled */ }
  }

  $('#notifAdd').addEventListener('click', function () {
    const pickerRoot = document.createElement('div');
    let picker = null;
    const m = openModal({
      title: 'نوتیفیکیشن جدید', icon: 'bell-plus', wide: true,
      body: '<form id="notifCreateForm"><div class="form-grid">' +
        inputField('عنوان *', 'title', { required: true }) +
        selectField2('نوع', 'notifType', Object.keys(NOTIF_TYPES).map(function (k) { return [k, NOTIF_TYPES[k]]; }), 'info') +
        selectField2('مخاطبان', 'targetScope', Object.keys(SCOPES).map(function (k) { return [k, SCOPES[k]]; }), 'all') +
        selectField2('مارکت', 'targetMarket', [['all', 'همه'], ['bazaar', 'کافه‌بازار'], ['myket', 'مایکت'], ['direct', 'مستقیم']], 'all') +
        inputField('کد تخفیف (اختیاری)', 'promoCode', { ltr: true }) +
        inputField('متن دکمه (اختیاری)', 'actionText', { ltr: true }) +
        inputField('لینک دکمه (اختیاری)', 'actionUrl', { ltr: true }) +
        '</div><div style="height:14px"></div>' +
        field('متن *', '<textarea class="textarea" name="body" required></textarea>') +
        notifDisplayTargetsHtml() +
        notifExtrasHtml() +
        '<div id="notifUserPickerBox" style="display:none;margin-top:14px">' +
        field('انتخاب کاربران هدف', '<div id="notifUserPicker"></div>', 'با انتخاب «کاربر مشخص»، فهرست کامل کاربران با مشخصات نمایش داده می‌شود') +
        '</div>' +
        '</form>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">' + ic('check', 15) + 'ایجاد نوتیفیکیشن</button>',
    });
    const scopeSel = $('[name="targetScope"]', m.root);
    const pickerBox = $('#notifUserPickerBox', m.root);
    function syncPicker() {
      if (scopeSel.value === 'user') {
        pickerBox.style.display = '';
        if (!picker) {
          $('#notifUserPicker', m.root).appendChild(pickerRoot);
          picker = createUserPicker(pickerRoot, {});
        }
      } else {
        pickerBox.style.display = 'none';
      }
    }
    scopeSel.addEventListener('change', syncPicker);
    syncPicker();
    wireNotifExtras(m.root);
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const f = $('#notifCreateForm', m.root);
      if (!notifDisplayTargetsValid(f)) { return; }
      const body = Object.assign({ type: 'notif', title: f.title.value, body: f.body.value, notifType: f.notifType.value, targetScope: f.targetScope.value, targetMarket: f.targetMarket.value, promoCode: f.promoCode.value, actionText: f.actionText.value, actionUrl: f.actionUrl.value }, notifDisplayTargetsPayload(f), notifExtrasPayload(f));
      if (f.targetScope.value === 'user') {
        if (!picker || !picker.getSelectedIds().length) {
          toast('برای ارسال به کاربر مشخص، حداقل یک کاربر از فهرست انتخاب کنید.', 'error');
          return;
        }
        body.targetUserIds = picker.getSelectedIds();
      }
      try {
        await api('notifications', { method: 'POST', body: body });
        m.close(); toast('نوتیفیکیشن ایجاد شد.'); load();
      } catch (e) { /* handled */ }
    });
  });

  $('#dialogAdd').addEventListener('click', function () {
    const pickerRoot = document.createElement('div');
    let picker = null;
    const m = openModal({
      title: 'دیالوگ ریموت جدید', icon: 'message-plus', wide: true,
      body: '<form id="dialogCreateForm"><div class="form-grid">' +
        inputField('عنوان *', 'title', { required: true }) +
        selectField2('نوع', 'dialogType', Object.keys(DIALOG_TYPES).map(function (k) { return [k, DIALOG_TYPES[k]]; }), 'info') +
        selectField2('مخاطبان', 'targetScope', Object.keys(SCOPES).map(function (k) { return [k, SCOPES[k]]; }), 'all') +
        selectField2('مارکت', 'targetMarket', [['all', 'همه'], ['bazaar', 'کافه‌بازار'], ['myket', 'مایکت'], ['direct', 'مستقیم']], 'all') +
        inputField('کد تخفیف', 'promoCode', { ltr: true }) +
        inputField('متن CTA', 'ctaText', { ltr: true }) +
        inputField('لینک CTA', 'ctaUrl', { ltr: true }) +
        inputField('حداقل نسخه', 'minVersionCode', { ltr: true, type: 'number', value: '1', min: 1, hint: 'پیش‌فرض ۱ = همه نسخه‌ها' }) +
        inputField('حداکثر نسخه', 'maxVersionCode', { ltr: true, type: 'number', value: '999999', min: 1, hint: 'پیش‌فرض 999999 = همه نسخه‌ها' }) +
        '</div><div style="height:14px"></div>' +
        field('متن *', '<textarea class="textarea" name="body" required></textarea>') +
        notifExtrasHtml() +
        '<div id="dialogUserPickerBox" style="display:none;margin-top:14px">' +
        field('انتخاب کاربران هدف', '<div id="dialogUserPicker"></div>', 'با انتخاب «کاربر مشخص»، فهرست کامل کاربران با مشخصات نمایش داده می‌شود') +
        '</div>' +
        '<label style="display:flex;align-items:center;gap:8px;margin-top:12px;cursor:pointer"><input type="checkbox" class="switch" name="isMandatory">نمایش اجباری <span class="hint">کاربر بدون تایید، نمی‌تواند دیالوگ را ببندد.</span></label>' +
        '</form>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">' + ic('check', 15) + 'ایجاد دیالوگ</button>',
    });
    const scopeSel = $('[name="targetScope"]', m.root);
    const pickerBox = $('#dialogUserPickerBox', m.root);
    function syncPicker() {
      if (scopeSel.value === 'user') {
        pickerBox.style.display = '';
        if (!picker) {
          $('#dialogUserPicker', m.root).appendChild(pickerRoot);
          picker = createUserPicker(pickerRoot, {});
        }
      } else {
        pickerBox.style.display = 'none';
      }
    }
    scopeSel.addEventListener('change', syncPicker);
    syncPicker();
    wireNotifExtras(m.root);
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const f = $('#dialogCreateForm', m.root);
      const body = Object.assign({ type: 'dialog', title: f.title.value, body: f.body.value, dialogType: f.dialogType.value, targetScope: f.targetScope.value, targetMarket: f.targetMarket.value, promoCode: f.promoCode.value, ctaText: f.ctaText.value, ctaUrl: f.ctaUrl.value, minVersionCode: parseInt(f.minVersionCode.value, 10) || 0, maxVersionCode: parseInt(f.maxVersionCode.value, 10) || 0, isMandatory: f.isMandatory.checked }, notifExtrasPayload(f));
      if (f.targetScope.value === 'user') {
        if (!picker || !picker.getSelectedIds().length) {
          toast('برای نمایش به کاربر مشخص، حداقل یک کاربر از فهرست انتخاب کنید.', 'error');
          return;
        }
        body.targetUserIds = picker.getSelectedIds();
      }
      try {
        await api('notifications', { method: 'POST', body: body });
        m.close(); toast('دیالوگ ایجاد شد.'); load();
      } catch (e) { /* handled */ }
    });
  });

  await load();
};

/* ---------------- spam ---------------- */

views.spam = async function (root) {
  const v = {
    tab: state.spamInitialTab || 'reports',
    status: state.spamInitialStatus || '',
    ruleStatus: '',
    kind: '', q: '', page: 1, data: null,
    selR: new Set(), selU: new Set(), timer: null,
  };
  state.spamInitialTab = null;
  state.spamInitialStatus = null;

  root.innerHTML =
    pageHead('بانک اسپم، تبلیغات و کلاهبرداری', 'گزارش‌ها و قواعد جدید ابتدا در حالت در انتظار تایید قرار می‌گیرند و پس از تایید مدیر برای کاربران در دسترس و فعال می‌شوند.',
      '<button type="button" class="btn outline" id="spamImport">' + ic('upload', 15) + 'درون‌ریزی گروهی</button>' +
      '<button type="button" class="btn primary" id="spamAdd">' + ic('shield-plus', 15) + 'افزودن قاعده</button>') +
    '<div class="tiles-grid" id="spamMini">' +
      '<div class="mini-tile"><div class="skeleton" style="height:32px"></div></div>'.repeat(4) +
    '</div>' +
    '<div class="tabs" id="spamTabs" style="margin-top:16px"></div>' +
    '<div class="filter-bar" id="spamFilter"></div>' +
    '<div id="spamBulk"></div>' +
    '<div id="spamBody">' + tableSkeleton(6, 8) + '</div>' +
    '<div id="spamPagination"></div>';

  function renderMini() {
    const rs = v.data.reportStats, us = v.data.ruleStats;
    const tile = function (icon, tone, label, val) {
      return '<div class="mini-tile"><span class="tile-ico ' + tone + '">' + ic(icon, 20) + '</span><div><div class="tile-label">' + label + '</div><div class="tile-value">' + val + '</div></div></div>';
    };
    $('#spamMini').innerHTML =
      tile('clock', 't-amber', 'گزارش‌های در انتظار', faNum(rs.pending)) +
      tile('alert-triangle', 't-rose', 'قواعد در انتظار تایید', faNum(us.pending || 0)) +
      tile('shield-check', 't-emerald', 'قواعد تاییدشده فعال', faNum(us.active)) +
      tile('hash', 't-violet', 'پیش‌شماره / کلیدواژه', faNum(us.prefixes) + ' / ' + faNum(us.keywords));
  }

  function renderTabs() {
    const pendR = v.data && v.data.reportStats ? v.data.reportStats.pending : 0;
    const pendU = v.data && v.data.ruleStats ? (v.data.ruleStats.pending || 0) : 0;
    $('#spamTabs').innerHTML =
      '<button type="button" class="tab' + (v.tab === 'reports' ? ' active' : '') + '" data-t="reports">گزارش‌های مردمی' +
      (pendR ? ' <span class="tab-count warn">' + faNum(pendR) + '</span>' : '') + '</button>' +
      '<button type="button" class="tab' + (v.tab === 'rules' ? ' active' : '') + '" data-t="rules">بانک قواعد' +
      (pendU ? ' <span class="tab-count warn">' + faNum(pendU) + '</span>' : '') + '</button>' +
      '<button type="button" class="tab' + (v.tab === 'categories' ? ' active' : '') + '" data-t="categories">دسته‌بندی پیش‌شماره‌ها</button>';
    $$('#spamTabs .tab').forEach(function (b) {
      b.addEventListener('click', function () { v.tab = b.getAttribute('data-t'); v.page = 1; renderTabs(); renderFilter(); renderBulk(); renderRows(); });
    });
  }

  function renderFilter() {
    const box = $('#spamFilter');
    let inner = '';
    if (v.tab === 'reports') {
      inner =
        '<select class="select" id="spamStatus" style="width:160px">' + optList([['', 'همه'], ['pending', 'در انتظار'], ['approved', 'تاییدشده'], ['rejected', 'ردشده']], v.status) + '</select>' +
        '<select class="select" id="spamKind" style="width:190px">' + optList([['', 'همه انواع'], ['ad_spam', 'تبلیغات و اسپم'], ['suspicious_fraud', 'مشکوک و کلاهبرداری']], v.kind) + '</select>';
    } else if (v.tab === 'rules') {
      inner =
        '<select class="select" id="spamRuleStatus" style="width:170px">' + optList([['', 'همه وضعیت‌ها'], ['pending', 'در انتظار تایید'], ['approved', 'تاییدشده'], ['rejected', 'ردشده']], v.ruleStatus) + '</select>' +
        '<select class="select" id="spamKind" style="width:190px">' + optList([['', 'همه انواع'], ['ad_spam', 'تبلیغات و اسپم'], ['suspicious_fraud', 'مشکوک و کلاهبرداری']], v.kind) + '</select>';
    } else {
      inner = '<span class="filter-count" style="margin-right:auto">پیش‌شماره‌ای که مدیر دسته‌بندی کند، در همه اپ‌ها با دسته درست نمایش داده می‌شود (حتی پیام‌های قبلی دوباره دسته‌بندی می‌شوند).</span>';
    }
    inner += '<div class="search-box"><span class="search-ico">' + ic('search', 15) + '</span><input class="input" id="spamQ" value="' + esc(v.q) + '" placeholder="' + (v.tab === 'reports' ? 'جستجوی شماره فرستنده یا متن...' : 'جستجوی مقدار یا یادداشت قاعده...') + '"></div>' +
      '<span class="filter-count">مجموع ' + faDig(v.tab === 'reports' ? v.data.reportTotal : v.data.ruleTotal) + (v.tab === 'reports' ? ' گزارش' : ' قاعده') + '</span>';
    box.innerHTML = inner;
    const st = $('#spamStatus');
    if (st) { st.addEventListener('change', function () { v.status = st.value; v.page = 1; load(); }); }
    const str = $('#spamRuleStatus');
    if (str) { str.addEventListener('change', function () { v.ruleStatus = str.value; v.page = 1; load(); }); }
    const kd = $('#spamKind');
    if (kd) { kd.addEventListener('change', function () { v.kind = kd.value; v.page = 1; load(); }); }
    $('#spamQ').addEventListener('input', function () {
      clearTimeout(v.timer);
      v.timer = setTimeout(function () { v.q = $('#spamQ').value.trim(); v.page = 1; load(); }, 350);
    });
  }

  function renderBulk() {
    const box = $('#spamBulk');
    if (v.tab === 'categories') { box.innerHTML = ''; return; }
    const sel = v.tab === 'reports' ? v.selR : v.selU;
    if (!sel.size) { box.innerHTML = ''; return; }
    let html =
      '<div class="bulk-bar"><span class="bulk-info">' + faDig(sel.size) + ' مورد انتخاب شده</span>' +
      '<button type="button" class="btn ghost sm" data-b="clear">لغو انتخاب</button><span class="bulk-spacer"></span>';
    if (v.tab === 'reports') {
      html +=
        '<button type="button" class="btn primary sm" data-b="approve">' + ic('check-circle', 14) + 'تایید (' + faDig(sel.size) + ')</button>' +
        '<button type="button" class="btn outline sm" data-b="reject">' + ic('x-circle', 14) + 'رد</button>' +
        '<button type="button" class="btn outline sm" data-b="reopen">' + ic('rotate-ccw', 14) + 'بازگشت به انتظار</button>' +
        '<button type="button" class="btn outline sm" data-b="switch">' + ic('arrow-left-right', 14) + 'تغییر دسته</button>' +
        '<button type="button" class="btn danger-outline sm" data-b="delete">' + ic('trash', 14) + 'حذف</button>';
    } else {
      html +=
        '<button type="button" class="btn primary sm" data-b="rule_approve">' + ic('check-circle', 14) + 'تایید و انتشار (' + faDig(sel.size) + ')</button>' +
        '<button type="button" class="btn outline sm" data-b="rule_reject">' + ic('x-circle', 14) + 'رد</button>' +
        '<button type="button" class="btn outline sm" data-b="rule_reopen">' + ic('rotate-ccw', 14) + 'بازگشت به انتظار</button>' +
        '<button type="button" class="btn outline sm" data-b="on">فعال‌سازی</button>' +
        '<button type="button" class="btn outline sm" data-b="off">غیرفعال‌سازی</button>' +
        '<button type="button" class="btn danger-outline sm" data-b="delete">' + ic('trash', 14) + 'حذف گروهی</button>';
    }
    html += '</div>';
    box.innerHTML = html;

    $$('[data-b]', box).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const act = btn.getAttribute('data-b');
        const isReports = v.tab === 'reports';
        const sel = isReports ? v.selR : v.selU;
        if (act === 'clear') { sel.clear(); renderBulk(); renderRows(); return; }
        const ids = Array.from(sel);
        try {
          if (act === 'delete') {
            if (!(await confirmDialog({ message: 'موارد انتخاب‌شده حذف شوند؟', danger: true, confirmLabel: 'حذف' }))) { return; }
            await api('spam', { method: 'DELETE', body: { type: isReports ? 'report' : 'rules', ids: ids } });
          } else if (act === 'approve' && isReports) {
            const bm = openModal({
              title: 'تایید گروهی گزارش‌ها', icon: 'check-circle', iconTone: 't-emerald',
              body: '<p style="font-size:13px;margin:0 0 12px">' + faDig(ids.length) + ' گزارش تایید و به بانک قواعد اضافه می‌شوند.</p>' +
                '<form id="bulkApproveForm">' + selectField2('دسته‌بندی در بانک قواعد', 'reportKind', [['ad_spam', 'تبلیغات و اسپم'], ['suspicious_fraud', 'مشکوک و کلاهبرداری']], 'ad_spam') + '</form>',
              footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">' + ic('check-circle', 15) + 'تایید و افزودن</button>',
            });
            $('[data-act="cancel"]', bm.root).addEventListener('click', bm.close);
            $('[data-act="ok"]', bm.root).addEventListener('click', async function () {
              const kind = $('#bulkApproveForm', bm.root).reportKind.value || 'ad_spam';
              try {
                await api('spam', { method: 'PATCH', body: { type: 'report', action: 'approve', ids: ids, reportKind: kind } });
                bm.close();
                toast('گزارش‌ها تایید و به بانک قواعد اضافه شدند.');
                sel.clear();
                await load();
                refreshPendingPill();
              } catch (e) { /* handled */ }
            });
            return;
          } else if (act === 'rule_approve' || act === 'rule_reject' || act === 'rule_reopen') {
            await api('spam', { method: 'PATCH', body: { type: 'rule_moderate', action: act.replace('rule_', ''), ids: ids } });
          } else if (act === 'switch') {
            const newKind = v.data.reports.find(function (r) { return r.id === ids[0]; });
            const target = (newKind && newKind.reportKind === 'ad_spam') ? 'suspicious_fraud' : 'ad_spam';
            await api('spam', { method: 'PATCH', body: { type: 'report', action: 'switch_kind', ids: ids, reportKind: target } });
          } else if (act === 'on' || act === 'off') {
            await api('spam', { method: 'PATCH', body: { type: 'rule_toggle', ids: ids, isActive: act === 'on' } });
          } else {
            await api('spam', { method: 'PATCH', body: { type: 'report', action: act, ids: ids } });
          }
          toast('عملیات انجام شد.');
          sel.clear();
          await load();
          refreshPendingPill();
        } catch (e) { /* handled */ }
      });
    });
  }

  function reviewAndApproveReport(r) {
    const bodyHtml = r.sampleBody
      ? '<div class="warn-box" style="margin-bottom:12px;white-space:pre-wrap;word-break:break-word;line-height:1.7"><strong>متن پیامک گزارش‌شده:</strong><div style="margin-top:6px">' + esc(r.sampleBody) + '</div></div>'
      : '<div class="warn-box" style="margin-bottom:12px;color:var(--muted-fg)">متن پیامکی برای این گزارش ثبت نشده است.</div>';
    const m = openModal({
      title: 'بررسی و تایید گزارش', icon: 'check-circle', iconTone: 't-emerald',
      body:
        '<div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:10px">' +
          '<span class="chip mono" dir="ltr">' + esc(r.sender) + '</span>' +
          badge(faDig(r.reportCount) + ' گزارش', 'b-secondary') +
          '<span class="cell-sub">گزارش‌دهنده: ' + esc(r.reporterName || 'کاربر') + '</span>' +
        '</div>' +
        bodyHtml +
        '<form id="reportApproveForm">' +
          selectField2('دسته‌بندی در بانک قواعد', 'reportKind', [['ad_spam', 'تبلیغات و اسپم'], ['suspicious_fraud', 'مشکوک و کلاهبرداری']], 'ad_spam') +
        '</form>' +
        '<p class="hint" style="margin:6px 0 0">با تایید، این فرستنده در دسته انتخاب‌شده به بانک قواعد سراسری اضافه می‌شود.</p>',
      footer:
        '<button type="button" class="btn outline" data-act="cancel">انصراف</button>' +
        '<button type="button" class="btn danger-outline" data-act="reject">' + ic('x-circle', 15) + 'رد گزارش</button>' +
        '<button type="button" class="btn primary" data-act="approve">' + ic('check-circle', 15) + 'تایید و افزودن به بانک</button>',
    });
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="reject"]', m.root).addEventListener('click', async function () {
      try {
        await api('spam', { method: 'PATCH', body: { type: 'report', action: 'reject', ids: [r.id] } });
        m.close();
        toast('گزارش رد شد.');
        load();
        refreshPendingPill();
      } catch (e) { /* handled */ }
    });
    $('[data-act="approve"]', m.root).addEventListener('click', async function () {
      const kind = $('#reportApproveForm', m.root).reportKind.value || 'ad_spam';
      try {
        await api('spam', { method: 'PATCH', body: { type: 'report', action: 'approve', ids: [r.id], reportKind: kind } });
        m.close();
        toast('گزارش تایید و به بانک قواعد اضافه شد.');
        load();
        refreshPendingPill();
      } catch (e) { /* handled */ }
    });
  }

  function reportMenu(r) {
    const items = [];
    if (r.status === 'pending') {
      items.push(
        { id: 'approve', label: 'بررسی متن و تایید...', icon: 'check-circle', onClick: function () { reviewAndApproveReport(r); } },
        { id: 'reject', label: 'رد گزارش', icon: 'x-circle', onClick: async function () {
          try { await api('spam', { method: 'PATCH', body: { type: 'report', action: 'reject', ids: [r.id] } }); toast('گزارش رد شد.'); load(); refreshPendingPill(); } catch (e) { }
        } }
      );
    } else {
      items.push({ id: 'reopen', label: 'بازگشت به صف انتظار', icon: 'rotate-ccw', onClick: async function () {
        try { await api('spam', { method: 'PATCH', body: { type: 'report', action: 'reopen', ids: [r.id] } }); toast('گزارش به صف انتظار بازگشت.'); load(); refreshPendingPill(); } catch (e) { }
      } });
    }
    items.push(
      { id: 'edit', label: 'ویرایش گزارش', icon: 'pencil', onClick: function () { editReport(r); } },
      '-',
      { id: 'del', label: 'حذف', icon: 'trash', danger: true, onClick: async function () {
        if (!(await confirmDialog({ message: 'این گزارش حذف شود؟', danger: true, confirmLabel: 'حذف' }))) { return; }
        try { await api('spam', { method: 'DELETE', body: { type: 'report', ids: [r.id] } }); toast('حذف شد.'); load(); } catch (e) { }
      } }
    );
    return items;
  }

  function editReport(r) {
    const m = openModal({
      title: 'ویرایش گزارش', icon: 'pencil',
      body: (r.sampleBody ? '<div class="warn-box" style="white-space:pre-wrap;word-break:break-word;line-height:1.7"><strong>متن پیامک گزارش‌شده:</strong><br>' + esc(r.sampleBody) + '</div>' : '') +
      '<form id="reportEditForm"><div class="form-grid">' +
        inputField('شماره فرستنده *', 'sender', { ltr: true, required: true, value: r.sender }) +
        selectField2('دسته گزارش', 'reportKind', [['ad_spam', 'تبلیغات و اسپم'], ['suspicious_fraud', 'مشکوک و کلاهبرداری']], r.status === 'pending' ? 'ad_spam' : (r.reportKind || 'ad_spam')) +
        selectField2('وضعیت بررسی', 'status', [['pending', 'در انتظار بررسی'], ['approved', 'تاییدشده'], ['rejected', 'ردشده']], r.status) +
        '</div><div class="warn-box">با انتخاب «تاییدشده»، فرستنده به‌صورت خودکار به بانک قواعد مسدودسازی اضافه می‌شود.</div></form>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">ذخیره گزارش</button>',
    });
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const f = $('#reportEditForm', m.root);
      try {
        await api('spam/' + r.id + '?type=report_edit', { method: 'PATCH', body: { sender: f.sender.value.trim(), reportKind: f.reportKind.value, status: f.status.value } });
        m.close(); toast('گزارش ذخیره شد.'); load(); refreshPendingPill();
      } catch (e) { /* handled */ }
    });
  }

  function renderRows() {
    const box = $('#spamBody');
    if (v.tab === 'categories') {
      const items = v.data.categoryRules || [];
      let rows = '';
      items.forEach(function (c) {
        rows +=
          '<tr>' +
          '<td><span class="chip mono" dir="ltr">' + esc(c.prefix) + '</span></td>' +
          '<td>' + catBadge(c.category) + '</td>' +
          '<td>' + esc(c.labelFa || '—') + '</td>' +
          '<td>' + (c.isActive ? badge('فعال', 'b-emerald') : badge('غیرفعال', 'b-secondary')) + '</td>' +
          '<td>' + faDate(c.createdAt, false) + '</td>' +
          '<td class="row-actions">' +
            '<button type="button" class="icon-btn" data-cat="' + c.id + '" data-a="edit" title="ویرایش">' + ic('pencil', 14) + '</button>' +
            '<button type="button" class="icon-btn" data-cat="' + c.id + '" data-a="toggle" title="' + (c.isActive ? 'غیرفعال‌کردن' : 'فعال‌کردن') + '">' + ic(c.isActive ? 'eye-off' : 'eye', 14) + '</button>' +
            '<button type="button" class="icon-btn" data-cat="' + c.id + '" data-a="del" title="حذف">' + ic('trash', 14) + '</button>' +
          '</td></tr>';
      });
      box.innerHTML =
        '<div class="bulk-bar" style="margin-bottom:12px"><button type="button" class="btn primary sm" id="catAdd">' + ic('plus', 14) + 'افزودن دسته‌بندی سرشماره</button>' +
        '<span class="filter-count">هر شماره یا نام سرشماره (حتی شماره‌های ذخیره‌شده در مخاطبین مثل «+989383001576» یا «ENBank») را می‌توانید به هر یک از بخش‌های اپ (مخاطب‌ها، غیرمخاطب، بانکی، کد تایید، قبوض، خدماتی، مشکوک یا تبلیغات) منتقل کنید.</span></div>' +
        (items.length
          ? '<div class="table-wrap"><table class="table"><thead><tr><th>شماره یا نام سرشماره</th><th>دسته‌بندی</th><th>توضیح</th><th>وضعیت</th><th>تاریخ</th><th></th></tr></thead><tbody>' + rows + '</tbody></table></div>'
          : emptyHtml('hash', 'قاعده‌ای ثبت نشده', 'سرشماره‌ها و پیش‌شماره‌های بانک‌ها، قبوض و خدمات (مانند ENBank یا 9876) را اضافه کنید تا دسته‌بندی همه کاربران خودکار شود.'));
      $('#spamPagination').innerHTML = '';
      $('#catAdd').addEventListener('click', function () { openCategoryRuleModal(null); });
      $$('#spamBody [data-cat]').forEach(function (btn) {
        btn.addEventListener('click', function () {
          const id = parseInt(btn.getAttribute('data-cat'), 10);
          const a = btn.getAttribute('data-a');
          const item = items.filter(function (x) { return x.id === id; })[0];
          if (!item) return;
          if (a === 'edit') { openCategoryRuleModal(item); }
          if (a === 'toggle') {
            api('spam', { method: 'PATCH', body: { type: 'category_rule_toggle', ids: [id], isActive: !item.isActive } }).then(load).catch(function () {});
          }
          if (a === 'del') {
            confirmDialog({ message: 'قاعده دسته‌بندی «' + item.prefix + '» حذف شود؟ پیامک‌های این پیش‌شماره با دسته‌بندی خودکار عادی ادامه می‌دهند.', danger: true, confirmLabel: 'حذف' }).then(function (ok) {
              if (ok) { api('spam', { method: 'DELETE', body: { ids: [id], ruleType: 'category_rule' } }).then(load).catch(function () {}); }
            });
          }
        });
      });
      return;
    }
    if (v.tab === 'reports') {
      const items = v.data.reports;
      if (!items.length) { box.innerHTML = emptyHtml('shield-check', 'گزارشی یافت نشد', 'گزارش‌های جدید کاربران اپ اینجا نمایش داده می‌شوند.'); $('#spamPagination').innerHTML = ''; return; }
      let rows = '';
      items.forEach(function (r) {
        rows +=
          '<tr>' +
          '<td><input type="checkbox" class="checkbox row-sel" data-id="' + r.id + '"' + (v.selR.has(r.id) ? ' checked' : '') + '></td>' +
          '<td><span class="chip mono" dir="ltr">' + esc(r.sender) + '</span>' +
            (r.sampleBody ? '<div class="sms-preview">' + esc(r.sampleBody) + '</div>' : '<div class="cell-sub" style="margin-top:4px;opacity:.65">بدون متن پیامک</div>') + '</td>' +
          '<td>' + kindBadge(r.reportKind) + '</td>' +
          '<td>' + badge(faDig(r.reportCount) + ' گزارش', 'b-secondary') + '</td>' +
          '<td><div class="cell-main" style="font-size:12.5px">' + esc(r.reporterName) + '</div></td>' +
          '<td>' + faRelative(r.lastReportedAt) + '</td>' +
          '<td>' + (r.status === 'pending' ? badge('در انتظار', 'b-amber') : r.status === 'approved' ? badge('تاییدشده', 'b-emerald') : badge('ردشده', 'b-rose')) + '</td>' +
          '<td><div class="td-actions">' +
            (r.status === 'pending' ? '<button type="button" class="btn primary sm row-approve" title="بررسی متن و تایید">' + ic('check-circle', 13) + 'بررسی و تایید</button>' : '') +
            '<div class="row-dd"><button type="button" class="row-dd-btn row-menu" aria-label="عملیات">' + ic('more', 16) + '</button></div></div></td>' +
          '</tr>';
      });
      box.innerHTML = '<div class="table-wrap"><table class="table"><thead><tr><th style="width:36px"><input type="checkbox" class="checkbox" id="spamRepAll"' + (items.every(function (r) { return v.selR.has(r.id); }) ? ' checked' : '') + '></th><th>سرشماره و متن پیامک</th><th>نوع</th><th>تعداد گزارش</th><th>گزارش‌دهنده</th><th>آخرین گزارش</th><th>وضعیت</th><th></th></tr></thead><tbody>' + rows + '</tbody></table></div>';
      const spamRepAll = $('#spamRepAll', box);
      if (spamRepAll) {
        spamRepAll.addEventListener('change', function () {
          items.forEach(function (r) { if (spamRepAll.checked) { v.selR.add(r.id); } else { v.selR.delete(r.id); } });
          renderRows(); renderBulk();
        });
      }
      $$('.row-sel', box).forEach(function (cb) {
        cb.addEventListener('change', function () {
          const id = parseInt(cb.getAttribute('data-id'), 10);
          if (cb.checked) { v.selR.add(id); } else { v.selR.delete(id); }
          renderBulk();
        });
      });
      $$('.row-approve', box).forEach(function (btn) {
        btn.addEventListener('click', function () {
          const tr = btn.closest('tr');
          const cb = tr ? $('.row-sel', tr) : null;
          const id = cb ? parseInt(cb.getAttribute('data-id'), 10) : 0;
          const rep = items.find(function (x) { return x.id === id; });
          if (rep) { reviewAndApproveReport(rep); }
        });
      });
      $$('.row-menu', box).forEach(function (btn, i) {
        btn.addEventListener('click', function (e) { e.stopPropagation(); openRowMenu(btn, reportMenu(items[i])); });
      });
      const pg = $('#spamPagination');
      if (v.data.reportTotalPages > 1) {
        pg.innerHTML = paginationHtml(v.data.reportPage, v.data.reportTotalPages, v.data.reportTotal, 'گزارش');
        bindPagination(pg, function (p) { v.page = p; load(); });
      } else { pg.innerHTML = ''; }
    } else {
      const items = v.data.rules;
      const rulesActionBar =
        '<div class="bulk-bar" style="margin-bottom:12px">' +
          '<button type="button" class="btn primary sm" id="spamRuleAddInline">' + ic('shield-plus', 14) + 'افزودن قاعده جدید</button>' +
          '<button type="button" class="btn outline sm" id="spamRuleImportInline">' + ic('upload', 14) + 'درون‌ریزی گروهی</button>' +
          '<span class="filter-count" style="margin-right:auto">قواعد جدید ابتدا «در انتظار تایید» هستند و فقط پس از تایید مدیر برای کاربران فعال و ارسال می‌شوند.</span>' +
        '</div>';
      if (!items.length) {
        box.innerHTML = rulesActionBar + emptyHtml('shield-check', 'قاعده‌ای یافت نشد', 'برای افزودن قاعده جدید از دکمه «افزودن قاعده جدید» استفاده کنید.');
        $('#spamRuleAddInline').addEventListener('click', openAddRuleModal);
        $('#spamRuleImportInline').addEventListener('click', openImportRuleModal);
        $('#spamPagination').innerHTML = '';
        return;
      }
      let rows = '';
      items.forEach(function (u) {
        const st = u.status || (u.isActive ? 'approved' : 'pending');
        const stBadge = st === 'pending'
          ? badge('در انتظار تایید', 'b-amber')
          : st === 'approved'
            ? badge('تاییدشده', 'b-emerald')
            : badge('ردشده', 'b-rose');
        const modBtns = st === 'pending'
          ? '<button type="button" class="btn primary sm u-approve" data-id="' + u.id + '" title="تایید و انتشار برای کاربران">' + ic('check-circle', 13) + 'تایید</button>' +
            '<button type="button" class="row-btn u-reject" data-id="' + u.id + '" title="رد قاعده">' + ic('x-circle', 15) + '</button>'
          : st === 'rejected'
            ? '<button type="button" class="row-btn u-approve" data-id="' + u.id + '" title="تایید و انتشار">' + ic('check-circle', 15) + '</button>' +
              '<button type="button" class="row-btn u-reopen" data-id="' + u.id + '" title="بازگشت به انتظار">' + ic('rotate-ccw', 15) + '</button>'
            : '<button type="button" class="row-btn u-reopen" data-id="' + u.id + '" title="بازگشت به انتظار">' + ic('rotate-ccw', 15) + '</button>';
        rows +=
          '<tr>' +
          '<td><input type="checkbox" class="checkbox row-sel" data-id="' + u.id + '"' + (v.selU.has(u.id) ? ' checked' : '') + '></td>' +
          '<td>' + (/^\d+%?$/.test(u.value) ? '<span class="chip mono">' + esc(u.value) + '</span>' : '<div class="cell-main">' + esc(u.value) + '</div>') + '</td>' +
          '<td>' + ruleTypeBadge(u.ruleType) + '</td>' +
          '<td>' + kindBadge(u.reportKind) + '</td>' +
          '<td>' + badge(SOURCES[u.source] || esc(u.source), 'b-secondary') + '</td>' +
          '<td>' + stBadge + '</td>' +
          '<td style="max-width:160px;overflow:hidden;text-overflow:ellipsis;color:var(--muted-fg)">' + esc(u.note || '—') + '</td>' +
          '<td><input type="checkbox" class="switch u-toggle" data-id="' + u.id + '"' + (u.isActive ? ' checked' : '') + (st !== 'approved' ? ' disabled title="ابتدا قاعده را تایید کنید"' : '') + '></td>' +
          '<td>' + faDate(u.createdAt, false) + '</td>' +
          '<td><div class="td-actions">' +
            modBtns +
            '<button type="button" class="row-btn u-edit" data-id="' + u.id + '" title="ویرایش">' + ic('pencil', 15) + '</button>' +
            '<button type="button" class="row-btn danger u-del" data-id="' + u.id + '" title="حذف">' + ic('trash', 15) + '</button>' +
          '</div></td>' +
          '</tr>';
      });
      box.innerHTML = rulesActionBar +
        '<div class="table-wrap"><table class="table"><thead><tr><th style="width:36px"><input type="checkbox" class="checkbox" id="spamRulesAll"' + (items.every(function (u) { return v.selU.has(u.id); }) ? ' checked' : '') + '></th><th>مقدار</th><th>نوع قاعده</th><th>دسته</th><th>منبع</th><th>وضعیت تایید</th><th>یادداشت</th><th>فعال</th><th>تاریخ</th><th></th></tr></thead><tbody>' + rows + '</tbody></table></div>';
      $('#spamRuleAddInline').addEventListener('click', openAddRuleModal);
      $('#spamRuleImportInline').addEventListener('click', openImportRuleModal);
      const spamRulesAll = $('#spamRulesAll', box);
      if (spamRulesAll) {
        spamRulesAll.addEventListener('change', function () {
          items.forEach(function (u) { if (spamRulesAll.checked) { v.selU.add(u.id); } else { v.selU.delete(u.id); } });
          renderRows(); renderBulk();
        });
      }
      $$('.row-sel', box).forEach(function (cb) {
        cb.addEventListener('change', function () {
          const id = parseInt(cb.getAttribute('data-id'), 10);
          if (cb.checked) { v.selU.add(id); } else { v.selU.delete(id); }
          renderBulk();
        });
      });
      $$('.u-approve', box).forEach(function (btn) {
        btn.addEventListener('click', async function () {
          const id = parseInt(btn.getAttribute('data-id'), 10);
          try {
            await api('spam', { method: 'PATCH', body: { type: 'rule_moderate', action: 'approve', ids: [id] } });
            toast('قاعده تایید و برای کاربران منتشر شد.');
            await load();
            refreshPendingPill();
          } catch (e) { /* handled */ }
        });
      });
      $$('.u-reject', box).forEach(function (btn) {
        btn.addEventListener('click', async function () {
          const id = parseInt(btn.getAttribute('data-id'), 10);
          try {
            await api('spam', { method: 'PATCH', body: { type: 'rule_moderate', action: 'reject', ids: [id] } });
            toast('قاعده رد شد.');
            await load();
            refreshPendingPill();
          } catch (e) { /* handled */ }
        });
      });
      $$('.u-reopen', box).forEach(function (btn) {
        btn.addEventListener('click', async function () {
          const id = parseInt(btn.getAttribute('data-id'), 10);
          try {
            await api('spam', { method: 'PATCH', body: { type: 'rule_moderate', action: 'reopen', ids: [id] } });
            toast('قاعده به وضعیت در انتظار تایید برگشت.');
            await load();
            refreshPendingPill();
          } catch (e) { /* handled */ }
        });
      });
      $$('.u-toggle', box).forEach(function (sw) {
        sw.addEventListener('change', async function () {
          const id = parseInt(sw.getAttribute('data-id'), 10);
          try {
            await api('spam', { method: 'PATCH', body: { type: 'rule_toggle', ids: [id], isActive: sw.checked } });
            toast('وضعیت قاعده تغییر کرد.');
            load();
          } catch (e) { load(); }
        });
      });
      $$('.u-del', box).forEach(function (btn) {
        btn.addEventListener('click', async function () {
          const id = parseInt(btn.getAttribute('data-id'), 10);
          if (!(await confirmDialog({ message: 'این قاعده حذف شود؟', danger: true, confirmLabel: 'حذف' }))) { return; }
          try { await api('spam', { method: 'DELETE', body: { type: 'rules', ids: [id] } }); toast('قاعده حذف شد.'); await load(); refreshPendingPill(); } catch (e) { }
        });
      });
      $$('.u-edit', box).forEach(function (btn) {
        btn.addEventListener('click', function () {
          const id = parseInt(btn.getAttribute('data-id'), 10);
          const u = v.data.rules.filter(function (x) { return x.id === id; })[0];
          if (!u) { return; }
          openRuleEditModal(u);
        });
      });
      const pg = $('#spamPagination');
      if (v.data.ruleTotalPages > 1) {
        pg.innerHTML = paginationHtml(v.data.rulePage, v.data.ruleTotalPages, v.data.ruleTotal, 'قاعده');
        bindPagination(pg, function (p) { v.page = p; load(); });
      } else { pg.innerHTML = ''; }
    }
  }

  function openRuleEditModal(u) {
    const curStatus = u.status || (u.isActive ? 'approved' : 'pending');
    const m = openModal({
      title: 'ویرایش قاعده', icon: 'pencil',
      body: '<form id="ruleEditForm"><div class="form-grid">' +
        selectField2('نوع قاعده', 'ruleType', [['BLACKLIST', 'لیست سیاه (شماره کامل)'], ['PREFIX_BLOCK', 'مسدودسازی پیش‌شماره'], ['KEYWORD_BLOCK', 'مسدودسازی کلیدواژه']], u.ruleType) +
        selectField2('دسته', 'reportKind', [['ad_spam', 'تبلیغات / اسپم'], ['suspicious_fraud', 'مشکوک / کلاهبرداری']], u.reportKind) +
        selectField2('وضعیت تایید', 'status', [['pending', 'در انتظار تایید'], ['approved', 'تاییدشده'], ['rejected', 'ردشده']], curStatus) +
        '</div><div style="height:14px"></div>' +
        inputField('مقدار *', 'value', { ltr: true, required: true, value: u.value.replace(/%$/, '') }) +
        '<div style="height:14px"></div>' + field('یادداشت (اختیاری)', '<input class="input" name="note" value="' + esc(u.note) + '">') +
        '<label style="display:flex;align-items:center;gap:8px;margin-top:10px;cursor:pointer"><input type="checkbox" class="switch" name="isActive"' + (curStatus === 'approved' && u.isActive ? ' checked' : '') + (curStatus !== 'approved' ? ' disabled' : '') + '>قاعده برای کاربران فعال باشد <span class="hint">(فقط در حالت تاییدشده)</span></label></form>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">ذخیره قاعده</button>',
    });
    const stSel = $('[name="status"]', m.root);
    const actChk = $('[name="isActive"]', m.root);
    stSel.addEventListener('change', function () {
      if (stSel.value === 'approved') {
        actChk.disabled = false;
        actChk.checked = true;
      } else {
        actChk.checked = false;
        actChk.disabled = true;
      }
    });
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const f = $('#ruleEditForm', m.root);
      const val = String(f.value.value || '').trim();
      if (!val) { toast('مقدار قاعده الزامی است.', 'error'); return; }
      try {
        await api('spam/' + u.id + '?type=rule_edit', { method: 'PATCH', body: { value: val, ruleType: f.ruleType.value, reportKind: f.reportKind.value, status: f.status.value, note: f.note.value, isActive: f.status.value === 'approved' && f.isActive.checked } });
        m.close(); toast('قاعده ذخیره شد.'); await load(); refreshPendingPill();
      } catch (e) { /* handled */ }
    });
  }

  function openCategoryRuleModal(item) {
    const isEdit = !!item;
    const m = openModal({
      title: isEdit ? 'ویرایش دسته‌بندی سرشماره' : 'افزودن دسته‌بندی سرشماره', icon: 'hash', iconTone: 't-violet',
      body: '<form id="catRuleForm"><div class="form-grid">' +
        inputField('شماره یا نام سرشماره *', 'prefix', { ltr: true, value: isEdit ? item.prefix : '', required: true, placeholder: 'مثلاً ENBank، 9876 یا 09383001576', hint: 'نام فرستنده، پیش‌شماره یا شماره موبایل (فرمت‌های +98، 0098، ۰۹ و بدون صفر خودکار تطبیق می‌خورند)' }) +
        selectField2('دسته‌بندی', 'category', Object.keys(SENDER_CATEGORIES).map(function (k) { return [k, SENDER_CATEGORIES[k]]; }), isEdit ? item.category : 'BANK_IMPORTANT') +
        inputField('توضیح (اختیاری)', 'labelFa', { value: isEdit ? item.labelFa : '', placeholder: 'مثلاً: بانک اقتصاد نوین' }) +
        '</div></form>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button>' +
        '<button type="button" class="btn primary" data-act="ok">' + ic('check', 15) + (isEdit ? 'ذخیره' : 'افزودن') + '</button>',
    });
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const f = $('#catRuleForm', m.root);
      const payload = { prefix: String(f.prefix.value || '').trim(), category: f.category.value, labelFa: String(f.labelFa.value || '').trim() };
      if (!payload.prefix) { toast('شماره یا نام سرشماره را وارد کنید.', 'error'); return; }
      try {
        if (isEdit) {
          payload.isActive = item.isActive;
          await api('spam/' + item.id, { method: 'PATCH', body: Object.assign({ type: 'category_rule_edit' }, payload) });
        } else {
          await api('spam', { method: 'POST', body: Object.assign({ type: 'category_rule' }, payload) });
        }
        m.close();
        toast(isEdit ? 'قاعده دسته‌بندی ذخیره شد و به همه اپ‌ها ارسال می‌شود.' : 'قاعده دسته‌بندی افزوده شد و به همه اپ‌ها ارسال می‌شود.');
        load();
      } catch (e) { /* handled */ }
    });
  }

  async function load() {
    try {
      v.data = await api('spam?status=' + encodeURIComponent(v.status) + '&ruleStatus=' + encodeURIComponent(v.ruleStatus) + '&kind=' + encodeURIComponent(v.kind) + '&q=' + encodeURIComponent(v.q) + '&page=' + v.page);
      renderMini(); renderTabs(); renderFilter(); renderBulk(); renderRows();
    } catch (e) { /* handled */ }
  }

  function openAddRuleModal() {
    const m = openModal({
      title: 'افزودن قاعده جدید', icon: 'shield-plus',
      body: '<form id="ruleCreateForm"><div class="form-grid">' +
        selectField2('نوع قاعده', 'ruleType', [['BLACKLIST', 'لیست سیاه (شماره کامل)'], ['PREFIX_BLOCK', 'مسدودسازی پیش‌شماره'], ['KEYWORD_BLOCK', 'مسدودسازی کلیدواژه']], 'BLACKLIST') +
        selectField2('دسته', 'reportKind', [['ad_spam', 'تبلیغات / اسپم'], ['suspicious_fraud', 'مشکوک / کلاهبرداری']], 'ad_spam') +
        selectField2('وضعیت اولیه', 'status', [['pending', 'در انتظار تایید (پیش‌فرض)'], ['approved', 'تایید و انتشار فوری']], 'pending') +
        '</div><div style="height:14px"></div>' +
        inputField('مقدار *', 'value', { ltr: true, required: true, placeholder: 'مثلاً ۹۸۵۰۰۰۰۴۱۱۱' }) +
        '<div style="height:14px"></div>' + field('یادداشت (اختیاری)', '<textarea class="textarea" name="note"></textarea>') + '</form>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">افزودن قاعده</button>',
    });
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const f = $('#ruleCreateForm', m.root);
      const val = String(f.value.value || '').trim();
      if (!val) { toast('مقدار قاعده الزامی است.', 'error'); return; }
      const st = f.status.value || 'pending';
      try {
        await api('spam', { method: 'POST', body: { type: 'rule', value: val, ruleType: f.ruleType.value, reportKind: f.reportKind.value, status: st, isActive: st === 'approved', note: f.note.value } });
        m.close();
        v.tab = 'rules';
        toast(st === 'approved' ? 'قاعده تایید و به بانک اضافه شد.' : 'قاعده در وضعیت در انتظار تایید ثبت شد.');
        await load();
        refreshPendingPill();
      } catch (e) { /* handled */ }
    });
  }

  function openImportRuleModal() {
    const m = openModal({
      title: 'درون‌ریزی گروهی قواعد', icon: 'upload', wide: true,
      body: '<form id="importForm"><div class="form-grid">' +
        selectField2('نوع قاعده', 'ruleType', [['BLACKLIST', 'لیست سیاه (شماره کامل)'], ['PREFIX_BLOCK', 'مسدودسازی پیش‌شماره'], ['KEYWORD_BLOCK', 'مسدودسازی کلیدواژه']], 'BLACKLIST') +
        selectField2('دسته', 'reportKind', [['ad_spam', 'تبلیغات / اسپم'], ['suspicious_fraud', 'مشکوک / کلاهبرداری']], 'ad_spam') +
        selectField2('وضعیت اولیه', 'status', [['pending', 'در انتظار تایید (پیش‌فرض)'], ['approved', 'تایید و انتشار فوری']], 'pending') +
        '</div><div style="height:14px"></div>' +
        field('مقادیر (هر خط یک مقدار)', '<textarea class="textarea" name="lines" dir="ltr" style="min-height:160px;font-family:ui-monospace,monospace" placeholder="98500004111&#10;50004111&#10;برداشت از سهام عدالت"></textarea>') +
        '<div class="hint" id="importCount">۰ خط شناسایی شد.</div></form>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">درون‌ریزی</button>',
    });
    const ta = $('[name="lines"]', m.root);
    const counter = $('#importCount', m.root);
    ta.addEventListener('input', function () {
      const n = ta.value.split('\n').map(function (l) { return l.trim(); }).filter(function (l) { return l && l.charAt(0) !== '#'; }).length;
      counter.textContent = faDig(n) + ' خط شناسایی شد.';
    });
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const lines = ta.value.split('\n').map(function (l) { return l.trim(); }).filter(function (l) { return l && l.charAt(0) !== '#'; });
      if (!lines.length) { toast('هیچ مقداری وارد نشده است.', 'error'); return; }
      const f = $('#importForm', m.root);
      const st = f.status.value || 'pending';
      try {
        const res = await api('spam', { method: 'POST', body: { type: 'bulk_import', lines: lines, ruleType: f.ruleType.value, reportKind: f.reportKind.value, status: st, isActive: st === 'approved' } });
        m.close();
        v.tab = 'rules';
        toast(faDig(res.added) + ' قاعده اضافه شد (' + faDig(res.duplicates) + ' تکراری).');
        await load();
        refreshPendingPill();
      } catch (e) { /* handled */ }
    });
  }

  $('#spamAdd').addEventListener('click', openAddRuleModal);
  $('#spamImport').addEventListener('click', openImportRuleModal);

  await load();
};

/* ---------------- backups ---------------- */

var BACKUP_SECTION_LABELS = {
  users: 'کاربران و دستگاه‌ها', subscriptions: 'اشتراک‌ها و خریدها', spam: 'بانک اسپم',
  notifications: 'اعلان‌ها و دیالوگ‌ها', settings: 'تنظیمات', audit: 'مدیران و ممیزی'
};

function bkSectionChips(sections) {
  if (!sections || !sections.length) { return '<span style="color:var(--muted-fg);font-size:11px">نامشخص</span>'; }
  return sections.map(function (s) { return badge(BACKUP_SECTION_LABELS[s] || s, 'b-outline'); }).join(' ');
}

views.backups = async function (root) {
  root.innerHTML =
    pageHead('بکاپ و بازیابی', 'از هر بخش پنل جداگانه یا از همه‌ی بخش‌ها بکاپ JSON بگیرید، دانلود کنید و در هر زمان بازیابی کنید.',
      '<button type="button" class="btn primary" id="bkCreate">' + ic('database', 15) + 'ایجاد بکاپ جدید</button>') +
    '<div class="stat-grid" id="bkInfo">' + new Array(4).fill('<div class="stat-card"><div class="skeleton" style="height:58px"></div></div>').join('') + '</div>' +
    '<div id="bkImport" style="margin-top:16px"></div>' +
    '<div id="bkBulk"></div>' +
    '<div id="bkTable">' + tableSkeleton(3, 7) + '</div>';

  function renderInfo(d) {
    const fullCount = d.backups.filter(function (b) { return b.sections && b.sections.length >= 6; }).length;
    $('#bkInfo').innerHTML =
      '<div class="stat-card"><div class="stat-top"><span class="stat-label">نسخه فعلی پنل</span><span class="stat-ico t-emerald">' + ic('package', 16) + '</span></div><div class="stat-value mono">v' + faDig(d.currentVersion) + '</div></div>' +
      '<div class="stat-card"><div class="stat-top"><span class="stat-label">حجم فعلی دیتابیس</span><span class="stat-ico t-teal">' + ic('hard-drive', 16) + '</span></div><div class="stat-value">' + faBytes(d.dbSizeBytes) + '</div></div>' +
      '<div class="stat-card"><div class="stat-top"><span class="stat-label">نسخه‌های پشتیبان</span><span class="stat-ico t-violet">' + ic('layers', 16) + '</span></div><div class="stat-value">' + faNum(d.backups.length) + '</div><div class="stat-sub">' + faNum(fullCount) + ' بکاپ کامل</div></div>' +
      '<div class="stat-card"><div class="stat-top"><span class="stat-label">بخش‌های قابل بکاپ</span><span class="stat-ico t-sky">' + ic('grid', 16) + '</span></div><div class="stat-value">' + faNum((d.availableSections || []).length) + '</div><div class="stat-sub">بکاپ جداگانه از هر بخش</div></div>';
  }

  // ---- کارت بازیابی از فایل (آپلود JSON دانلودشده) ----
  function renderImport() {
    $('#bkImport').innerHTML =
      '<div class="card"><div class="card-head"><span class="card-ico t-sky" style="width:42px;height:42px">' + ic('upload-cloud', 20) + '</span>' +
      '<div class="grow"><h3 class="card-title">بازیابی از فایل بکاپ</h3><p class="card-sub">فایل JSON بکاپی که قبلاً دانلود کرده‌اید را وارد کنید؛ پس از بررسی امضای SHA-256 در فهرست پایین قرار می‌گیرد و با دکمه «بازیابی» قابل بازگردانی است.</p></div></div>' +
      '<div class="upload-zone" id="bkDrop" style="padding:18px">' + ic('file-text', 26) +
      '<p class="upload-title">فایل بکاپ JSON را اینجا رها کنید</p>' +
      '<p class="upload-sub">یا برای انتخاب فایل کلیک کنید — حداکثر ۱۰۰ مگابایت</p>' +
      '<input type="file" id="bkFile" accept=".json,application/json" style="display:none"></div>' +
      '<div id="bkImportResult"></div></div>';
    const dz = $('#bkDrop');
    const fi = $('#bkFile');
    dz.addEventListener('click', function () { fi.click(); });
    dz.addEventListener('dragover', function (e) { e.preventDefault(); dz.classList.add('drag'); });
    dz.addEventListener('dragleave', function () { dz.classList.remove('drag'); });
    dz.addEventListener('drop', function (e) {
      e.preventDefault(); dz.classList.remove('drag');
      if (e.dataTransfer.files && e.dataTransfer.files[0]) { uploadImport(e.dataTransfer.files[0]); }
    });
    fi.addEventListener('change', function () { if (fi.files[0]) { uploadImport(fi.files[0]); } });
    function uploadImport(file) {
      $('.upload-title', dz).textContent = file.name;
      const fd = new FormData();
      fd.append('file', file);
      fetch('admin/api.php?route=' + encodeURIComponent('backups/upload'), { method: 'POST', headers: { 'X-CSRF-Token': CSRF }, body: fd })
        .then(function (r) { return r.json(); })
        .then(function (j) {
          if (!j.ok) {
            $('#bkImportResult').innerHTML = '<div class="result-panel" style="background:rgba(225,29,72,.06);border-color:rgba(225,29,72,.3)"><b style="color:var(--destructive)">فایل بکاپ پذیرفته نشد</b><p style="margin:6px 0 0;font-size:12.5px">' + esc(j.error || 'خطای نامشخص') + '</p></div>';
            toast(j.error || 'خطا در آپلود فایل بکاپ.', 'error');
            return;
          }
          const m = j.data;
          $('#bkImportResult').innerHTML =
            '<div class="result-panel"><b style="color:var(--primary)">فایل بکاپ وارد شد ✓</b>' +
            '<p style="margin:8px 0 4px">' + bkSectionChips(m.sections) + ' — ' + faDig(m.total_rows) + ' ردیف — ساخته‌شده با نسخه ' + esc(m.panel_version || '—') + '</p>' +
            '<p style="font-size:12px;color:var(--muted-fg);margin:0">فایل با نام <span class="mono">' + esc(m.filename) + '</span> در فهرست پایین اضافه شد؛ برای بازگردانی روی «بازیابی» همان ردیف بزنید.</p></div>';
          toast('فایل بکاپ با موفقیت وارد شد.');
          load();
        })
        .catch(function () { toast('خطا در آپلود فایل.', 'error'); });
    }
  }

  function renderBulk(sel) {
    const box = $('#bkBulk');
    if (!sel.size) { box.innerHTML = ''; return; }
    box.innerHTML =
      '<div class="bulk-bar rose"><span class="bulk-info">' + faDig(sel.size) + ' نسخه انتخاب شده</span>' +
      '<button type="button" class="btn ghost sm" data-b="clear">لغو انتخاب</button><span class="bulk-spacer"></span>' +
      '<button type="button" class="btn danger-outline sm" data-b="del">' + ic('trash', 14) + 'حذف نسخه‌های انتخابی</button></div>';
    $$('[data-b]', box).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        if (btn.getAttribute('data-b') === 'clear') { sel.clear(); renderBulk(sel); renderRows(sel); return; }
        if (!(await confirmDialog({ message: 'فایل‌های بکاپ انتخاب‌شده برای همیشه حذف می‌شوند. مطمئن هستید؟', danger: true, confirmLabel: 'حذف بکاپ‌ها' }))) { return; }
        try {
          await api('backups', { method: 'DELETE', body: { ids: Array.from(sel) } });
          toast('بکاپ‌های انتخابی حذف شد.');
          load();
        } catch (e) { /* handled */ }
      });
    });
  }

  // ---- دیالوگ بازیابی با انتخاب بخش‌ها ----
  function openRestoreDialog(filename, sectionsInFile) {
    const secs = sectionsInFile && sectionsInFile.length ? sectionsInFile : Object.keys(BACKUP_SECTION_LABELS);
    let checksHtml = '';
    secs.forEach(function (s, i) {
      checksHtml +=
        '<label style="display:flex;align-items:flex-start;gap:8px;margin:7px 0;cursor:pointer"><input type="checkbox" class="checkbox bk-sec" value="' + esc(s) + '" checked>' +
        '<span style="font-size:12.5px">' + esc(BACKUP_SECTION_LABELS[s] || s) + '</span></label>';
    });
    const m = openModal({
      title: 'بازیابی بکاپ', icon: 'history',
      body: '<div class="warn-box">بازیابی، داده‌های فعلی جداول بخش‌های انتخابی را بازنویسی می‌کند. قبل از ادامه، یک بکاپ جدید بگیرید.</div><div style="height:12px"></div>' +
        '<div class="field"><span class="label">بخش‌های بازیابی‌شده</span>' + checksHtml +
        '<label style="display:flex;align-items:center;gap:8px;margin-top:8px;cursor:pointer;font-weight:700"><input type="checkbox" class="checkbox" id="bkSecAll">همه بخش‌ها</label></div><div style="height:6px"></div>' +
        selectField2('حالت بازیابی', 'mode', [['merge', 'ادغام — ردیف‌های موجود حفظ و به‌روزرسانی شوند'], ['replace', 'جایگزینی کامل — جداول خالی و از نو پر شوند']], 'merge'),
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn danger" data-act="ok">بازیابی از این نسخه</button>',
    });
    const secAll = $('#bkSecAll', m.root);
    secAll.addEventListener('change', function () {
      $$('.bk-sec', m.root).forEach(function (cb) { cb.checked = secAll.checked; });
    });
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const chosen = $$('.bk-sec', m.root).filter(function (cb) { return cb.checked; }).map(function (cb) { return cb.value; });
      if (!chosen.length) { toast('حداقل یک بخش را انتخاب کنید.', 'error'); return; }
      const okBtn = $('[data-act="ok"]', m.root);
      okBtn.disabled = true;
      try {
        const res = await api('backups/restore', { method: 'POST', body: { filename: filename, mode: m.root.mode.value, sections: chosen } });
        m.close();
        toast('بازیابی انجام شد: ' + faDig(res.tables) + ' جدول و ' + faDig(res.rows) + ' ردیف.');
        load();
      } catch (e) {
        okBtn.disabled = false;
        /* handled */
      }
    });
  }

  function renderRows(sel) {
    const box = $('#bkTable');
    const items = views.backups._data ? views.backups._data.backups : [];
    if (!items.length) { box.innerHTML = emptyHtml('database', 'هنوز بکاپی تهیه نشده است', 'با دکمه «ایجاد بکاپ جدید» نسخه پشتیبان بسازید؛ می‌توانید از همه بخش‌ها یا فقط بخش دلخواه بکاپ بگیرید.'); return; }
    let rows = '';
    items.forEach(function (b) {
      rows +=
        '<tr>' +
        '<td><input type="checkbox" class="checkbox row-sel" data-id="' + esc(b.id) + '"' + (sel.has(b.id) ? ' checked' : '') + '></td>' +
        '<td><div class="cell-main mono" style="font-size:12px">' + esc(b.filename) + '</div>' + (b.note ? '<div class="cell-sub">' + esc(b.note) + '</div>' : '') + '</td>' +
        '<td>' + bkSectionChips(b.sections) + '</td>' +
        '<td>' + faDate(b.createdAt, true) + '</td>' +
        '<td>' + faBytes(b.sizeBytes) + '</td>' +
        '<td>' + faDig(b.usersCount) + ' ردیف</td>' +
        '<td><div class="td-actions">' +
        '<a class="btn outline sm" href="admin/api.php?route=' + encodeURIComponent('backups/download') + '&filename=' + encodeURIComponent(b.id) + '" download>' + ic('download', 14) + 'دانلود</a>' +
        '<button type="button" class="btn outline sm bk-restore" data-id="' + esc(b.id) + '">' + ic('history', 14) + 'بازیابی</button>' +
        '<button type="button" class="row-btn danger bk-del" data-id="' + esc(b.id) + '">' + ic('trash', 15) + '</button>' +
        '</div></td></tr>';
    });
    box.innerHTML = '<div class="table-wrap"><table class="table"><thead><tr><th style="width:36px"><input type="checkbox" class="checkbox" id="bkAll"' + (items.every(function (b) { return sel.has(b.id); }) ? ' checked' : '') + '></th><th>فایل</th><th>بخش‌ها</th><th>تاریخ ایجاد</th><th>حجم</th><th>داده</th><th></th></tr></thead><tbody>' + rows + '</tbody></table></div>';
    const bkAll = $('#bkAll', box);
    if (bkAll) {
      bkAll.addEventListener('change', function () {
        items.forEach(function (b) { if (bkAll.checked) { sel.add(b.id); } else { sel.delete(b.id); } });
        renderRows(sel); renderBulk(sel);
      });
    }
    $$('.row-sel', box).forEach(function (cb) {
      cb.addEventListener('change', function () {
        const id = cb.getAttribute('data-id');
        if (cb.checked) { sel.add(id); } else { sel.delete(id); }
        renderBulk(sel); renderRows(sel);
      });
    });
    $$('.bk-restore', box).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const id = btn.getAttribute('data-id');
        // ابتدا متادیتای فایل (بخش‌های موجود در آن) خوانده می‌شود
        let sectionsInFile = null;
        try {
          const meta = await api('backups/meta?filename=' + encodeURIComponent(id));
          sectionsInFile = meta.sections;
          if (meta.checksum_ok === false) {
            toast('هشدار: امضای SHA-256 این فایل با محتوایش نمی‌خواند — فایل احتمالاً دستکاری شده است.', 'error');
          }
        } catch (e) { /* متادیتا در دسترس نیست؛ همه بخش‌ها پیشنهاد می‌شود */ }
        openRestoreDialog(id, sectionsInFile);
      });
    });
    $$('.bk-del', box).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const id = btn.getAttribute('data-id');
        if (!(await confirmDialog({ message: 'فایل بکاپ «' + id + '» حذف شود؟', danger: true, confirmLabel: 'حذف' }))) { return; }
        try {
          await api('backups', { method: 'DELETE', body: { ids: [id] } });
          toast('بکاپ حذف شد.');
          load();
        } catch (e) { /* handled */ }
      });
    });
  }

  async function load() {
    try {
      const d = await api('backups');
      views.backups._data = d;
      renderInfo(d);
      renderRows(new Set());
      renderBulk(new Set());
    } catch (e) { /* handled */ }
  }

  $('#bkCreate').addEventListener('click', function () {
    const available = (views.backups._data && views.backups._data.availableSections) || [];
    const secs = available.length ? available : Object.keys(BACKUP_SECTION_LABELS).map(function (k) { return { key: k, label: BACKUP_SECTION_LABELS[k] }; });
    let checksHtml = '';
    secs.forEach(function (s) {
      checksHtml +=
        '<label style="display:flex;align-items:flex-start;gap:8px;margin:7px 0;cursor:pointer"><input type="checkbox" class="checkbox bk-sec" value="' + esc(s.key) + '" checked>' +
        '<span style="font-size:12.5px"><b>' + esc(s.label) + '</b>' + (s.tables ? '<span style="color:var(--muted-fg);font-size:11px"> — ' + esc(s.tables.join('، ')) + '</span>' : '') + '</span></label>';
    });
    const m = openModal({
      title: 'ایجاد بکاپ جدید', icon: 'database',
      body: field('یادداشت (اختیاری)', '<input class="input" name="note" placeholder="مثلاً: قبل از استقرار نسخه جدید">') +
        '<div class="field" style="margin-top:12px"><span class="label">بخش‌های بکاپ</span>' + checksHtml +
        '<label style="display:flex;align-items:center;gap:8px;margin-top:8px;cursor:pointer;font-weight:700"><input type="checkbox" class="checkbox" id="bkSecAll" checked>همه بخش‌ها</label></div>' +
        '<div class="warn-box" style="margin-top:12px">فایل بکاپ JSON با امضای SHA-256 در پوشه امن storage/db_backups ذخیره می‌شود و از همین صفحه قابل دانلود و بازیابی است.</div>',
      footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">' + ic('check', 15) + 'ایجاد بکاپ</button>',
    });
    const secAll = $('#bkSecAll', m.root);
    secAll.addEventListener('change', function () {
      $$('.bk-sec', m.root).forEach(function (cb) { cb.checked = secAll.checked; });
    });
    $$('.bk-sec', m.root).forEach(function (cb) {
      cb.addEventListener('change', function () {
        const all = $$('.bk-sec', m.root);
        secAll.checked = all.every(function (c) { return c.checked; });
      });
    });
    $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
    $('[data-act="ok"]', m.root).addEventListener('click', async function () {
      const chosen = $$('.bk-sec', m.root).filter(function (cb) { return cb.checked; }).map(function (cb) { return cb.value; });
      if (!chosen.length) { toast('حداقل یک بخش را برای بکاپ انتخاب کنید.', 'error'); return; }
      const okBtn = $('[data-act="ok"]', m.root);
      okBtn.disabled = true;
      try {
        const res = await api('backups', { method: 'POST', body: { note: String($('[name="note"]', m.root).value || '').trim(), sections: chosen } });
        m.close();
        toast('بکاپ با موفقیت ایجاد شد (' + faDig(res.usersCount) + ' ردیف).');
        load();
      } catch (e) {
        okBtn.disabled = false;
        /* handled */
      }
    });
  });

  renderImport();
  await load();
};

/* ---------------- security ---------------- */

views.security = async function (root) {
  root.innerHTML =
    pageHead('امنیت و مدیران', 'تنظیمات امنیت حساب و نقش‌های مدیریتی را کنترل کنید.',
      (state.admin && state.admin.role === 'super_admin' ? '<button type="button" class="btn primary" id="adminAdd">' + ic('user-plus', 15) + 'افزودن مدیر</button>' : '')) +
    '<div id="adminBulk"></div>' +
    '<div id="adminsCard">' + tableSkeleton(3, 6) + '</div>' +
    '<div class="charts-grid" style="margin-top:16px;grid-template-columns:1fr" id="secCards"></div>';

  const isSuper = state.admin && state.admin.role === 'super_admin';

  function renderAdmins(d) {
    let rows = '';
    d.admins.forEach(function (a) {
      rows +=
        '<tr>' +
        (isSuper ? '<td><input type="checkbox" class="checkbox row-sel" data-id="' + a.id + '"></td>' : '') +
        '<td><div style="display:flex;align-items:center;gap:10px">' + avatar(a.username, a.role === 'super_admin' ? 'emerald' : 'violet') +
        '<div><div class="cell-main mono" style="font-size:12.5px">' + esc(a.username) + '</div><div class="cell-sub mono">' + esc(a.email) + '</div></div></div></td>' +
        '<td>' + (a.role === 'super_admin' ? badge('مدیر کل', 'b-emerald') : badge('ناظر', 'b-secondary')) + '</td>' +
        '<td>' + (a.isActive ? badge('فعال', 'b-emerald') : badge('غیرفعال', 'b-rose')) + '</td>' +
        '<td>' + faRelative(a.lastLoginAt) + '</td>' +
        '<td>' + faDig(a.auditCount) + ' رویداد</td>' +
        (isSuper ? '<td><div class="td-actions"><button type="button" class="row-btn danger admin-del" data-id="' + a.id + '">' + ic('trash', 15) + '</button></div></td>' : '') +
        '</tr>';
    });
    const heads = isSuper ? '<th style="width:36px"><input type="checkbox" class="checkbox" id="admAll"></th>' : '';
    $('#adminsCard').innerHTML =
      '<div class="card" style="padding:0"><div class="card-head" style="padding:16px 20px 0"><span class="card-ico t-violet">' + ic('lock', 17) + '</span><div class="grow"><h3 class="card-title">مدیران پنل</h3><p class="card-sub">' + faDig(d.admins.length) + ' حساب با دسترسی مدیریتی</p></div></div>' +
      '<div class="table-wrap" style="margin-top:8px;border:0;box-shadow:none"><table class="table"><thead><tr>' + heads +
      '<th>مدیر</th><th>نقش</th><th>وضعیت</th><th>آخرین ورود</th><th>فعالیت</th>' + (isSuper ? '<th></th>' : '') + '</tr></thead><tbody>' + rows + '</tbody></table></div></div>';

    if (isSuper) {
      const admAll = $('#admAll', $('#adminsCard'));
      if (admAll) {
        admAll.addEventListener('change', function () {
          $$('.row-sel', $('#adminsCard')).forEach(function (cb) { cb.checked = admAll.checked; });
          renderAdminsBulk(d);
        });
      }
      $$('.row-sel', $('#adminsCard')).forEach(function (cb) {
        cb.addEventListener('change', function () {
          renderAdminsBulk(d);
        });
      });
      $$('.admin-del', $('#adminsCard')).forEach(function (btn) {
        btn.addEventListener('click', async function () {
          const id = parseInt(btn.getAttribute('data-id'), 10);
          const a = d.admins.filter(function (x) { return x.id === id; })[0];
          if (!(await confirmDialog({ message: 'حساب مدیر «' + a.username + '» حذف شود؟', danger: true, confirmLabel: 'حذف مدیر' }))) { return; }
          try {
            await api('security', { method: 'DELETE', body: { ids: [id] } });
            toast('مدیر حذف شد.'); load();
          } catch (e) { /* handled */ }
        });
      });
    }
  }

  function renderAdminsBulk(d) {
    const box = $('#adminBulk');
    const ids = $$('.row-sel:checked', $('#adminsCard')).map(function (cb) { return parseInt(cb.getAttribute('data-id'), 10); });
    if (!ids.length) { box.innerHTML = ''; return; }
    box.innerHTML =
      '<div class="bulk-bar"><span class="bulk-info">' + faDig(ids.length) + ' مدیر انتخاب شد</span><span class="bulk-spacer"></span>' +
      '<button type="button" class="btn outline sm" data-b="on">فعال‌سازی</button>' +
      '<button type="button" class="btn outline sm" data-b="off">غیرفعال‌سازی</button>' +
      '<button type="button" class="btn danger-outline sm" data-b="del">حذف انتخاب‌شده‌ها</button></div>';
    $$('[data-b]', box).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const act = btn.getAttribute('data-b');
        try {
          if (act === 'del') {
            if (!(await confirmDialog({ message: 'مدیران انتخاب‌شده حذف شوند؟', danger: true, confirmLabel: 'حذف' }))) { return; }
            await api('security', { method: 'DELETE', body: { ids: ids } });
          } else {
            await api('security', { method: 'PATCH', body: { ids: ids, isActive: act === 'on' } });
          }
          toast('عملیات انجام شد.'); load();
        } catch (e) { /* handled */ }
      });
    });
  }

  function renderCards(d) {
    $('#secCards').innerHTML =
      '<div class="card"><div class="card-head"><span class="card-ico t-amber">' + ic('key-round', 17) + '</span><div class="grow"><h3 class="card-title">تغییر رمز عبور</h3></div></div>' +
      '<form id="pwForm"><div class="form-grid">' +
      pwInput('currentPassword', 'رمز فعلی', true) +
      pwInput('newPassword', 'رمز جدید', true) +
      pwInput('newPassword2', 'تکرار رمز جدید', true) +
      '</div><div class="modal-foot"><button type="submit" class="btn primary">' + ic('check', 15) + 'ثبت رمز جدید</button></div></form></div>' +
      '<div class="card"><div class="card-head"><span class="card-ico t-emerald">' + ic('shield-check', 17) + '</span><div class="grow"><h3 class="card-title">تنظیمات امنیت</h3></div></div>' +
      '<form id="secForm"><div class="form-grid">' +
      inputField('انقضای نشست (دقیقه)', 'sessionTimeoutMinutes', { ltr: true, type: 'number', value: String(d.settings.sessionTimeoutMinutes), min: 5 }) +
      inputField('حداکثر تلاش ورود', 'loginMaxAttempts', { ltr: true, type: 'number', value: String(d.settings.loginMaxAttempts), min: 3, hint: 'سقف تلاش ناموفق قبل از مسدود شدن موقت' }) +
      '</div>' +
      (isSuper ? '<div class="modal-foot"><button type="submit" class="btn primary">' + ic('save', 15) + 'ذخیره تنظیمات</button></div>' : '') +
      '</form></div>' +
      '<div class="card"><div class="card-head"><span class="card-ico t-teal">' + ic('monitor', 17) + '</span><div class="grow"><h3 class="card-title">نشست‌های فعال</h3></div>' + badge(faDig(d.sessions.length) + ' جلسه', 'b-secondary') + '</div>' +
      (d.sessions.length ? d.sessions.map(function (s) {
        return '<div class="list-row" style="border:1px solid var(--border);border-radius:10px;padding:10px 14px;margin-bottom:6px">' +
          '<div class="grow"><div class="name mono" style="font-size:12.5px">' + esc(s.username) + (s.current ? ' <span class="badge b-emerald">جلسه فعلی</span>' : '') + '</div>' +
          '<div class="sub mono" style="font-size:11px">' + esc(s.ip) + '</div>' +
          '<div class="sub mono" style="font-size:10.5px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;max-width:420px">' + esc(s.userAgent) + '</div></div>' +
          '<div style="font-size:11px;color:var(--muted-fg)">شروع: ' + faRelative(s.createdAt) + '</div></div>';
      }).join('') : '<p style="font-size:12.5px;color:var(--muted-fg);margin:0">نشست فعالی ثبت نشده است.</p>') +
      '</div>';

    bindPwToggles($('#secCards'));
    $('#pwForm').addEventListener('submit', async function (e) {
      e.preventDefault();
      const f = e.target;
      if (String(f.newPassword.value) !== String(f.newPassword2.value)) { toast('تکرار رمز جدید مطابقت ندارد.', 'error'); return; }
      try {
        await api('security', { method: 'POST', body: { action: 'change_password', currentPassword: f.currentPassword.value, newPassword: f.newPassword.value } });
        toast('رمز عبور با موفقیت تغییر کرد.');
        f.reset();
      } catch (err) { /* handled */ }
    });
    const secForm = $('#secForm');
    if (secForm && isSuper) {
      secForm.addEventListener('submit', async function (e) {
        e.preventDefault();
        const f = e.target;
        try {
          await api('security', { method: 'POST', body: { action: 'update_settings', sessionTimeoutMinutes: parseInt(f.sessionTimeoutMinutes.value, 10) || 720, loginMaxAttempts: parseInt(f.loginMaxAttempts.value, 10) || 10 } });
          toast('تنظیمات امنیت ذخیره شد.');
        } catch (err) { /* handled */ }
      });
    }
  }

  async function load() {
    try {
      const d = await api('security');
      renderAdmins(d); renderCards(d);
    } catch (e) { /* handled */ }
  }

  const addBtn = $('#adminAdd');
  if (addBtn) {
    addBtn.addEventListener('click', function () {
      const m = openModal({
        title: 'افزودن مدیر جدید', icon: 'user-plus',
        body: '<form id="adminCreateForm"><div class="form-grid">' +
          inputField('نام کاربری', 'username', { ltr: true, required: true, hint: 'فقط حروف لاتین، عدد و زیرخط' }) +
          inputField('ایمیل', 'email', { ltr: true, type: 'email', required: true }) +
          pwInput('password', 'رمز عبور', true) +
          selectField2('نقش', 'role', [['moderator', 'ناظر'], ['super_admin', 'مدیر کل']], 'moderator') +
          '</div></form>',
        footer: '<button type="button" class="btn outline" data-act="cancel">انصراف</button><button type="button" class="btn primary" data-act="ok">ایجاد مدیر</button>',
      });
      bindPwToggles(m.root);
      $('[data-act="cancel"]', m.root).addEventListener('click', m.close);
      $('[data-act="ok"]', m.root).addEventListener('click', async function () {
        const f = $('#adminCreateForm', m.root);
        try {
          await api('security', { method: 'POST', body: { action: 'create_admin', username: f.username.value.trim(), email: f.email.value.trim(), password: f.password.value, role: f.role.value } });
          m.close(); toast('مدیر جدید ایجاد شد.'); load();
        } catch (e) { /* handled */ }
      });
    });
  }

  await load();
};

/* ---------------- update ---------------- */

views.update = async function (root) {
  root.innerHTML =
    pageHead('بروزرسانی پنل', 'فایل ZIP بسته جدید را نصب کنید، به نسخه قبلی بازگردید و تاریخچه را مدیریت کنید.',
      '<button type="button" class="btn outline sm" id="mkBackup">' + ic('archive', 15) + 'بکاپ دستی از فایل‌ها</button>' +
      '<button type="button" class="btn outline sm" id="upRefresh">' + ic('refresh-cw', 15) + 'بروزرسانی صفحه</button>') +
    '<div id="updateHero">' + tableSkeleton(1, 3) + '</div>' +
    '<div id="updateUpload" style="margin-top:16px"></div>' +
    '<div id="updateHistory" style="margin-top:16px"></div>';

  function renderHero(d) {
    $('#updateHero').innerHTML =
      '<div class="card"><div class="ver-hero">' +
      '<div><div style="font-size:13px;color:var(--muted-fg)">نسخه نصب‌شده پنل مدیریت</div>' +
      '<div class="ver-big">نسخه ' + faDig(d.version) + '</div>' +
      '<div class="ver-meta">' + badge('کد نسخه: ' + faDig(d.versionCode), 'b-violet') + badge('✓ نصب‌شده و فعال', 'b-emerald') + '<span>' + ic('calendar', 14) + ' تاریخ انتشار: ' + faDate(d.releasedAt, false) + '</span></div></div>' +
      '<div class="ver-tiles">' +
      '<div class="ver-tile"><span class="stat-ico t-emerald" style="width:28px;height:28px">' + ic('users', 14) + '</span><div>کاربران<b>' + faNum(d.counts.users) + '</b></div></div>' +
      '<div class="ver-tile"><span class="stat-ico t-violet" style="width:28px;height:28px">' + ic('gem', 14) + '</span><div>اشتراک‌ها<b>' + faNum(d.counts.subscriptions) + '</b></div></div>' +
      '<div class="ver-tile"><span class="stat-ico t-amber" style="width:28px;height:28px">' + ic('shield-alert', 14) + '</span><div>گزارش‌ها<b>' + faNum(d.counts.reports) + '</b></div></div>' +
      '<div class="ver-tile"><span class="stat-ico t-teal" style="width:28px;height:28px">' + ic('file-text', 14) + '</span><div>قواعد<b>' + faNum(d.counts.rules) + '</b></div></div>' +
      '<div class="ver-tile"><span class="stat-ico t-rose" style="width:28px;height:28px">' + ic('bell', 14) + '</span><div>اطلاع‌رسانی‌ها<b>' + faNum(d.counts.notifications) + '</b></div></div>' +
      '</div></div></div>';

    $('#updateUpload').innerHTML =
      '<div class="card"><div class="card-head"><span class="card-ico t-emerald" style="width:42px;height:42px">' + ic('upload-cloud', 20) + '</span>' +
      '<div class="grow"><h3 class="card-title">بروزرسانی پنل با فایل ZIP</h3><p class="card-sub">فایل ZIP بسته را انتخاب یا رها کنید؛ سلامت بسته بلافاصله به‌صورت خودکار بررسی می‌شود و پس از تایید همه‌ی بررسی‌ها، دکمه «نصب بروزرسانی» فعال خواهد شد. قبل از نصب بکاپ خودکار از فایل‌ها گرفته می‌شود و در صورت خطا همه‌چیز بازمی‌گردد.</p></div>' +
      '<span id="upStepBadge">' + badge('انتخاب بسته برای بررسی خودکار', 'b-sky') + '</span></div>' +
      '<div class="upload-zone" id="dropZone">' + ic('archive', 34) +
      '<p class="upload-title">فایل ZIP بروزرسانی را اینجا رها کنید</p>' +
      '<p class="upload-sub">یا برای انتخاب فایل کلیک کنید (حداکثر ۵۰ مگابایت) — بررسی سلامت خودکار انجام می‌شود</p>' +
      '<input type="file" id="updateFile" accept=".zip" style="display:none"></div>' +
      '<div style="display:flex;gap:10px;flex-wrap:wrap;align-items:center;margin-top:14px">' +
      '<button type="button" class="btn primary" id="applyUpdate" disabled title="پس از آپلود و تایید خودکار سلامت بسته فعال می‌شود">' + ic('upload', 15) + 'نصب بروزرسانی</button>' +
      '<span class="hint" id="upApplyHint" style="margin:0">با انتخاب فایل ZIP، سلامت بسته به‌صورت خودکار بررسی می‌شود.</span></div>' +
      '<div id="upProgress" style="display:none"><div class="progress"><div class="progress-fill" id="upProgFill" style="width:0%"></div></div><p style="font-size:12px;color:var(--muted-fg);margin:8px 0 0" id="upProgText">در حال آپلود...</p></div>' +
      '<div id="upValidateResult"></div>' +
      '<div id="upResult"></div></div>';

    const dz = $('#dropZone');
    const fileInput = $('#updateFile');
    let validatedToken = null; // توکن بسته تاییدشده — بدون آن نصب ممکن نیست
    let needsForceFlag = false; // بسته سالم است ولی هم‌نسخه/قدیمی‌تر است
    let activeValidateXhr = null;

    function setStepBadge(text, tone) {
      const el = $('#upStepBadge');
      if (el) { el.innerHTML = badge(text, tone || 'b-sky'); }
    }
    function setApplyHint(text) {
      const el = $('#upApplyHint');
      if (el) { el.textContent = text; }
    }

    dz.addEventListener('click', function () { fileInput.click(); });
    dz.addEventListener('dragover', function (e) { e.preventDefault(); dz.classList.add('drag'); });
    dz.addEventListener('dragleave', function () { dz.classList.remove('drag'); });
    dz.addEventListener('drop', function (e) {
      e.preventDefault();
      dz.classList.remove('drag');
      if (e.dataTransfer.files && e.dataTransfer.files[0]) { setFile(e.dataTransfer.files[0]); }
    });
    fileInput.addEventListener('change', function () {
      const f = fileInput.files && fileInput.files[0];
      if (f) {
        fileInput.value = '';
        setFile(f);
      }
    });
    function resetValidation() {
      validatedToken = null;
      needsForceFlag = false;
      $('#applyUpdate').disabled = true;
      $('#upValidateResult').innerHTML = '';
      $('#upResult').innerHTML = '';
    }

    function renderValidationReport(r) {
      const statusIcon = { pass: 'check-circle', warn: 'alert-triangle', fail: 'x-circle' };
      const statusTone = { pass: 'b-emerald', warn: 'b-amber', fail: 'b-rose' };
      let checksHtml = '';
      (r.checks || []).forEach(function (c) {
        checksHtml +=
          '<div class="list-row" style="padding:9px 0"><span class="stat-ico ' + (c.status === 'pass' ? 't-emerald' : c.status === 'warn' ? 't-amber' : 't-rose') + '" style="width:30px;height:30px">' + ic(statusIcon[c.status] || 'more', 15) + '</span>' +
          '<div class="grow"><div class="name" style="font-size:12.5px">' + esc(c.label) + '</div>' + (c.detail ? '<div class="sub">' + esc(c.detail) + '</div>' : '') + '</div>' +
          badge(c.status === 'pass' ? 'تایید' : c.status === 'warn' ? 'هشدار' : 'خطا', statusTone[c.status]) + '</div>';
      });
      const changedList = (r.files_changed || []);
      const newList = (r.files_new || []);
      $('#upValidateResult').innerHTML =
        '<div class="result-panel" style="' + (r.ok ? '' : 'background:rgba(225,29,72,.06);border-color:rgba(225,29,72,.3)') + '">' +
        '<b style="color:' + (r.ok ? 'var(--primary)' : 'var(--destructive)') + '">' + (r.ok ? 'بررسی خودکار سلامت بسته کامل شد ✓' : 'بررسی سلامت با خطا مواجه شد ✗') + '</b>' +
        '<p style="margin:8px 0 4px">ارتقا <span class="mono" dir="ltr">' + esc(r.from.version) + ' ← ' + esc(r.to.version) + '</span> — ' +
        faDig(r.files_count) + ' فایل در بسته (' + faDig(r.files_changed_count) + ' تغییر، ' + faDig(r.files_new_count) + ' جدید، ' + faDig(r.files_unchanged_count) + ' بدون تغییر)</p>' +
        '<div style="margin:10px 0">' + checksHtml + '</div>' +
        (changedList.length ? '<details style="margin:6px 0"><summary>فایل‌های تغییرمی‌کننده (' + faDig(r.files_changed_count) + ')</summary><ul class="changelog">' + changedList.map(function (f) { return '<li class="mono" style="direction:ltr;text-align:left">' + esc(f) + '</li>'; }).join('') + '</ul></details>' : '') +
        (newList.length ? '<details style="margin:6px 0"><summary>فایل‌های جدید (' + faDig(r.files_new_count) + ')</summary><ul class="changelog">' + newList.map(function (f) { return '<li class="mono" style="direction:ltr;text-align:left">' + esc(f) + '</li>'; }).join('') + '</ul></details>' : '') +
        (r.to.changelog && r.to.changelog.length ? '<details style="margin:6px 0" open><summary>تغییرات این نسخه</summary><ul class="changelog">' + r.to.changelog.map(function (c) { return '<li>' + esc(c) + '</li>'; }).join('') + '</ul></details>' : '') +
        (r.needs_force ? '<div class="warn-box" style="margin-top:8px">این بسته جدیدتر از نسخه نصب‌شده نیست؛ برای نصب آن، تیک «نصب اجباری» را بزنید (بازگشت به نسخه قبل هم از تاریخچه ممکن است).</div>' : '') +
        '</div>';
    }

    function startAutoValidation(selectedFile) {
      if (!selectedFile) { return; }
      if (activeValidateXhr) {
        try { activeValidateXhr.abort(); } catch (e) { /* ignore */ }
      }
      resetValidation();
      dz.classList.add('dis');
      $('#upProgress').style.display = 'block';
      $('#upProgFill').style.width = '0%';
      $('#upProgText').textContent = 'در حال آپلود و بررسی خودکار سلامت بسته...';
      setStepBadge('در حال بررسی خودکار سلامت...', 'b-amber');
      setApplyHint('در حال آپلود فایل و اعتبارسنجی سلامت بسته...');

      const fd = new FormData();
      fd.append('file', selectedFile);
      fd.append('action', 'validate');
      fd.append('force', ($('#forceInstall') && $('#forceInstall').checked) ? '1' : '0');

      const xhr = new XMLHttpRequest();
      activeValidateXhr = xhr;
      xhr.open('POST', 'admin/api.php?route=' + encodeURIComponent('system/update'));
      xhr.setRequestHeader('X-CSRF-Token', CSRF);
      xhr.upload.addEventListener('progress', function (e) {
        if (e.lengthComputable) {
          const pct = Math.round((e.loaded / e.total) * 100);
          $('#upProgFill').style.width = pct + '%';
          $('#upProgText').textContent = pct >= 100
            ? 'آپلود کامل شد؛ در حال بررسی خودکار سلامت بسته...'
            : ('در حال آپلود... ' + faDig(pct) + '٪');
        }
      });
      xhr.addEventListener('load', function () {
        if (activeValidateXhr === xhr) { activeValidateXhr = null; }
        $('#upProgFill').style.width = '100%';
        let data;
        try { data = JSON.parse(xhr.responseText); } catch (e) { data = { ok: false, error: 'پاسخ نامعتبر از سرور.' }; }
        $('#upProgress').style.display = 'none';
        dz.classList.remove('dis');
        if (data.ok) {
          const r = data.data;
          needsForceFlag = !!r.needs_force;
          renderValidationReport(r);
          const forceChecked = !!($('#forceInstall') && $('#forceInstall').checked);
          if (!r.ok) {
            setStepBadge('بسته دارای خطاست', 'b-rose');
            setApplyHint('بسته مشکل دارد و قابل نصب نیست — جزئیات خطا در زیر آمده است.');
            toast('بسته مشکل دارد و قابل نصب نیست — جزئیات در گزارش.', 'error');
          } else if (r.can_install || (!needsForceFlag || forceChecked)) {
            validatedToken = r.token;
            $('#applyUpdate').disabled = false;
            setStepBadge('بسته سالم و آماده نصب', 'b-emerald');
            setApplyHint('سلامت بسته خودکار تایید شد؛ اکنون می‌توانید «نصب بروزرسانی» را بزنید.');
            toast('سلامت بسته تایید شد و آماده نصب است — نسخه ' + r.to.version);
          } else {
            validatedToken = r.token; // با فعال‌کردن «نصب اجباری»، دکمه نصب آزاد می‌شود
            setStepBadge('سالم — نیازمند نصب اجباری', 'b-amber');
            setApplyHint('بسته سالم است ولی هم‌نسخه یا قدیمی‌تر است؛ تیک «نصب اجباری» را فعال کنید.');
            toast('بسته سالم است ولی برای نصب باید «نصب اجباری» را فعال کنید.', 'error');
          }
        } else {
          setStepBadge('خطا در بررسی بسته', 'b-rose');
          setApplyHint('بررسی سلامت بسته ناموفق بود.');
          $('#upValidateResult').innerHTML = '<div class="result-panel" style="background:rgba(225,29,72,.06);border-color:rgba(225,29,72,.3)"><b style="color:var(--destructive)">بررسی سلامت انجام نشد</b><p style="margin:6px 0 0;font-size:12.5px">' + esc(data.error || 'خطای نامشخص') + '</p></div>';
          toast(data.error || 'بررسی سلامت ناموفق بود.', 'error');
        }
      });
      xhr.addEventListener('error', function () {
        if (activeValidateXhr === xhr) { activeValidateXhr = null; }
        toast('خطا در آپلود فایل.', 'error');
        dz.classList.remove('dis');
        $('#upProgress').style.display = 'none';
        setStepBadge('خطای آپلود', 'b-rose');
        setApplyHint('آپلود فایل ناموفق بود؛ دوباره فایل را انتخاب کنید.');
      });
      xhr.send(fd);
    }

    function setFile(f) {
      $('.upload-title', dz).textContent = f.name;
      $('.upload-sub', dz).textContent = faBytes(f.size) + ' — برای تغییر فایل روی همین ناحیه کلیک کنید';
      startAutoValidation(f);
    }

    // نصب اجباری: اگر بسته سالم ولی هم‌نسخه/قدیمی‌تر باشد، با فعال‌شدن تیک، دکمه نصب آزاد می‌شود
    const forceRow = document.createElement('label');
    forceRow.style.cssText = 'display:flex;align-items:center;gap:8px;margin-top:12px;cursor:pointer';
    forceRow.innerHTML = '<input type="checkbox" class="switch" id="forceInstall">نصب اجباری <span class="hint">اگر نسخه بسته جدیدتر از نسخه فعلی نیست، باز هم نصب شود (پس از تایید خودکار سلامت بسته موثر است)</span>';
    $('#updateUpload').querySelector('.upload-zone').after(forceRow);
    forceRow.addEventListener('change', function () {
      if (validatedToken) {
        const allow = ($('#forceInstall').checked || !needsForceFlag);
        $('#applyUpdate').disabled = !allow;
        if (allow) {
          setStepBadge('بسته سالم و آماده نصب', 'b-emerald');
          setApplyHint('بسته آماده نصب است؛ روی «نصب بروزرسانی» کلیک کنید.');
        } else {
          setStepBadge('سالم — نیازمند نصب اجباری', 'b-amber');
          setApplyHint('برای نصب این نسخه، تیک «نصب اجباری» را فعال کنید.');
        }
      }
    });

    $('#applyUpdate').addEventListener('click', function () {
      const btn = $('#applyUpdate');
      if (!validatedToken) { toast('ابتدا فایل ZIP را انتخاب کنید تا سلامت بسته خودکار بررسی شود.', 'error'); return; }
      btn.disabled = true;
      $('#upProgress').style.display = 'block';
      $('#upProgText').textContent = 'در حال نصب بسته تاییدشده...';
      $('#upProgFill').style.width = '60%';
      api('system/update', { method: 'POST', body: { action: 'install', token: validatedToken, force: $('#forceInstall') && $('#forceInstall').checked ? '1' : '0' } })
        .then(function (data) {
          $('#upProgress').style.display = 'none';
          $('#upResult').innerHTML =
            '<div class="result-panel"><b style="color:var(--primary)">بروزرسانی با موفقیت نصب شد ✓</b>' +
            '<p style="margin:8px 0 4px">از نسخه <span class="mono">' + esc(data.fromVersion) + '</span> به نسخه <span class="mono">' + esc(data.toVersion) + '</span> ارتقا یافت — ' + faDig(data.filesUpdated) + ' فایل جایگزین شد' + (data.migrationsRun ? ' و ' + faDig(data.migrationsRun) + ' مایگریشن اجرا شد' : '') + '.</p>' +
            '<p style="font-size:12px;color:var(--muted-fg);margin:0">فایل بکاپ: <span class="mono">' + esc(data.backupFile) + '</span></p>' +
            (data.changelog && data.changelog.length ? '<ul class="changelog">' + data.changelog.map(function (c) { return '<li>' + esc(c) + '</li>'; }).join('') + '</ul>' : '') + '</div>';
          toast('پنل به نسخه ' + data.toVersion + ' ارتقا یافت. در حال بارگذاری مجدد...');
          setTimeout(function () { window.location.reload(); }, 2800);
        })
        .catch(function () {
          $('#upProgress').style.display = 'none';
          btn.disabled = false;
          /* handled */
        });
    });
  }

  function renderHistory(d) {
    const h = d.history;
    const sel = new Set();
    $('#updateHistory').innerHTML =
      '<div class="card"><div class="card-head"><span class="card-ico t-violet">' + ic('history', 18) + '</span><div class="grow"><h3 class="card-title">تاریخچه به‌روزرسانی</h3><p class="card-sub">' + faDig(h.length) + ' رکورد نصب، بازگشت و بکاپ</p></div>' +
      (h.length ? '<label style="display:flex;align-items:center;gap:6px;font-size:12px;cursor:pointer"><input type="checkbox" class="checkbox" id="histAll">انتخاب همه</label>' : '') + '</div>' +
      '<div id="histBulk"></div>' +
      (h.length ? '<div class="update-hist" id="histList"></div>' : '<p style="font-size:12.5px;color:var(--muted-fg);margin:0">هنوز به‌روزرسانی‌ای ثبت نشده است.</p>') + '</div>';

    if (!h.length) { return; }

    function renderList() {
      $('#histList').innerHTML = h.map(function (r) {
        return '<div class="uh-card ' + (r.status === 'success' ? 'ok' : r.status === 'failed' ? 'failed' : 'rolled_back') + '">' +
          '<div class="uh-head">' +
          (r.status === 'success' ? '<input type="checkbox" class="checkbox hist-sel" data-id="' + r.id + '"' + (sel.has(r.id) ? ' checked' : '') + '>' : '') +
          '<span class="uh-version mono" style="direction:ltr">' + esc(r.toVersion) + ' ← ' + esc(r.fromVersion) + '</span>' +
          updateStatusBadge(r.status) +
          '<span style="flex:1"></span>' +
          (r.canRollback ? '<button type="button" class="btn outline sm hist-rollback" data-id="' + r.id + '">' + ic('rotate-ccw', 14) + 'بازگشت به این نسخه</button>' : '') +
          '</div>' +
          '<div class="uh-meta"><span>' + faDig(r.filesUpdated) + ' فایل</span><span>' + esc(r.adminName) + '</span><span>' + faRelative(r.createdAt) + '</span>' + (r.backupFile ? '<span class="mono" style="font-size:10.5px">' + esc(r.backupFile) + '</span>' : '') + '</div>' +
          (r.changelog && r.changelog.length ? '<ul class="changelog">' + r.changelog.slice(0, 4).map(function (c) { return '<li>' + esc(c) + '</li>'; }).join('') + '</ul>' : '') +
          '</div>';
      }).join('');
      $$('.hist-sel').forEach(function (cb) {
        cb.addEventListener('change', function () {
          const id = parseInt(cb.getAttribute('data-id'), 10);
          if (cb.checked) { sel.add(id); } else { sel.delete(id); }
          renderBulk();
        });
      });
      $$('.hist-rollback').forEach(function (btn) {
        btn.addEventListener('click', async function () {
          const id = parseInt(btn.getAttribute('data-id'), 10);
          const row = h.filter(function (x) { return x.id === id; })[0];
          if (!(await confirmDialog({ message: 'همه فایل‌های پنل به نسخه ' + row.fromVersion + ' بازمی‌گردند (تنظیمات و داده‌ها دست‌نخورده می‌مانند). ادامه می‌دهید؟', danger: true, confirmLabel: 'بازگشت به نسخه قبلی' }))) { return; }
          try {
            const res = await api('system/update', { method: 'POST', body: { action: 'rollback', historyId: id } });
            toast('بازگشت انجام شد — نسخه فعلی: ' + res.toVersion + '. در حال بارگذاری مجدد...');
            setTimeout(function () { window.location.reload(); }, 2000);
          } catch (e) { /* handled */ }
        });
      });
    }

    function renderBulk() {
      const box = $('#histBulk');
      if (!sel.size) { box.innerHTML = ''; return; }
      box.innerHTML =
        '<div class="bulk-bar rose"><span class="bulk-info">' + faDig(sel.size) + ' رکورد انتخاب شد</span><span class="bulk-spacer"></span>' +
        '<button type="button" class="btn danger-outline sm" id="histDel">' + ic('trash', 14) + 'حذف رکوردها و بکاپ‌ها</button></div>';
      $('#histDel').addEventListener('click', async function () {
        if (!(await confirmDialog({ message: 'رکوردهای تاریخچه و فایل‌های بکاپ مرتبط حذف شوند؟', danger: true, confirmLabel: 'حذف' }))) { return; }
        try {
          await api('system', { method: 'DELETE', body: { ids: Array.from(sel) } });
          toast('رکوردها حذف شدند.');
          load();
        } catch (e) { /* handled */ }
      });
    }

    $('#histAll').addEventListener('change', function () {
      if (this.checked) { h.forEach(function (r) { if (r.status === 'success') { sel.add(r.id); } }); }
      else { sel.clear(); }
      renderList(); renderBulk();
    });
    renderList();
  }

  async function load() {
    try {
      const d = await api('system');
      renderHero(d); renderHistory(d);
    } catch (e) { /* handled */ }
  }

  $('#upRefresh').addEventListener('click', function () { load(); });
  $('#mkBackup').addEventListener('click', async function () {
    const btn = $('#mkBackup');
    btn.disabled = true;
    try {
      const res = await api('system/update', { method: 'POST', body: { action: 'create_backup' } });
      toast('بکاپ دستی ساخته شد: ' + res.backupFile);
      load();
    } catch (e) { /* handled */ }
    btn.disabled = false;
  });

  await load();
};

/* ---------------- settings ---------------- */

views.settings = async function (root) {
  const v = { tab: 'general', data: null };

  root.innerHTML =
    pageHead('تنظیمات و لاگ‌ها', 'پارامترهای عملیاتی و گزارش ممیزی پنل را مدیریت کنید.',
      '<button type="button" class="btn primary" id="settingsSave">' + ic('save', 15) + 'ذخیره تنظیمات</button>') +
    '<div class="tabs" id="setTabs" style="margin-top:16px">' +
    '<button type="button" class="tab active" data-t="general">تنظیمات عمومی</button>' +
    '<button type="button" class="tab" data-t="audit">گزارش ممیزی</button></div>' +
    '<div id="setBody"></div>';

  function renderGeneral() {
    const s = v.data.settings;
    const ac = v.data.androidConfig || {};
    const baseUrl = String(ac.backendBaseUrl || '');
    const hmacSecret = String(ac.backendHmacSecret || '');
    const canViewSecrets = !!ac.canViewSecrets;
    const hmacSourceNote = ac.hmacSource === 'derived'
      ? 'این کلید به‌صورت خودکار از تنظیمات .env سرور مشتق شده و دقیقاً همان کلید امضای فعال در API است.'
      : 'کلید اختصاصی ثبت‌شده در فایل .env سرور (مقدار فعال برای امضای پاسخ‌های اشتراک).';

    $('#setBody').innerHTML =
      '<div class="card"><div class="card-head"><span class="card-ico t-violet">' + ic('sliders', 18) + '</span><div class="grow"><h3 class="card-title">تنظیمات عمومی</h3><p class="card-sub">پارامترهای عملیاتی اپ و پنل</p></div></div>' +
      '<div class="form-grid">' +
      inputField('روزهای دوره هدیه خوش‌آمدگویی', 'welcome_trial_days', { ltr: true, type: 'number', value: String(s.welcome_trial_days || 7), min: 0, hint: 'هدیه ثبت‌حساب با شماره موبایل برای کاربران جدید (روز)' }) +
      inputField('روزهای هدیه کاربر مهمان', 'guest_trial_days', { ltr: true, type: 'number', value: String(s.guest_trial_days || 0), min: 0, hint: 'هدیه اولین ورود کاربران بدون حساب (مهمان) — یک‌بار برای هر دستگاه (روز)' }) +
      inputField('حداکثر دستگاه به ازای هر کاربر', 'max_devices_per_user', { ltr: true, type: 'number', value: String(s.max_devices_per_user || 2), min: 1, hint: 'سقف دستگاه‌های همزمان مجاز برای هر حساب کاربری' }) +
      inputField('مهلت آفلاین اعتبار', 'offline_grace_hours', { ltr: true, type: 'number', value: String(s.offline_grace_hours || 72), min: 1, hint: 'اعتبار اشتراک بدون اتصال به اینترنت (ساعت)' }) +
      inputField('آستانه تایید خودکار گزارش اسپم', 'auto_approve_spam_threshold', { ltr: true, type: 'number', value: String(s.auto_approve_spam_threshold || 0), min: 0, hint: '۰ = غیرفعال' }) +
      inputField('بازه همگام‌سازی بانک اسپم', 'spam_sync_interval_hours', { ltr: true, type: 'number', value: String(s.spam_sync_interval_hours || 24), min: 1, hint: 'دوره همگام‌سازی با بانک مرکزی اسپم (ساعت)' }) +
      inputField('ایمیل پشتیبانی', 'support_email', { ltr: true, type: 'email', value: String(s.support_email || ''), placeholder: 'support@example.com', hint: 'ایمیل نمایش‌داده‌شده در بخش پشتیبانی اپ' }) +
      '</div>' +
      '<label style="display:flex;align-items:center;gap:8px;margin-top:14px;cursor:pointer"><input type="checkbox" class="switch" name="welcome_trial_enabled"' + (s.welcome_trial_enabled !== '0' ? ' checked' : '') + '>هدیه ورود اول (اشتراک خوش‌آمدگویی) <span class="hint">در صورت خاموش بودن، هیچ کاربر جدیدی دوره رایگان هدیه دریافت نمی‌کند؛ حتی اگر تعداد روزها بیشتر از صفر باشد</span></label>' +
      '<label style="display:flex;align-items:center;gap:8px;margin-top:10px;cursor:pointer"><input type="checkbox" class="switch" name="guest_trial_enabled"' + (s.guest_trial_enabled === '1' ? ' checked' : '') + '>هدیه کاربر مهمان (اولین ورود بدون حساب) <span class="hint">در صورت روشن بودن، هر دستگاه در اولین ورودِ مهمان (بدون ساخت حساب) به تعداد روزهای تنظیم‌شده هدیه می‌گیرد؛ فقط یکی از دو هدیه (مهمان یا خوش‌آمدگویی) برای هر دستگاه داده می‌شود</span></label>' +
      '<label style="display:flex;align-items:center;gap:8px;margin-top:10px;cursor:pointer"><input type="checkbox" class="switch" name="auto_bank_reported_senders"' + (s.auto_bank_reported_senders !== '0' ? ' checked' : '') + '>ثبت خودکار سرشماره‌های گزارش‌شده در بانک <span class="hint">در صورت خاموش بودن، گزارش‌های مردمی در صف انتظار برای تایید مدیر قرار می‌گیرند</span></label>' +
      '<div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin-top:18px;padding-top:14px;border-top:1px solid var(--border);font-size:12.5px;color:var(--muted-fg)">' +
      '<span>نسخه بانک قواعد:</span>' + badge(faDig(v.data.blocklistVersion), 'b-teal') +
      '<span>هدیه ورود اول:</span>' + (s.welcome_trial_enabled !== '0' ? badge('فعال', 'b-emerald') : badge('غیرفعال', 'b-rose')) +
      '<span>هدیه مهمان:</span>' + (s.guest_trial_enabled === '1' ? badge('فعال', 'b-emerald') : badge('غیرفعال', 'b-rose')) +
      '</div></div>' +

      '<div class="card" style="margin-top:16px">' +
      '<div class="card-head"><span class="card-ico t-emerald">' + ic('smartphone', 18) + '</span><div class="grow">' +
      '<h3 class="card-title">اطلاعات اتصال برنامه اندروید (BuildConfig / Secrets)</h3>' +
      '<p class="card-sub">مقادیر زیر را در بخش Secrets (یا فایل .env) پروژه اندروید قرار دهید. بخش ورود با گوگل (GOOGLE_WEB_CLIENT_ID) به‌طور کامل حذف شده است.</p>' +
      '</div></div>' +
      '<div class="form-grid">' +
      '<div class="field"><span class="label">BACKEND_BASE_URL</span>' +
      '<div style="display:flex;gap:6px;align-items:center">' +
      '<input class="input mono" id="cfgBaseUrl" dir="ltr" readonly value="' + esc(baseUrl) + '" style="flex:1">' +
      '<button type="button" class="btn outline sm" id="copyBaseUrlBtn" style="height:38px;white-space:nowrap">' + ic('copy', 14) + 'کپی</button>' +
      '</div><span class="hint">نشانی API پنل برای اتصال اپ اندروید (باید با https و /api/v1 باشد)</span></div>' +

      '<div class="field"><span class="label">BACKEND_HMAC_SECRET</span>' +
      (canViewSecrets
        ? '<div style="display:flex;gap:6px;align-items:center">' +
          '<input class="input mono" id="cfgHmacSecret" dir="ltr" type="text" readonly value="' + esc(hmacSecret) + '" style="flex:1">' +
          '<button type="button" class="btn outline sm" id="toggleHmacBtn" style="height:38px;white-space:nowrap" title="نمایش/مخفی کردن">' + ic('eye-off', 14) + '</button>' +
          '<button type="button" class="btn outline sm" id="copyHmacBtn" style="height:38px;white-space:nowrap">' + ic('copy', 14) + 'کپی</button>' +
          '</div><span class="hint">' + esc(hmacSourceNote) + '</span>'
        : '<div class="warn-box" style="margin:0">مشاهده کلید امضای <code>BACKEND_HMAC_SECRET</code> فقط برای مدیر کل سیستم مجاز است.</div>') +
      '</div>' +
      '</div>' +
      (canViewSecrets && baseUrl && hmacSecret
        ? '<div class="modal-foot" style="justify-content:flex-start;margin-top:12px">' +
          '<button type="button" class="btn primary sm" id="copyBothEnvBtn">' + ic('clipboard', 14) + 'کپی هر دو در فرمت .env / Secrets</button>' +
          '<span class="hint" style="margin:0">کلید <code>BAZAAR_RSA_PUBLIC_KEY</code> را از پیشخان کافه‌بازار کپی و در Secrets اندروید ثبت کنید.</span>' +
          '</div>'
        : '') +
      '</div>';

    const copyVal = function (val, label) {
      if (!val) { toast('مقداری برای کپی موجود نیست.', 'error'); return; }
      copyTextToClipboard(val, label);
    };
    const bUrlBtn = $('#copyBaseUrlBtn', $('#setBody'));
    if (bUrlBtn) {
      bUrlBtn.addEventListener('click', function () { copyVal(baseUrl, 'BACKEND_BASE_URL'); });
    }
    const hmacBtn = $('#copyHmacBtn', $('#setBody'));
    if (hmacBtn) {
      hmacBtn.addEventListener('click', function () { copyVal(hmacSecret, 'BACKEND_HMAC_SECRET'); });
    }
    const toggleBtn = $('#toggleHmacBtn', $('#setBody'));
    const hmacInp = $('#cfgHmacSecret', $('#setBody'));
    if (toggleBtn && hmacInp) {
      toggleBtn.addEventListener('click', function () {
        const isText = hmacInp.type === 'text';
        hmacInp.type = isText ? 'password' : 'text';
        toggleBtn.innerHTML = ic(isText ? 'eye' : 'eye-off', 14);
      });
    }
    const bothBtn = $('#copyBothEnvBtn', $('#setBody'));
    if (bothBtn) {
      bothBtn.addEventListener('click', function () {
        copyVal('BACKEND_BASE_URL=' + baseUrl + '\nBACKEND_HMAC_SECRET=' + hmacSecret, 'مقادیر اتصال اندروید');
      });
    }
  }

  function renderAudit() {
    const logs = v.data.auditLogs;
    $('#setBody').innerHTML =
      '<div class="card" style="padding:0"><div class="card-head" style="padding:16px 20px 0"><span class="card-ico t-amber">' + ic('file-text', 18) + '</span><div class="grow"><h3 class="card-title">گزارش ممیزی</h3><p class="card-sub">آخرین اقدامات مدیران روی پنل</p></div>' + badge(faDig(logs.length) + ' رویداد', 'b-secondary') + '</div>' +
      (logs.length ?
        '<div class="table-wrap audit-scroll" style="margin-top:8px;border:0;box-shadow:none;max-height:480px"><table class="table"><thead><tr><th>ادمین</th><th>عمل</th><th>نوع هدف</th><th>جزئیات</th><th>IP</th><th>زمان</th></tr></thead><tbody>' +
        logs.map(function (l) {
          return '<tr><td><span class="chip mono">' + esc(l.adminName) + '</span></td>' +
            '<td style="font-weight:600;font-size:12.5px">' + esc(l.action) + '</td>' +
            '<td class="mono" style="font-size:11.5px">' + esc(l.targetType || '—') + '</td>' +
            '<td style="max-width:220px;overflow:hidden;text-overflow:ellipsis;color:var(--muted-fg);font-size:12px">' + esc(l.details || '—') + '</td>' +
            '<td class="mono" style="font-size:11.5px">' + esc(l.ipAddress || '—') + '</td>' +
            '<td style="font-size:12px">' + faDate(l.createdAt, true) + '</td></tr>';
        }).join('') + '</tbody></table></div>'
        : '<p style="font-size:12.5px;color:var(--muted-fg);padding:20px;margin:0">رویدادی ثبت نشده است.</p>') +
      '</div>';
  }

  $$('#setTabs .tab').forEach(function (b) {
    b.addEventListener('click', function () {
      $$('#setTabs .tab').forEach(function (x) { x.classList.remove('active'); });
      b.classList.add('active');
      v.tab = b.getAttribute('data-t');
      if (v.tab === 'general') { renderGeneral(); } else { renderAudit(); }
    });
  });

  $('#settingsSave').addEventListener('click', async function () {
    const g = function (k) { const el = $('[name="' + k + '"]', $('#setBody')); return el ? el.value : ''; };
    try {
      await api('settings', {
        method: 'PUT',
        body: {
          settings: {
            welcome_trial_days: parseInt(g('welcome_trial_days'), 10) || 0,
            max_devices_per_user: parseInt(g('max_devices_per_user'), 10) || 2,
            offline_grace_hours: parseInt(g('offline_grace_hours'), 10) || 72,
            auto_approve_spam_threshold: parseInt(g('auto_approve_spam_threshold'), 10) || 0,
            spam_sync_interval_hours: parseInt(g('spam_sync_interval_hours'), 10) || 24,
            support_email: g('support_email'),
            welcome_trial_enabled: ($('[name="welcome_trial_enabled"]', $('#setBody')) || {}).checked ? '1' : '0',
            guest_trial_days: parseInt(g('guest_trial_days'), 10) || 0,
            guest_trial_enabled: ($('[name="guest_trial_enabled"]', $('#setBody')) || {}).checked ? '1' : '0',
            auto_bank_reported_senders: ($('[name="auto_bank_reported_senders"]', $('#setBody')) || {}).checked ? '1' : '0',
          },
        },
      });
      toast('تنظیمات با موفقیت ذخیره شد.');
      load();
    } catch (e) { /* handled */ }
  });

  async function load() {
    try {
      v.data = await api('settings');
      if (v.tab === 'general') { renderGeneral(); } else { renderAudit(); }
    } catch (e) { /* handled */ }
  }

  await load();
};

/* ---------------- boot ---------------- */

document.addEventListener('DOMContentLoaded', async function () {
  document.documentElement.setAttribute('data-theme', currentTheme());
  if (BOOT.dbReady === false) { showDbError(); return; }
  try {
    const setup = await api('setup', { silent: true });
    if (setup && setup.needsSetup) { showSetup(); return; }
  } catch (e) {
    if (e && e.unauthorized) { showLogin(); return; }
    showDbError();
    return;
  }
  try {
    state.admin = await api('session', { silent: true });
    state.view = BOOT.initialView || 'dashboard';
    renderShell();
    refreshPendingPill();
    await navigate(state.view);
  } catch (e) {
    if (e && e.unauthorized) { showLogin(); return; }
    showDbError();
  }
});

})();
