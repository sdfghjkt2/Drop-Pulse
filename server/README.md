# DropPulse Node.js Tracker Server

Zero-dependency Node.js background scraping server, local JSON store, Server-Sent Events (SSE) push alert hub, and interactive Web Dashboard for the **DropPulse** Android app.

## Requirements

- **Node.js 18+** (uses built-in `fetch`, `http`, `fs/promises`, and `crypto` — no `npm install` required)

## Quick Start

```bash
cd server
npm start
```

By default, the server listens on `http://0.0.0.0:3000`:

- **Web Dashboard (Browser):** `http://localhost:3000`
- **Android Emulator URL:** `http://10.0.2.2:3000`
- **Physical Phone on Same Wi-Fi:** `http://<YOUR_COMPUTER_LAN_IP>:3000`

You can override the port with `PORT=8080 npm start`.

## REST & SSE API Endpoints

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/health` | Health check |
| `GET` | `/api/status` | Scheduler countdown, SSE client count, and scrape logs |
| `PATCH` | `/api/config` | Update scrape interval (`intervalSeconds`) and auto-scrape toggle |
| `GET` | `/api/products` | List tracked Flipkart products with price history |
| `POST` | `/api/products` | Add Flipkart product URL & target price (scrapes immediately) |
| `PATCH` | `/api/products/:id` | Update target price, title, tracking state, or manual price |
| `DELETE` | `/api/products/:id` | Remove product |
| `POST` | `/api/products/:id/check` | Trigger an immediate live Flipkart scrape |
| `POST` | `/api/products/:id/manual-alert` | Send an immediate manual push alert over SSE |
| `POST` | `/api/products/:id/simulate-drop` | Simulate a price drop below target to test charts & push alerts |
| `POST` | `/api/scrape-all` | Trigger immediate live scrape across all active products |
| `GET` | `/api/alerts` | Fetch alert history |
| `GET` | `/api/events` | Real-time SSE stream (`price_drop`, `manual_alert`, `product_updated`, `status_update`) |

## Local Storage

All tracked products, price history observations, alert events, and logs are persisted atomically to `server/data/store.json`.
