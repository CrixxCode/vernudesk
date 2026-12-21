/*
 * VernuDesk — ticket screen prototypes (VD-S2-06).
 * One model for the three layouts (page, split, drawer); only the arrangement changes.
 * The rules mirror the backend as built in VD-S2-02 to VD-S2-05: guided status transitions
 * (VD-041), priority at creation only for staff (VD-040), public comments and internal notes
 * (VD-042), closed tickets accept internal notes only, attachments up to 5 per request and
 * 10 MB each (ADR-0009). Everything is sample data held in memory; nothing talks to the API.
 */
(function () {
  'use strict';

  const root = document.documentElement;
  const LAYOUT = root.dataset.layout || 'page';
  const LAYOUTS = [
    ['page', 'Page'],
    ['split', 'Split'],
    ['drawer', 'Drawer'],
  ];
  const LAYOUT_NUMBER = LAYOUTS.findIndex(([id]) => id === LAYOUT) + 1;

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
    monitor: '<rect width="20" height="14" x="2" y="3" rx="2"/><line x1="8" x2="16" y1="21" y2="21"/><line x1="12" x2="12" y1="17" y2="21"/>',
    logout: '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" x2="9" y1="12" y2="12"/>',
    x: '<path d="M18 6 6 18"/><path d="m6 6 12 12"/>',
    menu: '<line x1="4" x2="20" y1="12" y2="12"/><line x1="4" x2="20" y1="6" y2="6"/><line x1="4" x2="20" y1="18" y2="18"/>',
    up: '<path d="m5 12 7-7 7 7"/><path d="M12 19V5"/>',
    file: '<path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z"/><path d="M14 2v4a2 2 0 0 0 2 2h4"/>',
    image: '<rect width="18" height="18" x="3" y="3" rx="2" ry="2"/><circle cx="9" cy="9" r="2"/><path d="m21 15-3.086-3.086a2 2 0 0 0-2.828 0L6 21"/>',
    clip: '<path d="m21.44 11.05-9.19 9.19a6 6 0 0 1-8.49-8.49l8.57-8.57A4 4 0 1 1 18 8.84l-8.59 8.57a2 2 0 0 1-2.83-2.83l8.49-8.48"/>',
    lock: '<rect width="18" height="11" x="3" y="11" rx="2" ry="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>',
    message: '<path d="M7.9 20A9 9 0 1 0 4 16.1L2 22Z"/>',
    left: '<path d="m12 19-7-7 7-7"/><path d="M19 12H5"/>',
    alert: '<circle cx="12" cy="12" r="10"/><line x1="12" x2="12" y1="8" y2="12"/><line x1="12" x2="12.01" y1="16" y2="16"/>',
    info: '<circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/>',
    refresh: '<path d="M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8"/><path d="M21 3v5h-5"/><path d="M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16"/><path d="M8 16H3v5"/>',
    send: '<path d="M14.536 21.686a.5.5 0 0 0 .937-.024l6.5-19a.496.496 0 0 0-.635-.635l-19 6.5a.5.5 0 0 0-.024.937l7.93 3.18a2 2 0 0 1 1.112 1.11z"/><path d="m21.854 2.147-10.94 10.939"/>',
  };
  const SYMBOL =
    '<svg viewBox="8 12 96 72" aria-hidden="true" focusable="false"><path d="M8 14 H39 L73 66 L62 84 H52 Z" fill="#6D5CE7"/><path d="M78 12 H104 L77 55 L63 34 Z" fill="#A99AFB"/></svg>';

  function icon(name, size) {
    const s = size || 18;
    return `<svg width="${s}" height="${s}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">${ICONS[name]}</svg>`;
  }
  const esc = (v) =>
    String(v).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);

  // ---- Roles (ADR-0006, matrix v1, only what these screens use) ----
  const ROLE_LABEL = { OWNER: 'Owner', ADMIN: 'Admin', AGENT: 'Agent', CUSTOMER: 'Customer' };
  const STAFF_PERMS = [
    'tickets:create', 'tickets:read_all', 'tickets:update', 'tickets:assign', 'ticket_comments:create_public',
    'ticket_comments:internal', 'ticket_attachments:upload', 'ticket_attachments:download', 'members:read',
  ];
  const PERMS = {
    OWNER: [...STAFF_PERMS, 'invitations:read'],
    ADMIN: [...STAFF_PERMS, 'invitations:read'],
    AGENT: STAFF_PERMS,
    CUSTOMER: ['tickets:create', 'tickets:read_own', 'ticket_comments:create_public', 'ticket_attachments:upload', 'ticket_attachments:download'],
  };
  const ORGS = [
    { id: 'northwind', name: 'Northwind Support', initials: 'NS', role: 'AGENT' },
    { id: 'demo', name: 'Demo Organization', initials: 'DO', role: 'OWNER' },
    { id: 'lumen', name: 'Lumen Clinics', initials: 'LC', role: 'CUSTOMER' },
  ];
  const ME = 'Alex Rivera';
  const ACCOUNT = { name: ME, email: 'alex.rivera@example.com', initials: 'AR' };
  const STAFF = {
    northwind: [ME, 'Sam Okafor', 'Lucía Méndez', 'Dana Brooks', 'Jordan Blake'],
    demo: [ME, 'Dana Brooks', 'Sam Okafor'],
    lumen: ['Nora Patel', 'Ivan Petrov', 'Grace Kim'],
  };

  // ---- Ticket rules, as the backend enforces them ----
  const STATUS = {
    NEW: ['New', 'tone-info'],
    IN_PROGRESS: ['In progress', 'tone-warning'],
    RESOLVED: ['Resolved', 'tone-success'],
    CLOSED: ['Closed', 'tone-neutral'],
  };
  const NEXT = { NEW: ['IN_PROGRESS', 'RESOLVED'], IN_PROGRESS: ['RESOLVED'], RESOLVED: ['IN_PROGRESS', 'CLOSED'], CLOSED: [] };
  const transitionLabel = (from, to) =>
    to === 'IN_PROGRESS' ? (from === 'RESOLVED' ? 'Reopen' : 'Start work') : to === 'RESOLVED' ? 'Resolve' : 'Close ticket';
  const PRIORITY = { LOW: ['Low', 1, 'tone-neutral'], MEDIUM: ['Medium', 2, 'tone-warning'], HIGH: ['High', 3, 'tone-danger'] };
  const FILE_TYPES = ['pdf', 'png', 'jpg', 'jpeg', 'webp', 'txt', 'log', 'csv'];
  const MAX_FILE = 10 * 1024 * 1024;
  const MAX_FILES = 5;
  const FILE_RULE = 'PDF, PNG, JPEG, WebP or text (.txt, .log, .csv). Up to 5 files, 10 MB each.';

  // ---- Sample data ----
  const f = (name, size) => ({ name, size });
  function seed(orgId) {
    if (orgId === 'lumen') {
      return [
        {
          id: 214, subject: 'Appointment reminders arrive twice', requester: ME, status: 'IN_PROGRESS', priority: 'MEDIUM',
          assignee: 'Nora Patel', created: 'Dec 20, 16:05', updated: '1 h ago',
          description: 'Since Monday our patients get every appointment reminder twice, about a minute apart. It happens for both clinics. I attached one of the messages a patient forwarded to us.',
          files: [f('reminder-forwarded.png', 184320)],
          comments: [
            { id: 1, author: 'Nora Patel', staff: true, visibility: 'PUBLIC', when: 'Yesterday, 17:20', body: 'Thanks, Alex. I can see the duplicates for both clinics. Could you tell me whether you changed the reminder schedule last week?', files: [] },
            { id: 2, author: ME, staff: false, visibility: 'PUBLIC', when: 'Yesterday, 17:41', body: 'We added a second reminder 2 hours before each appointment, but we kept the one the day before.', files: [] },
            { id: 3, author: 'Nora Patel', staff: true, visibility: 'PUBLIC', when: '1 h ago', body: 'That explains it: the new rule was saved twice. I removed the duplicate, so from tomorrow each patient gets one reminder the day before and one 2 hours before. I will keep this request open until you confirm.', files: [f('reminder-rules.pdf', 96256)] },
          ],
        },
        { id: 209, subject: 'Update the billing address on our contract', requester: ME, status: 'NEW', priority: 'MEDIUM', assignee: null, created: 'Yesterday, 10:12', updated: 'Yesterday', description: 'We moved our main office. The new address is in the attached letter.', files: [f('new-address.pdf', 51200)], comments: [] },
        { id: 188, subject: 'Access for a new reception employee', requester: ME, status: 'RESOLVED', priority: 'MEDIUM', assignee: 'Ivan Petrov', created: 'Dec 17, 08:30', updated: '3 days ago', description: 'Our new receptionist starts on Monday and needs access to the appointment calendar.', files: [], comments: [{ id: 4, author: 'Ivan Petrov', staff: true, visibility: 'PUBLIC', when: 'Dec 18, 09:02', body: 'Done. She received an invitation and can sign in once she accepts it.', files: [] }] },
        { id: 171, subject: 'Error when uploading a referral letter', requester: ME, status: 'CLOSED', priority: 'MEDIUM', assignee: 'Nora Patel', created: 'Nov 26, 14:44', updated: 'Nov 28', description: 'Uploading a scanned referral letter fails with “file too large”.', files: [], comments: [{ id: 5, author: 'Nora Patel', staff: true, visibility: 'PUBLIC', when: 'Nov 27, 10:15', body: 'Scans over 10 MB are rejected. Scanning at 200 dpi keeps letters well under that limit.', files: [] }] },
      ];
    }
    const others = orgId === 'demo' ? 'Dana Brooks' : 'Sam Okafor';
    return [
      {
        id: 1048, subject: 'Invoice PDF fails to download from the customer portal', requester: 'Maya Chen', status: 'NEW', priority: 'HIGH',
        assignee: null, created: 'Today, 09:12', updated: '4 min ago',
        description: 'When I click “Download invoice” for November, the browser shows an empty page. October still works. We need the invoice for our month-end close on Friday.',
        files: [f('screenshot-empty-page.png', 248832), f('browser-console.txt', 3072)], comments: [],
      },
      { id: 1047, subject: 'Add a second billing contact to our account', requester: 'Jonas Weber', status: 'NEW', priority: 'LOW', assignee: null, created: 'Today, 08:55', updated: '18 min ago', description: 'Please add our controller as a second billing contact so she also receives invoices.', files: [], comments: [] },
      {
        id: 1045, subject: 'Password reset email never arrives', requester: 'Priya Nair', status: 'IN_PROGRESS', priority: 'HIGH',
        assignee: ME, created: 'Today, 08:20', updated: '32 min ago',
        description: 'I requested a password reset three times this morning and none of the emails arrived. I checked spam. My colleagues receive theirs.',
        files: [],
        comments: [
          { id: 11, author: ME, staff: true, visibility: 'PUBLIC', when: 'Today, 08:41', body: 'Hi Priya, thanks for checking spam already. Could you confirm the address you use to sign in? I will look at the delivery log for it.', files: [] },
          { id: 12, author: 'Priya Nair', staff: false, visibility: 'PUBLIC', when: 'Today, 08:47', body: 'It is the address on my profile, the one ending in @lumen-health.example.', files: [] },
          { id: 13, author: ME, staff: true, visibility: 'INTERNAL', when: 'Today, 09:05', body: 'Delivery log shows hard bounces from their mail server since yesterday. Probably their new spam filter. Asking Sam to confirm before we tell the customer.', files: [f('delivery-log.csv', 12288)] },
          { id: 14, author: others, staff: true, visibility: 'INTERNAL', when: '32 min ago', body: 'Confirmed: the bounce says “sender not allowed”. They need to allow our sending domain.', files: [] },
        ],
      },
      { id: 1044, subject: 'Agents cannot see attachments on older requests', requester: 'Tomás Silva', status: 'IN_PROGRESS', priority: 'MEDIUM', assignee: 'Sam Okafor', created: 'Today, 07:58', updated: '1 h ago', description: 'Files on requests from before November show a broken icon.', files: [], comments: [] },
      { id: 1041, subject: 'Question about data retention for closed requests', requester: 'Hana Kobayashi', status: 'NEW', priority: 'MEDIUM', assignee: null, created: 'Today, 07:10', updated: '2 h ago', description: 'How long do you keep closed requests and their files?', files: [], comments: [] },
      { id: 1039, subject: "Export of last quarter's requests", requester: 'Leo Martin', status: 'IN_PROGRESS', priority: 'LOW', assignee: ME, created: 'Today, 06:30', updated: '3 h ago', description: 'Could you send us a CSV with all requests from July to September?', files: [], comments: [] },
      { id: 1036, subject: 'Wrong time zone on request timestamps', requester: 'Grace Liu', status: 'NEW', priority: 'MEDIUM', assignee: null, created: 'Today, 04:02', updated: '5 h ago', description: 'Timestamps show UTC instead of our local time.', files: [], comments: [] },
      { id: 1027, subject: 'Portal shows the wrong company logo', requester: 'Elena Rossi', status: 'RESOLVED', priority: 'LOW', assignee: 'Lucía Méndez', created: 'Dec 19, 15:20', updated: 'Yesterday', description: 'Our portal shows the logo of our previous brand.', files: [], comments: [{ id: 21, author: 'Lucía Méndez', staff: true, visibility: 'PUBLIC', when: 'Yesterday, 11:00', body: 'The new logo is live now. Could you reload the portal and confirm?', files: [] }] },
      { id: 1019, subject: 'Cancel the duplicate invoice from November', requester: 'Jonas Weber', status: 'CLOSED', priority: 'MEDIUM', assignee: others, created: 'Dec 2, 10:00', updated: 'Dec 4', description: 'We received the same invoice twice.', files: [], comments: [{ id: 22, author: others, staff: true, visibility: 'PUBLIC', when: 'Dec 3, 09:30', body: 'The duplicate is cancelled and a credit note is on its way.', files: [] }] },
    ];
  }
  const DB = {};
  const ticketsOf = (orgId) => (DB[orgId] = DB[orgId] || seed(orgId));

  const FILTERS = [
    { id: 'open', label: 'Open', test: (t) => t.status === 'NEW' || t.status === 'IN_PROGRESS' },
    { id: 'mine', label: 'Assigned to me', test: (t) => t.assignee === ME && t.status !== 'CLOSED' },
    { id: 'unassigned', label: 'Unassigned', test: (t) => !t.assignee && t.status !== 'CLOSED' },
    { id: 'all', label: 'All', test: () => true },
  ];

  // ---- State ----
  const storeKey = `vd-tickets-${LAYOUT}`;
  const mobile = window.matchMedia('(max-width: 760px)');
  const narrowSplit = window.matchMedia('(max-width: 860px)');
  let state = { org: 'northwind', page: 'tickets', panel: null, ticketId: null, filter: 'open', collapsed: false, theme: 'system', ai: false, sim: 'normal' };
  try {
    const saved = JSON.parse(localStorage.getItem(storeKey) || '{}');
    ['org', 'filter', 'collapsed', 'theme'].forEach((k) => { if (k in saved) state[k] = saved[k]; });
  } catch (_) { /* prototype only */ }
  let compose = { mode: 'PUBLIC', text: '', files: [], errors: [], error: '' };
  let form = { subject: '', description: '', priority: 'MEDIUM', files: [], fileErrors: [], errors: null };
  let confirmClose = false;
  let freshComment = null;
  let detailAnimated = null;
  let lastOpener = null;

  const currentOrg = () => ORGS.find((o) => o.id === state.org) || ORGS[0];
  const permsOf = (org) => new Set(PERMS[org.role]);
  const isStaff = (perms) => perms.has('tickets:read_all');
  const currentTicket = () => ticketsOf(state.org).find((t) => t.id === state.ticketId) || null;
  function visibleTickets(perms) {
    const all = ticketsOf(state.org);
    if (!isStaff(perms)) return all.filter((t) => t.requester === ME);
    const filter = FILTERS.find((x) => x.id === state.filter) || FILTERS[0];
    return all.filter(filter.test);
  }

  // ---- Small renderers ----
  const initials = (name) => name.split(/\s+/).map((p) => p[0]).slice(0, 2).join('');
  const avatar = (name) => `<span class="avatar">${esc(initials(name))}</span>`;
  const person = (name) => `<span class="person">${avatar(name)}${esc(name)}</span>`;
  const status = (s) => `<span class="badge ${STATUS[s][1]}">${STATUS[s][0]}</span>`;
  function priority(p) {
    const [label, level, tone] = PRIORITY[p];
    const bars = [0, 1, 2]
      .map((i) => `<rect x="${i * 5}" y="${8 - i * 3}" width="3" height="${4 + i * 3}" rx="1" ${i < level ? '' : 'opacity=".25"'}/>`)
      .join('');
    return `<span class="prio ${tone}"><svg width="13" height="12" viewBox="0 0 13 12" fill="currentColor" aria-hidden="true">${bars}</svg>${label}</span>`;
  }
  function size(bytes) {
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
    return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
  }
  const isImage = (name) => /\.(png|jpe?g|webp)$/i.test(name);
  function fileLink(file) {
    return `<li><a class="file" href="#download" data-action="download" title="Download ${esc(file.name)}">${icon(isImage(file.name) ? 'image' : 'file', 16)}<span class="fname">${esc(file.name)}</span><span class="fsize">${size(file.size)}</span></a></li>`;
  }
  function fileChip(file, target, index) {
    return `<li><span class="file">${icon(isImage(file.name) ? 'image' : 'file', 16)}<span class="fname">${esc(file.name)}</span><span class="fsize">${size(file.size)}</span>
      <button class="x" type="button" data-action="remove-file" data-target="${target}" data-index="${index}" aria-label="Remove ${esc(file.name)}">${icon('x', 14)}</button></span></li>`;
  }
  const sampleTag = '<span class="sample-tag">Sample data</span>';
  function empty(iconName, title, text, action) {
    return `<div class="empty"><span class="empty-icon">${icon(iconName, 22)}</span><h2>${esc(title)}</h2><p>${esc(text)}</p>${action || ''}</div>`;
  }
  const newLabel = (perms) => (isStaff(perms) ? 'New ticket' : 'New request');
  const listLabel = (perms) => (isStaff(perms) ? 'Inbox' : 'My requests');
  const newButton = (perms, cls) => `<button class="btn ${cls || 'btn-primary'}" type="button" data-action="new">${icon('plus', 16)}${newLabel(perms)}</button>`;

  // ---- Lists ----
  function loadError() {
    return `<div class="notice is-error" role="alert">${icon('alert', 16)}<p>We couldn't load the tickets. Check your connection and try again.</p>
      <button class="btn btn-secondary btn-sm" type="button" data-action="retry">${icon('refresh', 14)}Try again</button></div>`;
  }
  function listEmpty(perms) {
    if (!isStaff(perms)) return empty('ticket', 'No requests yet', 'Open a request and the support team will answer you here.', newButton(perms));
    const filter = FILTERS.find((x) => x.id === state.filter) || FILTERS[0];
    const text = {
      open: ['No open tickets', 'New requests from customers will appear here.'],
      mine: ['Nothing assigned to you', 'Tickets assigned to you will appear here.'],
      unassigned: ['Every ticket has an owner', 'Unassigned tickets will appear here.'],
      all: ['No tickets yet', 'Requests from customers will appear here.'],
    }[filter.id];
    return empty('inbox', text[0], text[1]);
  }
  function filterBar(perms) {
    if (!isStaff(perms)) return '';
    const all = ticketsOf(state.org);
    const tabs = FILTERS.map(
      (x) => `<button type="button" data-action="filter" data-value="${x.id}" aria-pressed="${x.id === state.filter}">${x.label}<span class="n">${state.sim === 'normal' ? all.filter(x.test).length : ''}</span></button>`,
    ).join('');
    return `<div class="segmented" role="group" aria-label="Filter tickets">${tabs}</div>`;
  }

  function table(perms) {
    const staff = isStaff(perms);
    const hide = LAYOUT === 'drawer' ? ' col-hide-open' : '';
    const head = staff
      ? `<th scope="col">ID</th><th scope="col">Subject</th><th scope="col" class="col-opt${hide}">Requester</th><th scope="col">Status</th><th scope="col" class="col-opt${hide}">Priority</th><th scope="col" class="col-opt${hide}">Assignee</th><th scope="col" class="col-opt${hide}">Updated</th>`
      : `<th scope="col">ID</th><th scope="col">Subject</th><th scope="col">Status</th><th scope="col" class="col-opt">Updated</th>`;
    if (state.sim === 'loading') {
      const cols = staff ? 7 : 4;
      const rows = Array.from({ length: 6 }, () => `<tr>${Array.from({ length: cols }, (_, i) => `<td class="${i > 1 && staff && i !== 3 ? `col-opt${hide}` : ''}"><span class="skeleton" style="width:${i === 1 ? 70 : 60}%"></span></td>`).join('')}</tr>`).join('');
      return `<div class="table-wrap" aria-busy="true"><table class="table"><caption class="sr-only">Loading tickets</caption><thead><tr>${head}</tr></thead><tbody>${rows}</tbody></table></div>`;
    }
    if (state.sim === 'error') return loadError();
    const list = state.sim === 'empty' ? [] : visibleTickets(perms);
    if (!list.length) return listEmpty(perms);
    const rows = list
      .map((t) => {
        const current = (LAYOUT === 'drawer' && state.panel === 'ticket' && t.id === state.ticketId) ? 'aria-current="true"' : '';
        const subject = `<a href="#ticket-${t.id}" data-action="open-ticket" data-id="${t.id}">${esc(t.subject)}</a>`;
        return staff
          ? `<tr class="is-row" data-action="open-ticket" data-id="${t.id}" ${current}>
              <td class="mono">#${t.id}</td><td class="subject">${subject}</td>
              <td class="col-opt${hide}">${person(t.requester)}</td><td>${status(t.status)}</td><td class="col-opt${hide}">${priority(t.priority)}</td>
              <td class="col-opt${hide}">${t.assignee ? person(t.assignee) : '<span class="unassigned">Unassigned</span>'}</td>
              <td class="col-opt muted${hide}">${esc(t.updated)}</td></tr>`
          : `<tr class="is-row" data-action="open-ticket" data-id="${t.id}" ${current}><td class="mono">#${t.id}</td><td class="subject">${subject}</td><td>${status(t.status)}</td><td class="col-opt muted">${esc(t.updated)}</td></tr>`;
      })
      .join('');
    return `<div class="table-wrap"><table class="table"><thead><tr>${head}</tr></thead><tbody>${rows}</tbody></table></div>`;
  }

  function compactList(perms) {
    if (state.sim === 'loading') {
      return `<ul class="list" aria-busy="true">${Array.from({ length: 7 }, () => `<li class="list-item"><span class="skeleton" style="width:85%"></span><span></span><span class="li-meta"><span class="skeleton" style="width:40%"></span></span></li>`).join('')}</ul>`;
    }
    if (state.sim === 'error') return `<div style="padding:14px">${loadError()}</div>`;
    const list = state.sim === 'empty' ? [] : visibleTickets(perms);
    if (!list.length) return `<div style="padding:14px">${listEmpty(perms)}</div>`;
    const staff = isStaff(perms);
    return `<ul class="list">${list
      .map(
        (t) => `<li><a class="list-item" href="#ticket-${t.id}" data-action="open-ticket" data-id="${t.id}" ${state.panel === 'ticket' && t.id === state.ticketId ? 'aria-current="true"' : ''}>
          <span class="li-subject">${esc(t.subject)}</span><span class="li-time">${esc(t.updated)}</span>
          <span class="li-meta"><span class="mono">#${t.id}</span>${status(t.status)}${staff ? priority(t.priority) : ''}${staff ? `<span>${esc(t.requester)}</span>` : ''}</span>
        </a></li>`,
      )
      .join('')}</ul>`;
  }

  // ---- Ticket ----
  function ticketHead(t, level, showId) {
    return `<header class="t-head">
      <div class="t-id">${showId ? `<span class="mono">#${t.id}</span>` : ''}${status(t.status)}${priority(t.priority)}</div>
      <h${level} id="ticket-title" tabindex="-1">${esc(t.subject)}</h${level}>
      <p class="t-sub">Opened by ${esc(t.requester)} · ${esc(t.created)}</p>
    </header>`;
  }

  function staffProps(t, variant, org) {
    const closed = t.status === 'CLOSED';
    const actions = NEXT[t.status]
      .map((to) => {
        const close = to === 'CLOSED';
        return `<button class="btn btn-sm ${close ? 'btn-danger-quiet' : 'btn-secondary'}" type="button" data-action="${close ? 'confirm-close' : 'status'}" data-to="${to}" ${close && confirmClose ? 'aria-expanded="true"' : ''}>${transitionLabel(t.status, to)}</button>`;
      })
      .join('');
    const confirm = confirmClose
      ? `<div class="confirm" role="group" aria-labelledby="confirm-text"><p id="confirm-text">Close #${t.id}? A closed ticket can't be reopened or changed. Only internal notes can be added.</p>
          <div class="prop-actions"><button class="btn btn-sm btn-danger" type="button" data-action="status" data-to="CLOSED">Close ticket</button><button class="btn btn-sm btn-quiet" type="button" data-action="cancel-close">Cancel</button></div></div>`
      : '';
    const staff = STAFF[org.id];
    const options = staff.map((n) => `<option value="${esc(n)}" ${t.assignee === n ? 'selected' : ''}>${esc(n)}${n === ME ? ' (you)' : ''}</option>`).join('');
    const assignMe = !closed && t.assignee !== ME ? `<p class="prop-help"><button class="link-btn" type="button" data-action="assign-me">Assign to me</button></p>` : '';
    const prios = Object.keys(PRIORITY).map((p) => `<option value="${p}" ${t.priority === p ? 'selected' : ''}>${PRIORITY[p][0]}</option>`).join('');
    const statusBlock = `<div class="prop-status">
        <span class="prop-label">${variant === 'side' || !actions ? 'Status' : 'Next step'}</span>
        ${variant === 'side' ? `<div class="prop-value">${status(t.status)}</div>` : ''}
        ${actions ? `<div class="prop-actions">${actions}</div>` : ''}
        ${closed ? `<p class="prop-help">Closed. Status, assignee and priority can't change.</p>` : ''}
      </div>`;
    const facts = `<dl class="facts"><div><dt>Requester</dt><dd>${esc(t.requester)}</dd></div><div><dt>Created</dt><dd>${esc(t.created)}</dd></div><div><dt>Updated</dt><dd>${esc(t.updated)}</dd></div></dl>`;
    const assignee = `<div><label class="prop-label" for="f-assignee">Assignee</label><select class="select" id="f-assignee" data-change="assign" ${closed ? 'disabled' : ''}><option value="">Unassigned</option>${options}</select>${assignMe}</div>`;
    const prio = `<div><label class="prop-label" for="f-priority">Priority</label><select class="select" id="f-priority" data-change="priority" ${closed ? 'disabled' : ''}>${prios}</select></div>`;
    if (variant === 'side') {
      return `<aside class="props" aria-label="Ticket properties">${statusBlock}${confirm}<div class="props-sep"></div>${assignee}${prio}<div class="props-sep"></div>${facts}</aside>`;
    }
    return `<section class="props-bar" aria-label="Ticket properties">${statusBlock}${confirm}${assignee}${prio}${facts}</section>`;
  }

  function customerProps(t, variant) {
    const who = t.assignee ? person(t.assignee) : '<span class="muted">Waiting for an agent</span>';
    if (variant === 'side') {
      return `<aside class="props" aria-label="Request details">
        <div><span class="prop-label">Status</span><div class="prop-value">${status(t.status)}</div></div>
        <div><span class="prop-label">Handled by</span><div class="prop-value">${who}</div></div>
        <div class="props-sep"></div>
        <dl class="facts"><div><dt>Priority</dt><dd>${PRIORITY[t.priority][0]}</dd></div><div><dt>Created</dt><dd>${esc(t.created)}</dd></div><div><dt>Updated</dt><dd>${esc(t.updated)}</dd></div></dl>
      </aside>`;
    }
    return `<section class="props-bar" aria-label="Request details">
      <dl class="facts"><div><dt>Handled by</dt><dd>${t.assignee ? esc(t.assignee) : 'Waiting for an agent'}</dd></div><div><dt>Created</dt><dd>${esc(t.created)}</dd></div><div><dt>Updated</dt><dd>${esc(t.updated)}</dd></div></dl>
    </section>`;
  }

  function thread(t, perms) {
    const internal = perms.has('ticket_comments:internal');
    const comments = t.comments.filter((c) => internal || c.visibility === 'PUBLIC');
    const origin = `<li class="post is-origin">
        <div class="post-head">${avatar(t.requester)}<strong>${esc(t.requester)}</strong><span class="muted">opened this · ${esc(t.created)}</span></div>
        <div class="post-body">${esc(t.description)}</div>
        ${t.files.length ? `<ul class="files" aria-label="Files on this ticket">${t.files.map(fileLink).join('')}</ul>` : ''}
      </li>`;
    const posts = comments
      .map((c) => {
        const isInternal = c.visibility === 'INTERNAL';
        const tag = isInternal ? `<span class="tag">${icon('lock', 12)}Internal note</span>` : c.staff && !internal ? '<span class="tag">Support team</span>' : '';
        return `<li class="post${isInternal ? ' is-internal' : ''}${c.id === freshComment ? ' is-new' : ''}">
          <div class="post-head">${avatar(c.author)}<strong>${esc(c.author)}${c.author === ME ? ' <span class="you">You</span>' : ''}</strong>${tag}<span class="muted">${esc(c.when)}</span></div>
          <div class="post-body">${esc(c.body)}</div>
          ${c.files.length ? `<ul class="files" aria-label="Files on this comment">${c.files.map(fileLink).join('')}</ul>` : ''}
        </li>`;
      })
      .join('');
    const count = comments.length;
    return `<h3 class="section-title">Conversation <span class="n">${count ? `${count} ${count === 1 ? 'reply' : 'replies'}` : 'No replies yet'}</span></h3>
      <ol class="thread">${origin}${posts}</ol>`;
  }

  function composer(t, perms) {
    const staff = perms.has('ticket_comments:internal');
    const closed = t.status === 'CLOSED';
    if (closed && !staff) {
      return `<div class="notice">${icon('info', 16)}<p>This request is closed. If you still need help, open a new request.</p>${newButton(perms, 'btn-secondary btn-sm')}</div>`;
    }
    if (closed) compose.mode = 'INTERNAL';
    if (!staff) compose.mode = 'PUBLIC';
    const internal = compose.mode === 'INTERNAL';
    const tabs = staff
      ? `<div class="composer-tabs" role="group" aria-label="Message type">
          <button type="button" data-action="compose-mode" data-mode="PUBLIC" aria-pressed="${!internal}" ${closed ? 'disabled title="A closed ticket accepts internal notes only"' : ''}>${icon('message', 15)}Reply to customer</button>
          <button type="button" data-action="compose-mode" data-mode="INTERNAL" aria-pressed="${internal}">${icon('lock', 15)}Internal note</button>
        </div>`
      : '';
    const hint = closed
      ? 'This ticket is closed. You can still add internal notes.'
      : internal
        ? 'Only staff can see internal notes.'
        : staff
          ? `${esc(t.requester)} will see this reply.`
          : 'The support team will see your reply.';
    const placeholder = internal ? 'Add a note for your team' : staff ? `Reply to ${t.requester}` : 'Write a reply';
    const fileErrors = compose.errors.length ? `<ul class="file-errors" role="alert">${compose.errors.map((e) => `<li>${esc(e)}</li>`).join('')}</ul>` : '';
    return `<form class="composer${internal ? ' is-internal' : ''}" data-action="send" novalidate aria-label="Reply">
      ${tabs}
      <label class="sr-only" for="compose-text">${internal ? 'Internal note' : 'Reply'}</label>
      <textarea id="compose-text" name="body" maxlength="20000" placeholder="${esc(placeholder)}" ${compose.error ? 'aria-invalid="true" aria-describedby="compose-error"' : ''}>${esc(compose.text)}</textarea>
      ${compose.error ? `<p class="field-error" id="compose-error" style="padding:0 14px 8px;margin:0">${esc(compose.error)}</p>` : ''}
      ${compose.files.length ? `<ul class="files" aria-label="Files to attach">${compose.files.map((x, i) => fileChip(x, 'compose', i)).join('')}</ul>` : ''}
      ${fileErrors}
      <div class="composer-foot">
        <button class="icon-btn" type="button" data-action="pick-files" data-target="compose" aria-label="Attach files" title="${FILE_RULE}">${icon('clip', 18)}</button>
        <span class="composer-hint">${hint}</span>
        <kbd class="hide-sm" title="Ctrl + Enter">Ctrl ↵</kbd>
        <button class="btn btn-primary btn-sm" type="submit">${internal ? 'Add note' : 'Send reply'}</button>
      </div>
    </form>`;
  }

  function ticketBody(t, org, perms, variant, level, showId) {
    const staff = isStaff(perms);
    const props = staff ? staffProps(t, variant, org) : customerProps(t, variant);
    if (variant === 'side') {
      return `${ticketHead(t, level, showId)}<div class="ticket-page"><div class="main">${thread(t, perms)}${composer(t, perms)}</div>${props}</div>`;
    }
    return `${ticketHead(t, level, showId)}${props}${thread(t, perms)}${composer(t, perms)}`;
  }

  function newForm(perms, level) {
    const staff = isStaff(perms);
    const e = form.errors || {};
    const summary = form.errors && Object.keys(e).length
      ? `<div class="error-summary" role="alert" tabindex="-1" id="error-summary"><h2>Check ${Object.keys(e).length === 1 ? 'this field' : 'these fields'}</h2><ul>${Object.entries(e).map(([k, v]) => `<li><a href="#f-${k}" data-action="focus" data-target="f-${k}">${esc(v)}</a></li>`).join('')}</ul></div>`
      : '';
    const err = (k) => (e[k] ? `<p class="field-error" id="f-${k}-error">${esc(e[k])}</p>` : '');
    const inv = (k, extra) => (e[k] ? `aria-invalid="true" aria-describedby="f-${k}-error ${extra || ''}"` : extra ? `aria-describedby="${extra}"` : '');
    const prio = staff
      ? `<div class="field"><span class="label" id="f-priority-label">Priority</span>
          <div class="radio-row" role="radiogroup" aria-labelledby="f-priority-label">${Object.keys(PRIORITY).map((p) => `<label><input type="radio" name="priority" value="${p}" ${form.priority === p ? 'checked' : ''}>${PRIORITY[p][0]}</label>`).join('')}</div>
          <p class="field-row">Requests from customers start as Medium. Only staff choose it.</p></div>`
      : '';
    const fileErrors = form.fileErrors.length ? `<ul class="file-errors" role="alert" style="padding:8px 0 0">${form.fileErrors.map((x) => `<li>${esc(x)}</li>`).join('')}</ul>` : '';
    return `<header class="page-head"><div><h${level} id="page-title" tabindex="-1" ${level === 2 ? 'style="font-size:24px;margin:0;font-weight:600;letter-spacing:-0.015em"' : ''}>${newLabel(perms)}</h${level}>
        <p>${staff ? 'Log a request on behalf of the team. You will be its requester.' : 'Describe what happened. The support team will answer you on this request.'}</p></div></header>
      <form class="form" data-action="create" novalidate>
        ${summary}
        <div class="field"><label for="f-subject">Subject</label>
          <input class="input" id="f-subject" name="subject" maxlength="200" autocomplete="off" value="${esc(form.subject)}" ${inv('subject', 'f-subject-count')}>
          ${err('subject')}<div class="field-row"><span>A short summary, like “Invoice PDF won't download”.</span><span class="counter" id="f-subject-count">${form.subject.length}/200</span></div></div>
        <div class="field"><label for="f-description">Description</label>
          <textarea class="textarea" id="f-description" name="description" maxlength="20000" ${inv('description', 'f-description-help')}>${esc(form.description)}</textarea>
          ${err('description')}<div class="field-row"><span id="f-description-help">What you expected, what happened instead, and since when.</span><span class="counter" id="f-description-count">${form.description.length}/20000</span></div></div>
        ${prio}
        <div class="field"><span class="label">Files <span class="opt">(optional)</span></span>
          <div class="dropzone"><button class="btn btn-secondary btn-sm" type="button" data-action="pick-files" data-target="form">${icon('clip', 15)}Add files</button><span>${FILE_RULE}</span></div>
          ${form.files.length ? `<ul class="files" aria-label="Files to attach">${form.files.map((x, i) => fileChip(x, 'form', i)).join('')}</ul>` : ''}
          ${fileErrors}</div>
        <div class="form-actions"><button class="btn btn-primary" type="submit">${staff ? 'Create ticket' : 'Send request'}</button><button class="btn btn-quiet" type="button" data-action="close-panel">Cancel</button></div>
      </form>`;
  }

  function placeholderPage(title, text) {
    return `<header class="page-head"><div><h1 id="page-title" tabindex="-1">${esc(title)}</h1><p>${esc(text)}</p></div></header>
      ${empty('info', 'Not part of this prototype', 'This page already exists in the app (VD-S1-10). These prototypes only cover tickets.')}`;
  }

  // ---- Page content per layout ----
  function renderPage(org, perms) {
    if (state.page === 'home') return placeholderPage('Home', `Your work in ${org.name}.`);
    if (state.page === 'members') return placeholderPage('Members', `People with access to ${org.name}.`);
    if (state.page === 'invitations') return placeholderPage('Invitations', 'Pending invitations.');
    const staff = isStaff(perms);
    const t = currentTicket();
    const animate = (key) => {
      const yes = detailAnimated !== key;
      detailAnimated = key;
      return yes ? ' detail-enter' : '';
    };

    if (LAYOUT === 'page') {
      if (state.panel === 'new') {
        return `<div class="${animate('new').trim()}"><a class="back" href="#list" data-action="close-panel">${icon('left', 16)}${listLabel(perms)}</a>${newForm(perms, 1)}</div>`;
      }
      if (state.panel === 'ticket' && t) {
        return `<div class="${animate(`t${t.id}`).trim()}"><a class="back" href="#list" data-action="close-panel">${icon('left', 16)}${listLabel(perms)}</a>${ticketBody(t, org, perms, 'side', 1, true)}</div>`;
      }
      detailAnimated = null;
      return `<header class="page-head"><div><h1 id="page-title" tabindex="-1">${listLabel(perms)}</h1><p>${staff ? `Requests from ${org.name} customers, most recent first.` : `Requests you opened with ${org.name}.`}</p></div><div class="page-actions">${sampleTag}</div></header>
        <div class="toolbar">${filterBar(perms)}</div>${table(perms)}`;
    }

    if (LAYOUT === 'split') {
      let detail;
      if (state.panel === 'new') detail = `<div class="split-detail-inner${animate('new')}"><a class="back" href="#list" data-action="close-panel">${icon('left', 16)}${listLabel(perms)}</a>${newForm(perms, 2)}</div>`;
      else if (state.panel === 'ticket' && t && state.sim === 'normal') detail = `<div class="split-detail-inner${animate(`t${t.id}`)}"><a class="back" href="#list" data-action="close-panel">${icon('left', 16)}${listLabel(perms)}</a>${ticketBody(t, org, perms, 'bar', 2, true)}</div>`;
      else {
        detailAnimated = null;
        detail = `<div class="split-detail-inner">${state.sim === 'loading' ? '<div aria-busy="true"><span class="skeleton" style="width:30%;margin-bottom:14px"></span><span class="skeleton" style="width:70%;height:22px;margin-bottom:28px"></span><span class="skeleton" style="width:100%;height:120px"></span></div>' : empty('ticket', 'Select a ticket', staff ? 'Choose a ticket from the list to read the conversation and act on it.' : 'Choose a request to read the conversation.')}</div>`;
      }
      return `<div class="split${state.panel ? ' has-detail' : ''}">
        <section class="split-list" aria-labelledby="page-title">
          <div class="split-list-head"><h1 id="page-title" tabindex="-1">${listLabel(perms)}</h1>${filterBar(perms)}</div>
          <div class="split-list-body">${compactList(perms)}</div>
        </section>
        <section class="split-detail" aria-label="${state.panel === 'new' ? newLabel(perms) : 'Ticket'}">${detail}</section>
      </div>`;
    }

    // drawer
    return `<header class="page-head"><div><h1 id="page-title" tabindex="-1">${listLabel(perms)}</h1><p>${staff ? `Requests from ${org.name} customers, most recent first.` : `Requests you opened with ${org.name}.`}</p></div><div class="page-actions">${sampleTag}</div></header>
      <div class="toolbar">${filterBar(perms)}</div>${table(perms)}`;
  }

  function renderTicketCanvas(org, perms) {
    const t = currentTicket();
    if (state.panel === 'new') {
      return `<section class="tc" aria-labelledby="page-title-2">
        <header class="tc-head"><span class="t-id" id="page-title-2">${newLabel(perms)}</span><button class="icon-btn" type="button" data-action="close-panel" aria-label="Close">${icon('x', 18)}</button></header>
        <div class="tc-body">${newForm(perms, 2).replace('id="page-title"', 'id="new-title"')}</div></section>`;
    }
    if (state.panel === 'ticket' && t) {
      return `<section class="tc" aria-labelledby="ticket-title">
        <header class="tc-head"><span class="t-id"><span class="mono">#${t.id}</span></span><button class="icon-btn" type="button" data-action="close-panel" aria-label="Close ticket" title="Close  Esc">${icon('x', 18)}</button></header>
        <div class="tc-body">${ticketBody(t, org, perms, 'bar', 2, false)}</div></section>`;
    }
    return '';
  }

  function renderAssistant(org, perms) {
    const scope = isStaff(perms) ? `Answers use only ${org.name}'s knowledge base.` : `Answers use only articles ${org.name} shares with customers.`;
    return `<section class="ai" aria-labelledby="ai-title">
      <header class="ai-head"><span class="ai-mark">${icon('sparkles', 16)}</span><h2 id="ai-title">Assistant</h2>
        <button class="icon-btn" type="button" data-action="assistant" aria-label="Close assistant">${icon('x', 18)}</button></header>
      <div class="ai-body"><p class="ai-scope">${esc(scope)}</p>${empty('sparkles', 'Arrives in Sprint 4', 'The assistant is not part of the ticket screens. It stays as a second canvas, as in the approved shell.')}</div>
    </section>`;
  }

  function renderNav(perms, active) {
    const support = [{ id: 'home', label: 'Home', icon: 'home' }, { id: 'tickets', label: listLabel(perms), icon: isStaff(perms) ? 'inbox' : 'ticket', count: isStaff(perms) ? ticketsOf(state.org).filter(FILTERS[0].test).length : 0 }];
    const orgItems = [];
    if (perms.has('members:read')) orgItems.push({ id: 'members', label: 'Members', icon: 'users' });
    if (perms.has('invitations:read')) orgItems.push({ id: 'invitations', label: 'Invitations', icon: 'mailplus' });
    const group = (name, items) =>
      `<div class="nav-group" role="group" aria-labelledby="nav-${name}"><div class="nav-label" id="nav-${name}">${name}</div>${items
        .map((i) => `<a class="nav-item" href="#${i.id}" data-action="go" data-page="${i.id}" data-tip="${i.label}" ${i.id === active ? 'aria-current="page"' : ''}>${icon(i.icon, 18)}<span class="nav-text">${i.label}</span>${i.count ? `<span class="nav-count" aria-label="${i.count} open">${i.count}</span>` : ''}</a>`)
        .join('')}</div>`;
    return group('Support', support) + (orgItems.length ? group('Organization', orgItems) : '');
  }

  function renderOrgMenu(current) {
    return `<div class="menu-label">Your organizations</div>${ORGS.map(
      (o) => `<button class="menu-item" type="button" ${o.id === current ? 'aria-current="true"' : ''} data-action="org" data-org="${o.id}"><span class="org-tile">${o.initials}</span><span class="menu-text">${esc(o.name)}<small>${ROLE_LABEL[o.role]}</small></span>${o.id === current ? `<span class="menu-check">${icon('check', 16)}</span>` : ''}</button>`,
    ).join('')}<p class="menu-note">Switch to Lumen Clinics to see the customer view.</p>`;
  }

  function renderUserMenu() {
    const opt = (value, label, ic) => `<button type="button" data-action="theme" data-value="${value}" aria-pressed="${state.theme === value}">${icon(ic, 15)}<span>${label}</span></button>`;
    return `<div class="menu-account"><span class="avatar avatar-lg">${ACCOUNT.initials}</span><span><strong>${ACCOUNT.name}</strong><small>${ACCOUNT.email}</small></span></div>
      <div class="menu-sep"></div><div class="menu-label">Theme</div>
      <div class="theme-switch" role="group" aria-label="Theme">${opt('system', 'System', 'monitor')}${opt('light', 'Light', 'sun')}${opt('dark', 'Dark', 'moon')}</div>
      <div class="menu-sep"></div><button class="menu-item" type="button" data-action="noop">${icon('logout', 16)}<span class="menu-text">Sign out</span></button>`;
  }

  // ---- Shell ----
  function shellMarkup() {
    return `<div class="shell">
      <aside class="side" id="sidebar" aria-label="Sidebar"><div class="side-inner">
        <div class="brand">${SYMBOL}<span class="brand-name">VernuDesk</span></div>
        <nav class="side-nav" data-slot="nav" aria-label="Organization navigation"></nav>
        <div class="side-foot">
          <button class="user-btn" type="button" data-action="menu" data-target="user" aria-controls="user-menu" aria-expanded="false" data-tip="Account and theme"><span class="avatar">${ACCOUNT.initials}</span><span class="user-text">${ACCOUNT.name}</span></button>
          <div class="menu" id="user-menu" data-menu="user" data-slot="user-menu"></div>
        </div>
        <div class="org">
          <button class="org-btn" type="button" data-action="menu" data-target="org" aria-controls="org-menu" aria-expanded="false" data-tip="Switch organization">
            <span class="org-tile" data-slot="org-initials"></span><span class="org-text"><span data-slot="org-name"></span><small data-slot="org-role"></small></span>${icon('updown', 16)}<span class="sr-only">Switch organization</span></button>
          <div class="menu" id="org-menu" data-menu="org" data-slot="org-menu"></div>
        </div>
      </div></aside>
      <div class="scrim" data-action="nav" aria-hidden="true"></div>
      <div class="stage">
        <section class="canvas" aria-label="Workspace">
          <header class="top">
            <button class="icon-btn desktop-only" type="button" data-action="collapse" aria-controls="sidebar" title="Toggle sidebar  [">${icon('panel', 18)}</button>
            <button class="icon-btn only-mobile" type="button" data-action="nav" aria-controls="sidebar" aria-expanded="false" aria-label="Open navigation">${icon('menu', 20)}</button>
            <div class="crumbs" data-slot="crumbs"></div>
            <div class="top-actions">
              <button class="btn btn-ghost" type="button" data-action="assistant" aria-controls="assistant" aria-expanded="false" aria-label="Ask the assistant" aria-keyshortcuts="J">${icon('sparkles', 16)}<span class="hide-sm">Ask</span><kbd>J</kbd></button>
              <button class="btn btn-primary" type="button" data-action="new">${icon('plus', 16)}<span data-slot="new-label"></span></button>
            </div>
          </header>
          <main class="content" id="main"><div class="page" data-slot="page"></div></main>
        </section>
        ${LAYOUT === 'drawer' ? '<aside class="ticket-canvas" id="ticket-canvas" data-slot="ticket-canvas" aria-label="Ticket"></aside>' : ''}
        <aside class="assistant" id="assistant" data-slot="assistant" aria-label="Assistant"></aside>
      </div>
    </div>
    <div class="toasts" role="status" aria-live="polite" data-slot="toasts"></div>
    <input type="file" id="file-picker" multiple hidden accept=".pdf,.png,.jpg,.jpeg,.webp,.txt,.log,.csv">`;
  }

  const $$ = (sel) => Array.from(document.querySelectorAll(sel));
  const slot = (name) => $$(`[data-slot="${name}"]`);

  function crumbs(org, perms) {
    const t = currentTicket();
    const orgPart = `<span class="when-collapsed">${esc(org.name)}</span><span class="sep when-collapsed" aria-hidden="true">/</span>`;
    if (state.page !== 'tickets') return `${orgPart}<strong>${{ home: 'Home', members: 'Members', invitations: 'Invitations' }[state.page]}</strong>`;
    const list = listLabel(perms);
    if (state.panel && (LAYOUT === 'page' || (LAYOUT === 'split' && narrowSplit.matches))) {
      const leaf = state.panel === 'new' ? newLabel(perms) : t ? `#${t.id}` : '';
      return `${orgPart}<a href="#list" data-action="close-panel" style="color:inherit;text-decoration:none">${list}</a><span class="sep" aria-hidden="true">/</span><strong>${leaf}</strong>`;
    }
    return `${orgPart}<strong>${list}</strong>`;
  }

  function render() {
    const org = currentOrg();
    const perms = permsOf(org);
    if (!isStaff(perms) && state.filter !== 'open') state.filter = 'open';
    slot('nav').forEach((el) => (el.innerHTML = renderNav(perms, state.page)));
    slot('org-name').forEach((el) => (el.textContent = org.name));
    slot('org-initials').forEach((el) => (el.textContent = org.initials));
    slot('org-role').forEach((el) => (el.textContent = ROLE_LABEL[org.role]));
    slot('org-menu').forEach((el) => (el.innerHTML = renderOrgMenu(org.id)));
    slot('user-menu').forEach((el) => (el.innerHTML = renderUserMenu()));
    slot('crumbs').forEach((el) => (el.innerHTML = crumbs(org, perms)));
    slot('new-label').forEach((el) => (el.textContent = newLabel(perms)));
    slot('page').forEach((el) => {
      el.innerHTML = renderPage(org, perms);
      el.classList.toggle('page-split', LAYOUT === 'split' && state.page === 'tickets');
    });
    slot('ticket-canvas').forEach((el) => {
      el.innerHTML = renderTicketCanvas(org, perms);
      el.inert = !(state.panel && state.page === 'tickets');
    });
    slot('assistant').forEach((el) => {
      el.innerHTML = renderAssistant(org, perms);
      el.inert = !state.ai;
    });
    root.classList.toggle('is-collapsed', !!state.collapsed);
    root.classList.toggle('ai-open', !!state.ai);
    root.classList.toggle('ticket-open', LAYOUT === 'drawer' && !!state.panel && state.page === 'tickets');
    if (state.theme === 'system') root.removeAttribute('data-theme');
    else root.setAttribute('data-theme', state.theme);
    $$('[data-action="collapse"]').forEach((b) => {
      b.setAttribute('aria-expanded', String(!state.collapsed));
      b.setAttribute('aria-label', state.collapsed ? 'Expand sidebar' : 'Collapse sidebar');
    });
    $$('.top [data-action="assistant"]').forEach((b) => b.setAttribute('aria-expanded', String(!!state.ai)));
    $$('.proto-state').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.value === state.sim)));
    const t = currentTicket();
    const leaf = state.page !== 'tickets' ? state.page : state.panel === 'new' ? newLabel(perms) : state.panel === 'ticket' && t ? `#${t.id}` : listLabel(perms);
    document.title = `${leaf} · ${org.name} — VernuDesk tickets, layout ${LAYOUT_NUMBER}`;
    try {
      localStorage.setItem(storeKey, JSON.stringify({ org: state.org, filter: state.filter, collapsed: state.collapsed, theme: state.theme }));
    } catch (_) { /* prototype only */ }
    freshComment = null;
  }

  function focusId(id) {
    const el = document.getElementById(id);
    if (el) el.focus({ preventScroll: id !== 'error-summary' });
  }
  function scrollTop() {
    const main = document.getElementById('main');
    if (main && LAYOUT === 'page') main.scrollTop = 0;
    const detail = document.querySelector('.split-detail');
    if (detail) detail.scrollTop = 0;
    const tc = document.querySelector('.tc-body');
    if (tc) tc.scrollTop = 0;
  }

  function toast(text) {
    const box = slot('toasts')[0];
    const el = document.createElement('div');
    el.className = 'toast';
    el.innerHTML = `${icon('check', 16)}<span>${esc(text)}</span>`;
    box.appendChild(el);
    setTimeout(() => {
      el.classList.add('is-leaving');
      setTimeout(() => el.remove(), 160);
    }, 2600);
  }

  function resetCompose() {
    compose = { mode: 'PUBLIC', text: '', files: [], errors: [], error: '' };
    confirmClose = false;
  }
  function resetForm() {
    form = { subject: '', description: '', priority: 'MEDIUM', files: [], fileErrors: [], errors: null };
  }

  function openTicket(id, trigger) {
    if (state.ticketId !== id) resetCompose();
    state.page = 'tickets';
    state.panel = 'ticket';
    state.ticketId = id;
    if (LAYOUT === 'drawer') state.ai = false;
    lastOpener = trigger ? `[data-action="open-ticket"][data-id="${id}"]` : null;
    render();
    scrollTop();
    focusId('ticket-title');
  }
  function openNew() {
    resetForm();
    state.page = 'tickets';
    state.panel = 'new';
    if (LAYOUT === 'drawer') state.ai = false;
    render();
    scrollTop();
    focusId('f-subject');
  }
  function closePanel() {
    const wasDrawer = LAYOUT === 'drawer';
    state.panel = null;
    confirmClose = false;
    render();
    const back = lastOpener && document.querySelector(`a${lastOpener}`);
    if (back) back.focus({ preventScroll: !wasDrawer });
    else focusId('page-title');
  }

  function addFiles(target, fileList) {
    const bucket = target === 'compose' ? compose : form;
    const errors = [];
    Array.from(fileList).forEach((file) => {
      const ext = (file.name.split('.').pop() || '').toLowerCase();
      if (!file.name.includes('.') || !FILE_TYPES.includes(ext)) errors.push(`${file.name}: this type of file isn't allowed. Use ${FILE_RULE.split('.')[0]}.`);
      else if (file.size === 0) errors.push(`${file.name}: the file is empty.`);
      else if (file.size > MAX_FILE) errors.push(`${file.name}: the file is larger than 10 MB.`);
      else if (bucket.files.length >= MAX_FILES) errors.push(`${file.name}: you can attach up to 5 files at a time.`);
      else bucket.files.push({ name: file.name, size: file.size });
    });
    if (target === 'compose') compose.errors = errors;
    else form.fileErrors = errors;
  }

  // ---- Events ----
  document.body.insertAdjacentHTML('afterbegin', shellMarkup());
  let pickerTarget = null;
  const picker = document.getElementById('file-picker');
  picker.addEventListener('change', () => {
    if (!pickerTarget) return;
    if (pickerTarget === 'compose') compose.text = document.getElementById('compose-text')?.value ?? compose.text;
    addFiles(pickerTarget, picker.files);
    picker.value = '';
    const target = pickerTarget;
    render();
    const again = document.querySelector(`[data-action="pick-files"][data-target="${target}"]`);
    if (again) again.focus();
  });

  function closeMenus(except) {
    $$('.menu.is-open').forEach((m) => {
      if (m === except) return;
      m.classList.remove('is-open');
      $$(`[data-action="menu"][data-target="${m.dataset.menu}"]`).forEach((b) => b.setAttribute('aria-expanded', 'false'));
    });
  }
  function setNav(open) {
    root.classList.toggle('nav-open', open);
    $$('[data-action="nav"]').forEach((b) => b.setAttribute('aria-expanded', String(open)));
  }
  function captureDrafts() {
    const c = document.getElementById('compose-text');
    if (c) compose.text = c.value;
    const s = document.getElementById('f-subject');
    if (s) form.subject = s.value;
    const d = document.getElementById('f-description');
    if (d) form.description = d.value;
    const p = document.querySelector('input[name="priority"]:checked');
    if (p) form.priority = p.value;
  }

  document.addEventListener('click', (event) => {
    const el = event.target.closest('[data-action]');
    if (!el || el.tagName === 'FORM') {
      if (!event.target.closest('.menu')) closeMenus();
      return;
    }
    // A click on the subject link inside a row is handled once, by the link.
    if (el.tagName === 'TR' && event.target.closest('a, button')) return;
    const action = el.dataset.action;
    if (el.tagName === 'A') event.preventDefault();
    const t = currentTicket();
    switch (action) {
      case 'go':
        state.page = el.dataset.page;
        if (state.page !== 'tickets' || LAYOUT !== 'split') state.panel = null;
        closeMenus();
        setNav(false);
        render();
        focusId('page-title');
        break;
      case 'open-ticket':
        openTicket(Number(el.dataset.id), el);
        break;
      case 'new':
        closeMenus();
        setNav(false);
        openNew();
        break;
      case 'close-panel':
        closePanel();
        break;
      case 'filter':
        state.filter = el.dataset.value;
        render();
        document.querySelector(`[data-action="filter"][data-value="${state.filter}"]`)?.focus();
        break;
      case 'status': {
        const to = el.dataset.to;
        captureDrafts();
        t.status = to;
        t.updated = 'Just now';
        confirmClose = false;
        render();
        toast(`Status changed to ${STATUS[to][0]}`);
        { const next = document.querySelector('.prop-actions .btn'); if (next) next.focus(); else focusId('ticket-title'); }
        break;
      }
      case 'confirm-close':
        captureDrafts();
        confirmClose = true;
        render();
        document.querySelector('.confirm .btn-primary')?.focus();
        break;
      case 'cancel-close':
        confirmClose = false;
        render();
        document.querySelector('[data-action="confirm-close"]')?.focus();
        break;
      case 'assign-me':
        captureDrafts();
        t.assignee = ME;
        t.updated = 'Just now';
        render();
        toast('Assigned to you');
        focusId('f-assignee');
        break;
      case 'compose-mode':
        captureDrafts();
        compose.mode = el.dataset.mode;
        render();
        document.querySelector(`[data-action="compose-mode"][data-mode="${compose.mode}"]`)?.focus();
        break;
      case 'pick-files':
        captureDrafts();
        pickerTarget = el.dataset.target;
        picker.click();
        break;
      case 'remove-file': {
        captureDrafts();
        const bucket = el.dataset.target === 'compose' ? compose : form;
        bucket.files.splice(Number(el.dataset.index), 1);
        const target = el.dataset.target;
        render();
        document.querySelector(`[data-action="pick-files"][data-target="${target}"]`)?.focus();
        break;
      }
      case 'download':
        toast('In the app, the file downloads after the server checks your access');
        break;
      case 'focus':
        focusId(el.dataset.target);
        break;
      case 'sim':
        state.sim = el.dataset.value;
        if (LAYOUT !== 'page' && state.sim !== 'normal') state.panel = state.panel === 'new' ? 'new' : null;
        render();
        break;
      case 'retry':
        state.sim = 'loading';
        render();
        setTimeout(() => { state.sim = 'normal'; render(); }, 900);
        break;
      case 'org':
        state.org = el.dataset.org;
        state.panel = null;
        state.ticketId = null;
        resetCompose();
        closeMenus();
        if (LAYOUT === 'split' && !narrowSplit.matches) selectFirst();
        render();
        break;
      case 'collapse':
        state.collapsed = !state.collapsed;
        render();
        break;
      case 'assistant':
        captureDrafts();
        closeMenus();
        setNav(false);
        state.ai = !state.ai;
        if (state.ai && LAYOUT === 'drawer') state.panel = null;
        render();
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
        if (open) menu.querySelector('button')?.focus({ preventScroll: true });
        break;
      }
      case 'theme':
        state.theme = el.dataset.value;
        render();
        document.querySelector(`[data-action="theme"][data-value="${state.theme}"]`)?.focus();
        break;
      case 'dismiss-proto':
        document.querySelector('.proto').hidden = true;
        break;
      default:
        break;
    }
  });

  document.addEventListener('change', (event) => {
    const el = event.target.closest('[data-change]');
    if (!el) return;
    const t = currentTicket();
    captureDrafts();
    if (el.dataset.change === 'assign') {
      t.assignee = el.value || null;
      t.updated = 'Just now';
      render();
      toast(t.assignee ? `Assigned to ${t.assignee === ME ? 'you' : t.assignee}` : 'Ticket unassigned');
      focusId('f-assignee');
    } else if (el.dataset.change === 'priority') {
      t.priority = el.value;
      t.updated = 'Just now';
      render();
      toast(`Priority changed to ${PRIORITY[t.priority][0]}`);
      focusId('f-priority');
    }
  });

  document.addEventListener('input', (event) => {
    const id = event.target.id;
    if (id === 'f-subject') document.getElementById('f-subject-count').textContent = `${event.target.value.length}/200`;
    if (id === 'f-description') document.getElementById('f-description-count').textContent = `${event.target.value.length}/20000`;
  });

  document.addEventListener('submit', (event) => {
    const formEl = event.target.closest('form[data-action]');
    if (!formEl) return;
    event.preventDefault();
    const org = currentOrg();
    const perms = permsOf(org);
    if (formEl.dataset.action === 'send') {
      captureDrafts();
      const t = currentTicket();
      const text = compose.text.trim();
      if (!text) {
        compose.error = compose.mode === 'INTERNAL' ? 'Write the note before adding it.' : 'Write a reply before sending it.';
        render();
        focusId('compose-text');
        return;
      }
      const id = Date.now();
      t.comments.push({ id, author: ME, staff: isStaff(perms), visibility: compose.mode, when: 'Just now', body: text, files: compose.files });
      t.updated = 'Just now';
      const wasInternal = compose.mode === 'INTERNAL';
      const keepMode = compose.mode;
      resetCompose();
      compose.mode = keepMode;
      freshComment = id;
      render();
      toast(wasInternal ? 'Internal note added' : 'Reply sent');
      focusId('compose-text');
    }
    if (formEl.dataset.action === 'create') {
      captureDrafts();
      const errors = {};
      if (!form.subject.trim()) errors.subject = 'Enter a subject.';
      if (!form.description.trim()) errors.description = 'Describe the problem.';
      if (Object.keys(errors).length) {
        form.errors = errors;
        render();
        focusId('error-summary');
        return;
      }
      const list = ticketsOf(state.org);
      const id = Math.max(...list.map((x) => x.id)) + 1;
      list.unshift({
        id, subject: form.subject.trim(), description: form.description.trim(), requester: ME, status: 'NEW',
        priority: isStaff(perms) ? form.priority : 'MEDIUM', assignee: null, created: 'Just now', updated: 'Just now',
        files: form.files, comments: [],
      });
      if (isStaff(perms)) state.filter = 'open';
      resetForm();
      openTicket(id);
      toast(`${isStaff(perms) ? 'Ticket' : 'Request'} #${id} created`);
    }
  });

  document.addEventListener('keydown', (event) => {
    if (event.target.id === 'compose-text' && event.key === 'Enter' && (event.ctrlKey || event.metaKey)) {
      event.preventDefault();
      event.target.form.requestSubmit();
      return;
    }
    const typing = /^(INPUT|TEXTAREA|SELECT)$/.test(event.target.tagName);
    if (event.key === 'Escape') {
      if (document.querySelector('.menu.is-open')) return closeMenus();
      if (root.classList.contains('nav-open')) return setNav(false);
      if (confirmClose) { confirmClose = false; render(); return; }
      if (state.ai) { state.ai = false; render(); return; }
      if (LAYOUT === 'drawer' && state.panel) return closePanel();
    }
    if (typing || event.metaKey || event.ctrlKey || event.altKey) return;
    if (event.key === '[' && !mobile.matches) { state.collapsed = !state.collapsed; render(); }
    if (event.key === 'j' || event.key === 'J') { state.ai = !state.ai; if (state.ai && LAYOUT === 'drawer') state.panel = null; render(); }
  });

  function selectFirst() {
    const org = currentOrg();
    const first = visibleTickets(permsOf(org))[0];
    if (first) { state.panel = 'ticket'; state.ticketId = first.id; }
  }

  // Prototype switcher (not part of the product).
  document.body.insertAdjacentHTML(
    'beforeend',
    `<nav class="proto" aria-label="Prototype layouts">
      <span class="proto-title">Tickets</span>
      ${LAYOUTS.map(([id, name], i) => `<a href="dir-${i + 1}-${id}.html" ${id === LAYOUT ? 'aria-current="page"' : ''}>${i + 1} · ${name}</a>`).join('')}
      <span class="proto-states" style="display:contents"><span class="proto-sep" aria-hidden="true"></span>
      ${[['normal', 'Data'], ['loading', 'Loading'], ['empty', 'Empty'], ['error', 'Error']].map(([v, l]) => `<button class="proto-state" type="button" data-action="sim" data-value="${v}" aria-pressed="false">${l}</button>`).join('')}</span>
      <button type="button" data-action="dismiss-proto" aria-label="Hide prototype switcher">${icon('x', 14)}</button>
    </nav>`,
  );

  // Screenshot helpers: ?org=lumen&id=214&new=1&mode=INTERNAL&sim=empty&theme=dark&collapsed=1&ai=1&proto=0&close=1
  const params = new URLSearchParams(location.search);
  if (params.has('org')) state.org = params.get('org');
  if (params.has('theme')) state.theme = params.get('theme');
  if (params.has('collapsed')) state.collapsed = params.get('collapsed') === '1';
  if (params.has('sim')) state.sim = params.get('sim');
  if (params.has('filter')) state.filter = params.get('filter');
  if (LAYOUT === 'split' && !narrowSplit.matches) selectFirst();
  if (params.has('id')) { state.panel = 'ticket'; state.ticketId = Number(params.get('id')); }
  if (params.get('new') === '1') state.panel = 'new';
  if (params.has('mode')) compose.mode = params.get('mode');
  if (params.get('close') === '1') confirmClose = true;
  if (params.get('ai') === '1') state.ai = true;
  if (params.get('proto') === '0') document.querySelector('.proto').hidden = true;
  if (params.get('text')) compose.text = params.get('text');
  render();
  requestAnimationFrame(() => root.classList.add('is-ready'));
})();
