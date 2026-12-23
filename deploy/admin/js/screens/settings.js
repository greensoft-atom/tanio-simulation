// The switches and numbers of each service (administration.md §4.1): modes, bots, maintenance, the lowest client version, payments…

import * as api from '../api.js';
import {actionForm, card, el, errorBox, showAgain, table} from '../ui.js';
import {SERVICES} from './status.js';

/** The new value as the same JSON type as the current one (the API refuses another type): a number, true/false, or text. */
function parse(text, current) {
  if (typeof current === 'number') {
    const number = Number(text);
    if (text === null || text === '' || !Number.isFinite(number)) {
      throw new Error('value: a number, like the current ' + current);
    }
    return number;
  }
  if (typeof current === 'boolean') {
    if (text !== 'true' && text !== 'false') {
      throw new Error('value: true or false');
    }
    return text === 'true';
  }
  return text;
}

export async function show(main) {
  main.append(el('h1', {text: 'Switches'}), el('p', {class: 'muted', text: 'A change works within a minute in every instance;'
    + ' the game-servers get the lobby\u2019s switches within a second.'}));
  for (const service of SERVICES) {
    const box = card(service);
    main.append(box);
    try {
      const answer = await api.get('/admin/' + service + '/settings');
      const current = new Map((answer.items || []).map(item => [item.name, item.value]));
      box.append(table(answer.items), actionForm({title: 'Change a setting of ' + service, button: 'Change', fields: [
        {name: 'name', type: 'select', options: Array.from(current.keys())},
        {name: 'value', placeholder: 'for example 0, 1 or 1.2.0', required: true}],
        confirm: values => 'Set ' + service + ' ' + values.name + ' to ' + values.value + '?',
        send: values => api.change('PUT', '/admin/' + service + '/settings/' + encodeURIComponent(values.name),
          {value: parse(values.value, current.get(values.name)), reason: values.reason}),
        done: showAgain}));
    } catch (e) {
      box.append(errorBox(e));
    }
  }
}
