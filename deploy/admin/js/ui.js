// Building blocks of the screens (D161). Every text goes in with textContent, never as HTML, so a player's name can't run code here.

import * as api from './api.js';

/** The properties that el() sets; anything else is refused, so no property can take HTML or code. */
const PROPERTIES = ['type', 'value', 'name', 'placeholder', 'hidden', 'disabled', 'required', 'checked', 'selected', 'title',
  'autocomplete'];

/**
 * A new element. props: class, text, href (only #/… links of this page), the PROPERTIES, and a function under on… as an event
 * listener. Children: elements or strings (as text).
 */
export function el(tag, props, ...children) {
  const node = document.createElement(tag);
  for (const [name, value] of Object.entries(props || {})) {
    if (value === undefined || value === null) {
      continue;
    }
    if (name === 'class') {
      node.className = value;
    } else if (name === 'text') {
      node.textContent = String(value);
    } else if (name.startsWith('on') && typeof value === 'function') {
      node.addEventListener(name.substring(2), value);
    } else if (name === 'href') {
      node.href = safeHref(value);
    } else if (PROPERTIES.includes(name)) {
      node[name] = value;
    } else {
      throw new Error('el: the property ' + name + ' is not allowed');
    }
  }
  for (const child of children.flat()) {
    if (child === null || child === undefined || child === false) {
      continue;
    }
    node.append(child instanceof Node ? child : document.createTextNode(String(child)));
  }
  return node;
}

/** Only links inside this page. */
function safeHref(value) {
  const text = String(value);
  if (!text.startsWith('#/')) {
    throw new Error('el: a link must begin with #/');
  }
  return text;
}

export function link(text, hash) {
  return el('a', {href: hash, text});
}

/** Opens a screen of this page; the same one again is drawn again with fresh data (a search with the same words). */
export function go(hash) {
  if (location.hash === safeHref(hash)) {
    showAgain();
  } else {
    location.hash = hash;
  }
}

export function clear(node) {
  while (node.firstChild) {
    node.removeChild(node.firstChild);
  }
  return node;
}

let showAgainHandler = () => {};

/** main.js: how to draw the current screen again. */
export function onShowAgain(handler) {
  showAgainHandler = handler;
}

/** Draws the current screen again with fresh data, after a change. A reload of the page would lose the login. */
export function showAgain() {
  showAgainHandler();
}

export function card(title, ...children) {
  return el('section', {class: 'card'}, title ? el('h2', {text: title}) : null, ...children);
}

/** A value as short text: objects and lists as compact JSON. */
export function format(value) {
  if (value === null || value === undefined) {
    return '';
  }
  if (typeof value === 'object') {
    return JSON.stringify(value);
  }
  return String(value);
}

/** In the columns of a table: every field of the rows that has no column of its own. */
export const REST = {rest: true};

/**
 * A table of rows. columns: [{key, label?, cell?(row) → Node|string}] and REST, or empty for every field of the rows.
 */
export function table(rows, columns) {
  if (!rows || rows.length === 0) {
    return el('p', {class: 'muted', text: 'Nothing.'});
  }
  const named = (columns || []).filter(col => !col.rest).map(col => col.key);
  const cols = (columns && columns.length ? columns : [REST]).flatMap(col => col.rest
    ? keysOf(rows).filter(key => !named.includes(key)).map(key => ({key})) : [col]);
  const head = el('tr', null, cols.map(col => el('th', {text: col.label !== undefined ? col.label : col.key})));
  const body = rows.map(row => el('tr', null, cols.map(col => cell(row, col))));
  return el('div', {class: 'scroll'}, el('table', null, el('thead', null, head), el('tbody', null, body)));
}

function cell(row, col) {
  if (col.cell) {
    const content = col.cell(row);
    return el('td', null, content instanceof Node ? content : format(content));
  }
  const value = row[col.key];
  return el('td', {class: value !== null && typeof value === 'object' ? 'json' : null, text: format(value)});
}

function keysOf(rows) {
  const keys = [];
  for (const row of rows) {
    for (const key of Object.keys(row || {})) {
      if (!keys.includes(key)) {
        keys.push(key);
      }
    }
  }
  return keys;
}

/** One object as a table of name and value. */
export function details(object) {
  if (!object) {
    return el('p', {class: 'muted', text: 'Nothing.'});
  }
  const rows = Object.entries(object).map(([name, value]) => el('tr', null, el('th', {text: name}),
    el('td', {class: value !== null && typeof value === 'object' ? 'json' : null, text: format(value)})));
  return el('table', {class: 'kv'}, el('tbody', null, rows));
}

/**
 * A list of the API, page by page: {items, nextCursor} or a plain list. "More" reads the next page with cursor.
 * @param read (cursor) → promise of the answer
 */
export function pagedTable(read, columns) {
  const box = el('div');
  const rows = [];
  const more = el('button', {type: 'button', class: 'plain', text: 'More', hidden: true});
  let cursor = null;
  const load = async () => {
    more.disabled = true;
    try {
      const answer = await read(cursor);
      const items = Array.isArray(answer) ? answer : (answer && answer.items) || [];
      rows.push(...items);
      cursor = Array.isArray(answer) ? null : answer && answer.nextCursor;
      clear(box).append(table(rows, columns));
      more.hidden = cursor === null || cursor === undefined;
    } catch (e) {
      clear(box).append(errorBox(e));
    } finally {
      more.disabled = false;
    }
  };
  more.addEventListener('click', load);
  load();
  return el('div', null, box, more);
}

export function errorText(e) {
  if (e instanceof api.ApiError) {
    return e.code + ' (' + e.status + '): ' + e.message;
  }
  return String(e && e.message ? e.message : e);
}

export function errorBox(e) {
  return el('p', {class: 'error', text: errorText(e)});
}

let toastTimer = null;

export function toast(text, isError) {
  const node = document.getElementById('toast');
  node.textContent = text;
  node.className = isError ? 'error' : '';
  node.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    node.hidden = true;
  }, isError ? 8000 : 3000);
}

/** A field of a form. type: text, number, select, textarea, checkbox, datetime (ISO time, empty = none), json */
function input(field) {
  const props = {name: field.name, required: !!field.required, placeholder: field.placeholder || ''};
  if (field.type === 'select') {
    return el('select', props, (field.options || []).map(option => el('option', {value: option, text: option,
      selected: option === field.value})));
  }
  if (field.type === 'textarea' || field.type === 'json') {
    return el('textarea', {...props, value: field.value === undefined ? '' : field.type === 'json' && typeof field.value !== 'string'
      ? JSON.stringify(field.value, null, 2) : field.value});
  }
  if (field.type === 'checkbox') {
    return el('input', {type: 'checkbox', name: field.name, checked: !!field.value});
  }
  return el('input', {...props, type: field.type === 'number' ? 'number' : 'text',
    value: field.value === undefined || field.value === null ? '' : String(field.value)});
}

function valueOf(field, node) {
  if (field.type === 'checkbox') {
    return node.checked;
  }
  const text = node.value.trim();
  if (field.type === 'number') {
    return text === '' ? null : Number(text);
  }
  if (field.type === 'json') {
    if (text === '') {
      return null;
    }
    try {
      return JSON.parse(text);
    } catch (e) {
      throw new Error((field.label || field.name) + ': not valid JSON (' + e.message + ')');
    }
  }
  if (field.type === 'datetime') {
    if (text === '') {
      return null;
    }
    // A time without a zone is UTC, as everywhere on the server; the browser would read it as its own time (D190). A space
    // between the day and the time, as people type it, counts as the T. A day alone is UTC already.
    const typed = text.trim().replace(/^(\d{4}-\d\d-\d\d)[ T](\d\d:\d\d)/, '$1T$2');
    const utc = typed.includes('T') && !/(Z|[+-]\d\d:?\d\d)$/i.test(typed) ? typed + 'Z' : typed;
    if (Number.isNaN(Date.parse(utc))) {
      throw new Error((field.label || field.name) + ': a time like 2027-01-04T10:00:00Z (UTC)');
    }
    return new Date(utc).toISOString();
  }
  return text === '' ? null : text;
}

/**
 * A form for one action. It always asks for the reason (the admin history keeps it). With needsKey the Idempotency-Key is made
 * when the form opens and sent again on every retry, so a lost answer never gives twice; after a success the form gets a new one.
 *
 * @param spec {title, fields, button, danger, needsKey, confirm, send(values, key) → promise, done(answer)}
 */
export function actionForm(spec) {
  const nodes = new Map();
  let key = spec.needsKey ? api.newKey() : null;
  const reason = el('input', {name: 'reason', class: 'reason', required: true, placeholder: 'why (kept in the admin history)'});
  const status = el('span', {class: 'muted'});
  const button = el('button', {type: 'submit', class: spec.danger ? 'danger' : null, text: spec.button || 'Send'});
  // After IDEMPOTENCY_KEY_REUSED: the first request with this key was done; only the admin decides to make another one.
  const newRequest = el('button', {type: 'button', class: 'plain', hidden: true, text: 'A new request', onclick: () => {
    key = api.newKey();
    newRequest.hidden = true;
    status.className = 'muted';
    status.textContent = 'A new request: sending it gives again.';
  }});
  const labels = (spec.fields || []).map(field => {
    const node = input(field);
    nodes.set(field.name, node);
    return el('label', {class: field.type === 'json' || field.type === 'textarea' ? 'wide' : null}, field.label || field.name, node);
  });
  const form = el('form', {class: 'action'}, el('div', {class: 'title', text: spec.title}),
    el('div', {class: 'row'}, labels, el('label', null, 'reason', reason), button), status, newRequest);
  form.addEventListener('submit', async event => {
    event.preventDefault();
    let values;
    try {
      values = {};
      for (const field of spec.fields || []) {
        values[field.name] = valueOf(field, nodes.get(field.name));
      }
      if (reason.value.trim().length < 3) {
        throw new Error('Write the reason, at least 3 characters');
      }
      values.reason = reason.value.trim();
    } catch (e) {
      status.className = 'error';
      status.textContent = errorText(e);
      return;
    }
    if (spec.confirm && !window.confirm(spec.confirm(values))) {
      return;
    }
    button.disabled = true;
    status.className = 'muted';
    status.textContent = 'Sending…';
    try {
      const answer = await spec.send(values, key);
      status.className = 'okay';
      status.textContent = 'Done.';
      toast(spec.title + ': done');
      key = spec.needsKey ? api.newKey() : null;
      if (spec.done) {
        spec.done(answer);
      }
    } catch (e) {
      // the same key stays: sending again can't give twice
      status.className = 'error';
      status.textContent = errorText(e);
      if (e instanceof api.ApiError && e.code === 'IDEMPOTENCY_KEY_REUSED') {
        status.textContent = 'This form was sent before with other values, and that request was done (its answer was lost).'
          + ' Look at the result first, for example the wallet history, before you make a new request.';
        newRequest.hidden = false;
      }
    } finally {
      button.disabled = false;
    }
  });
  return form;
}

/**
 * The JSON of one thing of the content (an offer, a quest, a campaign, a news item) to change and send back complete, as the API
 * wants it (administration.md §4.3).
 */
export function jsonForm(spec) {
  return actionForm({
    title: spec.title,
    fields: [{name: 'json', label: 'JSON', type: 'json', value: spec.value}],
    button: spec.button,
    needsKey: spec.needsKey,
    confirm: spec.confirm,
    send: (values, key) => {
      if (!values.json || typeof values.json !== 'object' || Array.isArray(values.json)) {
        throw new Error('JSON: an object {…}');
      }
      const body = {...values.json, reason: values.reason};
      delete body.id;
      return spec.send(body, key);
    },
    done: spec.done,
  });
}
