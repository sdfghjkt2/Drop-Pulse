const USER_AGENTS = [
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
  'Mozilla/5.0 (Macintosh; Intel Mac OS X 14_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36',
  'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
];

function isValidFlipkartUrl(rawUrl) {
  if (!rawUrl || typeof rawUrl !== 'string') return false;
  try {
    const parsed = new URL(rawUrl.trim());
    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return false;
    const host = parsed.hostname.toLowerCase();
    return (
      host === 'flipkart.com' ||
      host.endsWith('.flipkart.com') ||
      host === 'fkrt.it' ||
      host.endsWith('.fkrt.it')
    );
  } catch {
    return false;
  }
}

function normalizeUrl(rawUrl) {
  const parsed = new URL(rawUrl.trim());
  const pid = parsed.searchParams.get('pid');
  const lid = parsed.searchParams.get('lid');
  parsed.hash = '';
  if (parsed.hostname.includes('flipkart.com') && (pid || lid)) {
    const clean = new URL(`${parsed.origin}${parsed.pathname}`);
    if (pid) clean.searchParams.set('pid', pid);
    if (lid) clean.searchParams.set('lid', lid);
    return clean.toString();
  }
  return parsed.toString();
}

function decodeHtmlEntities(text) {
  if (!text) return '';
  return text
    .replace(/&amp;/g, '&')
    .replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'")
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&nbsp;/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function parsePriceNumber(value) {
  if (typeof value === 'number' && Number.isFinite(value) && value > 0) {
    return Math.round(value);
  }
  if (typeof value !== 'string') return null;
  const cleaned = value.replace(/[^0-9.]/g, '');
  if (!cleaned) return null;
  const num = Number(cleaned);
  if (!Number.isFinite(num) || num <= 0 || num > 10000000) return null;
  return Math.round(num);
}

function normalizeSizeLabel(raw) {
  if (!raw || typeof raw !== 'string') return '';
  return decodeHtmlEntities(raw).trim().slice(0, 24);
}

function isPlausibleSizeLabel(label) {
  if (!label || label.length > 18) return false;
  // Standard apparel sizes, numeric waist/shoe sizes, UK/EU/US sizes, RAM/Storage variants
  return /^(?:XXS|XS|S|M|L|XL|XXL|2XL|3XL|4XL|5XL|FREE\s*SIZE|\d{1,2}(?:\.\d)?|(?:UK|US|EU|IND)\s*\d{1,2}(?:\.\d)?|\d+\s*(?:GB|TB|ML|L|G|KG))$/i.test(
    label.trim()
  );
}

function deduplicateSizes(list) {
  const map = new Map();
  const now = Date.now();
  for (const item of list) {
    const label = normalizeSizeLabel(item.label);
    if (!label) continue;
    const key = label.toUpperCase();
    const existing = map.get(key);
    if (!existing) {
      map.set(key, {
        label,
        inStock: Boolean(item.inStock),
        price: parsePriceNumber(item.price) || null,
        url: item.url ? String(item.url) : null,
        lastChangedAt: item.lastChangedAt || now,
      });
    } else if (item.inStock && !existing.inStock) {
      existing.inStock = true;
    }
  }
  return Array.from(map.values());
}

function extractSizesFromInitialState(html) {
  const sizes = [];

  // Pattern 1: Flipkart swatch attributeValues JSON objects with value + outOfStock / disabled / availability
  const swatchSectionRegex =
    /"(?:attributeOptions|attributeValues|swatchOptions|sizeOptions)"\s*:\s*\[([\s\S]{1,12000}?)\]/gi;
  let sectionMatch;
  while ((sectionMatch = swatchSectionRegex.exec(html)) !== null) {
    const block = sectionMatch[1];
    const entryRegex = /\{[^{}]*"value"\s*:\s*"([^"]{1,24})"[^{}]*\}/g;
    let entryMatch;
    while ((entryMatch = entryRegex.exec(block)) !== null) {
      const objStr = entryMatch[0];
      const label = normalizeSizeLabel(entryMatch[1]);
      if (!isPlausibleSizeLabel(label)) continue;

      const outOfStockFlag =
        /"(?:outOfStock|isOutOfStock|disabled|faded|notAvailable)"\s*:\s*true/i.test(objStr) ||
        /"(?:availability|status|stockStatus)"\s*:\s*"(?:OUT_OF_STOCK|UNAVAILABLE|NOT_AVAILABLE|SOLD_OUT)"/i.test(
          objStr
        );
      const priceMatch = objStr.match(/"(?:price|finalPrice|sellingPrice)"\s*:\s*"?(\d+(?:\.\d+)?)"?/i);
      sizes.push({
        label,
        inStock: !outOfStockFlag,
        price: priceMatch ? parsePriceNumber(priceMatch[1]) : null,
      });
    }
  }

  // Pattern 2: Individual size swatch anchors inside Flipkart size list containers (id="swatch-*-size")
  const swatchAnchorRegex =
    /<li[^>]*id=["']swatch-\d+-size["'][^>]*>([\s\S]*?)<\/li>/gi;
  let liMatch;
  while ((liMatch = swatchAnchorRegex.exec(html)) !== null) {
    const snippet = liMatch[0];
    const textMatch = snippet.match(/<a[^>]*>([\s\S]*?)<\/a>/i);
    const rawLabel = textMatch ? textMatch[1].replace(/<[^>]+>/g, '') : '';
    const label = normalizeSizeLabel(rawLabel);
    if (!label || label.length > 20) continue;

    // Flipkart applies faded/strikethrough/out-of-stock classes on unavailable size anchors
    const isUnavailable =
      /(?:out[-_]?of[-_]?stock|unavailable|disabled|faded|strikethrough|_1fGeJ5\s+PP89DC|CDDksN\s+a-disabled|hSEbzK|J\+93\+8)/i.test(
        snippet
      ) || /aria-disabled=["']true["']/i.test(snippet);

    const hrefMatch = snippet.match(/href=["']([^"']+)["']/i);
    const variantUrl =
      hrefMatch && hrefMatch[1].startsWith('/')
        ? `https://www.flipkart.com${hrefMatch[1]}`
        : hrefMatch
        ? hrefMatch[1]
        : null;

    sizes.push({
      label,
      inStock: !isUnavailable,
      url: variantUrl,
    });
  }

  return deduplicateSizes(sizes);
}

function extractFromJsonLd(html) {
  const result = { title: null, price: null, mrp: null, imageUrl: null, inStock: true, sizes: [] };
  const scriptRegex = /<script[^>]*type=["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/gi;
  let match;
  while ((match = scriptRegex.exec(html)) !== null) {
    try {
      const raw = match[1].trim();
      const parsed = JSON.parse(raw);
      const items = Array.isArray(parsed) ? parsed : [parsed];
      for (const item of items) {
        if (!item || typeof item !== 'object') continue;
        const type = Array.isArray(item['@type']) ? item['@type'] : [item['@type']];
        if (!type.includes('Product') && !type.includes('ProductGroup')) continue;

        if (item.name && !result.title) {
          result.title = decodeHtmlEntities(String(item.name));
        }
        if (item.image && !result.imageUrl) {
          const img = Array.isArray(item.image) ? item.image[0] : item.image;
          if (typeof img === 'string') result.imageUrl = img;
          else if (img && typeof img.url === 'string') result.imageUrl = img.url;
        }
        if (Array.isArray(item.hasVariant)) {
          for (const v of item.hasVariant) {
            if (!v || typeof v !== 'object') continue;
            const sizeLabel = normalizeSizeLabel(String(v.size || ''));
            if (!sizeLabel) continue;
            const vOffer = Array.isArray(v.offers) ? v.offers[0] : v.offers;
            const vInStock =
              !vOffer ||
              typeof vOffer.availability !== 'string' ||
              !vOffer.availability.toLowerCase().includes('outofstock');
            const vPrice = vOffer ? parsePriceNumber(vOffer.price) : null;
            result.sizes.push({
              label: sizeLabel,
              inStock: vInStock,
              price: vPrice,
              url: v.url || null,
            });
          }
        }
        const offers = Array.isArray(item.offers) ? item.offers[0] : item.offers;
        if (offers && typeof offers === 'object') {
          const p = parsePriceNumber(offers.price ?? offers.lowPrice);
          if (p) result.price = p;
          const high = parsePriceNumber(offers.highPrice);
          if (high && (!result.price || high >= result.price)) result.mrp = high;
          if (typeof offers.availability === 'string') {
            result.inStock = !offers.availability.toLowerCase().includes('outofstock');
          }
        }
      }
    } catch {
      // ignore malformed JSON-LD blocks
    }
  }
  result.sizes = deduplicateSizes(result.sizes);
  return result;
}

function extractFromInitialState(html) {
  const result = { title: null, price: null, mrp: null, imageUrl: null };
  const finalPriceMatch =
    html.match(/"finalPrice"\s*:\s*\{[^}]*"(?:decimalValue|value)"\s*:\s*"?(\d+(?:\.\d+)?)"?/i) ||
    html.match(/"sellingPrice"\s*:\s*\{[^}]*"(?:decimalValue|value)"\s*:\s*"?(\d+(?:\.\d+)?)"?/i);
  if (finalPriceMatch) {
    result.price = parsePriceNumber(finalPriceMatch[1]);
  }

  const mrpMatch = html.match(/"mrp"\s*:\s*\{[^}]*"(?:decimalValue|value)"\s*:\s*"?(\d+(?:\.\d+)?)"?/i);
  if (mrpMatch) {
    result.mrp = parsePriceNumber(mrpMatch[1]);
  }

  const titleMatch = html.match(/"titles"\s*:\s*\{[^}]*"title"\s*:\s*"([^"]{3,220})"/i);
  if (titleMatch) {
    result.title = decodeHtmlEntities(titleMatch[1].replace(/\\u002F/g, '/'));
  }

  return result;
}

function extractFromHtmlFallbacks(html) {
  const result = { title: null, price: null, mrp: null, imageUrl: null };

  const ogTitle =
    html.match(/<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']/i) ||
    html.match(/<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:title["']/i);
  if (ogTitle) {
    result.title = decodeHtmlEntities(ogTitle[1]).replace(/\s*\|\s*Flipkart.*$/i, '').trim();
  }

  if (!result.title) {
    const h1Match = html.match(/<span[^>]*class=["'][^"']*(?:VU-ZEz|B_NuCI)[^"']*["'][^>]*>([\s\S]*?)<\/span>/i);
    if (h1Match) {
      result.title = decodeHtmlEntities(h1Match[1].replace(/<[^>]+>/g, ''));
    }
  }

  if (!result.title) {
    const titleTag = html.match(/<title[^>]*>([\s\S]*?)<\/title>/i);
    if (titleTag) {
      result.title = decodeHtmlEntities(titleTag[1])
        .replace(/\s*Online at Best Price.*$/i, '')
        .replace(/\s*\|\s*Flipkart.*$/i, '')
        .trim();
    }
  }

  const ogImage =
    html.match(/<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']/i) ||
    html.match(/<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:image["']/i);
  if (ogImage) {
    result.imageUrl = ogImage[1];
  }

  const pricePatterns = [
    /<div[^>]*class=["'][^"']*(?:Nx9bqj|CxhGGd|_30jeq3|_16Jk6d)[^"']*["'][^>]*>\s*(?:₹|&#8377;|Rs\.?)\s*([0-9,]+)/i,
    /<span[^>]*class=["'][^"']*(?:Nx9bqj|_30jeq3)[^"']*["'][^>]*>\s*(?:₹|&#8377;|Rs\.?)\s*([0-9,]+)/i,
    /(?:₹|&#8377;)\s*([1-9][0-9]{1,2}(?:,[0-9]{2,3})+|[1-9][0-9]{2,6})/,
  ];

  for (const regex of pricePatterns) {
    const m = html.match(regex);
    if (m) {
      const parsed = parsePriceNumber(m[1]);
      if (parsed) {
        result.price = parsed;
        break;
      }
    }
  }

  const mrpPatterns = [
    /<div[^>]*class=["'][^"']*(?:yRaY8j|A6\+E6v|_3I9_wc|_2p6lqe)[^"']*["'][^>]*>\s*(?:₹|&#8377;|Rs\.?)\s*([0-9,]+)/i,
  ];
  for (const regex of mrpPatterns) {
    const m = html.match(regex);
    if (m) {
      const parsed = parsePriceNumber(m[1]);
      if (parsed) {
        result.mrp = parsed;
        break;
      }
    }
  }

  return result;
}

function titleFromUrlSlug(rawUrl) {
  try {
    const parsed = new URL(rawUrl);
    const segments = parsed.pathname.split('/').filter(Boolean);
    if (segments.length > 0 && segments[0] !== 'p') {
      return segments[0]
        .replace(/-/g, ' ')
        .replace(/\b\w/g, (c) => c.toUpperCase())
        .slice(0, 90);
    }
  } catch {
    // ignore
  }
  return 'Flipkart Product';
}

async function scrapeFlipkartProduct(rawUrl, timeoutMs = 15000) {
  const url = normalizeUrl(rawUrl);
  const ua = USER_AGENTS[Math.floor(Math.random() * USER_AGENTS.length)];
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);

  try {
    const response = await fetch(url, {
      method: 'GET',
      redirect: 'follow',
      signal: controller.signal,
      headers: {
        'User-Agent': ua,
        Accept: 'text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8',
        'Accept-Language': 'en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7',
        'Cache-Control': 'no-cache',
        Pragma: 'no-cache',
        Referer: 'https://www.flipkart.com/',
        'Upgrade-Insecure-Requests': '1',
      },
    });

    if (response.status === 403 || response.status === 429 || response.status === 503) {
      return {
        ok: false,
        status: 'blocked',
        httpStatus: response.status,
        sizes: [],
        error: `Flipkart rate-limited or blocked automated request (HTTP ${response.status}). You can retry later, edit sizes/price manually, or use Test Drop / Test Restock to verify alerts.`,
      };
    }

    if (!response.ok) {
      return {
        ok: false,
        status: 'error',
        httpStatus: response.status,
        sizes: [],
        error: `Flipkart returned HTTP ${response.status}.`,
      };
    }

    const html = await response.text();
    const lower = html.toLowerCase();
    if (
      (lower.includes('captcha') && lower.includes('verify')) ||
      lower.includes('access denied') ||
      html.length < 1500
    ) {
      return {
        ok: false,
        status: 'blocked',
        httpStatus: response.status,
        sizes: [],
        error: 'Flipkart returned an anti-bot verification page. Retry shortly or edit/test prices & sizes manually.',
      };
    }

    const ld = extractFromJsonLd(html);
    const state = extractFromInitialState(html);
    const fallback = extractFromHtmlFallbacks(html);
    const scrapedSizes = deduplicateSizes([...ld.sizes, ...extractSizesFromInitialState(html)]);

    const price = ld.price ?? state.price ?? fallback.price;
    const mrp = ld.mrp ?? state.mrp ?? fallback.mrp ?? price;
    const title = ld.title || state.title || fallback.title || titleFromUrlSlug(url);
    const imageUrl = ld.imageUrl || state.imageUrl || fallback.imageUrl || '';

    if (!price) {
      return {
        ok: false,
        status: 'blocked',
        httpStatus: response.status,
        title,
        imageUrl,
        sizes: scrapedSizes,
        error: 'Page fetched, but Flipkart price markup could not be parsed (layout or anti-bot wall).',
      };
    }

    return {
      ok: true,
      status: 'ok',
      url: response.url || url,
      title,
      price,
      mrp: mrp && mrp >= price ? mrp : price,
      imageUrl,
      inStock: ld.inStock,
      sizes: scrapedSizes,
    };
  } catch (err) {
    const isTimeout = err.name === 'AbortError';
    return {
      ok: false,
      status: 'error',
      sizes: [],
      error: isTimeout
        ? `Request timed out after ${Math.round(timeoutMs / 1000)}s while contacting Flipkart.`
        : `Network error fetching Flipkart: ${err.message}`,
    };
  } finally {
    clearTimeout(timer);
  }
}

module.exports = {
  isValidFlipkartUrl,
  normalizeUrl,
  scrapeFlipkartProduct,
  titleFromUrlSlug,
  deduplicateSizes,
  normalizeSizeLabel,
};
