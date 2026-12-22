(function () {
  var today = new Date(), selected = 0, start = new Date(today.getFullYear(), today.getMonth(), today.getDate());
  var end = new Date(start); end.setDate(end.getDate() + 28);
  var iso = function (d) { return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0'); };
  document.getElementById('date').textContent = start.toLocaleDateString('de-DE', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
  var saved; try { saved = localStorage.getItem('wall-theme'); } catch (e) {}
  var applyTheme = function (v) { document.documentElement.dataset.theme = v; try { localStorage.setItem('wall-theme', v); } catch (e) {} };
  applyTheme(saved || (matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'dark'));
  document.getElementById('theme').onclick = function () { applyTheme(document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark'); };
  var selectedDate = iso(start);
  fetch('/api/dashboard?from=' + iso(start) + '&to=' + iso(end)).then(function (r) { if (!r.ok) throw new Error(); return r.json(); }).then(function (data) {
    var days = document.getElementById('days'), loads = document.getElementById('loads');
    data.days.forEach(function (day, index) {
      var b = document.createElement('button'); b.textContent = new Date(day.date + 'T12:00:00').toLocaleDateString('de-DE', { weekday: 'short', day: 'numeric' }); b.className = index === 0 ? 'sel' : ''; b.onclick = function () { select(index); }; days.appendChild(b);
      var load = document.createElement('button'); load.textContent = (data.load[index].events + data.load[index].todos) + ' · ' + b.textContent; load.onclick = function () { select(index); }; loads.appendChild(load);
    });
    function select(index) { selected = index; selectedDate = data.days[index].date; Array.from(days.children).forEach(function (x, i) { x.classList.toggle('sel', i === index); }); render(data.days[index]); }
    function render(day) {
      document.getElementById('date').textContent = new Date(day.date + 'T12:00:00').toLocaleDateString('de-DE', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
      var events = document.getElementById('events'); events.replaceChildren(); day.events.forEach(function (event) { var p = document.createElement('p'); p.className = 'row'; p.textContent = event.start + '–' + event.end + '  ' + (event.private ? '🔒' : event.title) + ' · ' + event.calendar; events.appendChild(p); });
      var todos = document.getElementById('todos'); todos.replaceChildren(); day.todoLists.forEach(function (list) { var h = document.createElement('h3'); h.textContent = list.name + (list.collapsed ? ' (' + list.todos.length + ')' : ''); todos.appendChild(h); if (!list.collapsed) list.todos.forEach(function (todo) { var p = document.createElement('p'); p.className = 'row todo' + (todo.done ? ' done' : ''); p.textContent = (todo.due || '') + ' ' + (todo.private ? '🔒' : todo.title); todos.appendChild(p); }); });
    }
    render(data.days[0]);
    document.addEventListener('keydown', function (e) { if (e.key === 'ArrowLeft') select(Math.max(0, selected - 1)); if (e.key === 'ArrowRight') select(Math.min(28, selected + 1)); });
    var timer; document.addEventListener('click', function () { clearTimeout(timer); timer = setTimeout(function () { select(0); }, 60000); });
  }).catch(function () { document.getElementById('events').textContent = 'Dashboard-Daten konnten nicht geladen werden.'; });
  document.querySelectorAll('.bottom button').forEach(function (button) { button.onclick = function () { document.getElementById('grid').dataset.tab = button.dataset.tab; }; });
}());
