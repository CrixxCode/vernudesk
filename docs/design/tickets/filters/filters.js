/*
 * VernuDesk — inbox filters and pagination prototype (VD-S2-07).
 * Three directions over the same data and the same rules as the API:
 *   status  OPEN (New + In progress) | NEW | IN_PROGRESS | RESOLVED | CLOSED | ALL
 *   assignee ANYONE | ME | UNASSIGNED (staff only)
 *   q        case-insensitive match on the subject
 *   page     25 per page, newest first, with the total.
 * Staff start on Open; customers always see their own requests and start on All.
 * Sample data only; nothing talks to the API.
 */
(function () {
  'use strict';

  const ICONS = {
    home: '<path d="M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8"/><path d="M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>',
    inbox: '<polyline points="22 12 16 12 14 15 10 15 8 12 2 12"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/>',
    ticket: '<path d="M2 9a3 3 0 0 1 0 6v2a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-2a3 3 0 0 1 0-6V7a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z"/><path d="M13 5v2"/><path d="M13 17v2"/><path d="M13 11v2"/>',
    users: '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
    mailplus: '<path d="M22 13V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v12c0 1.1.9 2 2 2h8"/><path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7"/><path d="M19 16v6"/><path d="M16 19h6"/>',
    sparkles: '<path d="M9.937 15.5A2 2 0 0 0 8.5 14.063l-6.135-1.582a.5.5 0 0 1 0-.962L8.5 9.936A2 2 0 0 0 9.937 8.5l1.582-6.135a.5.5 0 0 1 .963 0L14.063 8.5A2 2 0 0 0 15.5 9.937l6.135 1.581a.5.5 0 0 1 0 .964L15.5 14.063a2 2 0 0 0-1.437 1.437l-1.582 6.135a.5.5 0 0 1-.963 0z"/><path d="M20 3v4"/><path d="M22 5h-4"/>',
    plus: '<path d="M5 12h14"/><path d="M12 5v14"/>',
    panel: '<rect width="18" height="18" x="3" y="3" rx="2"/><path d="M9 3v18"/>',
    updown: '<path d="m7 15 5 5 5-5"/><path d="m7 9 5-5 5 5"/>',
    check: '<path d="M20 6 9 17l-5-5"/>',
    sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2"/><path d="M12 20v2"/><path d="m4.93 4.93 1.41 1.41"/><path d="m17.66 17.66 1.41 1.41"/><path d="M2 12h2"/><path d="M20 12h2"/><path d="m6.34 17.66-1.41 1.41"/><path d="m19.07 4.93-1.41 1.41"/>',
    moon: '<path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"/>',
    x: '<path d="M18 6 6 18"/><path d="m6 6 12 12"/>',
    menu: '<line x1="4" x2="20" y1="12" y2="12"/><line x1="4" x2="20" y1="6" y2="6"/><line x1="4" x2="20" y1="18" y2="18"/>',
    search: '<circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/>',
    down: '<path d="m6 9 6 6 6-6"/>',
    prev: '<path d="m15 18-6-6 6-6"/>',
    next: '<path d="m9 18 6-6-6-6"/>',
    filter: '<path d="M3 6h18"/><path d="M7 12h10"/><path d="M10 18h4"/>',
  };
  const SYMBOL =
    '<svg viewBox="8 12 96 72" aria-hidden="true" focusable="false"><path d="M8 14 H39 L73 66 L62 84 H52 Z" fill="#6D5CE7"/><path d="M78 12 H104 L77 55 L63 34 Z" fill="#A99AFB"/></svg>';
  const icon = (name, size) =>
    `<svg width="${size || 18}" height="${size || 18}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">${ICONS[name]}</svg>`;
  const esc = (v) => String(v).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);

  // ---- Rules (same values as the API) ----
  const PAGE_SIZE = 25;
  const STATUS = {
    NEW: ['New', 'tone-info'],
    IN_PROGRESS: ['In progress', 'tone-warning'],
    RESOLVED: ['Resolved', 'tone-success'],
    CLOSED: ['Closed', 'tone-neutral'],
  };
  const STATUS_FILTERS = [
    { id: 'OPEN', label: 'Open', hint: 'New and in progress', set: ['NEW', 'IN_PROGRESS'] },
    { id: 'NEW', label: 'New', set: ['NEW'] },
    { id: 'IN_PROGRESS', label: 'In progress', set: ['IN_PROGRESS'] },
    { id: 'RESOLVED', label: 'Resolved', set: ['RESOLVED'] },
    { id: 'CLOSED', label: 'Closed', set: ['CLOSED'] },
    { id: 'ALL', label: 'All', hint: 'Any status', set: ['NEW', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'] },
  ];
  const ASSIGNEE_FILTERS = [
    { id: 'ANYONE', label: 'Anyone', short: 'Anyone' },
    { id: 'ME', label: 'Assigned to me', short: 'Me' },
    { id: 'UNASSIGNED', label: 'Unassigned', short: 'Unassigned' },
  ];
  const PRIORITY = { LOW: ['Low', 1, 'tone-neutral'], MEDIUM: ['Medium', 2, 'tone-warning'], HIGH: ['High', 3, 'tone-danger'] };

  // ---- Sample data: 64 tickets, newest first ----
  const AGENT = 'Ana Torres';
  const CUSTOMER = 'Lucía Gómez';
  const SUBJECTS = [
    'Cannot download the March invoice as PDF', 'Password reset email never arrives', 'Export to CSV drops the last column',
    'Two-factor code rejected after phone change', 'Invoice shows the wrong VAT number', 'Dashboard is blank in Safari',
    'Add a second billing contact', 'Webhook retries flood our endpoint', 'User_import fails with a 500 error',
    'Upgrade plan but keep the 100% discount', 'Attachments over 5 MB are rejected', 'Change the company name on receipts',
    'Search results miss archived projects', 'SSO login loops back to the start page', 'Report totals differ from the PDF',
    'Mobile app crashes when opening a ticket', 'Cancel the trial before it renews', 'Scheduled report arrives twice',
    'Need an audit log for last month', 'Time zone wrong on exported dates', 'Remove a former employee’s access',
  ];
  const REQUESTERS = [CUSTOMER, 'Pablo Serra', 'Irene Molina', CUSTOMER, 'Tomás Rey', 'Nuria Pons', CUSTOMER];
  const ASSIGNEES = [AGENT, 'Diego Ruiz', null, 'Marta Vidal', AGENT, null, 'Diego Ruiz'];
  const STATUSES = ['NEW', 'IN_PROGRESS', 'NEW', 'IN_PROGRESS', 'RESOLVED', 'CLOSED', 'IN_PROGRESS', 'RESOLVED', 'NEW', 'CLOSED'];
  const PRIOS = ['MEDIUM', 'HIGH', 'LOW', 'MEDIUM', 'LOW', 'HIGH', 'MEDIUM'];
  function when(i) {
    if (i < 3) return `${(i + 1) * 12} min ago`;
    if (i < 10) return `${i - 1} h ago`;
    if (i < 14) return 'Yesterday';
    const day = 20 - Math.floor((i - 14) / 3);
    return day > 0 ? `Dec ${day}` : `Nov ${30 + day}`;
  }
  const TICKETS = Array.from({ length: 64 }, (_, i) => {
    const status = STATUSES[i % STATUSES.length];
    return {
      id: 1064 - i,
      subject: SUBJECTS[(i * 5) % SUBJECTS.length],
      requester: REQUESTERS[i % REQUESTERS.length],
      status,
      priority: PRIOS[i % PRIOS.length],
      assignee: status === 'NEW' && i % 2 === 0 ? null : ASSIGNEES[i % ASSIGNEES.length],
      updated: when(i),
    };
  });

  // ---- State ----
  const saved = (() => { try { return JSON.parse(sessionStorage.getItem('vd-filters-proto') || '{}'); } catch { return {}; } })();
  const state = {
    dir: saved.dir || 'A',
    role: saved.role || 'agent',
    data: 'sample',
    theme: saved.theme || 'light',
    status: null, assignee: 'ANYONE', q: '', page: 0,
    collapsed: false,
  };
  const staff = () => state.role === 'agent';
  const defaultStatus = () => (staff() ? 'OPEN' : 'ALL');
  function resetFilters() { state.status = defaultStatus(); state.assignee = 'ANYONE'; state.q = ''; state.page = 0; }
  resetFilters();
  const isDefault = () => state.status === defaultStatus() && state.assignee === 'ANYONE' && !state.q;
  const persist = () => sessionStorage.setItem('vd-filters-proto', JSON.stringify({ dir: state.dir, role: state.role, theme: state.theme }));

  function query() {
    if (state.data === 'none') return [];
    const statuses = STATUS_FILTERS.find((s) => s.id === state.status).set;
    const q = state.q.trim().toLowerCase();
    return TICKETS.filter((t) =>
      (staff() || t.requester === CUSTOMER) &&
      statuses.includes(t.status) &&
      (!staff() || state.assignee === 'ANYONE' || (state.assignee === 'ME' ? t.assignee === AGENT : t.assignee === null)) &&
      (!q || t.subject.toLowerCase().includes(q)));
  }
  const openCount = () => (state.data === 'none' ? 0 : TICKETS.filter((t) => t.status === 'NEW' || t.status === 'IN_PROGRESS').length);

  // ---- Small renderers ----
  const initials = (name) => name.split(/\s+/).map((p) => p[0]).slice(0, 2).join('');
  const person = (name) => `<span class="person"><span class="avatar">${esc(initials(name))}</span>${esc(name)}${name === AGENT ? '<span class="you">You</span>' : ''}</span>`;
  const badge = (s) => `<span class="badge ${STATUS[s][1]}">${STATUS[s][0]}</span>`;
  function priority(p) {
    const [label, level, tone] = PRIORITY[p];
    const bars = [0, 1, 2].map((i) => `<rect x="${i * 5}" y="${8 - i * 3}" width="3" height="${4 + i * 3}" rx="1" ${i < level ? '' : 'opacity=".25"'}/>`).join('');
    return `<span class="prio ${tone}"><svg width="13" height="12" viewBox="0 0 13 12" fill="currentColor" aria-hidden="true">${bars}</svg>${label}</span>`;
  }
  function highlight(subject) {
    const q = state.q.trim();
    if (!q) return esc(subject);
    const at = subject.toLowerCase().indexOf(q.toLowerCase());
    if (at < 0) return esc(subject);
    return `${esc(subject.slice(0, at))}<mark class="match">${esc(subject.slice(at, at + q.length))}</mark>${esc(subject.slice(at + q.length))}`;
  }
  const statusLabel = (id) => STATUS_FILTERS.find((s) => s.id === id).label;
  const assigneeLabel = (id) => ASSIGNEE_FILTERS.find((a) => a.id === id);

  // ---- Shell ----
  function shell() {
    return `<div class="shell">
      <aside class="side" id="sidebar" aria-label="Sidebar"><div class="side-inner">
        <div class="brand">${SYMBOL}<span class="brand-name">VernuDesk</span></div>
        <nav class="side-nav" data-slot="nav" aria-label="Organization navigation"></nav>
        <div class="side-foot"><span class="user-btn" style="cursor:default"><span class="avatar" data-slot="me-initials"></span><span class="user-text" data-slot="me-name"></span></span></div>
        <div class="org"><span class="org-btn" style="cursor:default"><span class="org-tile">NT</span><span class="org-text"><span>Northwind Traders</span><small data-slot="role"></small></span></span></div>
      </div></aside>
      <div class="scrim" data-action="nav" aria-hidden="true"></div>
      <div class="stage">
        <section class="canvas" aria-label="Workspace">
          <header class="top">
            <button class="icon-btn desktop-only" type="button" data-action="collapse" aria-controls="sidebar" aria-label="Toggle sidebar">${icon('panel', 18)}</button>
            <button class="icon-btn only-mobile" type="button" data-action="nav" aria-controls="sidebar" aria-expanded="false" aria-label="Open navigation">${icon('menu', 20)}</button>
            <div class="crumbs"><span class="when-collapsed">Northwind Traders</span><span class="sep when-collapsed" aria-hidden="true">/</span><strong data-slot="crumb"></strong></div>
            <div class="top-actions">
              <button class="btn btn-ghost" type="button" aria-label="Ask the assistant">${icon('sparkles', 16)}<span class="hide-sm">Ask</span><kbd>J</kbd></button>
              <button class="btn btn-primary" type="button">${icon('plus', 16)}<span data-slot="new-label"></span></button>
            </div>
          </header>
          <main class="content" id="main"><div class="page" data-slot="page"></div></main>
        </section>
      </div>
    </div>
    <p class="sr-only" role="status" aria-live="polite" data-slot="live"></p>
    <div class="proto" role="toolbar" aria-label="Prototype controls">
      <span class="proto-title">VD-S2-07</span>
      ${['A', 'B', 'C'].map((d) => `<button class="opt" type="button" data-proto="dir" data-value="${d}" title="${{ A: 'Toolbar with dropdowns', B: 'Status tabs', C: 'Filter chips' }[d]}">${d}. ${{ A: 'Toolbar', B: 'Tabs', C: 'Chips' }[d]}</button>`).join('')}
      <span class="sep" aria-hidden="true"></span>
      <button class="opt" type="button" data-proto="role" data-value="agent">Agent</button>
      <button class="opt" type="button" data-proto="role" data-value="customer">Customer</button>
      <span class="sep" aria-hidden="true"></span>
      <button class="opt" type="button" data-proto="data" data-value="none" title="An organization with no tickets yet">No tickets</button>
      <button type="button" data-proto="theme" aria-label="Toggle theme"></button>
    </div>`;
  }
  const slot = (name) => document.querySelector(`[data-slot="${name}"]`);

  function renderChrome() {
    document.documentElement.dataset.theme = state.theme;
    const list = staff() ? 'Inbox' : 'My requests';
    const items = staff()
      ? [['home', 'Home'], ['inbox', 'Inbox', openCount()], ['users', 'Members'], ['mailplus', 'Invitations']]
      : [['home', 'Home'], ['ticket', 'My requests']];
    slot('nav').innerHTML = `<div class="nav-group" role="group" aria-labelledby="nav-support"><div class="nav-label" id="nav-support">Support</div>${items
      .map(([ic, label, count]) => `<a class="nav-item" href="#" ${label === list ? 'aria-current="page"' : ''}>${icon(ic, 18)}<span class="nav-text">${label}</span>${count ? `<span class="nav-count" aria-label="${count} open">${count}</span>` : ''}</a>`)
      .join('')}</div>`;
    slot('crumb').textContent = list;
    slot('new-label').textContent = staff() ? 'New ticket' : 'New request';
    slot('me-name').textContent = staff() ? AGENT : CUSTOMER;
    slot('me-initials').textContent = initials(staff() ? AGENT : CUSTOMER);
    slot('role').textContent = staff() ? 'Agent' : 'Customer';
    document.querySelectorAll('[data-proto]').forEach((b) => {
      const k = b.dataset.proto;
      if (k === 'theme') b.innerHTML = icon(state.theme === 'dark' ? 'sun' : 'moon', 16);
      else if (k === 'data') b.setAttribute('aria-pressed', String(state.data === 'none'));
      else b.setAttribute('aria-pressed', String(state[k] === b.dataset.value));
    });
  }

  // ---- Page ----
  function renderPage() {
    const title = staff() ? 'Inbox' : 'My requests';
    const lead = staff() ? 'Requests from your customers, newest first.' : 'Every request you have opened with Northwind Traders.';
    slot('page').innerHTML = `
      <div class="page-head"><div><h1>${title}</h1><p>${lead}</p></div><div class="page-actions"><span class="sample-tag">Sample data</span></div></div>
      <div data-slot="filters"></div>
      <div class="results" data-slot="results"></div>`;
    renderFilters();
    renderResults(false);
  }

  function searchBox() {
    const label = staff() ? 'Search tickets by subject' : 'Search your requests by subject';
    return `<label class="search"><span class="sr-only">${label}</span>${icon('search', 16)}
      <input type="search" data-input="q" placeholder="Search by subject…" value="${esc(state.q)}" maxlength="200" autocomplete="off" spellcheck="false">
      <button class="clear" type="button" data-action="clear-q" aria-label="Clear search" ${state.q ? '' : 'hidden'}>${icon('x', 14)}</button><kbd aria-hidden="true">/</kbd></label>`;
  }
  function pick(field, value, options) {
    const name = field === 'status' ? 'Status' : 'Assignee';
    const shown = field === 'status' ? statusLabel(value) : assigneeLabel(value).short;
    const isSet = field === 'status' ? value !== defaultStatus() : value !== 'ANYONE';
    return `<div class="pick"><button class="pick-btn ${isSet ? 'is-set' : ''}" type="button" data-action="menu" data-menu="${field}" aria-haspopup="menu" aria-expanded="false" aria-controls="menu-${field}">${name} <strong>${esc(shown)}</strong>${icon('down', 14)}</button>
      <div class="menu" role="menu" id="menu-${field}" data-menu-panel="${field}" aria-label="${name}">${menuItems(field, value, options)}</div></div>`;
  }
  function menuItems(field, value, options) {
    return options
      .map((o) => `<button class="menu-item" type="button" role="menuitemradio" aria-checked="${o.id === value}" data-action="set" data-field="${field}" data-value="${o.id}" tabindex="-1"><span class="menu-text">${esc(o.label)}${o.hint ? `<small>${esc(o.hint)}</small>` : ''}</span><span class="menu-check">${icon('check', 16)}</span></button>`)
      .join('');
  }
  const resetButton = () => (isDefault() ? '' : `<button class="reset" type="button" data-action="reset">Clear filters</button>`);

  function renderFilters() {
    const el = slot('filters');
    if (state.dir === 'A') {
      el.innerHTML = `<div class="filters" role="search" aria-label="Filter tickets">${searchBox()}${pick('status', state.status, STATUS_FILTERS)}${staff() ? pick('assignee', state.assignee, ASSIGNEE_FILTERS) : ''}${resetButton()}</div>`;
    } else if (state.dir === 'B') {
      el.innerHTML = `<div class="tabs" role="tablist" aria-label="Status">${STATUS_FILTERS.map((s) => `<button class="tab" type="button" role="tab" aria-selected="${s.id === state.status}" tabindex="${s.id === state.status ? 0 : -1}" data-action="set" data-field="status" data-value="${s.id}" aria-controls="results" ${s.hint ? `title="${s.hint}"` : ''}>${s.label}</button>`).join('')}</div>
        <div class="filters" role="search" aria-label="Filter tickets">${searchBox()}${staff() ? `<div class="segmented" role="group" aria-label="Assignee">${ASSIGNEE_FILTERS.map((a) => `<button type="button" aria-pressed="${a.id === state.assignee}" data-action="set" data-field="assignee" data-value="${a.id}">${a.label}</button>`).join('')}</div>` : ''}</div>`;
    } else {
      const chips = [];
      if (state.status !== 'ALL') chips.push(chip('status', 'Status', statusLabel(state.status)));
      if (staff() && state.assignee !== 'ANYONE') chips.push(chip('assignee', 'Assignee', assigneeLabel(state.assignee).label));
      el.innerHTML = `<div class="filters filters-c" role="search" aria-label="Filter tickets">${searchBox()}
        <div class="row"><div class="chips">${chips.join('')}
          <div class="pick"><button class="add-filter" type="button" data-action="menu" data-menu="add" aria-haspopup="menu" aria-expanded="false" aria-controls="menu-add">${icon('filter', 14)}Filter</button>
          <div class="menu" role="menu" id="menu-add" data-menu-panel="add" aria-label="Add a filter"></div></div>
          ${resetButton()}</div><div data-slot="pager-top"></div></div></div>`;
      fillAddMenu(null);
    }
  }
  function chip(field, name, value) {
    const fresh = lastAdded === field ? ' is-new' : '';
    return `<span class="chip${fresh}"><span class="pick" style="display:inline-flex"><button class="chip-edit" type="button" data-action="menu" data-menu="chip-${field}" aria-haspopup="menu" aria-expanded="false" aria-controls="menu-chip-${field}"><span>${name} is</span> <b>${esc(value)}</b></button>
      <div class="menu" role="menu" id="menu-chip-${field}" data-menu-panel="chip-${field}" aria-label="${name}">${menuItems(field, field === 'status' ? state.status : state.assignee, field === 'status' ? STATUS_FILTERS.filter((s) => s.id !== 'ALL') : ASSIGNEE_FILTERS.filter((a) => a.id !== 'ANYONE'))}</div></span>
      <button class="chip-x" type="button" data-action="remove" data-field="${field}" aria-label="Remove filter: ${name} is ${esc(value)}">${icon('x', 14)}</button></span>`;
  }
  let lastAdded = null;
  function fillAddMenu(step) {
    const panel = document.querySelector('[data-menu-panel="add"]');
    if (!panel) return;
    if (!step) {
      const fields = [['status', 'Status', 'Open, new, in progress, resolved or closed']];
      if (staff()) fields.push(['assignee', 'Assignee', 'Assigned to me or unassigned']);
      panel.innerHTML = fields.map(([f, label, hint]) => `<button class="menu-item" type="button" role="menuitem" data-action="add-step" data-field="${f}" tabindex="-1"><span class="menu-text">${label}<small>${hint}</small></span>${icon('next', 16)}</button>`).join('');
    } else {
      const options = step === 'status' ? STATUS_FILTERS.filter((s) => s.id !== 'ALL') : ASSIGNEE_FILTERS.filter((a) => a.id !== 'ANYONE');
      const value = step === 'status' ? state.status : state.assignee;
      panel.innerHTML = `<button class="submenu-back" type="button" data-action="add-step" data-field="" tabindex="-1">${icon('prev', 14)}${step === 'status' ? 'Status' : 'Assignee'}</button>${menuItems(step, value, options)}`;
    }
  }

  // ---- Results ----
  let busyTimer = null;
  function renderResults(simulateLatency) {
    const el = slot('results');
    el.id = 'results';
    const draw = () => {
      const all = query();
      const pages = Math.max(1, Math.ceil(all.length / PAGE_SIZE));
      if (state.page > pages - 1) state.page = pages - 1;
      const from = state.page * PAGE_SIZE;
      const rows = all.slice(from, from + PAGE_SIZE);
      el.innerHTML = rows.length ? table(rows) + footer(all.length, from, rows.length, pages) : emptyState();
      const top = slot('pager-top');
      if (top) top.innerHTML = rows.length ? pager(all.length, from, rows.length, pages, 'compact') : '';
      el.removeAttribute('aria-busy');
      if (simulateLatency) {
        el.classList.remove('is-swapped');
        void el.offsetWidth;
        el.classList.add('is-swapped');
      }
      slot('live').textContent = all.length
        ? `${all.length} ${all.length === 1 ? 'ticket' : 'tickets'}, showing ${from + 1} to ${from + rows.length}`
        : 'No tickets match';
    };
    clearTimeout(busyTimer);
    if (!simulateLatency) return draw();
    el.setAttribute('aria-busy', 'true');
    busyTimer = setTimeout(draw, 260);
  }
  function table(rows) {
    const head = staff()
      ? '<th scope="col">ID</th><th scope="col">Subject</th><th scope="col" class="col-opt">Requester</th><th scope="col">Status</th><th scope="col" class="col-opt">Priority</th><th scope="col" class="col-opt">Assignee</th><th scope="col" class="col-opt">Updated</th>'
      : '<th scope="col">ID</th><th scope="col">Subject</th><th scope="col">Status</th><th scope="col" class="col-opt">Updated</th>';
    const body = rows
      .map((t) => {
        const subject = `<a href="#">${highlight(t.subject)}</a>`;
        return staff()
          ? `<tr class="is-row"><td class="mono">#${t.id}</td><td class="subject">${subject}</td><td class="col-opt">${person(t.requester)}</td><td>${badge(t.status)}</td><td class="col-opt">${priority(t.priority)}</td><td class="col-opt">${t.assignee ? person(t.assignee) : '<span class="unassigned">Unassigned</span>'}</td><td class="col-opt muted">${t.updated}</td></tr>`
          : `<tr class="is-row"><td class="mono">#${t.id}</td><td class="subject">${subject}</td><td>${badge(t.status)}</td><td class="col-opt muted">${t.updated}</td></tr>`;
      })
      .join('');
    return `<div class="table-wrap"><table class="table"><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table></div>`;
  }
  const range = (total, from, count) => `<span class="pager-range"><strong>${from + 1}–${from + count}</strong> of <strong>${total}</strong></span>`;
  const prevBtn = () => `<button class="icon-btn" type="button" data-action="page" data-value="${state.page - 1}" aria-label="Previous page" ${state.page === 0 ? 'disabled' : ''}>${icon('prev', 16)}</button>`;
  const nextBtn = (pages) => `<button class="icon-btn" type="button" data-action="page" data-value="${state.page + 1}" aria-label="Next page" ${state.page >= pages - 1 ? 'disabled' : ''}>${icon('next', 16)}</button>`;
  const arrows = (pages) => prevBtn() + nextBtn(pages);
  function pager(total, from, count, pages, kind) {
    if (kind === 'numbers') {
      const nums = [];
      for (let p = 0; p < pages; p++) {
        if (pages > 7 && p > 0 && p < pages - 1 && Math.abs(p - state.page) > 1) {
          if (nums[nums.length - 1] !== 'gap') nums.push('gap');
          continue;
        }
        nums.push(p);
      }
      return `<nav class="pager" aria-label="Pagination">${prevBtn()}<span class="pages">${nums
        .map((p) => (p === 'gap' ? '<span class="page-gap" aria-hidden="true">…</span>' : `<button class="page-num" type="button" data-action="page" data-value="${p}" ${p === state.page ? 'aria-current="page"' : ''} aria-label="Page ${p + 1}">${p + 1}</button>`))
        .join('')}</span>${nextBtn(pages)}</nav>`;
    }
    return `<nav class="pager" aria-label="Pagination">${range(total, from, count)}${arrows(pages)}</nav>`;
  }
  function footer(total, from, count, pages) {
    if (state.dir === 'A') return `<div class="table-foot is-end">${pager(total, from, count, pages, 'compact')}</div>`;
    if (state.dir === 'B') return `<div class="table-foot"><span class="pager">${range(total, from, count)}</span>${pages > 1 ? pager(total, from, count, pages, 'numbers') : ''}</div>`;
    return pages > 1 ? `<div class="table-foot is-end">${pager(total, from, count, pages, 'compact')}</div>` : '';
  }
  function emptyState() {
    if (state.data === 'none' && isDefault()) {
      return staff()
        ? empty('inbox', 'No tickets yet', 'Requests from your customers will appear here.', '')
        : empty('ticket', 'No requests yet', 'Open a request and the support team will answer you here.', `<button class="btn btn-primary" type="button">${icon('plus', 16)}New request</button>`);
    }
    if (isDefault() && staff()) {
      return empty('inbox', 'No open tickets', 'Every request has been resolved or closed.', `<button class="btn btn-secondary" type="button" data-action="set" data-field="status" data-value="ALL">Show all tickets</button>`);
    }
    const parts = [];
    if (state.q) parts.push(`match “${esc(state.q.trim())}”`);
    if (state.status !== 'ALL') parts.push(`are ${statusLabel(state.status).toLowerCase()}`);
    if (staff() && state.assignee !== 'ANYONE') parts.push(state.assignee === 'ME' ? 'are assigned to you' : 'are unassigned');
    const text = parts.length ? `No ${staff() ? 'tickets' : 'requests'} ${parts.join(' and ')}.` : `No ${staff() ? 'tickets' : 'requests'} yet.`;
    return empty('search', 'Nothing matches these filters', text, `<button class="btn btn-secondary" type="button" data-action="reset">Clear filters</button>`);
  }
  const empty = (ic, title, text, action) =>
    `<div class="empty"><div class="empty-icon">${icon(ic, 22)}</div><h2>${title}</h2><p>${text}</p>${action}</div>`;

  // ---- Menus ----
  let openMenu = null;
  function closeMenu(focusTrigger) {
    if (!openMenu) return;
    const { trigger, panel } = openMenu;
    panel.classList.remove('is-open');
    trigger.setAttribute('aria-expanded', 'false');
    if (focusTrigger) trigger.focus();
    openMenu = null;
  }
  function showMenu(trigger) {
    const name = trigger.dataset.menu;
    if (openMenu && openMenu.trigger === trigger) return closeMenu(false);
    closeMenu(false);
    const panel = document.querySelector(`[data-menu-panel="${name}"]`);
    if (name === 'add') fillAddMenu(null);
    panel.classList.add('is-open');
    trigger.setAttribute('aria-expanded', 'true');
    openMenu = { trigger, panel };
    focusFirst(panel);
  }
  function focusFirst(panel) {
    const items = [...panel.querySelectorAll('[role^="menuitem"], .submenu-back')];
    (items.find((i) => i.getAttribute('aria-checked') === 'true') || items.find((i) => i.matches('[role^="menuitem"]')) || items[0])?.focus();
  }

  // ---- Changes ----
  function apply(change, { focusSearch } = {}) {
    Object.assign(state, change);
    if (!('page' in change)) state.page = 0;
    const active = document.activeElement;
    const keep = active && active.dataset ? { action: active.dataset.action, field: active.dataset.field, value: active.dataset.value, input: active.dataset.input } : {};
    renderFilters();
    renderResults(true);
    renderChrome();
    // Keep focus where the person was (tabs, segmented buttons, search).
    const sel = keep.input ? `[data-input="${keep.input}"]` : keep.action === 'set' && state.dir !== 'C' ? `[data-field="${keep.field}"][data-value="${change[keep.field] ?? keep.value}"]` : null;
    const target = focusSearch ? document.querySelector('[data-input="q"]') : sel && document.querySelector(sel);
    if (target) target.focus();
  }

  document.body.innerHTML = shell();
  document.documentElement.classList.add('is-ready');
  renderChrome();
  renderPage();

  let searchTimer = null;
  document.addEventListener('input', (e) => {
    if (e.target.dataset.input !== 'q') return;
    const value = e.target.value;
    e.target.parentElement.querySelector('.clear').hidden = !value;
    clearTimeout(searchTimer);
    searchTimer = setTimeout(() => {
      state.q = value.slice(0, 200);
      state.page = 0;
      // Only the reset button may change in the bar; re-render it without losing the caret.
      const reset = document.querySelector('.reset');
      if (!isDefault() && !reset) renderFiltersKeepingCaret();
      else if (isDefault() && reset) reset.remove();
      renderResults(true);
    }, 250);
  });
  function renderFiltersKeepingCaret() {
    const input = document.querySelector('[data-input="q"]');
    const pos = input ? input.selectionStart : null;
    renderFilters();
    const again = document.querySelector('[data-input="q"]');
    if (again && pos !== null) { again.focus(); again.setSelectionRange(pos, pos); }
  }

  document.addEventListener('click', (e) => {
    const proto = e.target.closest('[data-proto]');
    if (proto) {
      const k = proto.dataset.proto;
      if (k === 'theme') state.theme = state.theme === 'dark' ? 'light' : 'dark';
      else if (k === 'data') state.data = state.data === 'none' ? 'sample' : 'none';
      else state[k] = proto.dataset.value;
      if (k === 'role') resetFilters();
      persist();
      closeMenu(false);
      renderChrome();
      if (k !== 'theme') renderPage();
      return;
    }
    const t = e.target.closest('[data-action]');
    if (openMenu && !e.target.closest('.pick')) closeMenu(false);
    if (!t) return;
    const a = t.dataset.action;
    if (a === 'collapse') { state.collapsed = !state.collapsed; document.documentElement.classList.toggle('is-collapsed', state.collapsed); return; }
    if (a === 'nav') { const open = document.documentElement.classList.toggle('nav-open'); document.querySelector('.only-mobile').setAttribute('aria-expanded', String(open)); return; }
    if (a === 'menu') return showMenu(t);
    if (a === 'add-step') { fillAddMenu(t.dataset.field || null); focusFirst(openMenu.panel); return; }
    if (a === 'set') {
      const fromMenu = !!openMenu;
      const trigger = openMenu && openMenu.trigger;
      lastAdded = state.dir === 'C' && t.closest('[data-menu-panel="add"]') ? t.dataset.field : null;
      closeMenu(false);
      apply({ [t.dataset.field]: t.dataset.value });
      lastAdded = null;
      if (fromMenu && trigger) {
        // The bar was re-rendered: return focus to the new trigger for the same field.
        const name = trigger.dataset.menu;
        const again = document.querySelector(`[data-menu="${name}"]`) || document.querySelector(`[data-menu="chip-${t.dataset.field}"]`) || document.querySelector('[data-menu="add"]');
        again?.focus();
      }
      return;
    }
    if (a === 'remove') { apply({ [t.dataset.field]: t.dataset.field === 'status' ? 'ALL' : 'ANYONE' }); document.querySelector('[data-menu="add"]')?.focus(); return; }
    if (a === 'reset') { resetFilters(); apply({}, { focusSearch: true }); return; }
    if (a === 'clear-q') { apply({ q: '' }, { focusSearch: true }); return; }
    if (a === 'page') {
      apply({ page: Number(t.dataset.value) });
      document.getElementById('main').scrollTo({ top: 0, behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' });
      setTimeout(() => {
        const same = document.querySelector(`[data-action="page"][aria-label="${t.getAttribute('aria-label')}"]:not(:disabled)`);
        (same || document.querySelector('[data-action="page"]:not(:disabled)'))?.focus({ preventScroll: true });
      }, 280);
    }
  });

  document.addEventListener('keydown', (e) => {
    if (openMenu) {
      const items = [...openMenu.panel.querySelectorAll('[role^="menuitem"], .submenu-back')];
      const i = items.indexOf(document.activeElement);
      if (e.key === 'Escape') { e.preventDefault(); return closeMenu(true); }
      if (e.key === 'Tab') return closeMenu(false);
      if (e.key === 'ArrowDown') { e.preventDefault(); items[(i + 1) % items.length].focus(); }
      if (e.key === 'ArrowUp') { e.preventDefault(); items[(i - 1 + items.length) % items.length].focus(); }
      if (e.key === 'Home') { e.preventDefault(); items[0].focus(); }
      if (e.key === 'End') { e.preventDefault(); items[items.length - 1].focus(); }
      if (e.key === 'ArrowRight' && document.activeElement.dataset.action === 'add-step' && document.activeElement.dataset.field) { e.preventDefault(); document.activeElement.click(); }
      if (e.key === 'ArrowLeft' && openMenu.panel.querySelector('.submenu-back')) { e.preventDefault(); openMenu.panel.querySelector('.submenu-back').click(); }
      return;
    }
    const tab = e.target.closest && e.target.closest('[role="tab"]');
    if (tab && (e.key === 'ArrowRight' || e.key === 'ArrowLeft' || e.key === 'Home' || e.key === 'End')) {
      e.preventDefault();
      const tabs = [...document.querySelectorAll('[role="tab"]')];
      const i = tabs.indexOf(tab);
      const next = e.key === 'Home' ? 0 : e.key === 'End' ? tabs.length - 1 : (i + (e.key === 'ArrowRight' ? 1 : -1) + tabs.length) % tabs.length;
      apply({ status: tabs[next].dataset.value });
      return;
    }
    if ((e.key === 'ArrowDown') && e.target.dataset && e.target.dataset.action === 'menu') { e.preventDefault(); showMenu(e.target); return; }
    if (e.key === '/' && !e.target.closest('input, textarea')) { e.preventDefault(); document.querySelector('[data-input="q"]')?.focus(); }
    if (e.key === 'Escape' && e.target.dataset && e.target.dataset.input === 'q' && e.target.value) { e.preventDefault(); apply({ q: '' }, { focusSearch: true }); }
  });
})();
