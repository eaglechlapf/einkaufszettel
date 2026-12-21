// Einkaufszettel – Web-Oberfläche (ohne Build-Schritt)
import { iconHtml, CATALOG } from './catalog.js';

const $app = document.getElementById('app');
const state = {
  token: localStorage.getItem('token'),
  me: null,
  config: { instanceName: 'Einkaufszettel', registrationOpen: false },
  invitationCount: 0,
  ws: null,
  refresh: null, // current view's refresh function, called on live events
};

// ---------- helpers ----------
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const COLORS = ['#e2574c', '#1f8a5b', '#3b7dd8', '#9b59b6', '#e67e22', '#16a085', '#d35400', '#2c3e50'];
const colorFor = (s) => COLORS[[...String(s)].reduce((a, c) => a + c.charCodeAt(0), 0) % COLORS.length];
const initials = (name) => String(name).trim().split(/\s+/).map((p) => p[0]).slice(0, 2).join('').toUpperCase();
const avatar = (u) => `<span class="avatar" style="background:${colorFor(u.username)}" title="${esc(u.displayName)}">${esc(initials(u.displayName))}</span>`;
const fmtDate = (iso) => iso ? new Date(iso).toLocaleString('de-DE', { dateStyle: 'medium', timeStyle: 'short' }) : '–';

function toast(msg, isError = false) {
  const el = document.getElementById('toast');
  el.textContent = msg;
  el.className = 'show' + (isError ? ' error' : '');
  clearTimeout(toast.t);
  toast.t = setTimeout(() => { el.className = ''; }, 2600);
}

async function api(method, path, body) {
  const res = await fetch('/api' + path, {
    method,
    headers: { 'content-type': 'application/json', ...(state.token ? { authorization: `Bearer ${state.token}` } : {}) },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  let data = null;
  try { data = await res.json(); } catch { /* empty */ }
  if (res.status === 401 && state.token && !path.startsWith('/auth/')) { logoutLocal(); throw new Error('Sitzung abgelaufen'); }
  if (!res.ok) throw new Error(data?.error || `Fehler ${res.status}`);
  return data;
}

function dialog(html, onMount) {
  const dlg = document.createElement('dialog');
  dlg.innerHTML = html;
  document.body.appendChild(dlg);
  dlg.addEventListener('close', () => dlg.remove());
  dlg.addEventListener('click', (e) => { if (e.target === dlg) dlg.close(); });
  dlg.querySelectorAll('[data-close]').forEach((b) => b.addEventListener('click', () => dlg.close()));
  dlg.showModal();
  onMount?.(dlg);
  return dlg;
}

function confirmDialog(text, okLabel = 'OK', danger = false) {
  return new Promise((resolve) => {
    let ok = false;
    const dlg = dialog(`<div class="dlg-body"><p>${esc(text)}</p></div>
      <div class="dlg-actions"><button class="btn secondary" data-close>Abbrechen</button>
      <button class="btn ${danger ? 'danger' : ''}" data-ok>${esc(okLabel)}</button></div>`);
    dlg.querySelector('[data-ok]').onclick = () => { ok = true; dlg.close(); };
    dlg.addEventListener('close', () => resolve(ok));
  });
}

function promptDialog(title, label, value = '', okLabel = 'Speichern') {
  return new Promise((resolve) => {
    let result = null;
    const dlg = dialog(`<form method="dialog"><div class="dlg-body"><h2>${esc(title)}</h2>
      <label class="field"><span>${esc(label)}</span><input type="text" name="v" value="${esc(value)}" required maxlength="80"></label></div>
      <div class="dlg-actions"><button type="button" class="btn secondary" data-close>Abbrechen</button>
      <button class="btn">${esc(okLabel)}</button></div></form>`);
    const input = dlg.querySelector('input');
    input.select();
    dlg.querySelector('form').onsubmit = () => { result = input.value.trim() || null; };
    dlg.addEventListener('close', () => resolve(result));
  });
}

// ---------- design (hell / dunkel / system) ----------
const THEMES = [['system', '🖥️ System'], ['light', '☀️ Hell'], ['dark', '🌙 Dunkel']];
const currentTheme = () => localStorage.getItem('theme') || 'system';
function applyTheme(t) {
  if (t === 'system') { localStorage.removeItem('theme'); document.documentElement.removeAttribute('data-theme'); }
  else { localStorage.setItem('theme', t); document.documentElement.setAttribute('data-theme', t); }
}
function themeSwitch(compact = false) {
  return `<div class="theme-switch" role="group" aria-label="Design">${THEMES.map(([k, l]) =>
    `<button type="button" data-theme-set="${k}" aria-pressed="${currentTheme() === k}" title="${l.split(' ')[1]}">${compact ? l.split(' ')[0] : l}</button>`).join('')}</div>`;
}
document.addEventListener('click', (e) => {
  const b = e.target.closest('[data-theme-set]'); if (!b) return;
  applyTheme(b.dataset.themeSet);
  document.querySelectorAll('[data-theme-set]').forEach((x) => x.setAttribute('aria-pressed', String(x.dataset.themeSet === currentTheme())));
});

// ---------- live updates ----------
function connectWs() {
  if (!state.token || state.ws) return;
  const proto = location.protocol === 'https:' ? 'wss' : 'ws';
  const ws = new WebSocket(`${proto}://${location.host}/api/ws`, ['einkaufszettel', state.token]);
  state.ws = ws;
  let reconnected = connectWs.everConnected;
  ws.onopen = () => {
    connectWs.everConnected = true;
    connectWs.delay = 1000;
    if (reconnected) { state.refresh?.(); updateInvitationBadge(); }
  };
  ws.onmessage = (e) => {
    let ev; try { ev = JSON.parse(e.data); } catch { return; }
    if (ev.type === 'invitations') { updateInvitationBadge(); }
    if (ev.type === 'invitations' || ev.type === 'lists' || ev.type === 'list') state.refresh?.(ev);
  };
  ws.onclose = (e) => {
    state.ws = null;
    if (!state.token || e.code === 4001) return;
    connectWs.delay = Math.min((connectWs.delay || 1000) * 1.5, 20000);
    setTimeout(connectWs, connectWs.delay);
  };
}
document.addEventListener('visibilitychange', () => {
  if (document.visibilityState === 'visible' && state.token) { connectWs(); state.refresh?.(); }
});

async function updateInvitationBadge() {
  try {
    const inv = await api('GET', '/invitations');
    state.invitationCount = inv.length;
    const b = document.querySelector('[data-inv-badge]');
    if (b) { b.textContent = inv.length; b.hidden = !inv.length; }
  } catch { /* ignore */ }
}

function logoutLocal() {
  state.token = null; state.me = null;
  localStorage.removeItem('token');
  state.ws?.close(); state.ws = null;
  location.hash = '#/login';
}

// ---------- shell ----------
function shell(title, active, content, { back } = {}) {
  const nav = [
    ['lists', '#/', '🛒', 'Listen'],
    ['invitations', '#/invitations', '✉️', 'Einladungen'],
    ...(state.me?.isAdmin ? [['admin', '#/admin', '⚙️', 'Admin']] : []),
    ['account', '#/account', '👤', 'Konto'],
  ];
  $app.innerHTML = `
    <header class="topbar">
      ${back ? `<a href="${back}" class="btn ghost icon" style="color:inherit;text-decoration:none" aria-label="Zurück">←</a>` : ''}
      <h1>${esc(title)}</h1>
      <nav>${nav.map(([k, href, ico, label]) => `<a href="${href}" class="${k === active ? 'active' : ''}" title="${label}">${ico} <span class="txt">${label}</span>${k === 'invitations' ? `<span class="badge" data-inv-badge ${state.invitationCount ? '' : 'hidden'}>${state.invitationCount}</span>` : ''}</a>`).join('')}</nav>
    </header>
    <main>${content}</main>`;
  document.title = `${title} · ${state.config.instanceName}`;
  return $app.querySelector('main');
}

// ---------- views ----------
function viewAuth(mode) {
  const reg = mode === 'register';
  state.refresh = null;
  $app.innerHTML = `
    <div class="center"><form class="card auth-card stack" autocomplete="on">
      <img src="/icon.svg" class="logo" alt="">
      <h1>${esc(state.config.instanceName)}</h1>
      <p class="sub">${reg ? 'Neues Konto erstellen' : 'Gemeinsam einkaufen, selbst gehostet'}</p>
      <label class="field"><span>Benutzername</span><input type="text" name="username" autocomplete="username" required autofocus></label>
      ${reg ? '<label class="field"><span>Anzeigename</span><input type="text" name="displayName" autocomplete="name" placeholder="z. B. Anna"></label>' : ''}
      <label class="field"><span>Passwort</span><input type="password" name="password" autocomplete="${reg ? 'new-password' : 'current-password'}" required minlength="${reg ? 8 : 1}"></label>
      <div class="error"></div>
      <button class="btn block">${reg ? 'Registrieren' : 'Anmelden'}</button>
      ${state.config.registrationOpen ? `<p class="muted" style="text-align:center;margin:0">${reg ? 'Schon ein Konto? <a href="#/login">Anmelden</a>' : 'Noch kein Konto? <a href="#/register">Registrieren</a>'}</p>` : ''}
      <div class="auth-theme">${themeSwitch(true)}</div>
    </form></div>`;
  const form = $app.querySelector('form');
  form.onsubmit = async (e) => {
    e.preventDefault();
    const data = Object.fromEntries(new FormData(form));
    if (reg && !data.displayName) delete data.displayName;
    try {
      const r = await api('POST', reg ? '/auth/register' : '/auth/login', { ...data, client: 'Web' });
      state.token = r.token; state.me = r.user;
      localStorage.setItem('token', r.token);
      connectWs();
      location.hash = '#/';
    } catch (err) { form.querySelector('.error').textContent = err.message; }
  };
}

async function viewLists() {
  const main = shell(state.config.instanceName, 'lists', '<div class="list-grid"></div>');
  const grid = main.querySelector('.list-grid');
  async function load() {
    const lists = await api('GET', '/lists');
    grid.innerHTML = lists.map((l) => `
      <a class="list-card" href="#/list/${l.id}">
        <div class="name">${esc(l.name)}</div>
        <div class="count">${l.openCount}</div>
        <div class="muted">Artikel offen${l.members.length > 1 ? ` · geteilt mit ${l.members.length - 1}` : ''}</div>
        <div class="avatars">${l.members.map(avatar).join('')}</div>
      </a>`).join('') + '<button class="list-card new-list" data-new>＋ Neue Liste</button>';
    grid.querySelector('[data-new]').onclick = async () => {
      const name = await promptDialog('Neue Liste', 'Name', '', 'Erstellen');
      if (!name) return;
      try { const l = await api('POST', '/lists', { name }); location.hash = `#/list/${l.id}`; } catch (e) { toast(e.message, true); }
    };
  }
  state.refresh = (ev) => { if (!ev || ev.type !== 'invitations') load().catch(() => {}); };
  await load();
}

async function viewList(listId) {
  let list = null;
  const main = shell('…', 'lists', '', { back: '#/' });
  main.innerHTML = `
    <form class="add-bar" autocomplete="off">
      <input type="text" name="name" placeholder="Was wird gebraucht?" required maxlength="100">
      <input type="text" name="spec" placeholder="Menge / Info" maxlength="100">
      <button class="btn">Hinzufügen</button>
    </form>
    <div class="suggestions"></div>
    <div class="row" style="margin-bottom:12px">
      <div class="avatars" data-members></div><div class="spacer"></div>
      <button class="btn secondary small" data-share>👥 Teilen</button>
      <button class="btn secondary small" data-menu>⋯ Liste</button>
    </div>
    <div class="tiles" data-open></div>
    <div data-empty></div>
    <h3 data-recent-title>Zuletzt gekauft</h3>
    <div class="tiles" data-done></div>`;
  const form = main.querySelector('.add-bar');
  const nameInput = form.elements.name;
  const sugg = main.querySelector('.suggestions');

  function tile(i) {
    return `<div class="tile ${i.checked ? 'done' : ''}" role="button" tabindex="0" data-id="${i.id}" title="${i.checked ? 'Wieder auf die Liste' : 'Abhaken'}">
      <button class="edit" data-edit="${i.id}" aria-label="Bearbeiten">✎</button>
      <span class="pic">${iconHtml(i.name)}</span>
      <span class="label">${esc(i.name)}</span>
      ${i.spec ? `<span class="spec">${esc(i.spec)}</span>` : ''}
    </div>`;
  }

  function render() {
    shellTitle(list.name);
    const open = list.items.filter((i) => !i.checked);
    const done = list.items.filter((i) => i.checked).slice(0, 60);
    main.querySelector('[data-open]').innerHTML = open.map(tile).join('');
    main.querySelector('[data-done]').innerHTML = done.map(tile).join('');
    main.querySelector('[data-recent-title]').hidden = !done.length;
    main.querySelector('[data-empty]').innerHTML = open.length ? '' : '<div class="empty"><div class="big">🎉</div>Alles erledigt! Füge oben neue Artikel hinzu.</div>';
    main.querySelector('[data-members]').innerHTML = list.members.map(avatar).join('');
    renderSuggestions();
  }

  function renderSuggestions() {
    const qv = nameInput.value.trim().toLowerCase();
    if (!qv) { sugg.innerHTML = ''; return; }
    const openNames = new Set(list.items.filter((i) => !i.checked).map((i) => i.name.toLowerCase()));
    const fold = (x) => x.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
    const names = [...new Set([...list.items.filter((i) => i.checked).map((i) => i.name), ...CATALOG.map((c) => c.name)])]
      .filter((n) => fold(n).includes(fold(qv)) && !openNames.has(n.toLowerCase())).slice(0, 8);
    sugg.innerHTML = names.map((n) => `<button type="button" class="chip" data-sugg="${esc(n)}"><span class="chip-pic">${iconHtml(n)}</span>${esc(n)}</button>`).join('');
  }

  async function load() {
    try { list = await api('GET', `/lists/${listId}`); render(); }
    catch (e) { toast(e.message, true); location.hash = '#/'; }
  }

  async function add(name, spec) {
    try {
      await api('POST', `/lists/${listId}/items`, spec ? { name, spec } : { name });
      await load();
    } catch (e) { toast(e.message, true); }
  }

  form.onsubmit = async (e) => {
    e.preventDefault();
    const name = nameInput.value.trim(); const spec = form.elements.spec.value.trim();
    if (!name) return;
    form.reset(); nameInput.focus();
    await add(name, spec);
  };
  nameInput.oninput = renderSuggestions;
  sugg.onclick = (e) => {
    const b = e.target.closest('[data-sugg]'); if (!b) return;
    const spec = form.elements.spec.value.trim();
    form.reset(); nameInput.focus(); renderSuggestions();
    add(b.dataset.sugg, spec);
  };

  main.addEventListener('click', async (e) => {
    const edit = e.target.closest('[data-edit]');
    if (edit) { e.stopPropagation(); editItem(list.items.find((i) => i.id === Number(edit.dataset.edit))); return; }
    const t = e.target.closest('.tile');
    if (t) toggle(Number(t.dataset.id));
  });
  main.addEventListener('keydown', (e) => {
    const t = e.target.closest?.('.tile');
    if (t && (e.key === 'Enter' || e.key === ' ')) { e.preventDefault(); toggle(Number(t.dataset.id)); }
  });

  async function toggle(id) {
    const item = list.items.find((i) => i.id === id); if (!item) return;
    item.checked = !item.checked; item.checkedAt = new Date().toISOString();
    list.items.sort((a, b) => (a.checked - b.checked) || (a.checked ? b.checkedAt.localeCompare(a.checkedAt) : a.id - b.id));
    render(); // optimistic
    try { await api('PATCH', `/items/${id}`, { checked: item.checked }); } catch (e) { toast(e.message, true); }
    load();
  }

  function editItem(item) {
    const dlg = dialog(`<form method="dialog"><div class="dlg-body stack"><h2 class="row"><span class="chip-pic big">${iconHtml(item.name)}</span>Artikel bearbeiten</h2>
      <label class="field"><span>Artikel</span><input type="text" name="name" value="${esc(item.name)}" required maxlength="100"></label>
      <label class="field"><span>Menge / Info</span><input type="text" name="spec" value="${esc(item.spec)}" maxlength="100"></label></div>
      <div class="dlg-actions"><button type="button" class="btn danger" data-del>Löschen</button><span class="spacer"></span>
      <button type="button" class="btn secondary" data-close>Abbrechen</button><button class="btn">Speichern</button></div></form>`);
    dlg.querySelector('form').onsubmit = async () => {
      const f = dlg.querySelector('form').elements;
      try { await api('PATCH', `/items/${item.id}`, { name: f.name.value, spec: f.spec.value }); load(); } catch (e) { toast(e.message, true); }
    };
    dlg.querySelector('[data-del]').onclick = async () => {
      dlg.close();
      try { await api('DELETE', `/items/${item.id}`); load(); } catch (e) { toast(e.message, true); }
    };
  }

  main.querySelector('[data-share]').onclick = () => shareDialog(list, load);
  main.querySelector('[data-menu]').onclick = () => {
    const dlg = dialog(`<div class="dlg-body stack"><h2>${esc(list.name)}</h2>
      <button class="btn secondary block" data-a="rename">✏️ Umbenennen</button>
      <button class="btn secondary block" data-a="clear">🧹 „Zuletzt gekauft“ leeren</button>
      <button class="btn secondary block" data-a="leave">🚪 Liste verlassen</button>
      ${list.isOwner ? '<button class="btn danger block" data-a="delete">🗑️ Liste löschen</button>' : ''}</div>
      <div class="dlg-actions"><button class="btn secondary" data-close>Schließen</button></div>`);
    dlg.onclick = async (e) => {
      const a = e.target.closest('[data-a]')?.dataset.a; if (!a) return;
      dlg.close();
      try {
        if (a === 'rename') {
          const name = await promptDialog('Liste umbenennen', 'Name', list.name);
          if (name) { await api('PATCH', `/lists/${listId}`, { name }); load(); }
        } else if (a === 'clear') {
          await api('POST', `/lists/${listId}/clear-checked`); load();
        } else if (a === 'leave') {
          const alone = list.members.length === 1;
          if (await confirmDialog(alone ? 'Du bist das einzige Mitglied. Beim Verlassen wird die Liste gelöscht.' : 'Liste wirklich verlassen?', 'Verlassen', true)) {
            await api('POST', `/lists/${listId}/leave`); location.hash = '#/';
          }
        } else if (a === 'delete') {
          if (await confirmDialog(`„${list.name}“ für alle Mitglieder löschen?`, 'Löschen', true)) {
            await api('DELETE', `/lists/${listId}`); location.hash = '#/';
          }
        }
      } catch (err) { toast(err.message, true); }
    };
  };

  state.refresh = (ev) => {
    if (!ev || (ev.type === 'list' && ev.listId === listId)) load();
    else if (ev.type === 'lists') api('GET', '/lists').then((ls) => { if (!ls.some((l) => l.id === listId)) { toast('Du hast keinen Zugriff mehr auf diese Liste'); location.hash = '#/'; } }).catch(() => {});
  };
  await load();
  nameInput.focus();
}

function shellTitle(t) {
  const h = $app.querySelector('.topbar h1'); if (h) h.textContent = t;
  document.title = `${t} · ${state.config.instanceName}`;
}

function shareDialog(list, reload) {
  const dlg = dialog(`<div class="dlg-body"><h2>👥 „${esc(list.name)}“ teilen</h2>
      <form class="row" data-invite autocomplete="off">
        <input class="grow" type="text" name="username" placeholder="Benutzername einladen" required>
        <button class="btn">Einladen</button>
      </form>
      <div class="error"></div>
      <h3>Mitglieder</h3><div data-members></div>
      <div data-pending-wrap><h3>Ausstehende Einladungen</h3><div data-pending></div></div>
    </div>
    <div class="dlg-actions"><button class="btn secondary" data-close>Fertig</button></div>`);
  const err = dlg.querySelector('.error');
  async function render() {
    const fresh = await api('GET', `/lists/${list.id}`);
    const pending = await api('GET', `/lists/${list.id}/invitations`);
    dlg.querySelector('[data-members]').innerHTML = fresh.members.map((m) => `
      <div class="member">${avatar(m)}<div class="who">${esc(m.displayName)} ${m.isOwner ? '<span class="pill admin">Besitzer</span>' : ''}<small>@${esc(m.username)}</small></div>
      ${fresh.isOwner && !m.isOwner ? `<button class="btn ghost small" data-remove="${m.id}">Entfernen</button>` : ''}</div>`).join('');
    dlg.querySelector('[data-pending-wrap]').hidden = !pending.length;
    dlg.querySelector('[data-pending]').innerHTML = pending.map((p) => `
      <div class="member">${avatar(p.invitee)}<div class="who">${esc(p.invitee.displayName)}<small>@${esc(p.invitee.username)} · eingeladen</small></div>
      <button class="btn ghost small" data-cancel="${p.id}">Zurückziehen</button></div>`).join('');
  }
  dlg.querySelector('[data-invite]').onsubmit = async (e) => {
    e.preventDefault();
    const f = e.target;
    err.textContent = '';
    try {
      const r = await api('POST', `/lists/${list.id}/invitations`, { username: f.username.value.trim() });
      toast(`${r.invitee.displayName} wurde eingeladen`); f.reset(); render();
    } catch (ex) { err.textContent = ex.message; }
  };
  dlg.addEventListener('click', async (e) => {
    const rm = e.target.closest('[data-remove]'); const cancel = e.target.closest('[data-cancel]');
    try {
      if (rm) { await api('DELETE', `/lists/${list.id}/members/${rm.dataset.remove}`); render(); reload(); }
      if (cancel) { await api('DELETE', `/lists/${list.id}/invitations/${cancel.dataset.cancel}`); render(); }
    } catch (ex) { err.textContent = ex.message; }
  });
  render();
}

async function viewInvitations() {
  const main = shell('Einladungen', 'invitations', '<div data-inv></div>');
  async function load() {
    const inv = await api('GET', '/invitations');
    state.invitationCount = inv.length;
    const b = document.querySelector('[data-inv-badge]'); if (b) { b.textContent = inv.length; b.hidden = !inv.length; }
    main.querySelector('[data-inv]').innerHTML = inv.length ? inv.map((i) => `
      <div class="card"><div class="member">${avatar(i.inviter)}
        <div class="who"><b>${esc(i.inviter.displayName)}</b> lädt dich zur Liste <b>„${esc(i.list.name)}“</b> ein<small>@${esc(i.inviter.username)} · ${fmtDate(i.createdAt)}</small></div></div>
        <div class="row" style="justify-content:flex-end"><button class="btn secondary" data-decline="${i.id}">Ablehnen</button><button class="btn" data-accept="${i.id}">Annehmen</button></div>
      </div>`).join('') : '<div class="empty"><div class="big">📭</div>Keine offenen Einladungen.<br>Teile deinen Benutzernamen <b>@' + esc(state.me.username) + '</b>, damit dich andere einladen können.</div>';
  }
  main.onclick = async (e) => {
    const a = e.target.closest('[data-accept]'); const d = e.target.closest('[data-decline]');
    try {
      if (a) { const l = await api('POST', `/invitations/${a.dataset.accept}/accept`); toast('Einladung angenommen'); location.hash = `#/list/${l.id}`; }
      if (d) { await api('POST', `/invitations/${d.dataset.decline}/decline`); load(); }
    } catch (ex) { toast(ex.message, true); }
  };
  state.refresh = (ev) => { if (!ev || ev.type === 'invitations') load(); };
  await load();
}

async function viewAccount() {
  const me = state.me;
  const main = shell('Konto', 'account', `
    <div class="card stack"><h2>Profil</h2>
      <p class="muted" style="margin:0">Benutzername: <b>@${esc(me.username)}</b> – andere laden dich mit diesem Namen ein.</p>
      <form class="row" data-profile><label class="field grow"><span>Anzeigename</span><input type="text" name="displayName" value="${esc(me.displayName)}" required maxlength="60"></label>
      <button class="btn" style="align-self:flex-end">Speichern</button></form></div>
    <div class="card stack"><h2>Design</h2>
      <p class="muted" style="margin:0">„System“ folgt der Einstellung deines Geräts.</p>
      <div>${themeSwitch()}</div></div>
    <div class="card stack"><h2>Passwort ändern</h2>
      <form class="stack" data-pw>
        <label class="field"><span>Aktuelles Passwort</span><input type="password" name="currentPassword" autocomplete="current-password" required></label>
        <label class="field"><span>Neues Passwort (mind. 8 Zeichen)</span><input type="password" name="newPassword" autocomplete="new-password" minlength="8" required></label>
        <div class="error"></div><button class="btn">Passwort ändern</button></form></div>
    <div class="card stack"><h2>Angemeldete Geräte</h2>
      <p class="muted" style="margin:0">Überall, wo du gerade angemeldet bist. Unbekannte Einträge kannst du hier abmelden.</p>
      <div data-sessions></div>
      <div><button class="btn secondary small" data-end-others>Alle anderen abmelden</button></div></div>
    <div class="card stack"><h2>Sitzung</h2>
      <div class="row"><button class="btn secondary" data-logout>Abmelden</button><span class="spacer"></span><button class="btn danger" data-delete>Konto löschen</button></div></div>`);
  const sessionsEl = main.querySelector('[data-sessions]');
  async function loadSessions() {
    const sessions = await api('GET', '/sessions');
    sessionsEl.innerHTML = sessions.map((s) => `
      <div class="member"><div class="who">${esc(s.client || 'Unbekanntes Gerät')} ${s.current ? '<span class="pill admin">Dieses Gerät</span>' : ''}
        <small>Angemeldet ${fmtDate(s.createdAt)} · zuletzt aktiv ${fmtDate(s.lastUsedAt)}</small></div>
      ${s.current ? '' : `<button class="btn ghost small" data-end-session="${Number(s.id)}">Abmelden</button>`}</div>`).join('');
    main.querySelector('[data-end-others]').hidden = sessions.length < 2;
  }
  sessionsEl.onclick = async (e) => {
    const b = e.target.closest('[data-end-session]'); if (!b) return;
    try { await api('DELETE', `/sessions/${b.dataset.endSession}`); toast('Gerät abgemeldet'); await loadSessions(); } catch (ex) { toast(ex.message, true); }
  };
  main.querySelector('[data-end-others]').onclick = async () => {
    try { await api('DELETE', '/sessions/others'); toast('Alle anderen Geräte wurden abgemeldet'); await loadSessions(); } catch (ex) { toast(ex.message, true); }
  };
  loadSessions().catch(() => {});
  main.querySelector('[data-profile]').onsubmit = async (e) => {
    e.preventDefault();
    try { state.me = await api('PATCH', '/me', { displayName: e.target.displayName.value }); toast('Gespeichert'); } catch (ex) { toast(ex.message, true); }
  };
  main.querySelector('[data-pw]').onsubmit = async (e) => {
    e.preventDefault();
    const f = e.target;
    try { await api('PATCH', '/me', { currentPassword: f.currentPassword.value, newPassword: f.newPassword.value }); f.reset(); f.querySelector('.error').textContent = ''; toast('Passwort geändert, andere Geräte wurden abgemeldet'); loadSessions().catch(() => {}); }
    catch (ex) { f.querySelector('.error').textContent = ex.message; }
  };
  main.querySelector('[data-logout]').onclick = async () => { try { await api('POST', '/auth/logout'); } catch { /* ignore */ } logoutLocal(); };
  main.querySelector('[data-delete]').onclick = () => {
    const dlg = dialog(`<form method="dialog"><div class="dlg-body stack"><h2>Konto löschen</h2>
      <p>Deine Listen werden an andere Mitglieder übergeben oder gelöscht, wenn du allein bist. Das kann nicht rückgängig gemacht werden.</p>
      <label class="field"><span>Passwort zur Bestätigung</span><input type="password" name="password" required></label><div class="error"></div></div>
      <div class="dlg-actions"><button type="button" class="btn secondary" data-close>Abbrechen</button><button class="btn danger">Endgültig löschen</button></div></form>`);
    dlg.querySelector('form').onsubmit = async (e) => {
      e.preventDefault();
      try { await api('DELETE', '/me', { password: e.target.password.value }); dlg.close(); logoutLocal(); toast('Konto gelöscht'); }
      catch (ex) { dlg.querySelector('.error').textContent = ex.message; }
    };
  };
  state.refresh = null;
}

async function viewAdmin() {
  if (!state.me.isAdmin) { location.hash = '#/'; return; }
  const main = shell('Administration', 'admin', `
    <div class="stats" data-stats></div>
    <div class="card stack" style="margin-top:16px"><h2>Einstellungen</h2>
      <form class="stack" data-settings>
        <label class="field"><span>Name der Instanz</span><input type="text" name="instanceName" maxlength="60" required></label>
        <label class="switch"><input type="checkbox" name="registrationOpen"> Jeder darf sich selbst registrieren</label>
        <div><button class="btn">Speichern</button></div>
      </form></div>
    <div class="card"><div class="row"><h2 style="margin:0">Benutzer</h2><span class="spacer"></span><button class="btn small" data-new-user>＋ Benutzer anlegen</button></div>
      <div class="table-wrap"><table><thead><tr><th>Benutzer</th><th>Status</th><th>Listen</th><th>Zuletzt aktiv</th><th></th></tr></thead><tbody data-users></tbody></table></div></div>`);
  const settingsForm = main.querySelector('[data-settings]');

  async function load() {
    const [stats, settings, users] = await Promise.all([api('GET', '/admin/stats'), api('GET', '/admin/settings'), api('GET', '/admin/users')]);
    const labels = { users: 'Benutzer', lists: 'Listen', sharedLists: 'Geteilte Listen', openItems: 'Offene Artikel', items: 'Artikel gesamt', activeSessions: 'Aktive Sitzungen (30 T.)' };
    main.querySelector('[data-stats]').innerHTML = Object.entries(labels).map(([k, l]) => `<div class="stat"><div class="v">${stats[k]}</div><div class="k">${l}</div></div>`).join('');
    settingsForm.instanceName.value = settings.instanceName;
    settingsForm.registrationOpen.checked = settings.registrationOpen;
    main.querySelector('[data-users]').innerHTML = users.map((u) => `
      <tr><td><div class="member" style="padding:0">${avatar(u)}<div class="who">${esc(u.displayName)}<small>@${esc(u.username)}</small></div></div></td>
      <td>${u.isAdmin ? '<span class="pill admin">Admin</span> ' : ''}${u.disabled ? '<span class="pill off">Gesperrt</span>' : '<span class="pill">Aktiv</span>'}</td>
      <td>${u.lists}</td><td class="muted">${fmtDate(u.lastSeen)}</td>
      <td><div class="actions">
        <button class="btn secondary small" data-act="pw" data-id="${u.id}">Passwort</button>
        ${u.id !== state.me.id ? `
          <button class="btn secondary small" data-act="admin" data-id="${u.id}">${u.isAdmin ? 'Admin entziehen' : 'Zum Admin'}</button>
          <button class="btn secondary small" data-act="disable" data-id="${u.id}">${u.disabled ? 'Entsperren' : 'Sperren'}</button>
          <button class="btn danger small" data-act="delete" data-id="${u.id}">Löschen</button>` : ''}
      </div></td></tr>`).join('');
    main.querySelector('[data-users]').usersById = Object.fromEntries(users.map((u) => [u.id, u]));
  }

  settingsForm.onsubmit = async (e) => {
    e.preventDefault();
    try {
      const s = await api('PATCH', '/admin/settings', { instanceName: settingsForm.instanceName.value, registrationOpen: settingsForm.registrationOpen.checked });
      state.config = { ...state.config, ...s }; toast('Einstellungen gespeichert');
    } catch (ex) { toast(ex.message, true); }
  };

  main.querySelector('[data-new-user]').onclick = () => {
    const dlg = dialog(`<form method="dialog"><div class="dlg-body stack"><h2>Benutzer anlegen</h2>
      <label class="field"><span>Benutzername</span><input type="text" name="username" required></label>
      <label class="field"><span>Anzeigename</span><input type="text" name="displayName"></label>
      <label class="field"><span>Passwort (mind. 8 Zeichen)</span><input type="password" name="password" minlength="8" required autocomplete="new-password"></label>
      <label class="switch"><input type="checkbox" name="isAdmin"> Administrator</label><div class="error"></div></div>
      <div class="dlg-actions"><button type="button" class="btn secondary" data-close>Abbrechen</button><button class="btn">Anlegen</button></div></form>`);
    dlg.querySelector('form').onsubmit = async (e) => {
      e.preventDefault(); const f = e.target;
      try {
        await api('POST', '/admin/users', { username: f.username.value, displayName: f.displayName.value, password: f.password.value, isAdmin: f.isAdmin.checked });
        dlg.close(); toast('Benutzer angelegt'); load();
      } catch (ex) { dlg.querySelector('.error').textContent = ex.message; }
    };
  };

  main.querySelector('[data-users]').onclick = async (e) => {
    const b = e.target.closest('[data-act]'); if (!b) return;
    const u = e.currentTarget.usersById[b.dataset.id];
    try {
      if (b.dataset.act === 'pw') {
        const dlg = dialog(`<form method="dialog"><div class="dlg-body stack"><h2>Passwort für @${esc(u.username)} setzen</h2>
          <label class="field"><span>Neues Passwort (mind. 8 Zeichen)</span><input type="password" name="password" minlength="8" required autocomplete="new-password"></label>
          <p class="muted">Der Benutzer wird auf allen Geräten abgemeldet.</p><div class="error"></div></div>
          <div class="dlg-actions"><button type="button" class="btn secondary" data-close>Abbrechen</button><button class="btn">Setzen</button></div></form>`);
        dlg.querySelector('form').onsubmit = async (ev) => {
          ev.preventDefault();
          try { await api('PATCH', `/admin/users/${u.id}`, { password: ev.target.password.value }); dlg.close(); toast('Passwort gesetzt'); }
          catch (ex) { dlg.querySelector('.error').textContent = ex.message; }
        };
      } else if (b.dataset.act === 'admin') {
        await api('PATCH', `/admin/users/${u.id}`, { isAdmin: !u.isAdmin }); load();
      } else if (b.dataset.act === 'disable') {
        await api('PATCH', `/admin/users/${u.id}`, { disabled: !u.disabled }); load();
      } else if (b.dataset.act === 'delete') {
        if (await confirmDialog(`@${u.username} endgültig löschen? Eigene Listen gehen an andere Mitglieder über oder werden gelöscht.`, 'Löschen', true)) {
          await api('DELETE', `/admin/users/${u.id}`); toast('Benutzer gelöscht'); load();
        }
      }
    } catch (ex) { toast(ex.message, true); }
  };

  state.refresh = null;
  await load();
}

// ---------- router ----------
async function route() {
  const hash = location.hash || '#/';
  if (!state.token) {
    return viewAuth(hash === '#/register' && state.config.registrationOpen ? 'register' : 'login');
  }
  if (!state.me) {
    try { state.me = await api('GET', '/me'); } catch { return; }
    connectWs(); updateInvitationBadge();
  }
  let m;
  try {
    if ((m = hash.match(/^#\/list\/(\d+)/))) return await viewList(Number(m[1]));
    if (hash === '#/invitations') return await viewInvitations();
    if (hash === '#/account') return await viewAccount();
    if (hash === '#/admin') return await viewAdmin();
    if (hash === '#/login' || hash === '#/register') { location.hash = '#/'; return; }
    return await viewLists();
  } catch (e) { toast(e.message, true); }
}

window.addEventListener('hashchange', route);
(async () => {
  try { state.config = await api('GET', '/config'); } catch { /* offline */ }
  route();
})();
