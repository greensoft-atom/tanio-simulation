// The admin history of each service, and events that a receiver refused (administration.md §4.1).

import * as api from '../api.js';
import {actionForm, card, el, go, pagedTable, showAgain} from '../ui.js';
import {SERVICES} from './status.js';

export async function audit(main, args, query) {
  main.append(el('h1', {text: 'Admin history'}));
  const fields = ['targetType', 'targetId', 'adminId'].map(name => el('input', {name, value: query[name] || '', placeholder: name}));
  const form = el('form', {class: 'row'}, fields.map(field => el('label', null, field.name, field)),
    el('button', {type: 'submit', text: 'Filter'}));
  form.addEventListener('submit', event => {
    event.preventDefault();
    const wanted = {};
    fields.forEach(field => {
      wanted[field.name] = field.value.trim();
    });
    go('#/audit?' + new URLSearchParams(wanted).toString());
  });
  main.append(card(null, form));
  for (const service of SERVICES) {
    main.append(card(service, pagedTable(cursor => api.get('/admin/' + service + '/audit',
      {targetType: query.targetType, targetId: query.targetId, adminId: query.adminId, cursor}))));
  }
}

export async function events(main, args, query) {
  const status = query.status || 'DEAD';
  main.append(el('h1', {text: 'Events: ' + status}), el('p', {class: 'muted', text: 'DEAD: a receiver refused them too often.'
    + ' Fix the cause first, then send one again.'}));
  for (const service of SERVICES) {
    main.append(card(service, pagedTable(cursor => api.get('/admin/' + service + '/events', {status, cursor})),
      actionForm({title: 'Send an event of ' + service + ' again', button: 'Send again', fields: [{name: 'id', type: 'number',
        required: true}], send: values => api.change('POST', '/admin/' + service + '/events/' + values.id + '/retry',
        {reason: values.reason}), done: showAgain})));
  }
}
