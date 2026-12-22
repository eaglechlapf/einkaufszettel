import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { once } from 'node:events';
import { fileURLToPath } from 'node:url';
import { WebSocket } from 'ws';
import express from 'express';
import { openDatabase, setSetting } from '../src/db.js';
import { Realtime } from '../src/realtime.js';
import { LoginLimiter, clientKey, hashPassword, verifyPassword, needsRehash, trustedProxies } from '../src/auth.js';

// like the compose file: every private address may be a proxy
process.env.TRUST_PROXY = 'loopback, uniquelocal';
const { createApp } = await import('../src/app.js');

let server, base, port, db, realtime;
const auditLines = [];
const tokens = {};
const ids = {};

before(async () => {
  db = openDatabase(':memory:');
  setSetting(db, 'registration_open', true);
  realtime = new Realtime(db);
  server = http.createServer(createApp({ db, realtime, log: { error() {}, info: (line) => auditLines.push(line) } }));
  realtime.attach(server);
  await new Promise((r) => server.listen(0, r));
  port = server.address().port;
  base = `http://127.0.0.1:${port}`;
  for (const name of ['anna', 'ben']) {
    const r = await api('POST', '/auth/register', { username: name, password: 'geheim123', client: 'Test' });
    tokens[name] = r.body.token;
    ids[name] = r.body.user.id;
  }
});
after(() => { realtime.close(); server.close(); });

async function api(method, path, body, token, headers = {}) {
  const res = await fetch(base + '/api' + path, {
    method,
    headers: { 'content-type': 'application/json', ...(token ? { authorization: `Bearer ${token}` } : {}), ...headers },
    body: body ? JSON.stringify(body) : undefined,
  });
  return { status: res.status, body: await res.json() };
}
const login = (username, password, forwardedFor) =>
  api('POST', '/auth/login', { username, password }, null, forwardedFor ? { 'x-forwarded-for': forwardedFor } : {});

test('only the last X-Forwarded-For entry counts, made-up entries do not reset the lockout', { timeout: 30_000 }, async () => {
  // the proxy appends the real client address; whatever the client put in front is ignored
  for (let i = 0; i < 10; i++) {
    assert.equal((await login('niemand', 'falsch', `203.0.113.${i}, 192.168.1.50`)).status, 401);
  }
  assert.equal((await login('niemand', 'falsch', '203.0.113.99, 192.168.1.50')).status, 429);
  // a different real client is not affected
  assert.equal((await login('niemand', 'falsch', '203.0.113.99, 192.168.1.51')).status, 401);
});

test('IPv6 clients are counted per /64 network', { timeout: 30_000 }, async () => {
  for (let i = 0; i < 10; i++) {
    assert.equal((await login('keiner', 'falsch', `2001:db8:1:2::${i + 1}`)).status, 401);
  }
  assert.equal((await login('keiner', 'falsch', '2001:db8:1:2:aaaa:bbbb:cccc:dddd')).status, 429);
  assert.equal((await login('keiner', 'falsch', '2001:db8:1:3::1')).status, 401);

  assert.equal(clientKey('2001:db8:1:2:3:4:5:6'), '2001:db8:1:2::/64');
  assert.equal(clientKey('2001:DB8:1:2::9'), '2001:db8:1:2::/64');
  assert.equal(clientKey('2001:db8::1'), '2001:db8:0:0::/64');
  assert.equal(clientKey('::ffff:203.0.113.5'), '203.0.113.5');
  assert.equal(clientKey('203.0.113.5'), '203.0.113.5');
});

test('a username is locked after 50 failures, whatever addresses they come from', () => {
  const limiter = new LoginLimiter();
  for (let i = 0; i < 49; i++) limiter.fail(`198.51.100.${i}`, 'Anna');
  assert.equal(limiter.isBlocked('192.0.2.1', 'anna'), false);
  limiter.fail('198.51.100.200', 'anna');
  assert.equal(limiter.isBlocked('192.0.2.1', 'ANNA'), true);
  assert.equal(limiter.isBlocked('192.0.2.1', 'ben'), false);
  // a successful login from one address does not lift the lock for everybody else
  limiter.reset('198.51.100.1', 'anna');
  assert.equal(limiter.isBlocked('192.0.2.1', 'anna'), true);
});

test('passwords: old hashes still work and are renewed at login', { timeout: 30_000 }, async () => {
  const salt = crypto.randomBytes(16);
  const legacy = `scrypt$${salt.toString('base64')}$${crypto.scryptSync('altesPasswort', salt, 64, { N: 16384, r: 8, p: 1 }).toString('base64')}`;
  db.prepare('INSERT INTO users (username, display_name, password_hash) VALUES (?, ?, ?)').run('oldie', 'Oldie', legacy);
  assert.equal(needsRehash(legacy), true);
  assert.equal((await login('oldie', 'falsch', '192.0.2.10')).status, 401);
  assert.equal((await login('oldie', 'altesPasswort', '192.0.2.10')).status, 200);
  const renewed = db.prepare('SELECT password_hash FROM users WHERE username = ?').get('oldie').password_hash;
  assert.match(renewed, /^scrypt\$16384\$8\$5\$/);
  assert.equal(needsRehash(renewed), false);
  assert.equal((await login('oldie', 'altesPasswort', '192.0.2.10')).status, 200);

  // hashes from the database never make us do more work than our own settings
  assert.equal(await verifyPassword('x', 'scrypt$1048576$8$1$AAAA$AAAA'), false);
  assert.equal(await verifyPassword('x', 'kein-hash'), false);
  assert.equal(await verifyPassword('geheim123', await hashPassword('geheim123')), true);
});

test('weak passwords are refused', { timeout: 30_000 }, async () => {
  const register = (username, password) => api('POST', '/auth/register', { username, password }, null, { 'x-forwarded-for': '192.0.2.20' });
  assert.equal((await register('carla', 'passwort123')).status, 400);
  assert.equal((await register('carla', '11111111')).status, 400);
  assert.equal((await register('carlacarla', 'CarlaCarla')).status, 400);
  assert.equal((await api('PATCH', '/me', { currentPassword: 'geheim123', newPassword: 'qwertz123' }, tokens.ben)).status, 400);
  assert.equal((await api('POST', '/admin/users', { username: 'dora', password: '12345678' }, tokens.anna)).status, 400);
  assert.equal((await register('carla', 'Rüebli-Gipfeli-7')).status, 201);
});

test('admin change is applied completely or not at all', { timeout: 30_000 }, async () => {
  const r = await api('PATCH', `/admin/users/${ids.ben}`, { isAdmin: true, displayName: 'Chef', password: 'kurz' }, tokens.anna);
  assert.equal(r.status, 400);
  const ben = (await api('GET', '/admin/users', null, tokens.anna)).body.find((u) => u.id === ids.ben);
  assert.equal(ben.isAdmin, false);
  assert.equal(ben.displayName, 'ben');
  assert.equal((await api('GET', '/me', null, tokens.ben)).status, 200);
});

test('sessions can be listed and ended one by one or all at once', { timeout: 30_000 }, async () => {
  const second = (await api('POST', '/auth/login', { username: 'ben', password: 'geheim123', client: 'Handy' })).body.token;
  const third = (await api('POST', '/auth/login', { username: 'ben', password: 'geheim123', client: 'Tablet' })).body.token;
  let list = (await api('GET', '/sessions', null, tokens.ben)).body;
  assert.equal(list.length, 3);
  assert.deepEqual(list.filter((s) => s.current).map((s) => s.client), ['Test']);
  assert.ok(list.every((s) => !('token' in s) && !('tokenHash' in s) && !('token_hash' in s)));

  // somebody else cannot end the session
  const handy = list.find((s) => s.client === 'Handy');
  assert.equal((await api('DELETE', `/sessions/${handy.id}`, null, tokens.anna)).status, 404);
  assert.equal((await api('GET', '/me', null, second)).status, 200);

  const ws = new WebSocket(`ws://127.0.0.1:${port}/api/ws`, ['einkaufszettel', second]);
  await once(ws, 'open');
  const closed = once(ws, 'close').then(([code]) => code);
  assert.equal((await api('DELETE', `/sessions/${handy.id}`, null, tokens.ben)).status, 200);
  assert.equal(await closed, 4001);
  assert.equal((await api('GET', '/me', null, second)).status, 401);

  const r = await api('DELETE', '/sessions/others', null, tokens.ben);
  assert.equal(r.body.ended, 1);
  assert.equal((await api('GET', '/me', null, third)).status, 401);
  list = (await api('GET', '/sessions', null, tokens.ben)).body;
  assert.equal(list.length, 1);
  assert.equal(list[0].current, true);
});

test('a session ends one year after the login even when it is used', async () => {
  const token = (await api('POST', '/auth/login', { username: 'anna', password: 'geheim123', client: 'Alt' })).body.token;
  assert.equal((await api('GET', '/me', null, token)).status, 200);
  db.prepare("UPDATE sessions SET created_at = strftime('%Y-%m-%dT%H:%M:%fZ','now','-366 days') WHERE client = 'Alt'").run();
  assert.equal((await api('GET', '/me', null, token)).status, 401);
  assert.equal((await api('GET', '/me', null, tokens.anna)).status, 200);
});

test('failed logins and admin actions are written to the log', async () => {
  await login('anna', 'ganz falsch', '192.0.2.30');
  await api('PATCH', '/admin/settings', { registrationOpen: true }, tokens.anna);
  assert.ok(auditLines.some((l) => l.startsWith('[audit] login-failed') && l.includes('ip="192.0.2.30"') && l.includes('user="anna"')));
  assert.ok(auditLines.some((l) => l.startsWith('[audit] admin-settings-changed') && l.includes('by="anna"')));
  // user input cannot forge extra log lines
  await login('x\n[audit] fake', 'falsch', '192.0.2.31');
  assert.ok(auditLines.every((l) => !l.includes('\n')));
});

test('ADMIN_USERNAME creates a new admin but never promotes an existing account', { timeout: 30_000 }, async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'einkaufszettel-'));
  const file = path.join(dir, 'test.db');
  const seed = openDatabase(file);
  seed.prepare('INSERT INTO users (username, display_name, password_hash) VALUES (?, ?, ?)').run('Chef', 'Chef', await hashPassword('fremdesPasswort'));
  seed.close();

  const start = async (username) => {
    const child = spawn(process.execPath, ['--disable-warning=ExperimentalWarning', fileURLToPath(new URL('../src/index.js', import.meta.url))], {
      env: { ...process.env, PORT: '0', DB_PATH: file, ADMIN_USERNAME: username, ADMIN_PASSWORD: 'ein-langes-passwort', APP_UPDATE_REPO: '' },
    });
    let out = '';
    child.stdout.on('data', (d) => { out += d; });
    child.stderr.on('data', (d) => { out += d; });
    while (!out.includes('läuft auf Port')) {
      if (child.exitCode !== null) throw new Error(`server exited: ${out}`);
      await new Promise((r) => setTimeout(r, 50));
    }
    child.kill();
    await once(child, 'exit');
    return out;
  };

  const out = await start('chef');
  assert.match(out, /NICHT automatisch befördert/);
  await start('wirklich-admin');
  const check = openDatabase(file);
  const users = Object.fromEntries(check.prepare('SELECT username, is_admin FROM users').all().map((u) => [u.username, u.is_admin]));
  check.close();
  fs.rmSync(dir, { recursive: true, force: true });
  assert.deepEqual(users, { Chef: 0, 'wirklich-admin': 1 });
});

test('a login with the old password does not survive a password change', { timeout: 60_000 }, async () => {
  const { body } = await api('POST', '/auth/register', { username: 'wechsel', password: 'altes-Wort-1' });
  let current = 'altes-Wort-1';
  for (const next of ['neues-Wort-2', 'neues-Wort-3']) {
    const change = api('PATCH', '/me', { currentPassword: current, newPassword: next }, body.token);
    const logins = [];
    for (let i = 0; i < 6; i++) {
      logins.push(login('wechsel', current, `198.51.100.${i + 1}`));
      await new Promise((r) => setTimeout(r, 40));
    }
    assert.equal((await change).status, 200);
    for (const r of await Promise.all(logins)) {
      if (r.status === 200) assert.equal((await api('GET', '/me', null, r.body.token)).status, 401);
    }
    assert.equal((await api('GET', '/me', null, body.token)).status, 200);
    current = next;
  }
  assert.equal((await login('wechsel', current, '198.51.100.99')).status, 200);
});

test('a password reset by an admin is not undone by a change that was already running', { timeout: 30_000 }, async () => {
  const { body } = await api('POST', '/auth/register', { username: 'reset', password: 'altes-Wort-1' });
  const change = api('PATCH', '/me', { currentPassword: 'altes-Wort-1', newPassword: 'vom-Angreifer-2' }, body.token);
  await new Promise((r) => setTimeout(r, 20));
  const renewed = await hashPassword('vom-Admin-gesetzt-3');
  db.prepare('UPDATE users SET password_hash = ? WHERE id = ?').run(renewed, body.user.id);
  db.prepare('DELETE FROM sessions WHERE user_id = ?').run(body.user.id);
  assert.equal((await change).status, 401);
  assert.equal(db.prepare('SELECT password_hash AS h FROM users WHERE id = ?').get(body.user.id).h, renewed);
});

test('wrong passwords sent at the same time do not slip past the lockout', { timeout: 30_000 }, async () => {
  const { body } = await api('POST', '/auth/register', { username: 'parallel', password: 'geheim123' });
  const count = (rs, status) => rs.filter((r) => r.status === status).length;
  const changes = await Promise.all(Array.from({ length: 25 }, (_, i) =>
    api('PATCH', '/me', { currentPassword: `falsch${i}`, newPassword: 'irgendwas123' }, body.token)));
  assert.deepEqual([count(changes, 400), count(changes, 429)], [10, 15]);
  const logins = await Promise.all(Array.from({ length: 25 }, (_, i) => login('parallel', `falsch${i}`, '203.0.113.77')));
  assert.deepEqual([count(logins, 401), count(logins, 429)], [10, 15]);
});

test('right passwords do not count towards the lockout', () => {
  const l = new LoginLimiter();
  for (let i = 0; i < 100; i++) { l.fail('1.2.3.4', 'anna'); l.undo('1.2.3.4', 'anna'); }
  assert.equal(l.isBlocked('1.2.3.4', 'anna'), false);
  assert.equal(l.attempts.size, 0);
  clearInterval(l.timer);
});

test('a further login ends the session that was unused for longest', { timeout: 30_000 }, async () => {
  const { body } = await api('POST', '/auth/register', { username: 'viele', password: 'geheim123' });
  const add = db.prepare('INSERT INTO sessions (token_hash, user_id, last_used_at) VALUES (?, ?, ?)');
  for (let i = 0; i < 25; i++) add.run(`s${i}`, body.user.id, `2026-01-01T00:00:${String(i).padStart(2, '0')}.000Z`);
  const r = await login('viele', 'geheim123', '203.0.113.90');
  assert.equal(r.status, 200);
  const left = db.prepare('SELECT token_hash AS h FROM sessions WHERE user_id = ?').all(body.user.id).map((s) => s.h);
  assert.equal(left.length, 20);
  assert.ok(!left.includes('s0') && left.includes('s24'));
  assert.equal((await api('GET', '/me', null, body.token)).status, 200);
});

test('a device name that is not text is ignored', { timeout: 30_000 }, async () => {
  const r = await api('POST', '/auth/login', { username: 'ben', password: 'geheim123', client: { toString: null } }, null, { 'x-forwarded-for': '203.0.113.91' });
  assert.equal(r.status, 200);
});

test('TRUST_PROXY=docker trusts the own container networks, not the home network', () => {
  const interfaces = {
    lo: [{ address: '127.0.0.1', cidr: '127.0.0.1/8', internal: true }],
    eth0: [{ address: '172.18.0.5', cidr: '172.18.0.5/16', internal: false }],
  };
  const trust = express().set('trust proxy', trustedProxies('loopback, docker', interfaces)).get('trust proxy fn');
  const trusted = (a) => trust(a, 0);
  assert.ok(trusted('127.0.0.1') && trusted('172.18.0.1') && trusted('::ffff:172.18.0.9'));
  assert.ok(!trusted('192.168.1.20') && !trusted('10.0.0.5') && !trusted('172.19.0.1') && !trusted('203.0.113.1'));
  assert.deepEqual(trustedProxies(undefined), ['loopback']);
  assert.equal(trustedProxies('true'), true);
});
