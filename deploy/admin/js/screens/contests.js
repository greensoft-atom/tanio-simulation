// Guild contests of lobby-service (administration.md §4.5, guild-battles.md §5, D184 to D186): the list, a new points event or
// tournament (a draft), one contest with its standings (a tournament: its entries and bracket, and while it runs the decide and
// the replay of a slot), a change until its close (a draft: everything), the publish and the cancel. The lobby makes the season
// contest itself while contest.enabled is 1.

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

/** A tournament to start from: tomorrow, registration from the next hour until an hour before the start. */
function newTournament() {
  const opens = Math.ceil(Date.now() / HOUR) * HOUR;
  const start = opens + 24 * HOUR;
  return {type: 'TOURNAMENT', name: {en: 'Guild cup', ko: '길드 컵'}, rules: {playersPerSide: 5, ruleSet: 'KILLS', statPolicy: 'EQUAL'},
    maxGuilds: 16, minGuildLevel: 1, registrationOpensAt: new Date(opens).toISOString(),
    registrationClosesAt: new Date(start - HOUR).toISOString(), startsAt: new Date(start).toISOString()};
}

function guildCell(guild) {
  return guild ? link((guild.tag ? '[' + guild.tag + '] ' : '') + guild.name + ' (' + guild.guildId + ')', '#/guild/' + guild.guildId)
    : '';
}

export async function list(main) {
  main.append(el('h1', {text: 'Contests'}), el('p', {class: 'muted', text: 'The season contest is made by the lobby while the switch'
      + ' contest.enabled is 1 (Switches); running contests go on to their end either way. A points event is a draft until it is'
      + ' published (that needs the switch on), a tournament too: its publish opens the registration.'}));
  main.append(card('New points event (a draft; leave out prizes for the default ones)', jsonForm({title: 'Make the draft',
    button: 'Make', value: newPointsEvent(), send: body => api.change('POST', '/admin/lobby/contests', body),
    done: answer => go('#/contest/' + answer.contestId)})));
  main.append(card('New tournament (a draft; its end follows from the start and maxGuilds 8, 16 or 32)', jsonForm({
    title: 'Make the draft', button: 'Make', value: newTournament(), send: body => api.change('POST', '/admin/lobby/contests', body),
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
  if (info.type === 'TOURNAMENT') {
    await tournament(main, path, info);
    if (info.status === 'CLOSING' || info.status === 'FINISHED') {
      await standings(main, path, info); // the places and prizes from the close
    }
  } else {
    await standings(main, path, info);
  }
  if (!CHANGEABLE.includes(info.status)) {
    return;
  }
  const draft = info.status === 'DRAFT';
  const tournamentDraft = {name: info.name, rules: info.rules, prizes: info.prizes, minGuildLevel: info.minGuildLevel,
    maxGuilds: info.maxGuilds, registrationOpensAt: info.registrationOpensAt, registrationClosesAt: info.registrationClosesAt,
    startsAt: info.startsAt};
  const pointsDraft = {name: info.name, rules: info.rules, prizes: info.prizes, minGuildLevel: info.minGuildLevel,
    startsAt: info.startsAt, endsAt: info.endsAt};
  const actions = card('Actions', draft
    ? jsonForm({title: 'Change the draft (leave out what stays)', button: 'Save',
      value: info.type === 'TOURNAMENT' ? tournamentDraft : pointsDraft, send: body => api.change('PUT', path, body), done: showAgain})
    : jsonForm({title: 'Change the name or the prizes (leave out what stays)', button: 'Save', value: {name: info.name,
      prizes: info.prizes}, send: body => api.change('PUT', path, body), done: showAgain}));
  if (draft) {
    actions.append(actionForm({title: info.type === 'TOURNAMENT'
      ? 'Publish (players see it and get a news post; guilds register until registrationClosesAt)'
      : 'Publish (players see it and get a news post; it counts inside its window)', button: 'Publish',
    confirm: () => 'Publish contest ' + id + '? Its rules, level and times can\u2019t change after this.',
    send: values => api.change('POST', path + '/publish', values), done: showAgain}));
  }
  main.append(actions);
  actions.append(
    actionForm({title: 'Cancel (no places, no prizes; players get a news post unless it is a draft)', button: 'Cancel the contest',
      danger: true, confirm: () => 'Cancel contest ' + id + '? Nobody gets its prizes.' + (info.type === 'SEASON'
        ? ' The season\u2019s contest is not made again.' : ''),
      send: values => api.change('POST', path + '/cancel', values), done: showAgain}));
}

async function standings(main, path, info) {
  const box = card(info.status === 'RUNNING' ? 'Standings now (the first 100, with the prize each place would get)'
    : 'Places (the first 100, with the prize and when it was paid)');
  main.append(box);
  try {
    box.append(table(await api.get(path + '/standings'), [{key: 'place'}, {key: 'guild', cell: row => guildCell(row.guild)}, REST]));
  } catch (e) {
    box.append(errorBox(e));
  }
}

/**
 * A tournament: its entries in the order of registration (beyond maxGuilds they wait) and, from the seating on, its bracket; while it
 * runs, an admin decides a slot or plays it again.
 */
async function tournament(main, path, info) {
  const entries = card('Entries (in the order of registration; 5 min before the start the checked-in ones take the places)');
  main.append(entries);
  try {
    entries.append(table(await api.get(path + '/entries'), [{key: 'position'}, {key: 'guild', cell: row => guildCell(row.guild)},
      {key: 'status'}, {key: 'waiting', cell: row => row.waiting ? 'waiting' : ''}, {key: 'seed'}, {key: 'registeredAt'},
      {key: 'roster', cell: row => (row.roster || []).join(', ')}]));
  } catch (e) {
    entries.append(errorBox(e));
  }
  const bracket = card('Bracket (round by round; slot 0 first)');
  main.append(bracket);
  try {
    bracket.append(table(await api.get(path + '/bracket'), [{key: 'round'}, {key: 'slot'},
      {key: 'guildA', cell: row => guildCell(row.guildA)}, {key: 'guildB', cell: row => guildCell(row.guildB)}, {key: 'winsA'},
      {key: 'winsB'}, {key: 'winnerGuildId'}, {key: 'startsAt'}, {key: 'status'}, {key: 'decidedAt'}]));
  } catch (e) {
    bracket.append(errorBox(e));
  }
  if (info.status !== 'RUNNING') {
    return;
  }
  const slotFields = [{name: 'round', type: 'number', required: true}, {name: 'slot', type: 'number', required: true}];
  const slotPath = values => path + '/bracket/' + values.round + '/' + values.slot;
  bracket.append(
    actionForm({title: 'Decide a slot that isn\u2019t decided: this guild goes on (the final too); its open game is VOID',
      button: 'Decide', fields: [...slotFields, {name: 'winnerGuildId', type: 'number', required: true}],
      confirm: values => 'Guild ' + values.winnerGuildId + ' wins round ' + values.round + ' slot ' + values.slot + '?',
      send: values => api.change('POST', slotPath(values) + '/decide', {winnerGuildId: values.winnerGuildId,
        reason: values.reason}), done: showAgain}),
    actionForm({title: 'Play a slot again from its first game, due in 3 min (only while the slot after it waits)', button: 'Replay',
      fields: slotFields, confirm: values => 'Play round ' + values.round + ' slot ' + values.slot + ' again? Its open game is VOID.',
      send: values => api.change('POST', slotPath(values) + '/replay', {reason: values.reason}), done: showAgain}));
}
