import { WebSocketServer } from 'ws';
import { userForToken, hashToken } from './auth.js';

const MAX_SOCKETS_PER_USER = 10;
const MAX_SOCKETS_TOTAL = 1000;

function reject(socket, status) {
  socket.on('error', () => {});
  socket.end(`HTTP/1.1 ${status}\r\nConnection: close\r\nContent-Length: 0\r\n\r\n`, () => socket.destroy());
}

/**
 * Live updates: every logged-in client opens a WebSocket on /api/ws and sends its
 * session token in the Sec-WebSocket-Protocol header.
 * The server only sends small "something changed" events; clients refetch.
 */
export class Realtime {
  /** @param push optional: also wakes the phones of these users, see push.js */
  constructor(db, push = null) {
    this.db = db;
    this.push = push;
    this.sockets = new Map(); // userId -> Set<WebSocket>
    this.total = 0;
    this.wss = new WebSocketServer({
      noServer: true,
      maxPayload: 1024,
      // client sends ["einkaufszettel", <token>]; we answer with "einkaufszettel"
      handleProtocols: (protocols) => (protocols.has('einkaufszettel') ? 'einkaufszettel' : false),
    });
  }

  attach(server) {
    // This runs outside of Express: an exception here would end the whole process.
    server.on('upgrade', (req, socket, head) => {
      try {
        this.handleUpgrade(req, socket, head);
      } catch {
        socket.destroy();
      }
    });
    // keep connections alive behind proxies
    this.pingTimer = setInterval(() => {
      for (const set of this.sockets.values()) {
        for (const ws of set) {
          if (ws.isAlive === false) { ws.terminate(); continue; }
          ws.isAlive = false;
          ws.ping();
        }
      }
    }, 30000);
    this.pingTimer.unref();
  }

  handleUpgrade(req, socket, head) {
    // Compare the raw path: req.url comes straight from the client and need not be a valid URL.
    const path = String(req.url || '').split('?', 1)[0];
    if (path !== '/api/ws') { socket.destroy(); return; }
    // Token comes in the Sec-WebSocket-Protocol header so it never appears in URLs or proxy logs
    const protocols = String(req.headers['sec-websocket-protocol'] || '').split(',').map((p) => p.trim());
    const token = protocols.find((p) => p && p !== 'einkaufszettel');
    const user = userForToken(this.db, token);
    if (!user) return reject(socket, '401 Unauthorized');
    if (this.total >= MAX_SOCKETS_TOTAL || (this.sockets.get(user.id)?.size || 0) >= MAX_SOCKETS_PER_USER) {
      return reject(socket, '429 Too Many Requests');
    }
    const session = hashToken(token);
    this.wss.handleUpgrade(req, socket, head, (ws) => this.register(user.id, ws, session));
  }

  register(userId, ws, session = null) {
    ws.isAlive = true;
    ws.userId = userId;
    ws.session = session;
    // Without a listener an 'error' event (oversized or malformed frame) is thrown and ends the process.
    ws.on('error', () => {}); // ws closes the connection itself
    ws.on('pong', () => { ws.isAlive = true; });
    ws.on('message', (data) => {
      if (String(data) === 'ping' && ws.readyState === ws.OPEN) ws.send('pong');
    });
    ws.on('close', () => {
      this.total--;
      const set = this.sockets.get(userId);
      if (set) { set.delete(ws); if (!set.size) this.sockets.delete(userId); }
    });
    this.total++;
    if (!this.sockets.has(userId)) this.sockets.set(userId, new Set());
    this.sockets.get(userId).add(ws);
    ws.send(JSON.stringify({ type: 'hello' }));
  }

  sendToUser(userId, event) {
    const set = this.sockets.get(userId);
    if (!set) return;
    const msg = JSON.stringify(event);
    for (const ws of set) if (ws.readyState === ws.OPEN) ws.send(msg);
  }

  memberIds(listId) {
    return this.db.prepare('SELECT user_id FROM list_members WHERE list_id = ?').all(listId).map((r) => r.user_id);
  }

  /** Items or list metadata changed: tell every member. */
  listChanged(listId, extraUserIds = []) {
    const ids = new Set([...this.memberIds(listId), ...extraUserIds]);
    for (const id of ids) this.sendToUser(id, { type: 'list', listId });
    this.push?.notify(ids);
  }

  /** The set of lists a user sees changed (joined, left, deleted, invitations). */
  userChanged(userId) {
    this.sendToUser(userId, { type: 'lists' });
    this.push?.notify([userId]);
  }

  /** Close all live connections of a user; `exceptSession` (token hash) keeps the caller's own session connected. */
  disconnectUser(userId, exceptSession = null) {
    const set = this.sockets.get(userId);
    if (!set) return;
    for (const ws of set) if (!exceptSession || ws.session !== exceptSession) ws.close(4001, 'logged out');
  }

  /** Close the live connections that were opened with one session token (given as its hash). */
  disconnectSession(userId, session) {
    const set = this.sockets.get(userId);
    if (!set) return;
    for (const ws of set) if (ws.session === session) ws.close(4001, 'logged out');
  }

  close() {
    clearInterval(this.pingTimer);
    for (const set of this.sockets.values()) for (const ws of set) ws.terminate();
    this.wss.close();
  }
}
