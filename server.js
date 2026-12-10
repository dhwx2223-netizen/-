'use strict';

const crypto = require('node:crypto');
const http = require('node:http');
const path = require('node:path');
const express = require('express');
const { WebSocketServer, WebSocket } = require('ws');
require('dotenv').config();

const PORT = Number(process.env.PORT || 3000);
const HOST = process.env.HOST || '0.0.0.0';
const VIEWER_PIN = String(process.env.VIEWER_PIN || '');
const SESSION_TTL_MS = 15 * 60 * 1000;
const MAX_FRAME_BYTES = 850 * 1024;
const sessions = new Map();
const rateBuckets = new Map();
let nextPersonNumber = 1;

if (VIEWER_PIN.length < 10) {
  console.error('오류: .env의 VIEWER_PIN을 10자 이상의 임의 비밀번호로 설정하세요.');
  process.exit(1);
}

const app = express();
app.disable('x-powered-by');
app.set('trust proxy', 1);
app.use(express.json({ limit: '4kb' }));
app.use((req, res, next) => {
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('Referrer-Policy', 'no-referrer');
  res.setHeader('Permissions-Policy', 'camera=(), microphone=()');
  next();
});
app.use(express.static(path.join(__dirname, 'public'), { etag: false, maxAge: 0 }));

function safeEqual(a, b) {
  const aa = Buffer.from(String(a));
  const bb = Buffer.from(String(b));
  return aa.length === bb.length && crypto.timingSafeEqual(aa, bb);
}

function requireViewer(req, res, next) {
  const pin = req.get('x-viewer-pin') || '';
  if (!safeEqual(pin, VIEWER_PIN)) return res.status(401).json({ error: '관리자 비밀번호가 올바르지 않습니다.' });
  next();
}

function limited(req, res, next) {
  const key = req.ip || req.socket.remoteAddress || 'unknown';
  const now = Date.now();
  const bucket = rateBuckets.get(key) || { start: now, count: 0 };
  if (now - bucket.start > 60_000) {
    bucket.start = now;
    bucket.count = 0;
  }
  bucket.count += 1;
  rateBuckets.set(key, bucket);
  if (bucket.count > 40) return res.status(429).json({ error: '요청이 너무 많습니다. 잠시 후 다시 시도하세요.' });
  next();
}

function makeToken() { return crypto.randomBytes(32).toString('hex'); }
function makeCode() {
  let code;
  do { code = String(crypto.randomInt(10_000_000, 100_000_000)); } while (sessions.has(code));
  return code;
}

function getActiveSession(code) {
  const session = sessions.get(code);
  if (!session) return null;
  if (session.expiresAt < Date.now()) {
    closeSession(code, 'expired');
    return null;
  }
  return session;
}

function touch(session) { session.expiresAt = Date.now() + SESSION_TTL_MS; }

function closeSession(code, reason) {
  const session = sessions.get(code);
  if (!session) return;
  sessions.delete(code);
  try {
    if (session.viewer && session.viewer.readyState === WebSocket.OPEN) {
      session.viewer.send(JSON.stringify({ type: 'session-ended', reason }));
      session.viewer.close(1000, 'Session ended');
    }
  } catch (_) {}
  try {
    if (session.sender && session.sender.readyState === WebSocket.OPEN) {
      session.sender.send(JSON.stringify({ type: 'viewer-left' }));
      session.sender.close(1000, 'Session ended');
    }
  } catch (_) {}
}

app.get('/health', (_req, res) => res.json({ ok: true }));

// The Android sender calls this only after the device owner starts Android's screen-capture flow.
app.post('/api/create', limited, (req, res) => {
  const requestedName = String(req.body?.deviceName || '').trim().slice(0, 24);
  const deviceName = requestedName || `사람${nextPersonNumber++}`;
  if (sessions.size >= 500) return res.status(503).json({ error: '현재 공유 세션이 많습니다. 잠시 후 다시 시도해 주세요.' });
  const code = makeCode();
  const senderToken = makeToken();
  sessions.set(code, {
    code, deviceName, senderToken, viewerToken: null,
    sender: null, viewer: null, createdAt: Date.now(), lastFrameAt: null,
    expiresAt: Date.now() + SESSION_TTL_MS,
  });
  res.json({ code, senderToken, expiresInSeconds: SESSION_TTL_MS / 1000 });
});

app.get('/api/devices', limited, requireViewer, (_req, res) => {
  const devices = [];
  for (const session of sessions.values()) {
    if (session.expiresAt < Date.now()) continue;
    if (!session.sender || session.sender.readyState !== WebSocket.OPEN) continue;
    devices.push({
      code: session.code,
      name: session.deviceName,
      status: session.viewer && session.viewer.readyState === WebSocket.OPEN ? '시청 중' : '공유 중',
      startedAt: session.createdAt,
      lastFrameAt: session.lastFrameAt,
    });
  }
  devices.sort((a, b) => a.name.localeCompare(b.name, 'ko') || a.startedAt - b.startedAt);
  res.json({ devices });
});

app.post('/api/join', limited, requireViewer, (req, res) => {
  const code = String(req.body?.code || '');
  if (!/^\d{8}$/.test(code)) return res.status(400).json({ error: '8자리 코드가 필요합니다.' });
  const session = getActiveSession(code);
  if (!session || !session.sender || session.sender.readyState !== WebSocket.OPEN) {
    return res.status(404).json({ error: '현재 공유 중인 기기를 찾지 못했습니다.' });
  }
  if (session.viewer && session.viewer.readyState === WebSocket.OPEN) {
    return res.status(409).json({ error: '이미 다른 화면보기 기기가 연결되어 있습니다.' });
  }
  session.viewerToken = makeToken();
  touch(session);
  res.json({ viewerToken: session.viewerToken, deviceName: session.deviceName });
});

const server = http.createServer(app);
const wss = new WebSocketServer({ noServer: true, maxPayload: MAX_FRAME_BYTES, perMessageDeflate: false });

server.on('upgrade', (request, socket, head) => {
  let parsed;
  try { parsed = new URL(request.url, 'http://localhost'); }
  catch (_) { socket.destroy(); return; }
  if (parsed.pathname !== '/ws') { socket.destroy(); return; }
  const role = parsed.searchParams.get('role');
  const code = parsed.searchParams.get('code');
  const token = parsed.searchParams.get('token');
  const session = getActiveSession(code || '');
  const valid = session && (
    (role === 'sender' && token === session.senderToken) ||
    (role === 'viewer' && session.viewerToken && token === session.viewerToken)
  );
  if (!valid) { socket.write('HTTP/1.1 401 Unauthorized\r\n\r\n'); socket.destroy(); return; }
  if ((role === 'sender' && session.sender) || (role === 'viewer' && session.viewer)) {
    socket.write('HTTP/1.1 409 Conflict\r\n\r\n'); socket.destroy(); return;
  }
  wss.handleUpgrade(request, socket, head, (ws) => {
    ws.role = role;
    ws.roomCode = code;
    ws.isAlive = true;
    ws.on('pong', () => { ws.isAlive = true; });
    if (role === 'sender') {
      session.sender = ws;
      if (session.viewer && session.viewer.readyState === WebSocket.OPEN) {
        session.viewer.send(JSON.stringify({ type: 'sender-ready' }));
        ws.send(JSON.stringify({ type: 'viewer-ready' }));
      }
    } else {
      session.viewer = ws;
      if (session.sender && session.sender.readyState === WebSocket.OPEN) {
        session.sender.send(JSON.stringify({ type: 'viewer-ready' }));
        ws.send(JSON.stringify({ type: 'sender-ready' }));
      } else {
        ws.send(JSON.stringify({ type: 'waiting-for-sender' }));
      }
    }
    ws.on('message', (data, isBinary) => {
      const active = getActiveSession(ws.roomCode);
      if (!active) return;
      touch(active);
      if (ws.role === 'sender' && isBinary) {
        if (data.length > MAX_FRAME_BYTES) return;
        active.lastFrameAt = Date.now();
        if (active.viewer && active.viewer.readyState === WebSocket.OPEN && active.viewer.bufferedAmount < 2 * 1024 * 1024) {
          active.viewer.send(data, { binary: true });
        }
      }
      // Viewer input is intentionally never forwarded to the phone.
    });
    ws.on('close', () => {
      const active = sessions.get(ws.roomCode);
      if (!active) return;
      if (ws.role === 'viewer') {
        active.viewer = null;
        active.viewerToken = null;
        if (active.sender && active.sender.readyState === WebSocket.OPEN) active.sender.send(JSON.stringify({ type: 'viewer-left' }));
      } else {
        active.sender = null;
        if (active.viewer && active.viewer.readyState === WebSocket.OPEN) active.viewer.send(JSON.stringify({ type: 'sender-ended' }));
        closeSession(ws.roomCode, 'sender-ended');
      }
    });
  });
});

const heartbeat = setInterval(() => {
  for (const ws of wss.clients) {
    if (ws.isAlive === false) { ws.terminate(); continue; }
    ws.isAlive = false;
    ws.ping();
  }
}, 25_000);
const expiryTimer = setInterval(() => {
  const now = Date.now();
  for (const [code, session] of sessions.entries()) if (session.expiresAt < now) closeSession(code, 'expired');
  for (const [key, bucket] of rateBuckets.entries()) if (now - bucket.start > 120_000) rateBuckets.delete(key);
}, 30_000);

server.listen(PORT, HOST, () => {
  console.log(`Relay listening on ${HOST}:${PORT}`);
  console.log('Open the viewer site over HTTPS after deployment.');
});
function shutdown() {
  clearInterval(heartbeat);
  clearInterval(expiryTimer);
  for (const code of sessions.keys()) closeSession(code, 'server-shutdown');
  server.close(() => process.exit(0));
}
process.on('SIGINT', shutdown);
process.on('SIGTERM', shutdown);
