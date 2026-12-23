/*
 * VernuDesk — assistant panel prototypes (VD-S4-08): the three directions for the inside of the
 * assistant's second canvas. The behaviour mirrors the backend as built in VD-S4-03 to VD-S4-07:
 * - POST /api/organizations/{id}/assistant/questions, one question and one answer, no history sent;
 * - customers retrieve only published documents shared with them, the staff also internal ones;
 * - outcomes ANSWERED (with the cited excerpts as sources) or NO_EVIDENCE (no text, no sources);
 * - errors: 400 (more than 1000 characters), 429 (daily limit, retryAt), 503 (unavailable).
 * Retrieval and answers are simulated in the browser with sample data; nothing talks to the API.
 */
window.AI = (function () {
  'use strict';
  const K = window.KB;
  const { icon, esc } = K;
  const VARIANT = document.documentElement.dataset.assistant || 'thread';
  const MAX = 1000;
  const reduced = window.matchMedia('(prefers-reduced-motion: reduce)');
  Object.assign(K.ICONS, {
    quote: '<path d="M16 3a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2 1 1 0 0 1 1 1v1a2 2 0 0 1-2 2 1 1 0 0 0-1 1v2a1 1 0 0 0 1 1 6 6 0 0 0 6-6V5a2 2 0 0 0-2-2z"/><path d="M5 3a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2 1 1 0 0 1 1 1v1a2 2 0 0 1-2 2 1 1 0 0 0-1 1v2a1 1 0 0 0 1 1 6 6 0 0 0 6-6V5a2 2 0 0 0-2-2z"/>',
    send: '<path d="m5 12 7-7 7 7"/><path d="M12 19V5"/>',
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

  // Questions to start with, by audience; the last staff one only staff can get answered.
  const SUGGEST = {
    staff: ['How does a customer reset their password?', 'What do I do when a customer reports leaked credentials?', 'When are invoices sent?'],
    customer: ['How do I book an appointment online?', 'Can I cancel a visit the day before?', 'Where can I download my reports?'],
  };
  // Answers written for the suggested questions; free questions get a simpler simulated answer.
  // Each lists its excerpts as [document, paragraph or page]; they are used only if the person may read them.
  const CHUNKS = {
    'how does a customer reset their password?': [[101, 0], [101, 1]],
    'what do i do when a customer reports leaked credentials?': [[104, 0], [104, 1], [104, 2]],
    'when are invoices sent?': [[102, 2], [102, 4]],
    'how do i book an appointment online?': [[31, 0], [31, 1]],
    'can i cancel a visit the day before?': [[33, 0]],
    'where can i download my reports?': [[32, 3]],
  };
  const WRITTEN = {
    'how does a customer reset their password?':
      'Customers choose “Forgot your password?” on the sign-in page and enter the address they sign in with. The link works for 30 minutes and only once [1].\n\nIf the email does not arrive within five minutes, ask them to check their spam folder, or to have their IT team allow our sending domain [2].',
    'what do i do when a customer reports leaked credentials?':
      'Treat it as a security incident, even if it looks unlikely [1]. Assign the ticket to yourself, set the priority to High and add an internal note with what the customer reported, then call the on-call engineer instead of waiting for an email [2].\n\nNever ask the customer to send passwords, tokens or screenshots that show them [3].',
    'when are invoices sent?':
      'Invoices are issued on the first business day of each month and emailed to the billing contact [1]. An owner can change that contact in Settings, Billing; the change applies from the next invoice [2].',
    'how do i book an appointment online?':
      'You can book from the portal at any time: choose the clinic, the type of visit and a free slot, then confirm with the code sent by SMS [1].\n\nBookings made less than two hours ahead go to the reception queue and are confirmed by phone [2].',
    'can i cancel a visit the day before?':
      'Yes. Open the visit in the portal and choose Cancel. Cancelling less than 24 hours ahead may be charged, as agreed in your contract [1].',
    'where can i download my reports?':
      'Open the portal and choose My visits. Reports appear there within 48 hours of the visit [1].',
  };

  const STOP = new Set('a an and are as at be by can do does for from how i if in is it me my of on or our the their them they this to was we what when where which who why will with you your yours about after before into than that then there these those'.split(' '));
  const words = (text) => text.toLowerCase().normalize('NFD').replace(/[^\p{L}\p{N}\s]/gu, ' ').split(/\s+/).filter((w) => w.length > 2 && !STOP.has(w)).map((w) => w.slice(0, 5));
  /** The simulated search: published, readable and indexed documents only, nearest first, at most 5. */
  function retrieve(question, docs) {
    const listed = CHUNKS[question.trim().toLowerCase()];
    if (listed) {
      const found = listed.map(([id, at]) => {
        const d = docs.find((x) => x.id === id && x.publication === 'PUBLISHED' && x.indexing !== 'FAILED' && x.indexing !== 'PENDING');
        return d && chunksOf(d).find((c, i) => (d.type === 'PDF' ? c.page === at : i === at));
      });
      if (found.every(Boolean)) return found;
      if (found.some(Boolean)) return found.filter(Boolean);
    }
    const q = new Set(words(question));
    return docs
      .filter((d) => d.publication === 'PUBLISHED' && d.indexing !== 'FAILED' && d.indexing !== 'PENDING')
      .flatMap(chunksOf)
      .map((c) => ({ c, score: words(`${c.doc.title} ${c.text}`).filter((w) => q.has(w)).length }))
      .filter((x) => x.score >= 2)
      .sort((a, b) => b.score - a.score)
      .slice(0, 5)
      .map((x) => x.c);
  }
  function compose(question, excerpts) {
    const written = WRITTEN[question.trim().toLowerCase()];
    if (written) {
      const cited = [...written.matchAll(/\[(\d)\]/g)].map((m) => Number(m[1]));
      if (cited.every((n) => n <= excerpts.length)) return written;
    }
    return excerpts.slice(0, 2).map((c, i) => `${c.text.split(/(?<=\.)\s/)[0]} [${i + 1}]`).join(' ');
  }

  // ---- State ----
  let S = fresh();
  function fresh() {
    return { items: [], draft: '', sim: 'normal', active: -1, tab: 1, open: new Set(), history: false, announce: '' };
  }
  let seq = 0;
  const current = () => S.items[S.active] || null;

  function ask(text, ctx) {
    const question = text.trim();
    if (!question) return;
    if ([...question].length > MAX) {
      S.tooLong = true;
      ctx.renderAssistant();
      return;
    }
    S.tooLong = false;
    const item = { id: ++seq, q: question, status: 'loading' };
    S.items.push(item);
    S.active = S.items.length - 1;
    S.tab = 1;
    S.draft = '';
    S.history = false;
    S.announce = 'Searching the knowledge base…';
    ctx.renderAssistant({ scroll: true });
    const resolve = () => {
      const sim = S.sim;
      if (sim === 'limit') Object.assign(item, { status: 'limited' });
      else if (sim === 'unavailable') Object.assign(item, { status: 'unavailable' });
      else {
        const excerpts = sim === 'none' ? [] : retrieve(question, ctx.docs);
        if (!excerpts.length) Object.assign(item, { status: 'no_evidence' });
        else {
          const answer = compose(question, excerpts);
          const cited = new Set([...answer.matchAll(/\[(\d)\]/g)].map((m) => Number(m[1])));
          const sources = excerpts.map((c, i) => ({ n: i + 1, doc: c.doc, page: c.page, text: c.text })).filter((s) => cited.has(s.n));
          Object.assign(item, { status: 'answered', answer, sources });
        }
      }
      S.announce = { answered: `Answer ready, ${(item.sources || []).length} ${(item.sources || []).length === 1 ? 'source' : 'sources'}.`, no_evidence: 'No answer found in the knowledge base.', limited: 'Daily limit reached.', unavailable: 'The assistant is not available.' }[item.status];
      ctx.renderAssistant({ scroll: true, settled: item.id });
    };
    setTimeout(resolve, ctx.instant ? 0 : 1100);
  }

  // ---- Pieces shared by the three directions ----
  const audience = (perms) => (K.readsInternal(perms) ? 'staff' : 'customer');
  function scopeLine(org, perms) {
    return audience(perms) === 'staff'
      ? `Answers come only from ${esc(org.name)}'s published documents, internal ones included.`
      : `Answers come only from the help articles ${esc(org.name)} shares with customers.`;
  }
  const where = (s) => (s.doc.type === 'PDF' ? `PDF · page ${s.page}` : 'Article');
  /** Answer text: paragraphs, with each [n] made into the direction's citation. */
  function answerHtml(item, cite) {
    return item.answer.split(/\n{2,}/).map((p) => `<p>${esc(p).replace(/\s?\[(\d)\]/g, (_, n) => cite(Number(n), item))}</p>`).join('');
  }
  function citeChip(n, item) {
    const s = item.sources.find((x) => x.n === n);
    return `<button class="cite" type="button" data-action="ai-cite" data-item="${item.id}" data-n="${n}" aria-label="Source ${n}: ${esc(s.doc.title)}">${n}</button>`;
  }
  function skeleton(label) {
    return `<div class="ai-wait" role="status" aria-busy="true"><span class="ai-wait-label">${icon('search', 14)}${esc(label)}</span><span class="sk"></span><span class="sk"></span><span class="sk sk-short"></span></div>`;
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
        <p>Each person can ask 20 questions a day in ${esc(ctx.org.name)}. You can ask again tomorrow at 3:00 AM.</p></div></div>`;
    }
    if (item.status === 'unavailable') {
      return `<div class="ai-notice is-error">${icon('alert', 16)}<div><p class="ai-notice-title">The assistant isn't available right now</p>
        <p>Try again in a moment. Your question wasn't lost.</p>
        <div class="ai-notice-actions"><button class="btn btn-sm btn-secondary" type="button" data-action="ai-retry" data-item="${item.id}">${icon('refresh', 14)}Try again</button></div></div></div>`;
    }
    return '';
  }
  function composer(ctx, placement) {
    const count = [...S.draft].length;
    const over = count > MAX;
    const hint = S.tooLong || over
      ? `<p class="ai-count is-over" id="ai-q-hint">Questions can have up to 1,000 characters (${count.toLocaleString('en-US')} now).</p>`
      : count > 800 ? `<p class="ai-count" id="ai-q-hint">${count.toLocaleString('en-US')} / 1,000</p>` : '';
    const placeholder = placement === 'top' ? `Ask about ${ctx.org.name}…` : 'Ask a question';
    return `<form class="ai-compose ${placement === 'top' ? 'is-top' : ''}" data-ai="ask" novalidate>
        <label class="sr-only" for="ai-q">Ask the assistant</label>
        <textarea id="ai-q" rows="1" placeholder="${esc(placeholder)}" ${hint ? 'aria-describedby="ai-q-hint"' : ''} ${S.tooLong || over ? 'aria-invalid="true"' : ''}>${esc(S.draft)}</textarea>
        <button class="send" type="submit" aria-label="Send question" ${current() && current().status === 'loading' ? 'disabled' : ''}>${icon(placement === 'top' ? 'search' : 'send', 16)}</button>
      </form>${hint}`;
  }
  const foot = '<p class="ai-foot">AI answers can be wrong: check the sources. Questions go to Google Gemini\'s free tier, so use demo data only.</p>';
  function head(extra) {
    return `<header class="ai-head"><span class="ai-mark">${icon('sparkles', 16)}</span><h2 id="ai-title">Assistant <span class="ai-tag">AI</span></h2>${extra || ''}
      <button class="icon-btn" type="button" data-action="assistant" aria-label="Close assistant" title="Close  Esc">${icon('x', 18)}</button></header>`;
  }
  function suggestions(ctx, style) {
    return SUGGEST[audience(ctx.perms)].map((q) => `<button class="${style}" type="button" data-action="ai-suggest" data-q="${esc(q)}">${style === 'sugg-row' ? icon('search', 14) : ''}<span>${esc(q)}</span></button>`).join('');
  }
  const live = () => `<p class="sr-only" role="status" aria-live="polite">${esc(S.announce || '')}</p>`;

  // ---- Direction 1: Thread ----
  /** The cited sources, one entry per document, in the order of their first citation. */
  function byDocument(sources) {
    const groups = [];
    sources.forEach((s) => {
      const g = groups.find((x) => x.doc.id === s.doc.id);
      if (g) g.parts.push(s); else groups.push({ doc: s.doc, parts: [s] });
    });
    return groups;
  }
  const partsWhere = (g) => (g.doc.type === 'PDF' ? `PDF · ${g.parts.length > 1 ? 'pages' : 'page'} ${g.parts.map((p) => p.page).join(', ')}` : g.parts.length > 1 ? `Article · ${g.parts.length} passages` : 'Article');
  function sourceRow(g, item) {
    const key = `${item.id}:${g.doc.id}`;
    const open = S.open.has(key);
    const nums = g.parts.map((p) => `<span class="src-n">${p.n}</span>`).join('');
    return `<li class="src" ${g.parts.map((p) => `data-n${p.n}`).join(' ')} id="src-${item.id}-${g.parts[0].n}">
        <button class="src-main" type="button" data-action="ai-open-doc" data-id="${g.doc.id}"><span class="src-nums">${nums}</span><span class="src-text"><strong>${esc(g.doc.title)}</strong><small>${partsWhere(g)}</small></span></button>
        <button class="src-toggle" type="button" data-action="ai-excerpt" data-key="${key}" aria-expanded="${open}" aria-controls="ex-${item.id}-${g.doc.id}" aria-label="${open ? 'Hide' : 'Show'} the cited text of ${esc(g.doc.title)}">${icon('quote', 14)}</button>
        <div class="src-quote" id="ex-${item.id}-${g.doc.id}" ${open ? '' : 'hidden'}>${g.parts.map((p) => `<blockquote><span class="src-n">${p.n}</span>${esc(p.text)}</blockquote>`).join('')}</div></li>`;
  }
  function thread(ctx) {
    const turns = S.items.map((item) => {
      let reply;
      if (item.status === 'loading') reply = skeleton(`Searching ${ctx.org.name}'s knowledge…`);
      else if (item.status === 'answered') {
        reply = `<div class="msg msg-ai"><div class="msg-meta">${icon('sparkles', 13)}AI answer</div>${answerHtml(item, citeChip)}
          <p class="src-label">Sources</p><ul class="srcs">${byDocument(item.sources).map((g) => sourceRow(g, item)).join('')}</ul></div>`;
      } else reply = stateNotice(item, ctx);
      return `<div class="turn" data-turn="${item.id}"><p class="msg msg-user">${esc(item.q)}</p>${reply}</div>`;
    }).join('');
    const body = S.items.length ? `<p class="ai-scope">${scopeLine(ctx.org, ctx.perms)} Each question is answered on its own.</p>${turns}` : `<div class="ai-hello">
        <span class="ai-hello-mark">${icon('sparkles', 22)}</span><h3>Ask about ${esc(ctx.org.name)}</h3><p>${scopeLine(ctx.org, ctx.perms)}</p>
        <div class="sugg">${suggestions(ctx, 'sugg-chip')}</div></div>`;
    return `<section class="ai ai-thread" aria-labelledby="ai-title">${head()}<div class="ai-body" id="ai-log">${body}</div>${composer(ctx, 'bottom')}${foot}${live()}</section>`;
  }

  // ---- Direction 2: Brief ----
  function supCite(n, item) {
    const s = item.sources.find((x) => x.n === n);
    return `<a class="sup" href="#brief-src-${item.id}-${n}" data-action="ai-cite" data-item="${item.id}" data-n="${n}" aria-label="Source ${n}: ${esc(s.doc.title)}">${n}</a>`;
  }
  function briefCard(g, item) {
    return `<li class="bcard"><div class="bcard-head">${K.typeIcon(g.doc)}<span class="src-text"><strong>${esc(g.doc.title)}</strong><small>${partsWhere(g)}</small></span></div>
      ${g.parts.map((p) => `<blockquote id="brief-src-${item.id}-${p.n}"><span class="src-n">${p.n}</span><span>${esc(p.text)}</span></blockquote>`).join('')}
      <button class="link-btn" type="button" data-action="ai-open-doc" data-id="${g.doc.id}">Open ${g.doc.type === 'PDF' ? 'PDF' : 'article'}</button></li>`;
  }
  function brief(ctx) {
    const item = current();
    let main;
    if (!item) {
      main = `<div class="brief-empty"><p class="brief-kicker">Try asking</p><div class="sugg-list">${suggestions(ctx, 'sugg-row')}</div></div>`;
    } else {
      let content;
      if (item.status === 'loading') content = skeleton(`Searching ${ctx.org.name}'s knowledge…`);
      else if (item.status === 'answered') {
        content = `<div class="brief-answer"><p class="brief-kicker">${icon('sparkles', 13)}AI answer</p>${answerHtml(item, supCite)}</div>
          <p class="src-label">Sources <span>${byDocument(item.sources).length}</span></p><ul class="bcards">${byDocument(item.sources).map((g) => briefCard(g, item)).join('')}</ul>`;
      } else content = stateNotice(item, ctx);
      main = `<article class="brief" data-turn="${item.id}"><h3 class="brief-q" tabindex="-1" id="brief-q">${esc(item.q)}</h3>${content}</article>`;
    }
    const earlier = S.items.map((it, i) => ({ it, i })).filter(({ i }) => i !== S.active).reverse();
    const list = earlier.length ? `<div class="earlier"><p class="src-label">Earlier in this session</p><ul>${earlier.map(({ it, i }) => `<li><button type="button" data-action="ai-show" data-index="${i}">${icon(it.status === 'answered' ? 'sparkles' : it.status === 'no_evidence' ? 'book' : 'info', 14)}<span>${esc(it.q)}</span></button></li>`).join('')}</ul></div>` : '';
    return `<section class="ai ai-brief" aria-labelledby="ai-title">${head()}<div class="brief-top">${composer(ctx, 'top')}<p class="ai-scope">${scopeLine(ctx.org, ctx.perms)}</p></div>
      <div class="ai-body" id="ai-log">${main}${list}</div>${foot}${live()}</section>`;
  }

  // ---- Direction 3: Evidence ----
  function markCite(n, item) {
    const s = item.sources.find((x) => x.n === n);
    return `<button class="mark" type="button" data-action="ai-tab" data-n="${n}" aria-pressed="${S.tab === n}" aria-controls="ev-panel" aria-label="Show source ${n}: ${esc(s.doc.title)}">${n}</button>`;
  }
  function evidence(ctx) {
    const item = current();
    const historyBtn = S.items.length > 1
      ? `<button class="icon-btn" type="button" data-action="ai-history" aria-expanded="${S.history}" aria-controls="ai-history" aria-label="Recent questions" title="Recent questions">${icon('history', 18)}</button>`
      : '';
    const historyMenu = S.history
      ? `<div class="ev-history" id="ai-history"><p class="src-label">This session</p>${S.items.map((it, i) => `<button type="button" data-action="ai-show" data-index="${i}" ${i === S.active ? 'aria-current="true"' : ''}><span>${esc(it.q)}</span></button>`).join('')}</div>`
      : '';
    let main;
    if (!item) {
      main = `<div class="ai-hello"><span class="ai-hello-mark">${icon('quote', 22)}</span><h3>Answers you can check</h3><p>${scopeLine(ctx.org, ctx.perms)} Every answer shows the passages it comes from.</p><div class="sugg">${suggestions(ctx, 'sugg-chip')}</div></div>`;
    } else if (item.status === 'loading') {
      main = `<p class="ev-asked"><span>You asked</span>${esc(item.q)}</p>${skeleton(`Searching ${ctx.org.name}'s knowledge…`)}`;
    } else if (item.status === 'answered') {
      const s = item.sources.find((x) => x.n === S.tab) || item.sources[0];
      const docs = new Set(item.sources.map((x) => x.doc.id)).size;
      main = `<p class="ev-asked"><span>You asked</span>${esc(item.q)}</p>
        <div class="ev-answer">${answerHtml(item, markCite)}</div>
        <section class="ev" aria-label="Evidence"><div class="ev-head"><p class="src-label">Evidence</p><span class="ev-count">${item.sources.length} ${item.sources.length === 1 ? 'passage' : 'passages'} · ${docs} ${docs === 1 ? 'document' : 'documents'}</span></div>
          <div class="ev-tabs" role="tablist" aria-label="Sources">${item.sources.map((x) => `<button type="button" role="tab" data-action="ai-tab" data-n="${x.n}" aria-selected="${x.n === s.n}" aria-controls="ev-panel" ${x.n === s.n ? '' : 'tabindex="-1"'}><span class="src-n">${x.n}</span><span class="ev-tab-title">${esc(x.doc.title)}</span></button>`).join('')}</div>
          <div class="ev-panel" id="ev-panel" role="tabpanel"><div class="ev-doc">${K.typeIcon(s.doc)}<span class="src-text"><strong>${esc(s.doc.title)}</strong><small>${where(s)}</small></span></div>
            <blockquote>${esc(s.text)}</blockquote><button class="btn btn-sm btn-secondary" type="button" data-action="ai-open-doc" data-id="${s.doc.id}">Open ${s.doc.type === 'PDF' ? 'PDF' : 'article'}</button></div></section>`;
    } else {
      main = `<p class="ev-asked"><span>You asked</span>${esc(item.q)}</p>${stateNotice(item, ctx)}`;
    }
    return `<section class="ai ai-evidence" aria-labelledby="ai-title">${head(historyBtn)}${historyMenu}<div class="ai-body" id="ai-log">${main}</div>${composer(ctx, 'bottom')}${foot}${live()}</section>`;
  }

  // ---- Public API for the prototype shell ----
  function render(ctx) {
    return VARIANT === 'brief' ? brief(ctx) : VARIANT === 'evidence' ? evidence(ctx) : thread(ctx);
  }
  function flash(el) {
    if (!el) return;
    el.scrollIntoView({ block: 'nearest', behavior: reduced.matches ? 'auto' : 'smooth' });
    el.classList.remove('is-flash');
    void el.offsetWidth;
    el.classList.add('is-flash');
  }
  function click(action, el, ctx) {
    switch (action) {
      case 'ai-suggest': ask(el.dataset.q, ctx); return true;
      case 'ai-retry': {
        const item = S.items.find((x) => x.id === Number(el.dataset.item));
        S.items.splice(S.items.indexOf(item), 1);
        // In the prototype, trying again works: the simulated outage ends.
        if (S.sim === 'unavailable') setSim('normal');
        ask(item.q, ctx);
        return true;
      }
      case 'ai-open-doc': ctx.openDoc(Number(el.dataset.id)); return true;
      case 'ai-new-request': ctx.toast('In the app, this opens New request with your question as its subject'); return true;
      case 'ai-library': ctx.goLibrary(); return true;
      case 'ai-excerpt': {
        const key = el.dataset.key;
        if (S.open.has(key)) S.open.delete(key); else S.open.add(key);
        ctx.renderAssistant({ focus: `[data-key="${key}"]` });
        return true;
      }
      case 'ai-cite': {
        const [item, n] = [el.dataset.item, el.dataset.n];
        flash(VARIANT === 'brief' ? document.getElementById(`brief-src-${item}-${n}`) : document.querySelector(`[data-turn="${item}"] [data-n${n}]`));
        return true;
      }
      case 'ai-tab': S.tab = Number(el.dataset.n); ctx.renderAssistant({ focus: `.ev-tabs [data-n="${S.tab}"]` }); flash(document.getElementById('ev-panel')); return true;
      case 'ai-show': S.active = Number(el.dataset.index); S.tab = 1; S.history = false; ctx.renderAssistant({ focus: VARIANT === 'brief' ? '#brief-q' : '#ai-q' }); return true;
      case 'ai-history': S.history = !S.history; ctx.renderAssistant({ focus: S.history ? '#ai-history button' : '[data-action="ai-history"]' }); return true;
      case 'ai-sim': setSim(el.dataset.value); return true;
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
  function input(box) {
    S.draft = box.value;
    box.style.height = 'auto';
    box.style.height = `${Math.min(box.scrollHeight, 132)}px`;
    const count = [...S.draft].length;
    if (S.tooLong && count <= MAX) S.tooLong = false;
    const hint = document.getElementById('ai-q-hint');
    const shouldShow = count > 800;
    if (!!hint !== shouldShow || (hint && hint.classList.contains('is-over') !== count > MAX)) return 'rerender';
    if (hint) hint.textContent = count > MAX ? `Questions can have up to 1,000 characters (${count.toLocaleString('en-US')} now).` : `${count.toLocaleString('en-US')} / 1,000`;
    return null;
  }
  function keydown(event, ctx) {
    if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
      event.preventDefault();
      submit(ctx);
      return true;
    }
    return false;
  }
  function tabKeys(event, ctx) {
    if (VARIANT !== 'evidence' || !event.target.closest('.ev-tabs')) return false;
    if (!/^Arrow(Left|Right)$|^Home$|^End$/.test(event.key)) return false;
    const item = current();
    if (!item || !item.sources) return false;
    const ns = item.sources.map((s) => s.n);
    let i = ns.indexOf(S.tab);
    if (event.key === 'ArrowRight') i = (i + 1) % ns.length;
    if (event.key === 'ArrowLeft') i = (i - 1 + ns.length) % ns.length;
    if (event.key === 'Home') i = 0;
    if (event.key === 'End') i = ns.length - 1;
    event.preventDefault();
    S.tab = ns[i];
    ctx.renderAssistant({ focus: `.ev-tabs [data-n="${S.tab}"]` });
    return true;
  }
  return {
    VARIANT, render, click, submit, input, keydown, tabKeys,
    reset() { const sim = S.sim; S = fresh(); S.sim = sim; },
    ask, setSim, get sim() { return S.sim; },
  };
})();
