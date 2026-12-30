// Planning page (/ui/me/planning): stages, project tree with goals and the rhythm on one page. Changes go to the existing endpoints, which
// answer with { ok, message }; after a successful change the page content is reloaded from /ui/me/planning/body, keeping the open/collapsed state.
(function () {
  const body = document.body, D = body.dataset;
  const csrf = (document.querySelector('meta[name="csrf-token"]') || {}).content || '';
  const content = document.getElementById('plan-body'), msg = document.getElementById('plan-msg');
  const collapsed = new Set(), openGoals = new Set();
  let showArchived = false, msgTimer = null;
  // loading.js: top bar while a request runs (no-op if it is missing)
  const track = p => (window.fwLoading ? window.fwLoading.track(p) : p);

  function message(ok, text) {
    clearTimeout(msgTimer);
    msg.textContent = text; msg.hidden = false;
    msg.className = 'plan-msg ' + (ok ? 'ok' : 'err');
    msg.setAttribute('data-testid', ok ? 'success-message' : 'error-message');
    msgTimer = setTimeout(() => { msg.hidden = true; }, 5000);
  }

  async function send(method, url, data) {
    const options = { method, headers: { 'X-CSRF-Token': csrf }, credentials: 'same-origin' };
    if (data) {
      options.headers['Content-Type'] = 'application/x-www-form-urlencoded';
      options.body = new URLSearchParams(data).toString();
    }
    try {
      return await track(fetch(url, options).then(r => r.json()));
    } catch (e) {
      return { ok: false, message: D.networkError };
    }
  }

  // Rows are a flat, depth-ordered list: descendants of a row directly follow it with a greater depth.
  function applyTree() {
    const archivedToggle = document.getElementById('showArchivedProjects');
    if (archivedToggle) archivedToggle.checked = showArchived;
    const rows = [...document.querySelectorAll('#project-tree > li[data-project-id]')];
    let hiddenBelow = null;
    rows.forEach((row, i) => {
      const depth = +row.dataset.depth, id = row.dataset.projectId;
      if (hiddenBelow !== null && depth <= hiddenBelow) hiddenBelow = null;
      row.hidden = hiddenBelow !== null || (row.classList.contains('archived') && !showArchived);
      const next = rows[i + 1], hasChildren = !!next && +next.dataset.depth > depth, isCollapsed = hasChildren && collapsed.has(id);
      const toggle = row.querySelector('.project-collapse-toggle');
      toggle.hidden = !hasChildren;
      toggle.setAttribute('aria-expanded', String(!isCollapsed));
      toggle.title = isCollapsed ? D.expand : D.collapse;
      toggle.setAttribute('aria-label', toggle.title);
      if (isCollapsed && hiddenBelow === null) hiddenBelow = depth;
      const goals = row.querySelector('.goals'), goalsToggle = row.querySelector('.project-goals-toggle'), open = openGoals.has(id);
      goals.hidden = !open;
      goalsToggle.setAttribute('aria-expanded', String(open));
    });
    const unit = document.getElementById('planningUnit');
    if (unit) {
      document.getElementById('planningStartDayGroup').hidden = unit.value !== 'WEEKS';
      document.getElementById('planningStartDateGroup').hidden = unit.value === 'WEEKS';
    }
  }

  async function refresh() {
    content.setAttribute('aria-busy', 'true');
    try {
      const html = await track(fetch('/ui/me/planning/body', { cache: 'no-store', credentials: 'same-origin' }).then(r => {
        if (!r.ok) throw new Error('HTTP ' + r.status);
        return r.text();
      }));
      content.innerHTML = html;
      applyTree();
      // restart the fade-in of the replaced content (base.css .fw-fresh)
      content.classList.remove('fw-fresh');
      void content.offsetWidth;
      content.classList.add('fw-fresh');
      return true;
    } catch (e) {
      message(false, D.refreshError);
      return false;
    } finally {
      content.setAttribute('aria-busy', 'false');
    }
  }

  async function handle(result, dialog) {
    if (result.ok) {
      if (dialog) dialog.close();
      if (!await refresh()) return;
    }
    message(result.ok, result.message);
  }

  const projectUrl = id => '/ui/me/projects/' + encodeURIComponent(id);
  const goalUrl = el => projectUrl(el.dataset.projectId) + '/goals/' + encodeURIComponent(el.dataset.goalId);
  const stageUrl = el => '/ui/me/stages/' + encodeURIComponent(el.dataset.stageStart);

  // dialogs
  const nameDialog = document.getElementById('projectNameDialog'), nameInput = document.getElementById('projectName');
  const moveDialog = document.getElementById('moveProjectDialog'), moveSelect = document.getElementById('moveProjectParent');
  const goalDialog = document.getElementById('editGoalDialog'), deleteDialog = document.getElementById('deleteProjectDialog');
  let nameAction = null, moveId = null, goalToEdit = null, deleteId = null;
  document.querySelectorAll('dialog').forEach(d => d.addEventListener('click', e => {
    if (e.target === d || e.target.closest('.dlg-cancel')) d.close();
  }));

  function openName(trigger) {
    const title = document.getElementById('projectNameDialogTitle');
    if (trigger.dataset.mode === 'rename') {
      title.textContent = D.renameProject;
      nameInput.value = trigger.dataset.projectName || '';
      nameAction = { method: 'POST', url: projectUrl(trigger.dataset.projectId) + '/name', data: {} };
    } else {
      const parentId = trigger.dataset.parentId;
      title.textContent = parentId ? D.newSubProject + ' ' + trigger.dataset.parentPath : D.newProject;
      nameInput.value = '';
      nameAction = { method: 'PUT', url: '/ui/me/projects', data: { parentId: parentId || '' } };
    }
    nameDialog.showModal(); nameInput.focus();
  }
  document.getElementById('projectNameForm').addEventListener('submit', async e => {
    e.preventDefault();
    await handle(await send(nameAction.method, nameAction.url, Object.assign({ name: nameInput.value }, nameAction.data)), nameDialog);
  });

  function openMove(trigger) {
    moveId = trigger.dataset.projectId;
    document.getElementById('moveProjectName').textContent = trigger.dataset.projectName;
    const excluded = (trigger.dataset.excludedParentIds || '').split(',');
    moveSelect.innerHTML = '';
    const root = document.createElement('option');
    root.value = ''; root.textContent = D.rootLevel;
    moveSelect.appendChild(root);
    document.getElementById('project-parent-options').content.querySelectorAll('option').forEach(o => {
      if (!excluded.includes(o.value)) moveSelect.appendChild(o.cloneNode(true));
    });
    moveSelect.value = trigger.dataset.parentId || '';
    moveDialog.showModal();
  }
  document.getElementById('moveProjectForm').addEventListener('submit', async e => {
    e.preventDefault();
    await handle(await send('POST', projectUrl(moveId) + '/parent', { parentId: moveSelect.value }), moveDialog);
  });

  function openGoal(trigger) {
    goalToEdit = trigger;
    document.getElementById('editGoalText').value = trigger.dataset.goalText || '';
    document.getElementById('editGoalDueDate').value = trigger.dataset.goalDue || '';
    goalDialog.showModal();
  }
  document.getElementById('editGoalForm').addEventListener('submit', async e => {
    e.preventDefault();
    await handle(await send('POST', goalUrl(goalToEdit), new FormData(e.target)), goalDialog);
  });

  function openDelete(trigger) {
    deleteId = trigger.dataset.projectId;
    document.getElementById('deleteProjectName').textContent = trigger.dataset.projectName;
    const size = parseInt(trigger.dataset.subtreeSize || '0', 10);
    document.getElementById('deleteProjectSubtreeSize').textContent = size;
    document.getElementById('deleteProjectSubtreeWarning').hidden = size === 0;
    deleteDialog.showModal();
  }
  document.getElementById('deleteProjectForm').addEventListener('submit', async e => {
    e.preventDefault();
    await handle(await send('DELETE', projectUrl(deleteId)), deleteDialog);
  });

  // page content (replaced on refresh, so all handlers are delegated)
  content.addEventListener('click', async e => {
    const t = e.target.closest('button');
    if (!t) return;
    if (t.classList.contains('project-collapse-toggle')) {
      const id = t.dataset.projectId;
      if (!collapsed.delete(id)) collapsed.add(id);
      applyTree();
    } else if (t.classList.contains('project-goals-toggle')) {
      const id = t.dataset.projectId;
      if (!openGoals.delete(id)) openGoals.add(id);
      applyTree();
    } else if (t.classList.contains('project-name-open')) openName(t);
    else if (t.classList.contains('project-move-open')) openMove(t);
    else if (t.classList.contains('project-delete-open')) openDelete(t);
    else if (t.classList.contains('goal-edit-open')) openGoal(t);
    else if (t.classList.contains('project-status-button')) await handle(await send('POST', projectUrl(t.dataset.projectId) + '/status', { status: t.dataset.status }));
    else if (t.classList.contains('goal-delete-button')) await handle(await send('DELETE', goalUrl(t)));
    else if (t.classList.contains('stage-remove-project')) await handle(await send('DELETE', stageUrl(t) + '/projects/' + encodeURIComponent(t.dataset.projectId)));
    else if (t.classList.contains('stage-remove-goal')) {
      await handle(await send('DELETE', stageUrl(t) + '/projects/' + encodeURIComponent(t.dataset.projectId) + '/goals/' + encodeURIComponent(t.dataset.goalId)));
    }
  });

  content.addEventListener('change', async e => {
    const t = e.target;
    if (t.id === 'showArchivedProjects') { showArchived = t.checked; applyTree(); }
    else if (t.id === 'planningUnit') applyTree();
    else if (t.classList.contains('goal-status-toggle')) await handle(await send('POST', goalUrl(t) + '/status', { status: t.checked ? 'DONE' : 'OPEN' }));
    else if (t.classList.contains('stage-goal-suggestion') && t.value) { t.form.querySelector('[name=text]').value = t.value; t.value = ''; }
  });

  content.addEventListener('submit', async e => {
    const f = e.target;
    e.preventDefault();
    if (f.id === 'planningForm') await handle(await send('POST', '/ui/me/stages/rhythm', new FormData(f)));
    else if (f.classList.contains('add-goal-form')) {
      openGoals.add(f.dataset.projectId);
      await handle(await send('PUT', projectUrl(f.dataset.projectId) + '/goals', new FormData(f)));
    } else if (f.classList.contains('stage-add-project')) await handle(await send('PUT', stageUrl(f) + '/projects', new FormData(f)));
    else if (f.classList.contains('stage-add-goal')) await handle(await send('PUT', stageUrl(f) + '/projects/' + encodeURIComponent(f.dataset.projectId) + '/goals', new FormData(f)));
  });

  applyTree();
}());
