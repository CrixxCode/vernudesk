/*
 * VernuDesk — assistant history prototypes (VD-S5-13, ADR-0015 as accepted in VD-052): two ways to reach
 * saved conversations from the built thread panel (VD-S5-12, evidence under each answer).
 * - Conversations are kept for 30 days after their last message and only their author sees them.
 * - Opening one resumes it: the server reads its last 4 turns; the evidence of older answers stays folded.
 * - Sources are resolved when a conversation opens: one that was unpublished, changed or is no longer
 *   readable shows as unavailable, and the answer stays as it was given.
 * - Deleting is permanent, one conversation or all of them, after a confirmation.
 * - A conversation keeps up to 100 messages: the server answers 409 and the panel offers a new one.
 * Direction A swaps the thread for a list inside the panel. Direction B opens a menu with the recent
 * ones and a sheet to manage them all. Everything is simulated in the browser with sample data.
 */
window.AI = (function () {
  'use strict';
  const K = window.KB;
  const { icon, esc } = K;
  const VARIANT = document.documentElement.dataset.assistant || 'a';
  const MAX = 1000;
  const MEMORY = 4;
  const TITLE = 80;
  const HOUR = 3600e3;
  const DAY = 24 * HOUR;
  const reduced = window.matchMedia('(prefers-reduced-motion: reduce)');
  Object.assign(K.ICONS, {
    quote: '<path d="M16 3a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2 1 1 0 0 1 1 1v1a2 2 0 0 1-2 2 1 1 0 0 0-1 1v2a1 1 0 0 0 1 1 6 6 0 0 0 6-6V5a2 2 0 0 0-2-2z"/><path d="M5 3a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2 1 1 0 0 1 1 1v1a2 2 0 0 1-2 2 1 1 0 0 0-1 1v2a1 1 0 0 0 1 1 6 6 0 0 0 6-6V5a2 2 0 0 0-2-2z"/>',
    send: '<path d="m5 12 7-7 7 7"/><path d="M12 19V5"/>',
    newchat: '<path d="M12 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"/><path d="M18.375 2.625a1 1 0 0 1 3 3l-9.013 9.014a2 2 0 0 1-.853.505l-2.873.84a.5.5 0 0 1-.62-.62l.84-2.873a2 2 0 0 1 .506-.852z"/>',
    messages: '<path d="M14 9a2 2 0 0 1-2 2H6l-4 4V4a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2z"/><path d="M18 9h2a2 2 0 0 1 2 2v11l-4-4h-6a2 2 0 0 1-2-2v-1"/>',
    chevron: '<path d="m6 9 6 6 6-6"/>',
    history: '<path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/><path d="M12 7v5l4 2"/>',
    unlink: '<path d="m18.84 12.25 1.72-1.71h-.02a5.004 5.004 0 0 0-.12-7.07 5.006 5.006 0 0 0-6.95 0l-1.72 1.71"/><path d="m5.17 11.75-1.71 1.71a5.004 5.004 0 0 0 .12 7.07 5.006 5.006 0 0 0 6.95 0l1.71-1.71"/><path d="M8 2v3"/><path d="M2 8h3"/><path d="M16 22v-3"/><path d="M22 16h-3"/>',
  });

  // ---- Sample excerpts: articles by paragraph, PDFs by page (the indexer's chunks) ----
  const PDF_PAGES = {
    102: [
      [2, 'Invoices are issued on the first business day of each month and sent by email to the billing contact of the organization.'],
      [4, 'To change the billing contact or the company details printed on invoices, an owner opens Settings, then Billing, and edits them. Changes apply from the next invoice.'],
    ],
    32: [
      [3, 'To see past visits and download medical reports, open the portal and choose My visits. Reports appear within 48 hours of the visit.'],
      [5, 'If you forget your portal password, choose Forgot password on the sign-in page. The reset link arrives by SMS and works for 15 minutes.'],
    ],
  };
  function chunksOf(d) {
    if (d.type === 'PDF') return (PDF_PAGES[d.id] || []).map(([page, text]) => ({ doc: d, page, text }));
    return d.body.split(/\n{2,}/).map((text) => ({ doc: d, page: null, text }));
  }

  const SCRIPT = {
    staff: ['Hi!', 'How does a customer reset their password?', 'And how long does the link work?', 'When are invoices sent?', 'Who can change that contact?', 'Thanks!'],
    customer: ['Hello', 'How do I book an appointment online?', 'And if it is for this afternoon?', 'Can I cancel a visit the day before?', 'Will I be charged?', 'Thanks'],
  };
  const WRITTEN = {
    'how does a customer reset their password?': [[[101, 0], [101, 1]],
      'Customers choose **Forgot your password?** on the sign-in page and enter the address they sign in with [1].\n\nIf the email does not arrive within five minutes, ask them to check their spam folder, or to have their IT team allow our sending domain [2].'],
    'and how long does the link work?': [[[101, 0], [101, 2]],
      'The link works for **30 minutes** [1], and only once: if it has expired, the customer requests a new one [2].'],
    'when are invoices sent?': [[[102, 2], [102, 4]],
      'Invoices are issued on the first business day of each month and emailed to the billing contact [1]. An owner can change that contact in Settings, Billing [2].'],
    'who can change that contact?': [[[102, 4]],
      'An **owner**, from Settings, Billing. The change applies from the next invoice [1].'],
    'what do i do when a customer reports leaked credentials?': [[[104, 0], [104, 1], [104, 2]],
      'Treat it as a security incident, even if it looks unlikely [1]. Assign the ticket to yourself, set the priority to High and add an internal note, then call the on-call engineer instead of waiting for an email [2].\n\nNever ask the customer to send passwords, tokens or screenshots that show them [3].'],
    'how do i book an appointment online?': [[[31, 0], [31, 1]],
      'You can book from the portal at any time: choose the clinic, the type of visit and a free slot, then confirm with the code sent by SMS [1].\n\nBookings made less than two hours ahead go to the reception queue and are confirmed by phone [2].'],
    'and if it is for this afternoon?': [[[31, 1]],
      'If the visit is less than two hours away, the booking goes to the reception queue and they confirm it **by phone** [1].'],
    'can i cancel a visit the day before?': [[[33, 0]],
      'Yes. Open the visit in the portal and choose Cancel [1].'],
    'will i be charged?': [[[33, 0]],
      'Only if you cancel **less than 24 hours ahead**, as agreed in your contract [1].'],
    'where can i download my reports?': [[[32, 3]],
      'Open the portal and choose My visits. Reports appear there within 48 hours of the visit [1].'],
  };

  /** Saved conversations of the sample account, by audience: [first questions…], hours ago, sources made unavailable. */
  const SAVED = {
    staff: [
      [['How does a customer reset their password?', 'And how long does the link work?'], 2],
      [['When are invoices sent?', 'Who can change that contact?'], 27],
      [['What do I do when a customer reports leaked credentials?'], 3 * 24 + 5, [[0, 2]]],
      [['Hi!', 'When are invoices sent?', 'Thanks!'], 6 * 24],
      [['Can we refund a customer after 14 days?'], 12 * 24],
    ],
    customer: [
      [['How do I book an appointment online?', 'And if it is for this afternoon?'], 0.7],
      [['Can I cancel a visit the day before?', 'Will I be charged?'], 26],
      [['Where can I download my reports?'], 4 * 24, [[0, 1]]],
      [['Hello', 'How do I book an appointment online?'], 10 * 24],
    ],
  };

  const GREETING = /^(hi|hello|hey|hola|buenas|buenos días|good (morning|afternoon|evening))\b/i;
  const THANKS = /^(thanks|thank you|gracias|great|perfect|ok|okay)\b/i;
  const ABOUT = /what can you do|who are you|how do you work|qué puedes hacer/i;
  function conversation(question, ctx) {
    const staff = audience(ctx.perms) === 'staff';
    const what = staff ? `${esc(ctx.org.name)}'s published documents` : `the help articles ${esc(ctx.org.name)} shares with you`;
    if (THANKS.test(question)) return 'You\'re welcome. Ask again whenever you need something from the documents.';
    if (ABOUT.test(question)) return `I answer questions using ${what}, and every answer shows the passages it comes from.`;
    if (GREETING.test(question)) return `Hi! I answer from ${what} and show the passage behind every answer. What would you like to know?`;
    return null;
  }

  const STOP = new Set('a an and are as at be by can do does for from how i if in is it me my of on or our the their them they this to was we what when where which who why will with you your yours about after before into than that then there these those'.split(' '));
  const words = (text) => text.toLowerCase().normalize('NFD').replace(/[^\p{L}\p{N}\s]/gu, ' ').split(/\s+/).filter((w) => w.length > 2 && !STOP.has(w)).map((w) => w.slice(0, 5));
  const searchable = (d) => d.publication === 'PUBLISHED' && d.indexing !== 'FAILED' && d.indexing !== 'PENDING';
  function search(text, docs) {
    const q = new Set(words(text));
    return docs.filter(searchable).flatMap(chunksOf)
      .map((c) => ({ c, score: words(`${c.doc.title} ${c.text}`).filter((w) => q.has(w)).length }))
      .filter((x) => x.score >= 2);
  }
  function retrieve(question, previous, docs) {
    const listed = WRITTEN[question.trim().toLowerCase()];
    if (listed) {
      const found = listed[0].map(([id, at]) => {
        const d = docs.find((x) => x.id === id && searchable(x));
        return d && chunksOf(d).find((c, i) => (d.type === 'PDF' ? c.page === at : i === at));
      });
      if (found.every(Boolean)) return { excerpts: found, text: listed[1] };
    }
    const best = new Map();
    [question, previous ? `${previous} ${question}` : null].filter(Boolean).forEach((text) => search(text, docs).forEach(({ c, score }) => {
      const key = `${c.doc.id}:${c.page ?? c.text.slice(0, 20)}`;
      if (!best.has(key) || best.get(key).score < score) best.set(key, { c, score });
    }));
    const excerpts = [...best.values()].sort((a, b) => b.score - a.score).slice(0, 5).map((x) => x.c);
    return { excerpts, text: excerpts.slice(0, 2).map((c, i) => `${c.text.split(/(?<=\.)\s/)[0]} [${i + 1}]`).join(' ') };
  }
  /** What the server would answer to one question with the given previous turns (no limits, no outage). */
  function compute(question, turns, ctx) {
    const chat = conversation(question, ctx);
    if (chat) return { status: 'conversation', answer: chat };
    const previous = [...turns].reverse().find((x) => x.status === 'answered');
    const found = retrieve(question, previous && previous.q, ctx.docs);
    if (!found.excerpts.length) return { status: 'no_evidence' };
    const cited = new Set([...found.text.matchAll(/\[(\d)\]/g)].map((m) => Number(m[1])));
    const sources = found.excerpts.map((c, i) => ({ n: i + 1, doc: c.doc, page: c.page, text: c.text })).filter((s) => cited.has(s.n));
    return { status: 'answered', answer: found.text, sources };
  }

  // ---- State ----
  const stores = {};
  let S = fresh();
  function fresh() {
    return { items: [], draft: '', sim: 'normal', tabs: {}, expanded: new Set(), announce: '', script: 0,
      current: null, view: 'thread', menu: false, sheet: false, query: '', confirm: null, list: 'ready', hsim: 'normal', resumed: null };
  }
  let seq = 0;
  let epoch = 0;
  const busy = () => S.items.some((x) => x.status === 'loading');
  const finished = () => S.items.filter((x) => ['answered', 'conversation', 'no_evidence'].includes(x.status));
  const remembered = () => finished().slice(-MEMORY);
  const audience = (perms) => (K.readsInternal(perms) ? 'staff' : 'customer');

  /** The account's saved conversations in the organization, newest first (seeded once per organization). */
  function store(ctx) {
    const key = ctx.org.id;
    if (!stores[key]) {
      const now = Date.now();
      stores[key] = SAVED[audience(ctx.perms)].map(([questions, hours, gone], i) => {
        const turns = [];
        questions.forEach((q) => turns.push({ q, ...compute(q, turns, ctx) }));
        (gone || []).forEach(([t, n]) => { const s = (turns[t].sources || []).find((x) => x.n === n); if (s) s.gone = true; });
        return { id: `c${i + 1}`, title: cut(questions[0]), at: now - hours * HOUR, turns };
      });
    }
    if (S.hsim === 'empty') return [];
    return stores[key].sort((a, b) => b.at - a.at);
  }
  const cut = (text) => ([...text].length > TITLE ? `${[...text].slice(0, TITLE - 1).join('')}…` : text);
  const messages = (c) => c.turns.length;

  function ask(text, ctx) {
    const question = text.trim();
    if (!question || busy()) return;
    if ([...question].length > MAX) { S.tooLong = true; ctx.renderAssistant(); return; }
    S.tooLong = false;
    const history = remembered();
    const item = { id: ++seq, q: question, status: 'loading' };
    S.items.push(item);
    S.draft = '';
    S.announce = 'Searching the knowledge base…';
    ctx.renderAssistant({ scroll: item.id });
    const mine = epoch;
    const resolve = () => {
      if (mine !== epoch) return;
      if (S.sim === 'limit') item.status = 'limited';
      else if (S.sim === 'unavailable') item.status = 'unavailable';
      else if (S.sim === 'full') item.status = 'full';
      else if (S.sim === 'none') item.status = conversation(question, ctx) ? 'conversation' : 'no_evidence';
      else Object.assign(item, compute(question, history, ctx));
      if (item.status === 'conversation' && !item.answer) item.answer = conversation(question, ctx);
      if (item.status === 'answered') { S.tabs[item.id] = item.sources[0].n; S.expanded = new Set([item.id]); }
      if (['answered', 'conversation', 'no_evidence'].includes(item.status)) save(item, ctx);
      const n = (item.sources || []).length;
      S.announce = { answered: `Answer ready, ${n} ${n === 1 ? 'source' : 'sources'}.`, conversation: 'Answer ready.', no_evidence: 'No answer found in the knowledge base.', limited: 'Daily limit reached.', unavailable: 'The assistant is not available.', full: 'This conversation is full.' }[item.status];
      ctx.renderAssistant({ scroll: item.id, settled: item.id });
    };
    if (ctx.instant) resolve(); else setTimeout(resolve, 1100);
  }
  /** A finished turn is saved: the first one creates the conversation, titled with its question. */
  function save(item, ctx) {
    const list = stores[ctx.org.id] || (store(ctx), stores[ctx.org.id]);
    let c = list.find((x) => x.id === S.current);
    if (!c) {
      c = { id: `c${Date.now()}`, title: cut(item.q), at: Date.now(), turns: [] };
      list.push(c);
      S.current = c.id;
    }
    c.turns.push({ q: item.q, status: item.status, answer: item.answer, sources: item.sources });
    c.at = Date.now();
  }
  function open(id, ctx) {
    const c = store(ctx).find((x) => x.id === id);
    if (!c) return;
    epoch++;
    const sim = S.sim;
    const hsim = S.hsim;
    S = fresh();
    Object.assign(S, { sim, hsim, current: c.id, resumed: c.at });
    S.items = c.turns.map((t) => ({ ...t, id: ++seq, sources: t.sources && t.sources.map((s) => ({ ...s })) }));
    S.items.forEach((x) => { if (x.status === 'answered') S.tabs[x.id] = x.sources[0].n; });
    const last = [...S.items].reverse().find((x) => x.status === 'answered');
    if (last) S.expanded = new Set([last.id]);
    S.announce = `Opened “${c.title}”.`;
    const end = S.items[S.items.length - 1];
    ctx.renderAssistant({ focus: '#ai-q', scroll: end && end.id });
  }
  function restart(ctx, announce) {
    const { sim, hsim } = S;
    epoch++;
    S = fresh();
    Object.assign(S, { sim, hsim });
    S.announce = announce || 'New conversation.';
    ctx.renderAssistant({ focus: '#ai-q' });
  }

  // ---- Time ----
  function ago(at) {
    const ms = Date.now() - at;
    if (ms < 60e3) return 'Just now';
    if (ms < HOUR) return `${Math.round(ms / 60e3)} min ago`;
    if (ms < DAY && new Date(at).getDate() === new Date().getDate()) return `${Math.round(ms / HOUR)} h ago`;
    if (ms < 2 * DAY) return 'Yesterday';
    return `${Math.round(ms / DAY)} days ago`;
  }
  function group(at) {
    const start = new Date(); start.setHours(0, 0, 0, 0);
    if (at >= start.getTime()) return 'Today';
    if (at >= start.getTime() - DAY) return 'Yesterday';
    if (at >= start.getTime() - 7 * DAY) return 'Previous 7 days';
    return 'Earlier';
  }
  const kept = (at) => new Date(at + 30 * DAY).toLocaleDateString('en-US', { month: 'short', day: 'numeric' });

  // ---- Thread pieces (as built in VD-S5-12) ----
  function scopeLine(org, perms) {
    return audience(perms) === 'staff'
      ? `Answers come only from ${esc(org.name)}'s published documents, internal ones included.`
      : `Answers come only from the help articles ${esc(org.name)} shares with customers.`;
  }
  const where = (s) => (s.doc.type === 'PDF' ? `PDF · page ${s.page}` : 'Article');
  function tabLabel(s, sources) {
    if (s.gone) return 'Unavailable';
    if (s.doc.type === 'PDF') return `p. ${s.page}`;
    const same = sources.filter((x) => x.doc.id === s.doc.id);
    return same.length > 1 ? `Passage ${same.indexOf(s) + 1}` : s.doc.title;
  }
  function answerHtml(item, cite) {
    return item.answer.split(/\n{2,}/).map((p) => `<p>${esc(p).replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>').replace(/\s?\[(\d)\]/g, (_, n) => (cite ? cite(Number(n), item) : ''))}</p>`).join('');
  }
  function skeleton(label) {
    return `<div class="ai-wait" aria-busy="true"><span class="ai-wait-label">${icon('search', 14)}${esc(label)}</span><span class="sk"></span><span class="sk"></span><span class="sk sk-short"></span></div>`;
  }
  function stateNotice(item, ctx) {
    const staff = audience(ctx.perms) === 'staff';
    if (item.status === 'no_evidence') {
      return `<div class="ai-notice">${icon('book', 16)}<div><p class="ai-notice-title">No answer in ${esc(ctx.org.name)}'s ${staff ? 'knowledge base' : 'help articles'}</p>
        <p>None of the ${staff ? 'documents' : 'articles'} you can read covers this, so the assistant won't guess.</p></div></div>`;
    }
    if (item.status === 'limited') {
      return `<div class="ai-notice is-warning">${icon('info', 16)}<div><p class="ai-notice-title">You've used today's questions</p>
        <p>Each person can ask 20 questions a day in ${esc(ctx.org.name)}. You can ask again tomorrow at 12:00 AM.</p></div></div>`;
    }
    if (item.status === 'full') {
      return `<div class="ai-notice is-warning">${icon('messages', 16)}<div><p class="ai-notice-title">This conversation is full</p>
        <p>A conversation keeps up to 100 messages. Start a new one to keep asking; this one stays in your history.</p>
        <div class="ai-notice-actions"><button class="btn btn-sm btn-secondary" type="button" data-action="ai-restart">${icon('newchat', 14)}New conversation</button></div></div></div>`;
    }
    return `<div class="ai-notice is-error">${icon('alert', 16)}<div><p class="ai-notice-title">The assistant isn't available right now</p>
      <p>Try again in a moment. Your question wasn't lost.</p>
      <div class="ai-notice-actions"><button class="btn btn-sm btn-secondary" type="button" data-action="ai-retry" data-item="${item.id}">${icon('refresh', 14)}Try again</button></div></div></div>`;
  }
  function composer() {
    const count = [...S.draft].length;
    const over = count > MAX;
    const hint = S.tooLong || over
      ? `<p class="ai-count is-over" id="ai-q-hint">Questions can have up to 1,000 characters (${count.toLocaleString('en-US')} now).</p>`
      : count > 800 ? `<p class="ai-count" id="ai-q-hint">${count.toLocaleString('en-US')} / 1,000</p>` : '';
    const placeholder = S.items.length ? 'Ask another question…' : 'Ask a question…';
    return `<form class="ai-compose" data-ai="ask" novalidate>
        <label class="sr-only" for="ai-q">Ask the assistant</label>
        <textarea id="ai-q" rows="1" placeholder="${placeholder}" ${hint ? 'aria-describedby="ai-q-hint"' : ''} ${S.tooLong || over ? 'aria-invalid="true"' : ''}>${esc(S.draft)}</textarea>
        <button class="send" type="submit" aria-label="Send question" ${busy() ? 'disabled' : ''}>${busy() ? '<span class="spin" aria-hidden="true"></span>' : icon('send', 16)}</button>
      </form>${hint}`;
  }
  const foot = '<p class="ai-foot">AI answers can be wrong: check the sources. Questions go to Google Gemini\'s free tier, so use demo data only. Your conversations are kept for 30 days and only you can see them.</p>';
  const live = () => `<p class="sr-only" role="status" aria-live="polite">${esc(S.announce || '')}</p>`;
  function hello(ctx) {
    const tips = [
      ['messages', 'Ask follow-ups: it remembers the last 4 messages of this conversation.'],
      ['history', 'Your conversations are saved for 30 days. Open them from Conversations.'],
      ['quote', 'Every answer shows the passages it comes from.'],
    ];
    return `<div class="ai-hello"><span class="ai-hello-mark">${icon('quote', 22)}</span><h3>Answers you can check</h3><p>${scopeLine(ctx.org, ctx.perms)}</p>
      <ul class="th-tips">${tips.map(([i, t]) => `<li>${icon(i, 16)}<span>${t}</span></li>`).join('')}</ul></div>`;
  }
  function memoryLine() {
    return `<p class="th-memory">${icon('history', 13)}<span>Messages above aren't sent with your next question</span></p>`;
  }
  function evidenceBody(item) {
    const s = item.sources.find((x) => x.n === S.tabs[item.id]) || item.sources[0];
    const panel = `ev-panel-${item.id}`;
    const content = s.gone
      ? `<div class="hi-gone">${icon('unlink', 16)}<div><p class="hi-gone-title">This source isn't available anymore</p><p>The document was changed or unpublished, or you can't read it now. The answer stays as it was given.</p></div></div>`
      : `<div class="ev-doc">${K.typeIcon(s.doc)}<span class="src-text"><strong>${esc(s.doc.title)}</strong><small>${where(s)}</small></span></div>
        <blockquote>${esc(s.text)}</blockquote><button class="btn btn-sm btn-secondary" type="button" data-action="ai-open-doc" data-id="${s.doc.id}">Open ${s.doc.type === 'PDF' ? 'PDF' : 'article'}</button>`;
    return `<div class="ev-tabs" role="tablist" aria-label="Sources" data-item="${item.id}">${item.sources.map((x) => `<button type="button" role="tab" class="${x.gone ? 'is-gone' : ''}" id="ev-tab-${item.id}-${x.n}" data-action="ai-tab" data-item="${item.id}" data-n="${x.n}" aria-selected="${x.n === s.n}" aria-controls="${panel}" ${x.n === s.n ? '' : 'tabindex="-1"'}><span class="src-n">${x.n}</span><span class="ev-tab-title">${esc(tabLabel(x, item.sources))}</span><span class="sr-only">: ${x.gone ? 'source no longer available' : esc(x.doc.title)}</span></button>`).join('')}</div>
      <div class="ev-panel" id="${panel}" role="tabpanel" aria-labelledby="ev-tab-${item.id}-${s.n}">${content}</div>`;
  }
  const counts = (item) => {
    const docs = new Set(item.sources.map((x) => x.doc.id)).size;
    const gone = item.sources.filter((x) => x.gone).length;
    return `${item.sources.length} ${item.sources.length === 1 ? 'passage' : 'passages'} · ${docs} ${docs === 1 ? 'document' : 'documents'}${gone ? ` · ${gone} unavailable` : ''}`;
  };
  function mark(n, item) {
    const s = item.sources.find((x) => x.n === n);
    const on = S.expanded.has(item.id) && S.tabs[item.id] === n;
    return `<button class="mark" type="button" data-action="ai-cite" data-item="${item.id}" data-n="${n}" aria-pressed="${on}" aria-label="Show source ${n}: ${s.gone ? 'no longer available' : esc(s.doc.title)}">${n}</button>`;
  }
  function evidence(item) {
    const open = S.expanded.has(item.id);
    return `<div class="ev th-ev ${open ? 'is-open' : ''}">
        <button class="th-ev-toggle" type="button" data-action="ai-fold" data-item="${item.id}" aria-expanded="${open}" ${open ? `aria-controls="ev-body-${item.id}"` : ''}>
          <span class="src-label">Evidence</span><span class="ev-count">${counts(item)}</span>${icon('chevron', 16)}</button>
        ${open ? `<div class="th-ev-body" id="ev-body-${item.id}">${evidenceBody(item)}</div>` : ''}</div>`;
  }
  function thread(ctx) {
    const kept4 = remembered();
    const cutAt = finished().length > kept4.length ? kept4[0] : null;
    const resumed = S.resumed ? `<p class="hi-resumed">${icon('history', 13)}<span>From your history · last message ${esc(ago(S.resumed).toLowerCase())}</span></p>` : '';
    return resumed + S.items.map((item, i) => {
      let reply;
      if (item.status === 'loading') reply = skeleton(`Searching ${ctx.org.name}'s knowledge…`);
      else if (item.status === 'answered') reply = `<div class="th-ai"><div class="th-answer">${answerHtml(item, mark)}</div>${evidence(item)}</div>`;
      else if (item.status === 'conversation') reply = `<div class="th-ai"><div class="th-answer">${answerHtml(item)}</div><p class="th-chat">${icon('messages', 12)}Conversation · no sources needed</p></div>`;
      else reply = stateNotice(item, ctx);
      return `${cutAt === item ? memoryLine() : ''}<div class="turn" data-turn="${item.id}"><p class="msg msg-user"><span class="sr-only">You asked: </span>${esc(item.q)}</p>${reply}</div>`;
    }).join('');
  }

  // ---- The list of conversations: inside the panel (A) or on a sheet (B) ----
  function listBody(ctx) {
    if (S.list === 'loading') {
      return `<div class="hi-loading" aria-busy="true" aria-label="Loading conversations">${'<span class="hi-sk"><span class="sk"></span><span class="sk sk-short"></span></span>'.repeat(4)}</div>`;
    }
    if (S.hsim === 'error') {
      return `<div class="ai-notice is-error" role="alert">${icon('alert', 16)}<div><p class="ai-notice-title">We couldn't load your conversations</p>
        <p>Check your connection and try again. Nothing was deleted.</p>
        <div class="ai-notice-actions"><button class="btn btn-sm btn-secondary" type="button" data-action="hi-reload">${icon('refresh', 14)}Try again</button></div></div></div>`;
    }
    const all = store(ctx);
    if (!all.length) {
      return `<div class="ai-hello hi-empty"><span class="ai-hello-mark">${icon('history', 22)}</span><h3>No saved conversations yet</h3>
        <p>Conversations appear here and are kept for 30 days after their last message. Only you can see them.</p>
        <button class="btn btn-sm btn-secondary" type="button" data-action="ai-restart">${icon('newchat', 14)}New conversation</button></div>`;
    }
    const q = S.query.trim().toLowerCase();
    const shown = q ? all.filter((c) => c.title.toLowerCase().includes(q)) : all;
    const search = `<div class="hi-search">${icon('search', 15)}<label class="sr-only" for="hi-q">Search conversations</label>
      <input id="hi-q" type="search" autocomplete="off" spellcheck="false" placeholder="Search by title…" value="${esc(S.query)}"></div>`;
    if (!shown.length) {
      return `${search}<div class="hi-none"><p>No conversations match “${esc(S.query.trim())}”.</p><button class="btn btn-sm btn-quiet" type="button" data-action="hi-clear">Clear search</button></div>`;
    }
    const groups = [];
    shown.forEach((c) => {
      const g = group(c.at);
      if (!groups.length || groups[groups.length - 1][0] !== g) groups.push([g, []]);
      groups[groups.length - 1][1].push(c);
    });
    const rows = groups.map(([g, list], gi) => `<section class="hi-group" aria-labelledby="hi-g-${gi}"><h3 id="hi-g-${gi}">${g}</h3><ul class="hi-list">${list.map(row).join('')}</ul></section>`).join('');
    const all2 = S.confirm === 'all'
      ? `<div class="hi-confirm is-all" role="group" aria-label="Delete all conversations"><p>Delete all ${all.length} conversations? This can't be undone.</p>
          <div><button class="btn btn-sm btn-danger" type="button" data-action="hi-yes" data-id="all">Delete all</button><button class="btn btn-sm btn-quiet" type="button" data-action="hi-no">Cancel</button></div></div>`
      : `<button class="btn btn-sm btn-danger-quiet hi-all" type="button" data-action="hi-del" data-id="all">${icon('trash', 14)}Delete all</button>`;
    return `${search}${rows}<div class="hi-foot"><p>Kept for 30 days after the last message. Only you can see them.</p>${q ? '' : all2}</div>`;
  }
  function row(c) {
    const current = c.id === S.current;
    if (S.confirm === c.id) {
      return `<li class="hi-row hi-confirm" role="group" aria-label="Delete ${esc(c.title)}"><p>Delete “${esc(c.title)}”? This can't be undone.</p>
        <div><button class="btn btn-sm btn-danger" type="button" data-action="hi-yes" data-id="${c.id}">Delete</button><button class="btn btn-sm btn-quiet" type="button" data-action="hi-no" data-id="${c.id}">Cancel</button></div></li>`;
    }
    return `<li class="hi-row ${current ? 'is-current' : ''}">
        <button class="hi-open" type="button" data-action="hi-open" data-id="${c.id}" ${current ? 'aria-current="true"' : ''}>
          <span class="hi-title">${esc(c.title)}</span>
          <span class="hi-meta">${esc(ago(c.at))} · ${messages(c)} ${messages(c) === 1 ? 'message' : 'messages'}${current ? ' · <span class="hi-badge">Open now</span>' : ''} <span class="sr-only">· kept until ${kept(c.at)}</span></span>
        </button>
        <button class="icon-btn hi-del" type="button" data-action="hi-del" data-id="${c.id}" aria-label="Delete “${esc(c.title)}”" title="Delete">${icon('trash', 16)}</button></li>`;
  }

  // ---- Heads ----
  function threadHead() {
    const b = VARIANT === 'b';
    const history = `<button class="icon-btn" type="button" id="hi-button" data-action="${b ? 'hi-menu' : 'hi-list'}" aria-label="Conversations" title="Conversations"${b ? ` aria-haspopup="menu" aria-expanded="${S.menu}" aria-controls="hi-menu"` : ''}>${icon('history', 17)}</button>`;
    const fresh2 = S.items.length ? `<button class="icon-btn" type="button" data-action="ai-restart" aria-label="New conversation" title="New conversation">${icon('newchat', 17)}</button>` : '';
    return `<header class="ai-head"><span class="ai-mark">${icon('sparkles', 16)}</span><h2 id="ai-title">Assistant <span class="ai-tag">AI</span></h2>${history}${fresh2}
      <button class="icon-btn" type="button" data-action="assistant" aria-label="Close assistant" title="Close  Esc">${icon('x', 18)}</button></header>`;
  }
  function listHead(kind) {
    const back = kind === 'panel'
      ? `<button class="icon-btn" type="button" data-action="hi-back" aria-label="Back to the conversation" title="Back  Esc">${icon('left', 18)}</button>`
      : '';
    const close = kind === 'panel'
      ? `<button class="icon-btn" type="button" data-action="assistant" aria-label="Close assistant" title="Close">${icon('x', 18)}</button>`
      : `<button class="icon-btn" type="button" data-action="hi-sheet-close" aria-label="Close conversations" title="Close  Esc">${icon('x', 18)}</button>`;
    return `<header class="ai-head hi-head">${back}<h2 id="${kind === 'panel' ? 'ai-title' : 'hi-sheet-title'}">Conversations</h2>
      <button class="icon-btn" type="button" data-action="ai-restart" aria-label="New conversation" title="New conversation">${icon('newchat', 17)}</button>${close}</header>`;
  }

  // ---- B: the menu of recent conversations ----
  function menu(ctx) {
    const recent = store(ctx).slice(0, 6);
    const items = recent.map((c) => `<button class="menu-item" type="button" role="menuitem" tabindex="-1" data-action="hi-open" data-id="${c.id}">
        <span class="menu-text"><span class="hi-title">${esc(c.title)}</span><small>${esc(ago(c.at))} · ${messages(c)} ${messages(c) === 1 ? 'message' : 'messages'}</small></span>${c.id === S.current ? `<span class="menu-check">${icon('check', 16)}</span><span class="sr-only">(open now)</span>` : ''}</button>`).join('');
    const list = S.hsim === 'error'
      ? '<p class="menu-note">We couldn\'t load your conversations. Open Manage conversations to try again.</p>'
      : recent.length ? `<div class="menu-label" aria-hidden="true">Recent</div>${items}` : '<p class="menu-note">No saved conversations yet.</p>';
    return `<div class="menu hi-menu ${S.menu ? 'is-open' : ''}" id="hi-menu" role="menu" aria-label="Conversations">
        <button class="menu-item" type="button" role="menuitem" tabindex="-1" data-action="ai-restart">${icon('newchat', 16)}<span class="menu-text">New conversation</span></button>
        <div class="menu-sep" role="separator"></div>${list}<div class="menu-sep" role="separator"></div>
        <button class="menu-item" type="button" role="menuitem" tabindex="-1" data-action="hi-sheet">${icon('history', 16)}<span class="menu-text">Manage conversations…</span></button></div>`;
  }
  function sheet(ctx) {
    if (!S.sheet) return '';
    return `<div class="hi-sheet" role="dialog" aria-modal="true" aria-labelledby="hi-sheet-title">${listHead('sheet')}<div class="ai-body hi-body">${listBody(ctx)}</div></div>`;
  }

  // ---- Public API for the prototype shell ----
  function render(ctx) {
    if (VARIANT === 'a' && S.view === 'list') {
      return `<section class="ai ai-evidence th hi hi-a is-list" aria-labelledby="ai-title">${listHead('panel')}<div class="ai-body hi-body" id="ai-log">${listBody(ctx)}</div>${live()}</section>`;
    }
    const body = S.items.length ? thread(ctx) : hello(ctx);
    return `<section class="ai ai-evidence th hi hi-${VARIANT}" aria-labelledby="ai-title">${threadHead()}${VARIANT === 'b' ? menu(ctx) : ''}<div class="ai-body" id="ai-log" ${S.sheet ? 'inert' : ''}>${body}</div>
      <div class="hi-bottom" ${S.sheet ? 'inert' : ''}>${composer()}${foot}</div>${VARIANT === 'b' ? sheet(ctx) : ''}${live()}</section>`;
  }
  function flash(el) {
    if (!el) return;
    el.scrollIntoView({ block: 'nearest', behavior: reduced.matches ? 'auto' : 'smooth' });
    el.classList.remove('is-flash');
    void el.offsetWidth;
    el.classList.add('is-flash');
  }
  /** Showing the list: a short load, as the request to the server would take. */
  function showList(ctx, focus) {
    S.confirm = null;
    S.list = ctx.instant ? 'ready' : 'loading';
    ctx.renderAssistant({ focus });
    if (S.list === 'loading') setTimeout(() => { S.list = 'ready'; ctx.renderAssistant({ focus: document.activeElement && document.activeElement.id ? `#${document.activeElement.id}` : '#hi-q' }); }, 450);
  }
  function remove(id, ctx) {
    const list = stores[ctx.org.id];
    const n = id === 'all' ? list.length : 1;
    if (id === 'all') list.splice(0, list.length); else list.splice(list.findIndex((c) => c.id === id), 1);
    const wasOpen = id === 'all' || id === S.current;
    if (wasOpen) { S.current = null; S.items = []; S.resumed = null; S.expanded = new Set(); }
    S.confirm = null;
    S.announce = n === 1 && id !== 'all' ? 'Conversation deleted.' : 'All conversations deleted.';
  }
  function closeMenu(ctx, focusButton) {
    if (!S.menu) return false;
    S.menu = false;
    ctx.renderAssistant({ focus: focusButton ? '#hi-button' : null });
    return true;
  }
  const panelOf = (id) => document.getElementById(`ev-panel-${id}`);
  function click(action, el, ctx) {
    const id = Number(el.dataset.item);
    switch (action) {
      case 'ai-retry': {
        const item = S.items.find((x) => x.id === id);
        S.items.splice(S.items.indexOf(item), 1);
        if (S.sim === 'unavailable') setSim('normal');
        ask(item.q, ctx);
        return true;
      }
      case 'ai-restart': if (S.sim === 'full') setSim('normal'); restart(ctx, 'New conversation started.'); return true;
      case 'ai-open-doc': ctx.openDoc(Number(el.dataset.id)); return true;
      case 'ai-fold':
        if (S.expanded.has(id)) S.expanded.delete(id); else S.expanded.add(id);
        ctx.renderAssistant({ focus: `[data-action="ai-fold"][data-item="${id}"]` });
        return true;
      case 'ai-cite':
        S.tabs[id] = Number(el.dataset.n);
        S.expanded.add(id);
        ctx.renderAssistant({ focus: `[data-action="ai-cite"][data-item="${id}"][data-n="${el.dataset.n}"]` });
        flash(panelOf(id));
        return true;
      case 'ai-tab':
        S.tabs[id] = Number(el.dataset.n);
        ctx.renderAssistant({ focus: `.ev-tabs[data-item="${id}"] [data-n="${S.tabs[id]}"]` });
        flash(panelOf(id));
        return true;
      case 'ai-sim': setSim(el.dataset.value); return true;
      case 'hi-sim': S.hsim = el.dataset.value; document.querySelectorAll('.proto-hist').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.value === S.hsim))); ctx.renderAssistant(); return true;
      case 'ai-script': {
        const list = SCRIPT[audience(ctx.perms)];
        S.draft = list[S.script % list.length];
        S.script++;
        S.view = 'thread';
        ctx.renderAssistant({ focus: '#ai-q' });
        return true;
      }
      case 'hi-list': S.view = 'list'; S.query = ''; showList(ctx, '#hi-q'); return true;
      case 'hi-back': S.view = 'thread'; S.confirm = null; ctx.renderAssistant({ focus: '#hi-button' }); return true;
      case 'hi-menu': S.menu = !S.menu; ctx.renderAssistant({ focus: S.menu ? '#hi-menu [role="menuitem"]' : '#hi-button' }); return true;
      case 'hi-sheet': S.menu = false; S.sheet = true; S.query = ''; showList(ctx, '#hi-q'); return true;
      case 'hi-sheet-close': S.sheet = false; S.confirm = null; ctx.renderAssistant({ focus: '#hi-button' }); return true;
      case 'hi-open': S.view = 'thread'; S.menu = false; S.sheet = false; open(el.dataset.id, ctx); return true;
      case 'hi-reload': S.hsim = 'normal'; document.querySelectorAll('.proto-hist').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.value === 'normal'))); showList(ctx, '#hi-q'); return true;
      case 'hi-clear': S.query = ''; ctx.renderAssistant({ focus: '#hi-q' }); return true;
      case 'hi-del': S.confirm = el.dataset.id; ctx.renderAssistant({ focus: '.hi-confirm [data-action="hi-no"]' }); return true;
      case 'hi-no': {
        const was = S.confirm;
        S.confirm = null;
        ctx.renderAssistant({ focus: was === 'all' ? '.hi-all' : `[data-action="hi-del"][data-id="${was}"]` });
        return true;
      }
      case 'hi-yes': {
        const list = store(ctx);
        const at = list.findIndex((c) => c.id === el.dataset.id);
        remove(el.dataset.id, ctx);
        const next = store(ctx)[Math.min(at, store(ctx).length - 1)];
        ctx.renderAssistant({ focus: next ? `[data-action="hi-open"][data-id="${next.id}"]` : '#hi-q, [data-action="ai-restart"]' });
        return true;
      }
      default: return false;
    }
  }
  function setSim(value) {
    S.sim = value;
    document.querySelectorAll('.proto-ai').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.value === S.sim)));
  }
  function submit(ctx) {
    const box = document.getElementById('ai-q');
    ask(box ? box.value : S.draft, ctx);
  }
  function input(target) {
    if (target.id === 'hi-q') return 'search';
    S.draft = target.value;
    target.style.height = 'auto';
    target.style.height = `${Math.min(target.scrollHeight, 132)}px`;
    const count = [...S.draft].length;
    if (S.tooLong && count <= MAX) S.tooLong = false;
    const hint = document.getElementById('ai-q-hint');
    if (!!hint !== count > 800 || (hint && hint.classList.contains('is-over') !== count > MAX)) return 'rerender';
    if (hint) hint.textContent = count > MAX ? `Questions can have up to 1,000 characters (${count.toLocaleString('en-US')} now).` : `${count.toLocaleString('en-US')} / 1,000`;
    return null;
  }
  function filter(target, ctx) {
    S.query = target.value;
    const caret = target.selectionStart;
    ctx.renderAssistant({ focus: '#hi-q' });
    const box = document.getElementById('hi-q');
    if (box) box.setSelectionRange(caret, caret);
  }
  function keydown(event, ctx) {
    if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) { event.preventDefault(); submit(ctx); return true; }
    return false;
  }
  /** Keys of the panel: arrows in the source tabs and in the menu; Escape closes the menu, the sheet or the list. */
  function keys(event, ctx) {
    const menuEl = event.target.closest('#hi-menu');
    if (menuEl && /^(ArrowDown|ArrowUp|Home|End|Tab)$/.test(event.key)) {
      const items = [...menuEl.querySelectorAll('[role="menuitem"]')];
      if (event.key === 'Tab') { closeMenu(ctx, false); return false; }
      let i = items.indexOf(event.target);
      if (event.key === 'ArrowDown') i = (i + 1) % items.length;
      if (event.key === 'ArrowUp') i = (i - 1 + items.length) % items.length;
      if (event.key === 'Home') i = 0;
      if (event.key === 'End') i = items.length - 1;
      event.preventDefault();
      items[i].focus();
      return true;
    }
    if (event.target.id === 'hi-button' && event.key === 'ArrowDown' && VARIANT === 'b') {
      event.preventDefault(); S.menu = true; ctx.renderAssistant({ focus: '#hi-menu [role="menuitem"]' }); return true;
    }
    if (event.key === 'Escape') {
      if (S.confirm) { click('hi-no', event.target, ctx); return true; }
      if (S.menu) return closeMenu(ctx, true);
      if (S.sheet) { click('hi-sheet-close', event.target, ctx); return true; }
      if (VARIANT === 'a' && S.view === 'list') { click('hi-back', event.target, ctx); return true; }
      return false;
    }
    const list = event.target.closest('.ev-tabs');
    if (!list || !/^Arrow(Left|Right)$|^Home$|^End$/.test(event.key)) return false;
    const id = Number(list.dataset.item);
    const item = S.items.find((x) => x.id === id);
    const ns = item.sources.map((s) => s.n);
    let i = ns.indexOf(S.tabs[id]);
    if (event.key === 'ArrowRight') i = (i + 1) % ns.length;
    if (event.key === 'ArrowLeft') i = (i - 1 + ns.length) % ns.length;
    if (event.key === 'Home') i = 0;
    if (event.key === 'End') i = ns.length - 1;
    event.preventDefault();
    S.tabs[id] = ns[i];
    ctx.renderAssistant({ focus: `.ev-tabs[data-item="${id}"] [data-n="${S.tabs[id]}"]` });
    return true;
  }
  /** A click outside the open menu closes it, as the shell's own menus do. */
  function outside(event, ctx) {
    if (S.menu && !event.target.closest('#hi-menu, #hi-button')) closeMenu(ctx, false);
  }
  /** Screenshot helpers: ?view=list (A), ?menu=1 or ?sheet=1 (B), ?open=c3, ?hsim=empty|error, ?confirm=c2|all. */
  function boot(params, ctx) {
    ctx.instant = true;
    if (params.has('hsim')) S.hsim = params.get('hsim');
    if (params.has('open')) open(params.get('open'), ctx);
    if (params.has('tab')) { const [item, n] = params.get('tab').split(':').map(Number); const it = S.items[item]; if (it) { S.tabs[it.id] = n; S.expanded.add(it.id); } }
    if (params.get('view') === 'list') S.view = 'list';
    if (params.get('menu') === '1') S.menu = true;
    if (params.get('sheet') === '1') S.sheet = true;
    if (params.has('confirm')) S.confirm = params.get('confirm');
    if (params.has('q')) S.query = params.get('q');
    document.querySelectorAll('.proto-hist').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.value === S.hsim)));
    ctx.renderAssistant();
  }
  return {
    VARIANT, render, click, submit, input, filter, keydown, keys, outside, boot,
    script: (ctx) => SCRIPT[audience(ctx.perms)],
    reset() { const { sim, hsim } = S; epoch++; S = fresh(); Object.assign(S, { sim, hsim }); },
    ask, setSim, get sim() { return S.sim; },
  };
})();
