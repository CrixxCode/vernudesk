/*
 * VernuDesk — knowledge library prototypes (VD-S3-07), part 1: sample data and small renderers.
 * The rules mirror the backend as built in VD-S3-02 to VD-S3-06:
 * - knowledge:manage (owner, admin) sees the whole library, drafts and indexing included;
 * - knowledge:read_internal (staff) reads published documents of any visibility;
 * - knowledge:read_shared (customers) reads published documents shared with customers;
 * - new documents are drafts; only a change of title, text or file sends one back to be indexed;
 * - PDF files up to 20 MB; deleting is for good (VD-045).
 * Everything is sample data held in memory; nothing talks to the API.
 */
window.KB = (function () {
  'use strict';

  const ICONS = {
    home: '<path d="M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8"/><path d="M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>',
    inbox: '<polyline points="22 12 16 12 14 15 10 15 8 12 2 12"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/>',
    ticket: '<path d="M2 9a3 3 0 0 1 0 6v2a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-2a3 3 0 0 1 0-6V7a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z"/><path d="M13 5v2"/><path d="M13 17v2"/><path d="M13 11v2"/>',
    book: '<path d="M12 7v14"/><path d="M3 18a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h5a4 4 0 0 1 4 4 4 4 0 0 1 4-4h5a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1h-6a3 3 0 0 0-3 3 3 3 0 0 0-3-3z"/>',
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
    article: '<path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z"/><path d="M14 2v4a2 2 0 0 0 2 2h4"/><path d="M10 9H8"/><path d="M16 13H8"/><path d="M16 17H8"/>',
    pdf: '<path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z"/><path d="M14 2v4a2 2 0 0 0 2 2h4"/>',
    upload: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="17 8 12 3 7 8"/><line x1="12" x2="12" y1="3" y2="15"/>',
    download: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" x2="12" y1="15" y2="3"/>',
    trash: '<path d="M3 6h18"/><path d="M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6"/><path d="M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2"/>',
    search: '<circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/>',
    pencil: '<path d="M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z"/><path d="m15 5 4 4"/>',
    globe: '<circle cx="12" cy="12" r="10"/><path d="M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20"/><path d="M2 12h20"/>',
    lock: '<rect width="18" height="11" x="3" y="11" rx="2" ry="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>',
    left: '<path d="m12 19-7-7 7-7"/><path d="M19 12H5"/>',
    alert: '<circle cx="12" cy="12" r="10"/><line x1="12" x2="12" y1="8" y2="12"/><line x1="12" x2="12.01" y1="16" y2="16"/>',
    info: '<circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/>',
    refresh: '<path d="M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8"/><path d="M21 3v5h-5"/><path d="M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16"/><path d="M8 16H3v5"/>',
    eye: '<path d="M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0"/><circle cx="12" cy="12" r="3"/>',
    eyeoff: '<path d="M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49"/><path d="M14.084 14.158a3 3 0 0 1-4.242-4.242"/><path d="M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143"/><path d="m2 2 20 20"/>',
  };
  const SYMBOL =
    '<svg viewBox="8 12 96 72" aria-hidden="true" focusable="false"><path d="M8 14 H39 L73 66 L62 84 H52 Z" fill="#6D5CE7"/><path d="M78 12 H104 L77 55 L63 34 Z" fill="#A99AFB"/></svg>';
  const icon = (name, size) =>
    `<svg width="${size || 18}" height="${size || 18}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">${ICONS[name]}</svg>`;
  const esc = (v) =>
    String(v).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);

  // ---- Roles (ADR-0006, matrix v1, only what these screens use) ----
  const ROLE_LABEL = { OWNER: 'Owner', ADMIN: 'Admin', AGENT: 'Agent', CUSTOMER: 'Customer' };
  const PERMS = {
    OWNER: ['knowledge:manage', 'knowledge:read_internal', 'knowledge:read_shared', 'tickets:read_all', 'members:read', 'invitations:read'],
    ADMIN: ['knowledge:manage', 'knowledge:read_internal', 'knowledge:read_shared', 'tickets:read_all', 'members:read', 'invitations:read'],
    AGENT: ['knowledge:read_internal', 'knowledge:read_shared', 'tickets:read_all', 'members:read'],
    CUSTOMER: ['knowledge:read_shared', 'tickets:read_own'],
  };
  const ORGS = [
    { id: 'demo', name: 'Demo Organization', initials: 'DO', role: 'OWNER' },
    { id: 'northwind', name: 'Northwind Support', initials: 'NS', role: 'AGENT' },
    { id: 'lumen', name: 'Lumen Clinics', initials: 'LC', role: 'CUSTOMER' },
  ];
  const ACCOUNT = { name: 'Alex Rivera', email: 'alex.rivera@example.com', initials: 'AR' };

  // ---- Rules, as the backend enforces them ----
  const MAX_TITLE = 200;
  const MAX_BODY = 100000;
  const MAX_PDF = 20 * 1024 * 1024;
  const VISIBILITY = {
    INTERNAL: { short: 'Internal', long: 'Internal', icon: 'lock', help: 'Only staff can read it.' },
    SHARED_WITH_CUSTOMERS: { short: 'Customers', long: 'Shared with customers', icon: 'globe', help: 'Staff and customers can read it.' },
  };
  const PUBLICATION = { PUBLISHED: ['Published', 'tone-success'], DRAFT: ['Draft', 'tone-neutral'] };
  const INDEXING = {
    PENDING: { label: 'Waiting', long: 'Waiting to be indexed', help: 'Indexing starts within a minute.' },
    PROCESSING: { label: 'Indexing', long: 'Indexing', help: 'Reading the text and preparing it for the assistant.' },
    INDEXED: { label: 'Indexed', long: 'Indexed', help: 'The assistant can use it once it is published (Sprint 4).' },
    FAILED: { label: 'Failed', long: 'Indexing failed', help: '' },
  };

  // ---- Sample data ----
  const art = (id, title, visibility, publication, indexing, author, updated, body, extra) =>
    Object.assign({ id, type: 'ARTICLE', title, visibility, publication, indexing, author, created: 'Dec 12', updated, indexedAt: indexing === 'INDEXED' ? 'Dec 21, 10:14' : null, body, error: null }, extra || {});
  const pdf = (id, title, visibility, publication, indexing, author, updated, file, extra) =>
    Object.assign({ id, type: 'PDF', title, visibility, publication, indexing, author, created: 'Dec 10', updated, indexedAt: indexing === 'INDEXED' ? 'Dec 20, 16:40' : null, file, error: null }, extra || {});
  const P = (...ps) => ps.join('\n\n');

  function seed(orgId) {
    if (orgId === 'lumen') {
      return [
        art(31, 'Book an appointment online', 'SHARED_WITH_CUSTOMERS', 'PUBLISHED', 'INDEXED', 'Nora Patel', '2 days ago',
          P('Patients can book from the portal at any time. Choose the clinic, the type of visit and a free slot, then confirm with the code we send by SMS.',
            'Bookings made less than two hours ahead go to the reception queue and are confirmed by phone.')),
        pdf(32, 'Patient portal guide', 'SHARED_WITH_CUSTOMERS', 'PUBLISHED', 'INDEXED', 'Ivan Petrov', 'Dec 18', { name: 'patient-portal-guide.pdf', size: 3460000 }),
        art(33, 'Reschedule or cancel a visit', 'SHARED_WITH_CUSTOMERS', 'PUBLISHED', 'INDEXED', 'Nora Patel', 'Dec 15',
          P('Open the visit in the portal and choose Reschedule or Cancel. Cancelling less than 24 hours ahead may be charged, as agreed in your contract.')),
        art(34, 'Handling duplicate reminders', 'INTERNAL', 'PUBLISHED', 'INDEXED', 'Nora Patel', 'Yesterday', P('Internal procedure.')),
        art(35, 'Holiday opening hours', 'SHARED_WITH_CUSTOMERS', 'DRAFT', 'INDEXED', 'Grace Kim', 'Today', P('Draft.')),
      ];
    }
    return [
      art(101, 'Reset your password', 'SHARED_WITH_CUSTOMERS', 'PUBLISHED', 'INDEXED', 'Dana Brooks', '2 h ago',
        P('Open the sign-in page and choose “Forgot your password?”. Enter the address you use to sign in and we will send you a link that works for 30 minutes.',
          'If the email does not arrive within five minutes, check your spam folder. Some company filters hold messages from new senders: ask your IT team to allow our sending domain.',
          'For security, the link can only be used once. Request a new one if it expired.')),
      pdf(102, 'Billing guide 2026', 'SHARED_WITH_CUSTOMERS', 'PUBLISHED', 'INDEXED', 'Sam Okafor', 'Yesterday', { name: 'billing-guide-2026.pdf', size: 2516582 }),
      art(103, 'Refund policy', 'SHARED_WITH_CUSTOMERS', 'PUBLISHED', 'PROCESSING', 'Dana Brooks', '4 min ago',
        P('Annual plans can be refunded in full during the first 30 days. After that, we refund the unused months when a plan is cancelled for a documented service problem.',
          'Monthly plans are not refunded, but you can cancel them at any time and keep access until the end of the month.')),
      art(104, 'Escalating a security incident', 'INTERNAL', 'PUBLISHED', 'INDEXED', 'Alex Rivera', 'Dec 19',
        P('Treat any report of unauthorized access, leaked credentials or data exposure as a security incident, even if it looks unlikely.',
          'Assign the ticket to yourself, set the priority to High and add an internal note with what the customer reported. Then call the on-call engineer; do not wait for a reply by email.',
          'Never ask the customer to send passwords, tokens or screenshots that show them.')),
      pdf(105, 'On-call runbook', 'INTERNAL', 'PUBLISHED', 'FAILED', 'Jordan Blake', 'Dec 18', { name: 'oncall-runbook.pdf', size: 1153434 }, { error: 'The PDF is encrypted.' }),
      art(106, 'Export your requests to CSV', 'SHARED_WITH_CUSTOMERS', 'DRAFT', 'PENDING', 'Alex Rivera', '12 min ago',
        P('Owners and administrators can export the requests of a period from Settings. The export includes the subject, status, priority and dates, but not the conversation.')),
      pdf(107, 'Data retention policy', 'INTERNAL', 'DRAFT', 'INDEXED', 'Sam Okafor', 'Dec 16', { name: 'data-retention-policy.pdf', size: 412000 }),
    ];
  }

  // ---- Small renderers ----
  const isManager = (perms) => perms.has('knowledge:manage');
  const readsInternal = (perms) => perms.has('knowledge:read_internal');
  const isStaff = (perms) => perms.has('tickets:read_all');
  const libraryLabel = (perms) => (isStaff(perms) ? 'Knowledge' : 'Help articles');
  const typeLabel = (d) => (d.type === 'PDF' ? 'PDF' : 'Article');

  function size(bytes) {
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
    return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
  }
  const pubBadge = (d) => `<span class="badge ${PUBLICATION[d.publication][1]}">${PUBLICATION[d.publication][0]}</span>`;
  const visTag = (d, long) => `<span class="vis">${icon(VISIBILITY[d.visibility].icon, 14)}${long ? VISIBILITY[d.visibility].long : VISIBILITY[d.visibility].short}</span>`;
  const typeIcon = (d) => `<span class="doc-icon is-${d.type.toLowerCase()}">${icon(d.type === 'PDF' ? 'pdf' : 'article', 16)}${d.type === 'PDF' ? '<b>PDF</b>' : ''}</span>`;

  /** The indexing status; data-idx lets the simulated background job update it in place. */
  function idx(d, variant) {
    const s = INDEXING[d.indexing];
    if (variant === 'block') {
      const when = d.indexing === 'INDEXED' && d.indexedAt ? ` · ${esc(d.indexedAt)}` : '';
      const help = d.indexing === 'FAILED'
        ? `<p class="idx-error">${esc(d.error || 'The document could not be indexed.')}</p>`
        : `<p class="prop-help">${esc(s.help)}</p>`;
      const action = d.indexing === 'FAILED'
        ? `<button class="btn btn-sm btn-secondary" type="button" data-action="reindex" data-id="${d.id}">${icon('refresh', 14)}Try again</button>`
        : d.indexing === 'INDEXED'
          ? `<button class="link-btn" type="button" data-action="reindex" data-id="${d.id}">Index again</button>`
          : '';
      return `<div class="idx-block" data-idx="${d.id}" data-variant="block"><span class="idx idx-${d.indexing.toLowerCase()}"><span class="dot"></span>${s.long}${when}</span>${help}${action}</div>`;
    }
    return `<span class="idx idx-${d.indexing.toLowerCase()}" data-idx="${d.id}" data-variant="chip"><span class="dot"></span>${s.label}</span>`;
  }

  const paragraphs = (text) => text.split(/\n{2,}/).map((p) => `<p>${esc(p)}</p>`).join('');
  const excerpt = (d) => (d.type === 'PDF' ? `${esc(d.file.name)} · ${size(d.file.size)}` : esc(d.body.split(/\n/)[0].slice(0, 120)) + (d.body.length > 120 ? '…' : ''));

  function fileCard(d, manager) {
    return `<div class="pdf-card">${typeIcon(d)}<span class="pdf-name"><strong>${esc(d.file.name)}</strong><small>${size(d.file.size)} · PDF</small></span>
      <button class="btn btn-sm btn-secondary" type="button" data-action="download">${icon('download', 14)}Download</button>
      ${manager ? `<button class="btn btn-sm btn-quiet" type="button" data-action="replace-file" data-id="${d.id}">${icon('upload', 14)}Replace file</button>` : ''}</div>`;
  }

  function empty(iconName, title, text, action) {
    return `<div class="empty"><span class="empty-icon">${icon(iconName, 22)}</span><h2>${esc(title)}</h2><p>${esc(text)}</p>${action || ''}</div>`;
  }

  return {
    ICONS, SYMBOL, icon, esc, ROLE_LABEL, PERMS, ORGS, ACCOUNT, MAX_TITLE, MAX_BODY, MAX_PDF, VISIBILITY, PUBLICATION, INDEXING,
    seed, isManager, readsInternal, isStaff, libraryLabel, typeLabel, size, pubBadge, visTag, typeIcon, idx, paragraphs, excerpt, fileCard, empty,
  };
})();
