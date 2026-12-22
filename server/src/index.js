import http from 'node:http';
import { openDatabase, setSetting } from './db.js';
import { hashPassword, pruneSessions } from './auth.js';
import { createApp } from './app.js';
import { Realtime } from './realtime.js';
import { createPush } from './push.js';

const PORT = Number(process.env.PORT || 28100);
const DB_PATH = process.env.DB_PATH || './data/einkaufszettel.db';

const db = openDatabase(DB_PATH);

// Optional: create an admin account from the environment on start.
const { ADMIN_USERNAME, ADMIN_PASSWORD } = process.env;
if (ADMIN_USERNAME && ADMIN_PASSWORD) {
  if (ADMIN_PASSWORD.length < 12) {
    console.error('ADMIN_PASSWORD muss mindestens 12 Zeichen haben.');
    process.exit(1);
  }
  if (!/^[a-zA-Z0-9._-]{3,32}$/.test(ADMIN_USERNAME)) {
    console.error('ADMIN_USERNAME: 3–32 Zeichen, nur Buchstaben, Ziffern, Punkt, Minus, Unterstrich.');
    process.exit(1);
  }
  const existing = db.prepare('SELECT id, is_admin FROM users WHERE username = ?').get(ADMIN_USERNAME);
  if (!existing) {
    db.prepare('INSERT INTO users (username, display_name, password_hash, is_admin) VALUES (?, ?, ?, 1)')
      .run(ADMIN_USERNAME, ADMIN_USERNAME, await hashPassword(ADMIN_PASSWORD));
    console.log(`Admin-Konto „${ADMIN_USERNAME}“ angelegt.`);
  } else if (!existing.is_admin) {
    // Somebody else may have registered this name first: never hand out admin rights to an
    // account whose password did not come from here.
    console.warn(`Das Konto „${ADMIN_USERNAME}“ existiert bereits und ist kein Administrator. Es wird NICHT automatisch befördert. `
      + 'Vergib die Adminrechte im Admin-Bereich oder wähle einen anderen ADMIN_USERNAME.');
  }
}
const regOpen = (process.env.REGISTRATION_OPEN || '').trim().toLowerCase();
if (regOpen === 'true' || regOpen === 'false') {
  setSetting(db, 'registration_open', regOpen === 'true');
}
if (process.env.INSTANCE_NAME) setSetting(db, 'instance_name', process.env.INSTANCE_NAME);

pruneSessions(db);
setInterval(() => pruneSessions(db), 6 * 60 * 60 * 1000).unref();

const push = createPush({ db });
const realtime = new Realtime(db, push);
const app = createApp({ db, realtime, push });
const server = http.createServer({ requestTimeout: 30_000, headersTimeout: 15_000 }, app);
server.keepAliveTimeout = 65_000;
realtime.attach(server);

server.listen(PORT, () => console.log(`Einkaufszettel läuft auf Port ${PORT} (Datenbank: ${DB_PATH})`));

function shutdown() {
  console.log('Beende …');
  realtime.close();
  server.close(() => { db.close(); process.exit(0); });
  setTimeout(() => process.exit(0), 5000).unref();
}
process.on('SIGTERM', shutdown);
process.on('SIGINT', shutdown);
