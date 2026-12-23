// One match of ranking and every player in the room at its end (administration.md §4.4, D171).

import * as api from '../api.js';
import {REST, card, details, el, errorBox, link, table} from '../ui.js';

export async function one(main, [id]) {
  main.append(el('h1', {text: 'Match ' + id}));
  const box = card('Match');
  main.append(box);
  try {
    const {players, ...match} = await api.get('/admin/ranking/matches/' + id);
    box.append(details(match));
    main.append(card('Players in the room at the end', table(players, [
      {key: 'accountId', cell: row => link(String(row.accountId), '#/player/' + row.accountId)}, REST])));
  } catch (e) {
    box.append(errorBox(e));
  }
}
