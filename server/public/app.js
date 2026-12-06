const state = {
  products: [],
  alerts: [],
  status: null,
  selectedId: null,
};

const els = {
  sseBadge: document.getElementById('sseBadge'),
  sseLabel: document.getElementById('sseLabel'),
  intervalSelect: document.getElementById('intervalSelect'),
  autoScrapeToggle: document.getElementById('autoScrapeToggle'),
  scrapeAllBtn: document.getElementById('scrapeAllBtn'),
  kpiTracked: document.getElementById('kpiTracked'),
  kpiNextCheck: document.getElementById('kpiNextCheck'),
  kpiTargetsMet: document.getElementById('kpiTargetsMet'),
  kpiAlerts: document.getElementById('kpiAlerts'),
  kpiUnread: document.getElementById('kpiUnread'),
  kpiClients: document.getElementById('kpiClients'),
  addProductForm: document.getElementById('addProductForm'),
  addSubmitBtn: document.getElementById('addSubmitBtn'),
  productsList: document.getElementById('productsList'),
  chartTitle: document.getElementById('chartTitle'),
  chartSubtitle: document.getElementById('chartSubtitle'),
  chartExternalLink: document.getElementById('chartExternalLink'),
  chartStats: document.getElementById('chartStats'),
  chartContainer: document.getElementById('chartContainer'),
  chartActions: document.getElementById('chartActions'),
  sizeSection: document.getElementById('sizeSection'),
  sizeChipsContainer: document.getElementById('sizeChipsContainer'),
  customSizeInput: document.getElementById('customSizeInput'),
  customSizeStockSelect: document.getElementById('customSizeStockSelect'),
  addSizeBtn: document.getElementById('addSizeBtn'),
  detailRestockToggle: document.getElementById('detailRestockToggle'),
  detailSizeScopedPriceToggle: document.getElementById('detailSizeScopedPriceToggle'),
  editTargetInput: document.getElementById('editTargetInput'),
  saveTargetBtn: document.getElementById('saveTargetBtn'),
  detailCheckBtn: document.getElementById('detailCheckBtn'),
  detailManualAlertBtn: document.getElementById('detailManualAlertBtn'),
  detailSimulateDropBtn: document.getElementById('detailSimulateDropBtn'),
  detailSimulateRestockBtn: document.getElementById('detailSimulateRestockBtn'),
  alertsList: document.getElementById('alertsList'),
  logsList: document.getElementById('logsList'),
  markReadBtn: document.getElementById('markReadBtn'),
  clearAlertsBtn: document.getElementById('clearAlertsBtn'),
  toastStack: document.getElementById('toastStack'),
};

function formatInr(amount) {
  if (!Number.isFinite(Number(amount))) return '₹--';
  return '₹' + Math.round(Number(amount)).toLocaleString('en-IN');
}

function formatTime(ts) {
  if (!ts) return '--';
  return new Date(ts).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' });
}

function escapeHtml(str) {
  return String(str || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function showToast(text) {
  const el = document.createElement('div');
  el.className = 'toast';
  el.textContent = text;
  els.toastStack.appendChild(el);
  setTimeout(() => el.remove(), 4500);
}

async function api(path, options = {}) {
  const res = await fetch(path, {
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    ...options,
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
  return data;
}

function renderStatus() {
  const s = state.status;
  if (!s) return;
  els.kpiTracked.textContent = s.trackedCount ?? 0;
  els.kpiTargetsMet.textContent = s.targetMetCount ?? 0;
  els.kpiAlerts.textContent = s.alertsCount ?? 0;
  els.kpiUnread.textContent = `${s.unreadAlertsCount ?? 0} unread`;
  els.kpiClients.textContent = s.connectedSseClients ?? 0;
  els.autoScrapeToggle.checked = Boolean(s.autoScrapeEnabled);

  const matchingOpt = [...els.intervalSelect.options].find((o) => Number(o.value) === Number(s.intervalSeconds));
  if (matchingOpt) els.intervalSelect.value = String(s.intervalSeconds);

  renderLogs(s.recentLogs || []);
  updateCountdown();
}

function updateCountdown() {
  const s = state.status;
  if (!s || !s.autoScrapeEnabled || !s.nextCheckAt) {
    els.kpiNextCheck.textContent = 'Auto-scrape paused';
    return;
  }
  const sec = Math.max(0, Math.ceil((s.nextCheckAt - Date.now()) / 1000));
  els.kpiNextCheck.textContent = s.isCheckingNow ? 'Scraping Flipkart now…' : `Next check in ${sec}s`;
}

function renderProducts() {
  if (!state.products.length) {
    els.productsList.innerHTML = `<div class="empty-box">No Flipkart products tracked yet. Paste a product URL above to begin tracking.</div>`;
    renderChart();
    return;
  }

  if (!state.selectedId || !state.products.some((p) => p.id === state.selectedId)) {
    state.selectedId = state.products[0].id;
  }

  els.productsList.innerHTML = state.products
    .map((p) => {
      const targetMet = p.currentPrice > 0 && p.currentPrice <= p.targetPrice;
      const statusBadge =
        p.lastStatus === 'ok'
          ? targetMet
            ? '<span class="badge badge-emerald">Target Met</span>'
            : '<span class="badge badge-cobalt">Tracking</span>'
          : `<span class="badge badge-amber">${escapeHtml(p.lastStatus || 'pending')}</span>`;

      const watchedSizes = p.selectedSizes || [];
      const sizeBadges = watchedSizes
        .map((sel) => {
          const match = (p.sizes || []).find((s) => s.label.toUpperCase() === sel.toUpperCase());
          const inStock = match ? match.inStock : false;
          return `<span class="badge ${inStock ? 'badge-emerald' : 'badge-coral'}">Size ${escapeHtml(sel)} • ${inStock ? 'In Stock' : 'Out'}</span>`;
        })
        .join('');

      const thumb = p.imageUrl
        ? `<img class="product-thumb" src="${escapeHtml(p.imageUrl)}" alt="" />`
        : `<div class="product-thumb"></div>`;

      return `
        <article class="product-item ${p.id === state.selectedId ? 'selected' : ''}" data-id="${escapeHtml(p.id)}">
          <div class="product-top">
            ${thumb}
            <div class="product-info">
              <div class="product-title">${escapeHtml(p.title)}</div>
              <div class="product-meta">
                ${statusBadge}
                ${sizeBadges}
                <span class="muted" style="margin:0;font-size:0.74rem;">Checked ${formatTime(p.lastCheckedAt)}</span>
              </div>
            </div>
            <div class="product-price-col">
              <div class="current-price mono" style="color:${targetMet ? 'var(--emerald-dark)' : 'var(--ink)'}">
                ${formatInr(p.currentPrice)}
              </div>
              <div class="target-line mono">Target ${formatInr(p.targetPrice)}</div>
            </div>
          </div>
          <div class="product-actions">
            <button class="btn btn-outline btn-sm" data-action="check" data-id="${escapeHtml(p.id)}">Check Now</button>
            <button class="btn btn-emerald btn-sm" data-action="alert" data-id="${escapeHtml(p.id)}">Manual Alert</button>
            <button class="btn btn-amber btn-sm" data-action="drop" data-id="${escapeHtml(p.id)}">Test Drop</button>
            <button class="btn btn-cobalt btn-sm" data-action="restock" data-id="${escapeHtml(p.id)}">Test Restock</button>
            <button class="btn btn-danger btn-sm" data-action="delete" data-id="${escapeHtml(p.id)}">Remove</button>
          </div>
        </article>
      `;
    })
    .join('');

  renderChart();
}

function renderSizesPanel(p) {
  const sizes = p.sizes || [];
  const selectedUpper = new Set((p.selectedSizes || []).map((s) => s.toUpperCase()));

  els.detailRestockToggle.checked = p.alertOnSizeBackInStock !== false;
  els.detailSizeScopedPriceToggle.checked = Boolean(p.alertPriceDropOnlyForSelectedSizes);

  if (!sizes.length) {
    els.sizeChipsContainer.innerHTML = `<div class="muted" style="margin:0;">No sizes scraped from Flipkart yet. Add sizes below (e.g. M, L, UK 8) to monitor restocks and size-specific drops.</div>`;
    return;
  }

  els.sizeChipsContainer.innerHTML = sizes
    .map((s) => {
      const watched = selectedUpper.has(s.label.toUpperCase());
      return `
        <div class="size-chip ${watched ? 'watched' : ''} ${s.inStock ? '' : 'out-of-stock'}" data-size-toggle="${escapeHtml(s.label)}">
          <span class="stock-dot ${s.inStock ? 'in' : 'out'}" title="${s.inStock ? 'In stock' : 'Unavailable'}"></span>
          <span class="size-label">${escapeHtml(s.label)}</span>
          <span style="font-size:0.7rem;opacity:0.8;">${s.inStock ? 'In' : 'Out'}</span>
        </div>
      `;
    })
    .join('');
}

function renderChart() {
  const p = state.products.find((item) => item.id === state.selectedId);
  if (!p) {
    els.chartTitle.textContent = 'Price History Graph';
    els.chartSubtitle.textContent = 'Select a tracked product to view history, sizes, and alert rules.';
    els.chartExternalLink.classList.add('hidden');
    els.chartStats.classList.add('hidden');
    els.sizeSection.classList.add('hidden');
    els.chartActions.classList.add('hidden');
    els.chartContainer.innerHTML = `<div class="empty-box">No product selected.</div>`;
    return;
  }

  els.chartTitle.textContent = p.title;
  els.chartSubtitle.textContent = p.lastErrorMessage
    ? `Note: ${p.lastErrorMessage}`
    : `${(p.priceHistory || []).length} price observation(s) recorded`;
  els.chartExternalLink.href = p.url;
  els.chartExternalLink.classList.remove('hidden');
  els.chartStats.classList.remove('hidden');
  els.sizeSection.classList.remove('hidden');
  els.chartActions.classList.remove('hidden');
  els.editTargetInput.value = p.targetPrice;

  renderSizesPanel(p);

  const history = Array.isArray(p.priceHistory) && p.priceHistory.length
    ? p.priceHistory
    : [{ timestamp: p.lastCheckedAt || Date.now(), price: p.currentPrice }];

  const prices = history.map((h) => h.price);
  const avg = Math.round(prices.reduce((a, b) => a + b, 0) / prices.length);

  els.chartStats.innerHTML = `
    <div class="stat-chip"><span>Current</span><strong class="mono">${formatInr(p.currentPrice)}</strong></div>
    <div class="stat-chip"><span>Target</span><strong class="mono" style="color:var(--emerald-dark)">${formatInr(p.targetPrice)}</strong></div>
    <div class="stat-chip"><span>Lowest</span><strong class="mono">${formatInr(p.lowestPrice)}</strong></div>
    <div class="stat-chip"><span>Average</span><strong class="mono">${formatInr(avg)}</strong></div>
  `;

  const w = 520;
  const h = 210;
  const padL = 56;
  const padR = 16;
  const padT = 18;
  const padB = 28;
  const allVals = [...prices, p.targetPrice].filter((v) => v > 0);
  const minV = Math.min(...allVals) * 0.94;
  const maxV = Math.max(...allVals) * 1.05;
  const spanV = Math.max(1, maxV - minV);

  const xFor = (idx) => {
    if (history.length === 1) return padL + (w - padL - padR) / 2;
    return padL + (idx / (history.length - 1)) * (w - padL - padR);
  };
  const yFor = (val) => padT + ((maxV - val) / spanV) * (h - padT - padB);

  const points = history.map((pt, i) => ({ x: xFor(i), y: yFor(pt.price), pt }));
  const linePath = points.map((pt, i) => `${i === 0 ? 'M' : 'L'} ${pt.x.toFixed(1)} ${pt.y.toFixed(1)}`).join(' ');
  const areaPath =
    points.length > 1
      ? `${linePath} L ${points[points.length - 1].x.toFixed(1)} ${(h - padB).toFixed(1)} L ${points[0].x.toFixed(1)} ${(h - padB).toFixed(1)} Z`
      : '';
  const targetY = yFor(p.targetPrice);

  const circles = points
    .map(
      ({ x, y, pt }) =>
        `<circle cx="${x.toFixed(1)}" cy="${y.toFixed(1)}" r="4" fill="#ffffff" stroke="#059669" stroke-width="2.2"><title>${formatInr(pt.price)} at ${formatTime(pt.timestamp)}</title></circle>`
    )
    .join('');

  els.chartContainer.innerHTML = `
    <svg class="chart-svg" viewBox="0 0 ${w} ${h}" role="img" aria-label="Price history chart">
      <defs>
        <linearGradient id="areaGrad" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stop-color="#059669" stop-opacity="0.22" />
          <stop offset="100%" stop-color="#059669" stop-opacity="0.01" />
        </linearGradient>
      </defs>
      <line x1="${padL}" y1="${padT}" x2="${w - padR}" y2="${padT}" stroke="#e4eae2" />
      <line x1="${padL}" y1="${h - padB}" x2="${w - padR}" y2="${h - padB}" stroke="#e4eae2" />
      <text x="${padL - 8}" y="${padT + 4}" text-anchor="end" font-size="10" fill="#52606d" class="mono">${formatInr(maxV)}</text>
      <text x="${padL - 8}" y="${h - padB + 4}" text-anchor="end" font-size="10" fill="#52606d" class="mono">${formatInr(minV)}</text>
      <line x1="${padL}" y1="${targetY.toFixed(1)}" x2="${w - padR}" y2="${targetY.toFixed(1)}" stroke="#059669" stroke-width="1.5" stroke-dasharray="5 4" />
      <text x="${w - padR - 4}" y="${Math.max(padT + 10, targetY - 5).toFixed(1)}" text-anchor="end" font-size="10" font-weight="600" fill="#065f46" class="mono">Target ${formatInr(p.targetPrice)}</text>
      ${areaPath ? `<path d="${areaPath}" fill="url(#areaGrad)" />` : ''}
      ${points.length > 1 ? `<path d="${linePath}" fill="none" stroke="#059669" stroke-width="2.6" stroke-linejoin="round" stroke-linecap="round" />` : ''}
      ${circles}
    </svg>
  `;
}

function renderAlerts() {
  if (!state.alerts.length) {
    els.alertsList.innerHTML = `<div class="empty-box">No price-drop or restock alerts yet. Trigger a manual alert or wait for an event!</div>`;
    return;
  }
  els.alertsList.innerHTML = state.alerts
    .slice(0, 30)
    .map(
      (a) => `
      <div class="alert-row ${a.acknowledged ? '' : 'unread'}">
        <div class="alert-row-top">
          <span>${escapeHtml(a.productTitle)}${a.sizeLabel ? ` <span class="badge badge-cobalt">Size ${escapeHtml(a.sizeLabel)}</span>` : ''}</span>
          <span class="mono" style="color:var(--emerald-dark)">${formatInr(a.newPrice)}</span>
        </div>
        <div class="alert-msg">${escapeHtml(a.message)} • ${formatTime(a.createdAt)}</div>
      </div>
    `
    )
    .join('');
}

function renderLogs(logs) {
  if (!logs.length) {
    els.logsList.innerHTML = `<div class="log-line">Waiting for server logs…</div>`;
    return;
  }
  els.logsList.innerHTML = logs
    .map(
      (l) =>
        `<div class="log-line log-${escapeHtml(l.level)}">[${formatTime(l.timestamp)}] ${escapeHtml(l.message)}</div>`
    )
    .join('');
}

async function loadAll() {
  const [prodRes, alertsRes] = await Promise.all([api('/api/products'), api('/api/alerts')]);
  state.products = prodRes.products || [];
  state.status = prodRes.status || null;
  state.alerts = alertsRes.alerts || [];
  renderStatus();
  renderProducts();
  renderAlerts();
}

function upsertProduct(product) {
  const idx = state.products.findIndex((p) => p.id === product.id);
  if (idx >= 0) state.products[idx] = product;
  else state.products.unshift(product);
  renderProducts();
}

function connectSse() {
  const source = new EventSource('/api/events');

  source.addEventListener('connected', (e) => {
    const data = JSON.parse(e.data);
    els.sseBadge.className = 'status-pill status-live';
    els.sseLabel.textContent = 'Live SSE Stream';
    if (data.status) {
      state.status = data.status;
      renderStatus();
    }
  });

  source.addEventListener('status_update', (e) => {
    state.status = JSON.parse(e.data);
    renderStatus();
  });

  source.addEventListener('product_added', (e) => {
    const { product } = JSON.parse(e.data);
    if (product) upsertProduct(product);
  });

  source.addEventListener('product_updated', (e) => {
    const { product } = JSON.parse(e.data);
    if (product) upsertProduct(product);
  });

  source.addEventListener('product_deleted', (e) => {
    const { id } = JSON.parse(e.data);
    state.products = state.products.filter((p) => p.id !== id);
    renderProducts();
  });

  const handleAlertEvent = (e) => {
    const { alert, product } = JSON.parse(e.data);
    if (product) upsertProduct(product);
    if (alert) {
      state.alerts = [alert, ...state.alerts.filter((a) => a.id !== alert.id)];
      renderAlerts();
      showToast(`${alert.productTitle}: ${alert.message}`);
    }
  };

  source.addEventListener('price_drop', handleAlertEvent);
  source.addEventListener('manual_alert', handleAlertEvent);
  source.addEventListener('size_back_in_stock', handleAlertEvent);

  source.onerror = () => {
    els.sseBadge.className = 'status-pill status-connecting';
    els.sseLabel.textContent = 'Reconnecting SSE…';
  };
}

// Event Listeners
els.addProductForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  els.addSubmitBtn.disabled = true;
  els.addSubmitBtn.textContent = 'Scraping Flipkart…';
  try {
    const rawSizes = document.getElementById('watchSizesInput').value.trim();
    const selectedSizes = rawSizes
      ? rawSizes.split(',').map((s) => s.trim()).filter(Boolean)
      : [];

    const payload = {
      url: document.getElementById('productUrl').value.trim(),
      targetPrice: Number(document.getElementById('targetPrice').value),
      initialPrice: document.getElementById('initialPrice').value ? Number(document.getElementById('initialPrice').value) : undefined,
      title: document.getElementById('productTitle').value.trim() || undefined,
      selectedSizes,
      alertOnAnyDrop: document.getElementById('alertOnAnyDrop').checked,
      alertOnSizeBackInStock: document.getElementById('alertOnSizeRestock').checked,
      alertPriceDropOnlyForSelectedSizes: document.getElementById('alertPriceOnlySelectedSizes').checked,
    };
    const res = await api('/api/products', { method: 'POST', body: JSON.stringify(payload) });
    state.selectedId = res.product.id;
    upsertProduct(res.product);
    els.addProductForm.reset();
    document.getElementById('alertOnAnyDrop').checked = true;
    document.getElementById('alertOnSizeRestock').checked = true;
    showToast(res.scrapeOk ? `Tracking "${res.product.title}"!` : `Added "${res.product.title}" with fallback price.`);
  } catch (err) {
    showToast(`Error: ${err.message}`);
  } finally {
    els.addSubmitBtn.disabled = false;
    els.addSubmitBtn.textContent = '+ Add & Scrape Listing';
  }
});

els.productsList.addEventListener('click', async (e) => {
  const btn = e.target.closest('button[data-action]');
  if (btn) {
    e.stopPropagation();
    const id = btn.dataset.id;
    const action = btn.dataset.action;
    try {
      if (action === 'check') {
        btn.disabled = true;
        await api(`/api/products/${encodeURIComponent(id)}/check`, { method: 'POST' });
        showToast('Live scrape completed.');
      } else if (action === 'alert') {
        await api(`/api/products/${encodeURIComponent(id)}/manual-alert`, { method: 'POST', body: '{}' });
      } else if (action === 'drop') {
        await api(`/api/products/${encodeURIComponent(id)}/simulate-drop`, { method: 'POST', body: '{}' });
      } else if (action === 'restock') {
        await api(`/api/products/${encodeURIComponent(id)}/simulate-restock`, { method: 'POST', body: '{}' });
      } else if (action === 'delete') {
        await api(`/api/products/${encodeURIComponent(id)}`, { method: 'DELETE' });
        showToast('Removed product.');
      }
    } catch (err) {
      showToast(`Action failed: ${err.message}`);
    } finally {
      btn.disabled = false;
    }
    return;
  }

  const card = e.target.closest('.product-item');
  if (card) {
    state.selectedId = card.dataset.id;
    renderProducts();
  }
});

els.sizeChipsContainer.addEventListener('click', async (e) => {
  const chip = e.target.closest('[data-size-toggle]');
  if (!chip || !state.selectedId) return;
  const p = state.products.find((item) => item.id === state.selectedId);
  if (!p) return;

  const label = chip.dataset.sizeToggle;
  const currentSelected = p.selectedSizes || [];
  const exists = currentSelected.some((s) => s.toUpperCase() === label.toUpperCase());
  const nextSelected = exists
    ? currentSelected.filter((s) => s.toUpperCase() !== label.toUpperCase())
    : [...currentSelected, label];

  try {
    await api(`/api/products/${encodeURIComponent(p.id)}`, {
      method: 'PATCH',
      body: JSON.stringify({ selectedSizes: nextSelected }),
    });
    showToast(exists ? `Stopped watching size ${label}` : `Watching size ${label}`);
  } catch (err) {
    showToast(`Failed to update size selection: ${err.message}`);
  }
});

els.addSizeBtn.addEventListener('click', async () => {
  if (!state.selectedId) return;
  const label = els.customSizeInput.value.trim();
  if (!label) return;
  const inStock = els.customSizeStockSelect.value === 'true';
  try {
    await api(`/api/products/${encodeURIComponent(state.selectedId)}/size-stock`, {
      method: 'POST',
      body: JSON.stringify({ label, inStock }),
    });
    const p = state.products.find((item) => item.id === state.selectedId);
    const currentSelected = p?.selectedSizes || [];
    if (!currentSelected.some((s) => s.toUpperCase() === label.toUpperCase())) {
      await api(`/api/products/${encodeURIComponent(state.selectedId)}`, {
        method: 'PATCH',
        body: JSON.stringify({ selectedSizes: [...currentSelected, label] }),
      });
    }
    els.customSizeInput.value = '';
    showToast(`Added size ${label} (${inStock ? 'In Stock' : 'Unavailable'})`);
  } catch (err) {
    showToast(`Could not add size: ${err.message}`);
  }
});

async function updateSizeRuleToggles() {
  if (!state.selectedId) return;
  try {
    await api(`/api/products/${encodeURIComponent(state.selectedId)}`, {
      method: 'PATCH',
      body: JSON.stringify({
        alertOnSizeBackInStock: els.detailRestockToggle.checked,
        alertPriceDropOnlyForSelectedSizes: els.detailSizeScopedPriceToggle.checked,
      }),
    });
    showToast('Size alert rules saved.');
  } catch (err) {
    showToast(`Rule update failed: ${err.message}`);
  }
}

els.detailRestockToggle.addEventListener('change', updateSizeRuleToggles);
els.detailSizeScopedPriceToggle.addEventListener('change', updateSizeRuleToggles);

els.saveTargetBtn.addEventListener('click', async () => {
  if (!state.selectedId) return;
  const targetPrice = Number(els.editTargetInput.value);
  if (!Number.isFinite(targetPrice) || targetPrice <= 0) return showToast('Enter a valid positive ₹ threshold.');
  try {
    await api(`/api/products/${encodeURIComponent(state.selectedId)}`, {
      method: 'PATCH',
      body: JSON.stringify({ targetPrice }),
    });
    showToast(`Target price updated to ${formatInr(targetPrice)}`);
  } catch (err) {
    showToast(`Update failed: ${err.message}`);
  }
});

els.detailCheckBtn.addEventListener('click', async () => {
  if (!state.selectedId) return;
  els.detailCheckBtn.disabled = true;
  try {
    await api(`/api/products/${encodeURIComponent(state.selectedId)}/check`, { method: 'POST' });
    showToast('Checked Flipkart price & size stock.');
  } catch (err) {
    showToast(`Scrape error: ${err.message}`);
  } finally {
    els.detailCheckBtn.disabled = false;
  }
});

els.detailManualAlertBtn.addEventListener('click', async () => {
  if (!state.selectedId) return;
  try {
    await api(`/api/products/${encodeURIComponent(state.selectedId)}/manual-alert`, { method: 'POST', body: '{}' });
  } catch (err) {
    showToast(`Alert failed: ${err.message}`);
  }
});

els.detailSimulateDropBtn.addEventListener('click', async () => {
  if (!state.selectedId) return;
  try {
    await api(`/api/products/${encodeURIComponent(state.selectedId)}/simulate-drop`, { method: 'POST', body: '{}' });
  } catch (err) {
    showToast(`Test drop failed: ${err.message}`);
  }
});

els.detailSimulateRestockBtn.addEventListener('click', async () => {
  if (!state.selectedId) return;
  try {
    await api(`/api/products/${encodeURIComponent(state.selectedId)}/simulate-restock`, { method: 'POST', body: '{}' });
  } catch (err) {
    showToast(`Test restock failed: ${err.message}`);
  }
});

els.scrapeAllBtn.addEventListener('click', async () => {
  els.scrapeAllBtn.disabled = true;
  try {
    await api('/api/scrape-all', { method: 'POST' });
    showToast('Scrape cycle finished.');
  } catch (err) {
    showToast(`Scrape failed: ${err.message}`);
  } finally {
    els.scrapeAllBtn.disabled = false;
  }
});

async function updateConfig() {
  try {
    await api('/api/config', {
      method: 'PATCH',
      body: JSON.stringify({
        intervalSeconds: Number(els.intervalSelect.value),
        autoScrapeEnabled: els.autoScrapeToggle.checked,
      }),
    });
    showToast('Server schedule updated.');
  } catch (err) {
    showToast(`Config error: ${err.message}`);
  }
}

els.intervalSelect.addEventListener('change', updateConfig);
els.autoScrapeToggle.addEventListener('change', updateConfig);

els.markReadBtn.addEventListener('click', async () => {
  const res = await api('/api/alerts/read-all', { method: 'POST' });
  state.alerts = res.alerts || [];
  renderAlerts();
});

els.clearAlertsBtn.addEventListener('click', async () => {
  await api('/api/alerts', { method: 'DELETE' });
  state.alerts = [];
  renderAlerts();
});

loadAll().then(connectSse);
setInterval(updateCountdown, 1000);
