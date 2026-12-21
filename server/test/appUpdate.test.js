import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createAppUpdates } from '../src/appUpdate.js';

const quiet = { warn() {} };

function fakeGitHub(calls) {
  return async (url, opts) => {
    calls.push({ url, opts });
    if (url.endsWith('/releases/latest')) {
      return new Response(JSON.stringify({
        tag_name: 'v1.2.0', body: 'Neu: Update-Hinweis', published_at: '2026-12-21T07:00:00Z',
        assets: [{ id: 42, name: 'einkaufszettel.apk', size: 1234 }],
      }), { status: 200 });
    }
    if (url.endsWith('/releases/assets/42')) return new Response('APKDATA', { status: 200, headers: { 'content-length': '7' } });
    return new Response('nope', { status: 404 });
  };
}

test('reads latest release with token and caches it', async () => {
  const calls = [];
  const u = createAppUpdates({ repo: 'me/repo', token: 'secret', fetchImpl: fakeGitHub(calls), log: quiet });
  const info = await u.info();
  assert.deepEqual(info, { enabled: true, available: true, version: '1.2.0', notes: 'Neu: Update-Hinweis', publishedAt: '2026-12-21T07:00:00Z', size: 1234 });
  assert.equal(calls[0].opts.headers.Authorization, 'Bearer secret');
  await u.info();
  assert.equal(calls.length, 1, 'second call served from cache');
});

test('rejects invalid repo names and survives GitHub errors', async () => {
  assert.equal(createAppUpdates({ repo: '../../etc', log: quiet }).enabled, false);
  const u = createAppUpdates({ repo: 'me/repo', fetchImpl: async () => new Response('', { status: 500 }), log: quiet });
  assert.deepEqual(await u.info(), { enabled: true, available: false });
});

test('streams the apk', async () => {
  const u = createAppUpdates({ repo: 'me/repo', token: 't', fetchImpl: fakeGitHub([]), log: quiet });
  const { PassThrough } = await import('node:stream');
  const res = new PassThrough();
  const headers = {};
  res.setHeader = (k, v) => { headers[k] = v; };
  const chunks = [];
  res.on('data', (c) => chunks.push(c));
  assert.equal(await u.download(res), true);
  assert.equal(Buffer.concat(chunks).toString(), 'APKDATA');
  assert.equal(headers['Content-Type'], 'application/vnd.android.package-archive');
});
