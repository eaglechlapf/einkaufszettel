import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import net from 'node:net';
import { once } from 'node:events';
import { WebSocket } from 'ws';
import { openDatabase, setSetting } from '../src/db.js';
import { createApp } from '../src/app.js';
import { Realtime } from '../src/realtime.js';

let server, base, port, db, realtime;
const tokens = {};
const ids = {};

before(async () => {
  db = openDatabase(':memory:');
  setSetting(db, 'registration_open', true);
  realtime = new Realtime(db);
  server = http.createServer(createApp({ db, realtime, log: { error() {} } }));
  realtime.attach(server);
  await new Promise((r) => server.listen(0, r));
  port = server.address().port;
  base = `http://127.0.0.1:${port}`;
  for (const name of ['anna', 'ben', 'carl']) {
    const r = await api('POST', '/auth/register', { username: name, password: 'geheim123' });
    tokens[name] = r.body.token;
    ids[name] = r.body.user.id;
  }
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

async function openSocket(token) {
  const ws = new WebSocket(`ws://127.0.0.1:${port}/api/ws`, ['einkaufszettel', token]);
  await once(ws, 'open');
  return ws;
}
const closeCode = (ws) => once(ws, 'close').then(([code]) => code);
const healthy = async () => (await fetch(base + '/api/health')).status === 200;

test('upgrade request with an invalid path does not stop the server', { timeout: 10_000 }, async () => {
  for (const path of ['//', '//[/../api/ws', 'http://[', '*']) {
    const socket = net.connect(port, '127.0.0.1');
    await once(socket, 'connect');
    socket.on('error', () => {});
    socket.end(`GET ${path} HTTP/1.1\r\nHost: x\r\nConnection: Upgrade\r\nUpgrade: websocket\r\n\r\n`);
    await once(socket, 'close');
    assert.ok(await healthy(), `server still answers after "${path}"`);
  }
});

test('oversized websocket message only closes that connection', { timeout: 10_000 }, async () => {
  const ws = await openSocket(tokens.anna);
  ws.on('error', () => {});
  ws.send('x'.repeat(5000));
  assert.equal(await closeCode(ws), 1009);
  assert.ok(await healthy());
});

test('at most 10 live connections per user', { timeout: 10_000 }, async () => {
  const open = [];
  for (let i = 0; i < 10; i++) open.push(await openSocket(tokens.carl));
  const extra = new WebSocket(`ws://127.0.0.1:${port}/api/ws`, ['einkaufszettel', tokens.carl]);
  const [err] = await once(extra, 'error');
  assert.match(String(err.message), /429/);
  // other users are not affected, and a slot is free again after a connection closes
  (await openSocket(tokens.ben)).close();
  open[0].close();
  await once(open[0], 'close');
  open.push(await openSocket(tokens.carl));
  for (const ws of open) ws.close();
});

test('logout and password change close the live connections of the ended sessions', { timeout: 10_000 }, async () => {
  const second = (await api('POST', '/auth/login', { username: 'ben', password: 'geheim123' })).body.token;
  const third = (await api('POST', '/auth/login', { username: 'ben', password: 'geheim123' })).body.token;
  const own = await openSocket(tokens.ben);
  const other = await openSocket(second);
  const loggedOut = await openSocket(third);

  let closed = closeCode(loggedOut);
  assert.equal((await api('POST', '/auth/logout', null, third)).status, 200);
  assert.equal(await closed, 4001);

  closed = closeCode(other);
  assert.equal((await api('PATCH', '/me', { currentPassword: 'geheim123', newPassword: 'neuesPasswort' }, tokens.ben)).status, 200);
  assert.equal(await closed, 4001);
  assert.equal(own.readyState, WebSocket.OPEN);
  own.close();
});

test('wrong current password locks further attempts for this account', { timeout: 10_000 }, async () => {
  for (let i = 0; i < 10; i++) {
    assert.equal((await api('PATCH', '/me', { currentPassword: `falsch${i}`, newPassword: 'irgendwas123' }, tokens.carl)).status, 400);
  }
  assert.equal((await api('PATCH', '/me', { currentPassword: 'falsch', newPassword: 'irgendwas123' }, tokens.carl)).status, 429);
  // the lock also covers the right password and account deletion, but not other accounts
  assert.equal((await api('PATCH', '/me', { currentPassword: 'geheim123', newPassword: 'irgendwas123' }, tokens.carl)).status, 429);
  assert.equal((await api('DELETE', '/me', { password: 'geheim123' }, tokens.carl)).status, 429);
  assert.equal((await api('PATCH', '/me', { currentPassword: 'falsch', newPassword: 'irgendwas123' }, tokens.anna)).status, 400);
  assert.equal((await api('POST', '/auth/login', { username: 'carl', password: 'geheim123' })).status, 200);
});

test('invitations sent by a removed member are withdrawn', { timeout: 10_000 }, async () => {
  const listId = (await api('POST', '/lists', { name: 'WG' }, tokens.anna)).body.id;
  await api('POST', `/lists/${listId}/invitations`, { username: 'ben' }, tokens.anna);
  let inv = (await api('GET', '/invitations', null, tokens.ben)).body[0];
  await api('POST', `/invitations/${inv.id}/accept`, null, tokens.ben);
  assert.equal((await api('POST', `/lists/${listId}/invitations`, { username: 'carl' }, tokens.ben)).status, 201);
  inv = (await api('GET', '/invitations', null, tokens.carl)).body[0];

  const ws = await openSocket(tokens.carl);
  const events = [];
  ws.on('message', (d) => events.push(JSON.parse(String(d)).type));
  assert.equal((await api('DELETE', `/lists/${listId}/members/${ids.ben}`, null, tokens.anna)).status, 200);
  await new Promise((r) => setTimeout(r, 50));
  ws.close();

  assert.ok(events.includes('invitations'));
  assert.deepEqual((await api('GET', `/lists/${listId}/invitations`, null, tokens.anna)).body, []);
  assert.equal((await api('POST', `/invitations/${inv.id}/accept`, null, tokens.carl)).status, 404);
  // invitations sent by remaining members stay
  assert.equal((await api('POST', `/lists/${listId}/invitations`, { username: 'carl' }, tokens.anna)).status, 201);
  assert.equal((await api('GET', '/invitations', null, tokens.carl)).body.length, 1);
});

test('path with broken percent-encoding is a client error', { timeout: 10_000 }, async () => {
  const r = await api('GET', '/lists/%E0%A4%A', null, tokens.anna);
  assert.equal(r.status, 400);
  assert.ok(r.body.error);
});
