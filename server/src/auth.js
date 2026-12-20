import crypto from 'node:crypto';

const SCRYPT_PARAMS = { N: 16384, r: 8, p: 1 };

export function hashPassword(password) {
  const salt = crypto.randomBytes(16);
  const hash = crypto.scryptSync(password, salt, 64, SCRYPT_PARAMS);
  return `scrypt$${salt.toString('base64')}$${hash.toString('base64')}`;
}

export function verifyPassword(password, stored) {
  const [algo, saltB64, hashB64] = String(stored).split('$');
  if (algo !== 'scrypt' || !saltB64 || !hashB64) return false;
  const expected = Buffer.from(hashB64, 'base64');
  const actual = crypto.scryptSync(password, Buffer.from(saltB64, 'base64'), expected.length, SCRYPT_PARAMS);
  return crypto.timingSafeEqual(expected, actual);
}

export function hashToken(token) {
  return crypto.createHash('sha256').update(token).digest('hex');
}

export function createSession(db, userId, client) {
  const token = crypto.randomBytes(32).toString('base64url');
  db.prepare('INSERT INTO sessions (token_hash, user_id, client) VALUES (?, ?, ?)')
    .run(hashToken(token), userId, client ? String(client).slice(0, 200) : null);
  return token;
}

const SESSION_TTL_DAYS = Math.max(1, Number(process.env.SESSION_TTL_DAYS || 90));
const DUMMY_HASH = hashPassword(crypto.randomBytes(16).toString('hex'));

/** Run a password check even for unknown users so response times don't reveal which accounts exist. */
export function verifyAgainstDummy(password) {
  verifyPassword(password, DUMMY_HASH);
  return false;
}

/** Delete sessions that were not used for SESSION_TTL_DAYS. */
export function pruneSessions(db) {
  db.prepare(`DELETE FROM sessions WHERE last_used_at < strftime('%Y-%m-%dT%H:%M:%fZ','now', ?)`).run(`-${SESSION_TTL_DAYS} days`);
}

export function userForToken(db, token) {
  if (!token || typeof token !== 'string' || token.length > 100) return null;
  const tokenHash = hashToken(token);
  const user = db.prepare(`
    SELECT u.id, u.username, u.display_name, u.is_admin, u.disabled, u.created_at
    FROM sessions s JOIN users u ON u.id = s.user_id
    WHERE s.token_hash = ? AND s.last_used_at >= strftime('%Y-%m-%dT%H:%M:%fZ','now', ?)`).get(tokenHash, `-${SESSION_TTL_DAYS} days`);
  if (!user || user.disabled) return null;
  db.prepare("UPDATE sessions SET last_used_at = strftime('%Y-%m-%dT%H:%M:%fZ','now') WHERE token_hash = ?").run(tokenHash);
  return user;
}

export function tokenFromRequest(req) {
  const header = req.headers.authorization || '';
  if (header.startsWith('Bearer ')) return header.slice(7).trim();
  return null;
}

export function publicUser(u) {
  return {
    id: u.id,
    username: u.username,
    displayName: u.display_name,
    isAdmin: !!u.is_admin,
  };
}

/** Fixed-window rate limiter per key (usually the client IP). */
export class RateLimiter {
  constructor(max, windowMs) {
    this.max = max;
    this.windowMs = windowMs;
    this.hits = new Map();
    this.timer = setInterval(() => {
      const now = Date.now();
      for (const [k, e] of this.hits) if (now - e.start > this.windowMs) this.hits.delete(k);
    }, Math.min(windowMs, 60000));
    this.timer.unref();
  }
  /** @returns true when the request is allowed */
  hit(key) {
    const now = Date.now();
    const e = this.hits.get(key);
    if (!e || now - e.start > this.windowMs) { this.hits.set(key, { start: now, count: 1 }); return true; }
    e.count++;
    return e.count <= this.max;
  }
  middleware(message = 'Zu viele Anfragen, bitte kurz warten') {
    return (req, res, next) => {
      if (this.hit(req.ip)) return next();
      res.set('Retry-After', String(Math.ceil(this.windowMs / 1000)));
      res.status(429).json({ error: message });
    };
  }
}

/** Simple in-memory rate limiter for login attempts (per IP + username). */
export class LoginLimiter {
  constructor(maxAttempts = 10, windowMs = 15 * 60 * 1000) {
    this.max = maxAttempts;
    this.windowMs = windowMs;
    this.attempts = new Map();
  }
  key(ip, username) { return `${ip}|${String(username).toLowerCase()}`; }
  isBlocked(ip, username) {
    if (this.attempts.size > 100000) this.attempts.clear();
    const e = this.attempts.get(this.key(ip, username));
    if (!e) return false;
    if (Date.now() - e.first > this.windowMs) { this.attempts.delete(this.key(ip, username)); return false; }
    return e.count >= this.max;
  }
  fail(ip, username) {
    const k = this.key(ip, username);
    const e = this.attempts.get(k);
    if (!e || Date.now() - e.first > this.windowMs) this.attempts.set(k, { first: Date.now(), count: 1 });
    else e.count++;
  }
  reset(ip, username) { this.attempts.delete(this.key(ip, username)); }
}
