// The lobby's live part (administration.md §4.5): a notice to everybody online, open sockets, parties, Guild War squads.

import * as api from '../api.js';
import {REST, actionForm, card, el, errorBox, link, table} from '../ui.js';

export async function show(main) {
  main.append(el('h1', {text: 'Lobby'}));
  main.append(card('A notice to everybody online',
    actionForm({title: 'Notice', button: 'Send to all', fields: [{name: 'text', type: 'textarea', required: true}],
      confirm: values => 'Send this notice to every player online?\n\n' + values.text,
      send: values => api.change('POST', '/admin/lobby/notices', values)})));
  const sockets = card('Open sockets');
  const parties = card('Parties');
  const squads = card('Guild War squads');
  main.append(sockets, parties, squads);
  try {
    sockets.append(table(await api.get('/admin/lobby/sockets'), [
      {key: 'accountId', cell: row => link(String(row.accountId), '#/player/' + row.accountId)}, REST]),
    actionForm({title: 'Close a socket (the app connects again)', button: 'Close', fields: [{name: 'accountId', type: 'number',
      required: true}],
      send: values => api.change('POST', '/admin/lobby/sockets/' + values.accountId + '/close', {reason: values.reason})}));
  } catch (e) {
    sockets.append(errorBox(e));
  }
  try {
    parties.append(table(await api.get('/admin/lobby/parties')),
      actionForm({title: 'Break a party', button: 'Break', danger: true, fields: [{name: 'partyId', type: 'number', required: true}],
        confirm: values => 'Break party ' + values.partyId + '? Every member is alone again.',
        send: values => api.change('POST', '/admin/lobby/parties/' + values.partyId + '/break', {reason: values.reason})}));
  } catch (e) {
    parties.append(errorBox(e));
  }
  try {
    squads.append(table(await api.get('/admin/lobby/squads'), [{key: 'squadId'},
      {key: 'guildId', cell: row => link(String(row.guildId), '#/guild/' + row.guildId)}, {key: 'state'},
      {key: 'guildMatchId', cell: row => row.guildMatchId ? link(String(row.guildMatchId), '#/guild-match/' + row.guildMatchId) : ''},
      REST]),
    actionForm({title: 'Break a squad (a match it plays goes on)', button: 'Break', danger: true,
      fields: [{name: 'squadId', type: 'number', required: true}],
      confirm: values => 'Break squad ' + values.squadId + '? Its guild must open a new one.',
      send: values => api.change('POST', '/admin/lobby/squads/' + values.squadId + '/break', {reason: values.reason})}));
  } catch (e) {
    squads.append(errorBox(e));
  }
}
