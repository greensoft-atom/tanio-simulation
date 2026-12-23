// Guild contests of lobby-service (administration.md §4.5, guild-battles.md §5, D184): the list, one contest with its standings,
// a new name or new prizes until its close, and the cancel. The lobby makes the season contest itself while contest.enabled is 1.

import * as api from '../api.js';
import {REST, actionForm, card, details, el, errorBox, jsonForm, link, pagedTable, showAgain, table} from '../ui.js';

/** These statuses can still change: name, prizes, cancel. */
const CHANGEABLE = ['DRAFT', 'REGISTRATION', 'RUNNING'];

export async function list(main) {
  main.append(el('h1', {text: 'Contests'}), el('p', {class: 'muted', text: 'The season contest is made by the lobby while the switch'
      + ' contest.enabled is 1 (Switches); running contests go on to their end either way. Points events and tournaments come later.'}));
  main.append(card('Contests (the newest first)', pagedTable(cursor => api.get('/admin/lobby/contests', {cursor}), [
    {key: 'contestId', cell: row => link(String(row.contestId), '#/contest/' + row.contestId)}, {key: 'type'}, {key: 'seasonKey'},
    {key: 'name', cell: row => (row.name && row.name.en) || ''}, {key: 'status'}, {key: 'startsAt'}, {key: 'endsAt'}])));
}

export async function one(main, [id]) {
  const path = '/admin/lobby/contests/' + id;
  main.append(el('h1', {text: 'Contest ' + id}));
  const box = card('Contest');
  main.append(box);
  let info;
  try {
    info = await api.get(path);
  } catch (e) {
    box.append(errorBox(e));
    return;
  }
  box.append(details(info));
  const standings = card(info.status === 'RUNNING' ? 'Standings now (the first 100, with the prize each place would get)'
    : 'Places (the first 100, with the prize and when it was paid)');
  main.append(standings);
  try {
    standings.append(table(await api.get(path + '/standings'), [{key: 'place'}, {key: 'guild', cell: row => link(
      (row.guild.tag ? '[' + row.guild.tag + '] ' : '') + row.guild.name + ' (' + row.guild.guildId + ')', '#/guild/' + row.guild.guildId)},
      REST]));
  } catch (e) {
    standings.append(errorBox(e));
  }
  if (!CHANGEABLE.includes(info.status)) {
    return;
  }
  main.append(card('Actions',
    jsonForm({title: 'Change the name or the prizes (leave out what stays)', button: 'Save', value: {name: info.name, prizes: info.prizes},
      send: body => api.change('PUT', path, body), done: showAgain}),
    actionForm({title: 'Cancel (no places, no prizes; players get a news post unless it is a draft)', button: 'Cancel the contest',
      danger: true, confirm: () => 'Cancel contest ' + id + '? Nobody gets its prizes.' + (info.type === 'SEASON'
        ? ' The season\u2019s contest is not made again.' : ''),
      send: values => api.change('POST', path + '/cancel', values), done: showAgain})));
}
