/**
 * Modular Hospital Management System - Pure Frontend & API Proxy Server
 * Zero local database dependencies. All data & business logic live in backend/ (PostgreSQL + Spring Boot).
 */
const http = require('node:http');
const https = require('node:https');
const fs = require('node:fs');
const path = require('node:path');
const { URL } = require('node:url');

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.gif': 'image/gif',
  '.svg': 'image/svg+xml',
  '.ico': 'image/x-icon',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2'
};

function createHandler(customOptions = {}) {
  const staticDir = customOptions.staticDir || path.join(__dirname, 'public');
  const backendUrl = customOptions.backendUrl || process.env.BACKEND_URL || 'http://127.0.0.1:8080';
  const targetBase = new URL(backendUrl);

  return (req, res) => {
    const reqUrl = req.url || '/';
    const parsedUrl = new URL(reqUrl, 'http://localhost');
    const pathname = parsedUrl.pathname;

    // Frontend-only health probe
    if (req.method === 'GET' && pathname === '/frontend-health') {
      res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
      res.end(JSON.stringify({
        status: 'UP',
        mode: 'frontend-only',
        backendUrl,
        timestamp: new Date().toISOString()
      }));
      return;
    }

    // Proxy all /api/* requests to the Spring Boot backend
    if (pathname.startsWith('/api/')) {
      proxyToBackend(req, res, targetBase, reqUrl);
      return;
    }

    // Serve static frontend files from public/
    serveStaticFile(staticDir, pathname, res);
  };
}

function createServer(customOptions = {}) {
  const server = http.createServer(createHandler(customOptions));
  return { server };
}

function proxyToBackend(clientReq, clientRes, targetBase, reqUrl) {
  const isHttps = targetBase.protocol === 'https:';
  const transport = isHttps ? https : http;
  const targetPort = targetBase.port || (isHttps ? 443 : 80);

  const headers = { ...clientReq.headers, host: targetBase.host };
  const proxyReq = transport.request({
    hostname: targetBase.hostname,
    port: targetPort,
    path: reqUrl,
    method: clientReq.method,
    headers
  }, (proxyRes) => {
    clientRes.writeHead(proxyRes.statusCode || 502, proxyRes.headers);
    proxyRes.pipe(clientRes, { end: true });
  });

  proxyReq.on('error', (err) => {
    if (!clientRes.writableEnded) {
      clientRes.writeHead(502, { 'Content-Type': 'application/json; charset=utf-8' });
      clientRes.end(JSON.stringify({
        success: false,
        error: 'Backend service unavailable',
        details: err.message
      }));
    }
  });

  clientReq.pipe(proxyReq, { end: true });
}

function serveStaticFile(staticDir, pathname, res) {
  const safePath = path.normalize(decodeURIComponent(pathname)).replace(/^(\.\.[/\\])+/, '');
  let filePath = path.join(staticDir, safePath === '/' ? 'index.html' : safePath);

  if (!filePath.startsWith(path.resolve(staticDir))) {
    res.writeHead(403, { 'Content-Type': 'text/plain; charset=utf-8' });
    res.end('Forbidden');
    return;
  }

  fs.stat(filePath, (err, stats) => {
    if (err || !stats.isFile()) {
      // SPA fallback to index.html for frontend routes
      filePath = path.join(staticDir, 'index.html');
    }

    fs.readFile(filePath, (readErr, content) => {
      if (readErr) {
        res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
        res.end('Not Found');
        return;
      }

      const ext = path.extname(filePath).toLowerCase();
      const contentType = MIME_TYPES[ext] || 'application/octet-stream';
      res.writeHead(200, {
        'Content-Type': contentType,
        'X-Content-Type-Options': 'nosniff',
        'X-Frame-Options': 'SAMEORIGIN'
      });
      res.end(content);
    });
  });
}

if (require.main === module) {
  const { server } = createServer();
  const PORT = parseInt(process.env.PORT, 10) || 3000;
  const HOST = process.env.HOST || '0.0.0.0';

  server.listen(PORT, HOST, () => {
    console.log(`[HMS-FRONTEND] Serving public/ on http://${HOST === '0.0.0.0' ? 'localhost' : HOST}:${PORT} (zero local DB; proxying /api to ${process.env.BACKEND_URL || 'http://127.0.0.1:8080'})`);
  });
}

module.exports = { createServer, createHandler };
