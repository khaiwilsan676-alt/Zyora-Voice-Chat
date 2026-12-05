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



function encodeBool(fieldNumber, value) {
  return value ? Buffer.concat([encodeVarint(fieldNumber << 3), encodeVarint(1)]) : Buffer.alloc(0);
}

function encodeInt64(fieldNumber, value) {
  const number = Number(value);
  if (!Number.isFinite(number) || number <= 0) return Buffer.alloc(0);
  return Buffer.concat([
    encodeVarint(fieldNumber << 3),
    encodeVarint(BigInt(Math.trunc(number)))
  ]);
}

function encodeLevelProfileUser(user = {}) {
  const profile = user.profile && typeof user.profile === "object" ? JSON.stringify(user.profile) : "";
  const userData = user.userData && typeof user.userData === "object" ? JSON.stringify(user.userData) : "";
  return Buffer.concat([
    encodeString(1, user.uid),
    encodeString(2, user.id),
    encodeString(3, user.appLongId),
    encodeString(4, user.accountId),
    encodeString(5, user.name),
    encodeString(6, user.image),
    encodeInt32(7, user.level),
    encodeInt64(8, user.levelExp),
    encodeInt64(9, user.exp),
    encodeString(10, profile),
    encodeString(11, userData)
  ]);
}

function encodeGetLevelProfileResponse(user = null, error = "") {
  const fields = [];
  if (user && typeof user === "object") {
    const payload = encodeLevelProfileUser(user);
    fields.push(encodeBool(1, true));
    fields.push(Buffer.concat([encodeVarint(18), encodeVarint(payload.length), payload]));
  } else {
    fields.push(encodeString(3, error || "User not found"));
  }
  return Buffer.concat(fields);
}

module.exports = { encodeGetBannersResponse, encodeGetLevelProfileResponse };
