/*
 * VernuDesk — Application Shell prototypes (VD-S1-10, P-17).
 * Shared model for the three directions: same organizations, roles, navigation and sample
 * content, so the directions differ only in layout. Navigation follows permission matrix v1
 * (ADR-0006). Everything here is sample data; nothing talks to the API.
 */
(function () {
  'use strict';

  const ICONS = {
    inbox: '<polyline points="22 12 16 12 14 15 10 15 8 12 2 12"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/>',
    ticket: '<path d="M2 9a3 3 0 0 1 0 6v2a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-2a3 3 0 0 1 0-6V7a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z"/><path d="M13 5v2"/><path d="M13 17v2"/><path d="M13 11v2"/>',
    dashboard: '<rect width="7" height="9" x="3" y="3" rx="1"/><rect width="7" height="5" x="14" y="3" rx="1"/><rect width="7" height="9" x="14" y="12" rx="1"/><rect width="7" height="5" x="3" y="16" rx="1"/>',
    book: '<path d="M2 3h6a4 4 0 0 1 4 4v14a3 3 0 0 0-3-3H2z"/><path d="M22 3h-6a4 4 0 0 0-4 4v14a3 3 0 0 1 3-3h7z"/>',
    lifebuoy: '<circle cx="12" cy="12" r="10"/><path d="m4.93 4.93 4.24 4.24"/><path d="m14.83 9.17 4.24-4.24"/><path d="m14.83 14.83 4.24 4.24"/><path d="m9.17 14.83-4.24 4.24"/><circle cx="12" cy="12" r="4"/>',
    users: '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
    mailplus: '<path d="M22 13V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v12c0 1.1.9 2 2 2h8"/><path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7"/><path d="M19 16v6"/><path d="M16 19h6"/>',
    history: '<path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/><path d="M12 7v5l4 2"/>',
    sparkles: '<path d="M9.937 15.5A2 2 0 0 0 8.5 14.063l-6.135-1.582a.5.5 0 0 1 0-.962L8.5 9.936A2 2 0 0 0 9.937 8.5l1.582-6.135a.5.5 0 0 1 .963 0L14.063 8.5A2 2 0 0 0 15.5 9.937l6.135 1.581a.5.5 0 0 1 0 .964L15.5 14.063a2 2 0 0 0-1.437 1.437l-1.582 6.135a.5.5 0 0 1-.963 0z"/><path d="M20 3v4"/><path d="M22 5h-4"/>',
    plus: '<path d="M5 12h14"/><path d="M12 5v14"/>',
    panel: '<rect width="18" height="18" x="3" y="3" rx="2"/><path d="M9 3v18"/>',
    updown: '<path d="m7 15 5 5 5-5"/><path d="m7 9 5-5 5 5"/>',
    check: '<path d="M20 6 9 17l-5-5"/>',
    sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2"/><path d="M12 20v2"/><path d="m4.93 4.93 1.41 1.41"/><path d="m17.66 17.66 1.41 1.41"/><path d="M2 12h2"/><path d="M20 12h2"/><path d="m6.34 17.66-1.41 1.41"/><path d="m19.07 4.93-1.41 1.41"/>',
    moon: '<path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"/>',
    monitor: '<rect width="20" height="14" x="2" y="3" rx="2"/><line x1="8" x2="16" y1="21" y2="21"/><line x1="12" x2="12" y1="17" y2="21"/>',
    logout: '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" x2="9" y1="12" y2="12"/>',
    x: '<path d="M18 6 6 18"/><path d="m6 6 12 12"/>',
    menu: '<line x1="4" x2="20" y1="12" y2="12"/><line x1="4" x2="20" y1="6" y2="6"/><line x1="4" x2="20" y1="18" y2="18"/>',
    up: '<path d="m5 12 7-7 7 7"/><path d="M12 19V5"/>',
    file: '<path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z"/><path d="M14 2v4a2 2 0 0 0 2 2h4"/><path d="M10 9H8"/><path d="M16 13H8"/><path d="M16 17H8"/>',
    user: '<path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/>',
    shield: '<path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/>',
  };

  const SYMBOL =
    '<svg viewBox="8 12 96 72" aria-hidden="true" focusable="false"><path d="M8 14 H39 L73 66 L62 84 H52 Z" fill="#6D5CE7"/><path d="M78 12 H104 L77 55 L63 34 Z" fill="#A99AFB"/></svg>';

  function icon(name, size) {
    const s = size || 18;
    return `<svg width="${s}" height="${s}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">${ICONS[name]}</svg>`;
  }

  const esc = (v) =>
    String(v).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);

  // ---- Roles and permissions (ADR-0006, matrix v1, organization scope) ----
  const ROLE_LABEL = { OWNER: 'Owner', ADMIN: 'Admin', AGENT: 'Agent', CUSTOMER: 'Customer' };
  const STAFF_COMMON = [
    'organization:read', 'members:read', 'tickets:create', 'tickets:read_all', 'tickets:update', 'tickets:assign',
    'ticket_comments:create_public', 'ticket_comments:internal', 'ticket_attachments:upload',
    'ticket_attachments:download', 'knowledge:read_shared', 'knowledge:read_internal', 'assistant:use', 'dashboard:read',
  ];
  const MANAGERS = ['members:manage', 'invitations:read', 'invitations:manage', 'knowledge:manage', 'audit:read'];
  const PERMS = {
    OWNER: [...STAFF_COMMON, ...MANAGERS, 'members:manage_admins'],
    ADMIN: [...STAFF_COMMON, ...MANAGERS],
    AGENT: STAFF_COMMON,
    CUSTOMER: [
      'organization:read', 'tickets:create', 'tickets:read_own', 'ticket_comments:create_public',
      'ticket_attachments:upload', 'ticket_attachments:download', 'knowledge:read_shared', 'assistant:use',
    ],
  };

  // One account, one membership per organization, a different role in each (VD-010).
  const ORGS = [
    { id: 'northwind', name: 'Northwind Support', initials: 'NS', role: 'AGENT' },
    { id: 'demo', name: 'Demo Organization', initials: 'DO', role: 'OWNER' },
    { id: 'harbor', name: 'Harbor Logistics', initials: 'HL', role: 'ADMIN' },
    { id: 'lumen', name: 'Lumen Clinics', initials: 'LC', role: 'CUSTOMER' },
  ];
  const ACCOUNT = { name: 'Alex Rivera', email: 'alex.rivera@example.com', initials: 'AR' };

  const NAV = [
    {
      group: 'Support',
      items: [
        { id: 'inbox', label: 'Inbox', icon: 'inbox', perm: 'tickets:read_all', count: 8 },
        { id: 'requests', label: 'My requests', icon: 'ticket', perm: 'tickets:read_own', unless: 'tickets:read_all' },
        { id: 'dashboard', label: 'Dashboard', icon: 'dashboard', perm: 'dashboard:read' },
        { id: 'knowledge', label: 'Knowledge', icon: 'book', perm: 'knowledge:read_internal' },
        { id: 'help', label: 'Help center', icon: 'lifebuoy', perm: 'knowledge:read_shared', unless: 'knowledge:read_internal' },
      ],
    },
    {
      group: 'Organization',
      items: [
        { id: 'members', label: 'Members', icon: 'users', perm: 'members:read' },
        { id: 'invitations', label: 'Invitations', icon: 'mailplus', perm: 'invitations:read', count: 2 },
        { id: 'audit', label: 'Audit log', icon: 'history', perm: 'audit:read' },
      ],
    },
  ];

  function visibleNav(perms) {
    return NAV.map((g) => ({
      group: g.group,
      items: g.items.filter((i) => perms.has(i.perm) && !(i.unless && perms.has(i.unless))),
    })).filter((g) => g.items.length);
  }

  // ---- Sample content ----
  const TICKETS = [
    { id: 1048, subject: 'Invoice PDF fails to download from the customer portal', requester: 'Maya Chen', status: 'NEW', priority: 'HIGH', assignee: null, updated: '4 min ago' },
    { id: 1047, subject: 'Add a second billing contact to our account', requester: 'Jonas Weber', status: 'NEW', priority: 'LOW', assignee: null, updated: '18 min ago' },
    { id: 1045, subject: 'Password reset email never arrives', requester: 'Priya Nair', status: 'IN_PROGRESS', priority: 'HIGH', assignee: 'Alex Rivera', updated: '32 min ago' },
    { id: 1044, subject: 'Agents cannot see attachments on older requests', requester: 'Tomás Silva', status: 'IN_PROGRESS', priority: 'MEDIUM', assignee: 'Sam Okafor', updated: '1 h ago' },
    { id: 1041, subject: 'Question about data retention for closed requests', requester: 'Hana Kobayashi', status: 'NEW', priority: 'MEDIUM', assignee: null, updated: '2 h ago' },
    { id: 1039, subject: "Export of last quarter's requests", requester: 'Leo Martin', status: 'IN_PROGRESS', priority: 'LOW', assignee: 'Alex Rivera', updated: '3 h ago' },
    { id: 1036, subject: 'Wrong time zone on request timestamps', requester: 'Grace Liu', status: 'NEW', priority: 'MEDIUM', assignee: null, updated: '5 h ago' },
    { id: 1032, subject: 'Two-factor code rejected after a phone change', requester: 'Omar Haddad', status: 'IN_PROGRESS', priority: 'HIGH', assignee: 'Alex Rivera', updated: 'Yesterday' },
    { id: 1027, subject: 'Portal shows the wrong company logo', requester: 'Elena Rossi', status: 'RESOLVED', priority: 'LOW', assignee: 'Lucía Méndez', updated: 'Yesterday' },
  ];
  const MY_REQUESTS = [
    { id: 214, subject: 'Appointment reminders arrive twice', status: 'IN_PROGRESS', updated: '1 h ago' },
    { id: 209, subject: 'Update the billing address on our contract', status: 'NEW', updated: 'Yesterday' },
    { id: 188, subject: 'Access for a new reception employee', status: 'RESOLVED', updated: '3 days ago' },
    { id: 171, subject: 'Error when uploading a referral letter', status: 'CLOSED', updated: 'Nov 28' },
  ];
  const STATUS = {
    NEW: ['New', 'tone-info'],
    IN_PROGRESS: ['In progress', 'tone-warning'],
    RESOLVED: ['Resolved', 'tone-success'],
    CLOSED: ['Closed', 'tone-neutral'],
  };
  const PRIORITY = { LOW: ['Low', 1, 'tone-neutral'], MEDIUM: ['Medium', 2, 'tone-warning'], HIGH: ['High', 3, 'tone-danger'] };
  const FILTERS = [
    { id: 'open', label: 'Open', test: (t) => t.status === 'NEW' || t.status === 'IN_PROGRESS' },
    { id: 'mine', label: 'Assigned to me', test: (t) => t.assignee === ACCOUNT.name && t.status !== 'RESOLVED' },
    { id: 'unassigned', label: 'Unassigned', test: (t) => !t.assignee },
    { id: 'all', label: 'All', test: () => true },
  ];

  const initials = (name) => name.split(/\s+/).map((p) => p[0]).slice(0, 2).join('');
  const person = (name) =>
    `<span class="person"><span class="avatar">${esc(initials(name))}</span>${esc(name)}</span>`;
  const status = (s) => `<span class="badge ${STATUS[s][1]}">${STATUS[s][0]}</span>`;
  function priority(p) {
    const [label, level, tone] = PRIORITY[p];
    const bars = [0, 1, 2]
      .map((i) => `<rect x="${i * 5}" y="${8 - i * 3}" width="3" height="${4 + i * 3}" rx="1" ${i < level ? '' : 'opacity=".25"'}/>`)
      .join('');
    return `<span class="prio ${tone}"><svg width="13" height="12" viewBox="0 0 13 12" fill="currentColor" aria-hidden="true">${bars}</svg>${label}</span>`;
  }

  function pageHead(title, description, actions) {
    return `<header class="page-head"><div><h1 id="page-title">${esc(title)}</h1><p>${esc(description)}</p></div><div class="page-actions">${actions || ''}</div></header>`;
  }
  const sample = '<span class="sample-tag">Sample data</span>';

  function empty(iconName, title, text, action) {
    return `<div class="empty"><span class="empty-icon">${icon(iconName, 22)}</span><h2>${esc(title)}</h2><p>${esc(text)}</p>${action || ''}</div>`;
  }

  function renderPage(state, org, perms) {
    switch (state.page) {
      case 'inbox': {
        const filter = FILTERS.find((f) => f.id === state.filter) || FILTERS[0];
        const rows = TICKETS.filter(filter.test)
          .map(
            (t) => `<tr>
              <td class="mono">#${t.id}</td>
              <td class="subject"><a href="#ticket-${t.id}" data-action="noop">${esc(t.subject)}</a></td>
              <td class="col-opt">${person(t.requester)}</td>
              <td>${status(t.status)}</td>
              <td class="col-opt">${priority(t.priority)}</td>
              <td class="col-opt">${t.assignee ? person(t.assignee) : '<span class="unassigned">Unassigned</span>'}</td>
              <td class="col-opt muted">${esc(t.updated)}</td>
            </tr>`,
          )
          .join('');
        const tabs = FILTERS.map(
          (f) =>
            `<button type="button" data-action="filter" data-value="${f.id}" aria-pressed="${f.id === filter.id}">${f.label}<span class="n">${TICKETS.filter(f.test).length}</span></button>`,
        ).join('');
        return `${pageHead('Inbox', `Requests from ${org.name} customers, most recent first.`, sample)}
          <div class="segmented" role="group" aria-label="Filter requests">${tabs}</div>
          <div class="table-wrap"><table class="table">
            <thead><tr><th scope="col">ID</th><th scope="col">Subject</th><th scope="col" class="col-opt">Requester</th><th scope="col">Status</th><th scope="col" class="col-opt">Priority</th><th scope="col" class="col-opt">Assignee</th><th scope="col" class="col-opt">Updated</th></tr></thead>
            <tbody>${rows}</tbody></table></div>`;
      }
      case 'requests': {
        const rows = MY_REQUESTS.map(
          (t) => `<tr><td class="mono">#${t.id}</td><td class="subject"><a href="#request-${t.id}" data-action="noop">${esc(t.subject)}</a></td><td>${status(t.status)}</td><td class="col-opt muted">${esc(t.updated)}</td></tr>`,
        ).join('');
        return `${pageHead('My requests', `Requests you opened with ${org.name}.`, sample)}
          <div class="table-wrap"><table class="table">
            <thead><tr><th scope="col">ID</th><th scope="col">Subject</th><th scope="col">Status</th><th scope="col" class="col-opt">Updated</th></tr></thead>
            <tbody>${rows}</tbody></table></div>`;
      }
      case 'dashboard':
        return `${pageHead('Dashboard', 'An overview of requests in this organization.')}
          ${empty('dashboard', 'Nothing to show yet', 'Counts of new, in-progress and resolved requests will appear here once requests come in.')}`;
      case 'knowledge':
        return `${pageHead('Knowledge', 'Articles and PDFs your team writes. Each one is internal or shared with customers.')}
          ${empty('book', 'No articles yet', 'Write the first article or upload a PDF. The assistant answers only from what is published here.', perms.has('knowledge:manage') ? `<button class="btn btn-primary" type="button">${icon('plus', 16)}New article</button>` : '')}`;
      case 'help':
        return `${pageHead('Help center', `Articles ${org.name} shares with its customers.`)}
          ${empty('lifebuoy', 'No articles yet', `When ${org.name} publishes help articles, you can read them here or ask the assistant.`)}`;
      case 'members': {
        const others = [
          { name: 'Dana Brooks', role: 'ADMIN', since: 'Jan 2026' },
          { name: 'Sam Okafor', role: 'AGENT', since: 'Apr 2026' },
          { name: 'Lucía Méndez', role: 'AGENT', since: 'Jun 2026' },
          { name: 'Maya Chen', role: 'CUSTOMER', since: 'Sep 2026' },
          { name: 'Priya Nair', role: 'CUSTOMER', since: 'Oct 2026' },
        ];
        if (org.role !== 'OWNER') others.unshift({ name: 'Jordan Blake', role: 'OWNER', since: 'Nov 2025' });
        const list = [{ name: ACCOUNT.name, role: org.role, since: 'Mar 2026', you: true }, ...others];
        const rows = list
          .map(
            (m) => `<tr><td>${person(m.name)}${m.you ? ' <span class="you">You</span>' : ''}</td><td>${ROLE_LABEL[m.role]}</td><td class="col-opt muted">${m.since}</td></tr>`,
          )
          .join('');
        return `${pageHead('Members', `People with access to ${org.name} and their role here.`, sample)}
          <div class="table-wrap"><table class="table">
            <thead><tr><th scope="col">Name</th><th scope="col">Role</th><th scope="col" class="col-opt">Member since</th></tr></thead>
            <tbody>${rows}</tbody></table></div>`;
      }
      case 'invitations': {
        const rows = [
          ['ines.garcia@example.com', 'Agent', 'in 6 days'],
          ['p.novak@example.com', 'Customer', 'in 2 days'],
        ]
          .map(([e, r, x]) => `<tr><td>${e}</td><td>${r}</td><td class="col-opt muted">Expires ${x}</td></tr>`)
          .join('');
        const invite = perms.has('invitations:manage')
          ? `${sample}<button class="btn btn-primary" type="button">${icon('plus', 16)}Invite people</button>`
          : sample;
        return `${pageHead('Invitations', 'Pending invitations. Each link works once and expires.', invite)}
          <div class="table-wrap"><table class="table">
            <thead><tr><th scope="col">Email</th><th scope="col">Role</th><th scope="col" class="col-opt">Expiry</th></tr></thead>
            <tbody>${rows}</tbody></table></div>`;
      }
      case 'audit':
        return `${pageHead('Audit log', 'Who did what in this organization, and when.')}
          ${empty('shield', 'No activity recorded yet', 'Sign-ins, role changes, invitations and request changes will be listed here.')}`;
      default:
        return '';
    }
  }

  function renderAssistant(org, perms) {
    const internal = perms.has('knowledge:read_internal');
    const scope = internal
      ? `Answers use only ${org.name}'s knowledge base.`
      : `Answers use only articles ${org.name} shares with customers.`;
    const q = internal
      ? "How do I reset a customer's two-factor authentication?"
      : 'How do I change the email address on my account?';
    const a = internal
      ? '<p>Confirm the customer’s identity with the account recovery checklist, then reset two-factor authentication from their profile. They set it up again the next time they sign in.</p>'
      : '<p>Open your profile, choose <em>Change email</em> and confirm the new address from the message you receive. Until you confirm it, your current address keeps working.</p>';
    const sources = internal
      ? [['Account recovery checklist', 'Internal article'], ['Two-factor guide.pdf, page 3', 'Shared with customers']]
      : [['Managing your account', 'Help center article']];
    const list = sources
      .map(([t, k]) => `<li><a class="source" href="#source" data-action="noop">${icon('file', 16)}<span><strong>${esc(t)}</strong><span>${esc(k)}</span></span></a></li>`)
      .join('');
    return `<section class="ai" aria-labelledby="ai-title">
      <header class="ai-head">
        <span class="ai-mark">${icon('sparkles', 16)}</span>
        <h2 id="ai-title">Assistant</h2>
        <button class="icon-btn" type="button" data-action="assistant" aria-label="Close assistant">${icon('x', 18)}</button>
      </header>
      <div class="ai-body" data-slot="thread">
        <p class="ai-scope">${esc(scope)}</p>
        <span class="sample-tag">Sample conversation</span>
        <div class="msg msg-user">${esc(q)}</div>
        <div class="msg msg-ai">
          <div class="msg-meta">${icon('sparkles', 14)}AI answer from ${sources.length} source${sources.length > 1 ? 's' : ''}</div>
          ${a}
          <ol class="sources">${list}</ol>
        </div>
      </div>
      <form class="ai-compose" data-action="ask">
        <label class="sr-only" for="ai-input">Ask the assistant</label>
        <textarea id="ai-input" rows="1" placeholder="Ask about your knowledge base"></textarea>
        <button class="send" type="submit" aria-label="Send">${icon('up', 16)}</button>
      </form>
      <p class="ai-foot">The assistant can be wrong. Check its sources.</p>
    </section>`;
  }

  function renderNav(nav, page) {
    return nav
      .map(
        (g) => `<div class="nav-group" role="group" aria-labelledby="nav-${g.group}">
          <div class="nav-label" id="nav-${g.group}">${g.group}</div>
          ${g.items
            .map(
              (i) => `<a class="nav-item" href="#${i.id}" data-action="go" data-page="${i.id}" data-tip="${i.label}" ${i.id === page ? 'aria-current="page"' : ''}>
                ${icon(i.icon, 18)}<span class="nav-text">${i.label}</span>${i.count ? `<span class="nav-count" aria-label="${i.count} items">${i.count}</span>` : ''}
              </a>`,
            )
            .join('')}
        </div>`,
      )
      .join('');
  }

  function renderOrgMenu(current) {
    return `<div class="menu-label">Your organizations</div>
      ${ORGS.map(
        (o) => `<button class="menu-item" type="button" ${o.id === current ? 'aria-current="true"' : ''} data-action="org" data-org="${o.id}">
          <span class="org-tile">${o.initials}</span><span class="menu-text">${esc(o.name)}<small>${ROLE_LABEL[o.role]}</small></span>
          ${o.id === current ? `<span class="menu-check">${icon('check', 16)}</span>` : ''}
        </button>`,
      ).join('')}
      <p class="menu-note">You join an organization by invitation.</p>`;
  }

  function renderRail(current) {
    return ORGS.map(
      (o) => `<button class="rail-org" type="button" data-action="org" data-org="${o.id}" data-tip="${esc(o.name)} · ${ROLE_LABEL[o.role]}" aria-label="${esc(o.name)}, ${ROLE_LABEL[o.role]}" ${o.id === current ? 'aria-current="true"' : ''}>${o.initials}</button>`,
    ).join('');
  }

  function renderUserMenu(theme) {
    const opt = (value, label, ic) =>
      `<button type="button" data-action="theme" data-value="${value}" aria-pressed="${theme === value}">${icon(ic, 15)}<span>${label}</span></button>`;
    return `<div class="menu-account"><span class="avatar avatar-lg">${ACCOUNT.initials}</span><span><strong>${ACCOUNT.name}</strong><small>${ACCOUNT.email}</small></span></div>
      <div class="menu-sep"></div>
      <div class="menu-label">Theme</div>
      <div class="theme-switch" role="group" aria-label="Theme">${opt('system', 'System', 'monitor')}${opt('light', 'Light', 'sun')}${opt('dark', 'Dark', 'moon')}</div>
      <div class="menu-sep"></div>
      <button class="menu-item" type="button" data-action="noop">${icon('logout', 16)}<span class="menu-text">Sign out</span></button>`;
  }

  // ---- Shell controller ----
  function mount(options) {
    const key = `vd-shell-${options.id}`;
    const root = document.documentElement;
    const mobile = window.matchMedia('(max-width: 760px)');
    let state = { org: 'northwind', page: 'inbox', filter: 'open', collapsed: false, ai: false, theme: 'system' };
    try {
      state = { ...state, ...JSON.parse(localStorage.getItem(key) || '{}') };
    } catch (_) { /* prototype only */ }
    let assistantFor = null;
    let lastTrigger = null;

    const $$ = (sel) => Array.from(document.querySelectorAll(sel));
    const slot = (name) => $$(`[data-slot="${name}"]`);

    function render() {
      const org = ORGS.find((o) => o.id === state.org) || ORGS[0];
      const perms = new Set(PERMS[org.role]);
      const nav = visibleNav(perms);
      const items = nav.flatMap((g) => g.items);
      if (!items.some((i) => i.id === state.page)) state.page = items[0].id;
      const current = items.find((i) => i.id === state.page);

      slot('nav').forEach((el) => (el.innerHTML = renderNav(nav, state.page)));
      slot('org-name').forEach((el) => (el.textContent = org.name));
      slot('org-initials').forEach((el) => (el.textContent = org.initials));
      slot('org-role').forEach((el) => (el.textContent = ROLE_LABEL[org.role]));
      slot('org-menu').forEach((el) => (el.innerHTML = renderOrgMenu(org.id)));
      slot('org-rail').forEach((el) => (el.innerHTML = renderRail(org.id)));
      slot('user-menu').forEach((el) => (el.innerHTML = renderUserMenu(state.theme)));
      slot('account-name').forEach((el) => (el.textContent = ACCOUNT.name));
      slot('account-email').forEach((el) => (el.textContent = ACCOUNT.email));
      slot('account-initials').forEach((el) => (el.textContent = ACCOUNT.initials));
      slot('page-title').forEach((el) => (el.textContent = current.label));
      slot('new-label').forEach((el) => (el.textContent = perms.has('tickets:read_all') ? 'New ticket' : 'New request'));
      slot('page').forEach((el) => (el.innerHTML = renderPage(state, org, perms)));
      if (assistantFor !== org.id) {
        slot('assistant').forEach((el) => (el.innerHTML = renderAssistant(org, perms)));
        assistantFor = org.id;
      }

      root.classList.toggle('is-collapsed', !!state.collapsed);
      root.classList.toggle('ai-open', !!state.ai);
      root.dataset.role = org.role.toLowerCase();
      if (state.theme === 'system') root.removeAttribute('data-theme');
      else root.setAttribute('data-theme', state.theme);
      $$('[data-action="collapse"]').forEach((b) => {
        b.setAttribute('aria-expanded', String(!state.collapsed));
        b.setAttribute('aria-label', state.collapsed ? 'Expand sidebar' : 'Collapse sidebar');
      });
      $$('[data-action="assistant"]:not(.ai *)').forEach((b) => b.setAttribute('aria-expanded', String(!!state.ai)));
      slot('assistant').forEach((el) => (el.inert = !state.ai));
      document.title = `${current.label} · ${org.name} — VernuDesk shell, direction ${options.number}`;
      try {
        localStorage.setItem(key, JSON.stringify(state));
      } catch (_) { /* prototype only */ }
      if (options.onRender) options.onRender(state, org);
    }

    function closeMenus(except) {
      $$('.menu.is-open').forEach((m) => {
        if (m === except) return;
        m.classList.remove('is-open');
        $$(`[data-action="menu"][data-target="${m.dataset.menu}"]`).forEach((t) => t.setAttribute('aria-expanded', 'false'));
      });
    }

    function setNav(open) {
      root.classList.toggle('nav-open', open);
      $$('[data-action="nav"]').forEach((b) => b.setAttribute('aria-expanded', String(open)));
    }

    function toggleAssistant(trigger) {
      state.ai = !state.ai;
      render();
      if (state.ai) {
        lastTrigger = trigger || null;
        const input = document.getElementById('ai-input');
        if (input) setTimeout(() => input.focus({ preventScroll: true }), 60);
      } else if (lastTrigger && document.body.contains(lastTrigger)) {
        lastTrigger.focus();
      }
    }

    document.addEventListener('click', (event) => {
      const el = event.target.closest('[data-action]');
      if (!el || el.tagName === 'FORM') {
        if (!event.target.closest('.menu')) closeMenus();
        return;
      }
      const action = el.dataset.action;
      if (el.tagName === 'A') event.preventDefault();
      switch (action) {
        case 'go':
          state.page = el.dataset.page;
          closeMenus();
          setNav(false);
          render();
          { const h = document.getElementById('page-title'); if (h) { h.tabIndex = -1; h.focus({ preventScroll: true }); } }
          break;
        case 'filter':
          state.filter = el.dataset.value;
          render();
          { const b = document.querySelector(`[data-action="filter"][data-value="${state.filter}"]`); if (b) b.focus(); }
          break;
        case 'org':
          state.org = el.dataset.org;
          closeMenus();
          render();
          root.classList.remove('org-changed');
          void root.offsetWidth;
          root.classList.add('org-changed');
          break;
        case 'collapse':
          state.collapsed = !state.collapsed;
          render();
          break;
        case 'assistant':
          closeMenus();
          setNav(false);
          toggleAssistant(el);
          break;
        case 'nav':
          setNav(!root.classList.contains('nav-open'));
          break;
        case 'menu': {
          const menu = document.querySelector(`.menu[data-menu="${el.dataset.target}"]`);
          const open = !menu.classList.contains('is-open');
          closeMenus(menu);
          menu.classList.toggle('is-open', open);
          el.setAttribute('aria-expanded', String(open));
          if (open) { const first = menu.querySelector('button'); if (first) first.focus({ preventScroll: true }); }
          break;
        }
        case 'theme':
          state.theme = el.dataset.value;
          render();
          { const b = document.querySelector(`[data-action="theme"][data-value="${state.theme}"]`); if (b) b.focus(); }
          break;
        case 'dismiss-proto':
          document.querySelector('.proto').hidden = true;
          break;
        default:
          break;
      }
    });

    document.addEventListener('submit', (event) => {
      const form = event.target.closest('[data-action="ask"]');
      if (!form) return;
      event.preventDefault();
      const input = form.querySelector('textarea');
      const text = input.value.trim();
      if (!text) return;
      const thread = document.querySelector('[data-slot="thread"]');
      thread.insertAdjacentHTML(
        'beforeend',
        `<div class="msg msg-user">${esc(text)}</div><div class="msg msg-ai"><div class="msg-meta">${icon('sparkles', 14)}Prototype</div><p>The assistant is not connected in this prototype. In the product, it answers from your knowledge base and lists its sources.</p></div>`,
      );
      input.value = '';
      thread.scrollTop = thread.scrollHeight;
    });

    document.addEventListener('keydown', (event) => {
      const typing = /^(INPUT|TEXTAREA|SELECT)$/.test(event.target.tagName);
      if (event.key === 'Escape') {
        if (document.querySelector('.menu.is-open')) return closeMenus();
        if (root.classList.contains('nav-open')) return setNav(false);
        if (state.ai) return toggleAssistant();
      }
      if (typing || event.metaKey || event.ctrlKey || event.altKey) return;
      if (event.key === '[' && !mobile.matches) {
        state.collapsed = !state.collapsed;
        render();
      }
      if (event.key === 'j' || event.key === 'J') toggleAssistant();
    });
    document.addEventListener('keydown', (event) => {
      if (event.target.id === 'ai-input' && event.key === 'Enter' && !event.shiftKey) {
        event.preventDefault();
        event.target.form.requestSubmit();
      }
    });

    // Prototype switcher (not part of the product).
    const names = ['Console', 'Canvas', 'Rail'];
    document.body.insertAdjacentHTML(
      'beforeend',
      `<nav class="proto" aria-label="Prototype directions">
        <span class="proto-title">Prototype</span>
        ${names.map((n, i) => `<a href="dir-${i + 1}-${n.toLowerCase()}.html" ${i + 1 === options.number ? 'aria-current="page"' : ''}>${i + 1} · ${n}</a>`).join('')}
        <button type="button" data-action="dismiss-proto" aria-label="Hide prototype switcher">${icon('x', 14)}</button>
      </nav>`,
    );

    // Screenshot helpers: ?org=lumen&ai=1&collapsed=1&theme=dark&page=members&nav=1&proto=0
    const params = new URLSearchParams(location.search);
    if (params.has('org')) state.org = params.get('org');
    if (params.has('page')) state.page = params.get('page');
    if (params.has('theme')) state.theme = params.get('theme');
    if (params.has('ai')) state.ai = params.get('ai') === '1';
    if (params.has('collapsed')) state.collapsed = params.get('collapsed') === '1';
    if (params.get('proto') === '0') document.querySelector('.proto').hidden = true;
    render();
    if (params.get('nav') === '1') setNav(true);
    if (params.get('menu')) {
      const t = document.querySelector(`[data-action="menu"][data-target="${params.get('menu')}"]`);
      if (t) t.click();
    }
    requestAnimationFrame(() => root.classList.add('is-ready'));
  }

  window.VDShell = { mount, icon, SYMBOL };
})();
