import crypto from 'node:crypto';
import net from 'node:net';
import os from 'node:os';
import { promisify } from 'node:util';

const scrypt = promisify(crypto.scrypt);

// OWASP minimum for scrypt: N=2^17, r=8, p=1 or an equivalent such as N=2^14, r=8, p=5.
// The latter needs only 16 MiB per check, which fits the container's memory limit.
const SCRYPT_PARAMS = { N: 16384, r: 8, p: 5 };
// Hashes written before the parameters were stored in the hash itself
const LEGACY_PARAMS = { N: 16384, r: 8, p: 1 };
const KEY_LENGTH = 64;

// scrypt runs in the thread pool, so it no longer blocks other requests. Only a few
// checks run at once and only a limited number may wait, otherwise a flood of logins
// would still use up CPU and memory.
const MAX_PARALLEL = 2;
const MAX_WAITING = 50;
let running = 0;
const waiting = [];

export class BusyError extends Error {}

async function limited(fn) {
  if (running >= MAX_PARALLEL) {
    if (waiting.length >= MAX_WAITING) throw new BusyError('Zu viele gleichzeitige Passwortprüfungen');
    await new Promise((resolve) => waiting.push(resolve));
  } else {
    running++;
  }
  try {
    return await fn();
  } finally {
    const next = waiting.shift();
    if (next) next(); // hand the slot over
    else running--;
  }
}

export async function hashPassword(password) {
  const salt = crypto.randomBytes(16);
  const { N, r, p } = SCRYPT_PARAMS;
  const hash = await limited(() => scrypt(password, salt, KEY_LENGTH, SCRYPT_PARAMS));
  return `scrypt$${N}$${r}$${p}$${salt.toString('base64')}$${hash.toString('base64')}`;
}

/** @returns {{ params, salt: Buffer, hash: Buffer } | null} */
function parseHash(stored) {
  const parts = String(stored).split('$');
  if (parts[0] !== 'scrypt') return null;
  let params, saltB64, hashB64;
  if (parts.length === 3) {
    [, saltB64, hashB64] = parts;
    params = LEGACY_PARAMS;
  } else if (parts.length === 6) {
    const [N, r, p] = parts.slice(1, 4).map(Number);
    // never accept parameters from the database that are more expensive than our own
    if (![N, r, p].every((n) => Number.isInteger(n) && n > 0) || N > SCRYPT_PARAMS.N || r > SCRYPT_PARAMS.r || p > 16) return null;
    params = { N, r, p };
    [saltB64, hashB64] = parts.slice(4);
  } else {
    return null;
  }
  if (!saltB64 || !hashB64) return null;
  return { params, salt: Buffer.from(saltB64, 'base64'), hash: Buffer.from(hashB64, 'base64') };
}

export async function verifyPassword(password, stored) {
  const parsed = parseHash(stored);
  if (!parsed || !parsed.hash.length) return false;
  const { params } = parsed;
  const actual = await limited(async () => {
    const key = await scrypt(password, parsed.salt, parsed.hash.length, params);
    // An old, cheaper hash would answer faster than the dummy check for unknown users and
    // so reveal that the account exists. Spend the difference until the hash is renewed.
    if (params.N === SCRYPT_PARAMS.N && params.r === SCRYPT_PARAMS.r && params.p < SCRYPT_PARAMS.p) {
      await scrypt(password, parsed.salt, KEY_LENGTH, { ...SCRYPT_PARAMS, p: SCRYPT_PARAMS.p - params.p });
    }
    return key;
  });
  return actual.length === parsed.hash.length && crypto.timingSafeEqual(parsed.hash, actual);
}

/** True when a hash was made with older parameters and should be replaced after a successful login. */
export function needsRehash(stored) {
  const parsed = parseHash(stored);
  if (!parsed) return true;
  const { N, r, p } = parsed.params;
  return N !== SCRYPT_PARAMS.N || r !== SCRYPT_PARAMS.r || p !== SCRYPT_PARAMS.p || parsed.hash.length !== KEY_LENGTH;
}

export function hashToken(token) {
  return crypto.createHash('sha256').update(token).digest('hex');
}

export function createSession(db, userId, client) {
  const token = crypto.randomBytes(32).toString('base64url');
  db.prepare('INSERT INTO sessions (token_hash, user_id, client) VALUES (?, ?, ?)')
    .run(hashToken(token), userId, typeof client === 'string' && client ? client.slice(0, 200) : null);
  return token;
}

/** A user can be logged in on this many devices, a further login ends the session unused for longest. */
export const MAX_SESSIONS_PER_USER = 20;

/** Delete the sessions above the limit, but never the one of `keepToken`. @returns {string[]} their token hashes */
export function trimSessions(db, userId, keepToken) {
  return db.prepare(`DELETE FROM sessions WHERE token_hash IN (
      SELECT token_hash FROM sessions WHERE user_id = ? AND token_hash != ?
      ORDER BY last_used_at DESC, rowid DESC LIMIT -1 OFFSET ?)
    RETURNING token_hash`).all(userId, hashToken(keepToken), MAX_SESSIONS_PER_USER - 1).map((r) => r.token_hash);
}

const days = (value, fallback) => {
  const n = Number(value);
  return Number.isFinite(n) && n >= 1 ? Math.floor(n) : fallback;
};
/** A session ends after this many days without use ... */
export const SESSION_TTL_DAYS = days(process.env.SESSION_TTL_DAYS, 90);
/** ... and in any case this many days after the login. */
export const SESSION_MAX_DAYS = Math.max(SESSION_TTL_DAYS, days(process.env.SESSION_MAX_DAYS, 365));

let dummyHash;
/** Run a password check even for unknown users so response times don't reveal which accounts exist. */
export async function verifyAgainstDummy(password) {
  dummyHash ??= hashPassword(crypto.randomBytes(16).toString('hex'));
  await verifyPassword(password, await dummyHash);
  return false;
}

const NOW = "strftime('%Y-%m-%dT%H:%M:%fZ','now', ?)";

/** Delete sessions that were not used for SESSION_TTL_DAYS or are older than SESSION_MAX_DAYS. */
export function pruneSessions(db) {
  db.prepare(`DELETE FROM sessions WHERE last_used_at < ${NOW} OR created_at < ${NOW}`)
    .run(`-${SESSION_TTL_DAYS} days`, `-${SESSION_MAX_DAYS} days`);
}

export function userForToken(db, token) {
  if (!token || typeof token !== 'string' || token.length > 100) return null;
  const tokenHash = hashToken(token);
  const user = db.prepare(`
    SELECT u.id, u.username, u.display_name, u.is_admin, u.disabled, u.created_at
    FROM sessions s JOIN users u ON u.id = s.user_id
    WHERE s.token_hash = ? AND s.last_used_at >= ${NOW} AND s.created_at >= ${NOW}`)
    .get(tokenHash, `-${SESSION_TTL_DAYS} days`, `-${SESSION_MAX_DAYS} days`);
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

/**
 * Key for per-client limits. An IPv6 customer usually owns a whole /64 and can pick any
 * address in it, so IPv6 clients are counted per /64 network instead of per address.
 */
export function clientKey(ip) {
  let addr = String(ip || '');
  const zone = addr.indexOf('%');
  if (zone >= 0) addr = addr.slice(0, zone);
  if (addr.toLowerCase().startsWith('::ffff:') && net.isIPv4(addr.slice(7))) return addr.slice(7);
  if (!net.isIPv6(addr)) return addr;
  const [head, tail = ''] = addr.toLowerCase().split('::');
  const left = head ? head.split(':') : [];
  const right = tail ? tail.split(':') : [];
  const groups = addr.includes('::')
    ? [...left, ...Array(Math.max(0, 8 - left.length - right.length)).fill('0'), ...right]
    : left;
  return groups.slice(0, 4).map((g) => g.replace(/^0+(?=.)/, '')).join(':') + '::/64';
}

/**
 * Value for Express' "trust proxy" from TRUST_PROXY: "false" (only localhost), "true" (everything) or a
 * list. In a list, "docker" stands for the networks this container is attached to: nginx connects from
 * there, be it on the host (through the gateway) or in a container of the same network. Devices in the
 * home network have other addresses and cannot pass off a made-up X-Forwarded-For as their own address.
 */
export function trustedProxies(value, interfaces = os.networkInterfaces()) {
  const v = (value || 'false').trim();
  if (v === 'true') return true;
  if (v === 'false') return ['loopback'];
  return v.split(',').map((x) => x.trim()).filter(Boolean).flatMap((x) => (x === 'docker'
    ? Object.values(interfaces).flat().filter((i) => !i.internal && i.cidr).map((i) => i.cidr)
    : [x]));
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
      if (this.hit(clientKey(req.ip))) return next();
      res.set('Retry-After', String(Math.ceil(this.windowMs / 1000)));
      res.status(429).json({ error: message });
    };
  }
}

/**
 * In-memory limiter for wrong passwords. Counts per client and username, and
 * additionally per username across all clients, so that an attacker with many
 * addresses cannot keep guessing one account.
 */
export class LoginLimiter {
  constructor(maxAttempts = 10, windowMs = 15 * 60 * 1000, maxPerUsername = 50) {
    this.max = maxAttempts;
    this.maxPerUsername = maxPerUsername;
    this.windowMs = windowMs;
    this.attempts = new Map();
    this.timer = setInterval(() => {
      const now = Date.now();
      for (const [k, e] of this.attempts) if (now - e.first > this.windowMs) this.attempts.delete(k);
    }, 60000);
    this.timer.unref();
  }
  keys(ip, username) {
    const name = String(username).toLowerCase();
    return [`${clientKey(ip)}|${name}`, `*|${name}`];
  }
  count(key) {
    const e = this.attempts.get(key);
    if (!e) return 0;
    if (Date.now() - e.first > this.windowMs) { this.attempts.delete(key); return 0; }
    return e.count;
  }
  isBlocked(ip, username) {
    const [perClient, perName] = this.keys(ip, username);
    return this.count(perClient) >= this.max || this.count(perName) >= this.maxPerUsername;
  }
  /**
   * Count an attempt. Call it before the password check and take it back with undo() if the password
   * was right: otherwise many attempts sent at once would all pass before the first one is counted.
   */
  fail(ip, username) {
    // bounded memory: under a flood of made-up usernames, drop the oldest entries first
    if (this.attempts.size > 100000) {
      let drop = 20000;
      for (const k of this.attempts.keys()) { this.attempts.delete(k); if (--drop <= 0) break; }
    }
    for (const k of this.keys(ip, username)) {
      const e = this.attempts.get(k);
      if (!e || Date.now() - e.first > this.windowMs) this.attempts.set(k, { first: Date.now(), count: 1 });
      else e.count++;
    }
  }
  /** Take back an attempt that turned out not to be a wrong password. */
  undo(ip, username) {
    for (const k of this.keys(ip, username)) {
      const e = this.attempts.get(k);
      if (e && --e.count <= 0) this.attempts.delete(k);
    }
  }
  /** After a successful login: forget this client's failures (the per-username count stays). */
  reset(ip, username) { this.attempts.delete(this.keys(ip, username)[0]); }
}
