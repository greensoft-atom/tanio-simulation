// The lobby's live part (administration.md §4.5): a notice to everybody online, open sockets, parties.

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
  main.append(sockets, parties);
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
}
