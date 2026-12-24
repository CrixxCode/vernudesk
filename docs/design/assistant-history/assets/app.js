/*
 * VernuDesk — assistant history prototypes (VD-S5-13): the approved shell and knowledge library
 * (copied from docs/design/assistant-thread/assets/app.js), with the built thread panel and one of the
 * two ways of history.js to reach saved conversations. Citations open the cited document in the library.
 */
(function () {
  'use strict';
  const K = window.KB;
  const { icon, esc } = K;

  const root = document.documentElement;
  const LAYOUT = 'page';
  const DIRECTIONS = [['a', 'A · List', 'dir-a-list.html'], ['b', 'B · Menu', 'dir-b-menu.html']];
  const DIRECTION_NAME = DIRECTIONS.find(([id]) => id === window.AI.VARIANT)[1];
  const ME = K.ACCOUNT.name;

  const DB = {};
  const docsOf = (orgId) => (DB[orgId] = DB[orgId] || K.seed(orgId));
  const FILTERS = [
    { id: 'all', label: 'All', test: () => true },
    { id: 'published', label: 'Published', test: (d) => d.publication === 'PUBLISHED' },
    { id: 'drafts', label: 'Drafts', test: (d) => d.publication === 'DRAFT' },
    { id: 'attention', label: 'Needs attention', test: (d) => d.indexing === 'FAILED' },
  ];

  // ---- State ----
  const storeKey = 'vd-assistant-history-proto';
  const mobile = window.matchMedia('(max-width: 760px)');
  const narrow = window.matchMedia('(max-width: 860px)');
  let state = { org: 'demo', page: 'knowledge', panel: null, docId: null, filter: 'all', query: '', collapsed: false, theme: 'system', ai: true, sim: 'normal' };
  try {
    const saved = JSON.parse(localStorage.getItem(storeKey) || '{}');
    ['org', 'collapsed', 'theme'].forEach((k) => { if (k in saved) state[k] = saved[k]; });
  } catch (_) { /* prototype only */ }
  let editing = false;
  let draft = { title: '', body: '', errors: {} };
  let form = { title: '', body: '', visibility: 'INTERNAL', file: null, errors: null };
  let confirmDelete = false;
  let animated = null;
  let lastOpener = null;

  const currentOrg = () => K.ORGS.find((o) => o.id === state.org) || K.ORGS[0];
  const permsOf = (org) => new Set(K.PERMS[org.role]);
  const currentDoc = () => docsOf(state.org).find((d) => d.id === state.docId) || null;
  const canRead = (perms, d) => K.isManager(perms) || (d.publication === 'PUBLISHED' && (K.readsInternal(perms) || d.visibility === 'SHARED_WITH_CUSTOMERS'));
  function visibleDocs(perms) {
    let list = docsOf(state.org).filter((d) => canRead(perms, d));
    if (K.isManager(perms)) list = list.filter((FILTERS.find((f) => f.id === state.filter) || FILTERS[0]).test);
    const q = state.query.trim().toLowerCase();
    return q ? list.filter((d) => d.title.toLowerCase().includes(q)) : list;
  }

  // ---- Lists ----
  const sampleTag = '<span class="sample-tag">Sample data</span>';
  function loadError() {
    return `<div class="notice is-error" role="alert">${icon('alert', 16)}<p>We couldn't load the library. Check your connection and try again.</p>
      <button class="btn btn-secondary btn-sm" type="button" data-action="retry">${icon('refresh', 14)}Try again</button></div>`;
  }
  function listEmpty(perms) {
    if (state.query.trim()) return K.empty('search', 'No documents match', `Nothing with “${state.query.trim()}” in its title.`, '<button class="btn btn-secondary btn-sm" type="button" data-action="clear-search">Clear search</button>');
    if (!K.isManager(perms)) {
      return K.isStaff(perms)
        ? K.empty('book', 'Nothing published yet', 'Articles and PDF files appear here once an administrator publishes them.')
        : K.empty('book', 'No help articles yet', 'Articles your support team shares with you will appear here.');
    }
    const text = {
      all: ['Your library is empty', 'Write an article or upload a PDF. Both start as drafts.'],
      published: ['Nothing published yet', 'Publish a draft to let your team, and customers if it is shared, read it.'],
      drafts: ['No drafts', 'New articles and PDF files start here.'],
      attention: ['Nothing needs attention', 'Documents that could not be indexed appear here.'],
    }[state.filter];
    return K.empty('book', text[0], text[1], state.filter === 'all' ? `<button class="btn btn-primary" type="button" data-action="new-article">${icon('plus', 16)}New article</button>` : '');
  }
  function toolbar(perms, compact) {
    const all = docsOf(state.org);
    const tabs = K.isManager(perms)
      ? `<div class="segmented" role="group" aria-label="Filter documents">${FILTERS.filter((f) => !compact || f.id !== 'attention' || all.some(f.test))
          .map((f) => `<button type="button" data-action="filter" data-value="${f.id}" aria-pressed="${f.id === state.filter}">${compact && f.id === 'attention' ? 'Failed' : f.label}${state.sim === 'normal' && !compact ? `<span class="n">${all.filter(f.test).length}</span>` : ''}</button>`).join('')}</div>`
      : '';
    const search = `<label class="search">${icon('search', 16)}<span class="sr-only">Search by title</span><input id="q" type="search" placeholder="Search by title" autocomplete="off" value="${esc(state.query)}"></label>`;
    return `<div class="toolbar${compact ? ' is-compact' : ''}">${tabs}${search}</div>`;
  }

  function results(perms) {
    if (LAYOUT === 'editor') return compactList(perms);
    if (LAYOUT === 'shelves') return cards(perms);
    return table(perms);
  }

  function table(perms) {
    const manager = K.isManager(perms);
    const staff = K.readsInternal(perms);
    const head = manager
      ? '<th scope="col">Title</th><th scope="col" class="col-opt">Visibility</th><th scope="col">Status</th><th scope="col" class="col-opt">Indexing</th><th scope="col" class="col-opt">Updated</th>'
      : `<th scope="col">Title</th>${staff ? '<th scope="col" class="col-opt">Visibility</th>' : ''}<th scope="col" class="col-opt">Updated</th>`;
    const cols = manager ? 5 : staff ? 3 : 2;
    if (state.sim === 'loading') {
      const rows = Array.from({ length: 6 }, () => `<tr>${Array.from({ length: cols }, (_, i) => `<td class="${i ? 'col-opt' : ''}"><span class="skeleton" style="width:${i ? 55 : 70}%"></span></td>`).join('')}</tr>`).join('');
      return `<div class="table-wrap" aria-busy="true"><table class="table"><caption class="sr-only">Loading documents</caption><thead><tr>${head}</tr></thead><tbody>${rows}</tbody></table></div>`;
    }
    if (state.sim === 'error') return loadError();
    const list = state.sim === 'empty' ? [] : visibleDocs(perms);
    if (!list.length) return listEmpty(perms);
    const rows = list.map((d) => {
      const title = `<td class="subject"><span class="doc-title">${K.typeIcon(d)}<span><a href="#doc-${d.id}" data-action="open-doc" data-id="${d.id}">${esc(d.title)}</a><small>${d.type === 'PDF' ? `PDF · ${K.size(d.file.size)}` : 'Article'}</small></span></span></td>`;
      return manager
        ? `<tr class="is-row" data-action="open-doc" data-id="${d.id}">${title}<td class="col-opt">${K.visTag(d)}</td><td>${K.pubBadge(d)}</td><td class="col-opt">${K.idx(d)}</td><td class="col-opt muted">${esc(d.updated)}</td></tr>`
        : `<tr class="is-row" data-action="open-doc" data-id="${d.id}">${title}${staff ? `<td class="col-opt">${K.visTag(d)}</td>` : ''}<td class="col-opt muted">${esc(d.updated)}</td></tr>`;
    }).join('');
    return `<div class="table-wrap"><table class="table"><thead><tr>${head}</tr></thead><tbody>${rows}</tbody></table></div>`;
  }

  function compactList(perms) {
    if (state.sim === 'loading') return `<ul class="list" aria-busy="true">${Array.from({ length: 7 }, () => '<li class="list-item"><span class="skeleton" style="width:85%"></span><span></span><span class="li-meta"><span class="skeleton" style="width:40%"></span></span></li>').join('')}</ul>`;
    if (state.sim === 'error') return `<div style="padding:14px">${loadError()}</div>`;
    const list = state.sim === 'empty' ? [] : visibleDocs(perms);
    if (!list.length) return `<div style="padding:14px">${listEmpty(perms)}</div>`;
    const manager = K.isManager(perms);
    const item = (d) => `<li><a class="list-item doc-item" href="#doc-${d.id}" data-action="open-doc" data-id="${d.id}" ${state.panel === 'doc' && d.id === state.docId ? 'aria-current="true"' : ''}>
        <span class="li-subject">${K.typeIcon(d)}<span>${esc(d.title)}</span></span><span class="li-time">${esc(d.updated)}</span>
        <span class="li-meta">${K.readsInternal(perms) ? K.visTag(d) : ''}${manager ? K.idx(d) : ''}</span></a></li>`;
    if (!manager) return `<ul class="list">${list.map(item).join('')}</ul>`;
    const group = (label, docs) => (docs.length ? `<li class="list-group" role="presentation">${label}<span>${docs.length}</span></li>${docs.map(item).join('')}` : '');
    return `<ul class="list">${group('Drafts', list.filter((d) => d.publication === 'DRAFT'))}${group('Published', list.filter((d) => d.publication === 'PUBLISHED'))}</ul>`;
  }

  function cards(perms) {
    if (state.sim === 'loading') return `<div class="cards" aria-busy="true">${Array.from({ length: 6 }, () => '<div class="card"><span class="skeleton" style="width:40%"></span><span class="skeleton" style="width:80%;height:18px"></span><span class="skeleton" style="width:100%"></span></div>').join('')}</div>`;
    if (state.sim === 'error') return loadError();
    const list = state.sim === 'empty' ? [] : visibleDocs(perms);
    if (!list.length) return listEmpty(perms);
    const manager = K.isManager(perms);
    const card = (d) => `<a class="card${state.panel === 'doc' && d.id === state.docId ? ' is-current' : ''}" href="#doc-${d.id}" data-action="open-doc" data-id="${d.id}" ${state.panel === 'doc' && d.id === state.docId ? 'aria-current="true"' : ''}>
        <span class="card-top">${K.typeIcon(d)}${manager ? K.pubBadge(d) : ''}</span>
        <span class="card-title">${esc(d.title)}</span>
        <span class="card-text">${K.excerpt(d)}</span>
        <span class="card-foot">${manager ? K.idx(d) : ''}<span class="muted">${esc(d.updated)}</span></span></a>`;
    if (!K.readsInternal(perms)) return `<div class="cards">${list.map(card).join('')}</div>`;
    const shelf = (id, label, help, docs) => (docs.length ? `<section class="shelf" aria-labelledby="shelf-${id}"><h2 id="shelf-${id}">${label}<span>${docs.length}</span></h2><p>${help}</p><div class="cards">${docs.map(card).join('')}</div></section>` : '');
    return shelf('shared', 'Shared with customers', 'Staff and customers can read these.', list.filter((d) => d.visibility === 'SHARED_WITH_CUSTOMERS'))
      + shelf('internal', 'Internal', 'Only staff can read these.', list.filter((d) => d.visibility === 'INTERNAL'));
  }

  // ---- Document ----
  function docHead(d, perms, level) {
    const manager = K.isManager(perms);
    const tags = `${K.typeIcon(d)}<span>${K.typeLabel(d)}</span>${manager ? K.pubBadge(d) : ''}${K.readsInternal(perms) ? K.visTag(d, true) : ''}`;
    const meta = manager ? `Updated ${esc(d.updated)} · created by ${esc(d.author)}` : `Updated ${esc(d.updated)}`;
    const edit = manager && !editing && LAYOUT !== 'editor'
      ? `<button class="btn btn-sm btn-secondary" type="button" data-action="edit">${icon('pencil', 14)}${d.type === 'PDF' ? 'Rename' : 'Edit'}</button>` : '';
    return `<header class="t-head doc-head"><div class="t-id">${tags}</div>
      <div class="doc-head-row"><h${level} id="doc-title" tabindex="-1">${esc(d.title)}</h${level}>${edit}</div><p class="t-sub">${meta}</p></header>`;
  }

  function editForm(d) {
    const e = draft.errors || {};
    const err = (k) => (e[k] ? `<p class="field-error" id="e-${k}-error">${esc(e[k])}</p>` : '');
    const inv = (k) => (e[k] ? `aria-invalid="true" aria-describedby="e-${k}-error"` : '');
    return `<form class="form edit-form" data-action="save" novalidate aria-label="Edit document">
      <div class="field"><label for="e-title">Title</label><input class="input" id="e-title" maxlength="${K.MAX_TITLE}" value="${esc(draft.title)}" ${inv('title')}>${err('title')}</div>
      ${d.type === 'ARTICLE' ? `<div class="field"><label for="e-body">Text</label><textarea class="textarea is-tall" id="e-body" maxlength="${K.MAX_BODY}" ${inv('body')}>${esc(draft.body)}</textarea>${err('body')}</div>` : ''}
      <p class="field-row">${icon('info', 14)}<span>Saving a new ${d.type === 'PDF' ? 'title' : 'title or text'} sends the document to be indexed again. Until then, the assistant can't use it.</span></p>
      <div class="form-actions"><button class="btn btn-primary" type="submit">Save changes</button><button class="btn btn-quiet" type="button" data-action="cancel-edit">Cancel</button></div>
    </form>`;
  }

  function docMain(d, perms) {
    if (editing && K.isManager(perms)) return editForm(d);
    const content = d.type === 'PDF' ? K.fileCard(d, K.isManager(perms)) : `<div class="doc-body">${K.paragraphs(d.body)}</div>`;
    return `<article class="doc-main">${content}</article>`;
  }

  function deleteBlock(d) {
    if (!confirmDelete) return `<button class="btn btn-sm btn-danger-quiet" type="button" data-action="confirm-delete">${icon('trash', 14)}Delete document</button>`;
    return `<div class="confirm" role="group" aria-labelledby="delete-text"><p id="delete-text">Delete “${esc(d.title)}” for good? ${d.type === 'PDF' ? 'Its file and its' : 'Its'} indexed text go with it. This can't be undone.</p>
      <div class="prop-actions"><button class="btn btn-sm btn-danger" type="button" data-action="delete">Delete</button><button class="btn btn-sm btn-quiet" type="button" data-action="cancel-delete">Cancel</button></div></div>`;
  }

  function publicationBlock(d) {
    const published = d.publication === 'PUBLISHED';
    const who = d.visibility === 'SHARED_WITH_CUSTOMERS' ? 'staff and customers' : 'staff';
    return `<div><span class="prop-label">Publication</span><div class="prop-value">${K.pubBadge(d)}</div>
      <p class="prop-help">${published ? `Visible to ${who}.` : 'Only owners and administrators see drafts. The assistant never uses them.'}</p>
      <div class="prop-actions"><button class="btn btn-sm ${published ? 'btn-secondary' : 'btn-primary'}" type="button" data-action="toggle-pub">${icon(published ? 'eyeoff' : 'eye', 14)}${published ? 'Move to drafts' : 'Publish'}</button></div></div>`;
  }
  function visibilityBlock(d) {
    const options = Object.entries(K.VISIBILITY).map(([k, v]) => `<option value="${k}" ${d.visibility === k ? 'selected' : ''}>${v.long}</option>`).join('');
    return `<div><label class="prop-label" for="f-vis">Visibility</label><select class="select" id="f-vis" data-change="visibility">${options}</select><p class="prop-help">${K.VISIBILITY[d.visibility].help}</p></div>`;
  }
  function manageProps(d, variant) {
    const facts = `<dl class="facts"><div><dt>Created by</dt><dd>${esc(d.author)}</dd></div><div><dt>Created</dt><dd>${esc(d.created)}</dd></div><div><dt>Updated</dt><dd>${esc(d.updated)}</dd></div></dl>`;
    const indexing = `<div><span class="prop-label">Indexing</span>${K.idx(d, 'block')}</div>`;
    if (variant === 'side') {
      return `<aside class="props" aria-label="Document settings">${publicationBlock(d)}${visibilityBlock(d)}<div class="props-sep"></div>${indexing}<div class="props-sep"></div>${facts}<div class="props-sep"></div>${deleteBlock(d)}</aside>`;
    }
    return `<section class="props-bar doc-props-bar" aria-label="Document settings">${publicationBlock(d)}${visibilityBlock(d)}${indexing}<div class="props-del">${deleteBlock(d)}</div></section>`;
  }

  function docView(d, perms, variant, level) {
    if (!K.isManager(perms)) return `<div class="reader">${docHead(d, perms, level)}${docMain(d, perms)}</div>`;
    if (variant === 'side') return `${docHead(d, perms, level)}<div class="doc-page"><div class="main">${docMain(d, perms)}</div>${manageProps(d, 'side')}</div>`;
    return `${docHead(d, perms, level)}${manageProps(d, 'bar')}${docMain(d, perms)}`;
  }

  /** Layout 2: the document is always editable for those who manage the library. */
  function docEditor(d, perms) {
    if (!K.isManager(perms)) return docView(d, perms, 'bar', 2);
    const published = d.publication === 'PUBLISHED';
    const options = Object.entries(K.VISIBILITY).map(([k, v]) => `<option value="${k}" ${d.visibility === k ? 'selected' : ''}>${v.long}</option>`).join('');
    const e = draft.errors || {};
    return `<div class="ed-bar" role="toolbar" aria-label="Document settings">
        <button class="btn btn-sm ${published ? 'btn-secondary' : 'btn-primary'}" type="button" data-action="toggle-pub">${icon(published ? 'eyeoff' : 'eye', 14)}${published ? 'Move to drafts' : 'Publish'}</button>
        <label class="sr-only" for="f-vis">Visibility</label><select class="select ed-vis" id="f-vis" data-change="visibility">${options}</select>
        ${K.idx(d)}
        <span class="ed-spacer"></span>
        ${d.indexing === 'INDEXED' || d.indexing === 'FAILED' ? `<button class="icon-btn" type="button" data-action="reindex" data-id="${d.id}" aria-label="Index again" title="Index again">${icon('refresh', 16)}</button>` : ''}
        <button class="icon-btn is-danger" type="button" data-action="confirm-delete" aria-label="Delete document" title="Delete document">${icon('trash', 16)}</button>
      </div>
      ${confirmDelete ? deleteBlock(d) : ''}
      ${d.indexing === 'FAILED' ? `<div class="notice is-error" role="alert">${icon('alert', 16)}<p>${esc(d.error)} Replace the file or try again.</p></div>` : ''}
      <form class="ed-form" data-action="save" novalidate aria-label="Edit document">
        <p class="ed-meta">${K.typeIcon(d)}${K.typeLabel(d)} · ${published ? 'Published' : 'Draft'} · updated ${esc(d.updated)} by ${esc(d.author)}</p>
        <label class="sr-only" for="e-title">Title</label>
        <input class="ed-title" id="e-title" maxlength="${K.MAX_TITLE}" value="${esc(draft.title)}" ${e.title ? 'aria-invalid="true" aria-describedby="e-title-error"' : ''}>
        ${e.title ? `<p class="field-error" id="e-title-error">${esc(e.title)}</p>` : ''}
        ${d.type === 'ARTICLE'
          ? `<label class="sr-only" for="e-body">Text</label><textarea class="ed-body" id="e-body" maxlength="${K.MAX_BODY}" ${e.body ? 'aria-invalid="true" aria-describedby="e-body-error"' : ''}>${esc(draft.body)}</textarea>${e.body ? `<p class="field-error" id="e-body-error">${esc(e.body)}</p>` : ''}`
          : K.fileCard(d, true)}
        <div class="savebar" ${isDirty(d) ? '' : 'hidden'}><span>${icon('info', 14)}Saving sends the document to be indexed again.</span><button class="btn btn-sm btn-quiet" type="button" data-action="discard">Discard</button><button class="btn btn-sm btn-primary" type="submit">Save</button></div>
      </form>`;
  }
  const isDirty = (d) => draft.title !== d.title || (d.type === 'ARTICLE' && draft.body !== d.body);

  // ---- New documents ----
  function formHead(title, text, level) {
    return `<header class="page-head"><div><h${level} id="page-title" tabindex="-1" ${level === 2 ? 'class="h-panel"' : ''}>${title}</h${level}><p>${text}</p></div></header>`;
  }
  function errorSummary() {
    const e = form.errors || {};
    if (!Object.keys(e).length) return '';
    return `<div class="error-summary" role="alert" tabindex="-1" id="error-summary"><h2>Check ${Object.keys(e).length === 1 ? 'this field' : 'these fields'}</h2><ul>${Object.entries(e).map(([k, v]) => `<li><a href="#f-${k}" data-action="focus" data-target="f-${k}">${esc(v)}</a></li>`).join('')}</ul></div>`;
  }
  const fErr = (k) => (form.errors && form.errors[k] ? `<p class="field-error" id="f-${k}-error">${esc(form.errors[k])}</p>` : '');
  const fInv = (k, extra) => (form.errors && form.errors[k] ? `aria-invalid="true" aria-describedby="f-${k}-error ${extra || ''}"` : extra ? `aria-describedby="${extra}"` : '');
  function visibilityRadios() {
    return `<div class="field"><span class="label" id="f-vis-label">Visibility</span>
      <div class="radio-row" role="radiogroup" aria-labelledby="f-vis-label">${Object.entries(K.VISIBILITY).map(([k, v]) => `<label><input type="radio" name="visibility" value="${k}" ${form.visibility === k ? 'checked' : ''}>${icon(v.icon, 14)}${v.long}</label>`).join('')}</div>
      <p class="field-row">${K.VISIBILITY[form.visibility].help} It stays a draft until you publish it.</p></div>`;
  }
  function newArticleForm(level) {
    return `${formHead('New article', 'Write it here and publish it when it is ready.', level)}
      <form class="form" data-action="create-article" novalidate>${errorSummary()}
        <div class="field"><label for="f-title">Title</label><input class="input" id="f-title" maxlength="${K.MAX_TITLE}" autocomplete="off" value="${esc(form.title)}" ${fInv('title', 'f-title-count')}>
          ${fErr('title')}<div class="field-row"><span>What the reader is looking for, like “Reset your password”.</span><span class="counter" id="f-title-count">${form.title.length}/${K.MAX_TITLE}</span></div></div>
        <div class="field"><label for="f-body">Text</label><textarea class="textarea is-tall" id="f-body" maxlength="${K.MAX_BODY}" ${fInv('body', 'f-body-help')}>${esc(form.body)}</textarea>
          ${fErr('body')}<div class="field-row"><span id="f-body-help">Plain text. Leave a blank line between paragraphs.</span><span class="counter" id="f-body-count">${form.body.length}/${K.MAX_BODY}</span></div></div>
        ${visibilityRadios()}
        <div class="form-actions"><button class="btn btn-primary" type="submit">Create draft</button><button class="btn btn-quiet" type="button" data-action="close-panel">Cancel</button></div>
      </form>`;
  }
  function newPdfForm(level) {
    const file = form.file
      ? `<ul class="files"><li><span class="file">${icon('pdf', 16)}<span class="fname">${esc(form.file.name)}</span><span class="fsize">${K.size(form.file.size)}</span><button class="x" type="button" data-action="remove-pdf" aria-label="Remove ${esc(form.file.name)}">${icon('x', 14)}</button></span></li></ul>`
      : '';
    return `${formHead('Upload PDF', 'The text of the PDF is extracted and indexed in the background.', level)}
      <form class="form" data-action="create-pdf" novalidate>${errorSummary()}
        <div class="field"><span class="label">File</span>
          <div class="dropzone" ${form.errors && form.errors.file ? 'data-invalid="true"' : ''}><button class="btn btn-secondary btn-sm" type="button" id="f-file" data-action="pick-pdf" ${fInv('file', 'f-file-help')}>${icon('upload', 15)}${form.file ? 'Choose another file' : 'Choose a PDF'}</button><span id="f-file-help">PDF up to 20 MB, with selectable text. Scanned pages without text can't be indexed.</span></div>
          ${fErr('file')}${file}</div>
        <div class="field"><label for="f-title">Title <span class="opt">(optional)</span></label><input class="input" id="f-title" maxlength="${K.MAX_TITLE}" autocomplete="off" placeholder="${form.file ? esc(form.file.name.replace(/\.pdf$/i, '')) : 'Uses the file name'}" value="${esc(form.title)}" ${fInv('title')}>${fErr('title')}</div>
        ${visibilityRadios()}
        <div class="form-actions"><button class="btn btn-primary" type="submit">Upload</button><button class="btn btn-quiet" type="button" data-action="close-panel">Cancel</button></div>
      </form>`;
  }
  const panelForm = (level) => (state.panel === 'new-article' ? newArticleForm(level) : newPdfForm(level));

  function placeholderPage(title) {
    return `<header class="page-head"><div><h1 id="page-title" tabindex="-1">${esc(title)}</h1></div></header>
      ${K.empty('info', 'Not part of this prototype', 'This page already exists in the app. These prototypes only cover the knowledge library.')}`;
  }

  // ---- Page content per layout ----
  function listIntro(org, perms) {
    const text = K.isManager(perms) ? `Articles and PDF files of ${org.name}. Drafts are only visible to you and other administrators.`
      : K.readsInternal(perms) ? `What ${org.name} has published for its team and customers.` : `Answers ${org.name} shares with you.`;
    return `<header class="page-head"><div><h1 id="page-title" tabindex="-1">${K.libraryLabel(perms)}</h1><p>${esc(text)}</p></div><div class="page-actions">${sampleTag}</div></header>`;
  }
  function enter(key) {
    const yes = animated !== key;
    animated = key;
    return yes ? ' detail-enter' : '';
  }
  function renderPage(org, perms) {
    if (state.page !== 'knowledge') return placeholderPage({ home: 'Home', tickets: K.isStaff(perms) ? 'Inbox' : 'My requests', members: 'Members', invitations: 'Invitations' }[state.page]);
    const d = currentDoc();
    const back = `<a class="back" href="#list" data-action="close-panel">${icon('left', 16)}${K.libraryLabel(perms)}</a>`;
    if (LAYOUT === 'page') {
      if (state.panel === 'new-article' || state.panel === 'new-pdf') return `<div class="${enter(state.panel).trim()} narrow">${back}${panelForm(1)}</div>`;
      if (state.panel === 'doc' && d) return `<div class="${enter(`d${d.id}`).trim()}">${back}${docView(d, perms, 'side', 1)}</div>`;
      animated = null;
      return `${listIntro(org, perms)}${toolbar(perms)}<div data-slot="results">${results(perms)}</div>`;
    }
    if (LAYOUT === 'editor') {
      let detail;
      if (state.panel === 'new-article' || state.panel === 'new-pdf') detail = `<div class="split-detail-inner${enter(state.panel)}">${back}${panelForm(2)}</div>`;
      else if (state.panel === 'doc' && d && state.sim === 'normal') detail = `<div class="split-detail-inner${enter(`d${d.id}`)}">${back}${docEditor(d, perms)}</div>`;
      else {
        animated = null;
        detail = `<div class="split-detail-inner">${K.empty('book', 'Select a document', K.isManager(perms) ? 'Choose one from the list to read, edit or publish it.' : 'Choose one from the list to read it.')}</div>`;
      }
      return `<div class="split${state.panel ? ' has-detail' : ''}">
        <section class="split-list" aria-labelledby="page-title"><div class="split-list-head"><h1 id="page-title" tabindex="-1">${K.libraryLabel(perms)}</h1>${toolbar(perms, true)}</div>
          <div class="split-list-body" data-slot="results">${results(perms)}</div></section>
        <section class="split-detail" aria-label="Document">${detail}</section></div>`;
    }
    return `${listIntro(org, perms)}${toolbar(perms)}<div data-slot="results">${results(perms)}</div>`;
  }

  function renderDrawer(org, perms) {
    const d = currentDoc();
    if (state.panel === 'new-article' || state.panel === 'new-pdf') {
      return `<section class="tc" aria-labelledby="page-title-2"><header class="tc-head"><span class="t-id" id="page-title-2">${state.panel === 'new-article' ? 'New article' : 'Upload PDF'}</span><button class="icon-btn" type="button" data-action="close-panel" aria-label="Close">${icon('x', 18)}</button></header>
        <div class="tc-body">${panelForm(2).replace('id="page-title"', 'id="new-title"')}</div></section>`;
    }
    if (state.panel === 'doc' && d) {
      return `<section class="tc" aria-labelledby="doc-title"><header class="tc-head"><span class="t-id">${K.typeIcon(d)}${K.typeLabel(d)}</span><button class="icon-btn" type="button" data-action="close-panel" aria-label="Close document" title="Close  Esc">${icon('x', 18)}</button></header>
        <div class="tc-body">${docView(d, perms, 'bar', 2)}</div></section>`;
    }
    return '';
  }

  /** What the assistant panel may know: the organization, the role's permissions and the readable documents. */
  function aiContext() {
    const org = currentOrg();
    const perms = permsOf(org);
    return {
      org, perms,
      docs: docsOf(state.org).filter((d) => d.publication === 'PUBLISHED' && canRead(perms, d)),
      instant: aiInstant,
      openDoc: (id) => { openDoc(id); if (mobile.matches) { state.ai = false; render(); focusId('doc-title'); } },
      goLibrary: () => { state.page = 'knowledge'; state.panel = null; render(); focusId('page-title'); },
      toast,
      renderAssistant,
    };
  }
  let aiInstant = false;
  function renderAssistant(options) {
    const opts = options || {};
    const activeId = document.activeElement && document.activeElement.id;
    const caret = activeId === 'ai-q' ? document.activeElement.selectionStart : null;
    slot('assistant').forEach((el) => {
      el.innerHTML = window.AI.render(aiContext());
      el.inert = !state.ai;
    });
    const box = document.getElementById('ai-q');
    if (box) { box.style.height = 'auto'; box.style.height = `${Math.min(box.scrollHeight, 132)}px`; }
    if (opts.focus) document.querySelector(opts.focus)?.focus({ preventScroll: true });
    else if (activeId === 'ai-q' && box) { box.focus({ preventScroll: true }); if (caret !== null) box.setSelectionRange(caret, caret); }
    const log = document.getElementById('ai-log');
    // A new turn starts at the top of the thread's view, so its question and answer read together.
    if (opts.scroll && log) log.querySelector(`[data-turn="${opts.scroll}"]`)?.scrollIntoView({ block: 'start', behavior: 'auto' });
    if (opts.settled) {
      log?.querySelector(`[data-turn="${opts.settled}"] > :last-child`)?.classList.add('is-new');
      document.querySelector('.th-dock')?.classList.add('is-new');
    }
  }

  function renderNav(perms, active) {
    const support = [
      { id: 'home', label: 'Home', icon: 'home' },
      { id: 'tickets', label: K.isStaff(perms) ? 'Inbox' : 'My requests', icon: K.isStaff(perms) ? 'inbox' : 'ticket' },
      { id: 'knowledge', label: K.libraryLabel(perms), icon: 'book' },
    ];
    const orgItems = [];
    if (perms.has('members:read')) orgItems.push({ id: 'members', label: 'Members', icon: 'users' });
    if (perms.has('invitations:read')) orgItems.push({ id: 'invitations', label: 'Invitations', icon: 'mailplus' });
    const group = (name, items) => `<div class="nav-group" role="group" aria-labelledby="nav-${name}"><div class="nav-label" id="nav-${name}">${name}</div>${items
      .map((i) => `<a class="nav-item" href="#${i.id}" data-action="go" data-page="${i.id}" data-tip="${i.label}" ${i.id === active ? 'aria-current="page"' : ''}>${icon(i.icon, 18)}<span class="nav-text">${i.label}</span></a>`).join('')}</div>`;
    return group('Support', support) + (orgItems.length ? group('Organization', orgItems) : '');
  }
  function renderOrgMenu(current) {
    return `<div class="menu-label">Your organizations</div>${K.ORGS.map((o) => `<button class="menu-item" type="button" ${o.id === current ? 'aria-current="true"' : ''} data-action="org" data-org="${o.id}"><span class="org-tile">${o.initials}</span><span class="menu-text">${esc(o.name)}<small>${K.ROLE_LABEL[o.role]}</small></span>${o.id === current ? `<span class="menu-check">${icon('check', 16)}</span>` : ''}</button>`).join('')}
      <p class="menu-note">Northwind shows the agent view, Lumen Clinics the customer view.</p>`;
  }
  function renderUserMenu() {
    const opt = (value, label, ic) => `<button type="button" data-action="theme" data-value="${value}" aria-pressed="${state.theme === value}">${icon(ic, 15)}<span>${label}</span></button>`;
    return `<div class="menu-account"><span class="avatar avatar-lg">${K.ACCOUNT.initials}</span><span><strong>${K.ACCOUNT.name}</strong><small>${K.ACCOUNT.email}</small></span></div>
      <div class="menu-sep"></div><div class="menu-label">Theme</div><div class="theme-switch" role="group" aria-label="Theme">${opt('system', 'System', 'monitor')}${opt('light', 'Light', 'sun')}${opt('dark', 'Dark', 'moon')}</div>
      <div class="menu-sep"></div><button class="menu-item" type="button" data-action="noop">${icon('logout', 16)}<span class="menu-text">Sign out</span></button>`;
  }
  function topActions(perms) {
    const ask = `<button class="btn btn-ghost" type="button" data-action="assistant" aria-controls="assistant" aria-expanded="${state.ai}" aria-label="Ask the assistant" aria-keyshortcuts="J">${icon('sparkles', 16)}<span class="hide-sm">Ask</span><kbd>J</kbd></button>`;
    if (!K.isManager(perms) || state.page !== 'knowledge') return ask;
    return `${ask}<button class="btn btn-secondary" type="button" data-action="new-pdf" aria-label="Upload PDF">${icon('upload', 16)}<span class="hide-sm">Upload PDF</span></button><button class="btn btn-primary" type="button" data-action="new-article" aria-label="New article">${icon('plus', 16)}<span class="hide-sm">New article</span></button>`;
  }

  // ---- Shell ----
  function shellMarkup() {
    return `<div class="shell">
      <aside class="side" id="sidebar" aria-label="Sidebar"><div class="side-inner">
        <div class="brand">${K.SYMBOL}<span class="brand-name">VernuDesk</span></div>
        <nav class="side-nav" data-slot="nav" aria-label="Organization navigation"></nav>
        <div class="side-foot"><button class="user-btn" type="button" data-action="menu" data-target="user" aria-controls="user-menu" aria-expanded="false" data-tip="Account and theme"><span class="avatar">${K.ACCOUNT.initials}</span><span class="user-text">${K.ACCOUNT.name}</span></button>
          <div class="menu" id="user-menu" data-menu="user" data-slot="user-menu"></div></div>
        <div class="org"><button class="org-btn" type="button" data-action="menu" data-target="org" aria-controls="org-menu" aria-expanded="false" data-tip="Switch organization">
            <span class="org-tile" data-slot="org-initials"></span><span class="org-text"><span data-slot="org-name"></span><small data-slot="org-role"></small></span>${icon('updown', 16)}<span class="sr-only">Switch organization</span></button>
          <div class="menu" id="org-menu" data-menu="org" data-slot="org-menu"></div></div>
      </div></aside>
      <div class="scrim" data-action="nav" aria-hidden="true"></div>
      <div class="stage">
        <section class="canvas" aria-label="Workspace">
          <header class="top">
            <button class="icon-btn desktop-only" type="button" data-action="collapse" aria-controls="sidebar" title="Toggle sidebar  [">${icon('panel', 18)}</button>
            <button class="icon-btn only-mobile" type="button" data-action="nav" aria-controls="sidebar" aria-expanded="false" aria-label="Open navigation">${icon('menu', 20)}</button>
            <div class="crumbs" data-slot="crumbs"></div><div class="top-actions" data-slot="top-actions"></div>
          </header>
          <main class="content" id="main"><div class="page" data-slot="page"></div></main>
        </section>
        ${LAYOUT === 'shelves' ? '<aside class="ticket-canvas" id="doc-canvas" data-slot="drawer" aria-label="Document"></aside>' : ''}
        <aside class="assistant" id="assistant" data-slot="assistant" aria-label="Assistant"></aside>
      </div>
    </div>
    <div class="toasts" role="status" aria-live="polite" data-slot="toasts"></div>
    <input type="file" id="file-picker" hidden accept=".pdf,application/pdf">`;
  }

  const $$ = (sel) => Array.from(document.querySelectorAll(sel));
  const slot = (name) => $$(`[data-slot="${name}"]`);

  function crumbs(org, perms) {
    const orgPart = `<span class="when-collapsed">${esc(org.name)}</span><span class="sep when-collapsed" aria-hidden="true">/</span>`;
    if (state.page !== 'knowledge') return `${orgPart}<strong>${{ home: 'Home', tickets: K.isStaff(perms) ? 'Inbox' : 'My requests', members: 'Members', invitations: 'Invitations' }[state.page]}</strong>`;
    const label = K.libraryLabel(perms);
    const d = currentDoc();
    if (state.panel && (LAYOUT === 'page' || (LAYOUT === 'editor' && narrow.matches))) {
      const leaf = state.panel === 'new-article' ? 'New article' : state.panel === 'new-pdf' ? 'Upload PDF' : d ? esc(d.title) : '';
      return `${orgPart}<a href="#list" data-action="close-panel" class="crumb-link">${label}</a><span class="sep" aria-hidden="true">/</span><strong class="crumb-leaf">${leaf}</strong>`;
    }
    return `${orgPart}<strong>${label}</strong>`;
  }

  function render() {
    const org = currentOrg();
    const perms = permsOf(org);
    if (!K.isManager(perms)) state.filter = 'all';
    const d = currentDoc();
    if (state.panel === 'doc' && (!d || !canRead(perms, d))) state.panel = null;
    if ((state.panel === 'new-article' || state.panel === 'new-pdf') && !K.isManager(perms)) state.panel = null;
    slot('nav').forEach((el) => (el.innerHTML = renderNav(perms, state.page)));
    slot('org-name').forEach((el) => (el.textContent = org.name));
    slot('org-initials').forEach((el) => (el.textContent = org.initials));
    slot('org-role').forEach((el) => (el.textContent = K.ROLE_LABEL[org.role]));
    slot('org-menu').forEach((el) => (el.innerHTML = renderOrgMenu(org.id)));
    slot('user-menu').forEach((el) => (el.innerHTML = renderUserMenu()));
    slot('crumbs').forEach((el) => (el.innerHTML = crumbs(org, perms)));
    slot('top-actions').forEach((el) => (el.innerHTML = topActions(perms)));
    slot('page').forEach((el) => {
      el.innerHTML = renderPage(org, perms);
      el.classList.toggle('page-split', LAYOUT === 'editor' && state.page === 'knowledge');
    });
    slot('drawer').forEach((el) => {
      el.innerHTML = renderDrawer(org, perms);
      el.inert = !(state.panel && state.page === 'knowledge');
    });
    renderAssistant();
    root.classList.toggle('is-collapsed', !!state.collapsed);
    root.classList.toggle('ai-open', !!state.ai);
    root.classList.toggle('ticket-open', LAYOUT === 'shelves' && !!state.panel && state.page === 'knowledge');
    if (state.theme === 'system') root.removeAttribute('data-theme');
    else root.setAttribute('data-theme', state.theme);
    $$('[data-action="collapse"]').forEach((b) => {
      b.setAttribute('aria-expanded', String(!state.collapsed));
      b.setAttribute('aria-label', state.collapsed ? 'Expand sidebar' : 'Collapse sidebar');
    });
    $$('.proto-state:not(.proto-ai)').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.value === state.sim)));
    const leaf = state.page !== 'knowledge' ? state.page : state.panel === 'doc' && currentDoc() ? currentDoc().title : K.libraryLabel(perms);
    document.title = `${leaf} · ${org.name} — VernuDesk assistant history, ${DIRECTION_NAME}`;
    try { localStorage.setItem(storeKey, JSON.stringify({ org: state.org, collapsed: state.collapsed, theme: state.theme })); } catch (_) { /* prototype only */ }
  }
  function renderResults() {
    const perms = permsOf(currentOrg());
    slot('results').forEach((el) => (el.innerHTML = results(perms)));
  }

  function focusId(id) {
    const el = document.getElementById(id);
    if (el) el.focus({ preventScroll: id !== 'error-summary' });
  }
  function scrollTop() {
    const main = document.getElementById('main');
    if (main && LAYOUT !== 'editor') main.scrollTop = 0;
    $$('.split-detail, .tc-body').forEach((el) => (el.scrollTop = 0));
  }
  function toast(text) {
    const box = slot('toasts')[0];
    const el = document.createElement('div');
    el.className = 'toast';
    el.innerHTML = `${icon('check', 16)}<span>${esc(text)}</span>`;
    box.appendChild(el);
    setTimeout(() => { el.classList.add('is-leaving'); setTimeout(() => el.remove(), 160); }, 2800);
  }

  /** The background job, simulated: Waiting, then Indexing, then Indexed (or Failed). */
  function patchIndexing(d) {
    $$(`[data-idx="${d.id}"]`).forEach((el) => { el.outerHTML = K.idx(d, el.dataset.variant); });
  }
  function runIndexing(d) {
    const run = (d.run = (d.run || 0) + 1);
    Object.assign(d, { indexing: 'PENDING', indexedAt: null, error: null });
    patchIndexing(d);
    setTimeout(() => { if (d.run !== run) return; d.indexing = 'PROCESSING'; patchIndexing(d); }, 1800);
    setTimeout(() => {
      if (d.run !== run) return;
      if (d.type === 'PDF' && /encrypted/i.test(d.file.name)) Object.assign(d, { indexing: 'FAILED', error: 'The PDF is encrypted.' });
      else Object.assign(d, { indexing: 'INDEXED', indexedAt: 'Just now' });
      patchIndexing(d);
      if (LAYOUT === 'editor' && state.docId === d.id) {
        const bar = document.querySelector('.ed-bar');
        if (bar && !bar.querySelector('[data-action="reindex"]')) captureAndRender(() => {});
      }
    }, 4200);
  }

  function startDraft(d) {
    draft = { title: d ? d.title : '', body: d && d.type === 'ARTICLE' ? d.body : '', errors: {} };
  }
  function resetForm() {
    form = { title: '', body: '', visibility: 'INTERNAL', file: null, errors: null };
  }
  function openDoc(id, trigger) {
    if (state.docId !== id) confirmDelete = false;
    state.page = 'knowledge';
    state.panel = 'doc';
    state.docId = id;
    editing = false;
    startDraft(currentDoc());
    if (LAYOUT === 'shelves') state.ai = false;
    lastOpener = trigger ? `[data-action="open-doc"][data-id="${id}"]` : null;
    render();
    scrollTop();
    focusId(LAYOUT === 'editor' && K.isManager(permsOf(currentOrg())) ? 'e-title' : 'doc-title');
  }
  function openNew(kind) {
    resetForm();
    state.page = 'knowledge';
    state.panel = kind;
    editing = false;
    if (LAYOUT === 'shelves') state.ai = false;
    render();
    scrollTop();
    focusId(kind === 'new-article' ? 'f-title' : 'f-file');
  }
  function closePanel() {
    state.panel = null;
    editing = false;
    confirmDelete = false;
    render();
    const back = lastOpener && document.querySelector(`a${lastOpener}`);
    if (back) back.focus({ preventScroll: LAYOUT !== 'shelves' });
    else focusId('page-title');
  }
  function captureDrafts() {
    const t = document.getElementById('e-title');
    if (t) draft.title = t.value;
    const b = document.getElementById('e-body');
    if (b) draft.body = b.value;
    const ft = document.getElementById('f-title');
    if (ft) form.title = ft.value;
    const fb = document.getElementById('f-body');
    if (fb) form.body = fb.value;
    const v = document.querySelector('input[name="visibility"]:checked');
    if (v) form.visibility = v.value;
  }
  function captureAndRender(change) {
    const active = document.activeElement && document.activeElement.id;
    captureDrafts();
    change();
    render();
    if (active) focusId(active);
  }
  function pdfProblem(file) {
    if (!/\.pdf$/i.test(file.name)) return 'The file must be a PDF.';
    if (file.size === 0) return 'The file is empty.';
    if (file.size > K.MAX_PDF) return 'The PDF is larger than 20 MB.';
    return null;
  }
  function validTitle(value, required) {
    const v = value.trim();
    if (!v) return required ? 'Enter a title.' : null;
    return v.length > K.MAX_TITLE ? `Use at most ${K.MAX_TITLE} characters.` : null;
  }

  // ---- Events ----
  document.body.insertAdjacentHTML('afterbegin', shellMarkup());
  let pickerTarget = null;
  const picker = document.getElementById('file-picker');
  picker.addEventListener('change', () => {
    const file = picker.files[0];
    picker.value = '';
    if (!file || !pickerTarget) return;
    captureDrafts();
    const pick = { name: file.name, size: file.size };
    if (pickerTarget === 'form') {
      form.file = pick;
      const problem = pdfProblem(pick);
      form.errors = problem ? Object.assign({}, form.errors, { file: problem }) : form.errors && Object.fromEntries(Object.entries(form.errors).filter(([k]) => k !== 'file'));
      if (problem) form.file = null;
      render();
      focusId('f-file');
      return;
    }
    const d = docsOf(state.org).find((x) => x.id === pickerTarget);
    const problem = pdfProblem(pick);
    if (problem) { toast(`Not replaced: ${problem.toLowerCase()}`); return; }
    d.file = pick;
    d.updated = 'Just now';
    render();
    runIndexing(d);
    toast('File replaced. Indexing the new file.');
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

  document.addEventListener('click', (event) => {
    window.AI.outside(event, aiContext());
    const el = event.target.closest('[data-action]');
    if (!el || el.tagName === 'FORM') {
      if (!event.target.closest('.menu')) closeMenus();
      return;
    }
    if (el.tagName === 'TR' && event.target.closest('a, button')) return;
    const action = el.dataset.action;
    if (el.tagName === 'A') event.preventDefault();
    if (window.AI.click(action, el, aiContext())) return;
    const d = currentDoc();
    switch (action) {
      case 'go':
        state.page = el.dataset.page;
        state.panel = null;
        closeMenus();
        setNav(false);
        render();
        focusId('page-title');
        break;
      case 'open-doc': openDoc(Number(el.dataset.id), el); break;
      case 'new-article': case 'new-pdf': closeMenus(); setNav(false); openNew(action); break;
      case 'close-panel': closePanel(); break;
      case 'filter':
        state.filter = el.dataset.value;
        render();
        document.querySelector(`[data-action="filter"][data-value="${state.filter}"]`)?.focus();
        break;
      case 'clear-search':
        state.query = '';
        render();
        focusId('q');
        break;
      case 'edit':
        startDraft(d);
        editing = true;
        confirmDelete = false;
        render();
        focusId('e-title');
        break;
      case 'cancel-edit':
        editing = false;
        startDraft(d);
        render();
        document.querySelector('[data-action="edit"]')?.focus();
        break;
      case 'discard':
        startDraft(d);
        render();
        focusId('e-title');
        break;
      case 'toggle-pub':
        captureAndRender(() => {
          d.publication = d.publication === 'PUBLISHED' ? 'DRAFT' : 'PUBLISHED';
          d.updated = 'Just now';
        });
        document.querySelector('[data-action="toggle-pub"]')?.focus();
        toast(d.publication === 'PUBLISHED'
          ? `Published. ${d.visibility === 'SHARED_WITH_CUSTOMERS' ? 'Staff and customers' : 'Staff'} can read it now.`
          : 'Moved to drafts. Nobody else sees it, and the assistant stops using it.');
        break;
      case 'reindex': {
        const target = docsOf(state.org).find((x) => x.id === Number(el.dataset.id));
        runIndexing(target);
        toast('Indexing it again');
        break;
      }
      case 'replace-file': pickerTarget = Number(el.dataset.id); picker.click(); break;
      case 'pick-pdf': captureDrafts(); pickerTarget = 'form'; picker.click(); break;
      case 'remove-pdf':
        captureDrafts();
        form.file = null;
        render();
        focusId('f-file');
        break;
      case 'confirm-delete':
        captureAndRender(() => { confirmDelete = true; });
        document.querySelector('.confirm .btn-danger')?.focus();
        break;
      case 'cancel-delete':
        captureAndRender(() => { confirmDelete = false; });
        document.querySelector('[data-action="confirm-delete"]')?.focus();
        break;
      case 'delete': {
        const list = docsOf(state.org);
        list.splice(list.indexOf(d), 1);
        confirmDelete = false;
        lastOpener = null;
        closePanel();
        toast(`“${d.title}” deleted`);
        break;
      }
      case 'download': toast('In the app, the file downloads after the server checks your access'); break;
      case 'focus': focusId(el.dataset.target); break;
      case 'sim':
        state.sim = el.dataset.value;
        if (LAYOUT !== 'page' && state.sim !== 'normal' && state.panel === 'doc') state.panel = null;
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
        state.docId = null;
        state.query = '';
        window.AI.reset();
        closeMenus();
        if (LAYOUT === 'editor' && !narrow.matches) selectFirst();
        render();
        break;
      case 'collapse': state.collapsed = !state.collapsed; render(); break;
      case 'assistant':
        captureDrafts();
        closeMenus();
        setNav(false);
        state.ai = !state.ai;
        render();
        if (state.ai) focusId('ai-q');
        else document.querySelector('.top [data-action="assistant"]')?.focus();
        break;
      case 'nav': setNav(!root.classList.contains('nav-open')); break;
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
      case 'dismiss-proto': document.querySelector('.proto').hidden = true; break;
      default: break;
    }
  });

  document.addEventListener('change', (event) => {
    const el = event.target.closest('[data-change], input[name="visibility"]');
    if (!el) return;
    if (el.name === 'visibility') {
      captureAndRender(() => {});
      document.querySelector('input[name="visibility"]:checked')?.focus();
      return;
    }
    const d = currentDoc();
    captureAndRender(() => { d.visibility = el.value; d.updated = 'Just now'; });
    toast(d.visibility === 'SHARED_WITH_CUSTOMERS'
      ? (d.publication === 'PUBLISHED' ? 'Shared with customers. They can read it now.' : 'Shared with customers once published.')
      : 'Made internal. Customers no longer see it.');
  });

  document.addEventListener('input', (event) => {
    const id = event.target.id;
    if (id === 'ai-q') { if (window.AI.input(event.target) === 'rerender') renderAssistant(); return; }
    if (id === 'hi-q') { window.AI.filter(event.target, aiContext()); return; }
    if (id === 'q') { state.query = event.target.value; renderResults(); return; }
    if (id === 'f-title' && document.getElementById('f-title-count')) document.getElementById('f-title-count').textContent = `${event.target.value.length}/${K.MAX_TITLE}`;
    if (id === 'f-body') document.getElementById('f-body-count').textContent = `${event.target.value.length}/${K.MAX_BODY}`;
    if ((id === 'e-title' || id === 'e-body') && LAYOUT === 'editor') {
      captureDrafts();
      const bar = document.querySelector('.savebar');
      if (bar) bar.hidden = !isDirty(currentDoc());
    }
  });

  document.addEventListener('submit', (event) => {
    if (event.target.closest('form[data-ai]')) { event.preventDefault(); window.AI.submit(aiContext()); return; }
    const formEl = event.target.closest('form[data-action]');
    if (!formEl) return;
    event.preventDefault();
    captureDrafts();
    const kind = formEl.dataset.action;
    if (kind === 'save') {
      const d = currentDoc();
      const errors = {};
      const t = validTitle(draft.title, true);
      if (t) errors.title = t;
      if (d.type === 'ARTICLE' && !draft.body.trim()) errors.body = 'Write the text of the article.';
      draft.errors = errors;
      if (Object.keys(errors).length) { render(); focusId(errors.title ? 'e-title' : 'e-body'); return; }
      const changed = draft.title.trim() !== d.title || (d.type === 'ARTICLE' && draft.body.trim() !== d.body);
      editing = false;
      if (changed) {
        d.title = draft.title.trim();
        if (d.type === 'ARTICLE') d.body = draft.body.trim();
        d.updated = 'Just now';
      }
      startDraft(d);
      render();
      if (changed) { runIndexing(d); toast('Saved. Indexing the new version.'); } else toast('Nothing changed');
      focusId(LAYOUT === 'editor' ? 'e-title' : 'doc-title');
      return;
    }
    const errors = {};
    if (kind === 'create-article') {
      const t = validTitle(form.title, true);
      if (t) errors.title = t;
      if (!form.body.trim()) errors.body = 'Write the text of the article.';
    } else {
      if (!form.file) errors.file = (form.errors && form.errors.file) || 'Choose a PDF file.';
      const t = validTitle(form.title, false);
      if (t) errors.title = t;
    }
    if (Object.keys(errors).length) { form.errors = errors; render(); focusId('error-summary'); return; }
    const list = docsOf(state.org);
    const id = Math.max(0, ...list.map((x) => x.id)) + 1;
    const base = { id, visibility: form.visibility, publication: 'DRAFT', indexing: 'PENDING', author: ME, created: 'Today', updated: 'Just now', indexedAt: null, error: null };
    const doc = kind === 'create-article'
      ? Object.assign(base, { type: 'ARTICLE', title: form.title.trim(), body: form.body.trim() })
      : Object.assign(base, { type: 'PDF', title: form.title.trim() || form.file.name.replace(/\.pdf$/i, '').trim(), file: form.file });
    list.unshift(doc);
    state.filter = 'all';
    resetForm();
    openDoc(id);
    runIndexing(doc);
    toast(`${doc.type === 'PDF' ? 'PDF uploaded' : 'Draft created'}. Publish it when it is ready.`);
  });

  document.addEventListener('keydown', (event) => {
    if (event.target.id === 'ai-q' && window.AI.keydown(event, aiContext())) return;
    if (window.AI.keys(event, aiContext())) return;
    if ((event.target.id === 'e-body' || event.target.id === 'e-title') && event.key === 's' && (event.ctrlKey || event.metaKey)) {
      event.preventDefault();
      event.target.form.requestSubmit();
      return;
    }
    const typing = /^(INPUT|TEXTAREA|SELECT)$/.test(event.target.tagName);
    if (event.key === 'Escape') {
      if (document.querySelector('.menu.is-open')) return closeMenus();
      if (root.classList.contains('nav-open')) return setNav(false);
      if (confirmDelete) { captureAndRender(() => { confirmDelete = false; }); return; }
      if (state.ai) { state.ai = false; render(); document.querySelector('.top [data-action="assistant"]')?.focus(); return; }
      if (LAYOUT === 'shelves' && state.panel) return closePanel();
    }
    if (typing || event.metaKey || event.ctrlKey || event.altKey) return;
    if (event.key === '[' && !mobile.matches) { state.collapsed = !state.collapsed; render(); }
    if (event.key === 'j' || event.key === 'J') { state.ai = !state.ai; render(); if (state.ai) focusId('ai-q'); }
    if (event.key === '/') { event.preventDefault(); focusId('q'); }
  });

  function selectFirst() {
    const first = visibleDocs(permsOf(currentOrg()))[0];
    if (first) { state.panel = 'doc'; state.docId = first.id; startDraft(first); }
  }

  // Prototype switcher (not part of the product): the two directions, a sample message and what the next answer does.
  document.body.insertAdjacentHTML('beforeend', `<nav class="proto" aria-label="Prototype directions"><span class="proto-title">History</span>
      ${DIRECTIONS.map(([id, name, file]) => `<a href="${file}" ${id === window.AI.VARIANT ? 'aria-current="page"' : ''}>${name}</a>`).join('')}
      <span class="proto-sep" aria-hidden="true"></span><button class="proto-state" type="button" data-action="ai-script">Sample</button>
      <span class="proto-states"><span class="proto-sep" aria-hidden="true"></span><span class="proto-title">Answer</span>
      ${[['normal', 'Normal'], ['none', 'None'], ['full', 'Full'], ['unavailable', 'Down']].map(([v, l]) => `<button class="proto-state proto-ai" type="button" data-action="ai-sim" data-value="${v}" aria-pressed="${v === 'normal'}">${l}</button>`).join('')}
      <span class="proto-sep" aria-hidden="true"></span><span class="proto-title">Saved</span>
      ${[['normal', 'Some'], ['empty', 'None'], ['error', 'Error']].map(([v, l]) => `<button class="proto-state proto-hist" type="button" data-action="hi-sim" data-value="${v}" aria-pressed="${v === 'normal'}">${l}</button>`).join('')}</span>
      <button type="button" data-action="dismiss-proto" aria-label="Hide prototype switcher">${icon('x', 14)}</button></nav>`);

  // Screenshot helpers: ?org=lumen&id=101&theme=dark&collapsed=1&proto=0&ai=0&aisim=none&ask=0,1&wait=1 (ask: sample message numbers, answered at once)
  const params = new URLSearchParams(location.search);
  if (params.has('org')) state.org = params.get('org');
  if (params.has('theme')) state.theme = params.get('theme');
  if (params.has('collapsed')) state.collapsed = params.get('collapsed') === '1';
  if (params.has('sim')) state.sim = params.get('sim');
  if (params.has('filter')) state.filter = params.get('filter');
  if (LAYOUT === 'editor' && !narrow.matches) selectFirst();
  if (params.has('id')) { state.panel = 'doc'; state.docId = Number(params.get('id')); startDraft(currentDoc()); }
  if (params.has('new')) state.panel = `new-${params.get('new')}`;
  if (params.get('edit') === '1') editing = true;
  if (params.get('del') === '1') confirmDelete = true;
  if (params.get('proto') === '0') document.querySelector('.proto').hidden = true;
  if (params.get('ai') === '0') state.ai = false;
  if (params.has('aisim')) window.AI.setSim(params.get('aisim'));
  render();
  if (params.has('ask')) {
    const questions = window.AI.script(aiContext());
    aiInstant = params.get('wait') !== '1';
    params.get('ask').split(',').forEach((i) => window.AI.ask(/^\d+$/.test(i) ? questions[Number(i)] : decodeURIComponent(i), aiContext()));
    setTimeout(() => { aiInstant = false; }, 0);
  }
  if (['view', 'menu', 'sheet', 'open', 'hsim', 'confirm', 'q'].some((k) => params.has(k))) window.AI.boot(params, aiContext());
  if (params.get('submit') === '1') document.querySelector('form[data-action^="create"]')?.requestSubmit();
  requestAnimationFrame(() => root.classList.add('is-ready'));
})();
