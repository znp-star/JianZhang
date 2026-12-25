/* ============================================================
   简账 · 交互原型脚本（纯原生 JS，无依赖）
   ============================================================ */

const TODAY = '2026-12-25';
const MONTHS = ['2026-12', '2026-11', '2026-10', '2026-09', '2026-08', '2026-07', '2026-06', '2026-05', '2026-04', '2026-03', '2026-02', '2026-01'];

const CATS = {
  food: { name: '餐饮', color: '#FF8A4C', icon: 'i-food' },
  transport: { name: '交通', color: '#3B9EF6', icon: 'i-transport' },
  shopping: { name: '购物', color: '#A78BFA', icon: 'i-shopping' },
  daily: { name: '日用', color: '#2BC7D6', icon: 'i-daily' },
  housing: { name: '居住', color: '#6774FF', icon: 'i-housing' },
  entertainment: { name: '娱乐', color: '#F472B6', icon: 'i-ent' },
  medical: { name: '医疗', color: '#F43F5E', icon: 'i-medical' },
  social: { name: '人情', color: '#F4B63F', icon: 'i-social' },
  other: { name: '其他', color: '#94A3B8', icon: 'i-other' },
  pending: { name: '待分类', color: '#F97316', icon: 'i-pending' }
};
const CAT_KEYS = ['food', 'transport', 'shopping', 'daily', 'housing', 'entertainment', 'medical', 'social', 'other'];
// 记一笔默认展示前 N 个“常用分类”，N 可在「设置 → 记一笔常用分类」调整（3–9）
const COMMON_CAT_OPTIONS = [3, 4, 5, 6, 7, 8, 9];

// 预设主题（配合 浅色 / 深色 / 跟随系统 使用，可随时切换）
const THEME_PRESETS = [
  { id: 'indigo', name: '靛蓝', preview: ['#20285A', '#6C79FF'], chart: '#6774FF', social: '#F4B63F' },
  { id: 'violet', name: '紫罗兰', preview: ['#241A5C', '#7C5CFF'], chart: '#7C5CFF', social: '#F4B63F' },
  { id: 'coral', name: '珊瑚橙', preview: ['#3A1B15', '#F0644B'], chart: '#F0644B', social: '#F2B84B' },
  { id: 'gold', name: '黑金', preview: ['#14120D', '#B89645'], chart: '#D9B767', social: '#C08457' }
];

let _id = 1;
function mk(date, time, merchant, cat, amount, type, source, hasOrderNo, app, extra) {
  return Object.assign({
    id: _id++, date, time, merchant, cat, amount, type, source,
    hasOrderNo, app: app || '', refunded: 0, note: ''
  }, extra || {});
}

const SEED_DEC = [
  mk('2026-12-25', '08:12', '瑞幸咖啡', 'food', 19.90, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-12-25', '07:45', '地铁交通', 'transport', 4.00, 'PAYMENT', 'notif', false, '微信'),
  mk('2026-12-24', '19:32', '美团外卖', 'food', 38.50, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-12-24', '15:10', '京东商城', 'shopping', 129.00, 'PAYMENT', 'a11y', true, '微信', { refunded: 30, note: '日用品' }),
  mk('2026-12-24', '12:05', '转账给 房东张', 'housing', 2800.00, 'TRANSFER', 'a11y', true, '微信'),
  mk('2026-12-24', '09:20', '盒马鲜生', 'daily', 86.30, 'PAYMENT', 'notif', false, '微信'),
  mk('2026-12-23', '21:18', '滴滴出行', 'transport', 26.40, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-12-23', '18:02', '家人群（红包）', null, 200.00, 'RED_PACKET', 'a11y', true, '微信', { note: '发给家人群' }),
  mk('2026-12-23', '10:20', '楼下便利店', 'daily', 12.50, 'PAYMENT', 'manual', true, ''),
  mk('2026-12-22', '20:41', '猫眼电影', 'entertainment', 89.00, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-12-22', '12:30', '公司食堂', 'food', 15.00, 'PAYMENT', 'manual', true, ''),
  mk('2026-12-22', '09:15', '转账给 李四', null, 500.00, 'TRANSFER', 'a11y', true, '微信', { note: 'AA 饭钱' }),
  mk('2026-12-21', '09:05', '市第一医院', 'medical', 120.00, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-12-20', '19:40', '淘宝', 'shopping', 68.00, 'PAYMENT', 'notif', false, '支付宝', { refunded: 68 }),
  mk('2026-12-19', '21:30', '淘宝', 'shopping', 79.00, 'PAYMENT', 'a11y', true, '支付宝'),
  mk('2026-12-19', '15:00', '蜜雪冰城', 'food', 8.00, 'PAYMENT', 'voice', true, '', { note: '奶茶' }),
  mk('2026-12-18', '20:00', '腾讯视频', 'entertainment', 25.00, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-12-17', '11:20', '海底捞', 'food', 236.00, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-12-15', '10:00', '中石化加油站', 'transport', 300.00, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-12-12', '18:45', '山姆会员店', 'daily', 412.60, 'PAYMENT', 'notif', false, '微信'),
  mk('2026-12-10', '20:00', '理发店', 'other', 45.00, 'PAYMENT', 'manual', true, ''),
  mk('2026-12-08', '12:10', '瑞幸咖啡', 'food', 17.50, 'PAYMENT', 'notif', false, '微信'),
  mk('2026-12-05', '16:40', '花店', 'social', 168.00, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-12-03', '10:15', '物业费', 'housing', 320.00, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-12-02', '19:00', '兰州拉面', 'food', 32.00, 'PAYMENT', 'manual', true, '')
];

const SEED_NOV = [
  mk('2026-11-28', '12:10', '美团外卖', 'food', 42.00, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-11-26', '08:05', '瑞幸咖啡', 'food', 19.90, 'PAYMENT', 'notif', false, '微信'),
  mk('2026-11-24', '19:00', '海底捞', 'food', 188.00, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-11-20', '10:00', '转账给 房东张', 'housing', 2800.00, 'TRANSFER', 'a11y', true, '微信'),
  mk('2026-11-18', '20:00', '京东商城', 'shopping', 256.00, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-11-15', '08:00', '地铁交通', 'transport', 4.00, 'PAYMENT', 'notif', false, '微信'),
  mk('2026-11-12', '16:00', '山姆会员店', 'daily', 368.00, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-11-08', '19:00', '猫眼电影', 'entertainment', 78.00, 'PAYMENT', 'a11y', true, '微信'),
  mk('2026-11-05', '12:00', '市第一医院', 'medical', 85.00, 'PAYMENT', 'a11y', true, '微信')
];

// 2026 年 1–6 月与 7–10 月的历史样例，用于周 / 月 / 年消费趋势折线图
const SEED_HISTORY = [];
(function buildHistorySeeds() {
  [['01', 2220], ['02', 2600], ['03', 1920], ['04', 2180], ['05', 2440], ['06', 1880]].forEach(([mm, daily]) => {
    SEED_HISTORY.push(mk('2026-' + mm + '-01', '10:00', '转账给 房东张', 'housing', 2800.00, 'TRANSFER', 'a11y', true, '微信'));
    SEED_HISTORY.push(mk('2026-' + mm + '-18', '18:00', '日常生活消费', 'daily', daily, 'PAYMENT', 'a11y', false, '微信'));
  });
  // 7 月：¥2,380.00（最低）
  SEED_HISTORY.push(mk('2026-07-03', '12:10', '美团外卖', 'food', 400.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-07-10', '19:20', '优衣库', 'shopping', 399.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-07-12', '09:00', '机票', 'transport', 1000.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-07-18', '21:00', '滴滴出行', 'transport', 88.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-07-22', '20:00', '猫眼电影', 'entertainment', 72.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-07-28', '17:00', '山姆会员店', 'daily', 256.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-07-30', '10:00', '电费', 'housing', 165.00, 'PAYMENT', 'a11y', true, '微信'));
  // 8 月：¥3,705.00
  SEED_HISTORY.push(mk('2026-08-01', '10:00', '转账给 房东张', 'housing', 2800.00, 'TRANSFER', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-08-09', '12:00', '美团外卖', 'food', 520.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-08-16', '17:00', '盒马鲜生', 'daily', 260.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-08-20', '08:00', '地铁交通', 'transport', 100.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-08-25', '20:00', '腾讯视频', 'entertainment', 25.00, 'PAYMENT', 'a11y', true, '微信'));
  // 9 月：¥3,498.00
  SEED_HISTORY.push(mk('2026-09-01', '10:00', '转账给 房东张', 'housing', 2800.00, 'TRANSFER', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-09-10', '19:00', '海底捞', 'food', 168.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-09-15', '08:30', '瑞幸咖啡', 'food', 90.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-09-20', '08:00', '地铁交通', 'transport', 60.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-09-25', '21:00', '淘宝', 'shopping', 260.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-09-28', '09:05', '市第一医院', 'medical', 120.00, 'PAYMENT', 'a11y', true, '微信'));
  // 10 月：¥3,731.50
  SEED_HISTORY.push(mk('2026-10-01', '10:00', '转账给 房东张', 'housing', 2800.00, 'TRANSFER', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-10-08', '12:10', '美团外卖', 'food', 45.50, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-10-12', '16:00', '山姆会员店', 'daily', 305.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-10-18', '20:00', '京东商城', 'shopping', 420.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-10-22', '21:00', '滴滴出行', 'transport', 65.00, 'PAYMENT', 'a11y', true, '微信'));
  SEED_HISTORY.push(mk('2026-10-28', '20:00', '猫眼电影', 'entertainment', 96.00, 'PAYMENT', 'a11y', true, '微信'));
})();

let nextCustomCatId = 1;
const CAT_COLOR_CHOICES = ['#FF8A4C', '#3B9EF6', '#A78BFA', '#2BC7D6', '#F472B6', '#F43F5E', '#F4B63F', '#94A3B8', '#8B5CF6'];

function commonCatOptions() {
  const opts = [3, 4, 5, 6, 7, 8, 9];
  if (CAT_KEYS.length > 9) opts.push(CAT_KEYS.length);
  return opts;
}

let rules = [
  { id: 1, matchType: 'MERCHANT', key: '美团外卖', action: 'ASSIGN', cat: 'food' },
  { id: 2, matchType: 'MERCHANT', key: '瑞幸咖啡', action: 'ASSIGN', cat: 'food' },
  { id: 3, matchType: 'MERCHANT', key: '滴滴出行', action: 'ASSIGN', cat: 'transport' },
  { id: 4, matchType: 'COUNTERPARTY', key: '房东张', action: 'ASSIGN', cat: 'housing' },
  { id: 5, matchType: 'COUNTERPARTY', key: '张阿姨（旧同事）', action: 'EXCLUDE', cat: null },
  { id: 6, matchType: 'MERCHANT', key: '山姆会员店', action: 'ASSIGN', cat: 'daily' }
];
let nextRuleId = 10;

const SEED_LOGS = [
  { time: '12-25 08:12:05', title: '微信 · 支付成功页：支付成功 ¥19.90 · 瑞幸咖啡', tags: [{ t: '已记入 · 餐饮', c: 'ok' }, { t: '无障碍', c: 'info' }, { t: '有单号', c: 'refund' }], color: '#6774FF' },
  { time: '12-25 07:45:32', title: '微信 · 通知：已支付 ¥4.00 · 地铁', tags: [{ t: '已记入 · 交通', c: 'ok' }, { t: '通知', c: 'info' }, { t: '无单号', c: 'warn' }], color: '#5B9DF9' },
  { time: '12-24 18:02:11', title: '微信 · 红包详情页：红包金额 ¥200.00', tags: [{ t: '待分类', c: 'warn' }, { t: '无障碍', c: 'info' }], color: '#F59E0B' },
  { time: '12-24 12:05:40', title: '微信 · 转账详情页：转账给 房东张 ¥2800.00', tags: [{ t: '已记入 · 居住', c: 'ok' }, { t: '规则：房东张', c: 'refund' }], color: '#6774FF' },
  { time: '12-24 09:20:07', title: '微信 · 支付成功页：盒马鲜生 ¥86.30', tags: [{ t: '去重合并', c: 'grey' }, { t: '与通知同笔', c: 'grey' }], color: '#94A3B8' },
  { time: '12-23 22:10:02', title: '诊断 · 聊天页已跳过（不保存文字）', tags: [{ t: '原因：chat', c: 'grey' }, { t: '文本 12 条', c: 'grey' }], color: '#94A3B8' },
  { time: '12-23 21:18:44', title: '微信 · 支付成功页：支付成功 ¥26.40 · 滴滴出行', tags: [{ t: '已记入 · 交通', c: 'ok' }, { t: '无障碍', c: 'info' }], color: '#4F5DFF' }
];

const state = {
  screen: 'home',
  theme: 'light',
  themeSetting: 'light',
  themePreset: 'indigo',
  monthIdx: 0,
  records: SEED_HISTORY.concat(SEED_DEC, SEED_NOV),
  trendPeriod: 'month',
  trendSelected: null,
  calSelected: TODAY,
  filterCat: null,
  auditFilter: 'all',
  directSave: false,
  commonNotes: ['午饭', '打车', '超市', '奶茶', '早餐'],
  searchEnabled: true,
  searchQuery: '',
  autoUpdate: true,
  updateTimer: null,
  channels: { a11y: true, notif: true, persist: true },
  debugMode: false,
  editingId: null,
  catExpanded: false,
  commonCatCount: 6,
  draft: { amount: '', cat: '', merchant: '', note: '', source: 'manual', date: TODAY },
  renameCat: null,
  voiceResult: '',
  voiceBusy: false,
  pickId: null,
  logs: SEED_LOGS.slice(),
  debugApp: '微信',
  debugText: '支付成功\n瑞幸咖啡\n¥19.90\n支付方式 零钱\n交易单号 4200001234202612240001',
  parseResult: '',
  confirmCb: null,
  undoCb: null
};

/* ============================== 工具函数 ============================== */
function esc(s) {
  return String(s == null ? '' : s).replace(/[&<>"']/g, m => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[m]));
}
function fmt(n) {
  return '¥' + (Math.round((Number(n) || 0) * 100) / 100).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}
function round2(n) { return Math.round(n * 100) / 100; }
function netOf(r) { return Math.max(0, round2(r.amount - (r.refunded || 0))); }
function isAuto(r) { return r.source === 'a11y' || r.source === 'notif'; }
function sourceLabel(r) { return ({ a11y: '无障碍', notif: '通知', manual: '手动', voice: '语音' })[r.source] || '手动'; }
function txnLabel(r) { return ({ PAYMENT: '消费', TRANSFER: '转账', GROUP_AA: '群收款', RED_PACKET: '红包' })[r.type] || '消费'; }
function monthKey() { return MONTHS[state.monthIdx]; }
function monthLabel(key) {
  const parts = key.split('-');
  return parts[0] + '年' + Number(parts[1]) + '月';
}
function monthRecords() {
  const prefix = monthKey();
  return state.records.filter(r => r.date.startsWith(prefix));
}
function sortRecords(list) {
  return list.slice().sort((a, b) => (b.date + ' ' + b.time).localeCompare(a.date + ' ' + a.time));
}
function dateLabel(date) {
  const d = new Date(date + 'T00:00:00');
  const wd = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()];
  const md = (d.getMonth() + 1) + '月' + d.getDate() + '日';
  return (date === TODAY ? '今天 · ' : '') + md + ' · ' + wd;
}
function cleanKey(r) {
  return String(r.merchant || '').replace(/^转账给\s*/, '').replace(/（红包）$/, '').replace(/\(红包\)$/, '').trim();
}
function displayName(r) {
  let n = String(r.merchant || '');
  if (r.type === 'TRANSFER') n = n.replace(/^转账给\s*/, '');
  if (r.type === 'RED_PACKET') n = n.replace(/（红包）$/, '').replace(/\(红包\)$/, '');
  n = n.trim();
  return n.length > 16 ? n.slice(0, 15) + '…' : n;
}
function summarize(records) {
  const total = round2(records.reduce((s, r) => s + netOf(r), 0));
  const pending = round2(records.filter(r => !r.cat).reduce((s, r) => s + netOf(r), 0));
  const transfer = round2(records.filter(r => r.type !== 'PAYMENT').reduce((s, r) => s + netOf(r), 0));
  const byCat = {};
  records.forEach(r => {
    const k = r.cat || 'pending';
    const v = netOf(r);
    if (v <= 0) return;
    byCat[k] = round2((byCat[k] || 0) + v);
  });
  return { total, pending, transfer, consumption: round2(total - transfer), byCat };
}
function upsertRule(matchType, key, action, cat) {
  key = String(key || '').trim();
  if (!key) return null;
  let rule = rules.find(x => x.matchType === matchType && x.key === key);
  if (rule) {
    rule.action = action;
    rule.cat = action === 'EXCLUDE' ? null : (cat || null);
  } else {
    rule = { id: nextRuleId++, matchType, key, action, cat: action === 'EXCLUDE' ? null : (cat || null) };
    rules.push(rule);
  }
  return rule;
}

/* ============================== 导航与全局交互 ============================== */
function effectiveTheme(setting) {
  if (setting === 'system') {
    return (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches) ? 'dark' : 'light';
  }
  return setting === 'dark' ? 'dark' : 'light';
}
function applyEffectiveTheme() {
  const setting = state.themeSetting || 'light';
  const theme = effectiveTheme(setting);
  state.theme = theme;
  document.documentElement.dataset.theme = theme;
  const tl = document.getElementById('themeLight');
  const td = document.getElementById('themeDark');
  if (tl) tl.classList.toggle('active', theme === 'light');
  if (td) td.classList.toggle('active', theme === 'dark');
  document.querySelectorAll('.theme-seg-btn').forEach(btn => {
    btn.classList.toggle('active', btn.dataset.themeOpt === setting);
  });
}
// 侧栏日间 / 夜间切换（也会同步到 App 内「设置 → 主题外观」）
function setTheme(theme) {
  state.themeSetting = theme === 'dark' ? 'dark' : 'light';
  applyEffectiveTheme();
  if (document.getElementById('screen-settings')) renderSettings();
}
function setThemeSetting(value) {
  state.themeSetting = value;
  applyEffectiveTheme();
  renderSettings();
  showToast('主题已切换：' + ({ light: '浅色', dark: '深色', system: '跟随系统' })[value]);
}
function applyThemePreset() {
  const preset = THEME_PRESETS.find(p => p.id === (state.themePreset || 'indigo')) || THEME_PRESETS[0];
  document.documentElement.dataset.themePreset = preset.id;
  // 环形占比图里的主分类色跟随预设颜色
  CATS.housing.color = preset.chart;
  CATS.social.color = preset.social;
}
function setThemePreset(id) {
  const preset = THEME_PRESETS.find(p => p.id === id);
  if (!preset) return;
  state.themePreset = id;
  applyThemePreset();
  renderAll();
  showToast('已切换主题：' + preset.name);
}

function go(screen) {
  closeAllOverlays();
  state.screen = screen;
  try { history.replaceState(null, '', '#' + screen); } catch (e) { /* file:// 下忽略 */ }
  document.querySelectorAll('.screen').forEach(el => {
    const active = el.id === 'screen-' + screen;
    el.classList.toggle('active', active);
    if (active) el.scrollTop = 0;
  });
  updateChrome();
  renderAll();
}

function updateChrome() {
  const tabMap = { home: 'home', stats: 'stats', auto: 'auto', audit: 'auto', settings: 'settings', debug: 'settings' };
  document.querySelectorAll('.tab').forEach(t => t.classList.toggle('active', t.dataset.tab === tabMap[state.screen]));
  document.querySelectorAll('#jumpList .jump-btn').forEach(b => {
    if (b.dataset.action) { b.classList.remove('active'); return; }
    b.classList.toggle('active', b.dataset.go === state.screen);
  });
}

function toggleChannel(key) {
  state.channels[key] = !state.channels[key];
  renderAll();
  const msg = {
    a11y: state.channels.a11y ? '已开启无障碍采集' : '已暂停无障碍采集',
    notif: state.channels.notif ? '已开启通知兜底' : '已关闭通知兜底',
    persist: state.channels.persist ? '已开启常驻状态通知' : '已关闭常驻状态通知'
  }[key];
  showToast(msg);
}
function toggleDirectSave() {
  state.directSave = !state.directSave;
  renderSettings();
  showToast(state.directSave ? '已开启：语音识别成功将直接入账' : '已关闭：语音识别后先填表单确认');
}

function showToast(text, opts) {
  opts = opts || {};
  const el = document.getElementById('phoneToast');
  el.innerHTML = '<span class="toast-text">' + esc(text) + '</span>' +
    (opts.undo ? '<button class="toast-undo" onclick="runUndo()">撤销</button>' : '');
  el.classList.add('show');
  state.undoCb = opts.undo || null;
  if (state._toastTimer) clearTimeout(state._toastTimer);
  state._toastTimer = setTimeout(() => {
    el.classList.remove('show');
    state.undoCb = null;
  }, opts.undo ? 5000 : 2800);
}
function runUndo() {
  const cb = state.undoCb;
  state.undoCb = null;
  if (state._toastTimer) clearTimeout(state._toastTimer);
  document.getElementById('phoneToast').classList.remove('show');
  if (cb) cb();
}

function closeOverlay(id) {
  if (id === 'overlayConfirm' && state.updateTimer) {
    clearInterval(state.updateTimer);
    state.updateTimer = null;
  }
  const el = document.getElementById(id);
  if (el) { el.classList.remove('open'); el.innerHTML = ''; }
}
function closeAllOverlays() {
  ['overlayAdd', 'overlayPicker', 'overlayInfo', 'overlayConfirm'].forEach(closeOverlay);
}

function showConfirm(opts) {
  state.confirmCb = opts.onConfirm || null;
  const o = document.getElementById('overlayConfirm');
  o.innerHTML = '<div class="dialog" onclick="event.stopPropagation()">' +
    '<div class="dialog-icon ' + (opts.danger ? 'danger' : 'warn') + '"><svg class="icon" style="width:22px;height:22px"><use href="#' + (opts.danger ? 'i-trash' : 'i-alert') + '"/></svg></div>' +
    '<h3>' + esc(opts.title) + '</h3><p>' + esc(opts.body) + '</p>' +
    '<div class="dialog-actions"><button class="btn btn-ghost" onclick="closeOverlay(\'overlayConfirm\')">取消</button>' +
    '<button class="btn ' + (opts.danger ? 'btn-danger' : 'btn-primary') + '" onclick="runConfirm()">' + esc(opts.confirmText || '确定') + '</button></div></div>';
  o.classList.add('open');
}
function runConfirm() {
  const cb = state.confirmCb;
  state.confirmCb = null;
  closeOverlay('overlayConfirm');
  if (cb) cb();
}

/* ============================== 渲染：首页 ============================== */
function catIconHtml(catKey, cls) {
  const c = CATS[catKey] || CATS.pending;
  return '<span class="' + (cls || 'cat-ico') + '" style="background:' + c.color + '20;color:' + c.color + '"><svg class="icon"><use href="#' + c.icon + '"/></svg></span>';
}

function recordRowHtml(r, opts) {
  opts = opts || {};
  const c = r.cat ? CATS[r.cat] : CATS.pending;
  const net = netOf(r);
  const refunded = r.refunded || 0;
  const fullRefund = refunded > 0 && refunded >= r.amount;
  const partial = refunded > 0 && !fullRefund;

  let amtHtml;
  if (fullRefund) {
    amtHtml = '<span class="strike">' + fmt(r.amount) + '</span><small>已全额退款</small>';
  } else {
    amtHtml = fmt(net) + (partial ? '<small>已退 ' + fmt(refunded) + '</small>' : '');
  }

  let meta = '<span style="color:' + c.color + ';font-weight:700">' + c.name + '</span>';
  if (r.type !== 'PAYMENT') meta += '<span class="dot"></span><span>' + txnLabel(r) + '</span>';
  meta += '<span class="dot"></span><span>' + esc(r.time) + '</span>';

  let pills = '';
  if (opts.audit) {
    pills += '<span class="tag ' + (r.source === 'a11y' ? 'ok' : 'info') + '">' + sourceLabel(r) + (r.app ? ' · ' + r.app : '') + '</span>';
    pills += r.hasOrderNo ? '<span class="tag refund">有单号</span>' : '<span class="tag warn">无单号</span>';
    if (!r.cat) pills += '<span class="tag warn">待分类</span>';
    if (fullRefund) pills += '<span class="tag refund">已退款</span>';
  }

  if (opts.showDate) {
    const parts = r.date.split('-');
    meta += '<span class="dot"></span><span>' + Number(parts[1]) + '月' + Number(parts[2]) + '日</span>';
  }
  const rowCls = 'rec-row' + (!r.cat ? ' pending' : '');
  const inner = '<span class="rec-ico" style="background:' + c.color + '20;color:' + c.color + '"><svg class="icon"><use href="#' + c.icon + '"/></svg></span>' +
    '<span class="rec-main"><span class="rec-name">' + esc(displayName(r)) + '</span>' +
    '<span class="rec-meta">' + meta + '</span>' +
    (pills ? '<span class="rec-meta" style="margin-top:3px">' + pills + '</span>' : '') +
    '</span><span class="rec-amt">' + amtHtml + '</span>';
  const aria = 'aria-label="' + esc(displayName(r)) + ' ' + fmt(net) + '"';
  // 默认记录行支持左滑显示删除图标（删除需二次确认）；opts.swipeDelete === false 时仅可点击编辑、不可左滑删除（用于统计页明细）
  if (opts.swipeDelete === false) {
    return '<button type="button" class="' + rowCls + '" onclick="openAddSheet(' + r.id + ')" ' + aria + '>' + inner + '</button>';
  }
  return '<div class="swipe-wrap" data-rec-id="' + r.id + '">' +
    '<button type="button" class="swipe-del" onclick="confirmDeleteRecordById(' + r.id + ')" aria-label="删除这笔记录"><svg class="icon"><use href="#i-trash"/></svg><span>删除</span></button>' +
    '<button type="button" class="' + rowCls + '" onclick="onRecRowClick(event, ' + r.id + ')" onpointerdown="recSwipeStart(event, this)" ' + aria + '>' + inner + '</button></div>';
}

function legendItemHtml(key, val, total) {
  const c = CATS[key] || CATS.other;
  const pct = total > 0 ? (val / total * 100) : 0;
  const dim = state.filterCat && state.filterCat !== key ? ' dim' : '';
  return '<button class="legend-item' + dim + '" onclick="toggleFilter(\'' + key + '\')" aria-label="按' + c.name + '筛选明细">' +
    '<span class="legend-dot" style="background:' + c.color + '"></span>' +
    '<span class="legend-name">' + c.name + '</span>' +
    '<span class="legend-amt">' + fmt(val) + '</span>' +
    '<span class="legend-pct">' + pct.toFixed(1) + '%</span></button>';
}

function buildSpendingCardHtml(first) {
  const recs = monthRecords();
  const s = summarize(recs);
  const entries = Object.entries(s.byCat).sort((a, b) => b[1] - a[1]);
  const autoCount = recs.filter(isAuto).length;

  let donutBg = 'var(--surface-3)';
  if (s.total > 0 && entries.length) {
    let acc = 0;
    const stops = entries.map(([k, v]) => {
      const st = acc / s.total * 360;
      acc += v;
      const en = acc / s.total * 360;
      return CATS[k].color + ' ' + st.toFixed(2) + 'deg ' + en.toFixed(2) + 'deg';
    });
    donutBg = 'conic-gradient(' + stops.join(', ') + ')';
  }

  const legendTop = entries.slice(0, 4).map(([k, v]) => legendItemHtml(k, v, s.total)).join('') ||
    '<div class="chart-hint">这个月还没有支出记录</div>';
  const barsHtml = entries.map(([k, v]) => {
    const c = CATS[k];
    const pct = s.total > 0 ? v / s.total * 100 : 0;
    return '<button class="bar-row" onclick="toggleFilter(\'' + k + '\')">' +
      '<span class="bar-name"><i style="background:' + c.color + '"></i>' + c.name + '</span>' +
      '<span class="bar-track"><span class="bar-fill" style="width:' + pct.toFixed(1) + '%;background:' + c.color + '"></span></span>' +
      '<span class="bar-pct">' + pct.toFixed(1) + '%</span></button>';
  }).join('');

  return '<section class="card" id="spendCard"' + (first ? ' style="margin-top:0"' : '') + '>' +
    '<div class="sec-head"><div class="sec-title">支出占比 <span class="muted-count">' + (entries.some(([k]) => k === 'pending') ? '9 类 + 待分类' : entries.length + ' 项') + '</span></div>' +
      '<button class="sec-link" onclick="go(\'auto\')">自动记账 ' + autoCount + ' 笔 <svg class="icon"><use href="#i-chev-right"/></svg></button></div>' +
    '<div class="chart-wrap">' +
      '<div class="donut" style="background:' + donutBg + '"><div class="donut-center"><strong>' + entries.length + '</strong><span>项支出</span></div></div>' +
      '<div class="legend">' + legendTop + '</div>' +
    '</div>' +
    (entries.length > 4 ? '<div class="bars" id="allBars">' + barsHtml + '</div>' : '') +
    '<div class="chart-foot"><span class="chart-hint">点分类图例查看该分类明细</span>' +
      (entries.length > 4 ? '<button class="text-btn" id="barsToggle" onclick="toggleBars(this)"><span>展开全部</span><svg class="icon"><use href="#i-chev-down"/></svg></button>' : '') +
    '</div>' +
  '</section>';
}

function renderHome() {
  const recs = monthRecords();
  const s = summarize(recs);
  const pendingRecs = recs.filter(r => !r.cat);

  // 按分类筛选后的明细
  let shown = recs;
  if (state.filterCat) shown = recs.filter(r => (r.cat || 'pending') === state.filterCat);
  shown = sortRecords(shown);
  const groups = {};
  shown.forEach(r => { (groups[r.date] = groups[r.date] || []).push(r); });
  let detailHtml;
  if (!shown.length) {
    detailHtml = '<div class="empty-state"><div class="empty-ico"><svg class="icon" style="width:24px;height:24px"><use href="#i-wallet"/></svg></div><br>' +
      (state.filterCat ? '这个分类还没有记录' : '这个月还没有记录') +
      (state.filterCat ? '<br><button class="text-btn" onclick="toggleFilter(null)">清除筛选</button>' : '') + '</div>';
  } else {
    detailHtml = Object.keys(groups).sort().reverse().map(date => {
      const list = groups[date];
      const sum = round2(list.reduce((acc, r) => acc + netOf(r), 0));
      return '<div class="day-group"><div class="day-head"><span>' + dateLabel(date) + '</span><span class="day-sum">' + fmt(sum) + '</span></div>' +
        '<div class="rec-list">' + list.map(r => recordRowHtml(r)).join('') + '</div></div>';
    }).join('');
  }

  const pendingHtml = pendingRecs.length ? (
    '<div class="pending-banner">' +
      '<span class="pending-ico"><svg class="icon"><use href="#i-pending"/></svg></span>' +
      '<span class="pending-main"><strong>' + pendingRecs.length + ' 笔待分类 · ' + fmt(s.pending) + '</strong>' +
      '<span>' + pendingRecs.map(r => esc(displayName(r))).join('、') + '</span></span>' +
      '<button class="mini-amber-btn" onclick="openPendingPicker()">去分类</button></div>'
  ) : '';

  const idx = state.monthIdx;
  const canPrev = idx < MONTHS.length - 1;
  const canNext = idx > 0;
  const filterChip = state.filterCat ? (
    '<span class="filter-chip">仅看：' + CATS[state.filterCat].name +
    '<button onclick="toggleFilter(null)" aria-label="清除筛选"><svg class="icon"><use href="#i-x"/></svg></button></span>'
  ) : '';

  document.getElementById('screen-home').innerHTML =
    '<div class="topbar">' +
      '<div class="logo-row"><span class="logo-mark">¥</span><h1 class="brand">简账</h1></div>' +
      '<div class="top-right">' +
        (state.searchEnabled ? '<button class="top-icon-btn" onclick="openSearchOverlay()" aria-label="搜索账单" title="搜索账单"><svg class="icon"><use href="#i-search"/></svg></button>' : '') +
      '</div>' +
    '</div>' +
    '<section class="hero" aria-label="本月总支出">' +
      '<div class="hero-top"><span class="hero-label">本月总支出</span>' +
        '<div class="month-switch">' +
          '<button class="month-btn" onclick="changeMonth(-1)" ' + (canPrev ? '' : 'disabled') + ' aria-label="上个月"><svg class="icon"><use href="#i-chev-left"/></svg></button>' +
          '<button class="month-label month-link" onclick="go(\'stats\')" aria-label="查看 ' + monthLabel(monthKey()) + ' 统计（日历、支出占比与消费趋势）" title="点击查看该月统计">' + monthLabel(monthKey()) + '<svg class="icon"><use href="#i-calendar"/></svg></button>' +
          '<button class="month-btn" onclick="changeMonth(1)" ' + (canNext ? '' : 'disabled') + ' aria-label="下个月"><svg class="icon"><use href="#i-chev-right"/></svg></button>' +
        '</div></div>' +
      '<div class="hero-amount"><span class="cur">¥</span>' + (Math.round(s.total * 100) / 100).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) + '</div>' +
      '<div class="hero-sub">' + (s.pending > 0 ? '含待分类 ' + fmt(s.pending) + ' · 退款已扣除' : '退款已扣除 · 只统计计入支出的记录') + '</div>' +
      '<div class="hero-chips">' +
        '<div class="hero-chip"><span>消费</span><strong>' + fmt(s.consumption) + '</strong></div>' +
        '<div class="hero-chip"><span>转账 / 红包</span><strong>' + fmt(s.transfer) + '</strong></div>' +
      '</div>' +
    '</section>' +
    pendingHtml +
    '<section class="card" id="detailAnchor">' +
      '<div class="sec-head"><div class="sec-title">明细 <span class="muted-count">' + (state.filterCat ? '' : recs.length + ' 笔') + '</span>' + filterChip + '</div>' +
        '<button class="sec-link" onclick="go(\'stats\')">统计 <svg class="icon"><use href="#i-chev-right"/></svg></button></div>' +
      detailHtml +
    '</section>';
}

/* ============================== 消费趋势折线图（周 / 月 / 年） ============================== */
function dateToStr(d) {
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
}
function shortMoney(v) {
  if (v >= 10000) {
    const w = v / 10000;
    return '¥' + (Math.abs(w - Math.round(w)) < 0.05 ? Math.round(w) : w.toFixed(1)) + '万';
  }
  if (v >= 1000) {
    const k = v / 1000;
    return '¥' + (Math.abs(k - Math.round(k)) < 0.05 ? Math.round(k) : k.toFixed(1)) + 'k';
  }
  return '¥' + Math.round(v);
}
function getTrendData(period) {
  if (period === 'week') {
    // 最近 8 周（周一为一周开始）
    const base = new Date(TODAY + 'T00:00:00');
    const dow = (base.getDay() + 6) % 7;
    const thisMonday = new Date(base);
    thisMonday.setDate(base.getDate() - dow);
    const pts = [];
    for (let i = 7; i >= 0; i--) {
      const start = new Date(thisMonday);
      start.setDate(thisMonday.getDate() - i * 7);
      const end = new Date(start);
      end.setDate(start.getDate() + 6);
      const s = dateToStr(start), e = dateToStr(end);
      const value = round2(state.records
        .filter(r => r.date >= s && r.date <= e)
        .reduce((a, r) => a + netOf(r), 0));
      pts.push({ label: (start.getMonth() + 1) + '/' + start.getDate(), name: (start.getMonth() + 1) + '月' + start.getDate() + '日当周', value });
    }
    return { unit: '周', subtitle: '最近 8 周', points: pts };
  }
  if (period === 'year') {
    const curYear = TODAY.slice(0, 4);
    const curTotal = round2(state.records
      .filter(r => r.date.startsWith(curYear))
      .reduce((a, r) => a + netOf(r), 0));
    return {
      unit: '年', subtitle: '最近 3 年',
      points: [
        { label: '2024', name: '2024年', value: 43860.40 },
        { label: '2025', name: '2025年', value: 49720.80 },
        { label: curYear, name: curYear + '年（截至今天）', value: curTotal }
      ]
    };
  }
  // 最近 6 个月（到当前查看的月份为止）
  const ym = monthKey().split('-').map(Number);
  const pts = [];
  for (let i = 5; i >= 0; i--) {
    const d = new Date(ym[0], ym[1] - 1 - i, 1);
    const key = d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0');
    const value = round2(state.records
      .filter(r => r.date.startsWith(key))
      .reduce((a, r) => a + netOf(r), 0));
    pts.push({ label: (d.getMonth() + 1) + '月', name: d.getFullYear() + '年' + (d.getMonth() + 1) + '月', value });
  }
  return { unit: '月', subtitle: '最近 6 个月', points: pts };
}
function niceTrendMax(v) {
  if (v <= 100) return Math.ceil(v / 20) * 20 || 20;
  if (v <= 1000) return Math.ceil(v / 200) * 200;
  if (v <= 10000) return Math.ceil(v / 1000) * 1000;
  if (v <= 100000) return Math.ceil(v / 10000) * 10000;
  return Math.ceil(v / 50000) * 50000;
}
function smoothLinePath(coords) {
  if (!coords.length) return '';
  const f = n => n.toFixed(1);
  if (coords.length === 1) return 'M ' + f(coords[0].x) + ' ' + f(coords[0].y);
  let d = 'M ' + f(coords[0].x) + ' ' + f(coords[0].y);
  for (let i = 0; i < coords.length - 1; i++) {
    const p0 = coords[i - 1] || coords[i];
    const p1 = coords[i];
    const p2 = coords[i + 1];
    const p3 = coords[i + 2] || p2;
    const cp1x = p1.x + (p2.x - p0.x) / 6;
    const cp1y = p1.y + (p2.y - p0.y) / 6;
    const cp2x = p2.x - (p3.x - p1.x) / 6;
    const cp2y = p2.y - (p3.y - p1.y) / 6;
    d += ' C ' + f(cp1x) + ' ' + f(cp1y) + ', ' + f(cp2x) + ' ' + f(cp2y) + ', ' + f(p2.x) + ' ' + f(p2.y);
  }
  return d;
}
function buildTrendCardHtml() {
  const period = state.trendPeriod || 'month';
  const data = getTrendData(period);
  const pts = data.points;
  const W = 322, H = 176, L = 36, R = 14, T = 30, B = 26;
  const plotW = W - L - R, plotH = H - T - B;
  const values = pts.map(p => p.value);
  const maxV = Math.max.apply(null, values.concat([1]));
  const yMax = niceTrendMax(maxV);
  const yOf = v => T + plotH - (v / yMax) * plotH;
  const xOf = i => pts.length <= 1 ? L + plotW / 2 : L + plotW * i / (pts.length - 1);
  const coords = pts.map((p, i) => ({ x: xOf(i), y: yOf(p.value), label: p.label, name: p.name, value: p.value }));
  const linePath = smoothLinePath(coords);
  const lastC = coords[coords.length - 1];
  const firstC = coords[0];
  const baseY = (T + plotH).toFixed(1);
  const areaPath = linePath + ' L ' + lastC.x.toFixed(1) + ' ' + baseY + ' L ' + firstC.x.toFixed(1) + ' ' + baseY + ' Z';

  let maxIdx = 0, minIdx = 0;
  pts.forEach((p, i) => {
    if (p.value > pts[maxIdx].value) maxIdx = i;
    if (p.value < pts[minIdx].value) minIdx = i;
  });
  if (maxIdx === minIdx) {
    minIdx = pts.length > 1 ? (maxIdx === 0 ? 1 : 0) : 0;
  }

  const f = n => n.toFixed(1);
  let svg = '<svg viewBox="0 0 ' + W + ' ' + H + '" role="img" aria-label="' + (data.unit === '周' ? '周' : data.unit === '年' ? '年' : '月') + '度消费趋势折线图">' +
    '<defs><linearGradient id="trendGrad" x1="0" y1="0" x2="0" y2="1">' +
      '<stop offset="0%" stop-color="var(--primary)" stop-opacity="0.24"/>' +
      '<stop offset="100%" stop-color="var(--primary)" stop-opacity="0"/>' +
    '</linearGradient></defs>';
  [0, yMax / 2, yMax].forEach(tick => {
    const gy = yOf(tick);
    svg += '<line x1="' + L + '" y1="' + f(gy) + '" x2="' + (W - R) + '" y2="' + f(gy) + '" stroke="var(--line)" stroke-width="1"' + (tick === 0 ? '' : ' stroke-dasharray="3 4"') + '/>';
    svg += '<text x="' + (L - 6) + '" y="' + f(gy + 3) + '" text-anchor="end" font-size="9" fill="var(--muted)">' + (tick === 0 ? '0' : shortMoney(tick)) + '</text>';
  });
  svg += '<path d="' + areaPath + '" fill="url(#trendGrad)"/>';
  svg += '<path d="' + linePath + '" fill="none" stroke="var(--primary)" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/>';

  coords.forEach(c => {
    svg += '<text x="' + f(c.x) + '" y="' + (H - 8) + '" text-anchor="middle" font-size="9.5" fill="var(--muted)">' + esc(c.label) + '</text>';
  });

  const sel = state.trendSelected;
  coords.forEach((c, i) => {
    const isMax = i === maxIdx, isMin = i === minIdx, isSel = sel === i;
    const color = isMax ? 'var(--amber)' : isMin ? 'var(--primary-deep)' : 'var(--primary)';
    const r = isSel ? 5.5 : (isMax || isMin ? 5 : 4);
    svg += '<circle cx="' + f(c.x) + '" cy="' + f(c.y) + '" r="' + r + '" fill="var(--surface)" stroke="' + color + '" stroke-width="' + (isSel ? 3 : 2.2) + '"/>';
    if ((isMax || isMin) && !isSel) {
      const tag = (isMax ? '最高 ' : '最低 ') + shortMoney(c.value);
      const ly = Math.max(11, c.y - 11);
      svg += '<text x="' + f(c.x) + '" y="' + f(ly) + '" text-anchor="middle" font-size="9" font-weight="700" fill="' + color + '">' + tag + '</text>';
    }
    svg += '<circle class="trend-point" cx="' + f(c.x) + '" cy="' + f(c.y) + '" r="15" fill="transparent" onclick="selectTrendPoint(' + i + ')" aria-label="' + esc(c.name + ' ' + fmt(c.value)) + '"/>';
  });

  if (sel != null && coords[sel]) {
    const c = coords[sel];
    const text = fmt(c.value);
    const bw = Math.max(60, text.length * 7 + 18);
    let bx = c.x - bw / 2;
    bx = Math.max(L - 10, Math.min(W - R - bw + 10, bx));
    const by = Math.max(2, c.y - 42);
    svg += '<g pointer-events="none">' +
      '<rect x="' + f(bx) + '" y="' + f(by) + '" width="' + bw + '" height="20" rx="8" fill="var(--ink)"/>' +
      '<text x="' + f(bx + bw / 2) + '" y="' + f(by + 13.5) + '" text-anchor="middle" font-size="10" font-weight="700" fill="var(--bg)">' + text + '</text></g>';
  }
  svg += '</svg>';

  const maxP = pts[maxIdx], minP = pts[minIdx];
  const segBtns = [['week', '周'], ['month', '月'], ['year', '年']].map(([k, label]) =>
    '<button type="button" class="seg-btn' + (period === k ? ' active' : '') + '" onclick="setTrendPeriod(\'' + k + '\')">' + label + '</button>'
  ).join('');

  return '<section class="card" id="trendCard">' +
    '<div class="sec-head"><div class="sec-title">消费趋势 <span class="muted-count">' + data.subtitle + '</span></div>' +
      '<div class="trend-seg" role="group" aria-label="趋势周期">' + segBtns + '</div></div>' +
    '<div class="trend-chart">' + svg + '</div>' +
    '<div class="trend-summary">' +
      '<span><i class="t-dot" style="background:var(--amber)"></i>最高 <b>' + esc(maxP.name) + '</b><strong>' + fmt(maxP.value) + '</strong></span>' +
      '<span><i class="t-dot" style="background:var(--primary-deep)"></i>最低 <b>' + esc(minP.name) + '</b><strong>' + fmt(minP.value) + '</strong></span>' +
      '<span class="trend-hint">点圆点看金额</span>' +
    '</div>' +
  '</section>';
}
function renderStats() {
  const calData = getCalendarData();
  document.getElementById('screen-stats').innerHTML =
    '<div class="page-head">' +
      '<div class="page-title-wrap"><h1 class="page-title">统计</h1><div class="page-sub">' + monthLabel(monthKey()) + ' · 日历、支出占比与消费趋势</div></div>' +
    '</div>' +
    buildCalendarCardHtml('stats', calData) +
    buildCalendarDetailHtml('stats', calData) +
    buildSpendingCardHtml(false) +
    buildTrendCardHtml();
}
function refreshTrendCard() {
  const el = document.getElementById('trendCard');
  if (el) el.outerHTML = buildTrendCardHtml();
}
function setTrendPeriod(period) {
  if (!['week', 'month', 'year'].includes(period)) return;
  state.trendPeriod = period;
  state.trendSelected = null;
  refreshTrendCard();
}
function selectTrendPoint(index) {
  state.trendSelected = state.trendSelected === index ? null : index;
  refreshTrendCard();
}

function changeMonth(delta) {
  // delta = -1 看更早的月份（数组下标 +1），delta = +1 回到更新的月份（下标 -1）
  const next = state.monthIdx - delta;
  if (next < 0 || next >= MONTHS.length) return;
  state.monthIdx = next;
  state.filterCat = null;
  state.auditFilter = 'all';
  state.calSelected = defaultCalDate();
  renderAll();
}
function defaultCalDate() {
  const key = monthKey();
  if (key === TODAY.slice(0, 7)) return TODAY;
  const dates = Array.from(new Set(monthRecords().map(r => r.date))).sort();
  return dates.length ? dates[dates.length - 1] : key + '-01';
}
function toggleFilter(key) {
  state.filterCat = state.filterCat === key ? null : key;
  if (state.screen === 'stats') {
    // 在统计页点分类图例：回到月度首页并定位到筛选后的明细
    go('home');
    if (state.filterCat) {
      setTimeout(() => {
        const el = document.getElementById('detailAnchor');
        if (el) el.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }, 60);
    }
    return;
  }
  renderHome();
  if (state.filterCat) {
    setTimeout(() => {
      const el = document.getElementById('detailAnchor');
      if (el) el.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }, 30);
  }
}
function toggleBars(btn) {
  const bars = document.getElementById('allBars');
  if (!bars) return;
  const open = bars.classList.toggle('open');
  btn.classList.toggle('open', open);
  btn.querySelector('span').textContent = open ? '收起' : '展开全部';
}

/* ============================== 渲染：日期视图（日历） ============================== */
function shortAmount(t) {
  if (t >= 1000) return Math.round(t).toLocaleString('zh-CN');
  if (t >= 100) return String(Math.round(t));
  if (Number.isInteger(t)) return String(t);
  return t.toFixed(1);
}
function getCalendarData() {
  const key = monthKey();
  const parts = key.split('-');
  const y = Number(parts[0]);
  const m = Number(parts[1]);
  const recs = monthRecords();
  const s = summarize(recs);
  const days = new Date(y, m, 0).getDate();
  const firstDow = (new Date(y, m - 1, 1).getDay() + 6) % 7; // 周一作为一周第一天

  const byDay = {};
  recs.forEach(r => { (byDay[r.date] = byDay[r.date] || []).push(r); });
  const totals = {};
  Object.keys(byDay).forEach(d => {
    totals[d] = round2(byDay[d].reduce((a, r) => a + netOf(r), 0));
  });
  const activeDays = Object.keys(totals).filter(d => totals[d] > 0).length;
  const maxT = Math.max(1, ...Object.values(totals));

  if (!state.calSelected || !state.calSelected.startsWith(key)) state.calSelected = defaultCalDate();

  return { key, y, m, recs, s, days, firstDow, byDay, totals, activeDays, maxT,
    selRecs: sortRecords(byDay[state.calSelected] || []),
    selTotal: totals[state.calSelected] || 0 };
}
function buildCalendarCardHtml(ctx, data) {
  const { key, y, m, s, days, firstDow, byDay, totals, activeDays, maxT } = data;
  let cells = '';
  for (let i = 0; i < firstDow; i++) cells += '<span class="cal-cell empty" aria-hidden="true"></span>';
  for (let d = 1; d <= days; d++) {
    const ds = key + '-' + String(d).padStart(2, '0');
    const t = totals[ds] || 0;
    const has = !!byDay[ds];
    const sel = state.calSelected === ds;
    const today = ds === TODAY;
    const alpha = has ? Math.round(t > 0 ? 8 + 20 * Math.pow(t / maxT, 0.7) : 6) : 0;
    const amt = has ? (t > 0 ? '¥' + shortAmount(t) : '¥0') : '';
    const cls = 'cal-cell' + (has ? ' has' : '') + (sel ? ' selected' : '') + (today ? ' today' : '');
    const style = has ? ' style="--alpha:' + alpha + '%"' : '';
    const aria = m + '月' + d + '日' + (has ? '，支出 ' + fmt(t) : '，无支出');
    cells += '<button class="' + cls + '"' + style + ' onclick="selectCalDay(\'' + ds + '\', \'' + ctx + '\')" aria-label="' + aria + '" aria-pressed="' + (sel ? 'true' : 'false') + '">' +
      '<span class="cal-num">' + d + '</span>' +
      (amt ? '<span class="cal-amt">' + amt + '</span>' : '') + '</button>';
  }
  const idx = state.monthIdx;
  const canPrev = idx < MONTHS.length - 1;
  const canNext = idx > 0;
  return '<section class="card" id="calCard-' + ctx + '"' + (ctx === 'stats' ? ' style="margin-top:0"' : '') + '>' +
    '<div class="cal-top">' +
      '<div><div class="cal-title">' + y + '年' + m + '月</div>' +
      '<div class="cal-sub">合计 ' + fmt(s.total) + ' · ' + activeDays + ' 天有支出</div></div>' +
      '<div class="cal-month-nav">' +
        '<button class="cal-nav-btn" onclick="changeMonth(-1)" ' + (canPrev ? '' : 'disabled') + ' aria-label="上个月"><svg class="icon"><use href="#i-chev-left"/></svg></button>' +
        '<button class="cal-nav-btn" onclick="changeMonth(1)" ' + (canNext ? '' : 'disabled') + ' aria-label="下个月"><svg class="icon"><use href="#i-chev-right"/></svg></button>' +
      '</div>' +
    '</div>' +
    '<div class="weekdays" aria-hidden="true"><span>一</span><span>二</span><span>三</span><span>四</span><span>五</span><span>六</span><span>日</span></div>' +
    '<div class="cal-grid" role="grid" aria-label="' + y + '年' + m + '月支出日历">' + cells + '</div>' +
    '<div class="cal-legend"><span class="cal-scale" aria-hidden="true"><i style="--p:8%"></i><i style="--p:16%"></i><i style="--p:28%"></i></span><span>色块越深，当天支出越多；金额已扣退款、含待分类</span></div>' +
  '</section>';
}
function buildCalendarDetailHtml(ctx, data) {
  const selRecs = data.selRecs;
  let selHtml;
  if (!selRecs.length) {
    selHtml = '<div class="empty-state" style="padding:16px 8px"><div class="empty-ico"><svg class="icon" style="width:22px;height:22px"><use href="#i-calendar"/></svg></div><br>这一天没有支出记录</div>';
  } else {
    // 统计页的当天明细不允许左滑删除；独立日期视图（侧栏跳转）仍可左滑删除
    selHtml = '<div class="rec-list">' + selRecs.map(r => recordRowHtml(r, { swipeDelete: ctx !== 'stats' })).join('') + '</div>';
  }
  return '<section class="card" id="calDetail-' + ctx + '">' +
    '<div class="sec-head"><div class="sec-title">' + dateLabel(state.calSelected) +
      ' <span class="muted-count">' + (selRecs.length ? selRecs.length + ' 笔' : '无记录') + '</span></div>' +
      (selRecs.length ? '<span class="cal-day-sum">' + fmt(data.selTotal) + '</span>' : '') + '</div>' +
    selHtml +
  '</section>';
}
function renderCalendar() {
  const data = getCalendarData();
  document.getElementById('screen-calendar').innerHTML =
    '<div class="page-head">' +
      '<button class="back-btn" onclick="go(\'home\')" aria-label="返回月度首页"><svg class="icon"><use href="#i-chev-left"/></svg></button>' +
      '<div class="page-title-wrap"><h1 class="page-title">日期视图</h1><div class="page-sub">按天查看支出，点日期看当天明细</div></div>' +
    '</div>' +
    buildCalendarCardHtml('calendar', data) +
    buildCalendarDetailHtml('calendar', data);
}
function selectCalDay(ds, ctx) {
  ctx = ctx || 'calendar';
  state.calSelected = ds;
  if (ctx === 'stats') {
    const data = getCalendarData();
    const card = document.getElementById('calCard-stats');
    const detail = document.getElementById('calDetail-stats');
    if (card) card.outerHTML = buildCalendarCardHtml('stats', data);
    if (detail) detail.outerHTML = buildCalendarDetailHtml('stats', data);
  } else {
    renderCalendar();
  }
  setTimeout(() => {
    const el = document.getElementById('calDetail-' + ctx);
    if (el) el.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }, 30);
}

/* ============================== 渲染：自动记账 ============================== */
function renderAuto() {
  const recs = monthRecords();
  const autoRecs = recs.filter(isAuto);
  const autoTotal = round2(autoRecs.reduce((s, r) => s + netOf(r), 0));
  const autoPending = autoRecs.filter(r => !r.cat);
  const noOrder = autoRecs.filter(r => !r.hasOrderNo);
  const refunded = autoRecs.filter(r => (r.refunded || 0) > 0);
  const autoTransfer = round2(autoRecs.filter(r => r.type !== 'PAYMENT').reduce((s, r) => s + netOf(r), 0));
  const autoConsume = round2(autoTotal - autoTransfer);
  const running = state.channels.a11y || state.channels.notif;
  const ruleCount = rules.length;
  const excludeCount = rules.filter(r => r.action === 'EXCLUDE').length;

  const checkRow = (ok, title, sub, stateText) =>
    '<div class="check-row">' +
      '<span class="check-ico' + (ok ? '' : ' warn') + '"><svg class="icon"><use href="#' + (ok ? 'i-check' : 'i-alert') + '"/></svg></span>' +
      '<span class="check-main"><strong>' + title + '</strong><span>' + sub + '</span></span>' +
      '<span class="check-state' + (ok ? '' : ' warn') + '">' + stateText + '</span></div>';

  const switchRow = (key, title, sub) =>
    '<div class="switch-row"><span class="switch-main"><strong>' + title + '</strong><span>' + sub + '</span></span>' +
    '<button class="switch' + (state.channels[key] ? ' on' : '') + '" role="switch" aria-checked="' + (state.channels[key] ? 'true' : 'false') + '" aria-label="' + title + '" onclick="toggleChannel(\'' + key + '\')"></button></div>';

  document.getElementById('screen-auto').innerHTML =
    '<div class="page-head">' +
      '<div class="page-title-wrap"><h1 class="page-title">自动记账</h1><div class="page-sub">' + monthLabel(monthKey()) + ' · 微信 &amp; 支付宝</div></div>' +
      '<span class="status-pill' + (running ? '' : ' off') + '"><span class="pulse-dot"></span>' + (running ? '运行中' : '已暂停') + '</span>' +
    '</div>' +
    '<section class="auto-hero">' +
      '<div class="auto-hero-label">本月自动记账</div>' +
      '<div class="auto-hero-main"><div class="auto-hero-num"><span style="font-size:20px">¥</span>' +
        autoTotal.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) +
        '<small>' + autoRecs.length + ' 笔</small></div>' +
        '<button class="auto-check-btn" onclick="go(\'audit\')">抽查明细<svg class="icon"><use href="#i-chev-right"/></svg></button></div>' +
      '<div class="auto-stats">' +
        '<div class="stat-tile"><b>' + noOrder.length + '</b><span>无单号</span></div>' +
        '<div class="stat-tile"><b>' + autoPending.length + '</b><span>待分类</span></div>' +
        '<div class="stat-tile"><b>' + refunded.length + '</b><span>已退款</span></div>' +
      '</div>' +
      '<div class="auto-split"><span>消费 <b>' + fmt(autoConsume) + '</b></span><span>转账 / 红包 <b>' + fmt(autoTransfer) + '</b></span></div>' +
    '</section>' +

    '<section class="card">' +
      '<div class="sec-head"><div class="sec-title">权限与保活</div><span class="muted-count" style="font-size:11px;color:var(--muted)">小米 14 · HyperOS</span></div>' +
      '<div class="check-list">' +
        checkRow(state.channels.a11y, '无障碍服务', '读取微信 / 支付宝支付、转账、红包页面（主通道）', state.channels.a11y ? '已开启' : '已暂停') +
        checkRow(state.channels.notif, '通知使用权', '在别的 App 唤起支付、免密扣款时补抓', state.channels.notif ? '已开启' : '已关闭') +
        checkRow(true, '自启动', '允许简账在后台被系统拉起', '已允许') +
        checkRow(true, '省电策略', '设为“无限制”，避免后台被清理', '无限制') +
      '</div>' +
      '<div style="margin-top:8px"><button class="text-btn" style="padding-left:0" onclick="openGuide()">查看小米 / HyperOS 设置指引 <svg class="icon"><use href="#i-chev-right"/></svg></button></div>' +
      '<div class="note-line"><svg class="icon"><use href="#i-shield"/></svg><span>自动跳过密码页、聊天页与非支付页面；原始页面文本默认不落盘。部分系统版本下无障碍可能一段时间后失效，可回来查看状态并重新开启。</span></div>' +
    '</section>' +

    '<section class="card">' +
      '<div class="sec-head"><div class="sec-title">采集通道</div></div>' +
      switchRow('a11y', '无障碍采集', '主通道：只读微信、支付宝的支付 / 转账 / 红包页面') +
      switchRow('notif', '通知兜底', '只保留官方支付类通知；关闭后其他 App 唤起支付、免密扣款更容易漏记') +
      switchRow('persist', '常驻状态通知', '显示“自动记账运行中”通知，提高后台存活率；可关闭') +
      (!state.channels.notif ? '<div class="note-line"><svg class="icon" style="color:var(--amber)"><use href="#i-alert"/></svg><span>已关闭通知兜底：“其他 App 唤起支付 / 免密扣款”可能漏记，可用语音或手动补记。</span></div>' : '') +
    '</section>' +

    '<div class="row-card">' +
      '<button class="row-btn" onclick="openMemory()">' +
        '<span class="row-ico green"><svg class="icon"><use href="#i-spark"/></svg></span>' +
        '<span class="row-main"><span class="row-title">商户与对方记忆</span><span class="row-sub">' + ruleCount + ' 条规则' + (excludeCount ? ' · ' + excludeCount + ' 条“不算支出”' : '') + ' · 选过一次就记住</span></span>' +
        '<span class="chev"><svg class="icon"><use href="#i-chev-right"/></svg></span></button>' +
      '<button class="row-btn" onclick="go(\'debug\')">' +
        '<span class="row-ico"><svg class="icon"><use href="#i-bug"/></svg></span>' +
        '<span class="row-main"><span class="row-title">调试与采集日志</span><span class="row-sub">粘贴文本测试解析 · 最近抓到的原始文本</span></span>' +
        '<span class="chev"><svg class="icon"><use href="#i-chev-right"/></svg></span></button>' +
    '</div>';
}

/* ============================== 渲染：抽查明细 ============================== */
function renderAudit() {
  const recs = sortRecords(monthRecords().filter(isAuto));
  const counts = {
    all: recs.length,
    noorder: recs.filter(r => !r.hasOrderNo).length,
    pending: recs.filter(r => !r.cat).length,
    refund: recs.filter(r => (r.refunded || 0) > 0).length
  };
  let list = recs;
  if (state.auditFilter === 'noorder') list = recs.filter(r => !r.hasOrderNo);
  else if (state.auditFilter === 'pending') list = recs.filter(r => !r.cat);
  else if (state.auditFilter === 'refund') list = recs.filter(r => (r.refunded || 0) > 0);

  const tabs = [
    ['all', '全部'], ['noorder', '无单号'], ['pending', '待分类'], ['refund', '已退款']
  ].map(([k, name]) =>
    '<button class="f-tab' + (state.auditFilter === k ? ' active' : '') + '" onclick="setAuditFilter(\'' + k + '\')">' + name + ' <em>' + counts[k] + '</em></button>'
  ).join('');

  const listHtml = list.length ? list.map(r => recordRowHtml(r, { audit: true })).join('') :
    '<div class="empty-state"><div class="empty-ico"><svg class="icon" style="width:24px;height:24px"><use href="#i-check"/></svg></div><br>没有符合条件的自动记录</div>';

  document.getElementById('screen-audit').innerHTML =
    '<div class="page-head">' +
      '<button class="back-btn" onclick="go(\'auto\')" aria-label="返回自动记账"><svg class="icon"><use href="#i-chev-left"/></svg></button>' +
      '<div class="page-title-wrap"><h1 class="page-title">抽查明细</h1><div class="page-sub">' + monthLabel(monthKey()) + ' · 自动入账 ' + recs.length + ' 笔</div></div>' +
    '</div>' +
    '<div class="filter-tabs" role="tablist">' + tabs + '</div>' +
    '<div class="audit-hint"><svg class="icon"><use href="#i-shield"/></svg><span>优先核对“无单号”和“待分类”的记录；点任意一笔可打开编辑，左滑记录可显示删除图标。</span></div>' +
    '<div class="rec-list">' + listHtml + '</div>';
}
function setAuditFilter(k) {
  state.auditFilter = k;
  renderAudit();
}

/* ============================== 渲染：设置 ============================== */
function renderSettings() {
  document.getElementById('screen-settings').innerHTML =
    '<div class="me-card">' +
      '<div class="me-top"><span class="me-logo">¥</span><div><h2>简账</h2><p>只记支出 · 数据只存在这台手机</p></div></div>' +
      '<div class="me-badges">' +
        '<span class="badge"><svg class="icon"><use href="#i-shield"/></svg>账本本地存储</span>' +
        '<span class="badge"><svg class="icon"><use href="#i-check"/></svg>本地存储</span>' +
        '<span class="badge"><svg class="icon"><use href="#i-mic"/></svg>离线语音</span>' +
      '</div>' +
    '</div>' +

    '<div class="group-label">外观</div>' +
    '<div class="card" style="margin-top:0">' +
      '<div class="theme-head">' +
        '<span class="row-ico green"><svg class="icon"><use href="#i-spark"/></svg></span>' +
        '<span class="switch-main"><strong>主题外观</strong><span>' + ({ light: '当前：浅色', dark: '当前：深色', system: '当前：跟随系统设置' })[state.themeSetting || 'light'] + '</span></span>' +
      '</div>' +
      '<div class="seg theme-seg" role="group" aria-label="主题外观">' +
        [['light', '浅色'], ['dark', '深色'], ['system', '跟随系统']].map(([val, label]) =>
          '<button type="button" class="seg-btn theme-seg-btn' + ((state.themeSetting || 'light') === val ? ' active' : '') + '" data-theme-opt="' + val + '" onclick="setThemeSetting(\'' + val + '\')">' + label + '</button>'
        ).join('') +
      '</div>' +
      '<div class="preset-head"><span>预设主题</span><span>点一下随时切换</span></div>' +
      '<div class="preset-grid" role="group" aria-label="预设主题">' +
        THEME_PRESETS.map(p => {
          const active = (state.themePreset || 'indigo') === p.id;
          return '<button type="button" class="preset-card' + (active ? ' active' : '') + '" onclick="setThemePreset(\'' + p.id + '\')" aria-pressed="' + (active ? 'true' : 'false') + '">' +
            '<span class="preset-preview" style="background:linear-gradient(135deg,' + p.preview[0] + ',' + p.preview[1] + ')">' +
              '<span class="preset-dot" style="background:' + p.chart + '"></span>' +
              (active ? '<span class="preset-check"><svg class="icon"><use href="#i-check"/></svg></span>' : '') +
            '</span>' +
            '<span class="preset-name">' + p.name + '</span></button>';
        }).join('') +
      '</div>' +
    '</div>' +

    '<div class="group-label">记账</div>' +
    '<div class="row-card" style="margin-top:0">' +
      '<div class="switch-row">' +
        '<span class="row-ico green"><svg class="icon"><use href="#i-tag"/></svg></span>' +
        '<span class="switch-main"><strong>记一笔常用分类</strong><span>' + (state.commonCatCount >= CAT_KEYS.length ? '默认显示全部 ' + CAT_KEYS.length + ' 个' : '默认显示前 ' + state.commonCatCount + ' 个，其余收进“更多”') + '</span></span>' +
        '<select class="select-mini" aria-label="记一笔默认显示分类数" onchange="setCommonCatCount(this.value)">' +
          commonCatOptions().map(n => '<option value="' + n + '"' + (n === state.commonCatCount ? ' selected' : '') + '>' + n + ' 个</option>').join('') +
        '</select>' +
      '</div>' +
      '<div class="switch-row">' +
        '<span class="row-ico green"><svg class="icon"><use href="#i-search"/></svg></span>' +
        '<span class="switch-main"><strong>账单搜索</strong><span>' + (state.searchEnabled ? '已开启：首页可搜索全部账单' : '已关闭：首页隐藏搜索入口') + '</span></span>' +
        '<button class="switch' + (state.searchEnabled ? ' on' : '') + '" role="switch" aria-checked="' + (state.searchEnabled ? 'true' : 'false') + '" aria-label="账单搜索" onclick="toggleSearchEnabled()"></button>' +
      '</div>' +
      '<button class="row-btn" onclick="openCategoryManage()">' +
        '<span class="row-ico"><svg class="icon"><use href="#i-tag"/></svg></span>' +
        '<span class="row-main"><span class="row-title">分类管理</span><span class="row-sub">' + CAT_KEYS.length + ' 个分类 · 点击改名、拖拽排序，自建可删除</span></span>' +
        '<span class="chev"><svg class="icon"><use href="#i-chev-right"/></svg></span></button>' +
      '<button class="row-btn" onclick="openMemory()">' +
        '<span class="row-ico green"><svg class="icon"><use href="#i-spark"/></svg></span>' +
        '<span class="row-main"><span class="row-title">记忆管理</span><span class="row-sub">' + rules.length + ' 条规则 · 商户 / 对方与群</span></span>' +
        '<span class="chev"><svg class="icon"><use href="#i-chev-right"/></svg></span></button>' +
      '<button class="row-btn" onclick="go(\'auto\')">' +
        '<span class="row-ico amber"><svg class="icon"><use href="#i-bolt"/></svg></span>' +
        '<span class="row-main"><span class="row-title">自动记账</span><span class="row-sub">微信 + 支付宝 · 无障碍主通道 + 通知兜底</span></span>' +
        '<span class="chev"><svg class="icon"><use href="#i-chev-right"/></svg></span></button>' +
      '<div class="switch-row no-border">' +
        '<span class="row-ico green"><svg class="icon"><use href="#i-mic"/></svg></span>' +
        '<span class="switch-main"><strong>语音直接入账</strong><span>开启后，语音解析成功直接保存并可撤销；关闭时先填表单确认</span></span>' +
        '<button class="switch' + (state.directSave ? ' on' : '') + '" role="switch" aria-checked="' + (state.directSave ? 'true' : 'false') + '" aria-label="语音直接入账" onclick="toggleDirectSave()"></button>' +
      '</div>' +
    '</div>' +

    '<div class="group-label">数据</div>' +
    '<div class="row-card">' +
      '<button class="row-btn" onclick="exportCSV()">' +
        '<span class="row-ico"><svg class="icon"><use href="#i-download"/></svg></span>' +
        '<span class="row-main"><span class="row-title">导出 CSV</span><span class="row-sub">明细表格 · 可用 Excel 打开</span></span>' +
        '<span class="chev"><svg class="icon"><use href="#i-chev-right"/></svg></span></button>' +
      '<button class="row-btn" onclick="backupJSON()">' +
        '<span class="row-ico"><svg class="icon"><use href="#i-file"/></svg></span>' +
        '<span class="row-main"><span class="row-title">备份 JSON</span><span class="row-sub">记录、分类、记忆规则与设置 · 不含调试日志</span></span>' +
        '<span class="chev"><svg class="icon"><use href="#i-chev-right"/></svg></span></button>' +
      '<button class="row-btn" onclick="restoreJSON()">' +
        '<span class="row-ico amber"><svg class="icon"><use href="#i-upload"/></svg></span>' +
        '<span class="row-main"><span class="row-title">恢复 JSON</span><span class="row-sub">整库覆盖 · 导入前确认</span></span>' +
        '<span class="chev"><svg class="icon"><use href="#i-chev-right"/></svg></span></button>' +
    '</div>' +

    '<div class="privacy-card">' +
      '<span class="privacy-ico"><svg class="icon"><use href="#i-shield"/></svg></span>' +
      '<div class="privacy-main"><strong>隐私保护</strong>' +
        '<p>账本数据只存在本机，自动记账自动跳过密码页、聊天页与非支付页面；原始页面文本默认不落盘。</p>' +
        '<button class="row-action-btn" onclick="openPrivacyInfo()">查看权限与自动记账说明 ›</button></div>' +
    '</div>' +

    '<div class="group-label">关于与更新</div>' +
    '<div class="row-card">' +
      '<div class="switch-row" style="padding:10px 14px">' +
        '<span class="row-ico green"><svg class="icon"><use href="#i-download"/></svg></span>' +
        '<span class="switch-main"><strong>自动检查更新</strong><span>启动时在后台检查新版本并提示</span></span>' +
        '<button class="switch' + (state.autoUpdate ? ' on' : '') + '" role="switch" aria-checked="' + (state.autoUpdate ? 'true' : 'false') + '" aria-label="自动检查更新" onclick="toggleAutoUpdate()"></button>' +
      '</div>' +
      '<button class="row-btn" onclick="checkForUpdate()">' +
        '<span class="row-ico"><svg class="icon"><use href="#i-upload"/></svg></span>' +
        '<span class="row-main"><span class="row-title">检查更新</span><span class="row-sub">当前版本 v1.0.0 · 通过 GitHub Releases 分发</span></span>' +
        '<span class="chev"><svg class="icon"><use href="#i-chev-right"/></svg></span></button>' +
    '</div>' +

    '<div class="version-line">简账 · 交互原型 v0.1 · 数据为演示样例</div>';
}
/* ============================== 账单搜索 ============================== */
function toggleSearchEnabled() {
  state.searchEnabled = !state.searchEnabled;
  if (!state.searchEnabled) closeSearchOverlay();
  renderAll();
  showToast(state.searchEnabled ? '已开启账单搜索' : '已关闭账单搜索，首页不再显示搜索入口');
}
function openSearchOverlay() {
  if (!state.searchEnabled) { showToast('请先在设置中开启账单搜索'); return; }
  state.searchQuery = '';
  renderSearchOverlay();
  const overlay = document.getElementById('overlaySearch');
  overlay.classList.add('open');
  setTimeout(() => { const el = document.getElementById('searchInput'); if (el) el.focus(); }, 50);
}
function closeSearchOverlay() {
  const overlay = document.getElementById('overlaySearch');
  if (!overlay) return;
  overlay.classList.remove('open');
  overlay.innerHTML = '';
  state.searchQuery = '';
}
function renderSearchOverlay() {
  const overlay = document.getElementById('overlaySearch');
  overlay.innerHTML =
    '<div class="search-top">' +
      '<button class="back-btn" onclick="closeSearchOverlay()" aria-label="返回月度首页"><svg class="icon"><use href="#i-chev-left"/></svg></button>' +
      '<div class="search-input-wrap">' +
        '<svg class="icon" aria-hidden="true"><use href="#i-search"/></svg>' +
        '<input class="search-input" id="searchInput" placeholder="搜索商户、分类、备注、金额或日期" autocomplete="off" oninput="onSearchInput(this.value)" value="' + esc(state.searchQuery) + '" aria-label="搜索账单">' +
        '<button class="search-clear" id="searchClear" onclick="clearSearch()" aria-label="清空搜索" style="display:' + (state.searchQuery ? 'inline-flex' : 'none') + '"><svg class="icon"><use href="#i-x"/></svg></button>' +
      '</div>' +
    '</div>' +
    '<div class="search-body" id="searchBody">' + searchBodyHtml() + '</div>';
}
function onSearchInput(val) {
  state.searchQuery = val;
  const clear = document.getElementById('searchClear');
  if (clear) clear.style.display = val ? 'inline-flex' : 'none';
  const body = document.getElementById('searchBody');
  if (body) body.innerHTML = searchBodyHtml();
}
function fillSearch(q) {
  state.searchQuery = q;
  const input = document.getElementById('searchInput');
  if (input) { input.value = q; input.focus(); }
  onSearchInput(q);
}
function clearSearch() {
  const input = document.getElementById('searchInput');
  if (input) { input.value = ''; input.focus(); }
  onSearchInput('');
}
function searchRecords(query) {
  const q = String(query || '').trim().toLowerCase();
  if (!q) return [];
  const qNum = q.replace(/[¥￥元,，\s]/g, '');
  const isNum = qNum.length > 0 && /^[0-9.]+$/.test(qNum);
  return sortRecords(state.records.filter(r => {
    const parts = r.date.split('-');
    const dateText = Number(parts[1]) + '月' + Number(parts[2]) + '日';
    const hay = [
      r.merchant, displayName(r), r.cat ? CATS[r.cat].name : '待分类', r.note || '',
      txnLabel(r), sourceLabel(r), r.time, r.date, dateText
    ].join(' ').toLowerCase();
    if (hay.includes(q)) return true;
    if (isNum) {
      const net = netOf(r);
      if (String(r.amount).includes(qNum) || net.toFixed(2).includes(qNum) || String(net).includes(qNum)) return true;
    }
    return false;
  }));
}
function searchBodyHtml() {
  const q = state.searchQuery.trim();
  if (!q) {
    const samples = ['餐饮', '瑞幸', '房东张', '200', '12月24日'];
    return '<div class="search-empty">' +
      '<div class="empty-ico"><svg class="icon" style="width:24px;height:24px"><use href="#i-search"/></svg></div>' +
      '<strong>搜索全部账单</strong><br><span>可以搜商户 / 对方、分类、备注、金额或日期</span>' +
      '<div class="search-samples">' + samples.map(s => '<button type="button" class="search-chip" onclick="fillSearch(\'' + s + '\')">' + s + '</button>').join('') + '</div>' +
      '</div>';
  }
  const list = searchRecords(q);
  if (!list.length) {
    return '<div class="search-empty">' +
      '<div class="empty-ico"><svg class="icon" style="width:24px;height:24px"><use href="#i-search"/></svg></div>' +
      '<strong>没有找到相关账单</strong><br><span>换个关键词试试，例如商户名、分类或金额</span>' +
      '</div>';
  }
  return '<div class="search-count">找到 ' + list.length + ' 笔 · “' + esc(q) + '”</div>' +
    '<div class="rec-list">' + list.map(r => recordRowHtml(r, { showDate: true })).join('') + '</div>';
}

function toggleAutoUpdate() {
  state.autoUpdate = !state.autoUpdate;
  renderSettings();
  showToast(state.autoUpdate ? '已开启自动检查更新' : '已关闭自动检查更新');
}
function checkForUpdate() {
  showToast('正在检查更新…');
  setTimeout(() => showUpdateFoundDialog(), 650);
}
function showUpdateFoundDialog() {
  const o = document.getElementById('overlayConfirm');
  o.innerHTML =
    '<div class="dialog" onclick="event.stopPropagation()">' +
      '<div class="dialog-icon warn" style="background:var(--primary-soft);color:var(--accent-on-white)"><svg class="icon" style="width:22px;height:22px"><use href="#i-spark"/></svg></div>' +
      '<h3>发现新版本 v1.1.0</h3>' +
      '<ul class="update-notes">' +
        '<li>新增分类拖拽排序与预设主题</li>' +
        '<li>语音记一笔支持直接入账与撤销</li>' +
        '<li>优化明细列表与弹层间距</li>' +
      '</ul>' +
      '<p class="update-meta">安装包约 230MB · 来自 GitHub Releases</p>' +
      '<div class="dialog-actions">' +
        '<button class="btn btn-ghost" onclick="closeOverlay(\'overlayConfirm\')">稍后</button>' +
        '<button class="btn btn-primary" onclick="startUpdateDownload()">立即更新</button>' +
      '</div>' +
    '</div>';
  o.classList.add('open');
}
function startUpdateDownload() {
  const o = document.getElementById('overlayConfirm');
  o.innerHTML =
    '<div class="dialog" onclick="event.stopPropagation()">' +
      '<div class="dialog-icon warn" style="background:var(--primary-soft);color:var(--accent-on-white)"><svg class="icon" style="width:22px;height:22px"><use href="#i-download"/></svg></div>' +
      '<h3 id="updateTitle">正在下载 v1.1.0</h3>' +
      '<p id="updateProgressText">0% · 正在下载安装包</p>' +
      '<div class="update-progress" aria-hidden="true"><span id="updateProgressBar"></span></div>' +
      '<div class="dialog-actions" id="updateDialogActions">' +
        '<button class="btn btn-ghost" onclick="cancelUpdateDownload()">取消</button>' +
      '</div>' +
    '</div>';
  let pct = 0;
  state.updateTimer = setInterval(() => {
    if (!document.getElementById('updateProgressBar')) {
      clearInterval(state.updateTimer);
      state.updateTimer = null;
      return;
    }
    pct = Math.min(100, pct + 11 + Math.random() * 9);
    const bar = document.getElementById('updateProgressBar');
    const txt = document.getElementById('updateProgressText');
    if (bar) bar.style.width = pct.toFixed(0) + '%';
    if (pct < 100) {
      if (txt) txt.textContent = Math.round(pct) + '% · 正在下载安装包（约 230MB）';
    } else {
      clearInterval(state.updateTimer);
      state.updateTimer = null;
      const title = document.getElementById('updateTitle');
      const actions = document.getElementById('updateDialogActions');
      if (title) title.textContent = '下载完成';
      if (txt) txt.textContent = '100% · 安装包已下载完成，可以安装了';
      if (actions) {
        actions.innerHTML =
          '<button class="btn btn-ghost" onclick="closeOverlay(\'overlayConfirm\')">稍后安装</button>' +
          '<button class="btn btn-primary" onclick="installUpdate()">安装更新</button>';
      }
    }
  }, 280);
}
function cancelUpdateDownload() {
  if (state.updateTimer) {
    clearInterval(state.updateTimer);
    state.updateTimer = null;
  }
  closeOverlay('overlayConfirm');
  showToast('已取消更新');
}
function installUpdate() {
  closeOverlay('overlayConfirm');
  showToast('已调起系统安装器，请确认安装 v1.1.0（原型演示）');
}
function setCommonCatCount(value) {
  const n = parseInt(value, 10);
  if (!commonCatOptions().includes(n)) return;
  state.commonCatCount = n;
  state.catExpanded = false;
  renderSettings();
  showToast(n >= CAT_KEYS.length ? '已改为显示全部 ' + CAT_KEYS.length + ' 个分类' : '记一笔默认显示前 ' + n + ' 个分类');
}
function exportCSV() { showToast('已导出 CSV 到“下载”：jianzhang_2026-12.csv'); }
function backupJSON() { showToast('已备份 JSON：jianzhang_backup_2026-12-25.json'); }
function restoreJSON() {
  showConfirm({
    title: '恢复 JSON 备份？',
    body: '将使用备份整库覆盖当前账本，且不可撤销。建议先导出当前备份。校验失败时会保留原数据。',
    confirmText: '覆盖恢复',
    danger: true,
    onConfirm: () => showToast('已从备份恢复（原型演示）')
  });
}

/* ============================== 渲染：调试页 ============================== */
function logRowHtml(l) {
  return '<div class="log-row"><span class="log-dot" style="background:' + l.color + '"></span>' +
    '<div class="log-main"><div class="log-title">' + esc(l.title) + '</div>' +
    '<div class="log-time">' + esc(l.time) + '</div>' +
    '<div class="log-tags">' + l.tags.map(t => '<span class="tag ' + t.c + '">' + esc(t.t) + '</span>').join('') + '</div></div></div>';
}
function renderDebug() {
  const logsHtml = state.logs.length ? state.logs.map(logRowHtml).join('') :
    '<div class="empty-state">日志已清空</div>';
  document.getElementById('screen-debug').innerHTML =
    '<div class="page-head">' +
      '<button class="back-btn" onclick="go(\'settings\')" aria-label="返回设置"><svg class="icon"><use href="#i-chev-left"/></svg></button>' +
      '<div class="page-title-wrap"><h1 class="page-title">调试与采集日志</h1><div class="page-sub">仅本机保存 · 最多 200 条</div></div>' +
    '</div>' +

    '<section class="card" style="margin-top:0">' +
      '<div class="sec-head"><div class="sec-title">粘贴文本测试解析</div></div>' +
      '<div class="debug-tabs">' +
        ['微信', '支付宝'].map(a => '<button class="f-tab' + (state.debugApp === a ? ' active' : '') + '" onclick="setDebugApp(\'' + a + '\')">' + a + '</button>').join('') +
      '</div>' +
      '<textarea class="textarea" aria-label="页面文本" oninput="state.debugText=this.value">' + esc(state.debugText) + '</textarea>' +
      '<div class="sheet-actions" style="margin-top:10px">' +
        '<button class="btn btn-primary" onclick="runParseTest()"><svg class="icon"><use href="#i-spark"/></svg>测试解析</button>' +
      '</div>' +
      (state.parseResult || '') +
    '</section>' +

    '<section class="card">' +
      '<div class="switch-row" style="padding:2px 0;border-bottom:none">' +
        '<span class="switch-main"><strong>调试模式（保留原始文本）</strong><span>默认关闭：采集日志只保存解析结果摘要，不落盘页面原文；开启后原文仅存本机最近 200 条，可一键清空，从不上传。</span></span>' +
        '<button class="switch' + (state.debugMode ? ' on' : '') + '" role="switch" aria-checked="' + (state.debugMode ? 'true' : 'false') + '" aria-label="调试模式（保留原始文本）" onclick="toggleDebugMode()"></button>' +
      '</div>' +
    '</section>' +

    '<section class="card">' +
      '<div class="sec-head"><div class="sec-title">最近日志 <span class="muted-count">' + state.logs.length + ' 条</span></div>' +
        '<button class="text-btn" style="padding-right:0" onclick="clearLogs()">清空日志</button></div>' +
      '<div class="log-list" style="margin-top:0">' + logsHtml + '</div>' +
      '<div class="note-line"><svg class="icon"><use href="#i-shield"/></svg><span>原始页面文本默认不落盘；仅调试模式开启时，采集日志保留最近 200 条原文（仅本机、可一键清空、从不上传）。</span></div>' +
    '</section>';
}
function toggleDebugMode() {
  state.debugMode = !state.debugMode;
  renderDebug();
  showToast(state.debugMode ? '已开启调试模式：采集日志会保留原始文本（仅本机）' : '已关闭调试模式：原始文本不再保存');
}
function setDebugApp(app) {
  state.debugApp = app;
  renderDebug();
}
function runParseTest() {
  const text = state.debugText || '';
  const app = state.debugApp;
  const amountM = text.match(/[¥￥]\s*([0-9][0-9,]*(?:\.[0-9]+)?)/) || text.match(/([0-9]+(?:\.[0-9]+)?)\s*元/);
  const amount = amountM ? parseFloat(amountM[1].replace(/,/g, '')) : null;
  const isSuccess = /支付成功|付款成功|交易成功|已支付/.test(text);
  const isTransfer = /转账成功|转账给/.test(text);
  const isRed = /红包金额|个红包共|领取成功/.test(text);
  const isRefund = /退款成功|已全额退款|已退款/.test(text);
  const orderM = text.match(/[0-9a-fA-F]{16,}/);
  const lines = text.split(/\n+/).map(s => s.trim()).filter(Boolean);
  const skipWords = ['支付成功', '付款成功', '交易成功', '已支付', '支付方式', '交易单号', '收款方', '零钱'];
  let merchant = '';
  for (const line of lines) {
    if (/^[¥￥]?\s*[0-9,.]+$/.test(line)) continue;
    if (/^交易单号|^转账单号|^付款方式|^支付方式/.test(line)) continue;
    if (skipWords.some(w => line === w || line.startsWith(w + ' ') || line.startsWith(w + '：'))) continue;
    merchant = line;
    break;
  }
  let catKey = null;
  if (merchant) {
    const hit = rules.find(r => r.matchType === 'MERCHANT' && r.action === 'ASSIGN' && merchant.includes(r.key));
    if (hit) catKey = hit.cat;
    else if (/外卖|咖啡|奶茶|面|餐厅|食堂/.test(merchant)) catKey = 'food';
  }
  let scene = '其他页面（不处理）';
  if (isRefund) scene = '退款页';
  else if (isRed) scene = '红包页';
  else if (isTransfer) scene = '转账成功页';
  else if (isSuccess) scene = '支付成功页';
  else if (/账单详情|交易单号/.test(text)) scene = '账单详情页';

  const rows = [
    ['识别应用', app],
    ['页面场景', scene],
    ['金额', amount != null ? fmt(amount) : '—'],
    ['商户 / 对方', merchant || '—'],
    ['分类', catKey ? CATS[catKey].name + '（规则命中）' : '待分类'],
    ['交易单号', orderM ? orderM[0] : '无（记录会标记“无单号”）'],
    ['去重 / 结果', scene === '其他页面（不处理）' ? '不入账，仅写调试日志' : (catKey ? '静默入账' : '入账并进入待分类')]
  ];
  state.parseResult = '<div class="parse-result"><b>解析结果</b><div class="kv">' +
    rows.map(([k, v]) => '<span>' + k + '</span><span>' + esc(v) + '</span>').join('') + '</div></div>';
  renderDebug();
}
function clearLogs() {
  state.logs = [];
  renderDebug();
  showToast('日志已清空');
}

/* ============================== 记一笔 / 编辑弹层 ============================== */
function pad2(n) { return String(n).padStart(2, '0'); }
function nowTimeStr() {
  const d = new Date();
  return pad2(d.getHours()) + ':' + pad2(d.getMinutes());
}
function openAddSheet(editId) {
  closeOpenSwipes();
  state.editingId = editId || null;
  state.voiceResult = '';
  state.voiceBusy = false;
  state.catExpanded = false;
  if (editId) {
    const r = state.records.find(x => x.id === editId);
    if (!r) return;
    state.draft = {
      amount: String(r.amount),
      cat: r.cat || '',
      merchant: (r.merchant === '未填写商户' || r.merchant === '未填写备注') ? '' : r.merchant,
      note: r.note || '',
      source: r.source,
      date: r.date
    };
    // 编辑的记录如果属于被收进“更多”的分类，自动展开，保证当前分类可见
    if (r.cat && CAT_KEYS.indexOf(r.cat) >= state.commonCatCount) state.catExpanded = true;
  } else {
    state.draft = { amount: '', cat: '', merchant: '', note: '', source: 'manual', date: TODAY };
  }
  renderAddSheet();
  document.getElementById('overlayAdd').classList.add('open');
}
function onDraftDateInput(value) {
  if (/^\d{4}-\d{2}-\d{2}$/.test(String(value || ''))) state.draft.date = value;
}
function onDraftDate(value) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(String(value || ''))) { showToast('请选择正确的日期'); return; }
  state.draft.date = value;
}

function renderAddSheet() {
  const editing = state.editingId ? state.records.find(r => r.id === state.editingId) : null;
  const d = state.draft;
  const o = document.getElementById('overlayAdd');

  const hiddenCount = Math.max(0, CAT_KEYS.length - state.commonCatCount);
  const catGrid = CAT_KEYS.map((k, idx) => {
    const c = CATS[k];
    const sel = d.cat === k ? ' selected' : '';
    const extra = idx >= state.commonCatCount ? ' extra' : '';
    return '<button type="button" class="cat-pill' + extra + sel + '" data-cat="' + k + '" onclick="selectDraftCat(\'' + k + '\')">' +
      '<span class="cat-ico" style="background:' + c.color + '20;color:' + c.color + '"><svg class="icon"><use href="#' + c.icon + '"/></svg></span>' + esc(c.name) + '</button>';
  }).join('');
  const moreBtn = hiddenCount > 0 ? ('<button type="button" class="cat-more-btn' + (state.catExpanded ? ' open' : '') + '" onclick="toggleMoreCats()" aria-expanded="' + (state.catExpanded ? 'true' : 'false') + '">' +
    (state.catExpanded ? '收起' : '更多 ' + hiddenCount + ' 个') + ' <svg class="icon"><use href="#i-chev-down"/></svg></button>') : '';
  const addBtn = '<button type="button" class="cat-more-btn cat-add-btn" onclick="openNewCategorySheet(\'add\')"><svg class="icon"><use href="#i-plus"/></svg>新建</button>';

  // 始终只保留一个输入框：编辑自动抓到的记录时是“商户 / 对方”（用于改名与记忆/排除），
  // 手动、语音记一笔以及其他情况是“备注（选填）”（直接作为明细标题）
  const showMerchantField = !!editing && isAuto(editing);
  const fieldLabel = showMerchantField ? '商户 / 对方（选填）' : '备注（选填）';
  const detailFields = '<div class="input-row single"><input class="input-field" id="draftMerchant" placeholder="' + fieldLabel + '" value="' + esc(d.merchant) + '" oninput="onDraftTitleInput(this.value)" aria-label="' + (showMerchantField ? '商户或对方' : '备注') + '"></div>';
  // 常用备注：放在分类下方，点一下填入备注；长按删除。编辑自动抓到的记录（字段是商户/对方）时不显示
  const noteSuggest = !showMerchantField ? buildNoteSuggestHtml() : '';

  let voiceBlock = '';
  if (!editing) {
    voiceBlock =
      '<div class="voice-box">' +
        '<div class="voice-top">' +
          '<div class="voice-copy"><strong>点一下，说一句就记好</strong><span id="voiceCopy">点右侧麦克风，自动拆出金额和分类</span></div>' +
          '<button type="button" class="mic-btn" id="micBtn" onclick="simulateMic()" aria-label="语音输入"><svg class="icon"><use href="#i-mic"/></svg></button>' +
        '</div>' +
        '<div class="voice-result" id="voiceResult" style="' + (state.voiceResult ? '' : 'display:none') + '">' + esc(state.voiceResult) + '</div>' +
      '</div>';
  }

  let editExtras = '';
  if (editing) {
    const auto = isAuto(editing);
    editExtras =
      '<div class="info-strip" style="margin-top:2px">' +
        '<span class="tag ' + (editing.source === 'a11y' ? 'ok' : editing.source === 'notif' ? 'info' : 'refund') + '">' + sourceLabel(editing) + (editing.app ? ' · ' + editing.app : '') + '</span>' +
        '<span class="tag refund">' + txnLabel(editing) + '</span>' +
        (auto ? (editing.hasOrderNo ? '<span class="tag refund">有单号</span>' : '<span class="tag warn">无单号</span>') : '') +
        (editing.refunded > 0 ? '<span class="tag refund">已退 ' + fmt(editing.refunded) + '</span>' : '') +
      '</div>' +
      (editing.type !== 'PAYMENT' && cleanKey(editing) ? '<div class="edit-actions"><button type="button" class="btn btn-danger btn-block" onclick="excludeCounterparty()">对方以后不算</button></div>' : '');
  }

  o.innerHTML =
    '<div class="sheet" onclick="event.stopPropagation()">' +
      '<div class="sheet-handle"></div>' +
      '<div class="sheet-head"><div><h3>' + (editing ? '编辑记录' : '记一笔') + '</h3>' +
        (editing ? '<p>' + (showMerchantField ? '修改后保存，改分类会记住这个商户 / 对方' : '修改后保存') + '</p>' : '') + '</div>' +
        '<button class="icon-btn" onclick="closeOverlay(\'overlayAdd\')" aria-label="关闭"><svg class="icon"><use href="#i-x"/></svg></button></div>' +

      '<div class="amount-box"><span class="cur">¥</span>' +
        '<input class="amount-input" id="draftAmount" inputmode="decimal" autocomplete="off" placeholder="0.00" value="' + esc(d.amount) + '" oninput="onDraftAmount(this)" aria-label="金额"></div>' +

      '<div class="field-label"><span>分类</span><span class="field-actions">' + addBtn + moreBtn + '</span></div>' +
      '<div class="cat-grid' + (state.catExpanded ? ' expanded' : '') + '" id="draftCats">' + catGrid + '</div>' +
      noteSuggest +
      detailFields +

      '<div class="field-label" style="margin-top:12px"><span>日期</span></div>' +
      '<div class="input-row single"><input class="input-field date-field" type="date" id="draftDate" value="' + esc(d.date || TODAY) + '" oninput="onDraftDateInput(this.value)" onchange="onDraftDate(this.value)" aria-label="日期"></div>' +

      voiceBlock + editExtras +

      '<div class="sheet-actions">' +
        '<button type="button" class="btn btn-primary" onclick="saveDraft()"><svg class="icon"><use href="#i-check"/></svg>' + (editing ? '保存修改' : '保存') + '</button>' +
      '</div>' +
    '</div>';
}

function onDraftAmount(el) {
  state.draft.amount = el.value;
}
function onDraftTitleInput(value) {
  state.draft.merchant = value;
  document.querySelectorAll('#noteSuggest .note-chip').forEach(btn => {
    btn.classList.toggle('selected', btn.dataset.note === value);
  });
}

/* ---------- 常用备注：保存备注时自动记录，点击填入，长按删除 ---------- */
function buildNoteSuggestHtml() {
  if (!state.commonNotes || !state.commonNotes.length) return '';
  const chips = state.commonNotes.map((n, i) => {
    const sel = state.draft.merchant === n ? ' selected' : '';
    return '<button type="button" class="note-chip' + sel + '" data-note="' + esc(n) + '" data-idx="' + i + '"' +
      ' onclick="pickCommonNote(' + i + ')"' +
      ' onpointerdown="startNotePress(event, ' + i + ')"' +
      ' onpointerup="endNotePress()" onpointerleave="endNotePress()" onpointercancel="endNotePress()"' +
      ' oncontextmenu="event.preventDefault()" title="点击填入，长按删除">' + esc(n) + '</button>';
  }).join('');
  return '<div class="note-suggest" id="noteSuggest"><span class="note-suggest-label">常用备注</span>' + chips + '</div>';
}
let notePressTimer = null;
let notePressFired = false;
let notePressResetTimer = null;
function startNotePress(ev, index) {
  if (ev.button && ev.button !== 0) return;
  notePressFired = false;
  if (notePressResetTimer) { clearTimeout(notePressResetTimer); notePressResetTimer = null; }
  if (notePressTimer) clearTimeout(notePressTimer);
  notePressTimer = setTimeout(() => {
    notePressTimer = null;
    notePressFired = true;
    deleteCommonNote(index);
  }, 550);
}
function endNotePress() {
  if (notePressTimer) {
    clearTimeout(notePressTimer);
    notePressTimer = null;
  }
  if (notePressFired) {
    notePressResetTimer = setTimeout(() => { notePressFired = false; }, 400);
  }
}
function pickCommonNote(index) {
  if (notePressFired) return;
  const note = state.commonNotes[index];
  if (note == null) return;
  state.draft.merchant = note;
  const input = document.getElementById('draftMerchant');
  if (input) input.value = note;
  document.querySelectorAll('#noteSuggest .note-chip').forEach(btn => {
    btn.classList.toggle('selected', btn.dataset.note === note);
  });
}
function deleteCommonNote(index) {
  const chips = document.querySelectorAll('#noteSuggest .note-chip');
  const chip = chips[index] || null;
  const removed = state.commonNotes.splice(index, 1)[0];
  if (removed == null) return;
  const box = document.getElementById('noteSuggest');
  if (chip) {
    spawnNoteShatter(chip);
    chip.classList.add('shattering');
    chip.style.pointerEvents = 'none';
  }
  if (box) {
    box.style.pointerEvents = 'none';
    // 等碎片飞散一小会儿再更新剩余标签，避免布局瞬间跳动打断动画
    setTimeout(() => {
      const current = document.getElementById('noteSuggest');
      if (current) current.outerHTML = buildNoteSuggestHtml();
    }, 190);
  }
  if (notePressResetTimer) clearTimeout(notePressResetTimer);
  notePressResetTimer = setTimeout(() => { notePressFired = false; }, 350);
  showToast('已删除常用备注「' + removed + '」');
}
// 备注标签“破碎”粒子效果：在原标签位置喷出一圈小碎片，带初速度、旋转和下落
function spawnNoteShatter(chip) {
  const layer = document.getElementById('fxLayer');
  const phone = document.getElementById('phone');
  if (!layer || !phone) return;
  const cr = chip.getBoundingClientRect();
  const pr = phone.getBoundingClientRect();
  const cx = cr.left - pr.left + cr.width / 2;
  const cy = cr.top - pr.top + cr.height / 2;
  const css = getComputedStyle(document.documentElement);
  const primary = css.getPropertyValue('--primary').trim() || '#6774FF';
  const primaryDeep = css.getPropertyValue('--primary-deep').trim() || '#5563F2';
  const amber = css.getPropertyValue('--amber').trim() || '#F59E0B';
  const colors = [primary, primary, primaryDeep, amber, '#A78BFA'];
  const count = 20;
  for (let i = 0; i < count; i++) {
    const p = document.createElement('span');
    p.className = 'note-particle';
    const angle = (-90 + (Math.random() * 130 - 65)) * Math.PI / 180;
    const speed = 30 + Math.random() * 62;
    const dx = Math.cos(angle) * speed * 1.35;
    const up = Math.sin(angle) * speed * 0.85; // 负数：先向上飞
    const fall = 34 + Math.random() * 46;
    const mx = dx * 0.68;
    const my = up;
    const fy = up + fall;
    const size = 3.5 + Math.random() * 4.5;
    p.style.left = cx + 'px';
    p.style.top = cy + 'px';
    p.style.width = size.toFixed(1) + 'px';
    p.style.height = size.toFixed(1) + 'px';
    p.style.borderRadius = '50%';
    p.style.background = colors[Math.floor(Math.random() * colors.length)];
    p.style.setProperty('--mx', mx.toFixed(1) + 'px');
    p.style.setProperty('--my', my.toFixed(1) + 'px');
    p.style.setProperty('--dx', dx.toFixed(1) + 'px');
    p.style.setProperty('--dy', fy.toFixed(1) + 'px');
    const rot = Math.random() * 520 - 260;
    p.style.setProperty('--rot', rot.toFixed(0) + 'deg');
    p.style.setProperty('--mrot', (rot * 0.55).toFixed(0) + 'deg');
    const dur = 0.55 + Math.random() * 0.3;
    p.style.animationDuration = dur.toFixed(2) + 's';
    p.style.animationDelay = (Math.random() * 0.04).toFixed(2) + 's';
    p.addEventListener('animationend', () => p.remove());
    layer.appendChild(p);
  }
}
function rememberCommonNote(text) {
  const t = String(text || '').trim();
  if (!t || t === '未填写备注' || t === '未填写商户') return;
  const arr = state.commonNotes || [];
  const idx = arr.indexOf(t);
  if (idx >= 0) arr.splice(idx, 1);
  arr.unshift(t);
  if (arr.length > 10) arr.length = 10;
  state.commonNotes = arr;
}
function selectDraftCat(key) {
  state.draft.cat = key;
  document.querySelectorAll('#draftCats .cat-pill').forEach(btn => {
    btn.classList.toggle('selected', btn.dataset.cat === key);
  });
}
function refreshMoreCatsButton() {
  const grid = document.getElementById('draftCats');
  if (!grid) return;
  const pills = Array.from(grid.querySelectorAll('.cat-pill'));
  pills.forEach((p, idx) => p.classList.toggle('extra', idx >= state.commonCatCount));
  const hiddenCount = Math.max(0, pills.length - state.commonCatCount);
  const actions = document.querySelector('#overlayAdd .field-actions');
  let btn = actions ? actions.querySelector('.cat-more-btn:not(.cat-add-btn)') : null;
  if (hiddenCount > 0) {
    if (!btn && actions) {
      btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'cat-more-btn';
      btn.setAttribute('onclick', 'toggleMoreCats()');
      actions.appendChild(btn);
    }
    if (btn) {
      btn.style.display = '';
      btn.classList.toggle('open', state.catExpanded);
      btn.setAttribute('aria-expanded', state.catExpanded ? 'true' : 'false');
      btn.innerHTML = (state.catExpanded ? '收起' : '更多 ' + hiddenCount + ' 个') +
        ' <svg class="icon"><use href="#i-chev-down"/></svg>';
    }
  } else if (btn) {
    btn.style.display = 'none';
  }
}
function toggleMoreCats() {
  // 只切换隐藏分类的显隐，不重建整个弹层，避免弹层重新播放弹出动画/丢失输入焦点
  state.catExpanded = !state.catExpanded;
  const grid = document.getElementById('draftCats');
  if (grid) grid.classList.toggle('expanded', state.catExpanded);
  refreshMoreCatsButton();
}

/* ============================== 新建分类（记一笔 / 分类管理 共用） ============================== */
function openNewCategorySheet(context) {
  state.newCat = { context: context || 'add', name: '', color: CAT_COLOR_CHOICES[0] };
  renderNewCategorySheet();
  document.getElementById('overlayInfo').classList.add('open');
  setTimeout(() => {
    const input = document.getElementById('newCatName');
    if (input) input.focus();
  }, 40);
}
function renderNewCategorySheet() {
  const d = state.newCat;
  const colors = CAT_COLOR_CHOICES.map((c, i) =>
    '<button type="button" class="color-choice' + (d.color === c ? ' selected' : '') + '" data-color="' + c + '" style="background:' + c + '" onclick="selectNewCatColor(\'' + c + '\')" aria-label="选择颜色 ' + (i + 1) + '"></button>'
  ).join('');
  openInfoSheet(sheetHead('新建分类', d.context === 'add' ? '创建后放在最前面，并自动选中' : '创建后放在分类列表最前面') +
    '<input class="input-field" id="newCatName" maxlength="8" placeholder="分类名称（最多 8 个字）" value="' + esc(d.name) + '" oninput="state.newCat.name=this.value" aria-label="分类名称" style="margin-top:2px">' +
    '<div class="field-label" style="margin-top:12px"><span>颜色</span><small>用于列表图标与占比图</small></div>' +
    '<div class="color-row" id="newCatColors">' + colors + '</div>' +
    '<div class="sheet-actions">' +
      '<button type="button" class="btn btn-ghost" onclick="closeOverlay(\'overlayInfo\')">取消</button>' +
      '<button type="button" class="btn btn-primary" onclick="createNewCategory()">创建并选中</button>' +
    '</div>');
}
function selectNewCatColor(color) {
  state.newCat.color = color;
  document.querySelectorAll('#newCatColors .color-choice').forEach(btn => {
    btn.classList.toggle('selected', btn.dataset.color === color);
  });
}
function createNewCategory() {
  const d = state.newCat;
  if (!d) return;
  const name = (d.name || '').trim();
  if (!name) { showToast('请输入分类名称'); return; }
  if (name.length > 8) { showToast('分类名称最多 8 个字'); return; }
  if (name === '待分类') { showToast('“待分类”是系统项，不能用作分类名'); return; }
  if (Object.keys(CATS).some(k => CATS[k].name === name)) { showToast('已有同名分类「' + name + '」'); return; }
  const id = 'custom_' + (nextCustomCatId++);
  CATS[id] = { name, color: d.color || CAT_COLOR_CHOICES[0], icon: 'i-tag' };
  CAT_KEYS.unshift(id); // 新分类放在最前面
  state.catExpanded = false;
  const context = d.context;
  state.newCat = null;
  closeOverlay('overlayInfo');
  if (context === 'add') {
    // 不重建记一笔弹层：把新分类插到分类网格最前面并选中，保留已填的金额与备注
    const grid = document.getElementById('draftCats');
    if (grid) {
      grid.classList.remove('expanded');
      const c = CATS[id];
      const html = '<button type="button" class="cat-pill selected" data-cat="' + id + '" onclick="selectDraftCat(\'' + id + '\')">' +
        '<span class="cat-ico" style="background:' + c.color + '20;color:' + c.color + '"><svg class="icon"><use href="#' + c.icon + '"/></svg></span>' + esc(c.name) + '</button>';
      grid.insertAdjacentHTML('afterbegin', html);
      selectDraftCat(id);
      refreshMoreCatsButton();
    }
    renderAll();
    showToast('已新建分类「' + name + '」，放在最前面并选中');
  } else {
    renderAll();
    openCategoryManage();
    showToast('已新建分类「' + name + '」，放在最前面');
  }
}
function syncDraftInputs() {
  const amt = document.getElementById('draftAmount');
  const mer = document.getElementById('draftMerchant');
  const note = document.getElementById('draftNote');
  const dateEl = document.getElementById('draftDate');
  if (amt) amt.value = state.draft.amount;
  if (mer) mer.value = state.draft.merchant;
  if (note) note.value = state.draft.note;
  if (dateEl) dateEl.value = state.draft.date || TODAY;
  document.querySelectorAll('#draftCats .cat-pill').forEach(btn => {
    btn.classList.toggle('selected', btn.dataset.cat === state.draft.cat);
  });
  const vr = document.getElementById('voiceResult');
  if (vr) {
    vr.textContent = state.voiceResult || '';
    vr.style.display = state.voiceResult ? 'block' : 'none';
  }
  document.querySelectorAll('#noteSuggest .note-chip').forEach(btn => {
    btn.classList.toggle('selected', btn.dataset.note === state.draft.merchant);
  });
}

function saveDraft() {
  const amount = parseFloat(String(state.draft.amount).replace(/,/g, ''));
  if (!isFinite(amount) || amount <= 0) { showToast('请输入正确的金额'); return; }
  const cat = state.draft.cat;
  if (!cat) { showToast('请选择一个分类'); return; }
  const dt = state.draft.date || TODAY;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(dt)) { showToast('请选择正确的日期'); return; }
  const editing = state.editingId ? state.records.find(r => r.id === state.editingId) : null;
  if (editing) {
    const oldCat = editing.cat;
    editing.amount = round2(amount);
    editing.cat = cat;
    editing.date = dt; // 日期只选到天；原有记录的时分保持不变
    const typedTitle = (state.draft.merchant || '').trim();
    editing.merchant = typedTitle || editing.merchant;
    if (!isAuto(editing)) rememberCommonNote(typedTitle);
    let msg = '已保存修改';
    if (oldCat !== cat && editing.merchant && isAuto(editing)) {
      const type = editing.type === 'PAYMENT' ? 'MERCHANT' : 'COUNTERPARTY';
      const key = cleanKey(editing);
      if (key) {
        upsertRule(type, key, 'ASSIGN', cat);
        msg = '已保存，并记住 ' + key + ' → ' + CATS[cat].name;
      }
    }
    closeOverlay('overlayAdd');
    state.editingId = null;
    renderAll();
    showToast(msg);
  } else {
    const typedNote = (state.draft.merchant || '').trim();
    rememberCommonNote(typedNote);
    const manualTitle = typedNote || '未填写备注';
    const tm = nowTimeStr(); // 新记录：日期取所选日期，时间部分取保存时当前时刻
    const r = mk(dt, tm, manualTitle, cat, round2(amount), 'PAYMENT',
      state.draft.source === 'voice' ? 'voice' : 'manual', true, '', { note: '' });
    state.records.push(r);
    closeOverlay('overlayAdd');
    renderAll();
    showToast('已记一笔：' + r.merchant + ' ' + fmt(r.amount));
  }
}

/* ============================== 记录行：左滑删除 ============================== */
const SWIPE_DEL_W = 76;
let recSwipe = null;
let suppressRecClickUntil = 0;

function closeOpenSwipes(except) {
  document.querySelectorAll('.swipe-wrap.open').forEach(w => {
    if (w === except) return;
    w.classList.remove('open');
    w.classList.remove('swiping');
    const row = w.querySelector('.rec-row');
    if (row) row.style.transform = '';
  });
}
function recSwipeStart(ev, row) {
  if (ev.pointerType === 'mouse' && ev.button !== 0) return;
  const wrap = row.closest('.swipe-wrap');
  if (!wrap || Date.now() < suppressRecClickUntil) return;
  const wasOpen = wrap.classList.contains('open');
  closeOpenSwipes(wrap);
  recSwipe = {
    row, wrap, startX: ev.clientX, startY: ev.clientY,
    startOffset: wasOpen ? -SWIPE_DEL_W : 0,
    horizontal: null, moved: false, lastOffset: wasOpen ? -SWIPE_DEL_W : 0
  };
  wrap.classList.add('swiping');
  row.classList.add('swiping');
  window.addEventListener('pointermove', recSwipeMove, { passive: false });
  window.addEventListener('pointerup', recSwipeEnd);
  window.addEventListener('pointercancel', recSwipeEnd);
}
function recSwipeMove(ev) {
  if (!recSwipe) return;
  const dx = ev.clientX - recSwipe.startX;
  const dy = ev.clientY - recSwipe.startY;
  if (recSwipe.horizontal === null) {
    if (Math.abs(dx) < 7 && Math.abs(dy) < 7) return;
    recSwipe.horizontal = Math.abs(dx) > Math.abs(dy) * 1.15;
    if (!recSwipe.horizontal) return;
  }
  if (!recSwipe.horizontal) return;
  ev.preventDefault();
  recSwipe.moved = true;
  const offset = Math.max(-SWIPE_DEL_W, Math.min(0, recSwipe.startOffset + dx));
  recSwipe.lastOffset = offset;
  recSwipe.row.style.transform = 'translateX(' + offset + 'px)';
}
function recSwipeEnd() {
  if (!recSwipe) return;
  const s = recSwipe;
  recSwipe = null;
  window.removeEventListener('pointermove', recSwipeMove);
  window.removeEventListener('pointerup', recSwipeEnd);
  window.removeEventListener('pointercancel', recSwipeEnd);
  s.row.classList.remove('swiping');
  s.wrap.classList.remove('swiping');
  s.row.style.transform = '';
  if (s.moved) {
    suppressRecClickUntil = Date.now() + 280;
    if (s.lastOffset <= -SWIPE_DEL_W / 2) s.wrap.classList.add('open');
    else s.wrap.classList.remove('open');
  }
}
function onRecRowClick(ev, id) {
  if (Date.now() < suppressRecClickUntil) { ev.preventDefault(); ev.stopPropagation(); return; }
  const wrap = ev.currentTarget.closest('.swipe-wrap');
  if (wrap && wrap.classList.contains('open')) { closeOpenSwipes(); return; }
  closeOpenSwipes();
  openAddSheet(id);
}
function confirmDeleteRecordById(id) {
  const r = state.records.find(x => x.id === id);
  if (!r) return;
  closeOpenSwipes();
  showConfirm({
    title: '删除这笔记录？',
    body: displayName(r) + ' · ' + fmt(netOf(r)) + '，删除后不可恢复。',
    confirmText: '删除',
    danger: true,
    onConfirm: () => {
      state.records = state.records.filter(x => x.id !== id);
      if (state.editingId === id) {
        closeOverlay('overlayAdd');
        state.editingId = null;
      }
      renderAll();
      showToast('已删除记录');
    }
  });
}
function excludeCounterparty() {
  const editing = state.records.find(r => r.id === state.editingId);
  if (!editing) return;
  const key = cleanKey(editing);
  upsertRule('COUNTERPARTY', key, 'EXCLUDE', null);
  state.records = state.records.filter(r => r.id !== editing.id);
  closeOverlay('overlayAdd');
  state.editingId = null;
  renderAll();
  showToast('已设置：' + key + ' 以后不算支出');
}

/* ---------- 语音示例 ---------- */
function simulateMic() {
  if (state.voiceBusy) return;
  state.voiceBusy = true;
  const btn = document.getElementById('micBtn');
  const copy = document.getElementById('voiceCopy');
  if (btn) btn.classList.add('recording');
  if (copy) copy.innerHTML = '正在听… <span class="voice-wave" aria-hidden="true"><i></i><i></i><i></i><i></i><i></i></span>';
  setTimeout(() => {
    state.voiceBusy = false;
    if (!document.getElementById('overlayAdd').classList.contains('open')) return;
    const b = document.getElementById('micBtn');
    const c = document.getElementById('voiceCopy');
    if (b) b.classList.remove('recording');
    if (c) c.textContent = '点右侧麦克风，自动拆出金额和分类';
    simulateVoice('午饭 25');
  }, 1100);
}

const VOICE_SAMPLES = [
  { text: '午饭 25', amount: 25, cat: 'food', label: '午饭' },
  { text: '打车三十二块五', amount: 32.5, cat: 'transport', label: '打车' },
  { text: '超市 86.3', amount: 86.3, cat: 'daily', label: '超市' }
];

function simulateVoice(text) {
  const sample = VOICE_SAMPLES.find(s => s.text === text) || VOICE_SAMPLES[0];
  if (state.directSave) {
    const r = mk(TODAY, nowTimeStr(), sample.label, sample.cat, sample.amount, 'PAYMENT', 'voice', true, '', { note: '' });
    rememberCommonNote(sample.label);
    state.records.push(r);
    closeOverlay('overlayAdd');
    renderAll();
    showToast('已记一笔：' + sample.label + ' ' + fmt(sample.amount) + ' · ' + CATS[sample.cat].name, {
      undo: () => {
        state.records = state.records.filter(x => x.id !== r.id);
        renderAll();
        showToast('已撤销，这条语音记录已删除');
      }
    });
    return;
  }
  state.draft.amount = sample.amount.toFixed(2);
  state.draft.cat = sample.cat;
  state.draft.merchant = sample.label;
  state.draft.note = '';
  state.draft.source = 'voice';
  state.voiceResult = '已识别：“' + sample.text + '” → 金额 ' + fmt(sample.amount) + ' · ' + CATS[sample.cat].name + '（已填入上方，可修改后保存）';
  syncDraftInputs();
}

/* ============================== 待分类选择 ============================== */
function openPendingPicker() {
  const pending = sortRecords(monthRecords().filter(r => !r.cat));
  if (!pending.length) { showToast('没有待分类的记录'); return; }
  state.pickId = pending[0].id;
  renderPicker();
  document.getElementById('overlayPicker').classList.add('open');
}
function renderPicker() {
  const r = state.records.find(x => x.id === state.pickId);
  if (!r) return;
  const c = CATS.pending;
  const grid = CAT_KEYS.map(k => {
    const cc = CATS[k];
    return '<button type="button" class="cat-pill" onclick="assignCategory(\'' + k + '\')">' +
      '<span class="cat-ico" style="background:' + cc.color + '20;color:' + cc.color + '"><svg class="icon"><use href="#' + cc.icon + '"/></svg></span>' + cc.name + '</button>';
  }).join('');
  const key = cleanKey(r);
  const canRemember = isAuto(r) && !!key;
  document.getElementById('overlayPicker').innerHTML =
    '<div class="sheet" onclick="event.stopPropagation()">' +
      '<div class="sheet-handle"></div>' +
      '<div class="sheet-head"><div><h3>给这笔选分类</h3><p>' + (canRemember ? '选完会记住「' + esc(key) + '」，下次自动归类' : '选完只归到这笔记录，不写记忆规则') + '</p></div>' +
        '<button class="icon-btn" onclick="closeOverlay(\'overlayPicker\')" aria-label="关闭"><svg class="icon"><use href="#i-x"/></svg></button></div>' +
      '<div class="pick-summary">' +
        '<span class="rec-ico" style="background:' + c.color + '20;color:' + c.color + '"><svg class="icon"><use href="#' + c.icon + '"/></svg></span>' +
        '<span class="pick-summary-main"><strong>' + esc(displayName(r)) + '</strong><span>' + txnLabel(r) + ' · ' + dateLabel(r.date) + ' ' + esc(r.time) + (r.note ? ' · ' + esc(r.note) : '') + '</span></span>' +
        '<span class="pick-summary-amt">' + fmt(netOf(r)) + '</span>' +
      '</div>' +
      '<div class="cat-grid">' + grid + '</div>' +
      (canRemember
        ? '<p class="picker-note">选择后会记住 <b>' + esc(key) + '</b> 的分类，之后同一' + (r.type === 'PAYMENT' ? '商户' : '对方 / 群') + '不再询问；也可以随时到「设置 → 记忆管理」修改。</p>'
        : '<p class="picker-note">语音记录没有商户 / 对方名，改分类只影响这一笔，不会写入商户记忆规则。</p>') +
      '<div class="sheet-actions"><button type="button" class="btn btn-ghost btn-block" onclick="closeOverlay(\'overlayPicker\')">稍后再选</button></div>' +
    '</div>';
}
function assignCategory(catKey) {
  const r = state.records.find(x => x.id === state.pickId);
  if (!r) return;
  r.cat = catKey;
  const key = cleanKey(r);
  const type = r.type === 'PAYMENT' ? 'MERCHANT' : 'COUNTERPARTY';
  const remembered = isAuto(r) && !!key;
  if (remembered) upsertRule(type, key, 'ASSIGN', catKey);
  closeOverlay('overlayPicker');
  renderAll();
  showToast(remembered ? '已归到「' + CATS[catKey].name + '」，并记住：' + key : '已归到「' + CATS[catKey].name + '」');
}

/* ============================== 信息弹层（记忆 / 分类 / 指引 / 隐私） ============================== */
function openInfoSheet(inner) {
  const o = document.getElementById('overlayInfo');
  o.innerHTML = '<div class="sheet" onclick="event.stopPropagation()">' + inner + '</div>';
  o.classList.add('open');
}
function sheetHead(title, sub) {
  return '<div class="sheet-handle"></div><div class="sheet-head"><div><h3>' + title + '</h3>' +
    (sub ? '<p>' + sub + '</p>' : '') + '</div>' +
    '<button class="icon-btn" onclick="closeOverlay(\'overlayInfo\')" aria-label="关闭"><svg class="icon"><use href="#i-x"/></svg></button></div>';
}

function openMemory() {
  const group = (title, type) => {
    const items = rules.filter(r => r.matchType === type);
    if (!items.length) return '';
    return '<div class="rule-group-title">' + title + '</div>' + items.map(r => {
      const catHtml = r.action === 'EXCLUDE' ? '<span class="rule-cat exclude">不算支出</span>' : '<span class="rule-cat">' + CATS[r.cat].name + '</span>';
      return '<div class="rule-row"><span class="rule-name">' + esc(r.key) + '</span><span class="rule-arrow">→</span>' + catHtml +
        '<button class="rule-del" onclick="deleteRule(' + r.id + ')" aria-label="删除规则"><svg class="icon"><use href="#i-trash"/></svg></button></div>';
    }).join('');
  };
  openInfoSheet(sheetHead('商户与对方记忆', '选过一次就记住 · 共 ' + rules.length + ' 条') +
    group('商户规则', 'MERCHANT') + group('对方与群', 'COUNTERPARTY') +
    '<p class="info-foot">在待分类选择或编辑记录改分类时会自动写入规则；“不算支出”用于家人、自己小号等转账对象。商户关键词内置规则同样生效，但优先级低于这里的记忆。</p>' +
    '<div class="sheet-actions"><button type="button" class="btn btn-ghost btn-block" onclick="closeOverlay(\'overlayInfo\')">关闭</button></div>');
}
function deleteRule(id) {
  rules = rules.filter(r => r.id !== id);
  renderAll();
  openMemory();
  showToast('已删除这条记忆规则');
}

function openCategoryManage() {
  const rows = CAT_KEYS.map((k, idx) => {
    const c = CATS[k];
    const count = monthRecords().filter(r => r.cat === k).length;
    const shownByDefault = idx < state.commonCatCount;
    const isCustom = k.indexOf('custom_') === 0;
    return '<div class="rule-row cat-manage-row" data-cat-key="' + k + '" onclick="onCategoryRowClick(event, \'' + k + '\')" title="点击分类名改名">' +
      '<span class="drag-handle" onpointerdown="startCatDrag(event, \'' + k + '\')" title="按住拖动排序" aria-label="拖动调整 ' + esc(c.name) + ' 的顺序"><svg class="icon"><use href="#i-grip"/></svg></span>' +
      '<span class="cat-ico" style="background:' + c.color + '20;color:' + c.color + '"><svg class="icon"><use href="#' + c.icon + '"/></svg></span>' +
      '<span class="rule-name">' + esc(c.name) + '<span style="font-weight:500;color:var(--muted)"> · ' + count + ' 笔</span></span>' +
      (shownByDefault ? '<span class="tag ok">默认显示</span>' : '<span class="tag refund">收进更多</span>') +
      (isCustom
        ? '<span class="tag info">自建</span><button type="button" class="rule-del" onclick="deleteCustomCategory(\'' + k + '\')" aria-label="删除自建分类 ' + esc(c.name) + '"><svg class="icon"><use href="#i-trash"/></svg></button>'
        : '<span class="tag refund">内置</span>') +
      '</div>';
  }).join('');
  openInfoSheet(sheetHead('分类管理', '点击分类改名 · 按住左侧手柄拖动排序 · 前 ' + state.commonCatCount + ' 个默认显示') +
    '<div id="catManageList">' + rows + '</div>' +
    '<p class="info-foot">点击任意分类可重命名（内置与自建均可，最多 8 个字）。分类顺序决定「记一笔」默认显示哪些常用分类，可在 设置 → 记一笔常用分类 调整数量，其余收进“更多”。内置分类不可删除；“其他”不可删除。自建分类可删除，删除时其下记录归入“其他”，指向它的记忆规则一并删除。</p>' +
    '<div class="sheet-actions"><button type="button" class="btn btn-primary btn-block" onclick="openNewCategorySheet(\'settings\')">＋ 新增自建分类</button></div>');
}
function onCategoryRowClick(ev, key) {
  if (Date.now() < suppressCatClickUntil) return;
  if (ev.target.closest && ev.target.closest('.drag-handle, .rule-del')) return;
  openRenameCategorySheet(key);
}
function openRenameCategorySheet(key) {
  const c = CATS[key];
  if (!c) return;
  state.renameCat = { key, name: c.name };
  openInfoSheet(sheetHead('重命名分类', '最多 8 个字 · 历史记录与记忆规则自动跟随') +
    '<input class="input-field" id="renameCatName" maxlength="8" placeholder="分类名称（最多 8 个字）" value="' + esc(c.name) + '" oninput="state.renameCat.name=this.value" aria-label="分类名称" style="margin-top:2px">' +
    '<p class="picker-note">内置分类只允许改名、排序，不可删除；自建分类改名后仍可删除。保存后明细、占比、记忆规则与统计会立即同步。</p>' +
    '<div class="sheet-actions">' +
      '<button type="button" class="btn btn-ghost" onclick="closeOverlay(\'overlayInfo\')">取消</button>' +
      '<button type="button" class="btn btn-primary" onclick="confirmRenameCategory()">保存名称</button>' +
    '</div>');
  setTimeout(() => {
    const input = document.getElementById('renameCatName');
    if (input) { input.focus(); input.select(); }
  }, 40);
}
function confirmRenameCategory() {
  const d = state.renameCat;
  if (!d) return;
  const name = String(d.name || '').trim();
  if (!name) { showToast('请输入分类名称'); return; }
  if (name.length > 8) { showToast('分类名称最多 8 个字'); return; }
  if (Object.keys(CATS).some(k => k !== d.key && CATS[k].name === name)) {
    showToast('已有同名分类「' + name + '」');
    return;
  }
  const old = CATS[d.key].name;
  if (name !== old) CATS[d.key].name = name;
  state.renameCat = null;
  closeOverlay('overlayInfo');
  renderAll();
  openCategoryManage();
  showToast(name !== old ? '已将「' + old + '」重命名为「' + name + '」' : '分类名称未修改');
}
function deleteCustomCategory(key) {
  if (key.indexOf('custom_') !== 0 || CAT_KEYS.indexOf(key) < 0) return;
  const name = CATS[key].name;
  // 该分类下的记录归入“其他”，并移除指向它的记忆规则
  state.records.forEach(r => { if (r.cat === key) r.cat = 'other'; });
  rules = rules.filter(r => r.cat !== key);
  CAT_KEYS.splice(CAT_KEYS.indexOf(key), 1);
  delete CATS[key];
  if (state.commonCatCount > CAT_KEYS.length) state.commonCatCount = Math.max(3, CAT_KEYS.length);
  state.catExpanded = false;
  renderAll();
  openCategoryManage();
  showToast('已删除自建分类「' + name + '」，相关记录归入“其他”');
}

/* ---------- 分类拖拽排序（鼠标 / 触屏通用） ---------- */
let catDrag = null;
let suppressCatClickUntil = 0;
function startCatDrag(ev, key) {
  ev.preventDefault();
  const row = ev.target.closest ? ev.target.closest('.cat-manage-row') : null;
  if (!row) return;
  catDrag = { key, row, moved: false };
  row.classList.add('dragging');
  document.addEventListener('pointermove', onCatDragMove, { passive: false });
  document.addEventListener('pointerup', endCatDrag);
  document.addEventListener('pointercancel', endCatDrag);
}
function onCatDragMove(ev) {
  if (!catDrag) return;
  ev.preventDefault();
  catDrag.moved = true;
  const list = document.getElementById('catManageList');
  if (!list) return;
  const dragging = catDrag.row;
  const siblings = Array.from(list.querySelectorAll('.cat-manage-row:not(.dragging)'));
  let insertBefore = null;
  for (const r of siblings) {
    const rect = r.getBoundingClientRect();
    if (ev.clientY < rect.top + rect.height / 2) { insertBefore = r; break; }
  }
  if (insertBefore) {
    if (dragging.nextElementSibling !== insertBefore) list.insertBefore(dragging, insertBefore);
  } else if (list.lastElementChild !== dragging) {
    list.appendChild(dragging);
  }
  // 拖到弹层边缘时自动滚动
  const sheet = list.closest('.sheet');
  if (sheet) {
    const sr = sheet.getBoundingClientRect();
    if (ev.clientY < sr.top + 54) sheet.scrollTop -= 10;
    else if (ev.clientY > sr.bottom - 54) sheet.scrollTop += 10;
  }
}
function endCatDrag() {
  if (!catDrag) return;
  const row = catDrag.row;
  row.classList.remove('dragging');
  document.removeEventListener('pointermove', onCatDragMove);
  document.removeEventListener('pointerup', endCatDrag);
  document.removeEventListener('pointercancel', endCatDrag);
  const list = document.getElementById('catManageList');
  const newOrder = list ? Array.from(list.querySelectorAll('.cat-manage-row')).map(r => r.dataset.catKey) : [];
  const dragged = catDrag.moved;
  catDrag = null;
  if (dragged) suppressCatClickUntil = Date.now() + 280;
  if (newOrder.length === CAT_KEYS.length && newOrder.join(',') !== CAT_KEYS.join(',')) {
    CAT_KEYS.length = 0;
    CAT_KEYS.push.apply(CAT_KEYS, newOrder);
    state.catExpanded = false;
    // 不重建弹层（避免重新播放弹出动画）：原地更新“默认显示 / 收进更多”标签和副标题
    const listEl = document.getElementById('catManageList');
    if (listEl) {
      listEl.querySelectorAll('.cat-manage-row').forEach((row, idx) => {
        const statusTag = row.querySelector('.tag');
        if (statusTag) {
          const shown = idx < state.commonCatCount;
          statusTag.className = 'tag ' + (shown ? 'ok' : 'refund');
          statusTag.textContent = shown ? '默认显示' : '收进更多';
        }
      });
      const sheet = listEl.closest('.sheet');
      const sub = sheet ? sheet.querySelector('.sheet-head p') : null;
      if (sub) sub.textContent = '点击分类改名 · 按住左侧手柄拖动排序 · 前 ' + state.commonCatCount + ' 个默认显示';
    }
    renderAll();
    showToast('已调整分类顺序');
  }
}

function openGuide() {
  const steps = [
    ['开启无障碍服务', '设置 → 更多设置 → 无障碍 → 已下载的应用 → 简账 → 开启。授权弹窗会提示“读取屏幕内容”，我们只订阅微信和支付宝。'],
    ['开启通知使用权', '设置 → 通知与状态栏 → 通知使用权 → 简账 → 允许。只保留微信支付 / 支付宝官方号的支付类通知。'],
    ['自启动与省电', '应用信息 → 自启动开启；省电策略设为“无限制”，避免后台被系统清理。'],
    ['最近任务加锁', '在多任务界面下拉或长按简账卡片加锁；可选开启“常驻状态通知”提高后台存活率。'],
    ['保持支付通知开启', '微信、支付宝内的“微信支付 / 支付宝”官方通知不要关闭或折叠（仅影响通知兜底通道）。']
  ].map((s, i) => '<div class="info-block"><span class="info-num">' + (i + 1) + '</span><div><strong>' + s[0] + '</strong><span>' + s[1] + '</span></div></div>').join('');
  openInfoSheet(sheetHead('小米 / HyperOS 设置指引', '权限只需开启一次，付款时无需先打开简账') + steps +
    '<p class="info-foot">部分系统版本下无障碍可能一段时间后失效，可在自动记账页查看状态并重新开启，或结束并重启微信。自动记账页还提供三种采集通道开关，可按需关闭通知兜底。</p>' +
    '<div class="sheet-actions"><button type="button" class="btn btn-primary btn-block" onclick="closeOverlay(\'overlayInfo\')">知道了</button></div>');
}

function openPrivacyInfo() {
  const blocks = [
    ['账本与语音离线处理', '记账、月度统计、语音识别和调试日志都在本机完成，账本数据不会上传；联网仅用于“检查更新”（访问 GitHub Releases 获取版本信息与安装包），不会上传任何账本、语音或使用数据。'],
    ['自动过滤敏感页面', '含“支付密码 / 请输入密码 / 安全键盘”等字样或密码输入框的页面整页跳过；聊天界面、聊天消息通知、非支付页面一律不保存文字。'],
    ['只存解析结果', '自动记账只保留金额、商户 / 对方、时间、单号等解析结果；原始页面文本默认不落盘，仅当手动开启调试模式时才在本机保留最近 200 条采集日志原文，可一键清空，且不会进入备份或导出。'],
    ['权限可单独关闭', '无障碍采集、通知兜底、常驻状态通知都有独立开关；关闭通知兜底只是让“其他 App 唤起支付、免密扣款”更容易漏记。'],
    ['导出与备份自控', '只有你手动点导出 CSV / 备份 JSON 时才会写出文件；恢复 JSON 会先完整校验，再在单个事务中整库覆盖，失败时保留原数据。']
  ].map((s, i) => '<div class="info-block"><span class="info-num">' + (i + 1) + '</span><div><strong>' + s[0] + '</strong><span>' + s[1] + '</span></div></div>').join('');
  openInfoSheet(sheetHead('隐私与权限说明', '数据只在这台手机 · 只记支出') + blocks +
    '<p class="info-foot">无障碍和通知使用权是 Android 的系统级权限；简账通过包名限定与页面过滤把范围收窄到微信、支付宝的支付相关页面。安装包内仍可在系统设置中核实权限列表与流量使用。</p>' +
    '<div class="sheet-actions"><button type="button" class="btn btn-ghost btn-block" onclick="closeOverlay(\'overlayInfo\')">关闭</button></div>');
}

/* ============================== 启动 ============================== */
function renderAll() {
  renderHome();
  renderStats();
  renderCalendar();
  renderAuto();
  renderAudit();
  renderSettings();
  renderDebug();
  updateChrome();
  // 如果搜索页正开着（例如从搜索结果里编辑/删除了记录），同步刷新结果
  const searchOverlay = document.getElementById('overlaySearch');
  if (searchOverlay && searchOverlay.classList.contains('open')) {
    const body = document.getElementById('searchBody');
    if (body) body.innerHTML = searchBodyHtml();
  }
}

(function init() {
  document.querySelectorAll('.overlay').forEach(o => {
    o.addEventListener('click', () => closeOverlay(o.id));
  });
  document.querySelectorAll('#jumpList .jump-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      go(btn.dataset.go);
      if (btn.dataset.action === 'add') setTimeout(() => openAddSheet(), 140);
    });
  });
  state.themeSetting = 'light';
  applyThemePreset();
  applyEffectiveTheme();
  renderAll();
  if (window.matchMedia) {
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    if (mq.addEventListener) {
      mq.addEventListener('change', () => {
        if (state.themeSetting === 'system') applyEffectiveTheme();
      });
    }
  }
  const initial = (location.hash || '').replace('#', '');
  if (['stats', 'calendar', 'auto', 'audit', 'settings', 'debug'].includes(initial)) go(initial);
})();
