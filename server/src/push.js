// Push über Firebase Cloud Messaging: weckt das Home-Screen-Widget, wenn sich eine Liste ändert.
// Google bekommt nur das Signal "etwas hat sich geändert", die Inhalte holt die App vom eigenen Server.
import crypto from 'node:crypto';

const PACKAGE_NAME = 'net.eaglechlapf.einkaufszettel';
const TOKEN_URL = 'https://oauth2.googleapis.com/token';
const SCOPE = 'https://www.googleapis.com/auth/firebase.messaging';
// Mehrere Änderungen kurz nacheinander ergeben ein einziges Signal
const DEBOUNCE_MS = 1000;
// Länger muss Google ein Signal nicht aufbewahren, die App fragt zusätzlich selbst regelmässig nach
const TTL = '3600s';
const MAX_PARALLEL = 10;

/** Liest JSON aus einer Umgebungsvariable: direkt eingefügt oder Base64-kodiert. */
export function parseJsonEnv(value) {
  let text = String(value || '').trim();
  if (!text) return null;
  if (!text.startsWith('{')) text = Buffer.from(text, 'base64').toString('utf8').trim();
  try {
    return JSON.parse(text);
  } catch {
    // Manche Werkzeuge machen aus dem "\n" im privaten Schlüssel echte Zeilenumbrüche
    return JSON.parse(text.replace(/"[^"]*"/g, (s) => s.replace(/\r?\n/g, '\\n')));
  }
}

function readServiceAccount(value) {
  const json = parseJsonEnv(value);
  if (!json) return null;
  if (typeof json.client_email !== 'string' || typeof json.private_key !== 'string' || !/^[a-z0-9:.-]+$/i.test(json.project_id || '')) {
    throw new Error('FCM_SERVICE_ACCOUNT ist kein Dienstkonto-Schlüssel');
  }
  return { email: json.client_email, projectId: json.project_id, key: crypto.createPrivateKey(json.private_key) };
}

function readAppConfig(value) {
  const json = parseJsonEnv(value);
  if (!json) return null;
  const client = (json.client || []).find((c) => c?.client_info?.android_client_info?.package_name === PACKAGE_NAME);
  if (!client) throw new Error(`FCM_GOOGLE_SERVICES enthält keine Android-App mit dem Paketnamen ${PACKAGE_NAME}`);
  const config = {
    projectId: json.project_info?.project_id,
    senderId: json.project_info?.project_number,
    appId: client.client_info.mobilesdk_app_id,
    apiKey: client.api_key?.[0]?.current_key,
  };
  if (!Object.values(config).every((v) => typeof v === 'string' && v)) throw new Error('FCM_GOOGLE_SERVICES ist unvollständig');
  return config;
}

export function createPush({
  db, serviceAccount = process.env.FCM_SERVICE_ACCOUNT, googleServices = process.env.FCM_GOOGLE_SERVICES,
  fetchImpl = fetch, log = console, debounceMs = DEBOUNCE_MS,
}) {
  let account = null;
  let config = null;
  try {
    account = readServiceAccount(serviceAccount);
    config = readAppConfig(googleServices);
    if (!account !== !config) throw new Error('es braucht FCM_SERVICE_ACCOUNT und FCM_GOOGLE_SERVICES');
    if (account && account.projectId !== config.projectId) throw new Error('die beiden Dateien gehören zu verschiedenen Firebase-Projekten');
    if (account) log.log?.(`Push ist eingerichtet (Firebase-Projekt ${account.projectId})`);
  } catch (e) {
    // Meldungen von JSON.parse können Teile des Schlüssels enthalten
    const reason = e instanceof SyntaxError || e.code ? 'FCM_SERVICE_ACCOUNT oder FCM_GOOGLE_SERVICES ist nicht lesbar' : e.message;
    log.warn?.(`Push ist ausgeschaltet: ${reason}`);
    account = null;
    config = null;
  }
  const enabled = !!account;

  let access = null; // { token: Promise<string>, expires }
  function accessToken() {
    if (!access || Date.now() >= access.expires) {
      const current = { token: login(), expires: Date.now() + 50 * 60_000 }; // Google gibt eine Stunde
      current.token.catch(() => { if (access === current) access = null; });
      access = current;
    }
    return access.token;
  }

  async function login() {
    const now = Math.floor(Date.now() / 1000);
    const part = (o) => Buffer.from(JSON.stringify(o)).toString('base64url');
    const unsigned = `${part({ alg: 'RS256', typ: 'JWT' })}.${part({ iss: account.email, scope: SCOPE, aud: TOKEN_URL, iat: now, exp: now + 3600 })}`;
    const assertion = `${unsigned}.${crypto.sign('RSA-SHA256', Buffer.from(unsigned), account.key).toString('base64url')}`;
    const r = await fetchImpl(TOKEN_URL, {
      method: 'POST',
      body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion }),
      signal: AbortSignal.timeout(10_000),
    });
    if (!r.ok) throw new Error(`Anmeldung bei Google fehlgeschlagen (${r.status})`);
    return (await r.json()).access_token;
  }

  async function send(fid) {
    const r = await fetchImpl(`https://fcm.googleapis.com/v1/projects/${account.projectId}/messages:send`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${await accessToken()}`, 'Content-Type': 'application/json' },
      // Normale Priorität: kommt sofort an, solange das Handy wach ist, und weckt es sonst nicht auf
      body: JSON.stringify({ message: { fid, data: { type: 'changed' }, android: { priority: 'NORMAL', ttl: TTL } } }),
      signal: AbortSignal.timeout(10_000),
    });
    if (r.ok) return;
    if (r.status === 401) access = null;
    const body = await r.json().catch(() => null);
    const code = (body?.error?.details || []).find((d) => d?.errorCode)?.errorCode;
    if (code === 'UNREGISTERED' || code === 'SENDER_ID_MISMATCH') {
      // App gelöscht oder neu registriert
      db.prepare('DELETE FROM push_devices WHERE fid = ?').run(fid);
      return;
    }
    throw new Error(`Google antwortet ${r.status}${code ? ` (${code})` : ''}`);
  }

  const waiting = new Set();
  let timer = null;
  let sending = false;

  function schedule() {
    // Immer nur ein Durchgang: Änderungen während des Sendens kommen gesammelt in den nächsten
    if (!enabled || timer || sending || !waiting.size) return;
    timer = setTimeout(flush, debounceMs);
    timer.unref();
  }

  async function flush() {
    timer = null;
    sending = true;
    const users = [...waiting];
    waiting.clear();
    try {
      const stmt = db.prepare('SELECT p.fid FROM push_devices p JOIN sessions s ON s.token_hash = p.session WHERE s.user_id = ?');
      const fids = users.flatMap((u) => stmt.all(u).map((r) => r.fid));
      let failed = null;
      for (let i = 0; i < fids.length; i += MAX_PARALLEL) {
        const results = await Promise.allSettled(fids.slice(i, i + MAX_PARALLEL).map(send));
        failed ??= results.find((r) => r.status === 'rejected')?.reason;
      }
      if (failed) throw failed;
    } catch (e) {
      log.warn?.(`Push fehlgeschlagen: ${e.message}`);
    } finally {
      sending = false;
      schedule();
    }
  }

  return {
    enabled,
    /** Zugangsdaten für die App. Sie stecken sonst in jeder App-Datei und sind nicht geheim. */
    config: () => (enabled ? { enabled, ...config } : { enabled }),
    /** @param fid Firebase-Installations-ID des Handys */
    register(session, fid) {
      // Ein Handy gehört immer nur zur zuletzt angemeldeten Sitzung
      db.prepare('DELETE FROM push_devices WHERE fid = ?').run(fid);
      db.prepare('INSERT INTO push_devices (session, fid) VALUES (?, ?) ON CONFLICT(session) DO UPDATE SET fid = excluded.fid')
        .run(session, fid);
    },
    unregister(session) {
      db.prepare('DELETE FROM push_devices WHERE session = ?').run(session);
    },
    /** Diesen Benutzern melden, dass sich etwas geändert hat. */
    notify(userIds) {
      if (!enabled) return;
      for (const id of userIds) waiting.add(id);
      schedule();
    },
  };
}
