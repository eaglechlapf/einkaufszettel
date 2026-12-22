import express from 'express';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { tx, getSettings, setSetting } from './db.js';
import {
  hashPassword, verifyPassword, needsRehash, createSession, userForToken, tokenFromRequest,
  publicUser, hashToken, LoginLimiter, RateLimiter, verifyAgainstDummy, clientKey, BusyError, trimSessions, trustedProxies,
} from './auth.js';
import { createAppUpdates } from './appUpdate.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));

class HttpError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
const fail = (status, message) => { throw new HttpError(status, message); };

const LIMITS = {
  listsPerUser: 200,
  itemsPerList: 2000,
  pendingInvitesPerList: 50,
};

const CSP = [
  "default-src 'self'",
  "script-src 'self'",
  "style-src 'self' 'unsafe-inline'",
  "img-src 'self' data:",
  "connect-src 'self'",
  "font-src 'self'",
  "manifest-src 'self'",
  "object-src 'none'",
  "base-uri 'none'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join('; ');

function securityHeaders(req, res, next) {
  res.set({
    'Content-Security-Policy': CSP,
    'X-Content-Type-Options': 'nosniff',
    'X-Frame-Options': 'DENY',
    'Referrer-Policy': 'no-referrer',
    'Permissions-Policy': 'camera=(), microphone=(), geolocation=(), payment=(), usb=()',
    'Cross-Origin-Opener-Policy': 'same-origin',
    'Cross-Origin-Resource-Policy': 'same-origin',
  });
  if (req.secure) res.set('Strict-Transport-Security', 'max-age=31536000; includeSubDomains');
  if (req.path.startsWith('/api/')) res.set('Cache-Control', 'no-store');
  next();
}

const USERNAME_RE = /^[a-zA-Z0-9._-]{3,32}$/;

function str(value, field, { min = 1, max = 200, optional = false } = {}) {
  if (value === undefined || value === null) {
    if (optional) return undefined;
    fail(400, `${field} fehlt`);
  }
  if (typeof value !== 'string') fail(400, `${field} muss Text sein`);
  const v = value.trim();
  if (v.length < min) fail(400, min <= 1 ? `${field} darf nicht leer sein` : `${field} muss mindestens ${min} Zeichen haben`);
  if (v.length > max) fail(400, `${field} darf höchstens ${max} Zeichen haben`);
  return v;
}

// The most common passwords of at least 8 characters; nobody should protect an account with these.
const COMMON_PASSWORDS = new Set([
  '12345678', '123456789', '1234567890', '11111111', '00000000', '87654321', '12341234', '123123123',
  'password', 'password1', 'password123', 'passwort', 'passwort1', 'passwort123', 'qwertyui', 'qwertzui',
  'qwertyuiop', 'qwertzuiop', 'qwerty123', 'qwertz123', '1q2w3e4r', '1q2w3e4r5t', '1qaz2wsx', 'asdfghjk',
  'asdfghjkl', 'abcd1234', 'abc12345', 'iloveyou', 'ichliebedich', 'hallo123', 'hallo1234', 'hallohallo',
  'schatz123', 'sonnenschein', 'einkaufen', 'einkaufszettel', 'einkauf123', 'admin123', 'admin1234',
  'administrator', 'letmein123', 'welcome1', 'willkommen', 'willkommen1', 'changeme', 'changeme123',
  'geheim12', 'geheimnis', 'baseball', 'football', 'fussball', 'superman', 'trustno1', 'sunshine',
  'princess', 'computer', 'internet', 'startseite', 'test1234', 'testtest', 'aaaaaaaa', 'zxcvbnm1',
]);

function password(value, field = 'Passwort', username = '') {
  if (typeof value !== 'string') fail(400, `${field} fehlt`);
  if (value.length < 8) fail(400, `${field} muss mindestens 8 Zeichen haben`);
  if (value.length > 200) fail(400, `${field} ist zu lang`);
  const lower = value.toLowerCase();
  const name = String(username).toLowerCase();
  if (COMMON_PASSWORDS.has(lower) || new Set(lower).size < 3 || (name && (lower === name || lower === name + name))) {
    fail(400, `${field} ist zu leicht zu erraten`);
  }
  return value;
}

function id(value) {
  const n = Number(value);
  if (!Number.isInteger(n) || n <= 0) fail(404, 'Nicht gefunden');
  return n;
}

export function createApp({ db, realtime, log = console, updates = createAppUpdates({ log }), push = null }) {
  const app = express();
  const limiter = new LoginLimiter();
  app.disable('x-powered-by');
  // TRUST_PROXY: "false" (nur localhost), "true" (alles – nur wenn der Port NICHT direkt erreichbar ist)
  // oder eine Liste wie "loopback, docker" bzw. IP/Subnetz des Reverse Proxys.
  app.set('trust proxy', trustedProxies(process.env.TRUST_PROXY));
  // Only the proxy that connects to us directly is believed, never an address further left in
  // X-Forwarded-For: those entries come from the client and could be made up to dodge the rate limits.
  const trustedPeer = app.get('trust proxy fn');
  app.set('trust proxy', (addr, hop) => hop === 0 && trustedPeer(addr, hop));
  app.use(securityHeaders);
  app.use('/api', new RateLimiter(Number(process.env.RATE_LIMIT_PER_MINUTE || 600), 60_000).middleware());
  app.use('/api/auth', new RateLimiter(30, 60_000).middleware('Zu viele Anmeldeversuche, bitte kurz warten'));
  const registerLimiter = new RateLimiter(10, 60 * 60_000);
  // Wrong "current password" attempts of a logged-in user (password change, account deletion), per account
  const passwordLimiter = new LoginLimiter();
  app.use(express.json({ limit: '32kb' }));

  // ---------- helpers ----------
  const q = (sql) => db.prepare(sql);

  /** One line per security-relevant event, for the container log (and tools such as fail2ban). */
  function audit(event, req, fields = {}) {
    const parts = Object.entries({ ip: req?.ip, ...(req?.user ? { by: req.user.username } : {}), ...fields })
      .filter(([, v]) => v !== undefined && v !== null)
      .map(([k, v]) => `${k}=${JSON.stringify(String(v).slice(0, 80))}`);
    (log.info || log.log || (() => {})).call(log, `[audit] ${event} ${parts.join(' ')}`);
  }

  function requireUser(req, _res, next) {
    const user = userForToken(db, tokenFromRequest(req));
    if (!user) return next(new HttpError(401, 'Nicht angemeldet'));
    req.user = user;
    next();
  }
  function requireAdmin(req, _res, next) {
    if (!req.user?.is_admin) return next(new HttpError(403, 'Nur für Administratoren'));
    next();
  }

  function membersOf(listId) {
    return q(`SELECT u.id, u.username, u.display_name, l.owner_id = u.id AS is_owner
              FROM list_members m JOIN users u ON u.id = m.user_id JOIN lists l ON l.id = m.list_id
              WHERE m.list_id = ? ORDER BY is_owner DESC, m.joined_at ASC`).all(listId)
      .map((m) => ({ id: m.id, username: m.username, displayName: m.display_name, isOwner: !!m.is_owner }));
  }

  function listFor(userId, listId) {
    const list = q(`SELECT l.* FROM lists l JOIN list_members m ON m.list_id = l.id
                    WHERE l.id = ? AND m.user_id = ?`).get(listId, userId);
    if (!list) fail(404, 'Liste nicht gefunden');
    return list;
  }

  function listDto(list, userId) {
    const counts = q('SELECT SUM(checked = 0) AS open, COUNT(*) AS total FROM items WHERE list_id = ?').get(list.id);
    return {
      id: list.id,
      name: list.name,
      ownerId: list.owner_id,
      isOwner: list.owner_id === userId,
      openCount: counts.open || 0,
      members: membersOf(list.id),
      createdAt: list.created_at,
      updatedAt: list.updated_at,
    };
  }

  function itemDto(i) {
    return {
      id: i.id,
      listId: i.list_id,
      name: i.name,
      spec: i.spec,
      checked: !!i.checked,
      createdBy: i.created_by,
      createdAt: i.created_at,
      updatedAt: i.updated_at,
      checkedAt: i.checked_at,
    };
  }

  function touchList(listId) {
    q("UPDATE lists SET updated_at = strftime('%Y-%m-%dT%H:%M:%fZ','now') WHERE id = ?").run(listId);
  }

  /** Remove a user from a list. If they own it, hand it to the longest member or delete it. */
  function removeMember(listId, userId) {
    const list = q('SELECT * FROM lists WHERE id = ?').get(listId);
    if (!list) return { deleted: false };
    // Invitations sent by someone who is no longer a member must not let others in later.
    const invitees = q('SELECT invitee_id FROM invitations WHERE list_id = ? AND inviter_id = ?').all(listId, userId).map((r) => r.invitee_id);
    q('DELETE FROM invitations WHERE list_id = ? AND inviter_id = ?').run(listId, userId);
    const others = q('SELECT user_id FROM list_members WHERE list_id = ? AND user_id != ? ORDER BY joined_at ASC').all(listId, userId);
    if (list.owner_id === userId && others.length === 0) {
      q('DELETE FROM lists WHERE id = ?').run(listId);
      return { deleted: true, notify: [], invitees };
    }
    if (list.owner_id === userId) q('UPDATE lists SET owner_id = ? WHERE id = ?').run(others[0].user_id, listId);
    q('DELETE FROM list_members WHERE list_id = ? AND user_id = ?').run(listId, userId);
    touchList(listId);
    return { deleted: false, notify: others.map((o) => o.user_id), invitees };
  }

  function deleteUser(userId) {
    const affected = new Set();
    const invitees = new Set();
    tx(db, () => {
      const lists = q('SELECT list_id FROM list_members WHERE user_id = ?').all(userId);
      for (const { list_id } of lists) {
        const r = removeMember(list_id, userId);
        (r.notify || []).forEach((u) => affected.add(u));
        (r.invitees || []).forEach((u) => invitees.add(u));
      }
      q('DELETE FROM users WHERE id = ?').run(userId);
    });
    realtime?.disconnectUser(userId);
    for (const u of affected) realtime?.userChanged(u);
    for (const u of invitees) realtime?.sendToUser(u, { type: 'invitations' });
  }

  /** Log the user in on a new device. */
  function startSession(req, userId) {
    const token = createSession(db, userId, req.body?.client || req.headers['user-agent']);
    for (const ended of trimSessions(db, userId, token)) realtime?.disconnectSession(userId, ended);
    return token;
  }

  /** Run a password check that counts as a failed attempt from the start, until it turns out to be right. */
  async function countedCheck(attempts, key, name, check) {
    attempts.fail(key, name);
    let ok;
    try {
      ok = await check();
    } catch (e) {
      attempts.undo(key, name); // not checked at all, e.g. too busy
      throw e;
    }
    if (ok) attempts.undo(key, name);
    return ok;
  }

  /** After waiting for a password hash: the session may have been ended meanwhile. */
  function requireSessionStill(req) {
    if (!userForToken(db, tokenFromRequest(req))) fail(401, 'Nicht angemeldet');
  }

  /**
   * Confirm the caller's current password, with the same lockout as the login.
   * @returns the hash it was checked against
   */
  async function confirmPassword(req, value, message) {
    if (passwordLimiter.isBlocked('me', req.user.id)) fail(429, 'Zu viele Fehlversuche, bitte später erneut versuchen');
    const hash = q('SELECT password_hash FROM users WHERE id = ?').get(req.user.id).password_hash;
    const ok = await countedCheck(passwordLimiter, 'me', req.user.id,
      () => verifyPassword(typeof value === 'string' ? value.slice(0, 200) : '', hash));
    if (!ok) {
      audit('password-check-failed', req);
      fail(400, message);
    }
    passwordLimiter.reset('me', req.user.id);
    requireSessionStill(req);
    return hash;
  }

  /**
   * Check a login. Hashing takes a moment, and the password may be changed meanwhile: the result only
   * counts if the stored hash is still the same one, otherwise the new hash is checked.
   * @returns the user, or null if the password is wrong
   */
  async function checkLogin(username, pw) {
    const load = () => q('SELECT * FROM users WHERE username = ?').get(username);
    let user = load();
    if (!user) return verifyAgainstDummy(pw).then(() => null);
    while (user) {
      const { password_hash: checked } = user;
      if (!(await verifyPassword(pw, checked))) return null;
      if (needsRehash(checked)) {
        // renew hashes made with older settings; only if the password was not changed meanwhile
        const renewed = await hashPassword(pw);
        const { changes } = q('UPDATE users SET password_hash = ? WHERE id = ? AND password_hash = ?').run(renewed, user.id, checked);
        user = load();
        if (changes) return user;
      } else {
        user = load();
        if (user?.password_hash === checked) return user;
      }
    }
    return null;
  }

  function adminCount() {
    return q('SELECT COUNT(*) AS n FROM users WHERE is_admin = 1 AND disabled = 0').get().n;
  }

  // ---------- public ----------
  app.get('/api/health', (_req, res) => res.json({ ok: true }));

  app.get('/api/config', (_req, res) => {
    const s = getSettings(db);
    const hasUsers = q('SELECT COUNT(*) AS n FROM users').get().n > 0;
    res.json({ ...s, registrationOpen: s.registrationOpen || !hasUsers, version: '1.0.0' });
  });

  app.post('/api/auth/register', async (req, res) => {
    const check = (username) => {
      const hasUsers = q('SELECT COUNT(*) AS n FROM users').get().n > 0;
      if (hasUsers && !getSettings(db).registrationOpen) fail(403, 'Registrierung ist deaktiviert');
      if (username && q('SELECT 1 FROM users WHERE username = ?').get(username)) fail(409, 'Benutzername ist bereits vergeben');
      return hasUsers;
    };
    check();
    if (!registerLimiter.hit(clientKey(req.ip))) fail(429, 'Zu viele Registrierungen, bitte später erneut versuchen');
    const username = str(req.body?.username, 'Benutzername', { max: 32 });
    if (!USERNAME_RE.test(username)) fail(400, 'Benutzername: 3–32 Zeichen, nur Buchstaben, Ziffern, Punkt, Minus, Unterstrich');
    const displayName = str(req.body?.displayName ?? username, 'Anzeigename', { max: 60 });
    const pw = password(req.body?.password, 'Passwort', username);
    check(username);
    const passwordHash = await hashPassword(pw);
    // Hashing takes a moment and other requests run meanwhile: decide again who is first, in one step with the insert.
    const user = tx(db, () => {
      const isAdmin = check(username) ? 0 : 1; // first user becomes admin
      const { lastInsertRowid } = q('INSERT INTO users (username, display_name, password_hash, is_admin) VALUES (?, ?, ?, ?)')
        .run(username, displayName, passwordHash, isAdmin);
      return q('SELECT * FROM users WHERE id = ?').get(lastInsertRowid);
    });
    const token = startSession(req, user.id);
    audit('register', req, { user: user.username, admin: user.is_admin ? 'yes' : undefined });
    res.status(201).json({ token, user: publicUser(user) });
  });

  app.post('/api/auth/login', async (req, res) => {
    const username = str(req.body?.username, 'Benutzername', { max: 32 });
    const pw = typeof req.body?.password === 'string' ? req.body.password.slice(0, 200) : '';
    if (limiter.isBlocked(req.ip, username)) {
      audit('login-blocked', req, { user: username });
      fail(429, 'Zu viele Fehlversuche, bitte später erneut versuchen');
    }
    const user = await countedCheck(limiter, req.ip, username, () => checkLogin(username, pw));
    if (!user) {
      audit('login-failed', req, { user: username });
      fail(401, 'Benutzername oder Passwort falsch');
    }
    if (user.disabled) fail(403, 'Dieses Konto ist gesperrt');
    limiter.reset(req.ip, username);
    const token = startSession(req, user.id);
    res.json({ token, user: publicUser(user) });
  });

  // ---------- authenticated ----------
  const auth = express.Router();
  auth.use(requireUser);

  auth.post('/auth/logout', (req, res) => {
    const session = hashToken(tokenFromRequest(req));
    q('DELETE FROM sessions WHERE token_hash = ?').run(session);
    realtime?.disconnectSession(req.user.id, session);
    res.json({ ok: true });
  });

  auth.get('/me', (req, res) => res.json(publicUser(req.user)));

  // ---------- Android-App-Updates ----------
  const downloadLimiter = new RateLimiter(20, 60 * 60_000);
  auth.get('/app/latest', async (_req, res) => res.json(await updates.info()));
  auth.get('/app/download', downloadLimiter.middleware('Zu viele Downloads, bitte später erneut versuchen'), async (_req, res) => {
    try {
      if (!(await updates.download(res))) fail(404, 'Keine App-Version verfügbar');
    } catch (e) {
      if (e instanceof HttpError) throw e;
      log.warn?.(e.message);
      if (res.headersSent) return res.destroy();
      fail(502, 'App konnte nicht geladen werden');
    }
  });

  // ---------- Push (weckt das Widget der Android-App) ----------
  auth.get('/push/config', (_req, res) => res.json(push?.config() ?? { enabled: false }));
  auth.put('/push/device', (req, res) => {
    if (!push?.enabled) fail(404, 'Push ist nicht eingerichtet');
    const fid = str(req.body?.fid, 'Geräte-ID', { max: 200 });
    if (!/^[\w-]+$/.test(fid)) fail(400, 'Geräte-ID ist ungültig');
    push.register(hashToken(tokenFromRequest(req)), fid);
    res.json({ ok: true });
  });
  auth.delete('/push/device', (req, res) => {
    push?.unregister(hashToken(tokenFromRequest(req)));
    res.json({ ok: true });
  });

  auth.patch('/me', async (req, res) => {
    const displayName = str(req.body?.displayName, 'Anzeigename', { max: 60, optional: true });
    let passwordHash;
    let oldHash;
    if (req.body?.newPassword !== undefined) {
      const newPassword = password(req.body.newPassword, 'Neues Passwort', req.user.username);
      oldHash = await confirmPassword(req, req.body.currentPassword, 'Aktuelles Passwort ist falsch');
      passwordHash = await hashPassword(newPassword);
      requireSessionStill(req);
    }
    if (passwordHash) {
      // Not if someone else set a new password meanwhile, e.g. an admin after the account was stolen
      const { changes } = q('UPDATE users SET password_hash = ? WHERE id = ? AND password_hash = ?').run(passwordHash, req.user.id, oldHash);
      if (!changes) fail(409, 'Das Passwort wurde gerade geändert, bitte erneut versuchen');
      // log out all other sessions
      const session = hashToken(tokenFromRequest(req));
      q('DELETE FROM sessions WHERE user_id = ? AND token_hash != ?').run(req.user.id, session);
      realtime?.disconnectUser(req.user.id, session);
      audit('password-changed', req);
    }
    if (displayName !== undefined) {
      q('UPDATE users SET display_name = ? WHERE id = ?').run(displayName, req.user.id);
      const lists = q('SELECT list_id FROM list_members WHERE user_id = ?').all(req.user.id);
      for (const l of lists) realtime?.listChanged(l.list_id);
    }
    res.json(publicUser(q('SELECT * FROM users WHERE id = ?').get(req.user.id)));
  });

  auth.delete('/me', async (req, res) => {
    await confirmPassword(req, req.body?.password, 'Passwort ist falsch');
    if (req.user.is_admin && adminCount() <= 1) fail(400, 'Der letzte Administrator kann sich nicht löschen');
    deleteUser(req.user.id);
    audit('account-deleted', req);
    res.json({ ok: true });
  });

  // ----- sessions (devices) -----
  auth.get('/sessions', (req, res) => {
    const current = hashToken(tokenFromRequest(req));
    const rows = q('SELECT rowid AS id, token_hash, client, created_at, last_used_at FROM sessions WHERE user_id = ? ORDER BY last_used_at DESC').all(req.user.id);
    res.json(rows.map((s) => ({ id: s.id, client: s.client, createdAt: s.created_at, lastUsedAt: s.last_used_at, current: s.token_hash === current })));
  });

  // "others" ends every session of this user except the one making the request
  auth.delete('/sessions/others', (req, res) => {
    const current = hashToken(tokenFromRequest(req));
    const { changes } = q('DELETE FROM sessions WHERE user_id = ? AND token_hash != ?').run(req.user.id, current);
    realtime?.disconnectUser(req.user.id, current);
    audit('sessions-ended', req, { count: changes });
    res.json({ ok: true, ended: Number(changes) });
  });

  auth.delete('/sessions/:id', (req, res) => {
    const session = q('SELECT rowid AS id, token_hash FROM sessions WHERE rowid = ? AND user_id = ?').get(id(req.params.id), req.user.id);
    if (!session) fail(404, 'Sitzung nicht gefunden');
    q('DELETE FROM sessions WHERE token_hash = ?').run(session.token_hash);
    realtime?.disconnectSession(req.user.id, session.token_hash);
    res.json({ ok: true });
  });

  // ----- lists -----
  auth.get('/lists', (req, res) => {
    const lists = q(`SELECT l.* FROM lists l JOIN list_members m ON m.list_id = l.id
                     WHERE m.user_id = ? ORDER BY l.created_at ASC`).all(req.user.id);
    res.json(lists.map((l) => listDto(l, req.user.id)));
  });

  auth.post('/lists', (req, res) => {
    const name = str(req.body?.name, 'Name', { max: 80 });
    if (q('SELECT COUNT(*) AS n FROM list_members WHERE user_id = ?').get(req.user.id).n >= LIMITS.listsPerUser) fail(400, `Höchstens ${LIMITS.listsPerUser} Listen möglich`);
    const listId = tx(db, () => {
      const { lastInsertRowid } = q('INSERT INTO lists (name, owner_id) VALUES (?, ?)').run(name, req.user.id);
      q('INSERT INTO list_members (list_id, user_id) VALUES (?, ?)').run(lastInsertRowid, req.user.id);
      return Number(lastInsertRowid);
    });
    realtime?.userChanged(req.user.id);
    res.status(201).json(listDto(q('SELECT * FROM lists WHERE id = ?').get(listId), req.user.id));
  });

  auth.get('/lists/:id', (req, res) => {
    const list = listFor(req.user.id, id(req.params.id));
    const items = q(`SELECT * FROM items WHERE list_id = ?
                     ORDER BY checked ASC, CASE WHEN checked = 1 THEN checked_at END DESC, id ASC`).all(list.id);
    res.json({ ...listDto(list, req.user.id), items: items.map(itemDto) });
  });

  auth.patch('/lists/:id', (req, res) => {
    const list = listFor(req.user.id, id(req.params.id));
    const name = str(req.body?.name, 'Name', { max: 80 });
    q('UPDATE lists SET name = ? WHERE id = ?').run(name, list.id);
    touchList(list.id);
    realtime?.listChanged(list.id);
    for (const m of membersOf(list.id)) realtime?.userChanged(m.id);
    res.json(listDto(q('SELECT * FROM lists WHERE id = ?').get(list.id), req.user.id));
  });

  auth.delete('/lists/:id', (req, res) => {
    const list = listFor(req.user.id, id(req.params.id));
    if (list.owner_id !== req.user.id) fail(403, 'Nur der Besitzer kann die Liste löschen');
    const members = membersOf(list.id);
    q('DELETE FROM lists WHERE id = ?').run(list.id);
    for (const m of members) realtime?.userChanged(m.id);
    res.json({ ok: true });
  });

  auth.post('/lists/:id/leave', (req, res) => {
    const list = listFor(req.user.id, id(req.params.id));
    const r = tx(db, () => removeMember(list.id, req.user.id));
    realtime?.userChanged(req.user.id);
    for (const u of r.notify || []) { realtime?.userChanged(u); }
    for (const u of r.invitees || []) realtime?.sendToUser(u, { type: 'invitations' });
    if (!r.deleted) realtime?.listChanged(list.id);
    res.json({ ok: true, deleted: r.deleted });
  });

  auth.delete('/lists/:id/members/:userId', (req, res) => {
    const list = listFor(req.user.id, id(req.params.id));
    const target = id(req.params.userId);
    if (list.owner_id !== req.user.id && target !== req.user.id) fail(403, 'Nur der Besitzer kann Mitglieder entfernen');
    if (target === list.owner_id && target === req.user.id) fail(400, 'Verlasse die Liste stattdessen');
    if (!q('SELECT 1 FROM list_members WHERE list_id = ? AND user_id = ?').get(list.id, target)) fail(404, 'Mitglied nicht gefunden');
    const r = tx(db, () => removeMember(list.id, target));
    realtime?.userChanged(target);
    for (const u of r.invitees || []) realtime?.sendToUser(u, { type: 'invitations' });
    realtime?.listChanged(list.id);
    for (const m of membersOf(list.id)) realtime?.userChanged(m.id);
    res.json({ ok: true });
  });

  // ----- invitations -----
  auth.get('/lists/:id/invitations', (req, res) => {
    const list = listFor(req.user.id, id(req.params.id));
    const rows = q(`SELECT i.id, i.created_at, u.id AS uid, u.username, u.display_name
                    FROM invitations i JOIN users u ON u.id = i.invitee_id WHERE i.list_id = ? ORDER BY i.created_at`).all(list.id);
    res.json(rows.map((r) => ({ id: r.id, createdAt: r.created_at, invitee: { id: r.uid, username: r.username, displayName: r.display_name } })));
  });

  auth.post('/lists/:id/invitations', (req, res) => {
    const list = listFor(req.user.id, id(req.params.id));
    const username = str(req.body?.username, 'Benutzername', { max: 32 });
    const invitee = q('SELECT * FROM users WHERE username = ? AND disabled = 0').get(username);
    if (!invitee) fail(404, `Kein Benutzer „${username}“ gefunden`);
    if (q('SELECT 1 FROM list_members WHERE list_id = ? AND user_id = ?').get(list.id, invitee.id)) fail(409, `${invitee.display_name} ist bereits Mitglied`);
    if (q('SELECT 1 FROM invitations WHERE list_id = ? AND invitee_id = ?').get(list.id, invitee.id)) fail(409, `${invitee.display_name} ist bereits eingeladen`);
    if (q('SELECT COUNT(*) AS n FROM invitations WHERE list_id = ?').get(list.id).n >= LIMITS.pendingInvitesPerList) fail(400, 'Zu viele offene Einladungen für diese Liste');
    const { lastInsertRowid } = q('INSERT INTO invitations (list_id, inviter_id, invitee_id) VALUES (?, ?, ?)').run(list.id, req.user.id, invitee.id);
    realtime?.sendToUser(invitee.id, { type: 'invitations' });
    realtime?.listChanged(list.id);
    res.status(201).json({ id: Number(lastInsertRowid), invitee: { id: invitee.id, username: invitee.username, displayName: invitee.display_name } });
  });

  auth.delete('/lists/:id/invitations/:invId', (req, res) => {
    const list = listFor(req.user.id, id(req.params.id));
    const inv = q('SELECT * FROM invitations WHERE id = ? AND list_id = ?').get(id(req.params.invId), list.id);
    if (!inv) fail(404, 'Einladung nicht gefunden');
    q('DELETE FROM invitations WHERE id = ?').run(inv.id);
    realtime?.sendToUser(inv.invitee_id, { type: 'invitations' });
    realtime?.listChanged(list.id);
    res.json({ ok: true });
  });

  auth.get('/invitations', (req, res) => {
    const rows = q(`SELECT i.id, i.created_at, l.id AS list_id, l.name AS list_name,
                           u.id AS uid, u.username, u.display_name
                    FROM invitations i JOIN lists l ON l.id = i.list_id JOIN users u ON u.id = i.inviter_id
                    WHERE i.invitee_id = ? ORDER BY i.created_at DESC`).all(req.user.id);
    res.json(rows.map((r) => ({
      id: r.id, createdAt: r.created_at,
      list: { id: r.list_id, name: r.list_name },
      inviter: { id: r.uid, username: r.username, displayName: r.display_name },
    })));
  });

  function answerInvitation(req, accept) {
    const inv = q('SELECT * FROM invitations WHERE id = ? AND invitee_id = ?').get(id(req.params.id), req.user.id);
    if (!inv) fail(404, 'Einladung nicht gefunden');
    tx(db, () => {
      q('DELETE FROM invitations WHERE id = ?').run(inv.id);
      if (accept) q('INSERT OR IGNORE INTO list_members (list_id, user_id) VALUES (?, ?)').run(inv.list_id, req.user.id);
    });
    realtime?.sendToUser(req.user.id, { type: 'invitations' });
    if (accept) {
      for (const m of membersOf(inv.list_id)) realtime?.userChanged(m.id);
      realtime?.listChanged(inv.list_id);
    } else {
      realtime?.listChanged(inv.list_id);
    }
    return inv;
  }
  auth.post('/invitations/:id/accept', (req, res) => {
    const inv = answerInvitation(req, true);
    res.json(listDto(q('SELECT * FROM lists WHERE id = ?').get(inv.list_id), req.user.id));
  });
  auth.post('/invitations/:id/decline', (req, res) => {
    answerInvitation(req, false);
    res.json({ ok: true });
  });

  // ----- items -----
  auth.post('/lists/:id/items', (req, res) => {
    const list = listFor(req.user.id, id(req.params.id));
    const name = str(req.body?.name, 'Artikel', { max: 100 });
    const spec = str(req.body?.spec ?? '', 'Beschreibung', { min: 0, max: 100 });
    // Bring-like: adding an existing article reactivates it instead of creating a duplicate
    const existing = q('SELECT * FROM items WHERE list_id = ? AND name = ? COLLATE NOCASE').get(list.id, name);
    let itemId;
    if (existing) {
      q(`UPDATE items SET checked = 0, checked_at = NULL, spec = ?,
         updated_at = strftime('%Y-%m-%dT%H:%M:%fZ','now') WHERE id = ?`)
        .run(req.body?.spec !== undefined ? spec : (existing.checked ? '' : existing.spec), existing.id);
      itemId = existing.id;
    } else {
      if (q('SELECT COUNT(*) AS n FROM items WHERE list_id = ?').get(list.id).n >= LIMITS.itemsPerList) fail(400, `Höchstens ${LIMITS.itemsPerList} Artikel pro Liste`);
      itemId = Number(q('INSERT INTO items (list_id, name, spec, created_by) VALUES (?, ?, ?, ?)').run(list.id, name, spec, req.user.id).lastInsertRowid);
    }
    touchList(list.id);
    realtime?.listChanged(list.id);
    res.status(existing ? 200 : 201).json(itemDto(q('SELECT * FROM items WHERE id = ?').get(itemId)));
  });

  function itemFor(userId, itemId) {
    const item = q(`SELECT i.* FROM items i JOIN list_members m ON m.list_id = i.list_id
                    WHERE i.id = ? AND m.user_id = ?`).get(itemId, userId);
    if (!item) fail(404, 'Artikel nicht gefunden');
    return item;
  }

  auth.patch('/items/:id', (req, res) => {
    const item = itemFor(req.user.id, id(req.params.id));
    const name = str(req.body?.name, 'Artikel', { max: 100, optional: true });
    const spec = str(req.body?.spec, 'Beschreibung', { min: 0, max: 100, optional: true });
    const checked = req.body?.checked;
    if (name !== undefined) q('UPDATE items SET name = ? WHERE id = ?').run(name, item.id);
    if (spec !== undefined) q('UPDATE items SET spec = ? WHERE id = ?').run(spec, item.id);
    if (typeof checked === 'boolean') {
      q(`UPDATE items SET checked = ?, checked_at = CASE WHEN ? THEN strftime('%Y-%m-%dT%H:%M:%fZ','now') ELSE NULL END WHERE id = ?`)
        .run(checked ? 1 : 0, checked ? 1 : 0, item.id);
    }
    q("UPDATE items SET updated_at = strftime('%Y-%m-%dT%H:%M:%fZ','now') WHERE id = ?").run(item.id);
    touchList(item.list_id);
    realtime?.listChanged(item.list_id);
    res.json(itemDto(q('SELECT * FROM items WHERE id = ?').get(item.id)));
  });

  auth.delete('/items/:id', (req, res) => {
    const item = itemFor(req.user.id, id(req.params.id));
    q('DELETE FROM items WHERE id = ?').run(item.id);
    touchList(item.list_id);
    realtime?.listChanged(item.list_id);
    res.json({ ok: true });
  });

  auth.post('/lists/:id/clear-checked', (req, res) => {
    const list = listFor(req.user.id, id(req.params.id));
    q('DELETE FROM items WHERE list_id = ? AND checked = 1').run(list.id);
    touchList(list.id);
    realtime?.listChanged(list.id);
    res.json({ ok: true });
  });

  // ----- admin -----
  const admin = express.Router();
  admin.use(requireAdmin);

  admin.get('/stats', (_req, res) => {
    res.json({
      users: q('SELECT COUNT(*) AS n FROM users').get().n,
      lists: q('SELECT COUNT(*) AS n FROM lists').get().n,
      items: q('SELECT COUNT(*) AS n FROM items').get().n,
      openItems: q('SELECT COUNT(*) AS n FROM items WHERE checked = 0').get().n,
      sharedLists: q('SELECT COUNT(*) AS n FROM (SELECT list_id FROM list_members GROUP BY list_id HAVING COUNT(*) > 1)').get().n,
      activeSessions: q("SELECT COUNT(*) AS n FROM sessions WHERE last_used_at > strftime('%Y-%m-%dT%H:%M:%fZ','now','-30 days')").get().n,
    });
  });

  function adminUserDto(u) {
    const counts = q(`SELECT (SELECT COUNT(*) FROM list_members WHERE user_id = ?) AS lists,
                             (SELECT MAX(last_used_at) FROM sessions WHERE user_id = ?) AS last_seen`).get(u.id, u.id);
    return { ...publicUser(u), disabled: !!u.disabled, createdAt: u.created_at, lists: counts.lists, lastSeen: counts.last_seen };
  }

  admin.get('/users', (_req, res) => {
    res.json(q('SELECT * FROM users ORDER BY username COLLATE NOCASE').all().map(adminUserDto));
  });

  admin.post('/users', async (req, res) => {
    const username = str(req.body?.username, 'Benutzername', { max: 32 });
    if (!USERNAME_RE.test(username)) fail(400, 'Benutzername: 3–32 Zeichen, nur Buchstaben, Ziffern, Punkt, Minus, Unterstrich');
    const displayName = str(req.body?.displayName || username, 'Anzeigename', { max: 60 });
    const pw = password(req.body?.password, 'Passwort', username);
    const taken = () => { if (q('SELECT 1 FROM users WHERE username = ?').get(username)) fail(409, 'Benutzername ist bereits vergeben'); };
    taken();
    const passwordHash = await hashPassword(pw);
    taken(); // again after hashing, other requests ran meanwhile
    const { lastInsertRowid } = q('INSERT INTO users (username, display_name, password_hash, is_admin) VALUES (?, ?, ?, ?)')
      .run(username, displayName, passwordHash, req.body?.isAdmin ? 1 : 0);
    audit('admin-user-created', req, { user: username, admin: req.body?.isAdmin ? 'yes' : undefined });
    res.status(201).json(adminUserDto(q('SELECT * FROM users WHERE id = ?').get(lastInsertRowid)));
  });

  admin.patch('/users/:id', async (req, res) => {
    const userId = id(req.params.id);
    const b = req.body || {};
    // Validate everything first, then apply all changes together or none of them.
    const existing = q('SELECT * FROM users WHERE id = ?').get(userId);
    if (!existing) fail(404, 'Benutzer nicht gefunden');
    const displayName = str(b.displayName, 'Anzeigename', { max: 60, optional: true });
    const passwordHash = b.password !== undefined ? await hashPassword(password(b.password, 'Passwort', existing.username)) : undefined;
    const endSessions = tx(db, () => {
      const target = q('SELECT * FROM users WHERE id = ?').get(userId);
      if (!target) fail(404, 'Benutzer nicht gefunden');
      const losesAdmin = target.is_admin && !target.disabled && (b.isAdmin === false || b.disabled === true);
      if (losesAdmin && adminCount() <= 1) fail(400, 'Es muss mindestens ein aktiver Administrator bleiben');
      if (displayName !== undefined) q('UPDATE users SET display_name = ? WHERE id = ?').run(displayName, target.id);
      if (typeof b.isAdmin === 'boolean') q('UPDATE users SET is_admin = ? WHERE id = ?').run(b.isAdmin ? 1 : 0, target.id);
      if (typeof b.disabled === 'boolean') q('UPDATE users SET disabled = ? WHERE id = ?').run(b.disabled ? 1 : 0, target.id);
      if (passwordHash) q('UPDATE users SET password_hash = ? WHERE id = ?').run(passwordHash, target.id);
      const end = b.disabled === true || !!passwordHash;
      if (end) q('DELETE FROM sessions WHERE user_id = ?').run(target.id);
      return end;
    });
    if (endSessions) realtime?.disconnectUser(userId);
    audit('admin-user-changed', req, {
      user: existing.username,
      admin: typeof b.isAdmin === 'boolean' ? (b.isAdmin ? 'yes' : 'no') : undefined,
      disabled: typeof b.disabled === 'boolean' ? (b.disabled ? 'yes' : 'no') : undefined,
      password: passwordHash ? 'reset' : undefined,
    });
    res.json(adminUserDto(q('SELECT * FROM users WHERE id = ?').get(userId)));
  });

  admin.delete('/users/:id', (req, res) => {
    const target = q('SELECT * FROM users WHERE id = ?').get(id(req.params.id));
    if (!target) fail(404, 'Benutzer nicht gefunden');
    if (target.id === req.user.id) fail(400, 'Du kannst dich nicht selbst löschen');
    if (target.is_admin && adminCount() <= 1) fail(400, 'Es muss mindestens ein aktiver Administrator bleiben');
    deleteUser(target.id);
    audit('admin-user-deleted', req, { user: target.username });
    res.json({ ok: true });
  });

  admin.get('/settings', (_req, res) => res.json(getSettings(db)));

  admin.patch('/settings', (req, res) => {
    const b = req.body || {};
    if (b.instanceName !== undefined) setSetting(db, 'instance_name', str(b.instanceName, 'Name der Instanz', { max: 60 }));
    if (typeof b.registrationOpen === 'boolean') setSetting(db, 'registration_open', b.registrationOpen);
    audit('admin-settings-changed', req, { registration: typeof b.registrationOpen === 'boolean' ? (b.registrationOpen ? 'open' : 'closed') : undefined });
    res.json(getSettings(db));
  });

  auth.use('/admin', admin);
  app.use('/api', auth);

  // ---------- web ui ----------
  app.use('/api', (_req, _res, next) => next(new HttpError(404, 'Nicht gefunden')));
  app.use(express.static(path.join(__dirname, '..', 'public'), { index: 'index.html', maxAge: '1h', dotfiles: 'deny' }));
  app.get('/{*splat}', (_req, res) => res.sendFile(path.join(__dirname, '..', 'public', 'index.html')));

  // ---------- errors ----------
  // eslint-disable-next-line no-unused-vars
  app.use((err, _req, res, _next) => {
    if (err instanceof HttpError) return res.status(err.status).json({ error: err.message });
    if (err instanceof BusyError) {
      res.set('Retry-After', '5');
      return res.status(503).json({ error: 'Server ist gerade ausgelastet, bitte gleich nochmal versuchen' });
    }
    if (err.type === 'entity.parse.failed') return res.status(400).json({ error: 'Ungültiges JSON' });
    if (err.type === 'entity.too.large') return res.status(413).json({ error: 'Anfrage zu groß' });
    // other client errors raised by Express itself, e.g. a path with broken percent-encoding
    if (Number.isInteger(err.status) && err.status >= 400 && err.status < 500) return res.status(err.status).json({ error: 'Ungültige Anfrage' });
    log.error(err);
    res.status(500).json({ error: 'Interner Serverfehler' });
  });

  return app;
}
