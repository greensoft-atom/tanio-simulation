// Guilds of lobby-service (administration.md §4.5): search, one guild, rename, a new leader, disband.

import * as api from '../api.js';
import {REST, actionForm, card, details, el, errorBox, go, link, showAgain, table} from '../ui.js';

export async function list(main, args, query) {
  main.append(el('h1', {text: 'Guilds'}));
  const text = el('input', {name: 'query', value: query.query || '', placeholder: 'id, the beginning of the name or the tag'});
  const form = el('form', {class: 'row'}, el('label', null, 'search', text), el('button', {type: 'submit', text: 'Search'}));
  form.addEventListener('submit', event => {
    event.preventDefault();
    go('#/guilds?' + new URLSearchParams({query: text.value.trim()}).toString());
  });
  const box = card('Guilds');
  main.append(card(null, form), box);
  try {
    box.append(table(await api.get('/admin/lobby/guilds', {query: query.query}), [
      {key: 'guildId', cell: row => link(String(row.guildId), '#/guild/' + row.guildId)}, REST]));
  } catch (e) {
    box.append(errorBox(e));
  }
}

export async function one(main, [id]) {
  const path = '/admin/lobby/guilds/' + id;
  main.append(el('h1', {text: 'Guild ' + id}));
  const box = card('Guild');
  main.append(box);
  try {
    box.append(details(await api.get(path)));
  } catch (e) {
    box.append(errorBox(e));
    return;
  }
  const again = showAgain;
  main.append(card('Actions',
    actionForm({title: 'Rename (a bad name or tag)', button: 'Rename', fields: [{name: 'name'}, {name: 'tag'}],
      send: values => api.change('POST', path + '/rename', values), done: again}),
    actionForm({title: 'A new leader (a member)', button: 'Change the leader',
      fields: [{name: 'accountId', type: 'number', required: true}],
      send: values => api.change('POST', path + '/leader', values), done: again}),
    actionForm({title: 'Disband', button: 'Disband', danger: true, confirm: () => 'Disband guild ' + id + '? Every member leaves it.',
      send: values => api.change('POST', path + '/disband', values), done: again})));
}
