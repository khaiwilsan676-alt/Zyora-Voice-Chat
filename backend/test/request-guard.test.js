"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { createRateLimiter } = require("../request-guard");

function invoke(middleware, ip) {
  let nextCalls = 0;
  let statusCode = 200;
  let body;
  const req = { ip, socket: { remoteAddress: ip } };
  const res = {
    status(code) { statusCode = code; return this; },
    json(value) { body = value; return this; }
  };
  middleware(req, res, () => { nextCalls += 1; });
  return { nextCalls, statusCode, body };
}

test("allows requests up to the configured limit and rejects the next request", () => {
  let time = 1000;
  const limiter = createRateLimiter({ limit: 2, windowMs: 1000, now: () => time });
  assert.equal(invoke(limiter, "192.0.2.1").nextCalls, 1);
  assert.equal(invoke(limiter, "192.0.2.1").nextCalls, 1);
  const rejected = invoke(limiter, "192.0.2.1");
  assert.equal(rejected.statusCode, 429);
  assert.equal(rejected.body.error, "Too many requests");
  time += 1000;
  assert.equal(invoke(limiter, "192.0.2.1").nextCalls, 1);
});

test("keeps client tracking bounded under many distinct IPs", () => {
  const limiter = createRateLimiter({ limit: 5, maxKeys: 3 });
  for (let i = 0; i < 100; i += 1) assert.equal(invoke(limiter, "192.0.2." + i).nextCalls, 1);
  assert.equal(invoke(limiter, "198.51.100.1").nextCalls, 1);
});

test("validates unsafe limiter configuration", () => {
  assert.throws(() => createRateLimiter({ limit: 0 }), TypeError);
  assert.throws(() => createRateLimiter({ maxKeys: 0 }), TypeError);
});
