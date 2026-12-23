// Status: the services, the game-server nodes and their rooms, players online, players per minute (administration.md §4.1, §4.5).

import * as api from '../api.js';
import {card, details, el, errorBox, table} from '../ui.js';

export const SERVICES = ['identity', 'player', 'ranking', 'lobby'];

export async function show(main) {
  main.append(el('h1', {text: 'Status'}));
  const services = card('Services');
  const online = card('Players online');
  const rooms = card('Game-servers and rooms');
  const ccu = card('Players online, last 24 hours: the most at one minute of each hour, every game-server together');
  main.append(services, online, rooms, ccu);
  await Promise.all([
    ...SERVICES.map(service => into(services, service, () => api.get('/admin/' + service + '/status'), details)),
    into(online, null, () => api.get('/admin/lobby/online'), details),
    into(rooms, null, () => api.get('/admin/lobby/rooms'), nodes => table(nodes)),
    into(ccu, null, () => api.get('/admin/lobby/ccu', {days: 1}), rows => table(hourly(rows))),
  ]);
}

/** The rows are per game-server and minute (atMinute as an ISO time): the sum per minute, then the most of each hour, newest first. */
function hourly(rows) {
  const perMinute = new Map();
  for (const row of rows) {
    perMinute.set(row.atMinute, (perMinute.get(row.atMinute) || 0) + row.players);
  }
  const perHour = new Map();
  for (const [minute, players] of perMinute) {
    const hour = String(minute).substring(0, 13) + ':00Z';
    perHour.set(hour, Math.max(perHour.get(hour) || 0, players));
  }
  return Array.from(perHour, ([hour, most]) => ({hour, most})).sort((a, b) => b.hour.localeCompare(a.hour));
}

async function into(box, title, read, render) {
  const part = el('div', null, title ? el('h2', {text: title}) : null);
  box.append(part);
  try {
    part.append(render(await read()));
  } catch (e) {
    part.append(errorBox(e));
  }
}
