import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import { WebSocket } from 'ws';
import { openDatabase, setSetting } from '../src/db.js';
import { createApp } from '../src/app.js';
import { Realtime } from '../src/realtime.js';

let server, base, db, realtime;
before(async () => {
  db = openDatabase(':memory:');
  setSetting(db, 'registration_open', true);
  realtime = new Realtime(db);
  server = http.createServer(createApp({ db, realtime, log: { error() {} } }));
  realtime.attach(server);
  await new Promise((r) => server.listen(0, r));
  base = `http://127.0.0.1:${server.address().port}`;
});
after(() => { realtime.close(); server.close(); });

async function api(method, path, body, token) {
  const res = await fetch(base + '/api' + path, {
    method,
    headers: { 'content-type': 'application/json', ...(token ? { authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
  return { status: res.status, body: await res.json() };
}

const tokens = {};

test('first user becomes admin, second does not', async () => {
  let r = await api('POST', '/auth/register', { username: 'anna', password: 'geheim123', displayName: 'Anna' });
  assert.equal(r.status, 201);
  assert.equal(r.body.user.isAdmin, true);
  tokens.anna = r.body.token;
  r = await api('POST', '/auth/register', { username: 'ben', password: 'geheim123' });
  assert.equal(r.body.user.isAdmin, false);
  tokens.ben = r.body.token;
  r = await api('POST', '/auth/register', { username: 'BEN', password: 'geheim123' });
  assert.equal(r.status, 409);
});

test('login works and rejects wrong password', async () => {
  assert.equal((await api('POST', '/auth/login', { username: 'anna', password: 'falsch!!' })).status, 401);
  const r = await api('POST', '/auth/login', { username: 'Anna', password: 'geheim123' });
  assert.equal(r.status, 200);
  assert.ok(r.body.token);
});

test('requires auth', async () => {
  assert.equal((await api('GET', '/lists')).status, 401);
});

test('lists, items, sharing and live updates', async () => {
  let r = await api('POST', '/lists', { name: 'Wocheneinkauf' }, tokens.anna);
  assert.equal(r.status, 201);
  const listId = r.body.id;

  r = await api('POST', `/lists/${listId}/items`, { name: 'Milch', spec: '2 Liter' }, tokens.anna);
  assert.equal(r.status, 201);
  const milk = r.body;
  // duplicate reactivates instead of duplicating
  await api('PATCH', `/items/${milk.id}`, { checked: true }, tokens.anna);
  r = await api('POST', `/lists/${listId}/items`, { name: 'milch' }, tokens.anna);
  assert.equal(r.status, 200);
  assert.equal(r.body.id, milk.id);
  assert.equal(r.body.checked, false);

  // ben cannot see it yet
  assert.equal((await api('GET', `/lists/${listId}`, null, tokens.ben)).status, 404);

  // ben connects websocket
  const ws = new WebSocket(`${base.replace('http', 'ws')}/api/ws`, ['einkaufszettel', tokens.ben]);
  const events = [];
  await new Promise((res) => ws.on('open', res));
  ws.on('message', (d) => events.push(JSON.parse(d)));

  // invite
  r = await api('POST', `/lists/${listId}/invitations`, { username: 'ben' }, tokens.anna);
  assert.equal(r.status, 201);
  assert.equal((await api('POST', `/lists/${listId}/invitations`, { username: 'ben' }, tokens.anna)).status, 409);
  assert.equal((await api('POST', `/lists/${listId}/invitations`, { username: 'niemand' }, tokens.anna)).status, 404);

  r = await api('GET', '/invitations', null, tokens.ben);
  assert.equal(r.body.length, 1);
  assert.equal(r.body[0].list.name, 'Wocheneinkauf');
  r = await api('POST', `/invitations/${r.body[0].id}/accept`, null, tokens.ben);
  assert.equal(r.status, 200);
  assert.equal(r.body.members.length, 2);

  // ben adds an item, anna's list shows it
  await api('POST', `/lists/${listId}/items`, { name: 'Brot' }, tokens.ben);
  r = await api('GET', `/lists/${listId}`, null, tokens.anna);
  assert.deepEqual(r.body.items.map((i) => i.name), ['Milch', 'Brot']);
  assert.equal(r.body.openCount, 2);

  await new Promise((res) => setTimeout(res, 50));
  assert.ok(events.some((e) => e.type === 'invitations'));
  assert.ok(events.some((e) => e.type === 'list' && e.listId === listId));
  ws.close();

  // ben cannot delete, owner can't be removed by ben
  assert.equal((await api('DELETE', `/lists/${listId}`, null, tokens.ben)).status, 403);

  // owner leaves -> ownership moves to ben
  r = await api('POST', `/lists/${listId}/leave`, null, tokens.anna);
  assert.equal(r.body.deleted, false);
  r = await api('GET', `/lists/${listId}`, null, tokens.ben);
  assert.equal(r.body.isOwner, true);
  assert.equal(r.body.members.length, 1);
});

test('admin endpoints', async () => {
  assert.equal((await api('GET', '/admin/users', null, tokens.ben)).status, 403);
  let r = await api('GET', '/admin/users', null, tokens.anna);
  assert.equal(r.body.length, 2);
  r = await api('PATCH', '/admin/settings', { registrationOpen: false }, tokens.anna);
  assert.equal(r.body.registrationOpen, false);
  assert.equal((await api('POST', '/auth/register', { username: 'carl', password: 'geheim123' })).status, 403);
  r = await api('POST', '/admin/users', { username: 'carl', password: 'geheim123' }, tokens.anna);
  assert.equal(r.status, 201);
  const carlId = r.body.id;
  // last admin protection
  const anna = (await api('GET', '/me', null, tokens.anna)).body;
  assert.equal((await api('PATCH', `/admin/users/${anna.id}`, { isAdmin: false }, tokens.anna)).status, 400);
  // disable carl -> cannot log in
  await api('PATCH', `/admin/users/${carlId}`, { disabled: true }, tokens.anna);
  assert.equal((await api('POST', '/auth/login', { username: 'carl', password: 'geheim123' })).status, 403);
  assert.equal((await api('DELETE', `/admin/users/${carlId}`, null, tokens.anna)).status, 200);
  r = await api('GET', '/admin/stats', null, tokens.anna);
  assert.equal(r.body.users, 2);
});

test('password change logs out other sessions', async () => {
  const other = (await api('POST', '/auth/login', { username: 'ben', password: 'geheim123' })).body.token;
  let r = await api('PATCH', '/me', { currentPassword: 'geheim123', newPassword: 'neuesPasswort' }, tokens.ben);
  assert.equal(r.status, 200);
  assert.equal((await api('GET', '/me', null, other)).status, 401);
  assert.equal((await api('GET', '/me', null, tokens.ben)).status, 200);
});

test('security headers and unknown websocket token', async () => {
  const res = await fetch(base + '/');
  assert.match(res.headers.get('content-security-policy'), /frame-ancestors 'none'/);
  assert.equal(res.headers.get('x-content-type-options'), 'nosniff');
  const ws = new WebSocket(`${base.replace('http', 'ws')}/api/ws`, ['einkaufszettel', 'falsch']);
  const err = await new Promise((r) => ws.on('error', r));
  assert.match(String(err.message), /401/);
});

test('app update endpoint needs auth and is off without config', async () => {
  assert.equal((await api('GET', '/app/latest')).status, 401);
  const r = await api('GET', '/app/latest', null, tokens.anna);
  assert.equal(r.status, 200);
  assert.deepEqual(r.body, { enabled: false, available: false });
  assert.equal((await api('GET', '/app/download', null, tokens.anna)).status, 404);
});
