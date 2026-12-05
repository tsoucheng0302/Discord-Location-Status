const http = require('node:http');
const crypto = require('node:crypto');
const os = require('node:os');
const RPC = require('discord-rpc');

const appIdIndex = process.argv.indexOf('--app-id');
const appId = appIdIndex >= 0 ? process.argv[appIdIndex + 1] : undefined;
if (!appId) { console.error('Usage: npm start -- --app-id YOUR_DISCORD_APPLICATION_ID'); process.exit(1); }

RPC.register(appId);
const client = new RPC.Client({ transport: 'ipc' });
const token = crypto.randomBytes(24).toString('hex');
const port = Number(process.env.PORT || 47831);
let connected = false;
client.on('ready', () => { connected = true; console.log('Connected to Discord Rich Presence.'); });
client.on('disconnected', () => { connected = false; });
client.login({ clientId: appId }).catch(() => console.error('Discord is not running. Start Discord Desktop, then restart this bridge.'));

const ips = Object.values(os.networkInterfaces()).flat().filter((n) => n && n.family === 'IPv4' && !n.internal).map((n) => n.address);
const server = http.createServer((req, res) => {
  res.setHeader('Access-Control-Allow-Methods', 'POST, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type, Authorization');
  if (req.method === 'OPTIONS') { res.writeHead(204).end(); return; }
  if (req.method !== 'POST' || req.url !== '/location') { res.writeHead(404).end(); return; }
  if (req.headers.authorization !== 'Bearer ' + token) { res.writeHead(401).end(); return; }
  let body = '';
  req.on('data', (chunk) => { body += chunk; if (body.length > 8192) req.destroy(); });
  req.on('end', () => {
    try {
      const data = JSON.parse(body);
      if (!data.active) { if (connected) client.clearActivity(); res.writeHead(204).end(); return; }
      const labels = [data.city, data.district, data.country].filter((x) => typeof x === 'string' && x.trim()).map((x) => x.trim().slice(0, 100));
      const coords = typeof data.coordinates === 'string' ? data.coordinates.slice(0, 48) : '';
      if (!labels.length && !coords) { res.writeHead(400).end('No fields selected'); return; }
      if (!connected) { res.writeHead(503).end('Discord is not connected'); return; }
      client.setActivity({ details: labels.join(' · ').slice(0, 128) || 'Location sharing', state: coords ? '📍 ' + coords : 'Location sharing', instance: false });
      res.writeHead(204).end();
    } catch { res.writeHead(400).end('Invalid JSON'); }
  });
});

server.listen(port, '0.0.0.0', () => {
  console.log('Discord Location Status bridge');
  console.log('Pairing token: ' + token);
  console.log('Android URL: ' + (ips[0] ? 'http://' + ips[0] + ':' + port : 'http://COMPUTER-LAN-IP:' + port));
  console.log('Keep this terminal private. Press Ctrl+C to stop.');
});

function stop() {
  if (connected) client.clearActivity();
  server.close(() => process.exit(0));
  setTimeout(() => process.exit(0), 1500).unref();
}
process.on('SIGINT', stop);
process.on('SIGTERM', stop);
