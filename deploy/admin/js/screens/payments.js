// Orders of gem packs (administration.md §4.3): the list, one order with every message of the payment API, accept or refuse.

import * as api from '../api.js';
import {REST, actionForm, card, details, el, errorBox, go, link, pagedTable, showAgain} from '../ui.js';

const STATUSES = ['', 'CREATED', 'PAID', 'FAILED', 'EXPIRED', 'REVIEW', 'REVERSED', 'REFUSED'];

export async function list(main, args, query) {
  main.append(el('h1', {text: 'Payments'}));
  const status = el('select', {name: 'status'}, STATUSES.map(s => el('option', {value: s, text: s || 'any status',
    selected: s === (query.status || '')})));
  const accountId = el('input', {name: 'accountId', value: query.accountId || '', placeholder: 'account id'});
  const form = el('form', {class: 'row'}, el('label', null, 'status', status), el('label', null, 'account', accountId),
    el('button', {type: 'submit', text: 'Show'}));
  form.addEventListener('submit', event => {
    event.preventDefault();
    go('#/payments?' + new URLSearchParams({status: status.value, accountId: accountId.value.trim()}).toString());
  });
  main.append(card(null, form), card('Orders', pagedTable(cursor => api.get('/admin/player/payments/orders',
    {status: query.status, accountId: query.accountId, cursor}), [
    {key: 'id', cell: row => link(String(row.id), '#/payment/' + row.id)},
    {key: 'accountId', cell: row => link(String(row.accountId), '#/player/' + row.accountId)}, REST,
  ])));
}

export async function one(main, [id]) {
  const path = '/admin/player/payments/orders/' + id;
  main.append(el('h1', {text: 'Order ' + id}));
  const box = card('Order');
  main.append(box);
  try {
    box.append(details(await api.get(path)));
  } catch (e) {
    box.append(errorBox(e));
    return;
  }
  const again = showAgain;
  main.append(card('An order in REVIEW',
    actionForm({title: 'Accept: the player gets the gems', button: 'Accept', needsKey: true,
      confirm: () => 'Accept order ' + id + ' and give its gems?',
      send: (values, key) => api.change('POST', path + '/accept', values, key), done: again}),
    actionForm({title: 'Refuse', button: 'Refuse', danger: true, confirm: () => 'Refuse order ' + id + '? The player gets nothing.',
      send: values => api.change('POST', path + '/refuse', values), done: again})));
}
