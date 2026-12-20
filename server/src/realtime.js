import { WebSocketServer } from 'ws';
import { userForToken } from './auth.js';

/**
 * Live updates: every logged-in client opens a WebSocket on /api/ws?token=...
 * The server only sends small "something changed" events; clients refetch.
 */
export class Realtime {
  constructor(db) {
    this.db = db;
    this.sockets = new Map(); // userId -> Set<WebSocket>
    this.wss = new WebSocketServer({
      noServer: true,
      maxPayload: 1024,
      // client sends ["einkaufszettel", <token>]; we answer with "einkaufszettel"
      handleProtocols: (protocols) => (protocols.has('einkaufszettel') ? 'einkaufszettel' : false),
    });
  }

  attach(server) {
    server.on('upgrade', (req, socket, head) => {
      const url = new URL(req.url, 'http://localhost');
      if (url.pathname !== '/api/ws') { socket.destroy(); return; }
      // Token comes in the Sec-WebSocket-Protocol header so it never appears in URLs or proxy logs
      const protocols = String(req.headers['sec-websocket-protocol'] || '').split(',').map((p) => p.trim());
      const token = protocols.find((p) => p && p !== 'einkaufszettel');
      const user = userForToken(this.db, token);
      if (!user) {
        socket.write('HTTP/1.1 401 Unauthorized\r\n\r\n');
        socket.destroy();
        return;
      }
      this.wss.handleUpgrade(req, socket, head, (ws) => this.register(user.id, ws));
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

  register(userId, ws) {
    ws.isAlive = true;
    ws.userId = userId;
    ws.on('pong', () => { ws.isAlive = true; });
    ws.on('message', (data) => {
      if (String(data) === 'ping') ws.send('pong');
    });
    ws.on('close', () => {
      const set = this.sockets.get(userId);
      if (set) { set.delete(ws); if (!set.size) this.sockets.delete(userId); }
    });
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
  }

  /** The set of lists a user sees changed (joined, left, deleted, invitations). */
  userChanged(userId) {
    this.sendToUser(userId, { type: 'lists' });
  }

  disconnectUser(userId) {
    const set = this.sockets.get(userId);
    if (!set) return;
    for (const ws of set) ws.close(4001, 'logged out');
  }

  close() {
    clearInterval(this.pingTimer);
    for (const set of this.sockets.values()) for (const ws of set) ws.terminate();
    this.wss.close();
  }
}
