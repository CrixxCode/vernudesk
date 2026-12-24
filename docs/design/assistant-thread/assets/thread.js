/*
 * VernuDesk — assistant conversation prototypes (VD-S5-12, ADR-0014): two ways to show a thread
 * inside the approved Evidence panel. The behaviour mirrors ADR-0014 as accepted:
 * - the browser sends the last 4 finished turns with each question (questions and answers, no sources);
 * - follow-ups are found with two searches (the question alone and joined to the previous one);
 * - the model is always asked: greetings and thanks come back as CONVERSATION, without sources;
 * - NO_EVIDENCE, 429 and 503 as in VD-S4-08; "New conversation" empties the thread.
 * Direction A keeps an Evidence block under each answer, folded on the older ones.
 * Direction B has one Evidence dock above the question box for the answer selected in the thread.
 * Retrieval and answers are simulated in the browser with sample data; nothing talks to the API.
 */
window.AI = (function () {
  'use strict';
  const K = window.KB;
  const { icon, esc } = K;
  const VARIANT = document.documentElement.dataset.assistant || 'a';
  const MAX = 1000;
  const MEMORY = 4;
  const reduced = window.matchMedia('(prefers-reduced-motion: reduce)');
  Object.assign(K.ICONS, {
    quote: '<path d="M16 3a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2 1 1 0 0 1 1 1v1a2 2 0 0 1-2 2 1 1 0 0 0-1 1v2a1 1 0 0 0 1 1 6 6 0 0 0 6-6V5a2 2 0 0 0-2-2z"/><path d="M5 3a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2 1 1 0 0 1 1 1v1a2 2 0 0 1-2 2 1 1 0 0 0-1 1v2a1 1 0 0 0 1 1 6 6 0 0 0 6-6V5a2 2 0 0 0-2-2z"/>',
    send: '<path d="m5 12 7-7 7 7"/><path d="M12 19V5"/>',
    newchat: '<path d="M12 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"/><path d="M18.375 2.625a1 1 0 0 1 3 3l-9.013 9.014a2 2 0 0 1-.853.505l-2.873.84a.5.5 0 0 1-.62-.62l.84-2.873a2 2 0 0 1 .506-.852z"/>',
    messages: '<path d="M14 9a2 2 0 0 1-2 2H6l-4 4V4a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2z"/><path d="M18 9h2a2 2 0 0 1 2 2v11l-4-4h-6a2 2 0 0 1-2-2v-1"/>',
    chevron: '<path d="m6 9 6 6 6-6"/>',
    history: '<path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/><path d="M12 7v5l4 2"/>',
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

  /** A conversation to try, by audience: greeting, question, follow-up, new topic, follow-up, thanks. */
  const SCRIPT = {
    staff: ['Hi!', 'How does a customer reset their password?', 'And how long does the link work?', 'When are invoices sent?', 'Who can change that contact?', 'Thanks!'],
    customer: ['Hello', 'How do I book an appointment online?', 'And if it is for this afternoon?', 'Can I cancel a visit the day before?', 'Will I be charged?', 'Thanks'],
  };
  // Written answers: [excerpts as [document, paragraph or page], text]. Used only if the person may read them.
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

  const GREETING = /^(hi|hello|hey|hola|buenas|buenos días|good (morning|afternoon|evening))\b/i;
  const THANKS = /^(thanks|thank you|gracias|great|perfect|ok|okay)\b/i;
  const ABOUT = /what can you do|who are you|how do you work|qué puedes hacer/i;
  /** What the model would say when no source is needed: short, and never a fact about the product. */
  function conversation(question, ctx) {
    const staff = audience(ctx.perms) === 'staff';
    const what = staff ? `${esc(ctx.org.name)}'s published documents` : `the help articles ${esc(ctx.org.name)} shares with you`;
    if (THANKS.test(question)) return 'You\'re welcome. Ask again whenever you need something from the documents.';
    if (ABOUT.test(question)) return `I answer questions using ${what}, and every answer shows the passages it comes from. You can ask follow-ups: I remember the last few messages of this conversation.`;
    if (GREETING.test(question)) return `Hi! I answer from ${what} and show the passage behind every answer. What would you like to know?`;
    return null;
  }

  const STOP = new Set('a an and are as at be by can do does for from how i if in is it me my of on or our the their them they this to was we what when where which who why will with you your yours about after before into than that then there these those'.split(' '));
  const words = (text) => text.toLowerCase().normalize('NFD').replace(/[^\p{L}\p{N}\s]/gu, ' ').split(/\s+/).filter((w) => w.length > 2 && !STOP.has(w)).map((w) => w.slice(0, 5));
  const searchable = (d) => d.publication === 'PUBLISHED' && d.indexing !== 'FAILED' && d.indexing !== 'PENDING';
  /** One simulated search: published, readable and indexed documents only, nearest first. */
  function search(text, docs) {
    const q = new Set(words(text));
    return docs.filter(searchable).flatMap(chunksOf)
      .map((c) => ({ c, score: words(`${c.doc.title} ${c.text}`).filter((w) => q.has(w)).length }))
      .filter((x) => x.score >= 2);
  }
  /** ADR-0014 §2: with history, the question alone and joined to the previous one; each chunk keeps its best match. */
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

  // ---- State ----
  let S = fresh();
  function fresh() {
    return { items: [], draft: '', sim: 'normal', tabs: {}, expanded: new Set(), selected: null, dock: true, announce: '', script: 0 };
  }
  let seq = 0;
  let epoch = 0;
  const busy = () => S.items.some((x) => x.status === 'loading');
  const finished = () => S.items.filter((x) => ['answered', 'conversation', 'no_evidence'].includes(x.status));
  /** The turns the next question would carry: the last 4 finished ones. */
  const remembered = () => finished().slice(-MEMORY);

  function ask(text, ctx) {
    const question = text.trim();
    if (!question || busy()) return;
    if ([...question].length > MAX) { S.tooLong = true; ctx.renderAssistant(); return; }
    S.tooLong = false;
    const history = remembered();
    const previous = [...history].reverse().find((x) => x.status === 'answered');
    const item = { id: ++seq, q: question, status: 'loading', sent: history.length };
    S.items.push(item);
    S.draft = '';
    S.announce = 'Searching the knowledge base…';
    ctx.renderAssistant({ scroll: item.id });
    const mine = epoch;
    const resolve = () => {
      if (mine !== epoch) return; // the conversation was started over meanwhile
      const sim = S.sim;
      const chat = conversation(question, ctx);
      if (sim === 'limit') item.status = 'limited';
      else if (sim === 'unavailable') item.status = 'unavailable';
      else if (sim !== 'none' && chat) Object.assign(item, { status: 'conversation', answer: chat });
      else {
        const found = sim === 'none' ? { excerpts: [] } : retrieve(question, previous && previous.q, ctx.docs);
        if (!found.excerpts.length) item.status = 'no_evidence';
        else {
          const cited = new Set([...found.text.matchAll(/\[(\d)\]/g)].map((m) => Number(m[1])));
          const sources = found.excerpts.map((c, i) => ({ n: i + 1, doc: c.doc, page: c.page, text: c.text })).filter((s) => cited.has(s.n));
          Object.assign(item, { status: 'answered', answer: found.text, sources });
          S.tabs[item.id] = sources[0].n;
          // A: the newest answer opens its evidence and folds the older ones. B: the dock follows it.
          S.expanded = new Set([item.id]);
          S.selected = item.id;
        }
      }
      const n = (item.sources || []).length;
      S.announce = { answered: `Answer ready, ${n} ${n === 1 ? 'source' : 'sources'}.`, conversation: 'Answer ready.', no_evidence: 'No answer found in the knowledge base.', limited: 'Daily limit reached.', unavailable: 'The assistant is not available.' }[item.status];
      ctx.renderAssistant({ scroll: item.id, settled: item.id });
    };
    if (ctx.instant) resolve(); else setTimeout(resolve, 1100);
  }

  // ---- Shared pieces ----
  const audience = (perms) => (K.readsInternal(perms) ? 'staff' : 'customer');
  function scopeLine(org, perms) {
    return audience(perms) === 'staff'
      ? `Answers come only from ${esc(org.name)}'s published documents, internal ones included.`
      : `Answers come only from the help articles ${esc(org.name)} shares with customers.`;
  }
  const where = (s) => (s.doc.type === 'PDF' ? `PDF · page ${s.page}` : 'Article');
  /** The tab's short label, as built in VD-S4-08: the page of a PDF, the title of an article cited once, or "Passage n". */
  function tabLabel(s, sources) {
    if (s.doc.type === 'PDF') return `p. ${s.page}`;
    const same = sources.filter((x) => x.doc.id === s.doc.id);
    return same.length > 1 ? `Passage ${same.indexOf(s) + 1}` : s.doc.title;
  }
  /** The safe Markdown of VD-S5-11, reduced to what the sample answers use: paragraphs and bold. */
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
        <p>None of the ${staff ? 'documents' : 'articles'} you can read covers this, so the assistant won't guess.</p>
        <div class="ai-notice-actions">${staff ? '' : `<button class="btn btn-sm btn-secondary" type="button" data-action="ai-new-request">${icon('plus', 14)}New request</button>`}<button class="btn btn-sm btn-quiet" type="button" data-action="ai-library">Browse ${staff ? 'knowledge' : 'help articles'}</button></div></div></div>`;
    }
    if (item.status === 'limited') {
      return `<div class="ai-notice is-warning">${icon('info', 16)}<div><p class="ai-notice-title">You've used today's questions</p>
        <p>Each person can ask 20 questions a day in ${esc(ctx.org.name)}. You can ask again tomorrow at 12:00 AM.</p></div></div>`;
    }
    if (item.status === 'unavailable') {
      return `<div class="ai-notice is-error">${icon('alert', 16)}<div><p class="ai-notice-title">The assistant isn't available right now</p>
        <p>Try again in a moment. Your question wasn't lost.</p>
        <div class="ai-notice-actions"><button class="btn btn-sm btn-secondary" type="button" data-action="ai-retry" data-item="${item.id}">${icon('refresh', 14)}Try again</button></div></div></div>`;
    }
    return '';
  }
  function composer() {
    const count = [...S.draft].length;
    const over = count > MAX;
    const hint = S.tooLong || over
      ? `<p class="ai-count is-over" id="ai-q-hint">Questions can have up to 1,000 characters (${count.toLocaleString('en-US')} now).</p>`
      : count > 800 ? `<p class="ai-count" id="ai-q-hint">${count.toLocaleString('en-US')} / 1,000</p>` : '';
    const placeholder = S.items.length ? 'Ask a follow-up or something new…' : 'Ask a question…';
    return `<form class="ai-compose" data-ai="ask" novalidate>
        <label class="sr-only" for="ai-q">Ask the assistant</label>
        <textarea id="ai-q" rows="1" placeholder="${placeholder}" ${hint ? 'aria-describedby="ai-q-hint"' : ''} ${S.tooLong || over ? 'aria-invalid="true"' : ''}>${esc(S.draft)}</textarea>
        <button class="send" type="submit" aria-label="Send question" ${busy() ? 'disabled' : ''}>${busy() ? '<span class="spin" aria-hidden="true"></span>' : icon('send', 16)}</button>
      </form>${hint}`;
  }
  const foot = '<p class="ai-foot">AI answers can be wrong: check the sources. Questions go to Google Gemini\'s free tier, so use demo data only.</p>';
  function head() {
    const fresh = S.items.length
      ? `<button class="icon-btn" type="button" data-action="ai-restart" aria-label="New conversation" title="New conversation">${icon('newchat', 17)}</button>`
      : '';
    return `<header class="ai-head"><span class="ai-mark">${icon('sparkles', 16)}</span><h2 id="ai-title">Assistant <span class="ai-tag">AI</span></h2>${fresh}
      <button class="icon-btn" type="button" data-action="assistant" aria-label="Close assistant" title="Close  Esc">${icon('x', 18)}</button></header>`;
  }
  const live = () => `<p class="sr-only" role="status" aria-live="polite">${esc(S.announce || '')}</p>`;
  function hello(ctx) {
    const tips = [
      ['messages', 'Ask follow-ups: it remembers the last 4 messages of this conversation.'],
      ['quote', 'Every answer shows the passages it comes from.'],
      ['book', 'When the documents don\'t cover something, it says so.'],
    ];
    return `<div class="ai-hello"><span class="ai-hello-mark">${icon('quote', 22)}</span><h3>Answers you can check</h3><p>${scopeLine(ctx.org, ctx.perms)}</p>
      <ul class="th-tips">${tips.map(([i, t]) => `<li>${icon(i, 16)}<span>${t}</span></li>`).join('')}</ul></div>`;
  }
  /** Where memory ends: above it, nothing is sent with the next question (ADR-0014 §1). */
  function memoryLine() {
    return `<p class="th-memory" role="separator">${icon('history', 13)}<span>Messages above aren't sent with your next question</span></p>`;
  }
  function evidenceBody(item, scope) {
    const s = item.sources.find((x) => x.n === S.tabs[item.id]) || item.sources[0];
    const panel = `ev-panel-${scope}`;
    return `<div class="ev-tabs" role="tablist" aria-label="Sources" data-item="${item.id}">${item.sources.map((x) => `<button type="button" role="tab" id="ev-tab-${scope}-${x.n}" data-action="ai-tab" data-item="${item.id}" data-n="${x.n}" aria-selected="${x.n === s.n}" aria-controls="${panel}" ${x.n === s.n ? '' : 'tabindex="-1"'}><span class="src-n">${x.n}</span><span class="ev-tab-title">${esc(tabLabel(x, item.sources))}</span><span class="sr-only">: ${esc(x.doc.title)}</span></button>`).join('')}</div>
      <div class="ev-panel" id="${panel}" role="tabpanel" aria-labelledby="ev-tab-${scope}-${s.n}"><div class="ev-doc">${K.typeIcon(s.doc)}<span class="src-text"><strong>${esc(s.doc.title)}</strong><small>${where(s)}</small></span></div>
        <blockquote>${esc(s.text)}</blockquote><button class="btn btn-sm btn-secondary" type="button" data-action="ai-open-doc" data-id="${s.doc.id}">Open ${s.doc.type === 'PDF' ? 'PDF' : 'article'}</button></div>`;
  }
  const counts = (item) => {
    const docs = new Set(item.sources.map((x) => x.doc.id)).size;
    return `${item.sources.length} ${item.sources.length === 1 ? 'passage' : 'passages'} · ${docs} ${docs === 1 ? 'document' : 'documents'}`;
  };

  /** The thread: one turn per question; what goes under each answer depends on the direction. */
  function thread(ctx, underAnswer, cite) {
    const kept = remembered();
    const cut = finished().length > kept.length ? kept[0] : null;
    return S.items.map((item) => {
      let reply;
      if (item.status === 'loading') reply = skeleton(`Searching ${ctx.org.name}'s knowledge…`);
      else if (item.status === 'answered') reply = `<div class="th-ai ${VARIANT === 'b' && S.selected === item.id ? 'is-selected' : ''}"><div class="th-answer">${answerHtml(item, cite)}</div>${underAnswer(item)}</div>`;
      else if (item.status === 'conversation') reply = `<div class="th-ai"><div class="th-answer">${answerHtml(item)}</div><p class="th-chat">${icon('messages', 12)}Conversation · no sources needed</p></div>`;
      else reply = stateNotice(item, ctx);
      return `${cut === item ? memoryLine() : ''}<article class="turn" data-turn="${item.id}" aria-label="Question ${S.items.indexOf(item) + 1}"><p class="msg msg-user">${esc(item.q)}</p>${reply}</article>`;
    }).join('');
  }

  // ---- Direction A: evidence under each answer, folded on the older ones ----
  function markA(n, item) {
    const s = item.sources.find((x) => x.n === n);
    const on = S.expanded.has(item.id) && S.tabs[item.id] === n;
    return `<button class="mark" type="button" data-action="ai-cite" data-item="${item.id}" data-n="${n}" aria-pressed="${on}" aria-label="Show source ${n}: ${esc(s.doc.title)}">${n}</button>`;
  }
  function evidenceA(item) {
    const open = S.expanded.has(item.id);
    return `<section class="ev th-ev ${open ? 'is-open' : ''}" aria-label="Evidence for question ${S.items.indexOf(item) + 1}">
        <button class="th-ev-toggle" type="button" data-action="ai-fold" data-item="${item.id}" aria-expanded="${open}" aria-controls="ev-body-${item.id}">
          <span class="src-label">Evidence</span><span class="ev-count">${counts(item)}</span>${icon('chevron', 16)}</button>
        <div class="th-ev-body" id="ev-body-${item.id}" ${open ? '' : 'hidden'}>${open ? evidenceBody(item, item.id) : ''}</div></section>`;
  }

  // ---- Direction B: one evidence dock for the selected answer ----
  function markB(n, item) {
    const s = item.sources.find((x) => x.n === n);
    const on = S.selected === item.id && S.tabs[item.id] === n;
    return `<button class="mark" type="button" data-action="ai-cite" data-item="${item.id}" data-n="${n}" aria-pressed="${on}" aria-controls="ev-dock" aria-label="Show source ${n}: ${esc(s.doc.title)}">${n}</button>`;
  }
  function pickB(item) {
    const on = S.selected === item.id;
    return `<button class="th-pick" type="button" data-action="ai-select" data-item="${item.id}" aria-pressed="${on}" aria-controls="ev-dock">${icon('quote', 13)}${on ? 'Evidence below' : 'Show evidence'} · ${item.sources.length} ${item.sources.length === 1 ? 'passage' : 'passages'}</button>`;
  }
  function dock() {
    const item = S.items.find((x) => x.id === S.selected && x.status === 'answered');
    if (!item) return '';
    const latest = [...S.items].reverse().find((x) => x.status === 'answered') === item;
    return `<section class="th-dock ${S.dock ? 'is-open' : ''}" id="ev-dock" aria-label="Evidence">
        <button class="th-dock-head" type="button" data-action="ai-dock" aria-expanded="${S.dock}" aria-controls="ev-dock-body">
          <span class="th-dock-title"><span class="src-label">Evidence</span><span class="th-dock-for">${latest ? 'Latest answer' : `For: ${esc(item.q)}`}</span></span><span class="ev-count">${counts(item)}</span>${icon('chevron', 16)}</button>
        <div class="th-dock-body" id="ev-dock-body" ${S.dock ? '' : 'hidden'}>${S.dock ? evidenceBody(item, 'dock') : ''}</div></section>`;
  }

  // ---- Public API for the prototype shell ----
  function render(ctx) {
    const body = S.items.length
      ? `<p class="ai-scope">${scopeLine(ctx.org, ctx.perms)}</p>${VARIANT === 'b' ? thread(ctx, pickB, markB) : thread(ctx, evidenceA, markA)}`
      : hello(ctx);
    return `<section class="ai ai-evidence th th-${VARIANT}" aria-labelledby="ai-title">${head()}<div class="ai-body" id="ai-log">${body}</div>${VARIANT === 'b' ? dock() : ''}${composer()}${foot}${live()}</section>`;
  }
  function flash(el) {
    if (!el) return;
    el.scrollIntoView({ block: 'nearest', behavior: reduced.matches ? 'auto' : 'smooth' });
    el.classList.remove('is-flash');
    void el.offsetWidth;
    el.classList.add('is-flash');
  }
  const panelOf = (id) => document.getElementById(VARIANT === 'b' ? 'ev-panel-dock' : `ev-panel-${id}`);
  function click(action, el, ctx) {
    const id = Number(el.dataset.item);
    switch (action) {
      case 'ai-retry': {
        const item = S.items.find((x) => x.id === id);
        S.items.splice(S.items.indexOf(item), 1);
        if (S.sim === 'unavailable') setSim('normal'); // in the prototype the outage ends
        ask(item.q, ctx);
        return true;
      }
      case 'ai-restart': {
        const sim = S.sim;
        epoch++;
        S = fresh();
        S.sim = sim;
        S.announce = 'New conversation.';
        ctx.renderAssistant({ focus: '#ai-q' });
        return true;
      }
      case 'ai-open-doc': ctx.openDoc(Number(el.dataset.id)); return true;
      case 'ai-new-request': ctx.toast('In the app, this opens New request with your question as its subject'); return true;
      case 'ai-library': ctx.goLibrary(); return true;
      case 'ai-fold':
        if (S.expanded.has(id)) S.expanded.delete(id); else S.expanded.add(id);
        ctx.renderAssistant({ focus: `[data-action="ai-fold"][data-item="${id}"]` });
        return true;
      case 'ai-cite': {
        S.tabs[id] = Number(el.dataset.n);
        if (VARIANT === 'b') { S.selected = id; S.dock = true; } else S.expanded.add(id);
        ctx.renderAssistant({ focus: `[data-action="ai-cite"][data-item="${id}"][data-n="${el.dataset.n}"]` });
        flash(panelOf(id));
        return true;
      }
      case 'ai-tab':
        S.tabs[id] = Number(el.dataset.n);
        ctx.renderAssistant({ focus: `.ev-tabs[data-item="${id}"] [data-n="${S.tabs[id]}"]` });
        flash(panelOf(id));
        return true;
      case 'ai-select':
        S.selected = id;
        S.dock = true;
        ctx.renderAssistant({ focus: `[data-action="ai-select"][data-item="${id}"]` });
        flash(panelOf(id));
        return true;
      case 'ai-dock': S.dock = !S.dock; ctx.renderAssistant({ focus: '[data-action="ai-dock"]' }); return true;
      case 'ai-sim': setSim(el.dataset.value); return true;
      case 'ai-script': {
        const list = script(ctx);
        S.draft = list[S.script % list.length];
        S.script++;
        ctx.renderAssistant({ focus: '#ai-q' });
        return true;
      }
      default: return false;
    }
  }
  const script = (ctx) => SCRIPT[audience(ctx.perms)];
  function setSim(value) {
    S.sim = value;
    document.querySelectorAll('.proto-ai').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.value === S.sim)));
  }
  function submit(ctx) {
    const box = document.getElementById('ai-q');
    ask(box ? box.value : S.draft, ctx);
  }
  function input(box) {
    S.draft = box.value;
    box.style.height = 'auto';
    box.style.height = `${Math.min(box.scrollHeight, 132)}px`;
    const count = [...S.draft].length;
    if (S.tooLong && count <= MAX) S.tooLong = false;
    const hint = document.getElementById('ai-q-hint');
    if (!!hint !== count > 800 || (hint && hint.classList.contains('is-over') !== count > MAX)) return 'rerender';
    if (hint) hint.textContent = count > MAX ? `Questions can have up to 1,000 characters (${count.toLocaleString('en-US')} now).` : `${count.toLocaleString('en-US')} / 1,000`;
    return null;
  }
  function keydown(event, ctx) {
    if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) { event.preventDefault(); submit(ctx); return true; }
    return false;
  }
  function tabKeys(event, ctx) {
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
  return {
    VARIANT, render, click, submit, input, keydown, tabKeys, script,
    reset() { const sim = S.sim; epoch++; S = fresh(); S.sim = sim; },
    ask, setSim, get sim() { return S.sim; },
  };
})();
