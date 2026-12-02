'use strict';
// MC LAN Hub - server trung gian. Không cần thư viện ngoài.

const http = require('http');

const PORT = parseInt(process.env.PORT || '3000', 10);
const HOST_TOKEN = process.env.HOST_TOKEN || '';
const TTL_MS = 20000;      // world không có heartbeat trong 20 giây sẽ bị xóa
const MAX_WORLDS = 200;

if (!HOST_TOKEN) {
  console.error('Thiếu biến môi trường HOST_TOKEN. Ví dụ: HOST_TOKEN=matkhau123 node server.js');
  process.exit(1);
}

// key = "address:port" -> { name, address, port, lastSeen }
const worlds = new Map();

function cleanup() {
  const now = Date.now();
  for (const [key, w] of worlds) {
    if (now - w.lastSeen > TTL_MS) worlds.delete(key);
  }
}
setInterval(cleanup, 5000).unref();

function send(res, status, body) {
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Headers': 'Content-Type, X-Token',
    'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
  });
  res.end(status === 204 ? '' : JSON.stringify(body));
}

function readBody(req, limit = 4096) {
  return new Promise((resolve, reject) => {
    let data = '';
    req.on('data', (chunk) => {
      data += chunk;
      if (data.length > limit) {
        reject(new Error('body quá lớn'));
        req.destroy();
      }
    });
    req.on('end', () => resolve(data));
    req.on('error', reject);
  });
}

function validate(body) {
  const name = String(body.name ?? '')
    .replace(/[\x00-\x1f]/g, '')
    .trim()
    .slice(0, 64);
  const address = String(body.address ?? '').trim();
  const port = Number(body.port);

  if (!name) return { error: 'name trống' };
  if (!/^[A-Za-z0-9.\-]{1,255}$/.test(address)) return { error: 'address không hợp lệ' };
  if (!Number.isInteger(port) || port < 1 || port > 65535) return { error: 'port không hợp lệ' };
  return { world: { name, address, port } };
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost');

  if (req.method === 'OPTIONS') return send(res, 204, {});

  if (req.method === 'GET' && url.pathname === '/') {
    return send(res, 200, { ok: true, service: 'mc-lan-hub' });
  }

  if (req.method === 'GET' && url.pathname === '/api/worlds') {
    cleanup();
    const list = [...worlds.values()]
      .sort((a, b) => b.lastSeen - a.lastSeen)
      .map(({ name, address, port, lastSeen }) => ({ name, address, port, lastSeen }));
    return send(res, 200, { count: list.length, worlds: list });
  }

  if (req.method === 'POST' && (url.pathname === '/api/announce' || url.pathname === '/api/remove')) {
    if (req.headers['x-token'] !== HOST_TOKEN) {
      return send(res, 401, { error: 'sai token' });
    }

    let body;
    try {
      body = JSON.parse(await readBody(req));
    } catch (e) {
      return send(res, 400, { error: 'JSON không hợp lệ hoặc quá lớn' });
    }

    const v = validate(body);
    if (v.error) return send(res, 400, { error: v.error });

    const key = `${v.world.address}:${v.world.port}`;

    if (url.pathname === '/api/remove') {
      worlds.delete(key);
      return send(res, 200, { ok: true });
    }

    if (!worlds.has(key) && worlds.size >= MAX_WORLDS) {
      return send(res, 503, { error: 'quá nhiều world' });
    }

    worlds.set(key, { ...v.world, lastSeen: Date.now() });
    return send(res, 200, { ok: true });
  }

  send(res, 404, { error: 'không tìm thấy' });
});

server.listen(PORT, () => {
  console.log(`MC LAN Hub server chạy tại cổng ${PORT}`);
});
