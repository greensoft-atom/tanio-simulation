// The switches and numbers of each service (administration.md §4.1): modes, bots, maintenance, the lowest client version, payments…

import * as api from '../api.js';
import {actionForm, card, el, errorBox, errorText, showAgain, table} from '../ui.js';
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

/**
 * season.first-day of ranking and the lobby in one form (D182): the seasons of the boards and of the guild data must start on the
 * same Monday. Ranking first: when it refuses (it has season results already), the lobby keeps its day too.
 */
async function seasonStart(main) {
  const box = card('Season start');
  main.append(box);
  try {
    const services = ['ranking', 'lobby'];
    const answers = await Promise.all(services.map(service => api.get('/admin/' + service + '/settings')));
    const days = {};
    services.forEach((service, i) => {
      const item = (answers[i].items || []).find(setting => setting.name === 'season.first-day');
      days[service] = item ? item.value : null;
    });
    const same = days.ranking === days.lobby;
    box.append(el('p', {class: same ? 'muted' : 'error', text: 'ranking: ' + days.ranking + ' \u00b7 lobby: ' + days.lobby
      + (same ? '' : ' \u2014 not the same day: set both (if the lobby refuses: operations.md \u00a73, step 10)')}), actionForm({
      title: 'The first day of season 1, in ranking and the lobby', button: 'Set',
      fields: [{name: 'day', placeholder: 'a Monday like 2027-01-04', required: true, value: days.ranking}],
      confirm: values => 'Set season.first-day to ' + values.day + ' in ranking and the lobby? A service refuses it once it has'
        + ' season data.',
      send: async values => {
        for (const service of services) {
          if (days[service] !== values.day) {
            try {
              await api.change('PUT', '/admin/' + service + '/settings/season.first-day', {value: values.day, reason: values.reason});
            } catch (e) {
              throw new Error(service + ' refused it: ' + errorText(e));
            }
          }
        }
      },
      done: showAgain}));
  } catch (e) {
    box.append(errorBox(e));
  }
}

export async function show(main) {
  main.append(el('h1', {text: 'Switches'}), el('p', {class: 'muted', text: 'A change works within a minute in every instance;'
    + ' the game-servers get the lobby\u2019s switches within a second.'}));
  await seasonStart(main);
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
