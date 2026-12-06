const crypto = require('crypto');
const { scrapeFlipkartProduct } = require('./scraper');

class PriceTrackerScheduler {
  constructor(store, sseHub) {
    this.store = store;
    this.sseHub = sseHub;
    this.timer = null;
    this.nextCheckAt = null;
    this.isRunningCycle = false;
  }

  start() {
    this.reschedule();
  }

  stop() {
    if (this.timer) {
      clearTimeout(this.timer);
      this.timer = null;
    }
    this.nextCheckAt = null;
  }

  reschedule() {
    this.stop();
    const cfg = this.store.getConfig();
    if (!cfg.autoScrapeEnabled) {
      this.broadcastStatus();
      return;
    }
    const delayMs = cfg.intervalSeconds * 1000;
    this.nextCheckAt = Date.now() + delayMs;
    this.timer = setTimeout(async () => {
      await this.checkAllProducts('live_scrape');
      this.reschedule();
    }, delayMs);
    if (this.timer.unref) this.timer.unref();
    this.broadcastStatus();
  }

  getStatus() {
    const cfg = this.store.getConfig();
    const products = this.store.getProducts();
    const alerts = this.store.getAlerts();
    return {
      running: cfg.autoScrapeEnabled,
      isCheckingNow: this.isRunningCycle,
      intervalSeconds: cfg.intervalSeconds,
      autoScrapeEnabled: cfg.autoScrapeEnabled,
      nextCheckAt: this.nextCheckAt,
      connectedSseClients: this.sseHub.getClientCount(),
      trackedCount: products.length,
      activeCount: products.filter((p) => p.isTrackingActive).length,
      targetMetCount: products.filter((p) => p.currentPrice > 0 && p.currentPrice <= p.targetPrice).length,
      alertsCount: alerts.length,
      unreadAlertsCount: alerts.filter((a) => !a.acknowledged).length,
      recentLogs: this.store.getLogs(40),
      serverTime: Date.now(),
    };
  }

  broadcastStatus() {
    this.sseHub.broadcast('status_update', this.getStatus());
  }

  async checkAllProducts(source = 'live_scrape') {
    if (this.isRunningCycle) {
      return { skipped: true, checked: 0 };
    }
    this.isRunningCycle = true;
    this.broadcastStatus();

    const activeProducts = this.store.getProducts().filter((p) => p.isTrackingActive);
    let checked = 0;

    try {
      if (activeProducts.length > 0) {
        await this.store.addLog('info', `Starting scheduled check for ${activeProducts.length} active Flipkart listing(s).`);
      }

      for (const product of activeProducts) {
        await this.checkProductNow(product.id, source);
        checked++;
        // Small stagger between requests to be polite to Flipkart
        if (checked < activeProducts.length) {
          await new Promise((r) => setTimeout(r, 750));
        }
      }
    } finally {
      this.isRunningCycle = false;
      this.broadcastStatus();
    }

    return { skipped: false, checked };
  }

  async checkProductNow(productId, source = 'manual_check') {
    const product = this.store.getProductById(productId);
    if (!product) return null;

    const scrape = await scrapeFlipkartProduct(product.url);
    const now = Date.now();

    if (!scrape.ok) {
      const updated = await this.store.updateProduct(productId, (curr) => ({
        ...curr,
        lastCheckedAt: now,
        lastStatus: scrape.status || 'error',
        lastErrorMessage: scrape.error || 'Scrape failed.',
        title: curr.title || scrape.title || 'Flipkart Product',
        imageUrl: curr.imageUrl || scrape.imageUrl || '',
      }));
      await this.store.addLog('warn', `[${updated.title}] ${updated.lastErrorMessage}`, productId);
      this.sseHub.broadcast('product_updated', { product: updated });
      this.broadcastStatus();
      return { product: updated, alert: null, scrape };
    }

    return this.recordPriceObservation(productId, {
      newPrice: scrape.price,
      mrp: scrape.mrp,
      title: scrape.title,
      imageUrl: scrape.imageUrl,
      source,
    });
  }

  async recordPriceObservation(productId, { newPrice, mrp, title, imageUrl, source = 'live_scrape' }) {
    const existing = this.store.getProductById(productId);
    if (!existing) return null;

    const now = Date.now();
    const prevPrice = existing.currentPrice > 0 ? existing.currentPrice : null;

    const updated = await this.store.updateProduct(productId, (curr) => {
      const history = [...(curr.priceHistory || []), { timestamp: now, price: newPrice, source }];
      const prices = history.map((h) => h.price).filter((n) => n > 0);
      return {
        ...curr,
        title: title && title !== 'Flipkart Product' ? title : curr.title,
        imageUrl: imageUrl || curr.imageUrl,
        previousPrice: prevPrice ?? newPrice,
        currentPrice: newPrice,
        mrp: mrp && mrp >= newPrice ? mrp : Math.max(curr.mrp || 0, newPrice),
        lowestPrice: prices.length ? Math.min(...prices) : newPrice,
        highestPrice: prices.length ? Math.max(...prices) : newPrice,
        lastCheckedAt: now,
        lastStatus: 'ok',
        lastErrorMessage: null,
        priceHistory: history,
      };
    });

    await this.store.addLog(
      'info',
      `[${updated.title}] Price recorded: ₹${newPrice.toLocaleString('en-IN')} (${source.replace('_', ' ')})`,
      productId
    );

    // Evaluate drop conditions
    const isSimulated = source === 'simulated_drop';
    const hitTarget =
      updated.targetPrice > 0 &&
      newPrice <= updated.targetPrice &&
      (prevPrice === null || prevPrice > updated.targetPrice || newPrice < prevPrice || isSimulated);

    const droppedAny =
      updated.alertOnAnyDrop &&
      prevPrice !== null &&
      newPrice < prevPrice;

    let alert = null;
    if (isSimulated || hitTarget || droppedAny) {
      const referencePrice = prevPrice && prevPrice > newPrice ? prevPrice : updated.mrp || newPrice;
      const dropPercent =
        referencePrice > 0 && referencePrice > newPrice
          ? Number((((referencePrice - newPrice) / referencePrice) * 100).toFixed(1))
          : 0;

      const triggerType = isSimulated
        ? 'simulated_drop'
        : hitTarget
        ? 'threshold_met'
        : 'price_drop';

      const message = isSimulated
        ? `Test drop detected! ₹${newPrice.toLocaleString('en-IN')} (target ₹${updated.targetPrice.toLocaleString('en-IN')})`
        : hitTarget
        ? `Target price reached! Dropped to ₹${newPrice.toLocaleString('en-IN')} (target ₹${updated.targetPrice.toLocaleString('en-IN')})`
        : `Price dropped ${dropPercent}% from ₹${referencePrice.toLocaleString('en-IN')} to ₹${newPrice.toLocaleString('en-IN')}`;

      alert = await this.store.addAlert({
        id: crypto.randomUUID(),
        productId: updated.id,
        productTitle: updated.title,
        productUrl: updated.url,
        oldPrice: prevPrice ?? newPrice,
        newPrice,
        targetPrice: updated.targetPrice,
        dropPercent,
        triggerType,
        message,
        createdAt: now,
        acknowledged: false,
      });

      await this.store.addLog('success', `ALERT SENT [${updated.title}]: ${message}`, productId);
      this.sseHub.broadcast('price_drop', { alert, product: updated });
    } else {
      this.sseHub.broadcast('product_updated', { product: updated });
    }

    this.broadcastStatus();
    return { product: updated, alert };
  }

  async triggerManualAlert(productId, customMessage = null) {
    const product = this.store.getProductById(productId);
    if (!product) return null;

    const now = Date.now();
    const oldPrice = product.previousPrice || product.currentPrice;
    const newPrice = product.currentPrice;
    const dropPercent =
      oldPrice > newPrice && oldPrice > 0
        ? Number((((oldPrice - newPrice) / oldPrice) * 100).toFixed(1))
        : 0;

    const statusPhrase =
      newPrice <= product.targetPrice
        ? `At/below target ₹${product.targetPrice.toLocaleString('en-IN')}`
        : `Target ₹${product.targetPrice.toLocaleString('en-IN')}`;

    const message =
      customMessage?.trim() ||
      `Manual alert triggered: ₹${newPrice.toLocaleString('en-IN')} (${statusPhrase})`;

    const alert = await this.store.addAlert({
      id: crypto.randomUUID(),
      productId: product.id,
      productTitle: product.title,
      productUrl: product.url,
      oldPrice,
      newPrice,
      targetPrice: product.targetPrice,
      dropPercent,
      triggerType: 'manual_alert',
      message,
      createdAt: now,
      acknowledged: false,
    });

    await this.store.addLog('success', `MANUAL ALERT [${product.title}]: ${message}`, productId);
    this.sseHub.broadcast('manual_alert', { alert, product });
    this.broadcastStatus();
    return { product, alert };
  }

  async simulatePriceDrop(productId, { dropAmount, newPrice } = {}) {
    const product = this.store.getProductById(productId);
    if (!product) return null;

    let simulatedPrice;
    if (Number.isFinite(Number(newPrice)) && Number(newPrice) > 0) {
      simulatedPrice = Math.round(Number(newPrice));
    } else if (Number.isFinite(Number(dropAmount)) && Number(dropAmount) > 0) {
      simulatedPrice = Math.max(1, Math.round(product.currentPrice - Number(dropAmount)));
    } else {
      // Drop cleanly below target threshold (or 8% below current price if already below target)
      const belowTarget = Math.max(1, Math.round(product.targetPrice * 0.95));
      const eightPercentOff = Math.max(1, Math.round(product.currentPrice * 0.92));
      simulatedPrice = Math.min(belowTarget, eightPercentOff);
    }

    return this.recordPriceObservation(productId, {
      newPrice: simulatedPrice,
      mrp: product.mrp,
      title: product.title,
      imageUrl: product.imageUrl,
      source: 'simulated_drop',
    });
  }
}

module.exports = { PriceTrackerScheduler };
