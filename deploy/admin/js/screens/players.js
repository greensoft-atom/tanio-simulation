// A player of player-service, with what lobby and ranking know of it (administration.md §4.3, §4.4, §4.5).

import * as api from '../api.js';
import {REST, actionForm, card, details, el, errorBox, go, link, pagedTable, showAgain, table} from '../ui.js';

export async function list(main, args, query) {
  main.append(el('h1', {text: 'Players'}));
  const nickname = el('input', {name: 'nickname', value: query.nickname || '', placeholder: 'Name or Name#0042'});
  const form = el('form', {class: 'row'}, el('label', null, 'nickname', nickname), el('button', {type: 'submit', text: 'Search'}));
  form.addEventListener('submit', event => {
    event.preventDefault();
    go('#/players?' + new URLSearchParams({nickname: nickname.value.trim()}).toString());
  });
  main.append(card(null, form));
  if (query.nickname) {
    main.append(card('Players', pagedTable(cursor => api.get('/admin/player/players', {nickname: query.nickname, cursor}), [
      {key: 'accountId', cell: row => link(String(row.accountId), '#/player/' + row.accountId)}, REST,
    ])));
  }
}

export async function one(main, [id]) {
  const player = '/admin/player/players/' + id;
  main.append(el('h1', {text: 'Player ' + id}), el('p', null, link('the account', '#/account/' + id)));
  const top = card('Player');
  const place = card('Where it plays now');
  main.append(top, place);
  try {
    top.append(details(await api.get(player)));
  } catch (e) {
    top.append(errorBox(e));
    return;
  }
  api.get('/admin/lobby/players/' + id).then(answer => place.append(details(answer)), e => place.append(errorBox(e)));
  const again = showAgain;
  main.append(card('Actions',
    actionForm({title: 'Gems (+ or −)', button: 'Change gems', needsKey: true, fields: [
      {name: 'currency', type: 'select', options: ['BLUE', 'RED']}, {name: 'amount', type: 'number', required: true}],
      confirm: values => values.amount + ' ' + values.currency + ' for player ' + id + '?',
      send: (values, key) => api.change('POST', player + '/gems', values, key), done: again}),
    actionForm({title: 'Items (+ or −); itemId from Offers', button: 'Change items', needsKey: true, fields: [
      {name: 'itemId', type: 'number', required: true}, {name: 'quantity', type: 'number', required: true}],
      confirm: values => values.quantity + ' of item ' + values.itemId + ' for player ' + id + '?',
      send: (values, key) => api.change('POST', player + '/items', values, key), done: again}),
    actionForm({title: 'A gift box (the normal way to say sorry)', button: 'Give the box', needsKey: true, fields: [
      {name: 'reward', type: 'json', value: {blue: 100}}, {name: 'expiresAt', label: 'expiresAt, UTC (empty = never)', type: 'datetime'}],
      confirm: values => 'A box with ' + JSON.stringify(values.reward) + ' for player ' + id + '?',
      send: (values, key) => api.change('POST', player + '/boxes', values, key), done: again}),
    actionForm({title: 'Reset the nickname', button: 'Reset', danger: true, confirm: () => 'Give player ' + id + ' a name like Tank12345?',
      send: values => api.change('POST', player + '/nickname-reset', values), done: again}),
    actionForm({title: 'Kick from the game', button: 'Kick', danger: true,
      confirm: () => 'Take player ' + id + ' out of the game? The app connects again.',
      send: values => api.change('POST', '/admin/lobby/players/' + id + '/kick', values)}),
    actionForm({title: 'Clear from the leaderboards', button: 'Clear', danger: true,
      confirm: () => 'Take player ' + id + ' off every leaderboard? It can\u2019t be undone.',
      send: values => api.change('POST', '/admin/ranking/players/' + id + '/clear-boards', values)})));
  main.append(
    card('Wallet history', pagedTable(cursor => api.get(player + '/wallet-history', {cursor}))),
    card('Purchases', pagedTable(cursor => api.get(player + '/purchases', {cursor}))),
    card('Reward boxes', pagedTable(cursor => api.get(player + '/boxes', {cursor}))),
    questsCard(player),
    card('Battle uses of equipment', pagedTable(cursor => api.get(player + '/battle-uses', {cursor}))),
    card('Matches (ranking)', pagedTable(cursor => api.get('/admin/ranking/players/' + id + '/match-results', {cursor}), [
      {key: 'matchId', cell: row => link(row.matchId, '#/match/' + row.matchId)}, REST])),
    card('Lives (ranking)', pagedTable(cursor => api.get('/admin/ranking/players/' + id + '/results', {cursor}), [
      REST, {key: 'matchId', cell: row => row.matchId ? link(row.matchId, '#/match/' + row.matchId) : ''}])),
    friendsCard(id));
}

function questsCard(player) {
  const day = el('input', {name: 'day', placeholder: 'empty = today, or 2027-01-04'});
  const box = el('div');
  const show = async () => {
    try {
      const answer = await api.get(player + '/quests', {day: day.value.trim()});
      box.replaceChildren(el('p', {class: 'muted', text: 'Game day ' + answer.day}), el('h2', {text: 'Daily'}), table(answer.daily),
        el('h2', {text: 'Overall'}), table(answer.overall));
    } catch (e) {
      box.replaceChildren(errorBox(e));
    }
  };
  const form = el('form', {class: 'row'}, el('label', null, 'game day', day), el('button', {type: 'submit', class: 'plain', text: 'Show'}));
  form.addEventListener('submit', event => {
    event.preventDefault();
    show();
  });
  show();
  return card('Quests', form, box);
}

function friendsCard(id) {
  const box = card('Friends (lobby)');
  api.get('/admin/lobby/players/' + id + '/friends').then(answer => box.append(details(answer)), e => box.append(errorBox(e)));
  return box;
}
