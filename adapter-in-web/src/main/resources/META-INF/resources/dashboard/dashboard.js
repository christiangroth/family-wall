// Personal dashboard frontend, ported from the approved mockup (docs/concepts/personal-dashboard/mockup/dashboard.html).
// Only the data source differs: the mockup's window.WALL now comes from GET /api/dashboard (same shape), starting at the browser's today.
// View presets (tiles and font size): ?view= (remembered on this device), else the remembered choice, else one by screen shape.
// A device token (wall monitor) always gets the wall view. The wall view is read-only: no quick capture in the focus panel.
(function(){
  const main = document.querySelector('main'), root = document.documentElement, KEY = 'fw-view';
  let views = []; try { views = JSON.parse(main.dataset.views || '[]'); } catch (e) { views = []; }
  const wall = main.dataset.wall === 'true', byId = id => views.find(v => v.id === id);
  const q = (location.search.match(/[?&]view=([a-z-]+)/) || [])[1];
  let id = null;
  try {
    if (byId(q)) { id = q; localStorage.setItem(KEY, q); }
    else if (byId(localStorage.getItem(KEY))) id = localStorage.getItem(KEY);
  } catch (e) { id = byId(q) ? q : null; }
  if (wall) id = 'wand';
  if (!id) id = innerWidth < 700 ? 'phone' : (innerHeight >= innerWidth ? 'pc-hoch' : 'pc-quer');
  root.toggleAttribute('data-readonly', wall || id === 'wand');
  const v = byId(id); if (!v) return;
  root.dataset.view = v.id;
  root.style.setProperty('--fs', String(v.fontScalePercent / 100));
  const off = ['events', 'todos', 'load', 'focus', 'weather', 'outlook', 'bdays', 'sys'].filter(w => !v.widgets.includes(w));
  if (off.includes('weather')) off.push('wxd');
  off.forEach(w => { const el = document.getElementById(w); if (el) el.classList.add('vw-off'); });
})();
(function(){
const p2 = n => String(n).padStart(2, '0');
const isoDay = o => o.getFullYear() + '-' + p2(o.getMonth() + 1) + '-' + p2(o.getDate());
const t0 = new Date(), t1 = new Date(t0.getFullYear(), t0.getMonth(), t0.getDate() + 28);
fetch('/api/dashboard?from=' + isoDay(t0) + '&to=' + isoDay(t1), { headers: { Accept: 'application/json' }, credentials: 'same-origin' })
  .then(r => {
    if (r.redirected || r.status === 401 || r.status === 403) { location.href = '/'; throw new Error('unauthenticated'); }
    if (!r.ok) throw new Error('HTTP ' + r.status);
    return r.json();
  })
  .then(start)
  .catch(err => {
    if (err.message === 'unauthenticated') return;
    console.error(err);
    const m = document.querySelector('main');
    m.textContent = m.dataset.loadError || 'Error';
    m.classList.add('loaderr');
    /* the installed web app has no address bar: always leave a way out */
    if (m.dataset.wall !== 'true') {
      const out = document.createElement('p');
      out.innerHTML = '<a class="btn" href="/ui/me/connections">Verbindungen</a>';
      out.prepend(Object.assign(document.createElement("a"), { className: "btn", href: location.pathname + location.search, textContent: "Neu laden" }), " ");
      m.append(out);
    }
  });
})();

function start(W) {
const wall = document.querySelector('main').dataset.wall === 'true';
if (W.agendaUnavailable) {
  const hint = document.createElement('p');
  hint.className = 'agendahint';
  hint.setAttribute('role', 'status');
  hint.textContent = document.querySelector('main').dataset.agendaUnavailable;
  document.body.append(hint);
}
/* nothing connected / nothing to show: offer a way to the connection settings, also on small screens */
if (!wall && !W.eventsToday.length && !W.allDayToday.length && !W.todoLists.length && !W.birthdays.length && !W.systems.length
  && W.days.every(d => !d.events.length && !d.allDay.length && !d.todoLists.length)) {
  const empty = document.createElement('div');
  empty.className = 'nodata';
  empty.id = 'nodata';
  empty.setAttribute('role', 'status');
  empty.innerHTML = '<p>Noch keine Daten vorhanden. Verbinde Nextcloud, um Termine und TODOs zu sehen.</p><a class="btn" href="/ui/me/connections">Nextcloud verbinden</a>';
  document.body.append(empty);
}
const P = {
  lock:'<rect x="5" y="11" width="14" height="9" rx="1.5"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/>',
  repeat:'<path d="M17 2l3 3-3 3"/><path d="M4 11V9a4 4 0 0 1 4-4h12"/><path d="M7 22l-3-3 3-3"/><path d="M20 13v2a4 4 0 0 1-4 4H4"/>',
  alert:'<path d="M12 3.5l9.5 16.5h-19z"/><path d="M12 10v4.5M12 17.4v.1"/>',
  check:'<path d="M5 12.5l4.5 4.5L19 7.5"/>',
  x:'<path d="M6 6l12 12M18 6L6 18"/>',
  chevron:'<path d="M6 9l6 6 6-6"/>',
  left:'<path d="M15 6l-6 6 6 6"/>',
  right:'<path d="M9 6l6 6-6 6"/>',
  circle:'<circle cx="12" cy="12" r="9.5"/>',
  sun:'<circle cx="12" cy="12" r="4"/><path d="M12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4"/>',
  cloud:'<path d="M7 19a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 11.2 3.9 3.9 0 0 1 17.5 19z"/>',
  partly:'<circle cx="8" cy="8" r="2.8"/><path d="M8 2.2v1M2.2 8h1M3.9 3.9l.7.7M12.1 3.9l-.7.7"/><path d="M9.5 20.5a3.8 3.8 0 0 1-.4-7.5 5 5 0 0 1 9.4 1.3 3.1 3.1 0 0 1-.7 6.2z"/>',
  rain:'<path d="M7 15a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.2 3.9 3.9 0 0 1 17.5 15z"/><path d="M8 18.5l-1 2.5M12.5 18.5l-1 2.5M17 18.5l-1 2.5"/>',
  snow:'<path d="M7 15a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.2 3.9 3.9 0 0 1 17.5 15z"/><path d="M8 18.8v.1M12 18.8v.1M16 18.8v.1M10 21.8v.1M14 21.8v.1"/>',
  wind:'<path d="M3 8h10a3 3 0 1 0-3-3"/><path d="M3 12h15a3 3 0 1 1-3 3"/><path d="M3 16h6"/>',
  drop:'<path d="M12 3s6 6.5 6 11a6 6 0 0 1-12 0c0-4.5 6-11 6-11z"/>',
  moon:'<path d="M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5z"/>',
  note:'<path d="M6 3.5h8.5L19 8v12.5H6z"/><path d="M9 12.5h7M9 16.5h5"/>',
  clock:'<circle cx="12" cy="12" r="9"/><path d="M12 7v5.2l3.2 2"/>',
  pin:'<path d="M12 21s-6.5-5.6-6.5-11a6.5 6.5 0 0 1 13 0c0 5.4-6.5 11-6.5 11z"/><circle cx="12" cy="10" r="2.3"/>',
  link:'<path d="M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1"/><path d="M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1"/>',
  list:'<path d="M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01"/>',
  today:'<rect x="4" y="5" width="16" height="15" rx="2.5"/><path d="M4 10h16M9 3.5v3M15 3.5v3"/>',
  week:'<path d="M5 20v-7M12 20V5M19 20v-10"/>',
  pulse:'<path d="M3 12h4l2.5-6 4 12 2.5-6H21"/>',
  gift:'<rect x="4" y="9" width="16" height="11" rx="1.5"/><path d="M12 9v11M4 13.5h16M12 9C10 5 6.5 6 7.8 8c.7 1 4.2 1 4.2 1zM12 9c2-4 5.5-3 4.2-1-.7 1-4.2 1-4.2 1z"/>',
  sunrise:'<path d="M12 4v5M9 7l3-3 3 3M3 20h18M6 17a6 6 0 0 1 12 0"/>',
  target:'<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1.2"/>',
  bell:'<path d="M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 2h-15z"/><path d="M10 20.5a2 2 0 0 0 4 0"/>',
  gear:'<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>',
  eye:'<path d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z"/><circle cx="12" cy="12" r="2.8"/>'
};
const ic = n => `<svg class="ic" viewBox="0 0 24 24" aria-hidden="true">${P[n]}</svg>`;
const REG = {};
const hasInfo = x => !!(x.description || x.location || x.url);
const withNote = (t, x) => { const m = /^(.*\s)(\S+)$/.exec(t); return hasInfo(x) ? (m ? esc(m[1]) + `<span class="lw">${esc(m[2])}${noteI(x)}</span>` : `<span class="lw">${esc(t)}${noteI(x)}</span>`) : esc(t); };
const noteI = x => hasInfo(x) ? `<span class="nt" role="img" aria-label="mit Details" title="Mit Details">${ic('note')}</span>` : '';
const doneIc = `<svg class="ic" viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="10" fill="currentColor" stroke="none"/><path d="M7.5 12.5l3 3 6-6.5" style="stroke:var(--panel)" stroke-width="2"/></svg>`;
const esc = s => String(s).replace(/[&<>"]/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
const deg = n => (n < 0 ? '−' + Math.abs(n) : n) + '°';
const wxIcon = c => ({cloudy:'cloud',partly:'partly',rain:'rain',sun:'sun',snow:'snow'}[c] || 'cloud');
const mins = hm => +hm.slice(0,2) * 60 + +hm.slice(3,5);
const nowMin = mins(W.now.slice(11,16));
const nd = W.now.slice(0,10).split('-').map(Number);
const dateObj = new Date(nd[0], nd[1]-1, nd[2]);
const dm = iso => iso.slice(8,10) + '.' + iso.slice(5,7) + '.';
const calCls = c => 'cal-' + String(c).toLowerCase();
// calendar dot: the Nextcloud color when there is one, else the named fallback colors
const dot = x => `<span class="dot ${calCls(x.calendar)}${x.color ? ' cc' : ''}"${x.color ? ` style="--cc:${x.color}"` : ''}></span>`;

const ALLOK = /[?&]allok=1/.test(location.search);
const SYS = ALLOK ? W.systems.map(x => Object.assign({}, x, { status: 'ok' })) : W.systems;
const DAYS = W.load.days;
const evs = W.eventsToday;
const nextEv = evs.find(e => mins(e.start) > nowMin);
const diff = nextEv ? mins(nextEv.start) - nowMin : 0;
// countdown to the next event: "52 min", from an hour on "1 h 5 min" / "2 h"
const inTime = m => m < 60 ? `${m} min` : `${Math.floor(m / 60)} h${m % 60 ? ` ${m % 60} min` : ''}`;
const dayObj = i => { const [y,m,d] = DAYS[i].date.split('-').map(Number); return new Date(y, m-1, d); };
const wdShort = o => o.toLocaleDateString('de-DE',{weekday:'short'}).replace('.','');
/* short date "Sa, 26. Dez": fixed month abbreviations, because the locale ones carry dots (except "Mai") and differ between engines */
const MON = ['Jan', 'Feb', 'Mär', 'Apr', 'Mai', 'Jun', 'Jul', 'Aug', 'Sep', 'Okt', 'Nov', 'Dez'];
const shortDate = o => wdShort(o) + ', ' + o.getDate() + '. ' + MON[o.getMonth()];
const dayData = i => {
  if (i === 0) return { allDay: W.allDayToday, events: evs, lists: W.todoLists };
  const d = W.days.find(x => x.date === DAYS[i].date);
  return { allDay: d.allDay, events: d.events, lists: d.todoLists };
};
const openTodos = lists => lists.filter(l => !l.collapsed).reduce((a,l) => a + l.todos.length, 0);

/* clock: date, then bell (notifications) and the shared gear menu (server-rendered from the gear-menu tag, behaviour in gear-menu.js);
   the read-only wall gets neither, only the theme toggle */
document.getElementById('clock').innerHTML =
  `<div class="ctop"><div class="date" id="dtx"></div><div class="hdi">` +
  (wall ? `<button class="tt" id="theme-btn" type="button" aria-label="Farbschema wechseln" title="Hell/Dunkel" data-testid="theme-toggle-button">${ic('sun').replace('class="ic"','class="ic i-sun"')}${ic('moon').replace('class="ic"','class="ic i-moon"')}</button>`
    : `<a class="tt" href="/ui/me/notifications" aria-label="Benachrichtigungen" title="Benachrichtigungen" data-testid="header-notifications">${ic('bell')}</a>`) +
  `</div></div>` +
  `<div class="dn"><span class="dnb"><button class="nb" type="button" data-d="-1" aria-label="Vorheriger Tag" title="Vorheriger Tag">${ic('left')}</button><button class="nb" type="button" data-d="1" aria-label="Nächster Tag" title="Nächster Tag">${ic('right')}</button></span><button type="button" class="hb" data-go="0" hidden>Heute</button></div>` +
  `<div class="upnext" id="upn"></div>`;
document.getElementById('theme-btn')?.addEventListener('click', () => window.__setTheme(document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark'));
{ const gm = document.getElementById('gm-tpl'); if (gm) { document.querySelector('#clock .hdi').append(gm.content.cloneNode(true)); window.initGearMenus?.(); } }

/* load */
const LD = {};
(function(){
  const L = W.load, max = Math.max(1, ...L.days.map(d => Math.max(d.events + d.todos, d.baseline ? d.baseline.p75 : 0))) * 1.04;
  const pc = v => (v / max * 100).toFixed(2) + '%';
  // Without baseline (history still being built) the day is shown neutral, without band and median.
  const info = d => { const tot = d.events + d.todos, b = d.baseline, k = !b ? 'nob' : (tot > b.p75 ? 'hi' : (tot < b.p25 ? 'lo' : 'mid')); return { tot, b, k, word: {hi:'über normal', mid:'normal', lo:'ruhig', nob:'noch ohne Normalwert'}[k] }; };
  const bars = (d, i) => `<span class="pl" aria-hidden="true">` + (d.baseline ? `<span class="band" style="bottom:${pc(d.baseline.p25)};height:${((d.baseline.p75-d.baseline.p25)/max*100).toFixed(2)}%"></span><span class="med" style="bottom:${pc(d.baseline.median)}"></span>` : '') +
    `<span class="stk" style="height:${pc(d.events + d.todos)}"><i style="flex:${d.events} 1 0"></i><i style="flex:${d.todos} 1 0"></i></span></span>`;
  const full = (d, n) => `${d.weekday} ${dm(d.date)}: ${n.tot} (${d.events} Termine, ${d.todos} TODOs), ${n.word}` + (n.b ? `; normal ${n.b.p25} bis ${n.b.p75}, Median ${n.b.median}` : '');
  const rows = L.days.slice(0, 7).map((d, i) => {
    const n = info(d), k = n.k;
    const lab = i < 2 || !/^\w\w \d/.test(d.label) ? d.label : '';
    return `<li class="ld ${k}"><button type="button" class="ldb" data-i="${i}" aria-pressed="false"${i === 0 ? ' aria-current="date"' : ''} aria-label="${esc(full(d, n))}">` +
      `<span class="tot" aria-hidden="true">${n.tot}</span>${bars(d, i)}` +
      `<span class="dl" aria-hidden="true"><b>${esc(d.weekday)}</b><small><span class="lab">${esc(lab || dm(d.date))}</span><span class="dt">${i < 2 ? esc(d.label) : dm(d.date)}</span></small></span>` +
      `<span class="st" aria-hidden="true">${k === 'nob' ? '–' : n.word}</span><span class="pt" aria-hidden="true">${d.events} + ${d.todos}</span></button></li>`;
  }).join('');
  const last = L.days.length - 1;
  const cols = L.days.map((d, i) => {
    const n = info(d), wk = new Date(+d.date.slice(0,4), +d.date.slice(5,7)-1, +d.date.slice(8,10)).getDay();
    const cls = ['lc', n.k, (wk === 1 && i > 0) ? 'ws' : '', (wk === 1 || i === 0 || i === last) ? 'sh' : '', i === 0 ? 't0' : '', (wk === 0 || wk === 6) ? 'we' : ''].join(' ');
    return `<li class="${cls}"><button type="button" class="lcb" data-i="${i}" aria-pressed="false"${i === 0 ? ' aria-current="date"' : ''} title="${esc(full(d, n))}" aria-label="${esc(full(d, n))}">${bars(d, i)}` +
      `<span class="lwd" aria-hidden="true">${esc(d.weekday[0])}</span><span class="lnum" aria-hidden="true">${+d.date.slice(8,10)}</span></button></li>`;
  }).join('');
  const sumEl = () => document.getElementById('ldsum');
  LD.sum = i => {
    const d = L.days[i], n = info(d), el = sumEl(); if (!el) return;
    el.innerHTML = `<b>${i === 0 ? 'Heute' : esc(d.weekday) + ' ' + dm(d.date)}</b> · <b>${n.tot}</b> = ${d.events} Termine + ${d.todos} TODOs · <span class="k-${n.k}">${n.word}</span>` + (n.b ? ` <small>(normal ${n.b.p25}–${n.b.p75})</small>` : '');
  };
  document.getElementById('load').innerHTML =
    `<div class="ph"><h2 title="${esc(L.method)}">Auslastung</h2><span class="ld-leg"><span><i class="e"></i>Termine</span><span><i class="t"></i>TODOs</span><span><i class="n"></i>normal</span></span></div>` +
    `<div class="ld-sum" id="ldsum"></div><div class="l29"><ul class="lcs">${cols}</ul><div class="brk" aria-hidden="true"><i></i><span>Di ${dm(L.days[0].date)} bis Di ${dm(L.days[last].date)} · 4 Wochen</span></div></div>` +
    `<ul class="lds">${rows}</ul>`;
  LD.sum(0);
})();

/* tile counters: only "open/total" is visible, the meaning is spelled out for screen readers */
const ratio = (open, total, noun) => `<span class="ratio"><span aria-hidden="true"><b>${open}</b>/${total}</span><span class="sr">${open} von ${total} ${noun} offen</span></span>`;

/* events (re-rendered per selected day) */
function renderEvents(i) {
  const D = dayData(i), today = i === 0, list = D.events;
  const title = today ? 'Termine' : `Termine <small>${wdShort(dayObj(i))}, ${dm(DAYS[i].date)}</small>`;
  // open = not over yet (today), every event of another day
  const open = today ? list.filter(e => mins(e.end) > nowMin).length : list.length;
  let h = `<div class="ph"><h2>${title}</h2>${ratio(open, list.length, 'Terminen')}</div>`;
  // all-day chips open the same details as timed events (private ones stay closed)
  Object.keys(REG).forEach(k => k[0] === 'a' && delete REG[k]);
  if (D.allDay.length) h += `<div class="allday">${D.allDay.map((a, j) => {
    if (a.private) return `<span class="chip">${dot(a)}${ic('lock')}<span class="sr">ganztägig</span></span>`;
    REG['a' + j] = { kind: 'a', item: a, day: i };
    return `<span class="chip" data-k="a${j}" title="${esc(a.title)}">${dot(a)}<button type="button" class="ct open" aria-haspopup="dialog" aria-expanded="false">${esc(a.title)}<span class="sr"> ganztägig</span></button></span>`;
  }).join('')}</div>`;
  h += `<ul class="evs">`;
  let marked = false;
  Object.keys(REG).forEach(k => k[0] === 'e' && delete REG[k]);
  list.forEach((e, j) => {
    const s = mins(e.start), en = mins(e.end);
    if (today && !marked && s > nowMin) { h += `<li class="nowl" aria-label="Jetzt ${W.now.slice(11,16)}"><span class="nt">${W.now.slice(11,16)}</span><i></i></li>`; marked = true; }
    const st = !today ? 'later' : (en <= nowMin ? 'past' : (s <= nowMin ? 'live' : (e === nextEv ? 'next' : 'later')));
    const k = 'e' + j;
    if (!e.private) REG[k] = { kind: 'e', item: e, day: i };
    const w = e.private ? `<span class="w">${ic('lock')}<span class="bar" role="img" aria-label="Privater Termin"></span></span>` : `<button type="button" class="w open" aria-haspopup="dialog" aria-expanded="false">${withNote(e.title, e)}<small>${esc(e.calendar)}${e.recurring ? `<span class="rep" title="${esc(e.recurring)}" role="img" aria-label="Wiederkehrend: ${esc(e.recurring)}">${ic('repeat')}</span>` : ''}</small></button>`;
    h += `<li class="ev ${st} ${e.private?'priv':''}"${e.private ? '' : ` data-k="${k}"`}><span class="t">${e.start}<small>${e.end}</small></span>${dot(e)}${w}` +
      (st === 'next' ? `<span class="pill">in ${inTime(diff)}</span>` : '<span></span>') + `</li>`;
  });
  if (!list.length) h += `<li class="empty">Keine Termine</li>`;
  document.getElementById('events').innerHTML = h + '</ul>';
}

/* todos (re-rendered per selected day); one switch per device hides done TODOs in all lists, lists left without open TODOs disappear */
const HIDE_KEY = 'fw-hide-done';
// done TODOs are hidden unless this device chose to show them
let hideDone = true; try { hideDone = localStorage.getItem(HIDE_KEY) !== '0'; } catch (e) { hideDone = true; }
let todoDay = 0;
function renderTodos(i) {
  todoDay = i;
  const today = i === 0, ro = document.documentElement.hasAttribute('data-readonly');
  // recurring TODOs are routines: they leave their lists for the Routinen block, the lists keep the one-off TODOs (with their original index for stable keys)
  const src = dayData(i).lists.map((l, k) => ({ l, k, items: l.todos.map((t, j) => ({ t, j })) }));
  const lists = src.map(s => ({ ...s.l, k: s.k, todos: s.items.filter(x => !x.t.recurring) })).filter(l => l.todos.length);
  const routines = src.flatMap(s => s.items.filter(x => x.t.recurring).map(x => ({ ...x, l: s.l, k: s.k })));
  const all = lists.flatMap(l => l.todos.map(x => x.t));
  const done = all.filter(t => t.done).length;
  const shown = l => hideDone ? l.todos.filter(x => !x.t.done).length : l.todos.length;
  const visible = lists.map(l => ({ l, k: l.k })).filter(x => !hideDone || shown(x.l) > 0);
  const wgt = x => x.l.collapsed ? 1.6 : shown(x.l) + 2;
  const total = visible.reduce((a,x) => a + wgt(x), 0);
  const cols = [[],[]]; let acc = 0;
  visible.forEach(x => { cols[acc <= total/2 - wgt(x)/2 ? 0 : 1].push(x); acc += wgt(x); }); // a single list goes left
  Object.keys(REG).forEach(k => k[0] === 't' && delete REG[k]);
  const row = (t, l, k, j, rt) => {
    const key = 't' + k + '_' + j;
    if (!t.private) REG[key] = { kind: 't', item: t, list: l.name, day: i };
    const cls = [t.done?'done':'', t.overdue?'over':'', t.private?'priv':'', rt?'rt':''].join(' ');
    const ti = t.private ? `<span class="ti">${ic('lock')}<span class="bar" role="img" aria-label="Privates TODO"></span></span>` : `<button type="button" class="ti open" aria-haspopup="dialog" aria-expanded="false">${withNote(t.title, t)}</button>`;
    let mt = '';
    // in the Routinen block every item recurs, the repeat icon would only repeat the heading
    if (t.recurring && !rt) mt += `<span class="rep" title="${esc(t.recurring)}" role="img" aria-label="Wiederkehrend: ${esc(t.recurring)}">${ic('repeat')}</span>`;
    if (t.overdue) mt += `<span>${ic('alert')} ${esc(t.overdue)}</span>`;
    else if (t.due) mt += `<span>${t.due}</span>`;
    const ld = rt ? `<span class="dot${l.color ? ' cc' : ''}"${l.color ? ` style="--cc:${l.color}"` : ''} title="${esc(l.name)}"></span>` : '';
    return `<li class="row ${cls}"${t.private ? '' : ` data-k="${key}"`}><span class="cb" role="img" aria-label="${t.done?'erledigt':'offen'}">${t.done ? doneIc : ic('circle')}</span>${ld}${ti}<span class="mt">${mt}</span></li>`;
  };
  const list = x => {
    const l = x.l, k = x.k, n = l.todos.length, d = l.todos.filter(y => y.t.done).length, open = !l.collapsed;
    return `<section class="list ${open?'open':''} ${l.collapsed?'coll':''}"><button class="lh" aria-expanded="${open}" aria-controls="tl${k}">${l.color ? dot({ color: l.color, calendar: '' }) : ''}<span>${esc(l.name)}</span>` +
      `<span class="cnt">${l.collapsed ? (hideDone ? n - d : n) : `${n - d}/${n}`}</span><span class="chev">${ic('chevron')}</span></button><ul class="rows" id="tl${k}">${l.todos.map(y => hideDone && y.t.done ? '' : row(y.t, l, k, y.j)).join('')}</ul></section>`;
  };
  // Routinen: all recurring TODOs of the day, done ones stay visible (checked); those of optional lists fold into a collapsed "Optional" group
  const rows = xs => xs.map(x => row(x.t, x.l, x.k, x.j, true)).join('');
  const main = routines.filter(x => !x.l.collapsed), opt = routines.filter(x => x.l.collapsed);
  const rOpen = main.filter(x => !x.t.done).length, oOpen = opt.filter(x => !x.t.done).length;
  const optHtml = opt.length ? `<section class="list coll rto"><button class="lh" aria-expanded="false" aria-controls="tlro"><span>Optional</span><span class="cnt"><span aria-hidden="true">${oOpen}</span>` +
    `<span class="sr">${oOpen} von ${opt.length} optionalen Routinen offen</span></span><span class="chev">${ic('chevron')}</span></button><ul class="rows" id="tlro">${rows(opt)}</ul></section>` : '';
  const rtHtml = routines.length ? `<section class="rtn" aria-label="Routinen"><div class="rth"><h3>${ic('repeat')}Routinen</h3>${main.length ? ratio(rOpen, main.length, 'Routinen') : ''}</div>` +
    (main.length ? `<ul class="rows rtrows">${rows(main)}</ul>` : '') + optHtml + `</section>` : '';
  const colHtml = visible.length ? `<div class="todocols">${cols.map(c => `<div class="tc">${c.map(list).join('')}</div>`).join('')}</div>` :
    (routines.length ? '' : `<p class="tempty">${lists.length ? 'Keine offenen TODOs' : 'Keine TODOs'}</p>`);
  const title = today ? 'Aufgaben' : `Aufgaben <small>${wdShort(dayObj(i))}, ${dm(DAYS[i].date)}</small>`;
  const meta = ratio(all.length - done, all.length, 'Aufgaben');
  const tog = ro ? '' : `<button type="button" class="hdtog" aria-pressed="${hideDone}" aria-label="Erledigte ausblenden" title="Erledigte ausblenden" data-testid="todos-hide-done">${ic('eye')}</button>`;
  document.getElementById('todos').innerHTML = `<div class="ph"><h2>${title}</h2>${tog}<span class="tmeta">${meta}</span></div>${colHtml}${rtHtml}`;
}
document.getElementById('todos').addEventListener('click', e => {
  if (e.target.closest('.hdtog')) {
    hideDone = !hideDone;
    try { localStorage.setItem(HIDE_KEY, hideDone ? '1' : '0'); } catch (err) { /* private mode: the choice lasts until reload */ }
    closePop(false); renderTodos(todoDay);
    const b = document.querySelector('#todos .hdtog'); if (b) b.focus();
    return;
  }
  const b = e.target.closest('button.lh'); if (!b) return;
  const o = b.parentElement.classList.toggle('open'); b.setAttribute('aria-expanded', o);
});

/* weather */
(function(){
  if (!W.weather) { document.getElementById('weather').hidden = true; return; }
  const w = W.weather, c = w.current;
  const rain = w.hourly.find(h => h.condition === 'rain' || h.condition === 'snow');
  const hs = w.hourly.length ? w.hourly.map(h => h.temp) : [w.today.min, w.today.max], tmin = (Math.min(...hs) < 0 ? '−' : '') + Math.abs(Math.min(...hs)), tmax = Math.max(...hs);
  const lo = Math.min(...w.days.map(d => d.min)), hi = Math.max(...w.days.map(d => d.max));
  document.getElementById('weather').innerHTML =
    `<button type="button" class="wxc" aria-expanded="false">${ic(wxIcon(c.condition))}<span class="wxt"><b>${deg(c.temp)}</b> ${esc(c.text)} · ${tmin}–${deg(tmax)} · <span class="nw">${rain ? (rain.condition === 'snow' ? 'Schnee' : 'Regen') + ' ab ' + rain.time + ' Uhr' : 'kein Regen'}</span></span><span class="chev">${ic('chevron')}</span></button><div class="wxfull">` +
    `<div class="ph"><h2>Wetter</h2><span>${esc(w.location)}</span></div>` +
    `<div class="wx-top"><div class="wx-deg">${deg(c.temp)}</div><div class="wx-side"><b>${ic(wxIcon(c.condition))}${esc(c.text)}</b>Gefühlt ${deg(c.feelsLike)}<br>Hoch ${deg(w.today.max)} · Tief ${deg(w.today.min)}</div></div>` +
    `<div class="wx-facts"><span>${ic('wind')} ${c.wind} km/h</span><span>${ic('drop')} ${c.precipProb} %</span><span>${ic('sunrise')} ${w.today.sunrise}–${w.today.sunset}</span></div>` +
    `<div class="hrs">${w.hourly.map(h => `<div><small>${h.time} Uhr</small>${ic(wxIcon(h.condition))}<b>${deg(h.temp)}</b></div>`).join('')}</div>` +
    `<ul class="dys">${w.days.map(d => `<li><span class="d">${esc(d.day)}</span>${ic(wxIcon(d.condition))}<span class="lo">${deg(d.min)}</span><span class="rng"><i style="left:${(d.min-lo)/(hi-lo)*100}%;right:${100-(d.max-lo)/(hi-lo)*100}%"></i></span><span class="hi">${deg(d.max)}</span></li>`).join('')}</ul></div>`;
  document.getElementById('wxd').innerHTML = document.getElementById('weather').innerHTML;
  document.getElementById('weather').addEventListener('click', e => { const b = e.target.closest('.wxc'); if (b) b.setAttribute('aria-expanded', document.getElementById('weather').classList.toggle('exp')); });
})();

/* outlook */
(function(){
  let h = `<div class="ph"><h2>Ausblick</h2><span>nächste ${W.outlook.length} Tage</span></div>`;
  W.outlook.forEach(d => {
    h += `<div class="og" data-date="${d.date}"><h3><button type="button" class="oh" data-i="${DAYS.findIndex(x => x.date === d.date)}" aria-pressed="false">${esc(d.label)}<span>${esc(d.weekday)} ${dm(d.date)}</span></button></h3>`;
    const ad = (d.allDay||[]).filter(a => a.toLowerCase() !== d.label.toLowerCase());
    if (ad.length) h += `<div class="allday oads">${ad.map(a => `<span class="chip oad" title="${esc(a)}"><span class="ct">${esc(a)}</span></span>`).join('')}</div>`;
    W.birthdays.filter(b => b.date === d.date && b.inDays <= 3).forEach(b => h += `<div class="ob">${ic('gift')}<span>Geburtstag ${esc(b.name)}${b.age != null ? ` <small>wird ${b.age}</small>` : ''}</span></div>`);
    d.events.forEach(e => h += `<div class="oe"><span class="t">${e.start}</span>${dot(e)}<span>${e.private ? ic('lock') : esc(e.title)}</span></div>`);
    h += `</div>`;
  });
  document.getElementById('outlook').innerHTML = h;
})();

/* birthdays: the age is unknown without a birth year; an empty list keeps the tile with a short note */
const bdIn = n => n === 0 ? 'heute' : n === 1 ? 'morgen' : `in ${n} Tagen`;
document.getElementById('bdays').innerHTML =
  `<div class="ph"><h2>Geburtstage</h2><span>nächste 4 Wochen</span></div><ul class="bds">` +
  (W.birthdays.length ? '' : `<li class="none">${esc(document.querySelector('main').dataset.birthdaysNone || '')}</li>`) +
  W.birthdays.map(x => `<li><span class="d">${dm(x.date)}</span><span>${esc(x.name)}${x.age != null ? `<small>wird ${x.age}</small>` : ''}</span><span class="in ${x.inDays<=7?'soon':''}">${bdIn(x.inDays)}</span></li>`).join('') + (W.birthdays.length > 2 ? `<li class="more"><button type="button" aria-expanded="false"><span class="t1">+${W.birthdays.length - 2} weitere</span><span class="t2">weniger</span></button></li>` : '') + '</ul>';

document.getElementById('bdays').addEventListener('click', e => { const b = e.target.closest('.more button'); if (b) b.setAttribute('aria-expanded', document.getElementById('bdays').classList.toggle('exp')); });

/* systems: only systems with a hint are expanded; an unreachable Grafana shows a calm line, no systems to show hide the tile */
(function(){
  const lab = {ok:'check', warn:'alert', down:'x'}, el = document.getElementById('sys');
  if (W.systemsUnavailable) { el.classList.add('allok', 'unavail'); el.innerHTML = `<div class="sline" role="status"><span><b>Systeme</b> · ${esc(document.querySelector('main').dataset.systemsUnavailable || '')}</span></div>`; return; }
  if (!SYS.length) {
    // no systems yet: say so instead of an empty tile, with the way to set them up (not on the read-only wall)
    const setup = document.documentElement.hasAttribute('data-readonly') ? '' : ` <a href="/ui/me/connections">Grafana verbinden</a>`;
    el.classList.add('allok', 'unavail');
    el.innerHTML = `<div class="sline" role="status"><span><b>Systeme</b> · Keine Systeme eingerichtet.${setup}</span></div>`;
    return;
  }
  const bad = SYS.filter(x => x.status !== 'ok'), good = SYS.filter(x => x.status === 'ok');
  const tile = x => `<li class="sy ${x.status}"><div class="n" title="${x.status}">${ic(lab[x.status])}<span>${esc(x.name)}</span></div><div class="m">${esc(x.metric)}</div><div class="l">${esc(x.label)}</div><div class="x">${esc(x.detail)}</div></li>`;
  if (!bad.length) { el.classList.add('allok'); el.innerHTML = `<div class="sline" role="status">${ic('check')}<span><b>Systeme</b> · alle ok</span></div>`; return; }
  el.innerHTML = `<div class="ph"><h2>Systeme</h2><span><b>${bad.length}</b> mit Hinweis</span></div><ul class="syss">${bad.map(tile).join('')}` +
    (good.length ? `<li class="syok"><button type="button" aria-expanded="false"><span class="t1">+${good.length} ok</span><span class="t2">weniger</span></button></li>${good.map(tile).join('')}` : '') + '</ul>';
  el.addEventListener('click', e => { const b = e.target.closest('.syok button'); if (b) b.setAttribute('aria-expanded', el.classList.toggle('exp')); });
})();
/* focus: the own stage plan with quick capture (tick a goal, "+ Ziel", due date in the detail card); changes are optimistic and rolled back on errors */
const READONLY = document.documentElement.hasAttribute('data-readonly');
const PLAN_URL = '/ui/me/planning', CSRF = (document.querySelector('meta[name="csrf-token"]') || {}).content || '';
const focusEl = document.getElementById('focus');
const isoDate = s => { const [y,m,d] = s.split('-').map(Number); return new Date(y, m-1, d); };
const daysTo = s => Math.round((isoDate(s) - dateObj) / 864e5);
const goalOrder = (a, b) => (a.done - b.done) || (a.due ? (b.due ? a.due.localeCompare(b.due) : -1) : (b.due ? 1 : 0));
let focusMsgTimer = null;
function focusMessage(text) {
  const m = focusEl.querySelector('.fmsg'); if (!m) return;
  m.textContent = text; m.hidden = !text;
  clearTimeout(focusMsgTimer); if (text) focusMsgTimer = setTimeout(() => focusMessage(''), 6000);
}
function findGoal(pid, gid) { const p = (W.focus ? W.focus.projects : []).find(x => x.id === pid); return { p, g: p && p.goals.find(x => x.id === gid) }; }
function renderFocus() {
  Object.keys(REG).forEach(k => k[0] === 'f' && delete REG[k]);
  const F = W.focus, plan = READONLY ? '' : `<a class="fplan" href="${PLAN_URL}" data-testid="focus-plan-link">Planen →</a>`;
  const typed = {}; let active = null;
  focusEl.querySelectorAll('.fadd input').forEach(i => { typed[i.dataset.p] = i.value; if (document.activeElement === i) active = i.dataset.p; });
  if (!F) {
    focusEl.innerHTML = `<div class="ph"><h2>Fokus</h2>${plan}</div><div class="fempty"><p>Noch keine Etappe geplant.</p><p>Lege einen Rhythmus fest und wähle die Projekte, auf die du dich konzentrieren willst.</p></div>`;
    return;
  }
  const left = daysTo(F.stage.end) + 1;
  const gl = (p, g) => {
    const k = 'f:' + p.id + ':' + g.id, soon = !g.done && g.due && daysTo(g.due) <= 3;
    REG[k] = { kind: 'f', item: g, project: p };
    return `<li class="g ${g.done ? 'done' : ''} ${g.pending ? 'pend' : ''}" data-k="${k}" data-p="${esc(p.id)}" data-g="${esc(g.id)}">` +
      `<button type="button" class="cb tog" role="checkbox" aria-checked="${g.done}" aria-label="${esc(g.title)}: ${g.done ? 'erledigt' : 'offen'}" ${g.pending || READONLY ? 'disabled' : ''}>${g.done ? doneIc : ic('circle')}</button>` +
      `<button type="button" class="gt open" aria-haspopup="dialog" aria-expanded="false" ${g.pending ? 'disabled' : ''}>${esc(g.title)}</button>` +
      (g.due ? `<span class="gd ${soon ? 'soon' : ''}">bis ${dm(g.due)}</span>` : '<span></span>') + '</li>';
  };
  const proj = p => `<section class="fp" aria-label="${esc(p.name)}"><h3>${esc(p.name)}<span>${p.goals.filter(g => g.done).length} von ${p.goals.length}</span></h3>` +
    `<ul>${p.goals.slice().sort(goalOrder).map(g => gl(p, g)).join('')}</ul>` +
    (READONLY ? '' : `<form class="fadd" data-p="${esc(p.id)}" autocomplete="off"><input type="text" maxlength="250" data-p="${esc(p.id)}" placeholder="+ Ziel" aria-label="Neues Ziel für ${esc(p.name)}" enterkeyhint="done"></form>`) + '</section>';
  const body = F.projects.length ? `<div class="fprojs">${F.projects.map(proj).join('')}</div>`
    : `<div class="fempty"><p>Für diese Etappe sind noch keine Projekte geplant.</p></div>`;
  focusEl.innerHTML = `<div class="ph"><h2>Fokus</h2>${plan}</div>` +
    `<p class="fstage" title="Etappe ${dm(F.stage.start)}–${dm(F.stage.end)}${F.stage.end.slice(0,4)}">Etappe ${esc(F.stage.name)} · <b>noch ${left} ${left === 1 ? 'Tag' : 'Tage'}</b></p>` +
    `<p class="fmsg" role="alert" hidden></p>${body}`;
  focusEl.querySelectorAll('.fadd input').forEach(i => { if (typed[i.dataset.p]) i.value = typed[i.dataset.p]; if (active === i.dataset.p) i.focus(); });
}
async function focusSend(method, url, body) {
  let r;
  try {
    r = await fetch('/api/dashboard/focus' + url, { method, credentials: 'same-origin', headers: { 'Content-Type': 'application/json', Accept: 'application/json', 'X-CSRF-Token': CSRF }, body: JSON.stringify(body) });
  } catch (e) { throw new Error('Keine Verbindung. Die Änderung wurde nicht gespeichert.'); }
  const data = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(data.message || 'Die Änderung konnte nicht gespeichert werden.');
  return data;
}
// Applies a change locally, sends it and takes over the server's focus; on errors the change is undone.
async function focusChange(apply, undo, method, url, body) {
  apply(); renderFocus();
  try { const data = await focusSend(method, url, body); W.focus = data.focus || null; renderFocus(); }
  catch (e) { undo(); renderFocus(); focusMessage(e.message); }
}
const goalUrl = (p, g) => '/projects/' + encodeURIComponent(p.id) + '/goals/' + encodeURIComponent(g.id);
function toggleGoal(pid, gid) {
  const { p, g } = findGoal(pid, gid); if (!g || g.pending) return;
  const was = g.done;
  focusChange(() => { g.done = !was; }, () => { g.done = was; }, 'PUT', goalUrl(p, g) + '/status', { done: !was });
}
function setDue(pid, gid, due) {
  const { p, g } = findGoal(pid, gid); if (!g || g.pending) return;
  const was = g.due;
  focusChange(() => { g.due = due || null; }, () => { g.due = was; }, 'PUT', goalUrl(p, g) + '/due', { due: due || null });
}
focusEl.addEventListener('click', e => {
  const t = e.target.closest('.tog'); if (!t || READONLY) return;
  e.stopPropagation(); const li = t.closest('.g'); toggleGoal(li.dataset.p, li.dataset.g);
});
focusEl.addEventListener('submit', e => {
  const f = e.target.closest('.fadd'); if (!f) return;
  e.preventDefault();
  const input = f.querySelector('input'), text = input.value.trim(), p = W.focus.projects.find(x => x.id === f.dataset.p);
  if (!text || !p) return;
  const tmp = { id: 'tmp-' + Date.now(), title: text, due: null, done: false, pending: true };
  input.value = '';
  focusChange(() => { p.goals.push(tmp); }, () => {
    p.goals = p.goals.filter(x => x !== tmp);
    const again = focusEl.querySelector(`.fadd input[data-p="${CSS.escape(p.id)}"]`); if (again && !again.value) again.value = text;
  }, 'POST', '/projects/' + encodeURIComponent(p.id) + '/goals', { text });
});
renderFocus();

/* detail popover */
const pop = document.createElement('div'), popbg = document.createElement('div');
pop.id = 'pop'; pop.className = 'pop'; pop.hidden = true; pop.tabIndex = -1; pop.setAttribute('role', 'dialog'); pop.setAttribute('aria-labelledby', 'pop-t');
popbg.id = 'popbg'; popbg.hidden = true;
document.body.append(popbg, pop);
let popA = null, popBtn = null;
const isSheet = () => document.documentElement.dataset.mode === 'phone';
const popOpen = () => !pop.hidden;
function focusPopHtml(r) {
  const g = r.item, p = r.project, pf = (icon, html, cls) => `<div class="pf ${cls||''}">${icon}<span>${html}</span></div>`;
  let h = `<span class="grab"></span><button type="button" class="pcl" aria-label="Schließen">${ic('x')}</button><h2 id="pop-t">${esc(g.title)}</h2>`;
  h += pf(ic('list'), `Projekt ${esc(p.name)}`);
  h += pf(g.done ? ic('check') : ic('circle'), g.done ? 'Erledigt' : 'Offen');
  if (g.due) h += pf(ic('clock'), `Fällig bis <b>${isoDate(g.due).toLocaleDateString('de-DE', { weekday: 'long', day: 'numeric', month: 'long' })}</b>`, !g.done && daysTo(g.due) <= 3 ? 'al' : '');
  if (READONLY) return h;
  h += `<form class="fdue" data-p="${esc(p.id)}" data-g="${esc(g.id)}"><label for="fdue-in">Fälligkeit</label><div><input id="fdue-in" type="date" name="due" value="${g.due || ''}">` +
    `<button type="submit" class="hb">Speichern</button>${g.due ? '<button type="button" class="hb fdue-clear">Entfernen</button>' : ''}</div></form>`;
  return h;
}
function popHtml(r) {
  if (r.kind === 'f') return focusPopHtml(r);
  const x = r.item, o = dayObj(r.day), pf = (icon, html, cls) => `<div class="pf ${cls||''}">${icon}<span>${html}</span></div>`;
  const dl = o.toLocaleDateString('de-DE', { weekday: 'long', day: 'numeric', month: 'long' });
  let h = `<span class="grab"></span><button type="button" class="pcl" aria-label="Schließen">${ic('x')}</button><h2 id="pop-t">${esc(x.title)}</h2>`;
  if (r.kind === 'a') {
    const span = x.from && x.to && x.from !== x.to ? ` · <b>${dm(x.from)}–${dm(x.to)}</b>` : '';
    h += pf(ic('clock'), `${dl} · <b>ganztägig</b>${span}`) + pf(`${dot(x)}`, `Kalender ${esc(x.calendar)}`);
  } else if (r.kind === 'e') {
    h += pf(ic('clock'), `${dl} · <b>${x.start}–${x.end}</b>`) + pf(`${dot(x)}`, `Kalender ${esc(x.calendar)}`);
  } else {
    h += pf(ic('clock'), `${dl} · <b>${x.due ? x.due + ' Uhr' : 'ohne Uhrzeit'}</b>`) + pf(ic('list'), `Liste ${esc(r.list)}`);
    if (x.recurring) h += pf(ic('repeat'), esc(x.recurring));
    if (x.overdue) h += pf(ic('alert'), `Überfällig ${esc(x.overdue)}`, 'al');
    if (x.done) h += pf(ic('check'), 'Erledigt');
  }
  if (r.kind === 'e' && x.recurring) h += pf(ic('repeat'), esc(x.recurring));
  if (x.location) h += pf(ic('pin'), esc(x.location));
  if (x.url) h += pf(ic('link'), `<a href="${esc(x.url)}" target="_blank" rel="noopener noreferrer">${esc(x.url.replace(/^https?:\/\//, ''))}</a>`);
  if (x.description) h += `<div class="pd">${esc(x.description)}</div>`;
  return h;
}
function place() {
  if (pop.hidden || !popA) return;
  if (isSheet()) { pop.style.left = pop.style.top = ''; return; }
  const r = popA.getBoundingClientRect(), vw = innerWidth, vh = innerHeight, w = pop.offsetWidth, h = pop.offsetHeight, g = 12, m = 12;
  let x = r.right + g, y;
  if (x + w > vw - m) x = r.left - g - w;
  if (x < m) { x = Math.max(m, Math.min(vw - w - m, r.left)); y = r.bottom + 8; if (y + h > vh - m) y = r.top - 8 - h; }
  else y = r.top - 10;
  y = Math.max(m, Math.min(y, vh - h - m));
  pop.style.left = x + 'px'; pop.style.top = y + 'px';
}
function closePop(ret) {
  if (pop.hidden) return;
  pop.hidden = true; popbg.hidden = true;
  if (popA) {
    popA.classList.remove('is-open');
    if (popBtn) { popBtn.setAttribute('aria-expanded', 'false'); if (ret && popBtn.isConnected) popBtn.focus(); }
  }
  popA = popBtn = null;
}
function openPop(k, a) {
  const r = REG[k]; if (!r) return;
  if (popA === a && popOpen()) { closePop(true); return; }
  closePop(false);
  popA = a; popBtn = a.querySelector('button.open'); a.classList.add('is-open');
  if (popBtn) popBtn.setAttribute('aria-expanded', 'true');
  pop.innerHTML = popHtml(r); pop.hidden = false; popbg.hidden = !isSheet();
  place(); pop.focus({ preventScroll: true });
}
document.addEventListener('click', e => {
  if (e.target.closest('.pcl')) { closePop(true); return; }
  if (pop.contains(e.target)) return;
  const a = e.target.closest('[data-k]');
  if (a && a.closest('#events,#todos,#focus') && !e.target.closest('.tog,.fadd')) openPop(a.dataset.k, a); else closePop(false);
});
document.addEventListener('keydown', e => {
  if (!popOpen()) return;
  if (e.key === 'Escape') { e.preventDefault(); e.stopImmediatePropagation(); closePop(true); }
  else if (e.key === 'Tab' && pop.contains(document.activeElement)) {
    const f = [...pop.querySelectorAll('button,a[href],input')], first = f[0], last = f[f.length - 1];
    if (e.shiftKey && (document.activeElement === pop || document.activeElement === first)) { e.preventDefault(); last.focus(); }
    else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
  }
});
pop.addEventListener('submit', e => {
  const f = e.target.closest('.fdue'); if (!f) return;
  e.preventDefault(); closePop(true); setDue(f.dataset.p, f.dataset.g, f.elements.due.value);
});
pop.addEventListener('click', e => {
  const c = e.target.closest('.fdue-clear'); if (!c) return;
  const f = c.closest('.fdue'); closePop(true); setDue(f.dataset.p, f.dataset.g, null);
});
addEventListener('resize', place);
addEventListener('scroll', () => { if (popOpen() && !isSheet()) closePop(false); });

/* layout modes: land (original columns), port (2 cols + bottom), phone (tabs) */
const $ = id => document.getElementById(id);
const pv = $('pv'), tp = $('tp'), mainEl = document.querySelector('main'), cols = mainEl.querySelectorAll('.col'), pair = mainEl.querySelector('.pair');
pv.setAttribute('aria-label', 'Tagesübersicht');
pv.innerHTML = '<div class="pL"></div><div class="pR"></div>';
const TABS = [['heute', 'Heute', 'today'], ['woche', 'Woche', 'week'], ['fokus', 'Fokus', 'target'], ['status', 'Status', 'pulse']];
const worst = (() => { const s = SYS.map(x => x.status); return s.includes('down') ? 'down' : (s.includes('warn') ? 'warn' : ''); })();
tp.innerHTML = TABS.map(t => `<section class="tabpanel" id="tp-${t[0]}" role="tabpanel" aria-labelledby="tab-${t[0]}" tabindex="-1" ${t[0] === 'heute' ? '' : 'hidden'}></section>`).join('') +
  `<nav class="tabs" role="tablist" aria-label="Bereiche">${TABS.map(t => `<button type="button" class="tab" role="tab" id="tab-${t[0]}" aria-controls="tp-${t[0]}" aria-selected="${t[0] === 'heute'}" tabindex="${t[0] === 'heute' ? 0 : -1}" data-tab="${t[0]}"><span class="ti2">${ic(t[2])}${t[0] === 'status' ? `<span class="tdot ${worst}" ${worst ? '' : 'hidden'}></span>` : ''}</span><span>${t[1]}</span>${t[0] === 'status' && worst ? `<span class="sr">${worst === 'down' ? 'Störung' : 'Hinweis'}</span>` : ''}</button>`).join('')}</nav>`;
const scrollPos = {}; let curTab = 'heute', mode = '';
function showTab(n, focus) {
  if (!TABS.some(t => t[0] === n)) n = 'heute';
  const old = $('tp-' + curTab); scrollPos[curTab] = old.scrollTop;
  closePop(false);
  TABS.forEach(t => {
    const on = t[0] === n, b = $('tab-' + t[0]), p = $('tp-' + t[0]);
    b.setAttribute('aria-selected', on); b.tabIndex = on ? 0 : -1; p.hidden = !on;
  });
  curTab = n; $('tp-' + n).scrollTop = scrollPos[n] || 0;
  if (focus) $('tab-' + n).focus();
}
tp.addEventListener('click', e => { const b = e.target.closest('.tab'); if (b) showTab(b.dataset.tab); });
tp.addEventListener('keydown', e => {
  const b = e.target.closest('.tab'); if (!b) return;
  const i = TABS.findIndex(t => t[0] === b.dataset.tab), k = e.key;
  const n = TABS.length, j = k === 'ArrowRight' ? (i + 1) % n : k === 'ArrowLeft' ? (i + n - 1) % n : k === 'Home' ? 0 : k === 'End' ? n - 1 : -1;
  if (j >= 0) { e.preventDefault(); showTab(TABS[j][0], true); }
});
function arrange() {
  // tabs on phones and touch tablets (also landscape); PC screens and the wall keep the full overview
  const tablet = innerWidth < 1400 && matchMedia('(pointer: coarse)').matches;
  const m = innerWidth < 700 || tablet ? 'phone' : (innerHeight >= innerWidth ? 'port' : (innerWidth >= 1100 ? 'land' : 'base'));
  if (m === mode) return;
  mode = m; document.documentElement.dataset.mode = m; document.documentElement.toggleAttribute('data-compact', m === 'port' || m === 'phone');
  const g = id => $(id), put = (el, ids) => el.append(...ids.map(g).filter(Boolean));
  if (m === 'port') { put(pv.children[0], ['clock', 'events', 'todos']); put(pv.children[1], ['weather', 'outlook', 'focus', 'bdays']); put(pv, ['load', 'sys']); }
  else if (m === 'phone') { put($('tp-heute'), ['clock', 'nodata', 'weather', 'events', 'todos']); put($('tp-woche'), ['load', 'outlook', 'bdays']); put($('tp-fokus'), ['focus']); put($('tp-status'), ['wxd', 'sys']); $('tp-' + curTab).scrollTop = scrollPos[curTab] || 0; }
  else { put(cols[0], ['clock', 'events', 'sys']); put(cols[2], ['weather', 'outlook', 'bdays']); put(pair, ['load', 'focus']); cols[1].prepend(g('todos')); }
  if (m !== 'phone' && g('nodata')) document.body.append(g('nodata'));
  pv.hidden = m !== 'port'; tp.hidden = m !== 'phone'; $('wxd').hidden = m !== 'phone' || !W.weather;
}
arrange();
addEventListener('resize', arrange);
showTab(((location.search.match(/[?&]tab=(heute|woche|fokus|status)/) || [])[1]) || 'heute');

/* day navigation */
(function(){
  const N = DAYS.length, root = document.documentElement;
  const q = +((location.search.match(/[?&]day=(\d+)/) || [])[1] || 0);
  let sel = -1, timer = 0, ft = 0;
  const live = document.getElementById('live'), upn = document.getElementById('upn'), dtx = document.getElementById('dtx');
  const longDate = o => o.toLocaleDateString('de-DE',{weekday:'long',day:'numeric',month:'long'});
  function go(i, announce) {
    i = Math.max(0, Math.min(N - 1, i));
    if (i === sel) { arm(); return; }
    sel = i;
    const o = dayObj(i), D = dayData(i), today = i === 0;
    dtx.textContent = shortDate(o);
    const nTodo = openTodos(D.lists);
    upn.innerHTML = today
      ? (nextEv ? `<span class="dot"></span><span>In <b>${inTime(diff)}</b>: ${nextEv.title ? esc(nextEv.title) : 'Privater Termin'}</span>` : '')
      : `<span>${D.events.length} ${D.events.length === 1 ? 'Termin' : 'Termine'} · ${nTodo} TODOs</span>`;
    document.querySelector('.hb').hidden = today;
    document.querySelectorAll('.nb').forEach(b => b.setAttribute('aria-disabled', (+b.dataset.d < 0 ? i === 0 : i === N - 1)));
    closePop(false);
    renderEvents(i); renderTodos(i);
    document.getElementById('events').setAttribute('aria-label', today ? 'Termine' : 'Termine ' + longDate(o));
    document.getElementById('todos').setAttribute('aria-label', today ? 'Aufgaben' : 'Aufgaben ' + longDate(o));
    document.querySelectorAll('[data-i]').forEach(b => {
      const on = +b.dataset.i === i;
      b.setAttribute('aria-pressed', on);
      (b.closest('.ld,.lc') || b.closest('.og')).classList.toggle('sel', on && !today);
    });
    LD.sum(i);
    root.classList.toggle('browsing', !today);
    if (announce) {
      live.textContent = '';
      clearTimeout(ft);
      ft = setTimeout(() => { live.textContent = (today ? 'Heute, ' : '') + longDate(o) + ': ' + D.events.length + ' Termine, ' + nTodo + ' TODOs'; }, 50);
    }
    arm();
  }
  function arm() { clearTimeout(timer); if (sel > 0) timer = setTimeout(() => go(0, true), 60000); }
  document.addEventListener('click', e => {
    const n = e.target.closest('.nb'), g = e.target.closest('[data-go]'), s = e.target.closest('[data-i]');
    if (n) { if (n.getAttribute('aria-disabled') !== 'true') go(sel + +n.dataset.d, true); }
    else if (g) { const f = g.classList.contains('hb'); go(+g.dataset.go, true); if (f) { const t = [...document.querySelectorAll('[data-i="0"].ldb,[data-i="0"].lcb')].find(x => x.offsetParent); t && t.focus(); } }
    else if (s) { go(+s.dataset.i, true); if (document.documentElement.dataset.mode === 'phone' && s.closest('#tp-woche')) showTab('heute'); }
  });
  document.addEventListener('keydown', e => {
    arm();
    if (e.altKey || e.ctrlKey || e.metaKey || /^(INPUT|TEXTAREA|SELECT)$/.test(e.target.tagName) || e.target.closest('[role=tab]')) return;
    if (e.key === 'ArrowLeft' && sel > 0) { e.preventDefault(); go(sel - 1, true); }
    else if (e.key === 'ArrowRight' && sel < N - 1) { e.preventDefault(); go(sel + 1, true); }
    else if ((e.key === 'Escape' || e.key === 'Home') && sel > 0) { e.preventDefault(); go(0, true); }
  });
  ['pointerdown','wheel','touchstart'].forEach(t => document.addEventListener(t, arm, {passive:true}));
  let sx = 0, sy = 0;
  ['events','todos'].forEach(id => {
    const el = document.getElementById(id);
    el.addEventListener('touchstart', e => { sx = e.touches[0].clientX; sy = e.touches[0].clientY; }, {passive:true});
    el.addEventListener('touchend', e => {
      const t = e.changedTouches[0], dx = t.clientX - sx, dy = t.clientY - sy;
      if (Math.abs(dx) > 50 && Math.abs(dx) > Math.abs(dy) * 1.5) go(sel + (dx < 0 ? 1 : -1), true);
    }, {passive:true});
  });
  go(Math.min(q, N - 1), false);
  const dq = (location.search.match(/[?&]detail=([^&]+)/) || [])[1];
  if (dq) {
    const key = decodeURIComponent(dq), k = Object.keys(REG).find(x => x === key || REG[x].item.id === key);
    const a = k && document.querySelector(`[data-k="${k}"]`);
    if (a) { openPop(k, a); if (document.fonts) document.fonts.ready.then(place); }
  }
})();
}
