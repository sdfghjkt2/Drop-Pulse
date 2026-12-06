const crypto = require('crypto');

class SseHub {
  constructor() {
    this.clients = new Map();
    this._heartbeat = setInterval(() => this.sendHeartbeat(), 20000);
    if (this._heartbeat.unref) this._heartbeat.unref();
  }

  addClient(res, initialPayload = {}) {
    const id = crypto.randomUUID();
    res.writeHead(200, {
      'Content-Type': 'text/event-stream; charset=utf-8',
      'Cache-Control': 'no-cache, no-transform',
      Connection: 'keep-alive',
      'X-Accel-Buffering': 'no',
      'Access-Control-Allow-Origin': '*',
    });

    this.clients.set(id, res);
    this._writeEvent(res, 'connected', {
      clientId: id,
      connectedClients: this.clients.size,
      serverTime: Date.now(),
      ...initialPayload,
    });

    res.on('close', () => {
      this.clients.delete(id);
    });

    return id;
  }

  getClientCount() {
    return this.clients.size;
  }

  broadcast(eventName, payload) {
    for (const [id, res] of this.clients.entries()) {
      try {
        this._writeEvent(res, eventName, payload);
      } catch {
        this.clients.delete(id);
      }
    }
  }

  sendHeartbeat() {
    for (const [id, res] of this.clients.entries()) {
      try {
        res.write(`: heartbeat ${Date.now()}\n\n`);
      } catch {
        this.clients.delete(id);
      }
    }
  }

  _writeEvent(res, eventName, payload) {
    const data = JSON.stringify(payload);
    res.write(`event: ${eventName}\n`);
    res.write(`data: ${data}\n\n`);
  }

  closeAll() {
    clearInterval(this._heartbeat);
    for (const res of this.clients.values()) {
      try {
        res.end();
      } catch {
        // ignore
      }
    }
    this.clients.clear();
  }
}

module.exports = { SseHub };
