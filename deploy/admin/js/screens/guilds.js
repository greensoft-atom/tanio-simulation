// Guilds of lobby-service (administration.md §4.5): search, one guild, its treasury, its guild matches and challenges, rename, a new
// leader, a correction of the treasury, disband, sending all guild cards again; one guild match, and voiding it.

import * as api from '../api.js';
import {REST, actionForm, card, details, el, errorBox, go, link, pagedTable, showAgain, table} from '../ui.js';

export async function list(main, args, query) {
  main.append(el('h1', {text: 'Guilds'}));
  const text = el('input', {name: 'query', value: query.query || '', placeholder: 'id, the beginning of the name or the tag'});
  const form = el('form', {class: 'row'}, el('label', null, 'search', text), el('button', {type: 'submit', text: 'Search'}));
  form.addEventListener('submit', event => {
    event.preventDefault();
    go('#/guilds?' + new URLSearchParams({query: text.value.trim()}).toString());
  });
  const box = card('Guilds');
  const sent = el('div');
  main.append(card(null, form), box, card('All guilds',
    actionForm({title: 'Send every guild and the members of the active ones to player-service and ranking again, for the tags on'
        + ' profile cards and boards: once after deploying step 4f, or when tags are wrong. "leavers": also every player who left'
        + ' a guild (many events; after a rollback of the lobby or a restored database). Harmless to repeat', button: 'Send the cards',
      fields: [{name: 'leavers', type: 'checkbox'}],
      confirm: values => 'Send the cards of all guilds again' + (values.leavers ? ', with every player who left a guild?' : '?'),
      send: values => api.change('POST', '/admin/lobby/guilds/send-cards', values),
      done: answer => sent.replaceChildren(details(answer))}), sent));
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
  const treasury = path + '/treasury';
  const balance = el('div');
  main.append(card('Treasury (blue gems; the newest changes first)', balance, pagedTable(async cursor => {
    const info = await api.get(treasury, {cursor});
    if (!cursor) {
      balance.replaceChildren(details({blue: info.blue, todayIncome: info.todayIncome, dailyCap: info.dailyCap}));
    }
    return info.history;
  }, [{key: 'id'}, {key: 'delta'}, {key: 'balanceAfter'}, {key: 'reason'}, {key: 'refId'},
    {key: 'accountId', cell: row => row.accountId ? link(String(row.accountId), '#/player/' + row.accountId) : ''}, REST])));
  const matchLink = row => link(String(row.guildMatchId), '#/guild-match/' + row.guildMatchId);
  main.append(card('Guild matches (Guild War; the newest first)', pagedTable(cursor => api.get(path + '/matches', {cursor}),
    [{key: 'guildMatchId', cell: matchLink}, {key: 'kind'}, {key: 'status'}, {key: 'endReason'}, {key: 'rated'}, {key: 'paid'},
      {key: 'createdAt'}, {key: 'sides'}, REST])));
  const challenges = card('Challenges (the 50 newest, sent or got)');
  main.append(challenges);
  try {
    challenges.append(table(await api.get(path + '/challenges'), [{key: 'challengeId'}, {key: 'status'},
      {key: 'guildMatchId', cell: row => row.guildMatchId ? matchLink(row) : ''}, REST]));
  } catch (e) {
    challenges.append(errorBox(e));
  }
  const again = showAgain;
  main.append(card('Actions',
    actionForm({title: 'Rename (a bad name or tag)', button: 'Rename', fields: [{name: 'name'}, {name: 'tag'}],
      send: values => api.change('POST', path + '/rename', values), done: again}),
    actionForm({title: 'A new leader (a member)', button: 'Change the leader',
      fields: [{name: 'accountId', type: 'number', required: true}],
      send: values => api.change('POST', path + '/leader', values), done: again}),
    actionForm({title: 'Correct the treasury (+ or −; never below 0)', button: 'Correct', needsKey: true,
      fields: [{name: 'amount', type: 'number', required: true}],
      confirm: values => values.amount + ' blue gems for the treasury of guild ' + id + '?',
      send: (values, key) => api.change('POST', treasury, values, key), done: again}),
    actionForm({title: 'Disband', button: 'Disband', danger: true,
      confirm: () => 'Disband guild ' + id + '? Every member leaves it, and what is left in the treasury goes.',
      send: values => api.change('POST', path + '/disband', values), done: again})));
}

export async function match(main, [id]) {
  const path = '/admin/lobby/guild-matches/' + id;
  main.append(el('h1', {text: 'Guild match ' + id}));
  const box = card('Guild match');
  main.append(box);
  let info;
  try {
    info = await api.get(path);
  } catch (e) {
    box.append(errorBox(e));
    return;
  }
  const {players, sides, ...rest} = info;
  box.append(details(rest));
  if (info.matchId) {
    box.append(link('The result in ranking', '#/match/' + info.matchId));
  }
  main.append(card('Sides', table(sides, [{key: 'team'}, {key: 'guild', cell: row => link(row.guild.tag + ' (' + row.guild.guildId
    + ')', '#/guild/' + row.guild.guildId)}, REST])));
  main.append(card('Starters', table(players, [{key: 'accountId', cell: row => link(String(row.accountId), '#/player/'
    + row.accountId)}, REST])));
  if (info.status === 'CREATED' || info.status === 'RESERVED') {
    // A tournament game that is VOID is won by the better seed (D190): its contest page decides or plays the slot again instead.
    const contest = info.kind === 'CONTEST';
    main.append(card('Actions', actionForm({title: contest
      ? 'Void a tournament game: the better seed wins it. To choose the winner or play it again, use decide or replay on the contest'
      : 'Void (no rating, no rewards; a later result changes nothing)', button: 'Void',
    danger: true, confirm: () => 'Void guild match ' + id + '? ' + (contest ? 'The better seed wins this tournament game.'
      : 'Nobody gets rating or rewards from it.'),
    send: values => api.change('POST', path + '/void', values), done: showAgain})));
  }
}
