"use strict";

function createRateLimiter({ limit = 240, windowMs = 60_000, maxKeys = 10_000, now = Date.now } = {}) {
  if (!Number.isInteger(limit) || limit < 1) throw new TypeError("limit must be a positive integer");
  if (!Number.isFinite(windowMs) || windowMs < 1) throw new TypeError("windowMs must be positive");
  if (!Number.isInteger(maxKeys) || maxKeys < 1) throw new TypeError("maxKeys must be a positive integer");

  const clients = new Map();
  let requestsSinceSweep = 0;

  return function rateLimit(req, res, next) {
    const timestamp = now();
    const ip = String(req.ip || req.socket?.remoteAddress || "unknown").slice(0, 128);
    let entry = clients.get(ip);

    if (!entry || timestamp - entry.startedAt >= windowMs || timestamp < entry.startedAt) {
      entry = { startedAt: timestamp, count: 0 };
      clients.delete(ip);
      clients.set(ip, entry);
    } else {
      // Refresh insertion order so the map can evict least-recently-used keys.
      clients.delete(ip);
      clients.set(ip, entry);
    }

    entry.count += 1;
    requestsSinceSweep += 1;

    if (requestsSinceSweep >= 256) {
      requestsSinceSweep = 0;
      for (const [key, value] of clients) {
        if (timestamp - value.startedAt >= windowMs || timestamp < value.startedAt) clients.delete(key);
      }
    }

    while (clients.size > maxKeys) {
      const oldestKey = clients.keys().next().value;
      if (oldestKey === undefined) break;
      clients.delete(oldestKey);
    }

    if (entry.count > limit) {
      return res.status(429).json({ error: "Too many requests" });
    }
    return next();
  };
}

module.exports = { createRateLimiter };
