// The content that admins write: shop offers, quests, gift campaigns, news (administration.md §4.3). Each one has the same three
// endpoints: GET the list, POST a new one, PUT /{id} with the complete thing. Who knows one, knows all.

import * as api from '../api.js';
import {REST, card, el, errorBox, jsonForm, pagedTable, table} from '../ui.js';

const DAY = 24 * 3600 * 1000;

/** What the API sends back but doesn't take: left out of the JSON to edit. */
const READ_ONLY = ['id', 'authorType', 'createdBy', 'createdAt', 'updatedAt'];

const KINDS = {
  offers: {
    title: 'Shop offers',
    path: '/admin/player/offers',
    rows: answer => answer.offers || [],
    extra: answer => card('Items (itemId for offers and the items of a player)', table(answer.items || [])),
    template: () => ({itemId: 141, quantity: 1, priceBlue: 100, priceRed: null, discountPct: 0, startsAt: null, endsAt: null,
      limitPerAccount: null, sort: 0, enabled: true}),
    note: 'A PUT replaces the whole offer; the item can\u2019t change. discountPct is only the label: change the price too.',
  },
  quests: {
    title: 'Quests',
    path: '/admin/player/quests',
    rows: answer => answer,
    template: () => ({code: 'D_NEW_QUEST', kind: 'DAILY', title: {en: 'Destroy 20 tanks', ko: ''}, objective: 'KILL_PLAYERS', mode: null,
      target: 20, reward: {blue: 30, exp: 100}, prevQuestId: null, minPlayerLevel: 1, weight: 10, sort: 100, enabled: true}),
    note: 'Code, kind, objective, mode, target, reward and prevQuestId are fixed: for another one make a new quest and switch this one'
      + ' off. Today\u2019s sets keep a switched-off daily quest until the day ends.',
  },
  campaigns: {
    title: 'Gift campaigns',
    path: '/admin/player/campaigns',
    rows: answer => answer,
    newNeedsKey: true,
    confirmNew: values => 'Make this campaign? Every player it is for gets ' + JSON.stringify(values.json && values.json.reward)
      + ' while it runs.',
    template: () => ({kind: 'HOLIDAY', name: {en: 'Happy holidays'}, startsAt: new Date(Date.now() + DAY).toISOString(),
      endsAt: new Date(Date.now() + 8 * DAY).toISOString(), reward: {blue: 100}, minLevel: 1, registeredBefore: null, enabled: true}),
    note: 'Each player gets its box when it looks at its boxes while the campaign runs. Switched off, its unclaimed boxes can\u2019t'
      + ' be claimed either. COMPENSATION with registeredBefore: only accounts made before that time.',
  },
  news: {
    title: 'News',
    path: '/admin/player/news',
    paged: true,
    template: () => ({category: 'NOTICE', title: {en: 'Title', ko: ''}, body: {en: 'Text', ko: ''}, imageUrl: null, pinned: false,
      status: 'DRAFT', publishAt: null, expireAt: null}),
    note: 'Plain text. A later publishAt schedules it; players see a change within a minute. To take an item away: status DRAFT.',
  },
};

export function show(kindName) {
  return async main => {
    const kind = KINDS[kindName];
    main.append(el('h1', {text: kind.title}), el('p', {class: 'muted', text: kind.note}));
    const editor = el('div');
    const list = card(kind.title);
    main.append(editor, list);
    const saved = () => {
      editor.replaceChildren();
      load();
    };
    const edit = row => {
      const value = {...row};
      READ_ONLY.forEach(name => delete value[name]);
      editor.replaceChildren(card('Change ' + kindName + ' ' + row.id, jsonForm({title: 'Change', button: 'Save', value,
        send: body => api.change('PUT', kind.path + '/' + row.id, body), done: saved})));
      editor.scrollIntoView();
    };
    const columns = [
      {key: 'edit', label: '', cell: row => el('button', {type: 'button', class: 'plain', text: 'Edit', onclick: () => edit(row)})}, REST,
    ];
    const load = async () => {
      if (kind.paged) {
        list.replaceChildren(el('h2', {text: kind.title}), pagedTable(cursor => api.get(kind.path, {cursor}), columns));
        return;
      }
      let answer;
      try {
        answer = await api.get(kind.path);
      } catch (e) {
        list.replaceChildren(el('h2', {text: kind.title}), errorBox(e));
        return;
      }
      list.replaceChildren(el('h2', {text: kind.title}), table(kind.rows(answer), columns));
      if (kind.extra) {
        list.append(kind.extra(answer));
      }
    };
    main.prepend(el('div', {class: 'actions'}, el('button', {type: 'button', text: 'New', onclick: () => {
      editor.replaceChildren(card('New', jsonForm({title: 'New', button: 'Create', value: kind.template(), needsKey: !!kind.newNeedsKey,
        confirm: kind.confirmNew, send: (body, key) => api.change('POST', kind.path, body, key), done: saved})));
    }})));
    await load();
  };
}
