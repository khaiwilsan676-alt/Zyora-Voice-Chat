"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { encodeGetBannersResponse, encodeGetLevelProfileResponse } = require("../protobuf-banners");

function readVarint(buffer, state) {
  let value = 0;
  let shift = 0;
  while (state.offset < buffer.length) {
    const byte = buffer[state.offset++];
    value |= (byte & 0x7f) << shift;
    if ((byte & 0x80) === 0) return value >>> 0;
    shift += 7;
    if (shift > 35) throw new Error("Invalid varint");
  }
  throw new Error("Truncated varint");
}

function readString(buffer, state) {
  const length = readVarint(buffer, state);
  const end = state.offset + length;
  if (end > buffer.length) throw new Error("Truncated string");
  const value = buffer.toString("utf8", state.offset, end);
  state.offset = end;
  return value;
}

test("encodes banner fields using the shared Protobuf field numbers", () => {
  const encoded = encodeGetBannersResponse([{
    id: "banner-1", name: "Welcome", days: 7,
    link: "https://example.com", imageUrl: "https://cdn.example.com/a.png",
    expiresAt: "2026-12-31T00:00:00.000Z"
  }]);
  const state = { offset: 0 };
  assert.equal(readVarint(encoded, state), 10);
  const messageLength = readVarint(encoded, state);
  const end = state.offset + messageLength;
  const fields = {};
  while (state.offset < end) {
    const tag = readVarint(encoded, state);
    const field = tag >>> 3;
    const wire = tag & 7;
    fields[field] = wire === 2 ? readString(encoded, state) : readVarint(encoded, state);
  }
  assert.deepEqual(fields, {
    1: "banner-1", 2: "Welcome", 3: 7, 4: "https://example.com",
    5: "https://cdn.example.com/a.png", 6: "2026-12-31T00:00:00.000Z"
  });
  assert.equal(state.offset, end);
});

test("encodes an error-only response and an empty response", () => {
  const error = encodeGetBannersResponse([], "Banner storage unavailable");
  assert.ok(error.length > 0);
  assert.deepEqual(encodeGetBannersResponse([]), Buffer.alloc(0));
});


test("encodes canonical level profile fields and preserves nested profile JSON", () => {
  const encoded = encodeGetLevelProfileResponse({
    uid: "firebase-uid",
    id: "firebase-uid",
    appLongId: "firebase-uid",
    accountId: "100002",
    name: "Zyora User",
    image: "https://cdn.example.com/avatar.png",
    level: 16,
    levelExp: 950000,
    exp: 950000,
    profile: { name: "Zyora User", level: 16 },
    userData: { exp: 950000 }
  });
  const state = { offset: 0 };
  assert.equal(readVarint(encoded, state), 8);
  assert.equal(readVarint(encoded, state), 1);
  assert.equal(readVarint(encoded, state), 18);
  const messageLength = readVarint(encoded, state);
  const end = state.offset + messageLength;
  const fields = {};
  while (state.offset < end) {
    const tag = readVarint(encoded, state);
    const field = tag >>> 3;
    const wire = tag & 7;
    fields[field] = wire === 2 ? readString(encoded, state) : readVarint(encoded, state);
  }
  assert.equal(fields[1], "firebase-uid");
  assert.equal(fields[4], "100002");
  assert.equal(fields[5], "Zyora User");
  assert.equal(fields[6], "https://cdn.example.com/avatar.png");
  assert.equal(fields[7], 16);
  assert.equal(fields[8], 950000);
  assert.deepEqual(JSON.parse(fields[10]), { name: "Zyora User", level: 16 });
  assert.deepEqual(JSON.parse(fields[11]), { exp: 950000 });
  assert.equal(state.offset, end);
});

test("encodes a missing profile as a Protobuf error field", () => {
  const encoded = encodeGetLevelProfileResponse(null, "User not found");
  const state = { offset: 0 };
  assert.equal(readVarint(encoded, state), 26);
  assert.equal(readString(encoded, state), "User not found");
  assert.equal(state.offset, encoded.length);
});
