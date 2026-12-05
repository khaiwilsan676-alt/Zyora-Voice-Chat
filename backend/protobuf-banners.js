"use strict";

// Wire-compatible encoder for android-native/app/src/main/proto/zyora_banners.proto.
// Kept dependency-free so the existing Render install and lockfile remain unchanged.
function encodeVarint(value) {
  let remaining = BigInt(Math.max(0, Math.trunc(Number(value) || 0)));
  const bytes = [];
  while (remaining > 0x7fn) {
    bytes.push(Number((remaining & 0x7fn) | 0x80n));
    remaining >>= 7n;
  }
  bytes.push(Number(remaining));
  return Buffer.from(bytes);
}

function encodeString(fieldNumber, value) {
  const text = String(value ?? "");
  if (!text) return Buffer.alloc(0);
  const payload = Buffer.from(text, "utf8");
  return Buffer.concat([
    encodeVarint((fieldNumber << 3) | 2),
    encodeVarint(payload.length),
    payload
  ]);
}

function encodeInt32(fieldNumber, value) {
  const number = Math.max(0, Math.trunc(Number(value) || 0));
  if (!number) return Buffer.alloc(0);
  return Buffer.concat([
    encodeVarint(fieldNumber << 3),
    encodeVarint(number)
  ]);
}

function encodeBanner(item) {
  return Buffer.concat([
    encodeString(1, item?.id ?? item?._id?.toString?.() ?? ""),
    encodeString(2, item?.name),
    encodeInt32(3, item?.days),
    encodeString(4, item?.link),
    encodeString(5, item?.imageUrl),
    encodeString(6, item?.expiresAt)
  ]);
}

function encodeGetBannersResponse(rows = [], error = "") {
  const banners = Array.isArray(rows) ? rows : [];
  const fields = banners.map((item) => {
    const payload = encodeBanner(item);
    return Buffer.concat([encodeVarint(10), encodeVarint(payload.length), payload]);
  });
  if (error) fields.push(encodeString(2, error));
  return Buffer.concat(fields);
}

module.exports = { encodeGetBannersResponse };
