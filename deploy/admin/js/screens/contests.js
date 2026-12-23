// Guild contests of lobby-service (administration.md §4.5, guild-battles.md §5, D184, D185): the list, a new points event (a draft),
// one contest with its standings, a change until its close (a draft: everything), the publish and the cancel. The lobby makes the
// season contest itself while contest.enabled is 1.

import * as api from '../api.js';
import {REST, actionForm, card, details, el, errorBox, go, jsonForm, link, pagedTable, showAgain, table} from '../ui.js';

/** These statuses can still change: name, prizes, cancel. */
const CHANGEABLE = ['DRAFT', 'REGISTRATION', 'RUNNING'];
const HOUR = 3600 * 1000;

/** A points event to start from: tomorrow, for two days; without prizes it gets the default ones. */
function newPointsEvent() {
  const start = Math.ceil(Date.now() / HOUR) * HOUR + 24 * HOUR;
  return {type: 'POINTS', name: {en: 'Domination weekend', ko: '점령전 주말'},
    rules: {modes: ['DOMINATION'], perKill: 10, perWin: 50, perThousandScore: 0, topMembers: 10}, minGuildLevel: 1,
    startsAt: new Date(start).toISOString(), endsAt: new Date(start + 48 * HOUR).toISOString()};
}

export async function list(main) {
  main.append(el('h1', {text: 'Contests'}), el('p', {class: 'muted', text: 'The season contest is made by the lobby while the switch'
      + ' contest.enabled is 1 (Switches); running contests go on to their end either way. A points event is a draft until it is'
      + ' published (that needs the switch on). Tournaments come later.'}));
  main.append(card('New points event (a draft; leave out prizes for the default ones)', jsonForm({title: 'Make the draft',
    button: 'Make', value: newPointsEvent(), send: body => api.change('POST', '/admin/lobby/contests', body),
    done: answer => go('#/contest/' + answer.contestId)})));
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
  const draft = info.status === 'DRAFT';
  const actions = card('Actions', draft
    ? jsonForm({title: 'Change the draft (leave out what stays)', button: 'Save', value: {name: info.name, rules: info.rules,
      prizes: info.prizes, minGuildLevel: info.minGuildLevel, startsAt: info.startsAt, endsAt: info.endsAt},
    send: body => api.change('PUT', path, body), done: showAgain})
    : jsonForm({title: 'Change the name or the prizes (leave out what stays)', button: 'Save', value: {name: info.name,
      prizes: info.prizes}, send: body => api.change('PUT', path, body), done: showAgain}));
  if (draft) {
    actions.append(actionForm({title: 'Publish (players see it and get a news post; it counts inside its window)', button: 'Publish',
      confirm: () => 'Publish contest ' + id + '? Its rules, level and window can\u2019t change after this.',
      send: values => api.change('POST', path + '/publish', values), done: showAgain}));
  }
  main.append(actions);
  actions.append(
    actionForm({title: 'Cancel (no places, no prizes; players get a news post unless it is a draft)', button: 'Cancel the contest',
      danger: true, confirm: () => 'Cancel contest ' + id + '? Nobody gets its prizes.' + (info.type === 'SEASON'
        ? ' The season\u2019s contest is not made again.' : ''),
      send: values => api.change('POST', path + '/cancel', values), done: showAgain}));
}
