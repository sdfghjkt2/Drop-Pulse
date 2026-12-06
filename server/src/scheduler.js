const crypto = require('crypto');
const { scrapeFlipkartProduct, deduplicateSizes, normalizeSizeLabel } = require('./scraper');

function mergeSizes(existingSizes = [], incomingSizes = [], now = Date.now()) {
  if (!Array.isArray(incomingSizes) || incomingSizes.length === 0) {
    return Array.isArray(existingSizes) ? existingSizes : [];
  }

  const prevMap = new Map();
  for (const s of existingSizes || []) {
    prevMap.set(String(s.label).toUpperCase(), s);
  }

  const merged = [];
  const seen = new Set();

  for (const inc of deduplicateSizes(incomingSizes)) {
    const key = inc.label.toUpperCase();
    seen.add(key);
    const prev = prevMap.get(key);
    const changed = prev ? Boolean(prev.inStock) !== Boolean(inc.inStock) : false;
    merged.push({
      label: inc.label,
      inStock: Boolean(inc.inStock),
      price: inc.price ?? prev?.price ?? null,
      url: inc.url || prev?.url || null,
      lastChangedAt: changed ? now : prev?.lastChangedAt || now,
    });
  }

  // Retain manually added sizes that were not returned in the HTML scrape
  for (const prev of existingSizes || []) {
    const key = String(prev.label).toUpperCase();
    if (!seen.has(key)) {
      merged.push(prev);
    }
  }

  return merged;
}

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
        sizes: scrape.sizes && scrape.sizes.length ? mergeSizes(curr.sizes, scrape.sizes, now) : curr.sizes || [],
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
      sizes: scrape.sizes,
      source,
    });
  }

  async recordPriceObservation(
    productId,
    { newPrice, mrp, title, imageUrl, sizes = null, source = 'live_scrape' }
  ) {
    const existing = this.store.getProductById(productId);
    if (!existing) return null;

    const now = Date.now();
    const prevPrice = existing.currentPrice > 0 ? existing.currentPrice : null;
    const prevSizeMap = new Map();
    for (const s of existing.sizes || []) {
      prevSizeMap.set(String(s.label).toUpperCase(), s);
    }

    const updated = await this.store.updateProduct(productId, (curr) => {
      const history = [...(curr.priceHistory || []), { timestamp: now, price: newPrice, source }];
      const prices = history.map((h) => h.price).filter((n) => n > 0);
      const nextSizes = sizes ? mergeSizes(curr.sizes, sizes, now) : curr.sizes || [];
      return {
        ...curr,
        title: title && title !== 'Flipkart Product' ? title : curr.title,
        imageUrl: imageUrl || curr.imageUrl,
        previousPrice: prevPrice ?? newPrice,
        currentPrice: newPrice,
        mrp: mrp && mrp >= newPrice ? mrp : Math.max(curr.mrp || 0, newPrice),
        lowestPrice: prices.length ? Math.min(...prices) : newPrice,
        highestPrice: prices.length ? Math.max(...prices) : newPrice,
        sizes: nextSizes,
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

    const selectedSet = new Set((updated.selectedSizes || []).map((s) => String(s).toUpperCase()));
    const currentSizes = updated.sizes || [];

    // 1) Detect watched sizes that transitioned from Out of Stock -> Back in Stock
    const restockedWatchedSizes = [];
    if (selectedSet.size > 0 && updated.alertOnSizeBackInStock !== false) {
      for (const sizeObj of currentSizes) {
        const key = String(sizeObj.label).toUpperCase();
        if (!selectedSet.has(key)) continue;
        const prev = prevSizeMap.get(key);
        const wasUnavailable = prev ? !prev.inStock : false;
        if (wasUnavailable && sizeObj.inStock) {
          restockedWatchedSizes.push(sizeObj);
        }
      }
    }

    // 2) Evaluate price drop conditions (respecting size-scoped preference!)
    const isSimulated = source === 'simulated_drop';
    const inStockWatchedSizes =
      selectedSet.size > 0
        ? currentSizes.filter((s) => selectedSet.has(String(s.label).toUpperCase()) && s.inStock)
        : [];

    const effectivePrice = (() => {
      if (updated.alertPriceDropOnlyForSelectedSizes && inStockWatchedSizes.length > 0) {
        const priced = inStockWatchedSizes.map((s) => s.price).filter((p) => p && p > 0);
        if (priced.length > 0) return Math.min(...priced);
      }
      return newPrice;
    })();

    const rawHitTarget =
      updated.targetPrice > 0 &&
      effectivePrice <= updated.targetPrice &&
      (prevPrice === null || prevPrice > updated.targetPrice || effectivePrice < prevPrice || isSimulated);

    const rawDroppedAny =
      updated.alertOnAnyDrop &&
      prevPrice !== null &&
      effectivePrice < prevPrice;

    const priceDropBlockedBySizeRule =
      !isSimulated &&
      Boolean(updated.alertPriceDropOnlyForSelectedSizes) &&
      selectedSet.size > 0 &&
      inStockWatchedSizes.length === 0;

    if ((rawHitTarget || rawDroppedAny) && priceDropBlockedBySizeRule) {
      await this.store.addLog(
        'info',
        `[${updated.title}] Price ₹${effectivePrice.toLocaleString('en-IN')} alert suppressed because watched size(s) [${updated.selectedSizes.join(', ')}] are currently out of stock.`,
        productId
      );
    }

    const shouldSendPriceDrop = isSimulated || (!priceDropBlockedBySizeRule && (rawHitTarget || rawDroppedAny));

    let emittedAlert = null;

    // 3) Emit Restock Alert (or Combined Restock + Target Deal Alert!)
    if (restockedWatchedSizes.length > 0) {
      const sizeNames = restockedWatchedSizes.map((s) => s.label).join(', ');
      const restockPrice = restockedWatchedSizes[0].price || effectivePrice;
      const isAlsoDeal = updated.targetPrice > 0 && restockPrice <= updated.targetPrice;
      const triggerType = isAlsoDeal ? 'size_back_in_stock_and_drop' : 'size_back_in_stock';
      const referencePrice = prevPrice && prevPrice > restockPrice ? prevPrice : updated.mrp || restockPrice;
      const dropPercent =
        referencePrice > 0 && referencePrice > restockPrice
          ? Number((((referencePrice - restockPrice) / referencePrice) * 100).toFixed(1))
          : 0;

      const message = isAlsoDeal
        ? `Size ${sizeNames} is BACK IN STOCK at ₹${restockPrice.toLocaleString('en-IN')} (meets your ₹${updated.targetPrice.toLocaleString('en-IN')} target)!`
        : `Size ${sizeNames} is now BACK IN STOCK on Flipkart at ₹${restockPrice.toLocaleString('en-IN')}!`;

      emittedAlert = await this.store.addAlert({
        id: crypto.randomUUID(),
        productId: updated.id,
        productTitle: updated.title,
        productUrl: updated.url,
        sizeLabel: sizeNames,
        oldPrice: prevPrice ?? restockPrice,
        newPrice: restockPrice,
        targetPrice: updated.targetPrice,
        dropPercent,
        triggerType,
        message,
        createdAt: now,
        acknowledged: false,
      });

      await this.store.addLog('success', `RESTOCK ALERT [${updated.title} • Size ${sizeNames}]: ${message}`, productId);
      this.sseHub.broadcast('size_back_in_stock', { alert: emittedAlert, product: updated });
    } else if (shouldSendPriceDrop) {
      const referencePrice = prevPrice && prevPrice > effectivePrice ? prevPrice : updated.mrp || effectivePrice;
      const dropPercent =
        referencePrice > 0 && referencePrice > effectivePrice
          ? Number((((referencePrice - effectivePrice) / referencePrice) * 100).toFixed(1))
          : 0;

      const matchedSizeLabel =
        updated.alertPriceDropOnlyForSelectedSizes && inStockWatchedSizes.length > 0
          ? inStockWatchedSizes.map((s) => s.label).join(', ')
          : null;

      const sizeSuffix = matchedSizeLabel ? ` (Size ${matchedSizeLabel} in stock)` : '';
      const triggerType = isSimulated
        ? 'simulated_drop'
        : rawHitTarget
        ? 'threshold_met'
        : 'price_drop';

      const message = isSimulated
        ? `Test drop detected! ₹${effectivePrice.toLocaleString('en-IN')} (target ₹${updated.targetPrice.toLocaleString('en-IN')})${sizeSuffix}`
        : rawHitTarget
        ? `Target price reached! Dropped to ₹${effectivePrice.toLocaleString('en-IN')} (target ₹${updated.targetPrice.toLocaleString('en-IN')})${sizeSuffix}`
        : `Price dropped ${dropPercent}% from ₹${referencePrice.toLocaleString('en-IN')} to ₹${effectivePrice.toLocaleString('en-IN')}${sizeSuffix}`;

      emittedAlert = await this.store.addAlert({
        id: crypto.randomUUID(),
        productId: updated.id,
        productTitle: updated.title,
        productUrl: updated.url,
        sizeLabel: matchedSizeLabel,
        oldPrice: prevPrice ?? effectivePrice,
        newPrice: effectivePrice,
        targetPrice: updated.targetPrice,
        dropPercent,
        triggerType,
        message,
        createdAt: now,
        acknowledged: false,
      });

      await this.store.addLog('success', `ALERT SENT [${updated.title}]: ${message}`, productId);
      this.sseHub.broadcast('price_drop', { alert: emittedAlert, product: updated });
    } else {
      this.sseHub.broadcast('product_updated', { product: updated });
    }

    this.broadcastStatus();
    return { product: updated, alert: emittedAlert };
  }

  async setSizeAvailability(productId, { label, inStock, price = null, forceAlert = false }) {
    const existing = this.store.getProductById(productId);
    if (!existing) return null;

    const cleanLabel = normalizeSizeLabel(label);
    if (!cleanLabel) return null;
    const key = cleanLabel.toUpperCase();
    const now = Date.now();

    const prevSize = (existing.sizes || []).find((s) => String(s.label).toUpperCase() === key);
    const wasOutOfStock = prevSize ? !prevSize.inStock : true;
    const nextInStock = Boolean(inStock);

    const updated = await this.store.updateProduct(productId, (curr) => {
      const list = [...(curr.sizes || [])];
      const idx = list.findIndex((s) => String(s.label).toUpperCase() === key);
      const entry = {
        label: prevSize ? prevSize.label : cleanLabel,
        inStock: nextInStock,
        price: price && Number(price) > 0 ? Math.round(Number(price)) : prevSize?.price ?? null,
        url: prevSize?.url ?? null,
        lastChangedAt: now,
      };
      if (idx >= 0) list[idx] = entry;
      else list.push(entry);

      // Ensure watched if forceAlert (simulate restock)
      const selected = [...(curr.selectedSizes || [])];
      if (forceAlert && !selected.some((s) => String(s).toUpperCase() === key)) {
        selected.push(entry.label);
      }

      return {
        ...curr,
        sizes: list,
        selectedSizes: selected,
        lastCheckedAt: now,
      };
    });

    const isWatched = (updated.selectedSizes || []).some((s) => String(s).toUpperCase() === key);
    let alert = null;

    if (nextInStock && (forceAlert || (wasOutOfStock && isWatched && updated.alertOnSizeBackInStock !== false))) {
      const resolvedPrice =
        updated.sizes.find((s) => String(s.label).toUpperCase() === key)?.price || updated.currentPrice;
      const isAlsoDeal = updated.targetPrice > 0 && resolvedPrice <= updated.targetPrice;
      const triggerType = isAlsoDeal ? 'size_back_in_stock_and_drop' : 'size_back_in_stock';
      const message = isAlsoDeal
        ? `Size ${cleanLabel} is BACK IN STOCK at ₹${resolvedPrice.toLocaleString('en-IN')} (at/below your ₹${updated.targetPrice.toLocaleString('en-IN')} target)!`
        : `Size ${cleanLabel} is BACK IN STOCK on Flipkart at ₹${resolvedPrice.toLocaleString('en-IN')}!`;

      alert = await this.store.addAlert({
        id: crypto.randomUUID(),
        productId: updated.id,
        productTitle: updated.title,
        productUrl: updated.url,
        sizeLabel: cleanLabel,
        oldPrice: updated.previousPrice || resolvedPrice,
        newPrice: resolvedPrice,
        targetPrice: updated.targetPrice,
        dropPercent: 0,
        triggerType,
        message,
        createdAt: now,
        acknowledged: false,
      });

      await this.store.addLog('success', `RESTOCK ALERT [${updated.title} • Size ${cleanLabel}]: ${message}`, productId);
      this.sseHub.broadcast('size_back_in_stock', { alert, product: updated });
    } else {
      await this.store.addLog(
        'info',
        `[${updated.title}] Size ${cleanLabel} marked ${nextInStock ? 'In Stock' : 'Unavailable'}.`,
        productId
      );
      this.sseHub.broadcast('product_updated', { product: updated });
    }

    this.broadcastStatus();
    return { product: updated, alert };
  }

  async simulateSizeRestock(productId, { sizeLabel } = {}) {
    const existing = this.store.getProductById(productId);
    if (!existing) return null;

    let targetLabel = normalizeSizeLabel(sizeLabel || '');
    if (!targetLabel) {
      // Prefer a watched unavailable size, else any watched size, else any unavailable size, else "M"
      const selectedUpper = new Set((existing.selectedSizes || []).map((s) => String(s).toUpperCase()));
      const sizes = existing.sizes || [];
      targetLabel =
        sizes.find((s) => selectedUpper.has(String(s.label).toUpperCase()) && !s.inStock)?.label ||
        existing.selectedSizes?.[0] ||
        sizes.find((s) => !s.inStock)?.label ||
        sizes[0]?.label ||
        'M';
    }

    return this.setSizeAvailability(productId, {
      label: targetLabel,
      inStock: true,
      forceAlert: true,
    });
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

    const selectedSizes = product.selectedSizes || [];
    const sizeLabel = selectedSizes.length > 0 ? selectedSizes.join(', ') : null;
    const statusPhrase =
      newPrice <= product.targetPrice
        ? `At/below target ₹${product.targetPrice.toLocaleString('en-IN')}`
        : `Target ₹${product.targetPrice.toLocaleString('en-IN')}`;
    const sizeNote = sizeLabel ? ` • Sizes: ${sizeLabel}` : '';

    const message =
      customMessage?.trim() ||
      `Manual alert triggered: ₹${newPrice.toLocaleString('en-IN')} (${statusPhrase}${sizeNote})`;

    const alert = await this.store.addAlert({
      id: crypto.randomUUID(),
      productId: product.id,
      productTitle: product.title,
      productUrl: product.url,
      sizeLabel,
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

module.exports = { PriceTrackerScheduler, mergeSizes };
