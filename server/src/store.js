const fs = require('fs/promises');
const path = require('path');
const crypto = require('crypto');

const DATA_DIR = path.join(__dirname, '..', 'data');
const STORE_PATH = path.join(DATA_DIR, 'store.json');

const DEFAULT_DATA = {
  config: {
    intervalSeconds: 60,
    autoScrapeEnabled: true,
    maxHistoryPoints: 500,
    maxAlerts: 200,
    maxLogs: 150,
  },
  products: [],
  alerts: [],
  logs: [],
};

class JsonStore {
  constructor(filePath = STORE_PATH) {
    this.filePath = filePath;
    this.data = structuredClone(DEFAULT_DATA);
    this._writeQueue = Promise.resolve();
  }

  async init() {
    await fs.mkdir(path.dirname(this.filePath), { recursive: true });
    try {
      const raw = await fs.readFile(this.filePath, 'utf8');
      const parsed = JSON.parse(raw);
      this.data = {
        config: { ...DEFAULT_DATA.config, ...(parsed.config || {}) },
        products: Array.isArray(parsed.products) ? parsed.products : [],
        alerts: Array.isArray(parsed.alerts) ? parsed.alerts : [],
        logs: Array.isArray(parsed.logs) ? parsed.logs : [],
      };
    } catch (err) {
      if (err.code !== 'ENOENT') {
        console.warn('[Store] Failed to parse existing store.json, starting fresh:', err.message);
      }
      this.data = structuredClone(DEFAULT_DATA);
      await this.save();
    }
    return this.data;
  }

  save() {
    const snapshot = JSON.stringify(this.data, null, 2);
    const tmpPath = `${this.filePath}.${crypto.randomBytes(4).toString('hex')}.tmp`;

    this._writeQueue = this._writeQueue
      .then(async () => {
        await fs.mkdir(path.dirname(this.filePath), { recursive: true });
        await fs.writeFile(tmpPath, snapshot, 'utf8');
        await fs.rename(tmpPath, this.filePath);
      })
      .catch(async (err) => {
        console.error('[Store] Atomic write failed:', err.message);
        try {
          await fs.unlink(tmpPath);
        } catch (_) {
          // ignore cleanup failure
        }
      });

    return this._writeQueue;
  }

  getConfig() {
    return { ...this.data.config };
  }

  async updateConfig(patch) {
    if (patch.intervalSeconds !== undefined) {
      const parsed = Number(patch.intervalSeconds);
      if (Number.isFinite(parsed)) {
        this.data.config.intervalSeconds = Math.max(15, Math.min(3600, Math.round(parsed)));
      }
    }
    if (patch.autoScrapeEnabled !== undefined) {
      this.data.config.autoScrapeEnabled = Boolean(patch.autoScrapeEnabled);
    }
    await this.save();
    return this.getConfig();
  }

  getProducts() {
    return this.data.products;
  }

  getProductById(id) {
    return this.data.products.find((p) => p.id === id) || null;
  }

  async addProduct(product) {
    this.data.products.unshift(product);
    await this.save();
    return product;
  }

  async updateProduct(id, updater) {
    const idx = this.data.products.findIndex((p) => p.id === id);
    if (idx === -1) return null;
    const current = this.data.products[idx];
    const updated = typeof updater === 'function' ? updater(current) : { ...current, ...updater };
    if (Array.isArray(updated.priceHistory) && updated.priceHistory.length > this.data.config.maxHistoryPoints) {
      updated.priceHistory = updated.priceHistory.slice(-this.data.config.maxHistoryPoints);
    }
    this.data.products[idx] = updated;
    await this.save();
    return updated;
  }

  async deleteProduct(id) {
    const before = this.data.products.length;
    this.data.products = this.data.products.filter((p) => p.id !== id);
    if (this.data.products.length === before) return false;
    await this.save();
    return true;
  }

  getAlerts() {
    return this.data.alerts;
  }

  async addAlert(alert) {
    this.data.alerts.unshift(alert);
    if (this.data.alerts.length > this.data.config.maxAlerts) {
      this.data.alerts = this.data.alerts.slice(0, this.data.config.maxAlerts);
    }
    await this.save();
    return alert;
  }

  async markAllAlertsRead() {
    this.data.alerts = this.data.alerts.map((a) => ({ ...a, acknowledged: true }));
    await this.save();
    return this.data.alerts;
  }

  async clearAlerts() {
    this.data.alerts = [];
    await this.save();
  }

  getLogs(limit = 50) {
    return this.data.logs.slice(0, limit);
  }

  async addLog(level, message, productId = null) {
    const entry = {
      id: crypto.randomUUID(),
      timestamp: Date.now(),
      level,
      message,
      productId,
    };
    this.data.logs.unshift(entry);
    if (this.data.logs.length > this.data.config.maxLogs) {
      this.data.logs = this.data.logs.slice(0, this.data.config.maxLogs);
    }
    await this.save();
    return entry;
  }
}

module.exports = { JsonStore, STORE_PATH };
