// Accounts of identity-service: search, ban, unban, log out everywhere, a new password (administration.md §4.2).

import * as api from '../api.js';
import {REST, actionForm, card, details, el, errorBox, go, link, pagedTable, showAgain} from '../ui.js';

export async function list(main, args, query) {
  main.append(el('h1', {text: 'Accounts'}));
  const username = el('input', {name: 'username', value: query.username || '', placeholder: 'the beginning of the username'});
  const status = el('select', {name: 'status'}, ['', 'ACTIVE', 'BANNED', 'DELETED'].map(s => el('option', {value: s,
    text: s || 'any status', selected: s === (query.status || '')})));
  const form = el('form', {class: 'row'}, el('label', null, 'username', username), el('label', null, 'status', status),
    el('button', {type: 'submit', text: 'Search'}));
  form.addEventListener('submit', event => {
    event.preventDefault();
    go('#/accounts?' + new URLSearchParams({username: username.value.trim(), status: status.value}).toString());
  });
  main.append(card(null, form), card('Accounts', pagedTable(cursor => api.get('/admin/identity/accounts',
    {username: query.username, status: query.status, cursor}), [
    {key: 'id', cell: row => link(String(row.id), '#/account/' + row.id)}, REST,
  ])));
}

export async function one(main, [id]) {
  main.append(el('h1', {text: 'Account ' + id}), el('p', null, link('the player of this account', '#/player/' + id)));
  const box = card('Account');
  main.append(box);
  try {
    box.append(details(await api.get('/admin/identity/accounts/' + id)));
  } catch (e) {
    box.append(errorBox(e));
    return;
  }
  const again = showAgain;
  const path = '/admin/identity/accounts/' + id;
  const answer = card(null);
  answer.hidden = true;
  main.append(card('Actions',
    actionForm({title: 'Ban', button: 'Ban', danger: true,
      fields: [{name: 'until', label: 'until, UTC (empty = for ever)', type: 'datetime'}],
      confirm: () => 'Ban account ' + id + '? The player leaves the game at once.',
      send: values => api.change('POST', path + '/ban', values), done: again}),
    actionForm({title: 'Unban', button: 'Unban', send: values => api.change('POST', path + '/unban', values), done: again}),
    actionForm({title: 'Log out on every device', button: 'Log out', send: values => api.change('POST', path + '/logout', values)}),
    actionForm({title: 'A new password', button: 'Make one', danger: true,
      confirm: () => 'Make a new password for account ' + id + '? The old one stops working.',
      send: values => api.change('POST', path + '/password', values),
      done: result => {
        answer.hidden = false;
        answer.append(el('h2', {text: 'The new password: tell it to the owner only, it is shown once'}), details(result));
      }})), answer);
}
