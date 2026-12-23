// The web admin page (administration.md §7, D161): the login, the menu and the screens. It calls only the admin API.

import * as api from './api.js';
import {clear, el, errorText, link, onShowAgain, toast} from './ui.js';
import * as accounts from './screens/accounts.js';
import * as content from './screens/content.js';
import * as contests from './screens/contests.js';
import * as guilds from './screens/guilds.js';
import * as history from './screens/history.js';
import * as lobby from './screens/lobby.js';
import * as matches from './screens/matches.js';
import * as payments from './screens/payments.js';
import * as players from './screens/players.js';
import * as settings from './screens/settings.js';
import * as status from './screens/status.js';

/** #/name/arg?query → the screen. The menu shows the screens with a label. */
const SCREENS = [
  {name: 'status', label: 'Status', show: status.show},
  {name: 'accounts', label: 'Accounts', show: accounts.list},
  {name: 'account', show: accounts.one},
  {name: 'players', label: 'Players', show: players.list},
  {name: 'player', show: players.one},
  {name: 'match', show: matches.one},
  {name: 'payments', label: 'Payments', show: payments.list},
  {name: 'payment', show: payments.one},
  {name: 'offers', label: 'Offers', show: content.show('offers')},
  {name: 'quests', label: 'Quests', show: content.show('quests')},
  {name: 'campaigns', label: 'Campaigns', show: content.show('campaigns')},
  {name: 'news', label: 'News', show: content.show('news')},
  {name: 'settings', label: 'Switches', show: settings.show},
  {name: 'guilds', label: 'Guilds', show: guilds.list},
  {name: 'guild', show: guilds.one},
  {name: 'guild-match', show: guilds.match},
  {name: 'contests', label: 'Contests', show: contests.list},
  {name: 'contest', show: contests.one},
  {name: 'lobby', label: 'Lobby', show: lobby.show},
  {name: 'events', label: 'Events', show: history.events},
  {name: 'audit', label: 'History', show: history.audit},
];

const main = document.getElementById('main');
const nav = document.getElementById('nav');
const who = document.getElementById('who');
const logoutButton = document.getElementById('logout');

/** An id in the address: letters, digits, _ and -, so it can't turn into another path of the API (no / or ..). */
const ID = /^[A-Za-z0-9_-]{1,64}$/;

/** @return the screen, its ids and the query, or null for an address that is wrong */
function route() {
  const hash = location.hash.startsWith('#/') ? location.hash.substring(2) : 'status';
  const [path, queryText] = hash.split('?');
  let parts;
  try {
    parts = path.split('/').map(part => decodeURIComponent(part));
  } catch (e) {
    return null; // a broken %-escape
  }
  const [name, ...args] = parts;
  if (!args.every(arg => ID.test(arg))) {
    return null;
  }
  const query = Object.fromEntries(new URLSearchParams(queryText || ''));
  const screen = SCREENS.find(s => s.name === name) || SCREENS[0];
  return {screen, args, query};
}

async function render() {
  if (!api.isLoggedIn()) {
    showLogin();
    return;
  }
  const where = route();
  if (!where) {
    clear(main).append(el('p', {class: 'error', text: 'This address of the page is wrong.'}), link('Status', '#/status'));
    return;
  }
  const {screen, args, query} = where;
  for (const a of nav.querySelectorAll('a')) {
    a.className = a.dataset.screen === screen.name ? 'active' : '';
  }
  // A box of its own: what a slow screen adds after the admin went on lands in a box nobody sees any more.
  const page = el('div');
  clear(main).append(page);
  try {
    await screen.show(page, args, query);
  } catch (e) {
    page.append(el('p', {class: 'error', text: errorText(e)}));
  }
}

function showLogin() {
  clear(nav);
  nav.hidden = true;
  logoutButton.hidden = true;
  who.textContent = '';
  const username = el('input', {name: 'username', autocomplete: 'username', required: true});
  const password = el('input', {name: 'password', type: 'password', autocomplete: 'current-password', required: true});
  const message = el('p', {class: 'error'});
  const button = el('button', {type: 'submit', text: 'Log in'});
  const form = el('form', {class: 'card login'}, el('h1', {text: 'tanio admin'}), el('label', null, 'username', username),
    el('label', null, 'password', password), button, message,
    el('p', {class: 'muted', text: 'An admin account. The tokens stay in this page only: a reload asks again.'}));
  form.addEventListener('submit', async event => {
    event.preventDefault();
    button.disabled = true;
    message.textContent = '';
    try {
      await api.login(username.value.trim(), password.value);
      password.value = '';
      showMenu();
      render();
    } catch (e) {
      message.textContent = errorText(e);
    } finally {
      button.disabled = false;
    }
  });
  clear(main).append(form);
  username.focus();
}

function showMenu() {
  clear(nav);
  for (const screen of SCREENS.filter(s => s.label)) {
    const a = link(screen.label, '#/' + screen.name);
    a.dataset.screen = screen.name;
    nav.append(a);
  }
  nav.hidden = false;
  logoutButton.hidden = false;
  who.textContent = 'admin ' + api.myAccountId();
}

logoutButton.addEventListener('click', async () => {
  try {
    await api.logout();
  } catch (e) {
    toast('Logged out here; the server didn\u2019t answer: ' + errorText(e), true);
  }
  showLogin();
});

api.onLoggedOut(showLogin);
onShowAgain(render);
window.addEventListener('hashchange', render);
render();
