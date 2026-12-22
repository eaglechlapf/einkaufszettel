import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import http from 'node:http';
import { openDatabase, setSetting } from '../src/db.js';
import { createApp } from '../src/app.js';
import { Realtime } from '../src/realtime.js';
import { createPush, parseJsonEnv } from '../src/push.js';

const { privateKey, publicKey } = crypto.generateKeyPairSync('rsa', { modulusLength: 2048 });
const account = {
  type: 'service_account', project_id: 'mein-projekt', client_email: 'push@mein-projekt.iam.gserviceaccount.com',
  private_key: privateKey.export({ type: 'pkcs8', format: 'pem' }),
};
const services = {
  project_info: { project_number: '123', project_id: 'mein-projekt' },
  client: [{ client_info: { mobilesdk_app_id: '1:123:android:abc', android_client_info: { package_name: 'net.eaglechlapf.einkaufszettel' } }, api_key: [{ current_key: 'key' }] }],
};
const quiet = { log() {}, warn() {}, error() {} };

let sent = [];
let logins = 0;
let answer = () => ({ status: 200, body: {} });
async function google(url, opts) {
  if (url === 'https://oauth2.googleapis.com/token') {
    logins++;
    const [h, p, s] = opts.body.get('assertion').split('.');
    assert.ok(crypto.verify('RSA-SHA256', Buffer.from(`${h}.${p}`), publicKey, Buffer.from(s, 'base64url')));
    return Response.json({ access_token: 'zugang', expires_in: 3600 });
  }
  assert.equal(url, 'https://fcm.googleapis.com/v1/projects/mein-projekt/messages:send');
  assert.equal(opts.headers.Authorization, 'Bearer zugang');
  const { message } = JSON.parse(opts.body);
  sent.push(message);
  const a = answer(message);
  return Response.json(a.body, { status: a.status });
}

let server, base, db, realtime;
const tokens = {};
before(async () => {
  db = openDatabase(':memory:');
  setSetting(db, 'registration_open', true);
  const push = createPush({ db, serviceAccount: JSON.stringify(account), googleServices: JSON.stringify(services), fetchImpl: google, log: quiet, debounceMs: 30 });
  realtime = new Realtime(db, push);
  server = http.createServer(createApp({ db, realtime, push, log: quiet }));
  await new Promise((r) => server.listen(0, r));
  base = `http://127.0.0.1:${server.address().port}`;
  for (const name of ['anna', 'ben', 'cleo']) {
    tokens[name] = (await api('POST', '/auth/register', { username: name, password: 'geheim123' })).body.token;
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
const settle = async () => { await new Promise((r) => setTimeout(r, 150)); const s = sent; sent = []; return s; };

test('sends one signal without any content to the members of a changed list', async () => {
  const cfg = await api('GET', '/push/config', undefined, tokens.anna);
  assert.deepEqual(cfg.body, { enabled: true, projectId: 'mein-projekt', senderId: '123', appId: '1:123:android:abc', apiKey: 'key' });
  assert.equal((await api('GET', '/push/config')).status, 401);

  const { id } = (await api('POST', '/lists', { name: 'Geheime Liste' }, tokens.anna)).body;
  const inv = (await api('POST', `/lists/${id}/invitations`, { username: 'ben' }, tokens.anna)).body;
  await api('POST', `/invitations/${inv.id}/accept`, undefined, tokens.ben);
  await settle();
  for (const name of ['anna', 'ben', 'cleo']) assert.equal((await api('PUT', '/push/device', { fid: `handy-${name}` }, tokens[name])).status, 200);

  await api('POST', `/lists/${id}/items`, { name: 'Milch' }, tokens.anna);
  await api('POST', `/lists/${id}/items`, { name: 'Brot' }, tokens.anna);
  const s = await settle();
  assert.deepEqual(s.map((m) => m.fid).sort(), ['handy-anna', 'handy-ben']);
  assert.deepEqual(s[0].data, { type: 'changed' });
  assert.doesNotMatch(JSON.stringify(s), /Milch|Brot|Geheime/);
  assert.equal(logins, 1);

  // a removed app is forgotten
  answer = (m) => (m.fid === 'handy-ben' ? { status: 404, body: { error: { details: [{ errorCode: 'UNREGISTERED' }] } } } : { status: 200, body: {} });
  await api('POST', `/lists/${id}/items`, { name: 'Käse' }, tokens.anna);
  assert.equal((await settle()).length, 2);
  await api('POST', `/lists/${id}/items`, { name: 'Rahm' }, tokens.anna);
  assert.deepEqual((await settle()).map((m) => m.fid), ['handy-anna']);

  // logging out ends the signals
  await api('POST', '/auth/logout', undefined, tokens.anna);
  await api('POST', `/lists/${id}/items`, { name: 'Eier' }, tokens.ben);
  assert.deepEqual(await settle(), []);
});

test('a phone belongs to the last login only', async () => {
  assert.equal((await api('PUT', '/push/device', { fid: 'handy-cleo' }, tokens.ben)).status, 200);
  assert.equal(db.prepare("SELECT COUNT(*) AS n FROM push_devices WHERE fid = 'handy-cleo'").get().n, 1);
  assert.equal((await api('PUT', '/push/device', { fid: 'a b' }, tokens.ben)).status, 400);
  await api('DELETE', '/push/device', undefined, tokens.ben);
  assert.equal(db.prepare('SELECT COUNT(*) AS n FROM push_devices').get().n, 0);
});

test('reads the key as pasted, with real line breaks or as Base64', () => {
  const json = JSON.stringify(account);
  assert.deepEqual(parseJsonEnv(json), account);
  assert.deepEqual(parseJsonEnv(JSON.stringify(account, null, 2).replaceAll('\\n', '\n')), account);
  assert.deepEqual(parseJsonEnv(Buffer.from(json).toString('base64')), account);
  assert.equal(parseJsonEnv(''), null);
});

test('stays off without or with unusable settings and never logs the key', () => {
  const lines = [];
  const log = { log: (l) => lines.push(l), warn: (l) => lines.push(l) };
  const make = (serviceAccount, googleServices) => createPush({ db, serviceAccount, googleServices, log });
  assert.equal(make('', '').enabled, false);
  assert.equal(lines.length, 0);
  assert.equal(make(JSON.stringify(account), '').enabled, false);
  assert.equal(make('{"private_key": geheim', JSON.stringify(services)).enabled, false);
  assert.equal(make(JSON.stringify({ ...account, private_key: 'geheim' }), JSON.stringify(services)).enabled, false);
  assert.equal(make(JSON.stringify({ ...account, project_id: 'anderes' }), JSON.stringify(services)).enabled, false);
  assert.equal(lines.length, 4);
  assert.doesNotMatch(lines.join(), /geheim/);
});

test('changes during a running send are collected for the next one', async () => {
  const own = openDatabase(':memory:');
  own.exec("INSERT INTO users (username, display_name, password_hash) VALUES ('x', 'x', 'x')");
  let running = 0;
  let most = 0;
  let count = 0;
  const slow = async (url) => {
    if (url.includes('oauth2')) return Response.json({ access_token: 'zugang' });
    most = Math.max(most, ++running);
    await new Promise((r) => setTimeout(r, 60));
    running--;
    count++;
    return Response.json({});
  };
  const push = createPush({ db: own, serviceAccount: JSON.stringify(account), googleServices: JSON.stringify(services), fetchImpl: slow, log: quiet, debounceMs: 5 });
  own.exec("INSERT INTO sessions (token_hash, user_id) VALUES ('s', 1)");
  push.register('s', 'fid-x');
  for (let i = 0; i < 10; i++) { push.notify([1]); await new Promise((r) => setTimeout(r, 15)); }
  await new Promise((r) => setTimeout(r, 250));
  assert.equal(most, 1);
  assert.ok(count >= 2 && count <= 5, `${count} Sendungen`);
});
