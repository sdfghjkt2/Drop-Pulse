const http = require('http');
const fs = require('fs/promises');
const path = require('path');
const crypto = require('crypto');

const { JsonStore } = require('./src/store');
const { isValidFlipkartUrl, normalizeUrl, scrapeFlipkartProduct, titleFromUrlSlug } = require('./src/scraper');
const { SseHub } = require('./src/sse');
const { PriceTrackerScheduler } = require('./src/scheduler');

const PORT = Number(process.env.PORT || 3000);
const HOST = process.env.HOST || '0.0.0.0';
const PUBLIC_DIR = path.join(__dirname, 'public');

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
};

function sendJson(res, statusCode, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    'Content-Type': 'application/json; charset=utf-8',
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Methods': 'GET, POST, PATCH, DELETE, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type, Accept',
    'Cache-Control': 'no-store',
  });
  res.end(body);
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    let raw = '';
    req.on('data', (chunk) => {
      raw += chunk;
      if (raw.length > 1024 * 1024) {
        reject(new Error('Payload too large'));
        req.destroy();
      }
    });
    req.on('end', () => {
      if (!raw.trim()) return resolve({});
      try {
        resolve(JSON.parse(raw));
      } catch {
        reject(new Error('Invalid JSON request body'));
      }
    });
    req.on('error', reject);
  });
}

async function serveStatic(res, filePath) {
  try {
    const ext = path.extname(filePath);
    const content = await fs.readFile(filePath);
    res.writeHead(200, {
      'Content-Type': MIME_TYPES[ext] || 'application/octet-stream',
      'Cache-Control': 'no-cache',
    });
    res.end(content);
  } catch {
    sendJson(res, 404, { error: 'Not found' });
  }
}

async function main() {
  const store = new JsonStore();
  await store.init();

  const sseHub = new SseHub();
  const scheduler = new PriceTrackerScheduler(store, sseHub);

  await store.addLog('info', `DropPulse server started on http://${HOST}:${PORT}`);
  scheduler.start();

  const server = http.createServer(async (req, res) => {
    const parsedUrl = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
    const pathname = parsedUrl.pathname;
    const method = req.method.toUpperCase();

    if (method === 'OPTIONS') {
      res.writeHead(204, {
        'Access-Control-Allow-Origin': '*',
        'Access-Control-Allow-Methods': 'GET, POST, PATCH, DELETE, OPTIONS',
        'Access-Control-Allow-Headers': 'Content-Type, Accept',
      });
      return res.end();
    }

    try {
      // Static web dashboard files
      if (method === 'GET' && (pathname === '/' || pathname === '/index.html')) {
        return serveStatic(res, path.join(PUBLIC_DIR, 'index.html'));
      }
      if (method === 'GET' && pathname === '/styles.css') {
        return serveStatic(res, path.join(PUBLIC_DIR, 'styles.css'));
      }
      if (method === 'GET' && pathname === '/app.js') {
        return serveStatic(res, path.join(PUBLIC_DIR, 'app.js'));
      }

      // Health & Status
      if (method === 'GET' && pathname === '/api/health') {
        return sendJson(res, 200, {
          ok: true,
          name: 'DropPulse Server',
          version: '1.0.0',
          time: Date.now(),
        });
      }

      if (method === 'GET' && pathname === '/api/status') {
        return sendJson(res, 200, scheduler.getStatus());
      }

      // Server-Sent Events real-time stream
      if (method === 'GET' && pathname === '/api/events') {
        sseHub.addClient(res, { status: scheduler.getStatus() });
        scheduler.broadcastStatus();
        return;
      }

      // Update server config (scrape interval, auto-scrape toggle)
      if (method === 'PATCH' && pathname === '/api/config') {
        const body = await readBody(req);
        const config = await store.updateConfig(body);
        await store.addLog(
          'info',
          `Config updated: interval=${config.intervalSeconds}s, autoScrape=${config.autoScrapeEnabled}`
        );
        scheduler.reschedule();
        return sendJson(res, 200, { config, status: scheduler.getStatus() });
      }

      // List all tracked products
      if (method === 'GET' && pathname === '/api/products') {
        return sendJson(res, 200, {
          products: store.getProducts(),
          status: scheduler.getStatus(),
        });
      }

      // Add a new Flipkart product to track
      if (method === 'POST' && pathname === '/api/products') {
        const body = await readBody(req);
        const rawUrl = (body.url || '').trim();
        const targetPrice = Math.round(Number(body.targetPrice));

        if (!isValidFlipkartUrl(rawUrl)) {
          return sendJson(res, 400, {
            error: 'Please enter a valid Flipkart product URL (e.g. https://www.flipkart.com/...).',
          });
        }
        if (!Number.isFinite(targetPrice) || targetPrice <= 0) {
          return sendJson(res, 400, { error: 'Target price threshold must be a positive number in ₹.' });
        }

        const cleanUrl = normalizeUrl(rawUrl);
        const scrape = await scrapeFlipkartProduct(cleanUrl);
        const now = Date.now();

        const manualInitialPrice = Number(body.initialPrice);
        const resolvedPrice =
          scrape.ok && scrape.price > 0
            ? scrape.price
            : Number.isFinite(manualInitialPrice) && manualInitialPrice > 0
            ? Math.round(manualInitialPrice)
            : targetPrice;

        const resolvedMrp =
          scrape.ok && scrape.mrp >= resolvedPrice
            ? scrape.mrp
            : Number.isFinite(Number(body.mrp)) && Number(body.mrp) >= resolvedPrice
            ? Math.round(Number(body.mrp))
            : resolvedPrice;

        const resolvedTitle =
          (body.title && String(body.title).trim()) ||
          scrape.title ||
          titleFromUrlSlug(cleanUrl);

        const product = {
          id: crypto.randomUUID(),
          url: scrape.url || cleanUrl,
          title: resolvedTitle,
          imageUrl: (body.imageUrl && String(body.imageUrl).trim()) || scrape.imageUrl || '',
          currentPrice: resolvedPrice,
          previousPrice: resolvedPrice,
          mrp: resolvedMrp,
          targetPrice,
          lowestPrice: resolvedPrice,
          highestPrice: resolvedPrice,
          alertOnAnyDrop: body.alertOnAnyDrop !== undefined ? Boolean(body.alertOnAnyDrop) : true,
          isTrackingActive: true,
          lastCheckedAt: now,
          lastStatus: scrape.ok ? 'ok' : scrape.status || 'blocked',
          lastErrorMessage: scrape.ok ? null : scrape.error || null,
          createdAt: now,
          priceHistory: [
            {
              timestamp: now,
              price: resolvedPrice,
              source: scrape.ok ? 'live_scrape' : 'initial',
            },
          ],
        };

        await store.addProduct(product);
        await store.addLog(
          scrape.ok ? 'info' : 'warn',
          scrape.ok
            ? `Added [${product.title}] at ₹${resolvedPrice.toLocaleString('en-IN')} (target ₹${targetPrice.toLocaleString('en-IN')})`
            : `Added [${product.title}] with fallback price ₹${resolvedPrice.toLocaleString('en-IN')} (${scrape.error})`,
          product.id
        );

        sseHub.broadcast('product_added', { product });

        // If initial live scraped price is already at or below target, notify immediately
        let initialAlert = null;
        if (scrape.ok && resolvedPrice <= targetPrice) {
          const resAlert = await scheduler.triggerManualAlert(
            product.id,
            `Live price ₹${resolvedPrice.toLocaleString('en-IN')} is already at or below your target ₹${targetPrice.toLocaleString('en-IN')}!`
          );
          initialAlert = resAlert?.alert || null;
        } else {
          scheduler.broadcastStatus();
        }

        return sendJson(res, 201, { product, alert: initialAlert, scrapeOk: scrape.ok });
      }

      // Trigger scrape across all active items
      if (method === 'POST' && pathname === '/api/scrape-all') {
        const result = await scheduler.checkAllProducts('manual_check');
        return sendJson(res, 200, {
          ...result,
          products: store.getProducts(),
          status: scheduler.getStatus(),
        });
      }

      // Alerts endpoints
      if (method === 'GET' && pathname === '/api/alerts') {
        return sendJson(res, 200, { alerts: store.getAlerts() });
      }
      if (method === 'POST' && pathname === '/api/alerts/read-all') {
        const alerts = await store.markAllAlertsRead();
        scheduler.broadcastStatus();
        return sendJson(res, 200, { alerts });
      }
      if (method === 'DELETE' && pathname === '/api/alerts') {
        await store.clearAlerts();
        scheduler.broadcastStatus();
        return sendJson(res, 200, { ok: true });
      }

      // Product-specific routes: /api/products/:id[/action]
      const productMatch = pathname.match(/^\/api\/products\/([^/]+)(?:\/([^/]+))?$/);
      if (productMatch) {
        const productId = decodeURIComponent(productMatch[1]);
        const action = productMatch[2] || null;
        const existing = store.getProductById(productId);

        if (!existing) {
          return sendJson(res, 404, { error: 'Tracked product not found.' });
        }

        if (!action && method === 'GET') {
          return sendJson(res, 200, { product: existing });
        }

        if (!action && method === 'PATCH') {
          const body = await readBody(req);
          const now = Date.now();
          let priceChangedManually = false;

          const updated = await store.updateProduct(productId, (curr) => {
            const next = { ...curr };
            if (body.title !== undefined && String(body.title).trim()) {
              next.title = String(body.title).trim();
            }
            if (body.targetPrice !== undefined) {
              const tp = Math.round(Number(body.targetPrice));
              if (Number.isFinite(tp) && tp > 0) next.targetPrice = tp;
            }
            if (body.alertOnAnyDrop !== undefined) {
              next.alertOnAnyDrop = Boolean(body.alertOnAnyDrop);
            }
            if (body.isTrackingActive !== undefined) {
              next.isTrackingActive = Boolean(body.isTrackingActive);
            }
            if (body.currentPrice !== undefined) {
              const cp = Math.round(Number(body.currentPrice));
              if (Number.isFinite(cp) && cp > 0 && cp !== curr.currentPrice) {
                priceChangedManually = true;
                next.previousPrice = curr.currentPrice;
                next.currentPrice = cp;
                next.mrp = Math.max(curr.mrp || cp, cp);
                next.priceHistory = [...(curr.priceHistory || []), { timestamp: now, price: cp, source: 'manual_edit' }];
                const prices = next.priceHistory.map((p) => p.price);
                next.lowestPrice = Math.min(...prices);
                next.highestPrice = Math.max(...prices);
                next.lastCheckedAt = now;
                next.lastStatus = 'ok';
                next.lastErrorMessage = null;
              }
            }
            return next;
          });

          await store.addLog('info', `Updated [${updated.title}] (target ₹${updated.targetPrice.toLocaleString('en-IN')})`, productId);
          sseHub.broadcast('product_updated', { product: updated });

          if (priceChangedManually && updated.currentPrice <= updated.targetPrice) {
            await scheduler.triggerManualAlert(
              productId,
              `Updated price ₹${updated.currentPrice.toLocaleString('en-IN')} meets your target ₹${updated.targetPrice.toLocaleString('en-IN')}`
            );
          } else {
            scheduler.broadcastStatus();
          }

          return sendJson(res, 200, { product: updated });
        }

        if (!action && method === 'DELETE') {
          await store.deleteProduct(productId);
          await store.addLog('info', `Removed [${existing.title}] from tracking.`, productId);
          sseHub.broadcast('product_deleted', { id: productId });
          scheduler.broadcastStatus();
          return sendJson(res, 200, { ok: true, id: productId });
        }

        if (action === 'check' && method === 'POST') {
          const result = await scheduler.checkProductNow(productId, 'manual_check');
          return sendJson(res, 200, result);
        }

        if (action === 'manual-alert' && method === 'POST') {
          const body = await readBody(req);
          const result = await scheduler.triggerManualAlert(productId, body.message);
          return sendJson(res, 200, result);
        }

        if (action === 'simulate-drop' && method === 'POST') {
          const body = await readBody(req);
          const result = await scheduler.simulatePriceDrop(productId, body);
          return sendJson(res, 200, result);
        }
      }

      return sendJson(res, 404, { error: `Route not found: ${method} ${pathname}` });
    } catch (err) {
      console.error('[Server] Request error:', err);
      return sendJson(res, 400, { error: err.message || 'Bad request' });
    }
  });

  server.listen(PORT, HOST, () => {
    console.log(`\nDropPulse Tracker Server running at http://localhost:${PORT}`);
    console.log(`Web Dashboard:       http://localhost:${PORT}/`);
    console.log(`Android Emulator:    http://10.0.2.2:${PORT}`);
    console.log(`Live SSE Stream:     http://localhost:${PORT}/api/events\n`);
  });

  const shutdown = () => {
    console.log('\nShutting down DropPulse server...');
    scheduler.stop();
    sseHub.closeAll();
    server.close(() => process.exit(0));
  };

  process.on('SIGINT', shutdown);
  process.on('SIGTERM', shutdown);
}

main().catch((err) => {
  console.error('Fatal startup error:', err);
  process.exit(1);
});
