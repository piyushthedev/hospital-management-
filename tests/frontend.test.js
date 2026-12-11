const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const { EventEmitter } = require('node:events');
const { createHandler } = require('../server');

function invokeHandler(handler, method, url) {
  return new Promise((resolve) => {
    const req = new EventEmitter();
    req.method = method;
    req.url = url;
    req.headers = {};

    const chunks = [];
    const res = {
      statusCode: 200,
      headers: {},
      writableEnded: false,
      writeHead(code, hdrs = {}) {
        this.statusCode = code;
        this.headers = { ...this.headers, ...hdrs };
      },
      end(chunk) {
        if (chunk) chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(String(chunk)));
        this.writableEnded = true;
        resolve({
          status: this.statusCode,
          headers: this.headers,
          body: Buffer.concat(chunks).toString('utf8')
        });
      }
    };

    handler(req, res);
  });
}

test('Frontend has zero SQLite or database dependencies', () => {
  const serverSource = fs.readFileSync(path.join(__dirname, '../server.js'), 'utf8');
  assert.ok(!serverSource.includes('node:sqlite'), 'server.js must not import node:sqlite');
  assert.ok(!serverSource.includes('hospital.db'), 'server.js must not reference hospital.db');
  assert.ok(!fs.existsSync(path.join(__dirname, '../data/hospital.db')), 'data/hospital.db must not exist in frontend');
  assert.ok(!fs.existsSync(path.join(__dirname, '../src')), 'src/ database modules must not exist in frontend');

  const apiJs = fs.readFileSync(path.join(__dirname, '../public/js/api.js'), 'utf8');
  assert.ok(apiJs.includes("const API_BASE = '/api'"), 'Frontend API client must route via /api');
});

test('Frontend handler serves static UI assets and health probe cleanly', async () => {
  const handler = createHandler({ backendUrl: 'http://127.0.0.1:8080' });

  const htmlRes = await invokeHandler(handler, 'GET', '/');
  assert.strictEqual(htmlRes.status, 200);
  assert.ok(htmlRes.headers['Content-Type'].includes('text/html'));
  assert.ok(htmlRes.body.includes('Metropolitan General'));

  const cssRes = await invokeHandler(handler, 'GET', '/css/styles.css');
  assert.strictEqual(cssRes.status, 200);
  assert.ok(cssRes.headers['Content-Type'].includes('text/css'));

  const healthRes = await invokeHandler(handler, 'GET', '/frontend-health');
  assert.strictEqual(healthRes.status, 200);
  const parsed = JSON.parse(healthRes.body);
  assert.strictEqual(parsed.status, 'UP');
  assert.strictEqual(parsed.mode, 'frontend-only');
  assert.strictEqual(parsed.backendUrl, 'http://127.0.0.1:8080');
});

test('Frontend handler prevents directory traversal outside public/', async () => {
  const handler = createHandler({ backendUrl: 'http://127.0.0.1:8080' });
  const res = await invokeHandler(handler, 'GET', '/../server.js');
  assert.ok(!res.body.includes('proxyToBackend'), 'Must never expose server.js source');
});
