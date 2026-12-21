// Stellt die neueste Android-App aus den GitHub-Releases bereit.
// Der (optionale) GitHub-Token bleibt auf dem Server; die App fragt nur den eigenen Server.
import { Readable } from 'node:stream';

const CACHE_MS = 30 * 60_000;
const ERROR_CACHE_MS = 5 * 60_000;
const REPO_RE = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/;

export function createAppUpdates({ repo = process.env.APP_UPDATE_REPO, token = process.env.APP_UPDATE_TOKEN, fetchImpl = fetch, log = console } = {}) {
  repo = (repo || '').trim();
  token = (token || '').trim();
  const enabled = REPO_RE.test(repo);
  if (repo && !enabled) log.warn?.('APP_UPDATE_REPO ist ungültig (erwartet: besitzer/repo) – Update-Prüfung deaktiviert');
  let cache = { at: 0, ttl: 0, data: null };

  const headers = (accept) => ({
    Accept: accept,
    'User-Agent': 'einkaufszettel-server',
    'X-GitHub-Api-Version': '2022-11-28',
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
  });

  async function latest() {
    if (!enabled) return null;
    if (Date.now() - cache.at < cache.ttl) return cache.data;
    try {
      const r = await fetchImpl(`https://api.github.com/repos/${repo}/releases/latest`, {
        headers: headers('application/vnd.github+json'),
        signal: AbortSignal.timeout(10_000),
      });
      if (!r.ok) throw new Error(`GitHub antwortet ${r.status}`);
      const rel = await r.json();
      const asset = (rel.assets || []).find((a) => typeof a.name === 'string' && a.name.endsWith('.apk'));
      const version = String(rel.tag_name || '').replace(/^v/i, '');
      const data = asset && /^\d+(\.\d+)*$/.test(version)
        ? {
            version,
            notes: String(rel.body || '').slice(0, 4000),
            publishedAt: rel.published_at || null,
            size: Number(asset.size) || 0,
            assetId: Number(asset.id),
          }
        : null;
      cache = { at: Date.now(), ttl: CACHE_MS, data };
    } catch (e) {
      log.warn?.(`Update-Prüfung fehlgeschlagen: ${e.message}`);
      // alten Stand weiterverwenden, aber bald erneut versuchen
      cache = { at: Date.now(), ttl: ERROR_CACHE_MS, data: cache.data };
    }
    return cache.data;
  }

  async function info() {
    const d = await latest();
    if (!d) return { enabled, available: false };
    return { enabled, available: true, version: d.version, notes: d.notes, publishedAt: d.publishedAt, size: d.size };
  }

  /** Leitet die APK-Datei an den Client weiter. */
  async function download(res) {
    const d = await latest();
    if (!d) return false;
    const r = await fetchImpl(`https://api.github.com/repos/${repo}/releases/assets/${d.assetId}`, {
      headers: headers('application/octet-stream'),
      redirect: 'follow',
      signal: AbortSignal.timeout(120_000),
    });
    if (!r.ok || !r.body) throw new Error(`Download fehlgeschlagen (${r.status})`);
    res.setHeader('Content-Type', 'application/vnd.android.package-archive');
    res.setHeader('Content-Disposition', `attachment; filename="einkaufszettel-${d.version}.apk"`);
    res.setHeader('Cache-Control', 'no-store');
    const len = r.headers.get('content-length');
    if (len) res.setHeader('Content-Length', len);
    await new Promise((resolve, reject) => {
      Readable.fromWeb(r.body).on('error', reject).pipe(res).on('finish', resolve).on('error', reject);
    });
    return true;
  }

  return { enabled, info, download };
}
