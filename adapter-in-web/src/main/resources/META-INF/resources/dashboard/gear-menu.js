/* Gear menu of the page header (tags/gear-menu.html), the same on the dashboard and on all other pages: opens on click or arrow key,
   arrow keys/Home/End move through all entries (including the icon row), Escape and a click outside close it.
   Light/dark switches right away (via window.__setTheme from /dashboard/theme.js), the language toggle sets the cookie and reloads. */
(function () {
  var MOVE = /^(ArrowDown|ArrowUp|ArrowLeft|ArrowRight|Home|End)$/;

  function init(root) {
    var btn = root.querySelector('.gm-btn'), panel = root.querySelector('.gm-panel');
    if (!btn || !panel || root.hasAttribute('data-ready')) return;
    root.setAttribute('data-ready', '');
    var items = function () { return Array.prototype.slice.call(panel.querySelectorAll('[role=menuitem]')); };
    var isOpen = function () { return !panel.hidden; };
    function show(last) {
      panel.hidden = false;
      btn.setAttribute('aria-expanded', 'true');
      var it = items();
      it[last ? it.length - 1 : 0].focus();
    }
    function hide(back) {
      if (!isOpen()) return;
      panel.hidden = true;
      btn.setAttribute('aria-expanded', 'false');
      if (back) btn.focus();
    }

    btn.addEventListener('click', function () { if (isOpen()) hide(false); else show(false); });
    root.addEventListener('keydown', function (e) {
      var k = e.key;
      if (e.target === btn && !isOpen()) {
        if (k === 'ArrowDown' || k === 'ArrowUp') { e.preventDefault(); e.stopPropagation(); show(k === 'ArrowUp'); }
        return;
      }
      if (!isOpen()) return;
      var it = items(), i = it.indexOf(document.activeElement), n = it.length;
      if (k === 'Escape') { e.preventDefault(); e.stopPropagation(); hide(true); }
      else if (k === 'Tab') hide(false);
      else if (i >= 0 && MOVE.test(k)) {
        e.preventDefault(); e.stopPropagation();
        var next = k === 'ArrowDown' || k === 'ArrowRight';
        it[k === 'Home' ? 0 : k === 'End' ? n - 1 : (i + (next ? 1 : n - 1)) % n].focus();
      }
    });
    document.addEventListener('click', function (e) { if (!root.contains(e.target)) hide(false); });

    var theme = root.querySelector('.gm-theme');
    if (theme) theme.addEventListener('click', function () {
      var d = document.documentElement, next = d.getAttribute('data-theme') === 'dark' ? 'light' : 'dark';
      if (window.__setTheme) window.__setTheme(next); else d.setAttribute('data-theme', next);
    });
    var lang = root.querySelector('.gm-lang');
    if (lang) lang.dataset.lang = /(?:^|; )lang=xx(?:;|$)/.test(document.cookie) ? 'xx' : 'de';
    if (lang) lang.addEventListener('click', function () {
      var next = /(?:^|; )lang=xx(?:;|$)/.test(document.cookie) ? 'de' : 'xx';
      document.cookie = 'lang=' + next + '; path=/; max-age=' + (60 * 60 * 24 * 365) + '; samesite=lax';
      window.location.reload();
    });

    var path = window.location.pathname;
    panel.querySelectorAll('a[href]').forEach(function (a) { if (a.getAttribute('href') === path) a.setAttribute('aria-current', 'page'); });
  }

  function initAll() { document.querySelectorAll('.gm').forEach(init); }
  // pages that insert the menu later (the dashboard builds its header after loading its data) call this once it is in the DOM
  window.initGearMenus = initAll;
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', initAll); else initAll();
})();
