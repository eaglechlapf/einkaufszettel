import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import { openDatabase } from '../src/db.js';
import { createApp } from '../src/app.js';

let server, base;
before(async () => {
  server = http.createServer(createApp({ db: openDatabase(':memory:'), log: { error() {} } }));
  await new Promise((r) => server.listen(0, r));
  base = `http://127.0.0.1:${server.address().port}`;
});
after(() => server.close());

async function api(method, path, body, token) {
  const res = await fetch(base + '/api' + path, {
    method,
    headers: { 'content-type': 'application/json', ...(token ? { authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
  return { status: res.status, body: await res.json() };
}

test('registration is closed by default once the first account exists', { timeout: 30_000 }, async () => {
  // a fresh instance lets the first user in, who becomes admin
  assert.equal((await api('GET', '/config')).body.registrationOpen, true);
  let r = await api('POST', '/auth/register', { username: 'anna', password: 'geheim123' });
  assert.equal(r.status, 201);
  assert.equal(r.body.user.isAdmin, true);
  const admin = r.body.token;

  assert.equal((await api('GET', '/config')).body.registrationOpen, false);
  assert.equal((await api('GET', '/admin/settings', null, admin)).body.registrationOpen, false);
  assert.equal((await api('POST', '/auth/register', { username: 'ben', password: 'geheim123' })).status, 403);

  // the admin can still create accounts, or open registration
  assert.equal((await api('POST', '/admin/users', { username: 'ben', password: 'geheim123' }, admin)).status, 201);
  assert.equal((await api('PATCH', '/admin/settings', { registrationOpen: true }, admin)).body.registrationOpen, true);
  r = await api('POST', '/auth/register', { username: 'carl', password: 'geheim123' });
  assert.equal(r.status, 201);
  assert.equal(r.body.user.isAdmin, false);
});
