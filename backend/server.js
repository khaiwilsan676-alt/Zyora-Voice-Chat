require("dotenv").config();

const express = require("express");
const http = require("http");
const cors = require("cors");
const { Server } = require("socket.io");
const { createRateLimiter } = require("./request-guard");
const { encodeGetBannersResponse } = require("./protobuf-banners");
const { MongoClient } = require("mongodb");
const { GitHubClient } = require("./github-document-db");
const { redis, checkRedisConnection, setOnlineStatus, removeOnlineStatus, setSecondaryStatus, removeSecondaryStatus } = require("./redis");

const app = express();
const server = http.createServer(app);

app.disable("x-powered-by");
app.set("trust proxy", 1);

const allowedOrigins = String(process.env.HURRY_ALLOWED_ORIGINS || "*")
  .split(",")
  .map((v) => v.trim())
  .filter(Boolean);

app.use(cors({
  origin: (origin, callback) => {
    if (!origin || allowedOrigins.includes("*") || allowedOrigins.includes(origin)) {
      return callback(null, true);
    }
    return callback(new Error("CORS origin denied"));
  },
  methods: ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"],
  credentials: true,
}));

app.use((req, res, next) => {
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
  res.setHeader("X-Frame-Options", "SAMEORIGIN");
  next();
});

app.use(express.json({ limit: "8mb" }));
app.use(express.urlencoded({ extended: false, limit: "2mb" }));

async function attachReceivedGifts(users) {
  if (!Array.isArray(users) || users.length === 0 || !db) return users || [];
  const identities = [...new Set(users.flatMap((user) =>
    [user.uid, user.id, user.appLongId, user.accountId, user.accountNumber, user.displayUserNumber]
      .map((value) => String(value || "").trim()).filter(Boolean)
  ))];
  if (identities.length === 0) return users;
  const records = await db.collection("received_gifts").find({
    $or: [
      { recipientId: { $in: identities } },
      { recipientIds: { $in: identities } }
    ]
  }).toArray();
  const byRecipient = new Map();
  for (const record of records) {
    const key = String(record.recipientId || "");
    if (!byRecipient.has(key)) byRecipient.set(key, []);
    const count = Array.isArray(record.transferIds) ? record.transferIds.length : Number(record.count || 0);
    if (count > 0 && String(record.giftImage || "").trim()) {
      byRecipient.get(key).push({
        name: String(record.giftName || "Gift"),
        image: String(record.giftImage),
        count
      });
    }
  }
  return users.map((user) => {
    const ids = [user.uid, user.id, user.appLongId, user.accountId, user.accountNumber, user.displayUserNumber]
      .map((value) => String(value || "").trim()).filter(Boolean);
    const gifts = ids.flatMap((id) => byRecipient.get(id) || []);
    const unique = new Map();
    gifts.forEach((gift) => {
      const previous = unique.get(gift.image);
      unique.set(gift.image, previous
        ? { ...previous, count: previous.count + gift.count }
        : gift);
    });
    return { ...user, receivedGifts: [...unique.values()] };
  });
}

app.use(createRateLimiter({ limit: 240, windowMs: 60_000, maxKeys: 10_000 }));

// Volatile handoff buffer only: no MongoDB/Redis/GitHub persistence. Owner IndexedDB is durable.
const liveFeedbackBuffer = new Map();
// Short-lived report handoff so Owner Panel reconnects can recover reports missed while offline.
const liveUserReports = new Map();
// Bounded in-memory live handoff for Owner Panel reconnects; durable Owner history is browser IndexedDB.
const livePrivateMessageMonitorBuffer = new Map();
// Short-lived AI chat handoff for Owner Panel reconnects. Durable chat history stays in each client's IndexedDB/index.db; never write it to MongoDB.
const liveAiSupportBuffer = new Map();
// Daisy automation switch is shared by all connected support clients.
let daisySupportEnabled = true;
// Bounded volatile reconnect handoff; Owner Panel IndexedDB is the durable history.
const liveLuckyBagTransactions = new Map();


// Discover feed is intentionally volatile server memory (no MongoDB/Redis writes).
// Each Android client keeps its own SharedPreferences cache; Socket.IO synchronizes
// live posts, likes and comments between currently connected users.
const liveDiscoverPosts = new Map();
const MAX_DISCOVER_POSTS = 20;
const DISCOVER_POST_TTL_MS = 24 * 60 * 60 * 1000;
function pruneExpiredDiscoverPosts() {
  const cutoff = Date.now() - DISCOVER_POST_TTL_MS;
  for (const [id, post] of liveDiscoverPosts.entries()) {
    const createdAt = Number(post?.createdAt || 0);
    if (!createdAt || createdAt < cutoff || createdAt > Date.now() + 5 * 60 * 1000) {
      liveDiscoverPosts.delete(id);
    }
  }
  while (liveDiscoverPosts.size > MAX_DISCOVER_POSTS) {
    liveDiscoverPosts.delete(liveDiscoverPosts.keys().next().value);
  }
}
const discoverExpiryTimer = setInterval(pruneExpiredDiscoverPosts, 60 * 1000);
if (typeof discoverExpiryTimer.unref === "function") discoverExpiryTimer.unref();
function publicDiscoverPost(post) {
  return {
    id: post.id, authorId: post.authorId, authorName: post.authorName,
    authorAvatar: post.authorAvatar, authorGender: post.authorGender,
    medal: String(post.medal || ''),
    text: post.text, createdAt: post.createdAt,
    images: (post.imagesBase64 || []).map((_, index) =>
      `https://zyora-server-emo9.onrender.com/api/discover-image/${encodeURIComponent(post.id)}/${index}`),
    likeCount: post.likedBy.size, likedBy: [...post.likedBy],
    comments: post.comments.slice(-500)
  };
}
app.get("/api/discover-image/:postId/:index", (req, res) => {
  const post = liveDiscoverPosts.get(String(req.params.postId || ""));
  const index = Number(req.params.index);
  const raw = post?.imagesBase64?.[index];
  if (!raw || !Number.isInteger(index)) return res.status(404).end();
  const match = /^data:image\/(jpeg|png|webp);base64,([A-Za-z0-9+/=]+)$/.exec(raw);
  if (!match) return res.status(404).end();
  res.setHeader("Content-Type", `image/${match[1]}`);
  res.setHeader("Cache-Control", "public, max-age=86400, stale-while-revalidate=604800");
  return res.send(Buffer.from(match[2], "base64"));
});

const io = new Server(server, {
  cors: {
    origin: "*",
    methods: ["GET", "POST"],
  },
  // Compress larger Socket.IO polling responses and browser WebSocket frames.
  // A low compression level limits CPU cost on the small Render instance;
  // tiny realtime events remain uncompressed to avoid adding latency.
  httpCompression: {
    threshold: 1024,
    zlibDeflateOptions: { level: 3 },
  },
  perMessageDeflate: {
    threshold: 1024,
    zlibDeflateOptions: { level: 3 },
    concurrencyLimit: 10,
  },
  // Keep long-lived room voice sockets healthy on mobile networks.
  pingInterval: 20000,
  pingTimeout: 60000,
  upgradeTimeout: 10000,
  maxHttpBufferSize: 1024 * 1024,
});

function publishLuckyBagTransaction(transaction) {
  if (!transaction?.id || !transaction?.userId || !transaction?.type) return;
  const payload = { id: String(transaction.id), userId: String(transaction.userId), type: String(transaction.type), amount: Number(transaction.amount || 0), bagId: String(transaction.bagId || ""), createdAt: Number(transaction.createdAt || Date.now()) };
  liveLuckyBagTransactions.set(payload.id, payload);
  while (liveLuckyBagTransactions.size > 2000) liveLuckyBagTransactions.delete(liveLuckyBagTransactions.keys().next().value);
  io.emit("lucky_bag_transaction", payload);
}

const databaseClient = new GitHubClient();
let db = null;
let mediaMongoClient = null;
let mediaDb = null;
let mediaMongoConnectPromise = null;

const crypto = require("node:crypto");
function authSession() { return crypto.randomBytes(32).toString("base64url"); }
function passwordHash(password, salt) { return crypto.scryptSync(password, salt, 64).toString("hex"); }
function normalizeEmail(value) { return String(value || "").trim().toLowerCase(); }

function safeSecretEqual(left, right) {
  const a = Buffer.from(String(left || ""));
  const b = Buffer.from(String(right || ""));
  return a.length === b.length && a.length > 0 && crypto.timingSafeEqual(a, b);
}

function createOwnerPanelToken() {
  const secret = String(process.env.OWNER_PANEL_SESSION_SECRET || "");
  if (secret.length < 32) throw new Error("OWNER_PANEL_SESSION_SECRET must be at least 32 characters.");
  const payload = Buffer.from(JSON.stringify({ role: "owner", exp: Date.now() + 12 * 60 * 60 * 1000 })).toString("base64url");
  const signature = crypto.createHmac("sha256", secret).update(payload).digest("base64url");
  return payload + "." + signature;
}

function verifyOwnerPanelToken(token) {
  const secret = String(process.env.OWNER_PANEL_SESSION_SECRET || "");
  if (secret.length < 32) return false;
  const parts = String(token || "").split(".");
  if (parts.length !== 2) return false;
  const expected = crypto.createHmac("sha256", secret).update(parts[0]).digest("base64url");
  if (!safeSecretEqual(parts[1], expected)) return false;
  try {
    const payload = JSON.parse(Buffer.from(parts[0], "base64url").toString("utf8"));
    return payload?.role === "owner" && Number(payload.exp) > Date.now();
  } catch { return false; }
}

app.post("/api/owner/login", (req, res) => {
  const configuredEmail = normalizeEmail(process.env.OWNER_PANEL_EMAIL);
  const configuredPassword = String(process.env.OWNER_PANEL_PASSWORD || "");
  const sessionSecret = String(process.env.OWNER_PANEL_SESSION_SECRET || "");
  if (!configuredEmail || !configuredPassword || sessionSecret.length < 32) {
    return res.status(503).json({ error: "Owner login is not configured on the server yet." });
  }
  const email = normalizeEmail(req.body?.email);
  const password = String(req.body?.password || "");
  if (!safeSecretEqual(email, configuredEmail) || !safeSecretEqual(password, configuredPassword)) {
    return res.status(401).json({ error: "Invalid email or password." });
  }
  return res.json({ token: createOwnerPanelToken(), expiresIn: 12 * 60 * 60 });
});

app.post("/api/owner/verify", (req, res) => {
  if (!verifyOwnerPanelToken(req.body?.token)) return res.status(401).json({ error: "Owner session expired." });
  return res.json({ ok: true });
});
app.post("/api/auth/email", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "Account service is temporarily unavailable." });
    const email = normalizeEmail(req.body?.email), password = String(req.body?.password || ""), create = req.body?.create === true;
    if (!email.includes("@") || email.lastIndexOf(".") <= email.indexOf("@") + 1 || email.includes(" ")) return res.status(400).json({ error: "Please enter a valid email." });
    if (password.length < 6 || password.length > 256) return res.status(400).json({ error: "Password must be at least 6 characters." });
    const key = crypto.createHash("sha256").update(email).digest("hex"), accounts = db.collection("auth_accounts");
    let account = await accounts.findOne({ email });
    if (create) {
      if (account) return res.status(409).json({ error: "An account already exists with this email. Please login instead." });
      const salt = crypto.randomBytes(16).toString("hex");
      account = { email, uid: "email:" + key, salt, passwordHash: passwordHash(password, salt), createdAt: new Date() };
      await accounts.insertOne(account);
    } else {
      if (!account) return res.status(401).json({ error: "Invalid email or password." });
      const supplied = Buffer.from(passwordHash(password, account.salt), "hex"), expected = Buffer.from(account.passwordHash, "hex");
      if (supplied.length !== expected.length || !crypto.timingSafeEqual(supplied, expected)) return res.status(401).json({ error: "Invalid email or password." });
    }
    return res.json({ localId: account.uid, email, displayName: email.split("@")[0], photoUrl: "", idToken: authSession() });
  } catch (error) { console.error("Email authentication failed:", error); return res.status(500).json({ error: "Could not authenticate this account. Please try again." }); }
});
app.post("/api/auth/google", async (req, res) => {
  try {
    const idToken = String(req.body?.idToken || "");
    if (!idToken) return res.status(400).json({ error: "Google sign-in token is missing." });
    const verify = await fetch("https://oauth2.googleapis.com/tokeninfo?id_token=" + encodeURIComponent(idToken));
    if (!verify.ok) return res.status(401).json({ error: "Google sign-in could not be verified." });
    const profile = await verify.json();
    if (profile.email_verified !== "true" || !profile.sub || !profile.email) return res.status(401).json({ error: "Google account verification failed." });
    const uid = "google:" + String(profile.sub);
    const account = {
      uid,
      provider: "google",
      email: normalizeEmail(profile.email),
      displayName: String(profile.name || profile.email.split("@")[0]).slice(0, 120),
      photoUrl: String(profile.picture || "").slice(0, 2048),
      emailVerified: true,
      updatedAt: new Date().toISOString(),
    };

    // Persist Google accounts in the same GitHub-backed document database used by Zyora.
    // No Firebase/Supabase account store and no GitHub token is shipped inside the APK.
    if (!db) return res.status(503).json({ error: "Zyora account storage is starting. Please try again in a few seconds." });
    await db.collection("auth_accounts").updateOne(
      { uid },
      { $set: account, $setOnInsert: { createdAt: new Date().toISOString() } },
      { upsert: true }
    );

    return res.json({ localId: uid, email: account.email, displayName: account.displayName, photoUrl: account.photoUrl, idToken: authSession() });
  } catch (error) { console.error("Google authentication failed:", error); return res.status(502).json({ error: "Google sign-in service is temporarily unavailable." }); }
});


const onlineUsers = new Map();

// Keep Redis presence leases alive only while the server has live sockets.
// Short TTLs self-heal after an abrupt app/process termination.
const presenceLeaseRefresh = setInterval(() => {
  for (const [userId, socketCount] of onlineUsers.entries()) {
    if (socketCount > 0) {
      setOnlineStatus(userId);
      setSecondaryStatus(userId);
    }
  }
}, 20000);
if (typeof presenceLeaseRefresh.unref === "function") presenceLeaseRefresh.unref();

const latestGameRoundResults = { wildparty: null, dragonbattle: null };

const memoryRoundWinners = {
  fruitparty: { round: -1, winners: [] },
  wildparty: { round: -1, winners: [] },
  dragonbattle: { round: -1, winners: [] }
};

// Serialize each Dragon Battle round write so a page refresh cannot read before save completes.
const dragonBattleWinnerWrites = new Map();
const gameWinnerWrites = new Map();
const sentBigWinNotifications = new Map();


/*
 * roomId -> Map(userId -> socket count)
 */
const roomUsers = new Map();

/*
 * roomId -> Map(seatNumber -> seat state)
 * Seat state is kept in memory because it only represents the
 * currently active room session.
 */
const roomSeats = new Map();

function getRoomSeats(roomId) {
  const room = roomSeats.get(String(roomId));
  if (!room) return [];

  return Array.from(room.values()).sort(
    (a, b) => Number(a.number) - Number(b.number)
  );
}

function roomSeatBelongsToSocket(seat, socket) {
  const seatIds = [
    seat?.user?.accountId,
    seat?.user?.userId,
  ].map(value => String(value || "").trim()).filter(Boolean);
  const socketIds = [
    socket?.roomAccountId,
    socket?.accountId,
    socket?.roomUserId,
    socket?.userId,
  ].map(value => String(value || "").trim()).filter(Boolean);
  return seatIds.some(id => socketIds.includes(id));
}

function emitRoomSeats(roomId) {
  const room = String(roomId);
  io.to(`room:${room}`).emit("room_seats", {
    roomId: room,
    seats: getRoomSeats(room),
  });
}

const pendingSeatDisconnects = new Map();
const lockedRooms = new Map();
// Successful password checks grant a short-lived, account-bound permission for socket room_join.
const roomPasswordGrants = new Map();
function hasRoomPasswordGrant(roomId, accountId) {
  const key = `${String(roomId)}:${String(accountId)}`;
  const expiresAt = roomPasswordGrants.get(key) || 0;
  if (expiresAt <= Date.now()) {
    roomPasswordGrants.delete(key);
    return false;
  }
  return true;
}

function cancelPendingSeatDisconnect(roomId, userId) {
  const key = `${String(roomId)}:${String(userId)}`;
  const timer = pendingSeatDisconnects.get(key);
  if (timer) {
    clearTimeout(timer);
    pendingSeatDisconnects.delete(key);
  }
}

function clearUserSeat(roomId, userId, expectedSocketId = null) {
  // If this is a reconnecting session, never let an old disconnect clear
  // the newly occupied seat.
  if (expectedSocketId) {
    const room = roomSeats.get(String(roomId));
    if (room) {
      const id = String(userId);
      for (const seat of room.values()) {
        const seatUserId = String(seat?.user?.accountId || seat?.user?.userId || "");
        if (seatUserId === id && String(seat?.socketId || "") !== String(expectedSocketId)) {
          return false;
        }
      }
    }
  }
  const room = roomSeats.get(String(roomId));
  if (!room) return false;

  let changed = false;

  for (const [number, seat] of room.entries()) {
    if (
      seat?.isOccupied &&
      (String(seat?.user?.accountId) === String(userId) ||
       String(seat?.user?.userId) === String(userId))
    ) {
      room.set(number, {
        ...seat,
        isOccupied: false,
        user: undefined,
        isMuted: false,
        isSpeaking: false,
        gif: undefined,
      });
      changed = true;
    }
  }

  if (room.size === 0) {
    roomSeats.delete(String(roomId));
  }

  return changed;
}

function clearUserSeatGracefully(roomId, userId, delayMs = 5000, socketId = null) {
  const room = String(roomId);
  const id = String(userId);
  const key = `${room}:${id}`;

  cancelPendingSeatDisconnect(room, id);

  if (delayMs <= 0) {
    if (clearUserSeat(room, id)) {
      emitRoomSeats(room);
    }
    return;
  }

  const timer = setTimeout(() => {
    pendingSeatDisconnects.delete(key);
    if (clearUserSeat(room, id, socketId)) {
      emitRoomSeats(room);
    }
  }, delayMs);

  pendingSeatDisconnects.set(key, timer);
}


function roomLevelFromProfile(profile, fallback = 1) {
  const readExp = (value) => {
    if (!value || typeof value !== "object") return null;
    for (const key of ["levelExp", "exp"]) {
      const amount = Number(value[key]);
      if (Number.isFinite(amount) && amount >= 0 && value[key] !== null && value[key] !== "") return amount;
    }
    for (const key of ["profile", "userData", "stats"]) {
      const nested = readExp(value[key]);
      if (nested !== null) return nested;
    }
    return null;
  };
  const readExplicitLevel = (value) => {
    if (!value || typeof value !== "object") return null;
    for (const key of ["level", "userLevel", "lv"]) {
      const level = Number(value[key]);
      if (Number.isFinite(level) && level >= 1 && level <= 100 && value[key] !== null && value[key] !== "") {
        return Math.floor(level);
      }
    }
    for (const key of ["profile", "userData", "stats"]) {
      const nested = readExplicitLevel(value[key]);
      if (nested !== null) return nested;
    }
    return null;
  };
  const explicitLevel = readExplicitLevel(profile);
  const totalExp = readExp(profile);
  if (totalExp === null) {
    return explicitLevel ?? Math.min(100, Math.max(1, Number(fallback) || 1));
  }
  const requiredAtLevel = (level) => {
    if (level === 1) return 20000;
    if (level === 2) return 50000;
    if (level === 3) return 80000;
    if (level === 4) return 120000;
    if (level === 5) return 200000;
    if (level === 6) return 260000;
    if (level === 7) return 320000;
    if (level === 8) return 400000;
    if (level === 9) return 520000;
    if (level === 10) return 650000;
    if (level <= 20) return 30000000;
    if (level <= 30) return 80000000;
    if (level <= 40) return 200000000;
    if (level <= 50) return 800000000;
    if (level <= 60) return 1500000000;
    if (level <= 70) return 3000000000;
    if (level <= 80) return 10000000000;
    if (level <= 90) return 500000000000;
    return 1500000000000;
  };
  let remaining = totalExp;
  let level = 1;
  while (level < 100 && remaining >= requiredAtLevel(level)) {
    remaining -= requiredAtLevel(level);
    level += 1;
  }
  // MongoDB legacy records can contain level=16 alongside levelExp=0.
  // EXP is authoritative when it has advanced the account, but a zero/empty
  // EXP field must never downgrade an explicit saved level.
  return Math.max(level, explicitLevel || 1);
}

function getRoomUsers(roomId) {
  const users = roomUsers.get(String(roomId));
  if (!users) return [];

  return Array.from(users.entries()).map(([userId, data]) => ({
    accountId: String(data?.accountId || userId),
    userId: String(data?.userId || userId),
    name: data?.name || "User",
    image: data?.image || "/default-avatar.png",
    email: data?.email || "",
    level: roomLevelFromProfile(data?.profile, data?.level || 1),
  }));
}

function addUserToRoom(roomId, userId, userData = {}) {
  if (!roomId || !userId) return;

  const room = String(roomId);
  const id = String(userId);

  if (!roomUsers.has(room)) {
    roomUsers.set(room, new Map());
  }

  const users = roomUsers.get(room);
  const existing = users.get(id);

  if (existing) {
    existing.count += 1;
    existing.name = userData.name || existing.name || "User";
    existing.image =
      userData.image ||
      existing.image ||
      "/default-avatar.png";
    existing.email = userData.email || existing.email || "";
    if (userData.level) existing.level = Math.min(100, Math.max(1, Number(userData.level) || 1));
    if (userData.profile) existing.profile = userData.profile;
    if (userData.accountId) existing.accountId = String(userData.accountId);
    if (userData.userId) existing.userId = String(userData.userId);
  } else {
    users.set(id, {
      count: 1,
      userId: String(userData.userId || id),
      accountId: String(userData.accountId || id),
      name: userData.name || "User",
      image: userData.image || "/default-avatar.png",
      email: userData.email || "",
      level: Math.min(100, Math.max(1, Number(userData.level) || 1)),
      profile: userData.profile || null,
    });
  }
}

function removeUserFromRoom(roomId, userId) {
  if (!roomId || !userId) return;

  const room = String(roomId);
  const id = String(userId);

  const users = roomUsers.get(room);
  if (!users) return;

  const existing = users.get(id);
  if (!existing) return;

  if (Number(existing.count || 0) <= 1) {
    users.delete(id);
  } else {
    existing.count -= 1;
    users.set(id, existing);
  }

  if (users.size === 0) {
    roomUsers.delete(room);
  }
}

function emitRoomPresence(roomId) {
  if (!roomId) return;

  const room = String(roomId);
  const users = getRoomUsers(room);

  io.to(`room:${room}`).emit("room_presence", {
    roomId: room,
    users,
    activeUserCount: users.length,
  });
}

function emitGlobalRoomPresence() {
  const rooms = getGlobalRoomPresence();

  io.emit("global_room_presence", {
    rooms,
  });
}

function socketOwnsIdentity(socket, id) {
  const value = String(id || "");
  return Boolean(
    value &&
    (String(socket.userId || "") === value ||
     String(socket.accountId || "") === value ||
     String(socket.roomUserId || "") === value ||
     String(socket.roomAccountId || "") === value)
  );
}

function socketIsInRoom(socket, roomId) {
  const room = String(roomId || "");
  return Boolean(
    room &&
    String(socket.roomId || "") === room &&
    socket.rooms.has(`room:${room}`)
  );
}

function markUserOnline(userId, socket, accountId = null) {
  if (!userId) return;

  const id = String(userId);
  const account = accountId ? String(accountId) : null;
  const presenceIds = socket.presenceIds instanceof Set ? socket.presenceIds : new Set();

  // Register each identity at most once per socket. Repeated register /
  // presence_online events must not orphan the previous Redis key or count.
  const requestedIds = new Set([id, account].filter(Boolean));
  requestedIds.forEach((presenceId) => {
    if (presenceIds.has(presenceId)) return;
    presenceIds.add(presenceId);
    socket.join('user:' + presenceId);
    const count = onlineUsers.get(presenceId) || 0;
    onlineUsers.set(presenceId, count + 1);
    if (count === 0) socket.broadcast.emit('user_online', presenceId);
    setOnlineStatus(presenceId);
    setSecondaryStatus(presenceId);
  });

  socket.userId = id;
  // Keep global presence identity separate from room membership's accountId.
  socket.presenceAccountId = account;
  socket.presenceIds = presenceIds;
  socket.isPresenceRegistered = true;
  socket.emit('presence_status', { userId: id, accountId: account, online: true });

}

function markUserOffline(socket) {
  if (!socket.isPresenceRegistered) {
    return;
  }

  socket.isPresenceRegistered = false;

  const presenceIds =
    socket.presenceIds ||
    new Set(
      [
        socket.userId,
        socket.presenceAccountId,
      ].filter(Boolean)
    );

  presenceIds.forEach((presenceId) => {
    const id = String(presenceId);
    const count = onlineUsers.get(id) || 0;

    if (count <= 1) {
      onlineUsers.delete(id);
      socket.broadcast.emit("user_offline", id);

      // Remove from Redis asynchronously
      removeOnlineStatus(id);
      removeSecondaryStatus(id);
    } else {
      onlineUsers.set(id, count - 1);
    }
  });

  socket.presenceIds = new Set();
}

function getGlobalRoomPresence() {
  return Array.from(roomUsers.entries()).map(
    ([roomId, users]) => ({
      roomId: String(roomId),
      users: getRoomUsers(roomId),
      activeUserCount: getRoomUsers(roomId).length,
    })
  );
}

// Room presence is derived only from live roomUsers entries. This is also
// queried by profiles/chats so their room indicators cannot rely on stale UI state.
function findUserRoomStatus(...identities) {
  const wanted = new Set(identities.map((value) => String(value || "").trim()).filter(Boolean));
  if (!wanted.size) return { inRoom: false, roomId: "" };

  for (const [roomId, users] of roomUsers.entries()) {
    for (const [key, user] of users.entries()) {
      const candidates = [
        key,
        user?.userId,
        user?.accountId,
      ].map((value) => String(value || "").trim());
      if (candidates.some((value) => wanted.has(value))) {
        return {
          inRoom: true,
          roomId: String(roomId),
          userId: String(user?.userId || key),
          accountId: String(user?.accountId || key),
        };
      }
    }
  }
  return { inRoom: false, roomId: "" };
}

function emitUserRoomStatus(userId, accountId = "") {
  const status = findUserRoomStatus(userId, accountId);
  io.emit("user_room_status_updated", {
    userId: String(userId || status.userId || ""),
    accountId: String(accountId || status.accountId || userId || ""),
    inRoom: status.inRoom,
    roomId: status.inRoom ? status.roomId : "",
  });
}


// ==================== USERS API ====================


app.get("/api/rooms/image", async (req, res) => {
  try {
    if (!db) return res.status(503).end();
    const roomId = String(req.query.roomId || '').trim();
    if (!roomId) return res.status(400).end();
    const room = await db.collection("rooms").findOne({
      $or: [{ accountId: roomId }, { id: roomId }, { roomId: roomId }]
    });
    if (!room) return res.status(404).end();
    const value = String(room.dp || room.image || room.roomDp || room["Room dp"] || '').trim();
    if (!value.startsWith('data:image/')) return res.redirect(value || '/default-avatar.png');
    const match = value.match(/^data:(image\/[a-zA-Z0-9.+-]+);base64,(.*)$/s);
    if (!match) return res.status(415).end();
    res.setHeader('Content-Type', match[1]);
    res.setHeader('Cache-Control', 'public, max-age=604800, stale-while-revalidate=604800, immutable');
    return res.send(Buffer.from(match[2], 'base64'));
  } catch (error) {
    console.error("GET /api/rooms/image error:", error);
    return res.status(500).end();
  }
});

app.post("/api/room-access", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "Room access check unavailable" });
    const roomId = String(req.body?.roomId || "").trim();
    const userId = String(req.body?.userId || "").trim();
    const password = String(req.body?.password || "");
    if (!roomId || !userId) return res.status(400).json({ error: "Missing room or user ID" });
    const room = await db.collection("rooms").findOne({
      $or: [{ accountId: roomId }, { id: roomId }, { roomId }]
    });
    if (!room) return res.status(404).json({ error: "Room not found" });
    const ownerId = String(room.accountId || room.id || room.roomId || roomId);
    if (userId === ownerId) return res.json({ success: true, allowed: true, owner: true });
    if (!room.isLocked) return res.json({ success: true, allowed: true });
    const expected = String(room.roomPassword || "");
    if (!expected || password !== expected) return res.status(401).json({ success: false, allowed: false, error: "Password incorrect" });
    roomPasswordGrants.set(`${roomId}:${userId}`, Date.now() + 2 * 60 * 1000);
    return res.json({ success: true, allowed: true });
  } catch (error) {
    console.error("POST /api/room-access error:", error);
    return res.status(500).json({ error: "Room access check failed" });
  }
});

app.get("/api/rooms", async (req, res) => {
  try {
    const roomId = req.query.roomId;

    // Keep existing room cards usable during a temporary GitHub storage outage.
    // Redis is only a stale-read fallback here; GitHub storage remains the source of truth.
    if (!db) {
      if (redis) {
        try {
          const cachedRooms = await redis.get("rooms:list:v1");
          const parsedRooms = typeof cachedRooms === "string"
            ? JSON.parse(cachedRooms)
            : cachedRooms;
          if (Array.isArray(parsedRooms)) {
            res.set("Cache-Control", "no-store");
            if (roomId) {
              const cachedRoom = parsedRooms.find((room) =>
                [room.accountId, room.id, room.roomId].some(
                  (id) => id != null && String(id) === String(roomId)
                )
              );
              if (cachedRoom) return res.json({ room: cachedRoom, stale: true });
              return res.status(404).json({ error: "Room not found in cached room list" });
            }
            return res.json({ rooms: parsedRooms, serverTime: Date.now(), stale: true });
          }
        } catch (cacheError) {
          console.warn("Room stale-cache fallback skipped:", cacheError.message);
        }
      }
      return res.status(503).json({ error: "GitHub storage is not connected" });
    }
    const hasIncrementalSyncParam = req.query.sinceUpdatedAt !== undefined;
    const sinceUpdatedAt = Math.max(0, Number(req.query.sinceUpdatedAt) || 0);
    if (roomId) {
      const room = await db.collection("rooms").findOne({
        $or: [
          { accountId: roomId },
          { id: roomId },
          { roomId: roomId }
        ]
      });

      if (!room) {
        return res.status(404).json({ error: "Room not found" });
      }
      const safeRoom = { ...room };
      if (String(req.query.ownerId || "") !== String(room.accountId || room.id || room.roomId || roomId)) delete safeRoom.roomPassword;
      const roomImage = String(safeRoom.dp || safeRoom.image || safeRoom.roomDp || safeRoom["Room dp"] || '').trim();
      if (roomImage.startsWith('data:image/')) {
        const base = `${req.protocol}://${req.get('host')}`;
        const id = encodeURIComponent(String(safeRoom.accountId || safeRoom.id || roomId));
        const version = encodeURIComponent(String(safeRoom.updatedAt || safeRoom.imageUpdatedAt || safeRoom.createdAt || 1));
        safeRoom.dp = `${base}/api/rooms/image?roomId=${id}&v=${version}`;
        safeRoom.image = safeRoom.dp;
        safeRoom.roomDp = safeRoom.dp;
      }
      return res.json({ room: safeRoom });
    }

    // Redis keeps the frequently requested room-card payload warm; GitHub storage
    // remains the source of truth and Redis failures never block the API.
    const roomCacheKey = "rooms:list:v1";
    // Incremental requests bypass the full-list Redis cache.
    if (!hasIncrementalSyncParam && redis) {
      try {
        const cachedRooms = await redis.get(roomCacheKey);
        if (cachedRooms) {
          const parsed = typeof cachedRooms === "string" ? JSON.parse(cachedRooms) : cachedRooms;
          if (Array.isArray(parsed)) {
            res.set("Cache-Control", "public, max-age=15, stale-while-revalidate=30");
            return res.json({ rooms: parsed });
          }
        }
      } catch (cacheError) {
        console.warn("Room Redis cache read skipped:", cacheError.message);
      }
    }

    const roomFilter = sinceUpdatedAt > 0 ? { updatedAt: { $gt: sinceUpdatedAt } } : {};
    const rooms = await db.collection("rooms")
      .find(roomFilter)
      .sort({ updatedAt: -1, createdAt: -1 })
      .limit(100)
      .toArray();

    const base = `${req.protocol}://${req.get('host')}`;
    const safeRooms = rooms.map((room) => {
      const safeRoom = { ...room };
      delete safeRoom.roomPassword;
      const roomImage = String(safeRoom.dp || safeRoom.image || safeRoom.roomDp || safeRoom["Room dp"] || '').trim();
      if (roomImage.startsWith('data:image/')) {
        const id = encodeURIComponent(String(safeRoom.accountId || safeRoom.id || safeRoom.roomId || ''));
        const version = encodeURIComponent(String(safeRoom.updatedAt || safeRoom.imageUpdatedAt || safeRoom.createdAt || 1));
        safeRoom.dp = `${base}/api/rooms/image?roomId=${id}&v=${version}`;
        safeRoom.image = safeRoom.dp;
      }
      return safeRoom;
    });

    if (!hasIncrementalSyncParam && redis) {
      try { await redis.set(roomCacheKey, JSON.stringify(safeRooms), { ex: 21600 }); }
      catch (cacheError) { console.warn("Room Redis cache write skipped:", cacheError.message); }
    }
    res.set("Cache-Control", "public, max-age=15, stale-while-revalidate=30");
    return res.json({ rooms: safeRooms, serverTime: Date.now() });
  } catch (error) {
    console.error("GET /api/rooms error:", error);
    return res.status(500).json({ error: "Failed to fetch rooms" });
  }
});

app.put("/api/rooms", async (req, res) => {
  try {
    const data = req.body || {};

    // Strict room ID definition using accountId or user uid
    const accountId = String(
      data.accountId ||
      data["Room Admin"] ||
      data.roomAdmin ||
      data.id ||
      ""
    ).trim();

    if (!accountId) {
      return res.status(400).json({ error: "Missing room accountId" });
    }

    const rooms = db ? db.collection("rooms") : null;
    const roomFilter = {
      $or: [
        { accountId },
        { id: accountId },
        { roomId: accountId },
        { "Room Admin": accountId }
      ]
    };
    const mongoRoomDb = await connectMediaMongo();
    if (!mongoRoomDb) {
      return res.status(503).json({ error: "MongoDB room storage is not connected" });
    }
    const mongoRooms = mongoRoomDb.collection("rooms");
    const existingRoom = await mongoRooms.findOne(roomFilter)
      || (rooms ? await rooms.findOne(roomFilter) : {})
      || {};
    const firstText = (...values) => values
      .map((value) => value == null ? "" : String(value).trim())
      .find((value) => value && value !== "null") || "";
    const incomingDp = firstText(data.dp, data.image, data.roomDp, data["Room dp"]);
    const savedDp = firstText(existingRoom.dp, existingRoom.image, existingRoom.roomDp, existingRoom["Room dp"]);
    const incomingTheme = firstText(data.theme, data.roomTheme, data["Room Theme"]);
    const incomingCustomTheme = firstText(data.customTheme, data.themeImage, existingRoom.customTheme, existingRoom.themeImage);
    const hasIncomingMessage = Object.prototype.hasOwnProperty.call(data, "message")
      || Object.prototype.hasOwnProperty.call(data, "announcement");
    const incomingMessage = hasIncomingMessage
      ? String(data.message !== undefined ? data.message : data.announcement ?? "").trim()
      : firstText(existingRoom.message, existingRoom.announcement);
    const hasLockState = Object.prototype.hasOwnProperty.call(data, "isLocked");
    const hasPassword = Object.prototype.hasOwnProperty.call(data, "roomPassword");
    const incomingAdmins = Array.isArray(data.admin) ? data.admin
      : Array.isArray(data.admins) ? data.admins : existingRoom.admin;

    // Room settings arrive from multiple clients with slightly different field names.
    // Merge partial updates with the saved record so a DP/theme/admin list can never
    // be reset by a client that only sends name or mic mode.
    const roomData = {
      accountId,
      id: accountId,
      roomId: accountId,
      name: firstText(data.name, data.roomName, data["Room Name"], existingRoom.name, existingRoom.roomName) || "Room",
      dp: incomingDp || savedDp || "/default-avatar.png",
      image: incomingDp || savedDp || "/default-avatar.png",
      roomDp: incomingDp || savedDp || "/default-avatar.png",
      country: firstText(data.country, data.Country, existingRoom.country, existingRoom.Country) || "🇮🇳",
      message: incomingMessage,
      // Chat visibility is separate from the saved Room Settings announcement.
      announcementChatVisible: hasIncomingMessage
        ? incomingMessage.length > 0
        : existingRoom.announcementChatVisible !== false,
      theme: incomingTheme || firstText(existingRoom.theme, existingRoom.roomTheme, existingRoom["Room Theme"]) || "forest-night",
      customTheme: incomingCustomTheme,
      themeImage: incomingCustomTheme,
      micMode: [5, 10, 15].includes(Number(data.micMode))
        ? Number(data.micMode)
        : [5, 10, 15].includes(Number(existingRoom.micMode)) ? Number(existingRoom.micMode) : 15,
      admin: incomingAdmins || [],
      isLocked: hasLockState ? Boolean(data.isLocked) : Boolean(existingRoom.isLocked),
      roomPassword: hasPassword ? (data.roomPassword || null) : (existingRoom.roomPassword || null),
      updatedAt: Date.now()
    };

    // Persist owner-dashboard room edits directly to MongoDB first.
    // Keep the existing document-store write as a compatibility mirror for
    // older clients while MongoDB becomes the durable room-settings write.
    await mongoRooms.updateOne(
      roomFilter,
      {
        $set: roomData,
        $setOnInsert: { createdAt: Date.now() }
      },
      { upsert: true }
    );

    if (rooms) {
      await rooms.updateOne(
        roomFilter,
        {
          $set: roomData,
          $setOnInsert: { createdAt: Date.now() }
        },
        { upsert: true }
      );
    }

    if (redis) {
      try { await redis.del("rooms:list:v1"); }
      catch (cacheError) { console.warn("Room Redis cache invalidation skipped:", cacheError.message); }
    }

    return res.json({
      success: true,
      room: roomData
    });
  } catch (error) {
    console.error("PUT /api/rooms error:", error);
    return res.status(500).json({ error: "Failed to save room" });
  }
});

// Room follows live inside the existing rooms document; no roomFollows collection.
app.get("/api/room-follows", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "DB not connected" });
    const userId = String(req.query.userId || "").trim();
    const roomId = String(req.query.roomId || "").trim();
    if (roomId) {
      const room = await db.collection("rooms").findOne({ $or: [{ accountId: roomId }, { id: roomId }, { roomId }] });
      const followers = Array.isArray(room?.roomFollow) ? room.roomFollow : [];
      return res.json({ followers: followers.sort((a,b) => Number(b.followedAt||0)-Number(a.followedAt||0)) });
    }
    if (!userId) return res.status(400).json({ error: "Missing userId or roomId" });
    const rooms = await db.collection("rooms").find({ "roomFollow.userId": userId }).toArray();
    const follows = rooms.flatMap(room => (Array.isArray(room.roomFollow) ? room.roomFollow : []).filter(x => String(x.userId) === userId).map(x => ({ ...x, roomId: String(x.roomId || room.accountId || room.id || room.roomId || "") })));
    return res.json({ follows: follows.sort((a,b) => Number(b.followedAt||0)-Number(a.followedAt||0)) });
  } catch (error) {
    console.error("GET /api/room-follows error:", error);
    return res.status(500).json({ error: "Failed to fetch room follows" });
  }
});
app.post("/api/room-follows", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "DB not connected" });
    const userId = String(req.body?.userId || "").trim();
    const roomId = String(req.body?.roomId || "").trim();
    if (!userId || !roomId) return res.status(400).json({ error: "Missing userId or roomId" });
    const rooms = db.collection("rooms");
    const filter = { $or: [{ accountId: roomId }, { id: roomId }, { roomId }] };
    const room = await rooms.findOne(filter);
    if (!room) return res.status(404).json({ error: "Room not found" });
    const follow = {
      userId, roomId,
      roomName: String(req.body?.roomName || room.name || room.roomName || "Room"),
      roomImage: String(req.body?.roomImage || room.dp || room.image || room.roomDp || ""),
      roomCountry: String(req.body?.roomCountry || room.country || "🇮🇳"),
      followerName: String(req.body?.followerName || "User"),
      followerImage: String(req.body?.followerImage || ""),
      followerCountry: String(req.body?.followerCountry || ""),
      followedAt: Date.now()
    };
    await rooms.updateOne({ _id: room._id }, { $pull: { roomFollow: { userId } } });
    await rooms.updateOne({ _id: room._id }, { $push: { roomFollow: follow } });
    io.to(`room:${roomId}`).emit("room_follow_updated", { roomId, userId, action: "follow" });
    return res.json({ success: true, follow });
  } catch (error) {
    console.error("POST /api/room-follows error:", error);
    return res.status(500).json({ error: "Failed to follow room" });
  }
});
app.delete("/api/room-follows", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "DB not connected" });
    const userId = String(req.query.userId || "").trim();
    const roomId = String(req.query.roomId || "").trim();
    if (!userId || !roomId) return res.status(400).json({ error: "Missing userId or roomId" });
    await db.collection("rooms").updateOne({ $or: [{ accountId: roomId }, { id: roomId }, { roomId }] }, { $pull: { roomFollow: { userId } } });
    io.to(`room:${roomId}`).emit("room_follow_updated", { roomId, userId, action: "unfollow" });
    return res.json({ success: true });
  } catch (error) {
    console.error("DELETE /api/room-follows error:", error);
    return res.status(500).json({ error: "Failed to unfollow room" });
  }
});

// Resolve one canonical user document by exact identity priority. A broad MongoDB
// $or can select a duplicate legacy row (often a profile with no EXP), causing
// otherwise valid accounts to appear as Lv.1 in every room/public surface.
async function findCanonicalLevelUser(uid, accountId) {
  if (!db) return null;
  const users = db.collection("users");
  const candidates = [
    ["uid", uid], ["id", uid], ["appLongId", uid],
    ["accountId", accountId], ["accountNumber", accountId],
    ["displayAccountNumber", accountId], ["displayUserNumber", accountId],
    ["Account Number", accountId], ["Account ID", accountId],
  ];
  // Legacy migrations can leave duplicate MongoDB rows for one account.
  // Collect all exact matches so a blank Lv.1 duplicate cannot mask the
  // canonical row that contains the member's actual EXP/level.
  const matches = [];
  const seen = new Set();
  for (const [field, raw] of candidates) {
    const value = String(raw || "").trim();
    if (!value) continue;
    const variants = [value];
    if (/^\\d+$/.test(value)) variants.push(Number(value));
    for (const variant of variants) {
      const rows = await users.find({ [field]: variant }).limit(25).toArray();
      for (const row of rows) {
        const identity = row?._id != null
          ? String(row._id)
          : [row?.uid, row?.id, row?.appLongId, row?.accountId].map((part) => String(part || "")).join("|");
        if (!seen.has(identity)) {
          seen.add(identity);
          matches.push(row);
        }
      }
    }
  }
  if (!matches.length) return null;
  const readStoredExp = (value) => {
    if (!value || typeof value !== "object") return 0;
    for (const key of ["levelExp", "exp"]) {
      const amount = Number(value[key]);
      if (Number.isFinite(amount) && amount >= 0 && value[key] !== null && value[key] !== "") return amount;
    }
    for (const key of ["profile", "userData", "stats"]) {
      const nested = readStoredExp(value[key]);
      if (nested > 0) return nested;
    }
    return 0;
  };
  const updatedAt = (value) => {
    const raw = value?.updatedAt ?? value?.updated_at ?? value?.modifiedAt ?? 0;
    const parsed = typeof raw === "number" ? raw : Date.parse(String(raw));
    return Number.isFinite(parsed) ? parsed : 0;
  };
  matches.sort((a, b) =>
    roomLevelFromProfile(b, 1) - roomLevelFromProfile(a, 1) ||
    readStoredExp(b) - readStoredExp(a) ||
    updatedAt(b) - updatedAt(a)
  );
  return matches[0];
}

// The Android Level page and every public surface share this MongoDB-backed snapshot.
// Keep this endpoint separate from generic /api/users so missing optional profile
// fields can never silently turn a real level into Lv.1.
app.get("/api/level/profile", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "Database unavailable" });
    const uid = String(req.query.uid || "").trim();
    const accountId = String(req.query.accountId || "").trim();
    if (!uid && !accountId) return res.status(400).json({ error: "Missing uid or accountId" });

    const user = await findCanonicalLevelUser(uid, accountId);
    if (!user) {
      res.set("Cache-Control", "no-store, no-cache, must-revalidate");
      return res.status(404).json({ error: "User not found" });
    }

    const levelExpValue = user.levelExp ?? user.exp ?? user.profile?.levelExp ?? user.profile?.exp
      ?? user.userData?.levelExp ?? user.userData?.exp ?? user.stats?.levelExp ?? user.stats?.exp;
    const levelExp = Number.isFinite(Number(levelExpValue)) && levelExpValue !== null && levelExpValue !== ""
      ? Math.max(0, Number(levelExpValue))
      : null;
    const level = roomLevelFromProfile(user, 1);
    const publicUser = {
      uid: String(user.uid || user.id || user.appLongId || ""),
      id: String(user.id || user.uid || user.appLongId || ""),
      appLongId: String(user.appLongId || user.uid || user.id || ""),
      accountId: String(user.accountId || user.accountNumber || user.displayAccountNumber || user.displayUserNumber || ""),
      name: String(user.name || user.displayName || user.userName || user.nickname || user.profile?.name || ""),
      image: String(user.image || user.avatar || user.photoURL || user.profile?.image || user.profile?.avatar || ""),
      level,
      ...(levelExp !== null ? { levelExp, exp: levelExp } : {}),
      ...(user.profile && typeof user.profile === "object" ? {
        profile: Object.fromEntries(["name", "image", "avatar", "level", "userLevel", "lv", "levelExp", "exp"]
          .filter((key) => user.profile[key] !== undefined).map((key) => [key, user.profile[key]]))
      } : {}),
      ...(user.userData && typeof user.userData === "object" ? {
        userData: Object.fromEntries(["name", "image", "avatar", "level", "userLevel", "lv", "levelExp", "exp"]
          .filter((key) => user.userData[key] !== undefined).map((key) => [key, user.userData[key]]))
      } : {})
    };

    res.set("Cache-Control", "no-store, no-cache, must-revalidate");
    return res.json({ success: true, user: publicUser });
  } catch (error) {
    console.error("GET /api/level/profile error:", error);
    return res.status(500).json({ error: "Failed to load level profile" });
  }
});

app.get("/api/users", async (req, res) => {
  try {
    if (!db) {
      return res.status(503).json({
        error: "GitHub storage is not connected",
      });
    }

    const isOnlineCheck = req.query.online === 'true';

    const searchQuery = String(
      req.query.search ||
      req.query.q ||
      req.query.query ||
      ""
    ).trim();

    const uid = String(req.query.uid || "").trim();
    const accountId = String(req.query.accountId || "").trim();

    const users = db.collection("users");

    // Official IDs remain resolvable even when legacy profile rows lack accountId.
    const OFFICIAL_UID_BY_ACCOUNT_ID = {
      "500002": "g0d2pU1SIcMdSAA9UjayDsIPjYv1",
      "500003": "nB0zGbJu5yf7ZeHMt5pnMIhzjGB3",
      "500004": "i8uHx21ZMOSL8tR2Gim14bDJ36E3",
      "500005": "t8wb0Hhj6aeArzxBhLdRkrzFOMz2",
    };
    const OFFICIAL_ACCOUNT_ID_BY_UID = Object.fromEntries(
      Object.entries(OFFICIAL_UID_BY_ACCOUNT_ID).map(([account, officialUid]) => [officialUid, account])
    );

    const normalizeUser = (user) => {
      const id = String(
        user.id || user.uid || user.appLongId || user._id || ""
      );

      let numberId = String(
        user.accountId ||
        user.accountNumber ||
        user["Account Number"] ||
        user["Account ID"] ||
        user.displayAccountNumber ||
        user.displayUserNumber ||
        OFFICIAL_ACCOUNT_ID_BY_UID[id] ||
        ""
      );

      if (OFFICIAL_ACCOUNT_ID_BY_UID[id]) numberId = OFFICIAL_ACCOUNT_ID_BY_UID[id];
      if (!numberId || numberId === id) {
        let hash = 0;
        for (let i = 0; i < id.length; i++) {
          hash = (hash << 5) - hash + id.charCodeAt(i);
          hash |= 0;
        }
        numberId = String(10000000 + (Math.abs(hash) % 90000000));
      }

      return {
        ...user,
        id,
        uid: String(user.uid || id),
        appLongId: String(user.appLongId || id),
        accountId: numberId,
        accountNumber: numberId,
        displayUserNumber: numberId,
        name: [user.name, user.displayName, user.userName, user.nickname, user.profile?.name, user.profile?.displayName, user.userData?.name]
          .map((value) => String(value || "").trim())
          .find((value) => value && value.toLowerCase() !== "user" && value !== "null") || "User",
        email: user.email || user.gmail || user.emailPhone || user.emailAddress || user.Email || "",
        image: [user.image, user.dp, user.photo, user.photoURL, user.photoUrl, user.avatar, user.avatarUrl, user.profileImage, user.profileImageUrl, user.profile_image, user.imageUrl, user.picture, user.profile?.image, user.profile?.avatar, user.profile?.photo, user.userData?.image, user.userData?.avatar].find((value) => typeof value === "string" && value.trim() && value.trim() !== "null" && value.trim() !== "undefined") || "/default-avatar.png",
        country: user.country || "🇮🇳",
      };
    };

    const q = searchQuery || accountId || uid;
    if (q) {
      // Numeric ID search takes the indexed exact-match path first.
      // The UI only accepts numeric IDs, so avoid expensive regex scans when possible.
      const numericQ = /^\d+$/.test(q) ? Number(q) : null;
      if (numericQ !== null) {
        const officialUid = OFFICIAL_UID_BY_ACCOUNT_ID[q];
        const exactConditions = [
          { accountId: q }, { accountNumber: q }, { "Account Number": q }, { "Account ID": q },
          { displayAccountNumber: q }, { displayUserNumber: q }, { uid: q }, { id: q }, { appLongId: q },
          ...(officialUid ? [{ uid: officialUid }, { id: officialUid }, { appLongId: officialUid }] : []),
          { accountId: numericQ }, { accountNumber: numericQ }, { "Account ID": numericQ },
          { displayAccountNumber: numericQ }, { displayUserNumber: numericQ }, { uid: q }, { id: q }
        ];
        const exactMatches = await users.find({ $or: exactConditions }).limit(20).toArray();
        if (exactMatches.length) {
          let exactUsers = exactMatches.map(normalizeUser);
          if (isOnlineCheck) {
            exactUsers = exactUsers.filter(u =>
              onlineUsers.has(String(u.id)) || onlineUsers.has(String(u.uid)) || onlineUsers.has(String(u.accountId))
            );
          }
          if (exactUsers.length) {
            const enrichedUsers = await attachReceivedGifts(exactUsers);
            res.set("Cache-Control", "no-store, no-cache, must-revalidate");
            return res.json({ users: enrichedUsers, user: enrichedUsers[0] });
          }
        }
      }

      const regex = new RegExp(q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'i');
      const orConditions = [
        { accountId: q },
        { accountNumber: q },
        { "Account Number": q },
        { "Account ID": q },
        { displayAccountNumber: q },
        { displayUserNumber: q },
        { uid: q },
        { id: q },
        { appLongId: q },
        { accountId: regex },
        { accountNumber: regex },
        { displayUserNumber: regex },
        { name: regex },
        { displayName: regex },
        { userName: regex },
        { uid: regex },
        { id: regex },
        { appLongId: regex },
      ];

      // Add numeric match if the query is a valid number
      if (numericQ !== null) {
        orConditions.push(
          { accountId: numericQ },
          { accountNumber: numericQ },
          { displayUserNumber: numericQ },
          { uid: numericQ },
          { id: numericQ }
        );
      }

      const matches = await users
        .find({
          $or: orConditions,
        })
        .limit(50)
        .toArray();

      const normalizedUsers = matches.map(normalizeUser);

      // Filter/rank to prioritize exact or startsWith matches on accountId, accountNumber, uid, or name
      const rankedUsers = normalizedUsers.filter((u) => {
        const uAcc = String(u.accountId || u.accountNumber || u.displayUserNumber || "").toLowerCase();
        const uUid = String(u.uid || u.id || u.appLongId || "").toLowerCase();
        const uName = String(u.name || "").toLowerCase();
        const qLower = q.toLowerCase();

        return (
          uAcc.includes(qLower) ||
          uUid.includes(qLower) ||
          uName.includes(qLower)
        );
      });

      const finalUsers = rankedUsers.length > 0 ? rankedUsers : normalizedUsers;

      let filteredUsers = finalUsers;
      if (isOnlineCheck) {
        filteredUsers = filteredUsers.filter(u => onlineUsers.has(String(u.id)) || onlineUsers.has(String(u.uid)) || onlineUsers.has(String(u.accountId)));
      }

      if (filteredUsers.length === 0 && (uid || q)) {
        return res.status(404).json({ error: "User not found" });
      }

      const enrichedUsers = await attachReceivedGifts(filteredUsers);
      res.set("Cache-Control", "no-store, no-cache, must-revalidate");
      return res.json({
        users: enrichedUsers,
        user: enrichedUsers[0] || null,
      });
    }

    // Wallet Agent is intentionally limited to the two seller accounts selected by the app owner.
    // Do not leak other tagged users or fabricate a seller from a generic account record.
    if (String(req.query.sellers || "").toLowerCase() === "true") {
      const allowedSellerIds = ["100002", "100003"];
      const sellerUsers = await users.find({
        $or: allowedSellerIds.flatMap((sellerId) => {
          const numericId = Number(sellerId);
          return [
            { accountId: sellerId }, { accountNumber: sellerId },
            { displayUserNumber: sellerId }, { displayAccountNumber: sellerId },
            { "Account Number": sellerId }, { "Account ID": sellerId },
            { accountId: numericId }, { accountNumber: numericId },
            { displayUserNumber: numericId }, { displayAccountNumber: numericId },
          ];
        })
      }).limit(10).toArray();
      const normalizedSellers = sellerUsers
        .map((raw) => normalizeUser(raw))
        .filter((user) => allowedSellerIds.includes(String(user.accountId)))
        .map((user) => {
          const identifiers = [user.id, user.uid, user.accountId].map(String);
          return {
            ...user,
            // Return all supported legacy seller-tag aliases consistently.
            coinSellerTag: Boolean(user.coinSellerTag || user.coinSeller || user.sellerTag),
            coinSeller: rawSellerTagEnabled(user),
            sellerTag: rawSellerTagEnabled(user),
            isOnline: identifiers.some((id) => onlineUsers.has(id)),
          };
        });
      res.set("Cache-Control", "no-store, no-cache, must-revalidate, proxy-revalidate");
      return res.json({ users: normalizedSellers });
    }

    // No query = return all registered users (for Owner Panel).
    const allUsers = await users
      .find({})
      .sort({ createdAt: -1 })
      .limit(1000)
      .toArray();

    // Reuse the existing MongoDB auth account timestamp; do not create a
    // separate last-login field in the profile users collection.
    const authUids = allUsers.map((user) => String(user.uid || user.id || user.appLongId || "")).filter(Boolean);
    const authAccounts = authUids.length
      ? await db.collection("auth_accounts").find(
          { uid: { $in: authUids } },
          { projection: { uid: 1, updatedAt: 1, lastLoginAt: 1, lastLogin: 1 } }
        ).toArray()
      : [];
    const authByUid = new Map(authAccounts.map((account) => [String(account.uid), account]));
    const normalizedUsers = allUsers.map((user) => {
      const normalized = normalizeUser(user);
      const authAccount = authByUid.get(String(user.uid || user.id || user.appLongId || ""));
      return {
        ...normalized,
        lastLoginAt: authAccount?.updatedAt || authAccount?.lastLoginAt || authAccount?.lastLogin || user.lastLoginAt || user.lastLogin || "",
      };
    });

    return res.json({
      users: normalizedUsers,
    });
  } catch (error) {
    console.error("GET /api/users error:", error);
    return res.status(500).json({
      error: "Failed to fetch user",
    });
  }
});


// ==============================================================
 // Owner-controlled Seller Center visibility. Reuses the profile's existing coinSellerTag field.
app.get("/api/owner/seller-center", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "User service unavailable" });
    const users = await db.collection("users").find({ $or: [
      { coinSellerTag: true }, { coinSeller: true }, { sellerTag: true }
    ] }).toArray();
    res.set("Cache-Control", "no-store");
    return res.json({ users: users.map(normalizeUser) });
  } catch (error) {
    console.error("GET /api/owner/seller-center error:", error);
    return res.status(500).json({ error: "Could not fetch Seller Center users" });
  }
});

// Owner-controlled Seller Center visibility.
app.post("/api/owner/seller-center", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "User service unavailable" });
    const accountId = String(req.body?.accountId || "").trim();
    const uid = String(req.body?.uid || "").trim();
    const active = req.body?.active === true;
    if (!accountId && !uid) return res.status(400).json({ error: "User ID required" });
    const identifiers = [];
    if (uid) identifiers.push({ uid }, { id: uid }, { appLongId: uid });
    if (accountId) {
      identifiers.push(
        { accountId }, { accountNumber: accountId }, { displayAccountNumber: accountId },
        { displayUserNumber: accountId }, { "Account Number": accountId }, { "Account ID": accountId }
      );
      if (/^\d+$/.test(accountId)) {
        const numeric = Number(accountId);
        identifiers.push({ accountId: numeric }, { accountNumber: numeric }, { displayUserNumber: numeric });
      }
    }
    const result = await db.collection("users").updateMany(
      { $or: identifiers },
      { $set: { coinSellerTag: active, coinSeller: active, sellerTag: active } }
    );
    if (!result.matchedCount) return res.status(404).json({ error: "User not found" });
    res.set("Cache-Control", "no-store");
    return res.json({ success: true, active, updated: result.modifiedCount, matched: result.matchedCount });
  } catch (error) {
    console.error("POST /api/owner/seller-center error:", error);
    return res.status(500).json({ error: "Could not update Seller Center status" });
  }
});

// PERSISTENT FOLLOW GRAPH + REAL-TIME FOLLOW COUNTS
 // GitHub storage stores each follower/target pair; Socket.IO broadcasts changes.
 // ==============================================================
// User followers are embedded in the existing target users document.
app.get("/api/follows", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "DB not connected" });
    const targetUid = String(req.query.targetUid || req.query.userId || "").trim();
    const followerId = String(req.query.followerId || "").trim();
    if (!targetUid) return res.status(400).json({ error: "Missing targetUid" });
    const target = await db.collection("users").findOne({ $or: [{ uid: targetUid }, { id: targetUid }, { appLongId: targetUid }, { accountId: targetUid }, { accountNumber: targetUid }, { displayUserNumber: targetUid }] });
    const rows = Array.isArray(target?.Followers) ? target.Followers : [];
    const ids = rows.map(x => String(x.userId || x.followerId || x.id || "")).filter(Boolean);
    const uniqueIds = [...new Set(ids)];
    const following = Boolean(followerId && uniqueIds.includes(followerId));
    const users = uniqueIds.length ? await db.collection("users").find({
      $or: [{ uid: { $in: uniqueIds } }, { id: { $in: uniqueIds } }, { appLongId: { $in: uniqueIds } }, { accountId: { $in: uniqueIds } }, { accountNumber: { $in: uniqueIds } }]
    }).project({ uid: 1, id: 1, appLongId: 1, accountId: 1, name: 1, displayName: 1, userName: 1, image: 1, avatar: 1, photoURL: 1 }).toArray() : [];
    const byId = new Map();
    for (const user of users) {
      const id = String(user.uid || user.id || user.appLongId || user.accountId || user.accountNumber || "");
      byId.set(id, { id, name: user.name || user.displayName || user.userName || "User", image: user.image || user.avatar || user.photoURL || "/default-avatar.png", accountId: String(user.accountId || user.accountNumber || "") });
    }
    return res.json({ success: true, targetUid, followers: uniqueIds.length, following, followerList: uniqueIds.map(id => byId.get(id) || { id, name: "User", image: "/default-avatar.png", accountId: "" }) });
  } catch (error) {
    console.error("GET /api/follows error:", error);
    return res.status(500).json({ error: "Failed to load followers" });
  }
});
app.post("/api/follows", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "DB not connected" });
    const followerId = String(req.body?.followerId || "").trim();
    const targetUid = String(req.body?.targetUid || "").trim();
    const action = String(req.body?.action || "follow").toLowerCase();
    if (!followerId || !targetUid) return res.status(400).json({ error: "Missing followerId or targetUid" });
    if (followerId === targetUid) return res.status(400).json({ error: "Cannot follow yourself" });
    if (action !== "follow" && action !== "unfollow") return res.status(400).json({ error: "Invalid action" });
    const users = db.collection("users");
    const targetFilter = { $or: [{ uid: targetUid }, { id: targetUid }, { appLongId: targetUid }, { accountId: targetUid }, { accountNumber: targetUid }, { displayUserNumber: targetUid }] };
    const target = await users.findOne(targetFilter);
    if (!target) return res.status(404).json({ error: "User not found" });
    if (action === "follow") {
      await users.updateOne({ _id: target._id }, { $pull: { Followers: { userId: followerId } } });
      await users.updateOne({ _id: target._id }, { $push: { Followers: { userId: followerId, createdAt: Date.now() } } });
    } else {
      await users.updateOne({ _id: target._id }, { $pull: { Followers: { userId: followerId } } });
    }
    const updated = await users.findOne({ _id: target._id }, { projection: { Followers: 1 } });
    const rows = Array.isArray(updated?.Followers) ? updated.Followers : [];
    const payload = { targetUid, followerId, followers: rows.length, following: action === "follow", action, timestamp: Date.now() };
    io.emit("follow_updated", payload);
    return res.json({ success: true, ...payload });
  } catch (error) {
    console.error("POST /api/follows error:", error);
    return res.status(500).json({ error: "Failed to update follow" });
  }
});

app.post("/api/users/block", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "DB not connected" });
    const { blockedBy, blockedUser } = req.body;
    if (!blockedBy || !blockedUser) return res.status(400).json({ error: "Missing ids" });

    await db.collection("blocks").updateOne(
      { blockerId: String(blockedBy), blockedId: String(blockedUser) },
      { $set: { blockerId: String(blockedBy), blockedId: String(blockedUser), timestamp: Date.now() } },
      { upsert: true }
    );
    res.json({ success: true });
  } catch (err) {
    console.error("POST /api/users/block error:", err);
    res.status(500).json({ error: "Internal error" });
  }
});

app.post("/api/users/unblock", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "DB not connected" });
    const { blockedBy, blockedUser } = req.body;
    if (!blockedBy || !blockedUser) return res.status(400).json({ error: "Missing ids" });

    await db.collection("blocks").deleteOne({ blockerId: String(blockedBy), blockedId: String(blockedUser) });
    res.json({ success: true });
  } catch (err) {
    console.error("POST /api/users/unblock error:", err);
    res.status(500).json({ error: "Internal error" });
  }
});

// Profile and room image bytes are stored in MongoDB, independent of GitHub tokens.
const PROFILE_MEDIA_FOLDERS = new Set(["user-dp", "user-albums", "user-covers", "room-dp", "room-theme", "chat-image", "room-chat-image"]);
const PROFILE_MEDIA_TYPES = { "image/jpeg": "jpg", "image/png": "png", "image/webp": "webp", "image/gif": "gif" };
async function connectMediaMongo() {
  if (mediaDb) return mediaDb;
  // Share one in-flight connection across concurrent uploads/room writes/image reads.
  // Returning mediaDb while the first connect is pending caused parallel requests
  // to receive null and fail with a false 503 during cold start.
  if (mediaMongoConnectPromise) return mediaMongoConnectPromise;
  const uri = String(process.env.MONGODB_URI || process.env.MONGO_URL || "").trim();
  if (!uri) return null;
  mediaMongoConnectPromise = (async () => {
    try {
      mediaMongoClient = new MongoClient(uri, { serverSelectionTimeoutMS: 10000, maxPoolSize: 5 });
      await mediaMongoClient.connect();
      const dbName = String(process.env.MONGODB_DB_NAME || "").trim();
      mediaDb = dbName ? mediaMongoClient.db(dbName) : mediaMongoClient.db();
      console.log("MongoDB profile media storage ready");
      return mediaDb;
    } catch (error) {
      console.error("MongoDB media connection failed:", error.message);
      mediaMongoClient = null;
      mediaDb = null;
      return null;
    } finally {
      mediaMongoConnectPromise = null;
    }
  })();
  return mediaMongoConnectPromise;
}
app.post("/api/upload-image", async (req, res) => {
  try {
    const mongo = mediaDb || await connectMediaMongo();
    if (!mongo) return res.status(503).json({ error: "MongoDB image storage is unavailable. Check MONGODB_URI on the server." });
    const userId = String(req.body?.userId || "").trim();
    const folderInput = String(req.body?.folder || "user-dp");
    const folder = PROFILE_MEDIA_FOLDERS.has(folderInput) ? folderInput : "user-dp";
    const dataUri = String(req.body?.imageData || "");
    const match = dataUri.match(/^data:(image\/(?:jpeg|png|webp|gif));base64,([A-Za-z0-9+/=]+)$/);
    if (!userId || userId.length > 256) return res.status(400).json({ error: "A valid user ID is required." });
    if (!match) return res.status(400).json({ error: "A valid image is required." });
    const bytes = Buffer.from(match[2], "base64");
    if (!PROFILE_MEDIA_TYPES[match[1]] || bytes.length <= 0 || bytes.length > 5 * 1024 * 1024) return res.status(413).json({ error: "Image must be 5 MB or smaller." });
    const identity = crypto.createHash("sha256").update(folder + ":" + userId).digest("hex");
    const mediaId = folder + "-" + identity;
    await mongo.collection("profileMedia").updateOne({ _id: mediaId }, {
      $set: { ownerId: userId, folder, contentType: match[1], data: bytes.toString("base64"), size: bytes.length, updatedAt: Date.now() },
      $setOnInsert: { createdAt: Date.now() }
    }, { upsert: true });
    const url = "https://zyora-server-emo9.onrender.com/api/profile-image?id=" + encodeURIComponent(mediaId) + "&v=" + Date.now();
    if (folder === "user-dp") {
      // Persist through the Mongo connection that accepted the media write.
      // The separate primary-db handle may still be reconnecting on cold start;
      // skipping this update left the uploaded image orphaned.
      const avatarFields = { image: url, avatar: url, photo: url, imageUrl: url, profileImageUrl: url, imageUpdatedAt: new Date().toISOString(), updatedAt: Date.now() };
      await mongo.collection("users").updateOne({ $or: [{ uid: userId }, { id: userId }, { appLongId: userId }, { accountId: userId }, { accountNumber: userId }, { displayUserNumber: userId }] },
        { $set: avatarFields, $setOnInsert: { uid: userId, id: userId, appLongId: userId, createdAt: Date.now() } }, { upsert: true });
    }
    return res.json({ success: true, url, mediaId, size: bytes.length, storage: "mongodb" });
  } catch (error) {
    console.error("POST /api/upload-image MongoDB error:", error.message);
    return res.status(500).json({ error: "MongoDB image upload failed: " + String(error.message || "unknown error").slice(0, 140) });
  }
});
app.get("/api/profile-image", async (req, res) => {
  try {
    const mongo = mediaDb || await connectMediaMongo();
    const mediaId = String(req.query.id || "").trim();
    if (mongo && mediaId) {
      const item = await mongo.collection("profileMedia").findOne({ _id: mediaId });
      if (!item?.data) return res.status(404).end();
      const bytes = Buffer.from(item.data, "base64");
      res.setHeader("Content-Type", item.contentType || "image/jpeg");
      res.setHeader("Content-Length", bytes.length);
      res.setHeader("Cache-Control", "public, max-age=604800, stale-while-revalidate=604800, immutable");
      return res.send(bytes);
    }
    // Read-only compatibility for previously uploaded GitHub images. All new
    // uploads are written exclusively to MongoDB by /api/upload-image.
    const legacyPath = String(req.query.path || "");
    const legacyToken = String(process.env.GITHUB_UPLOAD_TOKEN || process.env.GITHUB_DATA_TOKEN || process.env.GITHUB_TOKEN || "").trim();
    const legacyRepo = String(process.env.GITHUB_UPLOAD_REPOSITORY || process.env.GITHUB_DATA_REPOSITORY || "khaiwilsan676-alt/Zyora-Server").trim();
    const legacyBranch = String(process.env.GITHUB_UPLOAD_BRANCH || process.env.GITHUB_DATA_BRANCH || "main").trim();
    if (!legacyToken || !/^[\w.-]+\/[\w.-]+$/.test(legacyRepo) || !/^public\/(user-dp|user-albums|user-covers|room-dp|room-theme)\/[A-Za-z0-9_-]{1,100}\/[A-Za-z0-9_-]+\.(jpg|png|webp|gif)$/.test(legacyPath)) return res.status(404).end();
    const legacyUrl = "https://api.github.com/repos/" + legacyRepo + "/contents/" + legacyPath.split("/").map(encodeURIComponent).join("/") + "?ref=" + encodeURIComponent(legacyBranch);
    const legacyImage = await fetch(legacyUrl, { headers: { Accept: "application/vnd.github.raw", Authorization: "Bearer " + legacyToken, "X-GitHub-Api-Version": "2022-11-28", "User-Agent": "Zyora-Legacy-Image-Read" } });
    if (!legacyImage.ok) return res.status(legacyImage.status === 404 ? 404 : 502).end();
    res.setHeader("Content-Type", legacyImage.headers.get("content-type") || "image/jpeg");
    res.setHeader("Cache-Control", "public, max-age=604800, stale-while-revalidate=604800, immutable");
    return res.send(Buffer.from(await legacyImage.arrayBuffer()));
  } catch (error) { console.error("GET /api/profile-image MongoDB error:", error.message); return res.status(500).end(); }
});


const OWNER_BANNER_MAX_BYTES = 5 * 1024 * 1024;
function ownerTokenFromRequest(req) {
  const header = String(req.headers.authorization || "");
  return header.replace(/^Bearer\s+/i, "").trim();
}
async function loadActiveOwnerBanners(mongo) {
  const now = Date.now();
  const collection = mongo.collection("ownerBanners");
  const expired = await collection.find({ expiresAt: { $lte: now } }, { projection: { mediaId: 1 } }).toArray();
  if (expired.length) {
    await collection.deleteMany({ _id: { $in: expired.map((item) => item._id) } });
    const mediaIds = expired.map((item) => item.mediaId).filter(Boolean);
    if (mediaIds.length) await mongo.collection("profileMedia").deleteMany({ _id: { $in: mediaIds } });
  }
  return collection.find({ expiresAt: { $gt: now } })
    .sort({ createdAt: -1 })
    .limit(100)
    .project({ _id: 1, name: 1, days: 1, link: 1, imageUrl: 1, expiresAt: 1 })
    .toArray();
}
function publicBannerShape(item) {
  return { id: String(item._id), name: item.name, days: item.days, link: item.link || "", imageUrl: item.imageUrl, expiresAt: item.expiresAt };
}
app.get("/api/banners", async (_req, res) => {
  try {
    const mongo = mediaDb || await connectMediaMongo();
    if (!mongo) return res.status(503).json({ banners: [], error: "Banner storage unavailable" });
    const rows = await loadActiveOwnerBanners(mongo);
    res.set("Cache-Control", "no-store");
    return res.json({ banners: rows.map(publicBannerShape) });
  } catch (error) {
    console.error("GET /api/banners error:", error.message);
    return res.status(503).json({ banners: [], error: "Could not load banners" });
  }
});
// Binary Protobuf twin of the existing public banner endpoint.
// Keep the JSON endpoint unchanged for old APKs and web clients.
app.get("/api/protobuf/v1/banners", async (_req, res) => {
  res.set("Content-Type", "application/x-protobuf");
  res.set("Cache-Control", "no-store");
  try {
    const mongo = mediaDb || await connectMediaMongo();
    if (!mongo) {
      return res.status(503).send(encodeGetBannersResponse([], "Banner storage unavailable"));
    }
    const rows = await loadActiveOwnerBanners(mongo);
    return res.status(200).send(encodeGetBannersResponse(rows));
  } catch (error) {
    console.error("GET /api/protobuf/v1/banners error:", error.message);
    return res.status(503).send(encodeGetBannersResponse([], "Could not load banners"));
  }
});
app.get("/api/owner/banners", async (req, res) => {
  if (!verifyOwnerPanelToken(ownerTokenFromRequest(req))) return res.status(401).json({ error: "Owner session expired" });
  try {
    const mongo = mediaDb || await connectMediaMongo();
    if (!mongo) return res.status(503).json({ error: "Banner storage unavailable" });
    const rows = await loadActiveOwnerBanners(mongo);
    res.set("Cache-Control", "no-store");
    return res.json({ banners: rows.map(publicBannerShape) });
  } catch (error) {
    console.error("GET /api/owner/banners error:", error.message);
    return res.status(503).json({ error: "Could not load banners" });
  }
});
app.post("/api/owner/banners", async (req, res) => {
  if (!verifyOwnerPanelToken(ownerTokenFromRequest(req))) return res.status(401).json({ error: "Owner session expired" });
  try {
    const name = String(req.body?.name || "").trim().slice(0, 80);
    const days = Number(req.body?.days);
    const link = String(req.body?.link || "").trim().slice(0, 2048);
    const imageData = String(req.body?.imageData || "");
    const match = /^data:(image\/(?:jpeg|png|webp|gif));base64,([A-Za-z0-9+/=]+)$/.exec(imageData);
    if (!name) return res.status(400).json({ error: "Banner name is required" });
    if (![1, 7].includes(days)) return res.status(400).json({ error: "Banner duration must be 24 hours or 7 days" });
    if (link && !/^https?:\/\//i.test(link)) return res.status(400).json({ error: "Banner link must use http or https" });
    if (!match) return res.status(400).json({ error: "A valid banner image is required" });
    const bytes = Buffer.from(match[2], "base64");
    if (!bytes.length || bytes.length > OWNER_BANNER_MAX_BYTES) return res.status(413).json({ error: "Banner image must be 5 MB or smaller" });
    const mongo = mediaDb || await connectMediaMongo();
    if (!mongo) return res.status(503).json({ error: "Banner image storage unavailable" });
    const id = crypto.randomUUID();
    const mediaId = "owner-banner-" + id;
    const now = Date.now();
    const expiresAt = now + days * 24 * 60 * 60 * 1000;
    await mongo.collection("profileMedia").insertOne({
      _id: mediaId, ownerId: "owner-panel", folder: "owner-banners",
      contentType: match[1], data: bytes.toString("base64"), size: bytes.length,
      createdAt: now, updatedAt: now
    });
    const imageUrl = "https://zyora-server-emo9.onrender.com/api/profile-image?id=" + encodeURIComponent(mediaId);
    try {
      await mongo.collection("ownerBanners").insertOne({
        _id: id, name, days, link, mediaId, imageUrl, createdAt: now, expiresAt
      });
    } catch (error) {
      await mongo.collection("profileMedia").deleteOne({ _id: mediaId });
      throw error;
    }
    return res.status(201).json({ success: true, banner: publicBannerShape({ _id: id, name, days, link, imageUrl, expiresAt }) });
  } catch (error) {
    console.error("POST /api/owner/banners error:", error.message);
    return res.status(500).json({ error: "Could not save banner" });
  }
});
app.delete("/api/owner/banners/:id", async (req, res) => {
  if (!verifyOwnerPanelToken(ownerTokenFromRequest(req))) return res.status(401).json({ error: "Owner session expired" });
  try {
    const mongo = mediaDb || await connectMediaMongo();
    if (!mongo) return res.status(503).json({ error: "Banner storage unavailable" });
    const id = String(req.params.id || "").trim();
    if (!/^[0-9a-f-]{36}$/i.test(id)) return res.status(400).json({ error: "Invalid banner ID" });
    const result = await mongo.collection("ownerBanners").findOneAndDelete({ _id: id });
    const banner = result?.value || result;
    if (!banner) return res.status(404).json({ error: "Banner not found" });
    if (banner.mediaId) await mongo.collection("profileMedia").deleteOne({ _id: banner.mediaId });
    return res.json({ success: true });
  } catch (error) {
    console.error("DELETE /api/owner/banners error:", error.message);
    return res.status(500).json({ error: "Could not remove banner" });
  }
});

app.put("/api/users", async (req, res) => {
  try {
    if (!db) {
      return res.status(503).json({
        error: "GitHub storage is not connected",
      });
    }

    const data = req.body || {};
    const requestedRemoveFields = Array.isArray(data.removeFields)
      ? data.removeFields.map((field) => String(field || "").trim()).filter(Boolean)
      : [];
    const removableProfileFields = new Set([
      "image", "photo", "photoURL", "avatar", "picture",
      "coverPhotos", "coverPhoto", "albumImages", "bio", "age", "gender"
    ]);
    const removeFields = [...new Set(requestedRemoveFields)].filter((field) => removableProfileFields.has(field));
    const profileData = { ...data };
    delete profileData.removeFields;
    removeFields.forEach((field) => delete profileData[field]);

    // Wallet values are server-owned financial state. Profile saves often come
    // from stale clients/cache snapshots; accepting coins: 0 (or an old balance)
    // here silently overwrites the permanent wallet after every profile update.
    // Only wallet endpoints and atomic wallet operations may mutate these fields.
    const protectedWalletFields = [
      "coins", "diamonds", "balance", "walletBalance", "walletUpdatedAt",
      "walletInitializedAt", "dailyCheckInCredits"
    ];
    protectedWalletFields.forEach((field) => delete profileData[field]);

    const uid = String(
      data.uid ||
      data.id ||
      data.appLongId ||
      ""
    ).trim();

    if (!uid) {
      return res.status(400).json({
        error: "Missing user uid",
      });
    }

    const accountId = String(
      data.accountId ||
      data.accountNumber ||
      data["Account Number"] ||
      data.displayUserNumber ||
      ""
    ).trim();

    const users = db.collection("users");

    // Do not let profile edits or stale clients erase a previously saved avatar
    // by sending an empty/default image. Explicit removeFields remains supported.
    const avatarFields = ["photo", "image", "photoURL", "avatar", "picture"];
    const incomingDefaultAvatar = String(data.image || "").trim() === "/default-avatar.png"
      && String(data.avatar || "").trim() === "/default-avatar.png";
    const explicitlyRemovingAvatar = removeFields.some((field) => avatarFields.includes(field)) || incomingDefaultAvatar;
    const existingUser = await users.findOne({
      $or: [{ uid }, { id: uid }, { appLongId: uid }]
    });
    if (existingUser && !explicitlyRemovingAvatar) {
      const isUsableAvatar = (value) => {
        const candidate = String(value || "").trim();
        return candidate && candidate !== "/default-avatar.png" && candidate !== "default-avatar.png";
      };
      const existingAvatar = avatarFields.map((field) => existingUser[field]).find(isUsableAvatar);
      const incomingAvatar = avatarFields.map((field) => profileData[field]).find(isUsableAvatar);
      if (existingAvatar && !incomingAvatar) {
        for (const field of avatarFields) {
          if (!isUsableAvatar(profileData[field])) profileData[field] = existingAvatar;
        }
      }
    }

    const userData = {
      ...profileData,
      id: String(data.id || uid),
      uid,
      appLongId: String(data.appLongId || uid),
      accountId,
      accountNumber: accountId,
      displayUserNumber: accountId,
      updatedAt: Date.now(),
      lastIp: String(req.headers['x-forwarded-for'] || req.socket.remoteAddress || '').split(',')[0].trim(),
    };
    if (data.deviceId) {
      userData.lastDeviceId = data.deviceId;
    }

    const updateDocument = {
      $set: userData,
      $setOnInsert: { createdAt: Date.now() },
    };
    if (removeFields.length) {
      updateDocument.$unset = Object.fromEntries(removeFields.map((field) => [field, ""]));
    }

    await users.updateOne(
      { $or: [{ uid }, { id: uid }, { appLongId: uid }] },
      updateDocument,
      { upsert: true }
    );

    return res.json({
      success: true,
      user: userData,
    });
  } catch (error) {
    console.error("PUT /api/users error:", error);
    return res.status(500).json({
      error: "Failed to save user",
    });
  }
});

/* One permanent wallet per user: users.coins is the canonical coin balance.
   Legacy luckyBagWallets is read only for one-time migration; new writes go to users. */
const luckyBagTimers = new Map();
const walletUserQuery = (userId) => ({ $or: [
  { uid: String(userId) }, { id: String(userId) }, { appLongId: String(userId) },
  { accountId: String(userId) }, { accountNumber: String(userId) },
  { displayUserNumber: String(userId) }
] });
async function ensureWalletUser(userId) {
  if (!db) throw new Error("GitHub storage is not connected");
  const users = db.collection("users");
  const key = String(userId);
  // Resolve one canonical document in a stable identity order. A broad $or
  // can match duplicate legacy user documents and let balance reads/debits
  // operate on different records.
  const identityQueries = [
    { uid: key }, { id: key }, { appLongId: key },
    { accountId: key }, { accountNumber: key }, { displayUserNumber: key }
  ];
  let user = null;
  for (const identityQuery of identityQueries) {
    user = await users.findOne(identityQuery);
    if (user) break;
  }
  if (!user) {
    const legacy = await db.collection("luckyBagWallets").findOne({ userId: key });
    const initialCoins = Number(legacy?.balance ?? 0);
    await users.updateOne({ uid: key }, { $setOnInsert: {
      uid: key, id: key, appLongId: key,
      coins: initialCoins, diamonds: 0, createdAt: Date.now()
    } }, { upsert: true });
    user = await users.findOne({ uid: key });
  }
  // MongoDB numeric comparisons are type-sensitive. Older wallet records can
  // contain coins as a numeric string (for example "50000"): walletBalance()
  // displays Number("50000") correctly, but debitWallet's { coins: { $gte: n } }
  // will not match that string. Normalize the canonical wallet field before
  // any balance/debit operation so the displayed balance and atomic debit agree.
  if (user && (user.coins == null || typeof user.coins !== "number" || !Number.isFinite(user.coins))) {
    const legacy = await db.collection("luckyBagWallets").findOne({ userId: String(userId) });
    const parsedCoins = Number(user.coins);
    const initialCoins = user.coins != null && Number.isFinite(parsedCoins)
      ? Math.max(0, Math.floor(parsedCoins))
      : Math.max(Number(user.balance || 0), Number(legacy?.balance || 0), 0);
    await users.updateOne({ _id: user._id }, { $set: { coins: initialCoins } });
    user.coins = initialCoins;
  }
  return user;
}
async function walletBalance(userId) {
  const user = await ensureWalletUser(userId);
  return Math.max(0, Number(user?.coins ?? 0));
}
async function creditWallet(userId, amount) {
  const value = Number(amount);
  if (!Number.isFinite(value) || value <= 0) throw new Error("Invalid wallet credit");
  const user = await ensureWalletUser(userId);
  const result = await db.collection("users").updateOne({ _id: user._id }, {
    $inc: { coins: value }, $set: { walletUpdatedAt: Date.now() }
  });
  if (!result.modifiedCount) throw new Error("Wallet user not found");
}
async function creditWalletOnce(userId, amount, creditKey) {
  const value = Number(amount);
  const key = String(creditKey || "").trim();
  if (!Number.isFinite(value) || value <= 0 || !key) throw new Error("Invalid idempotent wallet credit");
  const user = await ensureWalletUser(userId);
  const result = await db.collection("users").updateOne(
    { _id: user._id, dailyCheckInCredits: { $ne: key } },
    {
      $inc: { coins: value },
      $addToSet: { dailyCheckInCredits: key },
      $set: { walletUpdatedAt: Date.now() }
    }
  );
  return Boolean(result.modifiedCount);
}
async function debitWallet(userId, amount) {
  const value = Number(amount);
  if (!Number.isFinite(value) || value <= 0) return false;
  const user = await ensureWalletUser(userId);
  const result = await db.collection("users").updateOne({
    _id: user._id, coins: { $gte: value }
  }, { $inc: { coins: -value }, $set: { walletUpdatedAt: Date.now() } });
  return Boolean(result.modifiedCount);
}

// Lucky/room coin transfers use MongoDB-side idempotency markers so a socket
// retry or server restart cannot debit/credit the same transfer twice.
async function applyGiftSpendLevelExp(userId, coinAmount, transferId) {
  const amount = Number(coinAmount);
  const key = String(transferId || "").trim();
  if (!Number.isSafeInteger(amount) || amount <= 0 || !key) return;
  const user = await ensureWalletUser(userId);
  const users = db.collection("users");
  await users.updateOne(
    { _id: user._id, levelGiftExpTransfers: { $ne: key } },
    [{
      $set: {
        _levelGiftExpTotal: { $add: [{ $ifNull: ["$levelGiftCoinRemainder", 0] }, amount] },
        levelGiftExpTransfers: {
          $slice: [{ $concatArrays: [{ $ifNull: ["$levelGiftExpTransfers", []] }, [key]] }, -5000]
        }
      }
    }, {
      $set: {
        levelExp: {
          $add: [
            { $ifNull: ["$levelExp", { $ifNull: ["$exp", 0] }] },
            { $floor: { $divide: ["$_levelGiftExpTotal", 600] } }
          ]
        },
        levelGiftCoinRemainder: { $mod: ["$_levelGiftExpTotal", 600] },
        levelExpUpdatedAt: Date.now()
      }
    }, { $unset: "_levelGiftExpTotal" }]
  );
}

async function applyCoinTransferDelta(userId, amount, transferId, markerField, balanceField, direction) {
  const value = Number(amount);
  const key = String(transferId || "").trim();
  if (!Number.isSafeInteger(value) || value <= 0 || !key) return false;
  const user = await ensureWalletUser(userId);
  const query = { _id: user._id, [markerField]: { $ne: key } };
  if (direction < 0) query[balanceField] = { $gte: value };
  const result = await db.collection("users").updateOne(query, {
    $inc: { [balanceField]: direction * value },
    $push: { [markerField]: { $each: [key], $slice: -5000 } },
    $set: { walletUpdatedAt: Date.now() }
  });
  if (result.modifiedCount) return true;
  const latest = await db.collection("users").findOne(
    { _id: user._id },
    { projection: { [markerField]: 1, [balanceField]: 1 } }
  );
  // An existing marker means this exact transfer delta already succeeded.
  return Array.isArray(latest?.[markerField]) && latest[markerField].includes(key);
}

// Lucky sender debit + return are one atomic MongoDB update. The old flow made
// two sequential sender writes (debit, then return), adding a full database
// round-trip to every Lucky result. Both idempotency markers move with the
// balance in the same update, so retries cannot double-charge or double-pay.
async function applyLuckySenderDelta(userId, spendAmount, returnAmount, transferId) {
  const spend = Number(spendAmount);
  const reward = Number(returnAmount);
  const key = String(transferId || "").trim();
  if (!Number.isSafeInteger(spend) || spend <= 0 ||
      !Number.isSafeInteger(reward) || reward < 0 || !key) return false;

  const user = await ensureWalletUser(userId);
  const users = db.collection("users");
  const result = await users.updateOne(
    {
      _id: user._id,
      coinTransferDebits: { $ne: key },
      coinTransferReturnCredits: { $ne: key },
      coins: { $gte: spend }
    },
    {
      $inc: { coins: reward - spend },
      $push: {
        coinTransferDebits: { $each: [key], $slice: -5000 },
        coinTransferReturnCredits: { $each: [key], $slice: -5000 }
      },
      $set: { walletUpdatedAt: Date.now() }
    }
  );
  if (result.modifiedCount) return true;

  // Safely reconcile a legacy/partially applied transfer without repeating
  // either delta. A complete marker pair means this request was already paid.
  const latest = await users.findOne(
    { _id: user._id },
    { projection: { coinTransferDebits: 1, coinTransferReturnCredits: 1, coins: 1 } }
  );
  const debitDone = Array.isArray(latest?.coinTransferDebits) &&
    latest.coinTransferDebits.includes(key);
  const returnDone = Array.isArray(latest?.coinTransferReturnCredits) &&
    latest.coinTransferReturnCredits.includes(key);
  if (debitDone && returnDone) return true;
  if (debitDone) {
    return reward === 0 || applyCoinTransferDelta(userId, reward, key,
      "coinTransferReturnCredits", "coins", 1);
  }
  if (returnDone) {
    return applyCoinTransferDelta(userId, spend, key,
      "coinTransferDebits", "coins", -1);
  }
  return false;
}
// Active Lucky Bags are short-lived realtime state only. Durable owner transaction
// history is written by the Owner Panel to its browser IndexedDB.
const liveLuckyBags = new Map();
const luckyBags = () => liveLuckyBags;
const luckyBagRedisKey = (bagId) => `zyora:luckybag:${String(bagId)}`;
async function getLuckyBag(bagId) {
  const key = String(bagId);
  if (redis) {
    try {
      const stored = await redis.get(luckyBagRedisKey(key));
      if (stored) {
        const bag = typeof stored === "string" ? JSON.parse(stored) : stored;
        liveLuckyBags.set(key, bag);
        return bag;
      }
    } catch (error) { console.error("Lucky Bag Redis read failed:", error.message); throw new Error("Lucky Bag realtime storage unavailable"); }
  }
  return liveLuckyBags.get(key) || null;
}
async function saveLuckyBag(bag) {
  liveLuckyBags.set(String(bag.bagId), bag);
  if (!redis) throw new Error("Lucky Bag Redis is not configured");
  const ttl = Math.max(60, Math.ceil((Number(bag.expiresAt || Date.now()) - Date.now()) / 1000) + 300);
  await redis.set(luckyBagRedisKey(bag.bagId), bag, { ex: ttl });
  await redis.sadd(`zyora:luckybag:room:${String(bag.roomId)}`, String(bag.bagId));
  await redis.expire(`zyora:luckybag:room:${String(bag.roomId)}`, ttl);
}
async function withLuckyBagLock(bagId, work) {
  if (!redis) throw new Error("Lucky Bag Redis is not configured");
  const key = `zyora:luckybag:lock:${String(bagId)}`;
  const token = crypto.randomUUID();
  let acquired = false;
  for (let attempt = 0; attempt < 40; attempt++) {
    acquired = await redis.set(key, token, { nx: true, ex: 10 });
    if (acquired) break;
    await new Promise(resolve => setTimeout(resolve, 25));
  }
  if (!acquired) throw new Error("Lucky Bag is busy; please retry");
  try { return await work(); }
  finally {
    try { await redis.eval("if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end", [key], [token]); }
    catch (error) { console.error("Lucky Bag lock release failed:", error.message); }
  }
}
async function creditLuckyBagWallet(userId, amount) {
  await creditWallet(userId, amount);
}
async function refundLuckyBag(bagId) {
  const bag = await getLuckyBag(bagId);
  if (!bag || bag.status !== "open" || Number(bag.claimedCount || 0) !== 0) return false;

  // Idempotent credit prevents duplicate refunds if the server retries after
  // a transient failure between wallet credit and updating the live bag state.
  const creditedNow = await creditWalletOnce(
    bag.senderId,
    bag.amount,
    `luckybag-refund:${bag.bagId}`
  );
  bag.status = "refunded";
  bag.refundedAt = Date.now();
  await saveLuckyBag(bag);
  const balance = await walletBalance(bag.senderId);
  if (creditedNow) {
    const transaction = { id: `luckybag_refund:${bag.bagId}`, userId: bag.senderId, type: "lucky_bag_refund", amount: bag.amount, bagId: bag.bagId, createdAt: bag.refundedAt };
    publishLuckyBagTransaction(transaction);
  }
  io.emit("lucky_bag_refunded", { bagId: bag.bagId, senderId: bag.senderId, amount: bag.amount, balance });
  io.emit("wallet_balance_updated", { userId: bag.senderId, balance, reason: "lucky_bag_refund", bagId: bag.bagId });
  liveLuckyBags.delete(String(bagId));
  return true;
}
async function expireLuckyBag(bagId) {
  const bag = await getLuckyBag(bagId);
  if (!bag || bag.status !== "open") return false;
  if (Date.now() < Number(bag.expiresAt || 0)) {
    scheduleLuckyBagRefund(bag);
    return false;
  }
  if (Number(bag.claimedCount || 0) === 0) {
    return refundLuckyBag(bagId);
  }

  // Claims already reserved/looted are not refunded. Mark the bag expired so
  // it disappears from the room immediately while pending claim confirmations
  // can still finish against this short-lived in-memory record.
  bag.status = "expired";
  bag.expiredAt = Date.now();
  await saveLuckyBag(bag);
  io.emit("lucky_bag_expired", { bagId: bag.bagId, roomId: bag.roomId, senderId: bag.senderId });
  return true;
}
function scheduleLuckyBagRefund(bag) {
  const key = String(bag.bagId);
  const previous = luckyBagTimers.get(key);
  if (previous) clearTimeout(previous);
  const wait = Math.max(0, Number(bag.expiresAt) - Date.now());
  const timer = setTimeout(() => {
    expireLuckyBag(key).catch((err) => {
      console.error("Lucky Bag expiry/refund error:", err.message);
      // Retry transient wallet/database failures; the idempotency key protects
      // the sender from receiving the same refund twice.
      const retry = setTimeout(() => {
        expireLuckyBag(key).catch((retryError) => console.error("Lucky Bag refund retry error:", retryError.message));
      }, 15000);
      if (typeof retry.unref === "function") retry.unref();
      luckyBagTimers.set(key, retry);
    }).finally(() => {
      if (luckyBagTimers.get(key) === timer) luckyBagTimers.delete(key);
    });
  }, wait);
  if (typeof timer.unref === "function") timer.unref();
  luckyBagTimers.set(key, timer);
}
app.post("/api/wallet/initialize", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "GitHub storage is not connected" });
    const userId = String(req.body?.userId || "").trim();
    if (!userId) return res.status(400).json({ error: "userId required" });
    // Store inventory, wallet reads, and purchases must resolve the exact same
    // canonical user document. A broad $or lookup here could select a different
    // duplicate legacy record than ensureWalletUser()/debitWallet(), causing the
    // displayed wallet and the purchase debit to disagree.
    await ensureWalletUser(userId);
    return res.json({ success: true, balance: await walletBalance(userId) });
  } catch (error) {
    console.error("POST /api/wallet/initialize error:", error.message);
    return res.status(503).json({ error: "Wallet initialization failed" });
  }
});

app.get("/api/store/inventory/:userId", async (req, res) => {
  try {
    const userId = String(req.params.userId || "").trim();
    if (!userId) return res.status(400).json({ error: "userId required" });
    const now = Date.now();
    const inventory = db.collection("storeInventory");
    // Expired purchases must never leak back into Bag or Room Settings,
    // even when a client/cache still holds an older inventory snapshot.
    await inventory.deleteMany({ userId, expiresAt: { $lte: now } });
    const items = await inventory.find({ userId, expiresAt: { $gt: now } }).toArray();
    res.set("Cache-Control", "no-store, no-cache, must-revalidate, proxy-revalidate");
    res.set("Pragma", "no-cache");
    res.set("Expires", "0");
    return res.json({ items, balance: await walletBalance(userId) });
  } catch (error) {
    console.error("GET /api/store/inventory error:", error.message);
    res.status(503).json({ error: "Store inventory unavailable" });
  }
});
app.post("/api/store/purchase", async (req, res) => {
  let purchaseLockId = "";
  let debited = false;
  let inventorySaved = false;
  let purchasePrice = 0;
  let purchaseUserId = "";
  try {
    if (!db) return res.status(503).json({ error: "Wallet unavailable" });
    const userId = String(req.body?.userId || "").trim();
    const itemId = String(req.body?.itemId || "").trim();
    const name = String(req.body?.name || "").slice(0, 100);
    const tab = String(req.body?.tab || "").trim();
    const image = String(req.body?.image || "").slice(0, 300);
    const video = String(req.body?.video || "").slice(0, 300);
    const duration = String(req.body?.duration || "").trim().toUpperCase();
    const price = Number(req.body?.price);
    const prices = {v1:1000000,v10:1200000,v2:600000,v3:549999,v4:500000,v5:259000,v6:890999,v7:425000,v8:525000,v9:359999,a1:250000,a2:500000,a3:750000,a4:700000,a5:249000,a6:300000,a7:199000,a8:500000,t1:2700000,t2:2400000,t3:2700000,t4:2400000,t5:2700000,t6:2400000,t7:899999,t8:700000,t9:1000000,c1:500000,c2:250000,c3:300000,c4:246000,c5:159000,c6:200000,i1:10000000};
    const expectedTab = itemId.startsWith("v") ? "Vehicle" : itemId.startsWith("a") ? "Avatar Frame" : itemId.startsWith("t") ? "Theme" : itemId.startsWith("c") ? "Chat Bubble" : itemId === "i1" ? "ID" : "";
    const expectedDuration = itemId.startsWith("v") ? "5D" : itemId.startsWith("a") || itemId.startsWith("c") && itemId !== "c2" || itemId === "i1" ? "3D" : itemId === "c2" ? "2D" : itemId.startsWith("t") ? "30D" : "";
    if (!userId || !prices[itemId] || prices[itemId] !== price || tab !== expectedTab || duration !== expectedDuration || !name || !image) {
      return res.status(400).json({ error: "Invalid store item" });
    }

    purchaseUserId = userId;
    purchasePrice = price;
    const now = Date.now();
    const inventory = db.collection("storeInventory");
    const existing = await inventory.findOne({ userId, itemId, expiresAt: { $gt: now } });
    if (existing) return res.status(409).json({ error: "Item already owned", balance: await walletBalance(userId), item: existing });

    // A unique MongoDB _id lock makes simultaneous taps/retries for the same
    // user + item mutually exclusive, even across multiple backend instances.
    purchaseLockId = userId + ":" + itemId;
    try {
      await db.collection("storePurchaseLocks").insertOne({ _id: purchaseLockId, userId, itemId, createdAt: now });
    } catch (lockError) {
      if (lockError?.code === 11000) {
        return res.status(409).json({ error: "Purchase already processing", balance: await walletBalance(userId) });
      }
      throw lockError;
    }

    // Debit only the selected item's server-validated price. Wallet update is
    // conditional/atomic, so concurrent purchases cannot overspend the balance.
    debited = await debitWallet(userId, price);
    if (!debited) {
      return res.status(409).json({ error: "Insufficient balance", balance: await walletBalance(userId) });
    }

    const item = { userId, itemId, name, tab, image, video, duration, price, purchasedAt: now, expiresAt: now + Number(duration.slice(0, -1)) * 86400000, equipped: false };
    await inventory.updateOne(
      { userId, itemId },
      { $set: item },
      { upsert: true }
    );
    inventorySaved = true;
    await db.collection("walletTransactions").insertOne({ userId, type: "store_purchase", amount: -price, itemId, createdAt: now });
    debited = false;
    res.set("Cache-Control", "no-store");
    return res.json({ success: true, item, balance: await walletBalance(userId) });
  } catch (error) {
    // If inventory/transaction persistence fails after debit, restore the exact
    // amount before returning an error; never leave a paid item missing.
    if (debited && purchaseUserId && purchasePrice > 0) {
      if (inventorySaved) {
        try { await db.collection("storeInventory").deleteOne({ userId: purchaseUserId, itemId: String(req.body?.itemId || "").trim() }); }
        catch (inventoryRollbackError) { console.error("Store inventory rollback failed:", inventoryRollbackError.message); }
      }
      try { await creditWallet(purchaseUserId, purchasePrice); }
      catch (refundError) { console.error("Store purchase refund failed:", refundError.message); }
    }
    console.error("POST /api/store/purchase error:", error.message);
    return res.status(503).json({ error: "Store purchase failed" });
  } finally {
    if (purchaseLockId && db) {
      try { await db.collection("storePurchaseLocks").deleteOne({ _id: purchaseLockId }); }
      catch (lockCleanupError) { console.error("Store purchase lock cleanup failed:", lockCleanupError.message); }
    }
  }
});
app.post("/api/store/equip", async (req, res) => {
  try {
    const userId = String(req.body?.userId || "").trim();
    const itemId = String(req.body?.itemId || "").trim();
    const equipped = req.body?.equipped === true;
    if (!userId || !itemId) return res.status(400).json({ error: "userId and itemId required" });
    const inventory = db.collection("storeInventory");
    const item = await inventory.findOne({ userId, itemId, expiresAt: { $gt: Date.now() } });
    if (!item) return res.status(404).json({ error: "Owned item not found or expired" });
    await inventory.updateMany({ userId, tab: item.tab }, { $set: { equipped: false } });
    await inventory.updateOne({ userId, itemId }, { $set: { equipped } });
    res.json({ success: true, equipped });
  } catch (error) {
    console.error("POST /api/store/equip error:", error.message);
    res.status(503).json({ error: "Could not update equipped item" });
  }
});

app.get("/api/lucky-bag/wallet/:userId", async (req, res) => {
  try {
    const userId = String(req.params.userId || "").trim();
    if (!userId) return res.status(400).json({ error: "userId required" });
    // Return the Mine > Wallet page's canonical GitHub storage balance.
    const user = await ensureWalletUser(userId);
    const balance = Math.max(0, Number(user?.coins ?? 0));
    const diamonds = Math.max(0, Number(user?.diamonds ?? 0));
    res.set("Cache-Control", "no-store");
    res.json({ userId, balance, diamonds });
  } catch (err) {
    res.status(503).json({ error: "Lucky Bag wallet unavailable" });
  }
});

const dragonBattleWalletLocks = new Map();
app.post("/api/wallet/dragon-battle", async (req, res) => {
  const userId = String(req.body?.userId || "").trim();
  const transactionId = String(req.body?.transactionId || "").trim();
  const action = String(req.body?.action || "");
  const amount = Number(req.body?.amount);
  if (!userId || userId.length > 256 || !transactionId || transactionId.length > 120 ||
      !["bet", "win"].includes(action) || !Number.isSafeInteger(amount) || amount <= 0) {
    return res.status(400).json({ success: false, error: "Invalid Dragon Battle wallet transaction" });
  }
  if (!db) return res.status(503).json({ success: false, error: "Wallet service unavailable" });

  const lockKey = `${userId}:dragon-battle:${transactionId}`;
  const previous = dragonBattleWalletLocks.get(lockKey) || Promise.resolve();
  const operation = previous.catch(() => {}).then(async () => {
    const user = await ensureWalletUser(userId);
    if (!user) throw new Error("Wallet user not found");
    const debitField = "dragonBattleDebits";
    const creditField = "dragonBattleCredits";
    const appliedField = action === "bet" ? debitField : creditField;
    const alreadyApplied = Array.isArray(user[appliedField]) && user[appliedField].includes(transactionId);
    if (!alreadyApplied) {
      const update = action === "bet"
        ? await db.collection("users").updateOne(
            { _id: user._id, coins: { $gte: amount }, [debitField]: { $ne: transactionId } },
            { $inc: { coins: -amount }, $addToSet: { [debitField]: transactionId }, $set: { walletUpdatedAt: Date.now() } }
          )
        : await db.collection("users").updateOne(
            { _id: user._id, [creditField]: { $ne: transactionId } },
            { $inc: { coins: amount }, $addToSet: { [creditField]: transactionId }, $set: { walletUpdatedAt: Date.now() } }
          );
      if (!update.modifiedCount) {
        const latest = await db.collection("users").findOne({ _id: user._id });
        if (!(Array.isArray(latest?.[appliedField]) && latest[appliedField].includes(transactionId))) {
          const error = new Error(action === "bet" ? "Insufficient wallet balance" : "Wallet update failed");
          error.statusCode = action === "bet" ? 409 : 503;
          throw error;
        }
      }
    }
    const latest = await db.collection("users").findOne({ _id: user._id });
    const balance = Math.max(0, Number(latest?.coins ?? 0));
    const transactions = db.collection("walletTransactions");
    const historyId = `dragon_battle:${transactionId}`;
    if (!(await transactions.findOne({ _id: historyId }))) {
      await transactions.insertOne({
        _id: historyId, userId, game: "dragon_battle",
        type: action === "bet" ? "dragon_battle_bet" : "dragon_battle_win",
        amount: action === "bet" ? -amount : amount,
        transactionId, createdAt: Date.now()
      });
    }
    return { success: true, userId, balance, transactionId };
  });
  dragonBattleWalletLocks.set(lockKey, operation);
  try {
    const result = await operation;
    res.set("Cache-Control", "no-store");
    return res.json(result);
  } catch (error) {
    return res.status(error.statusCode || 503).json({ success: false, error: error.message || "Dragon Battle wallet update failed" });
  } finally {
    if (dragonBattleWalletLocks.get(lockKey) === operation) dragonBattleWalletLocks.delete(lockKey);
  }
});

app.get("/api/seller/user/:accountId", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "User service unavailable" });
    const accountId = String(req.params.accountId || "").trim();
    if (!/^\d{4,20}$/.test(accountId)) return res.status(400).json({ error: "Enter a valid user ID" });
    const user = await db.collection("users").findOne({ $or: [
      { accountId }, { accountNumber: accountId }, { "Account Number": accountId },
      { "Account ID": accountId }, { displayAccountNumber: accountId },
      { displayUserNumber: accountId },
      ...(Number.isSafeInteger(Number(accountId)) ? [{ accountId: Number(accountId) }, { accountNumber: Number(accountId) }, { "Account ID": Number(accountId) }, { displayAccountNumber: Number(accountId) }, { displayUserNumber: Number(accountId) }] : [])
    ] });
    if (!user) return res.status(404).json({ error: "User not found" });
    const uid = String(user.uid || user.id || user.appLongId || user._id || "");
    const name = user.name || user.displayName || user.userName || user.profile?.name || user.profile?.displayName || user.userData?.name || "User";
    const avatar = [user.image, user.dp, user.photo, user.photoURL, user.photoUrl, user.avatar, user.avatarUrl, user.profileImage, user.profileImageUrl, user.profile_image, user.imageUrl, user.picture, user.profile?.image, user.profile?.avatar, user.profile?.photo, user.userData?.image, user.userData?.avatar].find(value => typeof value === "string" && value.trim() && value !== "null" && value !== "undefined") || "";
    res.set("Cache-Control", "no-store");
    return res.json({ user: { uid, accountId: String(user.accountId || user.accountNumber || user.displayUserNumber || accountId), name, avatar, idImage: user.idImage || user.idCardImage || user.accountIdImage || "" } });
  } catch (error) {
    console.error("GET /api/seller/user error:", error.message);
    return res.status(503).json({ error: "Could not search user" });
  }
});

app.post("/api/seller/transfer", async (req, res) => {
  let debited = false;
  let sender = null;
  let recipient = null;
  const transferId = String(req.body?.transferId || "").trim();
  try {
    if (!db) return res.status(503).json({ error: "Wallet service unavailable" });
    const masterWallet = req.body?.masterWallet === true;
    const senderId = String(req.body?.senderId || "").trim();
    const recipientAccountId = String(req.body?.recipientAccountId || "").trim();
    const amount = Number(req.body?.amount);
    if ((!masterWallet && !senderId) || !/^\d{4,20}$/.test(recipientAccountId) || !Number.isSafeInteger(amount) || amount <= 0 || !transferId || transferId.length > 100) {
      return res.status(400).json({ error: "Valid user ID and coin amount are required" });
    }
    // Master Wallet history is browser IndexedDB only. MongoDB stores no
    // Master Wallet transaction document; the recipient's existing users document
    // is the sole balance record and carries an in-document idempotency key.
    const transfers = masterWallet ? null : db.collection("sellerCoinTransfers");
    if (!masterWallet) {
      const prior = await transfers.findOne({ _id: transferId });
      if (prior?.status === "completed") return res.json({ success: true, transfer: prior, duplicate: true });
      if (prior) return res.status(409).json({ error: "This transfer is already being processed" });
    }

    if (!masterWallet) sender = await ensureWalletUser(senderId);
    recipient = await db.collection("users").findOne({ $or: [
      { accountId: recipientAccountId }, { accountNumber: recipientAccountId },
      { "Account Number": recipientAccountId }, { "Account ID": recipientAccountId },
      { displayAccountNumber: recipientAccountId }, { displayUserNumber: recipientAccountId },
      ...(Number.isSafeInteger(Number(recipientAccountId)) ? [{ accountId: Number(recipientAccountId) }, { accountNumber: Number(recipientAccountId) }, { "Account ID": Number(recipientAccountId) }, { displayAccountNumber: Number(recipientAccountId) }, { displayUserNumber: Number(recipientAccountId) }] : [])
    ] });
    if (!recipient) return res.status(404).json({ error: "User not found" });
    if (!masterWallet && String(recipient._id) === String(sender._id)) return res.status(400).json({ error: "You cannot transfer coins to yourself" });

    // The recipient wallet must use the same numeric canonical users.coins field
    // as every other wallet operation. Older accounts may still store coins as text.
    if (recipient.coins == null || typeof recipient.coins !== "number" || !Number.isFinite(recipient.coins)) {
      const parsedCoins = Number(recipient.coins);
      const legacy = await db.collection("luckyBagWallets").findOne({
        userId: String(recipient.uid || recipient.id || recipient.appLongId || recipient.accountId || recipientAccountId)
      });
      const initialCoins = recipient.coins != null && Number.isFinite(parsedCoins)
        ? Math.max(0, Math.floor(parsedCoins))
        : Math.max(Number(recipient.balance || 0), Number(legacy?.balance || 0), 0);
      await db.collection("users").updateOne({ _id: recipient._id }, { $set: { coins: initialCoins } });
      recipient.coins = initialCoins;
    }

    const now = Date.now();
    const senderName = masterWallet ? "Zyora official Team" : (sender.name || sender.displayName || sender.userName || "User");
    const senderAvatar = masterWallet ? "/file_00000000a66881f8aa9e15d2fe2b9a0c.png" : (sender.image || sender.dp || sender.photoURL || sender.avatar || "");
    const recipientName = recipient.name || recipient.displayName || recipient.userName || "User";
    const recipientAvatar = recipient.image || recipient.dp || recipient.photoURL || recipient.avatar || "";
    const record = {
      _id: transferId, transferId, status: "pending",
      senderId: masterWallet ? "hurry_system_official" : String(sender.uid || sender.id || senderId),
      senderAccountId: masterWallet ? "hurry_system_official" : String(sender.accountId || sender.accountNumber || ""),
      senderName, senderAvatar,
      recipientId: String(recipient.uid || recipient.id || recipient.appLongId || recipient._id),
      recipientAccountId, recipientName, recipientAvatar,
      amount, createdAt: now, updatedAt: now
    };
    if (!masterWallet) await transfers.insertOne(record);

    if (!masterWallet) {
      const debit = await db.collection("users").updateOne(
        { _id: sender._id, coins: { $gte: amount } },
        { $inc: { coins: -amount }, $set: { walletUpdatedAt: now } }
      );
      if (!debit.modifiedCount) {
        await transfers.updateOne({ _id: transferId }, { $set: { status: "failed", failure: "insufficient_balance", updatedAt: Date.now() } });
        return res.status(409).json({ error: "Insufficient balance" });
      }
      debited = true;
    }

    try {
      const credit = masterWallet
        ? await db.collection("users").updateOne(
            { _id: recipient._id, masterWalletCreditIds: { $ne: transferId } },
            {
              $inc: { coins: amount },
              $addToSet: { masterWalletCreditIds: transferId },
              $set: { walletUpdatedAt: Date.now() }
            }
          )
        : await db.collection("users").updateOne(
            { _id: recipient._id },
            { $inc: { coins: amount }, $set: { walletUpdatedAt: Date.now() } }
          );
      if (!credit.modifiedCount) {
        if (masterWallet) {
          const alreadyCredited = await db.collection("users").findOne(
            { _id: recipient._id, masterWalletCreditIds: transferId },
            { projection: { coins: 1 } }
          );
          if (alreadyCredited) {
            return res.json({
              success: true,
              duplicate: true,
              balance: Number(alreadyCredited.coins || 0),
              transfer: { ...record, status: "completed", completedAt: now }
            });
          }
        }
        throw new Error("Recipient wallet could not be updated");
      }
    } catch (creditError) {
      if (debited && sender) {
        await db.collection("users").updateOne({ _id: sender._id }, { $inc: { coins: amount }, $set: { walletUpdatedAt: Date.now() } });
        debited = false;
      }
      if (!masterWallet) await transfers.updateOne({ _id: transferId }, { $set: { status: "failed", failure: "recipient_credit_failed", updatedAt: Date.now() } });
      throw creditError;
    }

    const completedAt = Date.now();
    if (!masterWallet) await transfers.updateOne({ _id: transferId }, { $set: { status: "completed", completedAt, updatedAt: completedAt } });

    // Notify the credited account through the same Zyora System private-message
    // path used by Official Notifications. The native recipient stores it in index.db.
    // Do not write this notification to MongoDB private-message history.
    try {
      const systemMessage = {
        id: "seller_recharge_" + transferId,
        senderId: "hurry_system_official",
        senderAccountId: "hurry_system_official",
        receiverId: String(recipient.uid || recipient.id || recipient.appLongId || recipient._id),
        receiverAccountId: String(recipient.accountId || recipient.accountNumber || recipientAccountId),
        senderName: "Zyora System",
        senderPhoto: "/file_00000000a66881f8aa9e15d2fe2b9a0c.png",
        receiverName: recipientName,
        receiverPhoto: recipientAvatar || "/default-avatar.png",
        text: masterWallet
          ? "You receive\nCoins: " + amount.toLocaleString("en-US") + "\nFrom Zyora official Team"
          : "🎉 Successful Offline Recharge\nCoins: " + amount.toLocaleString("en-US") + "\nFrom Seller: " + senderName,
        type: "message",
        timestamp: completedAt,
        isOfficialPrivateMessage: true
      };
      const targetRooms = [...new Set([systemMessage.receiverId, systemMessage.receiverAccountId].filter(Boolean))]
        .map((id) => "user:" + id);
      const connectedRecipients = await io.in(targetRooms).fetchSockets();
      if (connectedRecipients.length) {
        io.to(targetRooms).emit("private_message", systemMessage);
      } else if (redis) {
        const queueKey = "private_messages:pending:" + systemMessage.receiverAccountId;
        await redis.rpush(queueKey, JSON.stringify(systemMessage));
        await redis.expire(queueKey, 60 * 60 * 24 * 7);
      }
    } catch (notificationError) {
      // Wallet transfer is already complete; a notification transport issue must
      // never reverse or report failure for a successful coin transfer.
      console.error(masterWallet ? "Master Wallet notification delivery failed:" : "Seller recharge notification delivery failed:", notificationError.message);
    }

    if (masterWallet) {
      const updatedRecipient = await db.collection("users").findOne({ _id: recipient._id }, { projection: { coins: 1 } });
      return res.json({ success: true, balance: Number(updatedRecipient?.coins || 0), transfer: { ...record, status: "completed", completedAt } });
    }
    const updatedSender = await db.collection("users").findOne({ _id: sender._id });
    return res.json({ success: true, balance: Math.max(0, Number(updatedSender?.coins ?? 0)), transfer: { ...record, status: "completed", completedAt } });
  } catch (error) {
    if (debited && sender && recipient) {
      try { await db.collection("users").updateOne({ _id: sender._id }, { $inc: { coins: Number(req.body?.amount) }, $set: { walletUpdatedAt: Date.now() } }); } catch (_) {}
    }
    console.error("POST /api/seller/transfer error:", error.message);
    return res.status(503).json({ error: error.message || "Coin transfer failed" });
  }
});

// Owner Master Wallet: credit a user's canonical wallet once, then notify through Zyora System.

app.get("/api/seller/transfers", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "Transfer history unavailable" });
    const senderId = String(req.query.senderId || "").trim();
    if (!senderId) return res.status(400).json({ error: "senderId required" });
    const rows = await db.collection("sellerCoinTransfers").find({ senderId, status: "completed" }).sort({ createdAt: -1 }).limit(100).toArray();
    res.set("Cache-Control", "no-store");
    return res.json({ transfers: rows });
  } catch (error) {
    console.error("GET /api/seller/transfers error:", error.message);
    return res.status(503).json({ error: "Could not load transfer history" });
  }
});

app.post("/api/wallet/gift-debit", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "Wallet unavailable" });
    const userId = String(req.body?.userId || "").trim();
    const amount = Number(req.body?.amount);
    if (!userId || !Number.isSafeInteger(amount) || amount <= 0 || amount > 1000000000) {
      return res.status(400).json({ error: "Invalid gift debit" });
    }
    const debited = await debitWallet(userId, amount);
    if (!debited) return res.status(409).json({ success: false, error: "Insufficient coins", balance: await walletBalance(userId) });
    await db.collection("walletTransactions").insertOne({ userId, type: "chat_gift_send", amount: -amount, createdAt: Date.now() });
    return res.json({ success: true, balance: await walletBalance(userId) });
  } catch (error) {
    console.error("POST /api/wallet/gift-debit error:", error.message);
    return res.status(503).json({ error: "Gift payment failed" });
  }
});

app.post("/api/wallet/exchange", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "GitHub storage is not connected" });
    const userId = String(req.body?.userId || "").trim();
    const diamonds = Number(req.body?.diamonds);
    if (!userId || !Number.isSafeInteger(diamonds) || diamonds <= 0) {
      return res.status(400).json({ error: "Valid userId and diamonds are required" });
    }
    const coins = Math.floor(diamonds * 33 / 100);
    if (coins <= 0) return res.status(400).json({ error: "Exchange amount is too small" });
    await ensureWalletUser(userId);
    const result = await db.collection("users").updateOne(
      { ...walletUserQuery(userId), diamonds: { $gte: diamonds } },
      { $inc: { diamonds: -diamonds, coins }, $set: { walletUpdatedAt: Date.now() } }
    );
    if (!result.modifiedCount) {
      const user = await ensureWalletUser(userId);
      return res.status(409).json({
        error: "Insufficient diamonds",
        balance: Math.max(0, Number(user?.coins ?? 0)),
        diamonds: Math.max(0, Number(user?.diamonds ?? 0))
      });
    }
    const user = await ensureWalletUser(userId);
    await db.collection("walletTransactions").insertOne({
      userId, type: "diamond_exchange", amount: coins, diamonds: -diamonds, createdAt: Date.now()
    });
    return res.json({
      success: true,
      balance: Math.max(0, Number(user?.coins ?? 0)),
      diamonds: Math.max(0, Number(user?.diamonds ?? 0))
    });
  } catch (error) {
    console.error("POST /api/wallet/exchange error:", error.message);
    return res.status(503).json({ error: "Wallet exchange unavailable" });
  }
});

app.post("/api/lucky-bag/send", async (req, res) => {
  try {
    const senderId = String(req.body?.senderId || "").trim();
    const senderName = String(req.body?.senderName || "User").slice(0, 80);
    const senderImage = String(req.body?.senderImage || "").slice(0, 1000);
    const roomId = String(req.body?.roomId || "").trim();
    const roomName = String(req.body?.roomName || "Room").trim().slice(0, 100);
    const amount = Number(req.body?.amount);
    const recipients = Number(req.body?.recipients);
    const bagId = String(req.body?.bagId || require("crypto").randomUUID());
    if (!redis) return res.status(503).json({ error: "Lucky Bag realtime service is unavailable" });
    if (!senderId || !roomId || !Number.isSafeInteger(amount) || amount <= 0 ||
        ![10000,100000,200000,500000,1000000,1500000,2000000].includes(amount) ||
        ![5,10,30,50].includes(recipients)) {
      return res.status(400).json({ error: "Invalid Lucky Bag details" });
    }
    const debit = await debitWallet(senderId, amount);
    if (!debit) return res.status(409).json({ error: "Insufficient coins", balance: await walletBalance(senderId) });
    const now = Date.now();
    const bag = { bagId, senderId, senderName, senderImage, roomId, roomName, amount, recipients, claimedCount: 0, claimedTotal: 0, claims: [], status: "open", createdAt: now, expiresAt: now + 5 * 60 * 1000 };
    await saveLuckyBag(bag);
    publishLuckyBagTransaction({ id: `luckybag_send:${bagId}`, userId: senderId, type: "lucky_bag_send", amount: -amount, bagId, createdAt: now });
    io.emit("lucky_bag_banner", { bagId, senderId, senderName, senderImage, roomId, roomName, amount, recipients, expiresAt: bag.expiresAt });
    scheduleLuckyBagRefund(bag);
    return res.json({ success: true, bagId, balance: await walletBalance(senderId), expiresAt: bag.expiresAt });
  } catch (err) {
    console.error("POST /api/lucky-bag/send error:", err.message);
    return res.status(503).json({ error: "Could not send Lucky Bag" });
  }
});
app.post("/api/lucky-bag/claim", async (req, res) => {
  try {
    const bagId = String(req.body?.bagId || "").trim();
    const userId = String(req.body?.userId || "").trim();
    if (!bagId || !userId) return res.status(400).json({ error: "bagId and userId required" });
    return await withLuckyBagLock(bagId, async () => {
      const bag = await getLuckyBag(bagId);
      if (!bag) return res.status(404).json({ error: "Lucky Bag not found" });
      const prior = (bag.claims || []).find(claim => claim.userId === userId);
      if (prior) {
        const accountId = String(req.body?.accountId || prior.accountId || "").trim();
        if (accountId) prior.accountId = accountId;
        const identityConditions = [
          { uid: userId }, { firebaseUid: userId }, { firebaseUID: userId },
          { firebaseUserId: userId }, { authUid: userId }, { id: userId },
          { appLongId: userId }, { userId: userId }, { accountId: userId },
          { accountNumber: userId }, { displayUserNumber: userId }, { displayAccountNumber: userId }
        ];
        if (accountId && accountId !== userId) {
          identityConditions.push(
            { accountId }, { accountNumber: accountId }, { displayUserNumber: accountId },
            { displayAccountNumber: accountId }, { "Account Number": accountId }, { "Account ID": accountId }
          );
          if (/^\d+$/.test(accountId) && Number.isSafeInteger(Number(accountId))) {
            identityConditions.push({ accountId: Number(accountId) }, { accountNumber: Number(accountId) });
          }
        }
        const profile = db ? await db.collection("users").findOne({ $or: identityConditions }) : null;
        const resolvedName = [
          profile?.name, profile?.displayName, profile?.userName, profile?.nickname,
          profile?.username, profile?.fullName, profile?.profile?.name,
          profile?.profile?.displayName, profile?.userData?.name
        ].map(value => String(value || "").trim())
          .find(value => value && !["user", "null", "undefined", userId.toLowerCase()].includes(value.toLowerCase()));
        const resolvedImage = [
          profile?.image, profile?.dp, profile?.photo, profile?.photoURL, profile?.photoUrl,
          profile?.avatar, profile?.avatarUrl, profile?.profileImage, profile?.profileImageUrl,
          profile?.profile_image, profile?.imageUrl, profile?.picture,
          profile?.profile?.image, profile?.profile?.avatar, profile?.profile?.photo,
          profile?.userData?.image, profile?.userData?.avatar
        ].map(value => String(value || "").trim())
          .find(value => value && !["null", "undefined", "/default-avatar.png", "default-avatar.png"].includes(value.toLowerCase()));
        if (resolvedName) prior.userName = resolvedName;
        if (resolvedImage) prior.userImage = resolvedImage;
        await saveLuckyBag(bag);
        return res.json({ success: true, pending: prior.status !== "confirmed", alreadyClaimed: true,
          alreadyConfirmed: prior.status === "confirmed", amount: Number(prior.amount || 0),
          claimedCount: bag.claimedCount, claimedTotal: bag.claimedTotal, recipients: bag.recipients });
      }
      if (bag.status !== "open" || Date.now() >= bag.expiresAt) {
        if (bag.status === "open" && bag.claimedCount === 0) await refundLuckyBag(bagId);
        return res.status(410).json({ error: "Lucky Bag expired or closed" });
      }
      if (bag.claimedCount >= bag.recipients) return res.status(409).json({ error: "Lucky Bag is empty" });
      const slotsLeft = bag.recipients - bag.claimedCount;
      const coinsLeft = bag.amount - bag.claimedTotal;
      const share = slotsLeft <= 1 ? coinsLeft : Math.max(1, Math.floor(Math.random() * Math.max(2, Math.floor(coinsLeft / slotsLeft) * 2)));
      const amount = Math.min(coinsLeft, share);
      bag.claimedCount += 1;
      bag.claimedTotal += amount;
      // Resolve the claimant from the canonical MongoDB profile. The native
      // room cache can still be loading when the user taps Open, so client
      // supplied "User" / blank avatar must never overwrite the real profile.
      const accountId = String(req.body?.accountId || "").trim();
      const identityConditions = [
        { uid: userId }, { firebaseUid: userId }, { firebaseUID: userId },
        { firebaseUserId: userId }, { authUid: userId }, { id: userId },
        { appLongId: userId }, { userId: userId },
        { accountId: userId }, { accountNumber: userId },
        { displayUserNumber: userId }, { displayAccountNumber: userId }
      ];
      if (accountId && accountId !== userId) {
        identityConditions.push(
          { accountId }, { accountNumber: accountId }, { displayUserNumber: accountId },
          { displayAccountNumber: accountId }, { "Account Number": accountId }, { "Account ID": accountId }
        );
        if (/^\d+$/.test(accountId) && Number.isSafeInteger(Number(accountId))) {
          identityConditions.push({ accountId: Number(accountId) }, { accountNumber: Number(accountId) });
        }
      }
      const profile = db ? await db.collection("users").findOne({ $or: identityConditions }) : null;
      const userName = String(
        profile?.name || profile?.displayName || profile?.userName ||
        profile?.profile?.name || profile?.profile?.displayName ||
        profile?.nickname || profile?.username || profile?.fullName ||
        profile?.profile?.username || profile?.userData?.name ||
        req.body?.userName || "User"
      ).trim().slice(0, 80) || "User";
      const userImage = String(
        profile?.image || profile?.dp || profile?.photo || profile?.photoURL || profile?.photoUrl ||
        profile?.avatar || profile?.avatarUrl || profile?.profileImage || profile?.profileImageUrl ||
        profile?.profile_image || profile?.imageUrl || profile?.picture ||
        profile?.profile?.image || profile?.profile?.avatar || profile?.profile?.photo ||
        profile?.userData?.image || profile?.userData?.avatar ||
        req.body?.userImage || ""
      ).slice(0, 1000);
      const claimedAt = Date.now();
      bag.claims.push({ userId, accountId, userName, userImage, amount, status: "pending_confirmation", claimedAt });
      if (bag.claimedCount >= bag.recipients) {
        bag.status = "claimed";
        bag.completedAt = Date.now();
        const timer = luckyBagTimers.get(bagId);
        if (timer) clearTimeout(timer);
        luckyBagTimers.delete(bagId);
      }
      await saveLuckyBag(bag);
      io.emit("lucky_bag_claim_reserved", { bagId, roomId: bag.roomId, senderId: bag.senderId, userId, userName, userImage,
        amount, claimedAt, claimedCount: bag.claimedCount, recipients: bag.recipients,
        claimedTotal: bag.claimedTotal, bagAmount: bag.amount });
      return res.json({ success: true, pending: true, amount, balance: await walletBalance(userId),
        claimedCount: bag.claimedCount, recipients: bag.recipients });
    });
  } catch (err) {
    console.error("POST /api/lucky-bag/claim error:", err.message);
    return res.status(503).json({ error: "Could not open Lucky Bag" });
  }
});
app.post("/api/lucky-bag/confirm", async (req, res) => {
  try {
    const bagId = String(req.body?.bagId || "").trim();
    const userId = String(req.body?.userId || "").trim();
    if (!bagId || !userId) return res.status(400).json({ error: "bagId and userId required" });
    const bag = await getLuckyBag(bagId);
    if (!bag) return res.status(404).json({ error: "Lucky Bag not found" });
    const claim = (bag.claims || []).find((entry) => entry.userId === userId);
    if (!claim) return res.status(409).json({ error: "Open the Lucky Bag before confirming" });
    const amount = Number(claim.amount);
    if (!Number.isSafeInteger(amount) || amount <= 0) return res.status(409).json({ error: "Invalid Lucky Bag reward" });
    const creditedNow = await creditWalletOnce(userId, amount, `luckybag:${bagId}:${userId}`);
    claim.status = "confirmed";
    claim.confirmedAt = Date.now();
    await saveLuckyBag(bag);
    if (creditedNow) {
      publishLuckyBagTransaction({ id: `luckybag_claim:${bagId}:${userId}`, userId, type: "lucky_bag_claim", amount, bagId, createdAt: Date.now() });
      io.emit("lucky_bag_claimed", { bagId, userId, amount, claimedCount: bag.claimedCount || 1, recipients: bag.recipients });
    }
    const balance = await walletBalance(userId);
    io.emit("wallet_balance_updated", { userId, balance, reason: "lucky_bag_confirm", bagId });
    return res.json({ success: true, alreadyConfirmed: !creditedNow, amount, balance });
  } catch (err) {
    console.error("POST /api/lucky-bag/confirm error:", err.message);
    return res.status(503).json({ error: "Could not confirm Lucky Bag reward" });
  }
});
async function resolveLuckyBagClaimDisplay(claim) {
  const userId = String(claim?.userId || "").trim();
  const accountId = String(claim?.accountId || "").trim();
  const identityConditions = [
    { uid: userId }, { firebaseUid: userId }, { firebaseUID: userId },
    { firebaseUserId: userId }, { authUid: userId }, { id: userId },
    { appLongId: userId }, { userId: userId },
    { accountId: userId }, { accountNumber: userId },
    { displayUserNumber: userId }, { displayAccountNumber: userId }
  ];
  if (accountId && accountId !== userId) {
    identityConditions.push(
      { accountId }, { accountNumber: accountId }, { displayUserNumber: accountId },
      { displayAccountNumber: accountId }, { "Account Number": accountId }, { "Account ID": accountId }
    );
    if (/^\d+$/.test(accountId) && Number.isSafeInteger(Number(accountId))) {
      identityConditions.push({ accountId: Number(accountId) }, { accountNumber: Number(accountId) });
    }
  }
  const profile = db && userId ? await db.collection("users").findOne({ $or: identityConditions }) : null;
  const profileName = [
    profile?.name, profile?.displayName, profile?.userName, profile?.username,
    profile?.nickname, profile?.fullName, profile?.profile?.name,
    profile?.profile?.displayName, profile?.userData?.name
  ].map(value => String(value || "").trim())
    .find(value => value && !["user", "null", "undefined", userId].includes(value.toLowerCase()));
  const profileImage = [
    profile?.image, profile?.dp, profile?.photo, profile?.photoURL, profile?.photoUrl,
    profile?.avatar, profile?.avatarUrl, profile?.profileImage, profile?.profileImageUrl,
    profile?.profile_image, profile?.imageUrl, profile?.picture,
    profile?.profile?.image, profile?.profile?.avatar, profile?.profile?.photo,
    profile?.userData?.image, profile?.userData?.avatar
  ].map(value => String(value || "").trim())
    .find(value => value && !["null", "undefined"].includes(value.toLowerCase()));
  const storedName = String(claim?.userName || "").trim();
  const validStoredName = storedName && !["user", "null", "undefined", userId].includes(storedName.toLowerCase());
  return {
    userId,
    accountId,
    userName: profileName || (validStoredName ? storedName : "User"),
    userImage: profileImage || String(claim?.userImage || "").trim(),
    amount: Number(claim?.amount || 0),
    status: claim?.status,
    claimedAt: claim?.claimedAt
  };
}

app.get("/api/lucky-bag/room/:roomId", async (req, res) => {
  try {
    const roomId = String(req.params.roomId || "");
    const ids = redis ? await redis.smembers(`zyora:luckybag:room:${roomId}`) : [];
    const keys = new Set([...liveLuckyBags.keys(), ...(ids || []).map(String)]);
    const bags = await Promise.all([...keys].map(key => getLuckyBag(key)));
    const bag = bags.filter(item => item && item.roomId === roomId && ["open", "claimed"].includes(item.status) && item.expiresAt > Date.now())
      .sort((a, b) => b.createdAt - a.createdAt)[0];
    if (!bag) return res.json({ bag: null });
    const claims = await Promise.all((bag.claims || []).map(resolveLuckyBagClaimDisplay));
    return res.json({ bag: {
      bagId: bag.bagId, senderId: bag.senderId, senderName: bag.senderName, senderImage: bag.senderImage,
      roomId: bag.roomId, roomName: bag.roomName, amount: bag.amount, recipients: bag.recipients,
      claimedCount: bag.claimedCount, claimedTotal: bag.claimedTotal, status: bag.status,
      expiresAt: bag.expiresAt, claims
    } });
  } catch (err) {
    console.error("GET Lucky Bag room failed:", err.message);
    return res.status(503).json({ error: "Lucky Bag unavailable" });
  }
});
app.get("/api/lucky-bag/:bagId", async (req, res) => {
  try {
    const bag = await getLuckyBag(String(req.params.bagId));
    if (!bag) return res.status(404).json({ error: "Lucky Bag not found" });
    const claims = await Promise.all((bag.claims || []).map(resolveLuckyBagClaimDisplay));
    return res.json({ bagId: bag.bagId, senderId: bag.senderId, senderName: bag.senderName, senderImage: bag.senderImage, roomId: bag.roomId, roomName: bag.roomName, amount: bag.amount, recipients: bag.recipients, claimedCount: bag.claimedCount, claimedTotal: bag.claimedTotal, status: bag.status, expiresAt: bag.expiresAt, claims });
  } catch (err) {
    return res.status(503).json({ error: "Lucky Bag unavailable" });
  }
});

app.get("/health/redis", async (_req, res) => {
  const health = await checkRedisConnection();
  return res.status(health.connected ? 200 : 503).json({
    service: "redis",
    configured: health.configured,
    connected: health.connected,
  });
});

app.get("/", (_req, res) => {
  res.json({
    status: "ok",
    service: "Hurry Backend",
    socket: "ready",
    database: db
      ? "GitHub storage-connected"
      : "GitHub storage-connecting",
    onlineUsers: onlineUsers.size,
    activeRooms: roomUsers.size,
  });
});



// Room Cup contribution ledger. Gift sends write one idempotent record per transfer;
// this endpoint builds the daily/weekly ranking from those durable records.
function roomCupPeriodStart(period, now = Date.now()) {
  const IST_OFFSET_MS = 330 * 60 * 1000;
  const ist = new Date(now + IST_OFFSET_MS);
  const midnightUtc = Date.UTC(ist.getUTCFullYear(), ist.getUTCMonth(), ist.getUTCDate()) - IST_OFFSET_MS;
  if (period !== "weekly") return midnightUtc;
  const mondayOffset = (ist.getUTCDay() + 6) % 7;
  return midnightUtc - mondayOffset * 24 * 60 * 60 * 1000;
}
function roomCupProfileValue(profile, keys, fallback = "") {
  for (const key of keys) {
    const value = String(key.split(".").reduce((node, part) => node?.[part], profile) || "").trim();
    if (value && value !== "null" && value !== "undefined") return value;
  }
  return fallback;
}
app.get("/api/rooms/:roomId/contributions", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "Room Cup storage unavailable", leaderboard: [], currentUser: null, totalRoomCoins: 0 });
    const roomId = String(req.params.roomId || "").trim().slice(0, 160);
    const period = String(req.query.period || "daily").toLowerCase();
    const requestedUserId = String(req.query.userId || "").trim().slice(0, 160);
    if (!roomId || !["daily", "weekly"].includes(period)) {
      return res.status(400).json({ error: "Invalid room or contribution period." });
    }
    const now = Date.now();
    const start = roomCupPeriodStart(period, now);
    const records = await db.collection("room_gift_contributions")
      .find({ roomId, timestamp: { $gte: start, $lte: now } })
      .toArray();
    const grouped = new Map();
    let totalRoomCoins = 0;
    for (const record of records) {
      const senderId = String(record.senderId || "").trim();
      if (!senderId) continue;
      const amount = Math.max(0, Number(record.amount) || 0);
      const count = Math.max(0, Number(record.count) || 0);
      totalRoomCoins += amount;
      const current = grouped.get(senderId) || {
        userId: senderId, name: String(record.senderName || "User"),
        image: String(record.senderImage || ""), coins: 0, giftCount: 0,
        gender: String(record.gender || ""), level: Math.max(1, Number(record.level) || 1),
        aliases: new Set([senderId])
      };
      current.coins += amount;
      current.giftCount += count;
      for (const alias of Array.isArray(record.senderAliases) ? record.senderAliases : []) {
        const value = String(alias || "").trim();
        if (value) current.aliases.add(value);
      }
      if (record.senderName && current.name === "User") current.name = String(record.senderName);
      if (record.senderImage && (!current.image || current.image.endsWith("/default-avatar.png"))) current.image = String(record.senderImage);
      if (record.gender) current.gender = String(record.gender);
      if (Number(record.level) > 0) current.level = Number(record.level);
      grouped.set(senderId, current);
    }
    const entries = [...grouped.values()];
    const identities = [...new Set(entries.flatMap(entry => [...entry.aliases]))];
    const profiles = identities.length
      ? await db.collection("users").find({
          $or: [
            { uid: { $in: identities } }, { id: { $in: identities } },
            { userId: { $in: identities } }, { appLongId: { $in: identities } },
            { accountId: { $in: identities } }, { accountNumber: { $in: identities } },
            { displayAccountNumber: { $in: identities } }, { displayUserNumber: { $in: identities } }
          ]
        }).toArray()
      : [];
    const profileByAlias = new Map();
    for (const profile of profiles) {
      const aliases = [profile.uid, profile.id, profile.userId, profile.appLongId, profile.accountId,
        profile.accountNumber, profile.displayAccountNumber, profile.displayUserNumber]
        .map(value => String(value || "").trim()).filter(Boolean);
      for (const alias of aliases) profileByAlias.set(alias, profile);
    }
    const publicEntries = entries.map(entry => {
      const profile = [...entry.aliases].map(alias => profileByAlias.get(alias)).find(Boolean);
      const name = roomCupProfileValue(profile, ["name", "displayName", "userName", "nickname", "profile.name"], entry.name || "User");
      const image = roomCupProfileValue(profile, ["image", "avatar", "photoURL", "photo", "profileImageUrl", "dp", "profile.image"], entry.image || "");
      const gender = roomCupProfileValue(profile, ["gender", "sex", "profile.gender"], entry.gender);
      const level = Math.max(1, Math.min(100, Number(profile?.level ?? profile?.userLevel ?? entry.level) || 1));
      return { userId: entry.userId, name, image, coins: entry.coins, giftCount: entry.giftCount, count: entry.giftCount, gender, level, aliases: [...entry.aliases] };
    }).sort((a, b) => b.coins - a.coins || b.giftCount - a.giftCount || a.userId.localeCompare(b.userId));
    publicEntries.forEach((entry, index) => { entry.rank = index + 1; });
    const currentUser = requestedUserId
      ? publicEntries.find(entry => entry.aliases.includes(requestedUserId)) || null
      : null;
    const leaderboard = publicEntries.slice(0, 100).map(({ aliases, ...entry }) => entry);
    const publicCurrentUser = currentUser ? (({ aliases, ...entry }) => entry)(currentUser) : null;
    res.set("Cache-Control", "no-store, no-cache, must-revalidate, proxy-revalidate");
    return res.json({ roomId, period, startTime: start, totalRoomCoins, leaderboard, currentUser: publicCurrentUser });
  } catch (error) {
    console.error("Room Cup contributions load failed:", error.message);
    return res.status(500).json({ error: "Could not load room contributions.", leaderboard: [], currentUser: null, totalRoomCoins: 0 });
  }
});

io.on("connection", (socket) => {
  socket.on("discover_posts_request", (_payload = {}, acknowledge) => {
    pruneExpiredDiscoverPosts();
    const posts = [...liveDiscoverPosts.values()]
      .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0))
      .map(publicDiscoverPost);
    if (typeof acknowledge === "function") acknowledge({ ok: true, posts });
  });

  socket.on("discover_post_publish", (payload = {}, acknowledge) => {
    pruneExpiredDiscoverPosts();
    const ack = (value) => { if (typeof acknowledge === "function") acknowledge(value); };
    const id = String(payload.id || "").trim().slice(0, 100);
    const authorId = String(payload.authorId || "").trim().slice(0, 120);
    const text = String(payload.text || "").trim().slice(0, 300);
    const imagesBase64 = Array.isArray(payload.imagesBase64)
      ? payload.imagesBase64.filter((value) =>
          typeof value === "string" &&
          /^data:image\/(jpeg|png|webp);base64,[A-Za-z0-9+/=]+$/.test(value) &&
          value.length <= 230000).slice(0, 4)
      : [];
    if (!id || !authorId || (!text && !imagesBase64.length)) {
      ack({ ok: false, error: "Post content or user identity is missing." });
      return;
    }
    if (imagesBase64.reduce((sum, value) => sum + value.length, 0) > 850000) {
      ack({ ok: false, error: "Post images are too large. Please select smaller images." });
      return;
    }
    const post = {
      id, authorId,
      authorName: String(payload.authorName || "Zyora User").trim().slice(0, 80),
      authorAvatar: String(payload.authorAvatar || "").slice(0, 2048),
      authorGender: String(payload.authorGender || "male").slice(0, 20),
      medal: String(payload.medal || payload.authorMedal || '').trim().slice(0, 120),
      text, createdAt: Number(payload.createdAt) || Date.now(),
      imagesBase64, likedBy: new Set(), comments: []
    };
    liveDiscoverPosts.delete(id);
    liveDiscoverPosts.set(id, post);
    while (liveDiscoverPosts.size > MAX_DISCOVER_POSTS) {
      liveDiscoverPosts.delete(liveDiscoverPosts.keys().next().value);
    }
    const result = publicDiscoverPost(post);
    io.emit("discover_post_created", result);
    ack({ ok: true, post: result });
  });

  socket.on("discover_post_like", (payload = {}, acknowledge) => {
    pruneExpiredDiscoverPosts();
    const ack = (value) => { if (typeof acknowledge === "function") acknowledge(value); };
    const post = liveDiscoverPosts.get(String(payload.postId || ""));
    const userId = String(payload.userId || "").trim().slice(0, 120);
    if (!post || !userId) { ack({ ok: false }); return; }
    if (payload.liked === true) post.likedBy.add(userId);
    else post.likedBy.delete(userId);
    const result = publicDiscoverPost(post);
    io.emit("discover_post_updated", result);
    ack({ ok: true, post: result });
  });

  socket.on("discover_post_comment", (payload = {}, acknowledge) => {
    pruneExpiredDiscoverPosts();
    const ack = (value) => { if (typeof acknowledge === "function") acknowledge(value); };
    const post = liveDiscoverPosts.get(String(payload.postId || ""));
    const userId = String(payload.authorId || "").trim().slice(0, 120);
    const text = String(payload.text || "").trim().slice(0, 500);
    if (!post || !userId || !text) { ack({ ok: false }); return; }
    post.comments.push({
      id: String(payload.id || `comment_${Date.now()}_${socket.id}`).slice(0, 120),
      authorId: userId,
      authorName: String(payload.authorName || "Zyora User").slice(0, 80),
      authorAvatar: String(payload.authorAvatar || "").slice(0, 2048),
      text, createdAt: Number(payload.createdAt) || Date.now()
    });
    if (post.comments.length > 500) post.comments.splice(0, post.comments.length - 500);
    const result = publicDiscoverPost(post);
    io.emit("discover_post_updated", result);
    ack({ ok: true, post: result });
  });

  socket.on("game_round_result_update", (payload = {}) => {
    const game = String(payload.game || "");
    if (!["wildparty", "dragonbattle"].includes(game)) return;
    const round = Number(payload.round || 0);
    if (!Number.isSafeInteger(round) || round <= 0) return;
    const result = {
      game,
      round,
      winnerKey: String(payload.winnerKey || "").slice(0, 32),
      winnerMode: String(payload.winnerMode || "").slice(0, 24),
      winnerImages: Array.isArray(payload.winnerImages) ? payload.winnerImages.filter((url) => typeof url === "string" && url.startsWith("https://")).slice(0, 4) : [],
      winnerImage: typeof payload.winnerImage === "string" && payload.winnerImage.startsWith("https://") ? payload.winnerImage : "",
      timestamp: Date.now()
    };
    if (!result.winnerKey || (game === "wildparty" && !result.winnerImages.length) || (game === "dragonbattle" && !result.winnerImage)) return;
    // Round IDs reset daily; accept the newest live game broadcast instead of
    // comparing round numbers across different reset days.
    latestGameRoundResults[game] = result;
    io.to("owner-panel").emit("owner_game_round_result", result);
  });

  socket.on("owner_game_round_results_request", () => {
    if (!socket.ownerPanelAuthorized) {
      socket.emit("owner_game_round_result", { error: "owner_access_required" });
      return;
    }
    Object.values(latestGameRoundResults).filter(Boolean).forEach(result => {
      socket.emit("owner_game_round_result", result);
    });
  });

  socket.on("owner_panel_authenticate", (data = {}, acknowledge) => {
    const authorized = verifyOwnerPanelToken(data.token);
    if (!authorized) {
      socket.ownerPanelAuthorized = false;
      socket.leave("owner-panel");
      if (typeof acknowledge === "function") acknowledge({ ok: false });
      return;
    }
    socket.ownerPanelAuthorized = true;
    socket.join("owner-panel");
    if (typeof acknowledge === "function") acknowledge({ ok: true });
  });

  console.log("User connected:", socket.id);

  // Send the current Daisy state to every newly connected support client.
  socket.emit("daisy_mode", { enabled: daisySupportEnabled });

  // Owner Panel controls Daisy globally; STOP disables automated replies only.
  socket.on("daisy_mode_set", (data = {}) => {
    if (typeof data.enabled !== "boolean") return;
    daisySupportEnabled = data.enabled;
    io.emit("daisy_mode", { enabled: daisySupportEnabled });
  });

  // Manual owner replies are independent of Daisy automation. Resolve every
  // known UID/account-ID alias, then deliver/queue using normal private chat.
  socket.on("owner_support_reply", async (data = {}, acknowledge) => {
    const ack = (result) => { if (typeof acknowledge === "function") acknowledge(result); };
    try {
      const userId = String(data.userId || "").trim();
      const userAccountId = String(data.userAccountId || data.accountId || "").trim();
      const text = String(data.text || "").trim().slice(0, 4000);
      if ((!userId && !userAccountId) || !text) {
        ack({ ok: false, error: "Missing user identity or text" });
        return;
      }

      const aliases = new Set([userId, userAccountId].filter(Boolean));
      // Owner Panel snapshots can contain either Firebase UID or Zyora ID.
      // Expand both from the canonical user profile before looking up sockets.
      if (db) {
        const identityList = [...aliases];
        const profile = await db.collection("users").findOne({
          $or: [
            { uid: { $in: identityList } }, { id: { $in: identityList } },
            { appLongId: { $in: identityList } }, { accountId: { $in: identityList } },
            { accountNumber: { $in: identityList } }, { displayUserNumber: { $in: identityList } }
          ]
        });
        for (const value of [profile?.uid, profile?.id, profile?.appLongId,
          profile?.accountId, profile?.accountNumber, profile?.displayUserNumber]) {
          const alias = String(value || "").trim();
          if (alias) aliases.add(alias);
        }
      }

      const userIds = [...aliases];
      const primaryUserId = userId || userAccountId;
      const primaryAccountId = userAccountId || userId;
      const timestamp = Date.now();
      const reply = {
        id: `zyora_support_${primaryUserId}_${timestamp}`,
        senderId: "hurry_team_official",
        senderAccountId: "hurry_team_official",
        receiverId: primaryUserId,
        receiverAccountId: primaryAccountId,
        senderName: "Zyora Team",
        senderPhoto: "/logo.png",
        receiverName: String(data.userName || "User"),
        receiverPhoto: String(data.userPhoto || "/default-avatar.png"),
        text, type: "message", timestamp
      };
      const targetRooms = userIds.map((id) => `user:${id}`);
      // Resolve both room membership and the identities attached to live sockets.
      // Some older/reconnected app sessions register presence before their room
      // subscription is restored; identity matching prevents support replies
      // from being lost just because a user:<id> room is temporarily absent.
      const roomRecipients = targetRooms.length ? await io.in(targetRooms).fetchSockets() : [];
      const allConnectedSockets = await io.fetchSockets();
      const matchingSockets = allConnectedSockets.filter((connectedSocket) => {
        const identities = [
          connectedSocket.userId,
          connectedSocket.presenceAccountId,
          connectedSocket.accountId,
          connectedSocket.roomUserId,
          connectedSocket.roomAccountId
        ].map((value) => String(value || "").trim()).filter(Boolean);
        return identities.some((identity) => aliases.has(identity));
      });
      const recipients = [...new Map(
        [...roomRecipients, ...matchingSockets].map((recipient) => [recipient.id, recipient])
      ).values()];
      let delivery = "live";
      if (recipients.length) {
        // Emit directly to the resolved socket set, once per connection.
        for (const recipient of recipients) recipient.emit("private_message", reply);
      } else if (redis) {
        delivery = "queued";
        try {
          for (const id of userIds) {
            const queueKey = `private_messages:pending:${id}`;
            await redis.rpush(queueKey, JSON.stringify(reply));
            await redis.expire(queueKey, 60 * 60 * 24 * 7);
          }
        } catch (queueError) {
          console.error("Could not queue manual Daisy support reply:", queueError.message);
          ack({ ok: false, error: "User is offline and message could not be queued." });
          return;
        }
      } else {
        ack({ ok: false, error: "User is not connected and offline delivery is unavailable." });
        return;
      }

      // Preserve legacy listeners during rollout; Daisy STOP never gates this.
      io.emit("owner_support_reply", { ...reply, userId: primaryUserId, userAccountId: primaryAccountId, userIds });
      const previous = liveAiSupportBuffer.get(userId) || liveAiSupportBuffer.get(userAccountId) ||
        userIds.map((id) => liveAiSupportBuffer.get(id)).find(Boolean);
      if (previous) {
        const messages = Array.isArray(previous.messages) ? previous.messages.slice() : [];
        messages.push({ text, image: null, isBot: true, timestamp });
        const updatedChat = { ...previous, messages, lastMessage: messages[messages.length - 1], timestamp };
        liveAiSupportBuffer.set(String(previous.userId || primaryUserId), updatedChat);
        io.emit("ai_support_message", updatedChat);
      }
      ack({ ok: true, delivery, userId: primaryUserId, userAccountId: primaryAccountId, userIds, timestamp });
    } catch (error) {
      console.error("Manual owner support reply delivery failed:", error);
      ack({ ok: false, error: "Support reply delivery failed. Please retry." });
    }
  });

  socket.on("register", async (payload) => {
    const userId =
      typeof payload === "object"
        ? payload.userId || payload.uid || payload.id
        : payload;

    const accountId =
      typeof payload === "object"
        ? payload.accountId
        : null;

    if (!userId) return;

    markUserOnline(
      String(userId),
      socket,
      accountId ? String(accountId) : null
    );

    // Record durable activity on each registered connection for the 7-day broadcast audience.
    if (db) {
      try {
        const identityIds = [...new Set([String(userId), accountId ? String(accountId) : ""].filter(Boolean))];
        await db.collection("users").updateOne(
          { $or: [
            { uid: { $in: identityIds } }, { id: { $in: identityIds } },
            { appLongId: { $in: identityIds } }, { accountId: { $in: identityIds } },
            { accountNumber: { $in: identityIds } }, { displayUserNumber: { $in: identityIds } }
          ] },
          { $set: { lastOnlineAt: Date.now(), lastActiveAt: Date.now() } }
        );
      } catch (activityError) {
        console.error("Could not update registered user activity timestamp:", activityError.message);
      }
    }

    socket.emit("global_room_presence", {
      rooms: getGlobalRoomPresence(),
    });

    // Replay for both registered identities; de-duplicate messages queued under aliases.
    if (redis) {
      try {
        const identities = [...new Set([String(userId), accountId ? String(accountId) : ""].filter(Boolean))];
        const pendingById = new Map();
        for (const identity of identities) {
          const queueKey = `private_messages:pending:${identity}`;
          const pending = await redis.lrange(queueKey, 0, -1);
          if (!Array.isArray(pending) || !pending.length) continue;
          await redis.del(queueKey);
          for (const item of pending) {
            try {
              const message = typeof item === "string" ? JSON.parse(item) : item;
              if (message && message.id) pendingById.set(String(message.id), message);
            } catch (error) {
              console.warn("Skipping invalid queued private message:", error.message);
            }
          }
        }
        for (const message of pendingById.values()) socket.emit("private_message", message);
      } catch (error) {
        console.error("Could not flush pending private messages:", error.message);
      }
    }

  });

  const handleGameWinner = async (gameName, payload = {}) => {
    const round = Number(payload.round || 0);
    if (!Number.isSafeInteger(round) || round <= 0) return;

    const win = Number(payload.win || 0);
    if (!Number.isFinite(win) || win <= 0) return;

    const identity = String(payload.accountId || payload.userId || payload.uid || "").trim();
    let profile = null;
    if (db && identity) {
      try {
        profile = await db.collection("users").findOne({
          $or: [
            { accountId: identity }, { accountNumber: identity },
            { uid: identity }, { id: identity }, { appLongId: identity },
            { displayUserNumber: identity }
          ]
        });
      } catch (error) {
        console.warn("Could not resolve game winner profile:", error.message);
      }
    }

    const name = String(
      profile?.name || profile?.displayName || profile?.userName ||
      payload.name || payload.userName || payload.displayName || payload.username || "User"
    ).trim() || "User";
    const avatar = String(
      profile?.image || profile?.dp || profile?.photoURL || profile?.photoUrl ||
      profile?.avatar || payload.avatar || payload.photo || payload.image ||
      payload.photoUrl || payload.photoURL || payload.profilePhoto || "/default-avatar.png"
    ).trim() || "/default-avatar.png";
    if ((gameName === "wildparty" || gameName === "dragonbattle") && win >= 5000000) {
      const notificationKey = `${gameName}:${round}:${identity || name}`;
      if (!sentBigWinNotifications.has(notificationKey)) {
        sentBigWinNotifications.set(notificationKey, Date.now());
        while (sentBigWinNotifications.size > 5000) {
          sentBigWinNotifications.delete(sentBigWinNotifications.keys().next().value);
        }
        io.emit("zyora_game_big_win_notification", {
          id: notificationKey,
          game: gameName,
          name,
          avatar,
          win,
          video: "gemini_generated_video_87dc00f7~2.mp4",
          timestamp: Date.now()
        });
      }
    }
    const userKey = identity || `${name.toLowerCase()}|${avatar}`;
    const redisKey = `game:winners:${gameName}:${round}`;

    try {
      let winners = [];
      if (redis) {
        const stored = await redis.get(redisKey);
        if (Array.isArray(stored)) winners = stored;
        else if (typeof stored === "string" && stored) {
          try { winners = JSON.parse(stored); } catch { winners = []; }
        }
      }
      if (!Array.isArray(winners) || !winners.length) {
        const cached = memoryRoundWinners[gameName];
        winners = cached.round === round ? [...cached.winners] : [];
      }

      const existing = winners.find((winner) => String(winner.userKey || winner.key || "") === userKey);
      if (existing) {
        existing.win = Math.max(Number(existing.win) || 0, win);
        existing.name = name;
        existing.avatar = avatar;
        existing.userKey = userKey;
      } else {
        winners.push({ userKey, name, win, avatar });
      }
      winners.sort((a, b) => Number(b.win || 0) - Number(a.win || 0));
      winners = winners.slice(0, 3);

      memoryRoundWinners[gameName] = { round, winners };
      if (redis) {
        await redis.set(redisKey, JSON.stringify(winners), { ex: 172800 });
      }
      const publicWinners = winners.map(({ userKey: _key, ...winner }) => winner);
      io.emit(`${gameName}_top_winners`, publicWinners);
      io.emit(`${gameName}_top_winners_v2`, { round, winners: publicWinners });
    } catch (error) {
      console.error(`Could not persist ${gameName} round winners:`, error.message);
      const currentData = memoryRoundWinners[gameName];
      if (currentData.round !== round) {
        currentData.round = round;
        currentData.winners = [];
      }
      const existing = currentData.winners.find((winner) => winner.userKey === userKey);
      if (existing) existing.win = Math.max(Number(existing.win) || 0, win);
      else currentData.winners.push({ userKey, name, win, avatar });
      currentData.winners.sort((a, b) => b.win - a.win);
      currentData.winners = currentData.winners.slice(0, 3);
      const publicWinners = currentData.winners.map(({ userKey: _key, ...winner }) => winner);
      io.emit(`${gameName}_top_winners`, publicWinners);
      io.emit(`${gameName}_top_winners_v2`, { round, winners: publicWinners });
    }
  };

  const queueGameWinnerUpdate = (gameName, payload = {}) => {
    const round = Number(payload.round || 0);
    if (!Number.isSafeInteger(round) || round <= 0) return;
    const queueKey = `${gameName}:${round}`;
    const previous = gameWinnerWrites.get(queueKey) || Promise.resolve();
    const write = previous.catch(() => {})
      .then(() => handleGameWinner(gameName, payload))
      .catch(error => console.error(`${gameName} winner write failed:`, error.message));
    gameWinnerWrites.set(queueKey, write);
    write.then(() => { if (gameWinnerWrites.get(queueKey) === write) gameWinnerWrites.delete(queueKey); });
  };

  socket.on("fruitparty_winner_update", payload => queueGameWinnerUpdate("fruitparty", payload));
  socket.on("wildparty_winner_update", payload => queueGameWinnerUpdate("wildparty", payload));

  socket.on("wildparty_top_winners_request", async (payload = {}) => {
    const round = Number(payload.round || 0);
    if (!Number.isSafeInteger(round) || round <= 0) return;
    const queueKey = `wildparty:${round}`;
    const pendingWrite = gameWinnerWrites.get(queueKey);
    if (pendingWrite) await pendingWrite;
    let winners = [];
    try {
      if (redis) {
        const stored = await redis.get(`game:winners:wildparty:${round}`);
        if (Array.isArray(stored)) winners = stored;
        else if (typeof stored === "string" && stored) { try { winners = JSON.parse(stored); } catch { winners = []; } }
      }
    } catch (error) { console.warn("Could not load Wild Party winners:", error.message); }
    if (!Array.isArray(winners) || !winners.length) {
      const cached = memoryRoundWinners.wildparty;
      winners = cached.round === round ? [...cached.winners] : [];
    }
    // Rebuild a clean global leaderboard from every recorded winner:
    // one row per account, highest single win retained, then Top 3 by amount.
    const uniqueWinners = new Map();
    for (const winner of Array.isArray(winners) ? winners : []) {
      const userKey = String(winner?.userKey || winner?.key || "").trim();
      const win = Number(winner?.win || 0);
      if (!userKey || !Number.isFinite(win) || win <= 0) continue;
      const previous = uniqueWinners.get(userKey);
      if (!previous || win > Number(previous.win || 0)) {
        uniqueWinners.set(userKey, {
          ...winner,
          userKey,
          win,
          name: String(winner.name || "User"),
          avatar: String(winner.avatar || "/default-avatar.png")
        });
      }
    }
    const publicWinners = [...uniqueWinners.values()]
      .sort((a, b) => Number(b.win || 0) - Number(a.win || 0))
      .slice(0, 3)
      .map(({ userKey: _key, key: _legacyKey, ...winner }) => winner);
    socket.emit("wildparty_top_winners", publicWinners);
    socket.emit("wildparty_top_winners_v2", { round, winners: publicWinners });
  });

  socket.on("dragonbattle_winner_update", (payload = {}) => {
    const round = Number(payload.round || 0);
    if (!Number.isSafeInteger(round) || round <= 0) return;
    const queueKey = String(round);
    const previous = dragonBattleWinnerWrites.get(queueKey) || Promise.resolve();
    const write = previous
      .catch(() => {})
      .then(() => handleGameWinner("dragonbattle", payload))
      .catch((error) => console.error("Dragon Battle winner write failed:", error.message));
    dragonBattleWinnerWrites.set(queueKey, write);
    write.then(() => {
      if (dragonBattleWinnerWrites.get(queueKey) === write) dragonBattleWinnerWrites.delete(queueKey);
    });
  });

  socket.on("dragonbattle_top_winners_request", async (payload = {}) => {
    const round = Number(payload.round || 0);
    if (!Number.isSafeInteger(round) || round <= 0) return;
    const queueKey = String(round);
    const pendingWrite = dragonBattleWinnerWrites.get(queueKey);
    if (pendingWrite) await pendingWrite;
    const key = `game:winners:dragonbattle:${round}`;
    let winners = [];
    try {
      if (redis) {
        const stored = await redis.get(key);
        if (Array.isArray(stored)) winners = stored;
        else if (typeof stored === "string" && stored) {
          try { winners = JSON.parse(stored); } catch { winners = []; }
        }
      }
    } catch (error) {
      console.warn("Could not load Dragon Battle winners:", error.message);
    }
    if (!Array.isArray(winners) || !winners.length) {
      const cached = memoryRoundWinners.dragonbattle;
      winners = cached.round === round ? cached.winners : [];
    }
    const publicWinners = winners
      .sort((a, b) => Number(b.win || 0) - Number(a.win || 0))
      .slice(0, 3)
      .map(({ userKey: _key, ...winner }) => winner);
    socket.emit("dragonbattle_top_winners", publicWinners);
    socket.emit("dragonbattle_top_winners_v2", { round, winners: publicWinners });
  });

  socket.on("presence_online", (userId) => {
    if (!userId) return;

    markUserOnline(String(userId), socket);
  });

  socket.on("check_presence", (userId) => {
    if (!userId) return;

    const id = String(userId);

    socket.emit("presence_status", {
      userId: id,
      online: onlineUsers.has(id),
    });
  });

  socket.on("user_room_status_request", (payload = {}) => {
    const userId = typeof payload === "object"
      ? String(payload.userId || payload.uid || payload.id || "")
      : String(payload || "");
    const accountId = typeof payload === "object"
      ? String(payload.accountId || "")
      : "";
    const status = findUserRoomStatus(userId, accountId);
    socket.emit("user_room_status", {
      userId: userId || status.userId || "",
      accountId: accountId || status.accountId || userId || "",
      inRoom: status.inRoom,
      roomId: status.inRoom ? status.roomId : "",
    });
  });

  socket.on(
    "room_presence_request",
    ({ roomId } = {}) => {
      if (!roomId) return;

      const room = String(roomId);
      const users = getRoomUsers(room);

      socket.emit("room_presence", {
        roomId: room,
        users,
        activeUserCount: users.length,
      });
    }
  );

  socket.on(
    "global_room_presence_request",
    async () => {
      const baseRooms = getGlobalRoomPresence();
      let finalRooms = baseRooms;

      if (db && baseRooms.length > 0) {
        try {
          const roomIds = baseRooms.map((r) => r.roomId);
          const roomDataList = await db.collection("rooms").find({
            $or: [
              { accountId: { $in: roomIds } },
              { id: { $in: roomIds } },
              { roomId: { $in: roomIds } }
            ]
          }).toArray();

          const roomMap = new Map();
          for (const rd of roomDataList) {
            if (rd.accountId) roomMap.set(String(rd.accountId), rd);
            if (rd.id) roomMap.set(String(rd.id), rd);
            if (rd.roomId) roomMap.set(String(rd.roomId), rd);
          }

          finalRooms = baseRooms.map((r) => {
            const match = roomMap.get(r.roomId);
            if (match) {
              return {
                ...r,
                roomName: match.name || match.roomName || match["Room Name"] || "Room",
                roomDp: match.image || match.dp || match.roomDp || match["Room dp"] || "/default-avatar.png",
              };
            }
            return r;
          });
        } catch (err) {
          console.error("Error fetching room data in bulk for global presence:", err);
        }
      }

      socket.emit("global_room_presence", {
        rooms: finalRooms,
      });
    }
  );

  socket.on(
    "room_join",
    async ({ roomId, userId, accountId, name, dp, email, roomOwnerId, level: clientLevel, suppressEntry } = {}) => {
      if (!roomId || (!userId && !accountId)) return;

      const room = String(roomId);
      const accId = accountId ? String(accountId) : String(userId);
      const requestedOwnerId = String(roomOwnerId || "");

      // Resolve the authoritative profile on the server before publishing room
      // presence. Native caches/client join payloads can still contain "User"
      // after an official account has changed its nickname.
      let roomProfileName = String(name || "").trim();
      let roomProfileImage = String(dp || "").trim();
    let roomProfileLevel = Math.min(100, Math.max(1, Number(clientLevel) || 1));
    let roomProfileData = null;
      if (db) {
        try {
          const profileIdentity = String(userId || "");
          // Match the Firebase UID first, then the app account number. Do not
          // use a broad $or: duplicate legacy rows can otherwise supply EXP=0.
          const profile = await findCanonicalLevelUser(profileIdentity, accId);
          if (profile) {
            roomProfileData = profile;
            roomProfileLevel = roomLevelFromProfile(profile, clientLevel);
            const savedName = [
              profile.name, profile.displayName, profile.userName, profile.nickname,
              profile.profile?.name, profile.profile?.displayName,
              profile.userData?.name
            ].map((value) => String(value || "").trim())
              .find((value) => value && value.toLowerCase() !== "user" && value !== "null");
            const savedImage = [
              profile.image, profile.avatar, profile.photoURL, profile.photo,
              profile.profileImageUrl, profile.dp, profile.profile?.image,
              profile.userData?.image
            ].map((value) => String(value || "").trim())
              .find((value) => value && value !== "null" && value !== "undefined" &&
                !value.endsWith("/default-avatar.png"));
            if (savedName) roomProfileName = savedName;
            if (savedImage) roomProfileImage = savedImage;
          }
        } catch (profileError) {
          console.error("Room join profile lookup failed:", profileError.message);
        }
      }
      roomProfileName = roomProfileName && roomProfileName.toLowerCase() !== "user" ? roomProfileName : "User";
      roomProfileImage = roomProfileImage || "/default-avatar.png";

      // Do not allow a client to impersonate a different account identity.
      if (socket.userId || socket.accountId || socket.roomUserId || socket.roomAccountId) {
        if (!socketOwnsIdentity(socket, accId) && !socketOwnsIdentity(socket, userId)) return;
      }

      cancelPendingSeatDisconnect(room, accId);
      if (userId) cancelPendingSeatDisconnect(room, String(userId));

      // Only announce a genuinely new room entry, not reconnect/presence refreshes.
      let isNewRoomJoin = false;

      // Prevent duplicate joins from increasing the live count.
      if (
        socket.roomId === room &&
        socket.roomAccountId === accId
      ) {
        const users = getRoomUsers(room);

        socket.emit("room_presence", {
          roomId: room,
          users,
          activeUserCount: users.length,
        });

        socket.emit("room_seats", {
          roomId: room,
          seats: getRoomSeats(room),
        });
      } else {
        if (socket.roomId) {
          const oldRoom = String(socket.roomId);
          const oldUser =
            socket.roomAccountId ||
            socket.accountId ||
            socket.roomUserId ||
            socket.userId;

          if (oldRoom !== room || String(oldUser || '') !== accId) {
            socket.leave(`room:${oldRoom}`);

            // Leaving/switching a room is not an explicit seat-leave action.
            // Keep the occupied seat until its owner, room owner, or admin clears it.
            removeUserFromRoom(
              oldRoom,
              oldUser
            );

            socket
              .to(`room:${oldRoom}`)
              .emit("room_user_offline", {
                roomId: oldRoom,
                userId: String(oldUser || ""),
              });

            emitRoomPresence(oldRoom);
          }
        }

        // A normal room entry must not inherit a stale seat from an older
        // session. A silent Keep restore is different: it is the same logical
        // room session reconnecting after a temporary transport drop, so retain
        // that account's seat and let the authoritative room_seats snapshot
        // restore it. suppressEntry is only sent by the native retained-session
        // recovery path; explicit room entry continues to clear stale seats.
        if (!suppressEntry && clearUserSeat(room, accId)) {
          emitRoomSeats(room);
        }

        socket.join(`room:${room}`);
        isNewRoomJoin = true;

        socket.roomId = room;
        socket.roomOwnerId = requestedOwnerId;
        if (userId) socket.roomUserId = String(userId);
        socket.accountId = accId;
        socket.roomAccountId = accId;
        // roomUsers is keyed by the app account ID, which may differ from Firebase UID.
        socket.roomPresenceKey = accId;

        addUserToRoom(room, accId, {
          name: roomProfileName,
          image:
            roomProfileImage,
          email: email || "",
          userId: userId ? String(userId) : accId,
          accountId: accId,
          level: roomProfileLevel,
          profile: roomProfileData,
        });

        const users = getRoomUsers(room);

        socket.emit("room_presence", {
          roomId: room,
          users,
          activeUserCount: users.length,
        });

        socket.emit("room_seats", {
          roomId: room,
          seats: getRoomSeats(room),
        });

        // A silent Keep recovery restores an existing participant; do not
        // broadcast a second online/entry event to everyone already in the room.
        if (!suppressEntry) {
          socket
            .to(`room:${room}`)
            .emit("room_user_online", {
              roomId: room,
              userId: accId,
              user: {
                accountId: accId,
                userId: userId ? String(userId) : accId,
                name: roomProfileName,
                image:
                  roomProfileImage,
                email: email || "",
              },
            });
        }

        emitRoomPresence(room);
        emitGlobalRoomPresence();
      }

      // ASYNC LOCK CHECKS AFTER SYNCHRONOUS JOIN
      const cachedLock = lockedRooms.get(room);

      if (cachedLock?.locked && String(cachedLock.ownerId || "") !== accId && !hasRoomPasswordGrant(room, accId)) {
        socket.emit("room_locked", { roomId: room, ownerId: String(cachedLock.ownerId || "") });

        // Revert join side effects
        socket.leave(`room:${room}`);
        clearUserSeatGracefully(room, accId, 0);
        removeUserFromRoom(room, accId);
        socket.to(`room:${room}`).emit("room_user_offline", { roomId: room, userId: accId });
        emitRoomPresence(room);
        emitGlobalRoomPresence();
        socket.roomId = null;
        socket.roomAccountId = null;
        socket.roomUserId = null;
        return;
      }

      if (db) {
        try {
          const roomDoc = await db.collection("rooms").findOne({
            $or: [{ accountId: room }, { roomId: room }, { id: room }]
          });
          if (roomDoc?.isLocked && String(roomDoc.accountId || roomDoc.roomId || roomDoc.id || requestedOwnerId) !== accId && !hasRoomPasswordGrant(room, accId)) {
            const owner = String(roomDoc.accountId || roomDoc.roomId || roomDoc.id || requestedOwnerId || "");
            lockedRooms.set(room, { locked: true, ownerId: owner, updatedAt: Date.now() });
            socket.emit("room_locked", { roomId: room, ownerId: owner });

            // Revert join side effects
            socket.leave(`room:${room}`);
            clearUserSeatGracefully(room, accId, 0);
            removeUserFromRoom(room, accId);
            socket.to(`room:${room}`).emit("room_user_offline", { roomId: room, userId: accId });
            emitRoomPresence(room);
            emitGlobalRoomPresence();
            socket.roomId = null;
            socket.roomAccountId = null;
            socket.roomUserId = null;
            return;
          }
        } catch (error) {
          console.error("Room lock check failed:", error.message);
        }
      }

      if (socketIsInRoom(socket, room)) {
        roomPasswordGrants.delete(`${room}:${accId}`);
      }

      // Broadcast canonical room status only after membership and lock checks succeed.
      if (socketIsInRoom(socket, room)) {
        emitUserRoomStatus(socket.roomUserId || accId, accId);
      }

      // The server is the single source of truth for room-entry banners.
      // Broadcast only after room membership and lock checks succeed.
      if (isNewRoomJoin && !suppressEntry && socketIsInRoom(socket, room)) {
        const entryTimestamp = Date.now();
        let equippedVehicle = null;
        if (db) {
          try {
            const vehicleProjection = { projection: { _id: 0, itemId: 1, video: 1, expiresAt: 1 } };
            const activeVehicleFilter = {
              tab: "Vehicle",
              equipped: true,
              expiresAt: { $gt: entryTimestamp }
            };
            // Store Bag inventory is keyed by its supplied userId (often Firebase UID),
            // while room presence is keyed by accountId. Resolve both identities so an
            // equipped vehicle is not silently missed when those IDs differ.
            equippedVehicle = await db.collection("storeInventory").findOne(
              { ...activeVehicleFilter, userId: accId },
              vehicleProjection
            );
            const inventoryUserId = String(userId || "").trim();
            if (!equippedVehicle && inventoryUserId && inventoryUserId !== accId) {
              equippedVehicle = await db.collection("storeInventory").findOne(
                { ...activeVehicleFilter, userId: inventoryUserId },
                vehicleProjection
              );
            }
            if (!equippedVehicle || !String(equippedVehicle.video || "").trim()) equippedVehicle = null;
          } catch (vehicleError) {
            console.error("Room entry vehicle lookup failed:", vehicleError.message);
            equippedVehicle = null;
          }
        }
        const entryMessage = {
          id: `${accId}-${entryTimestamp}`,
          roomId: room,
          senderId: accId,
          senderAccountId: accId,
          senderName: roomProfileName,
          senderAvatar: roomProfileImage,
          senderImage: roomProfileImage,
          senderLevel: roomProfileLevel,
          text: "Enter the Room",
          type: "join",
          createdAt: entryTimestamp,
          equippedVehicle: equippedVehicle ? {
            itemId: String(equippedVehicle.itemId || ""),
            video: String(equippedVehicle.video || ""),
            expiresAt: Number(equippedVehicle.expiresAt || 0)
          } : null
        };
        socket.to(`room:${room}`).emit("room_message", entryMessage);
        io.to(`room:${room}`).emit("room_vehicle_entry", {
          roomId: room, entryId: entryMessage.id, userId: accId,
          senderName: entryMessage.senderName, senderImage: entryMessage.senderImage,
          vehicle: entryMessage.equippedVehicle
        });
      }
    }
  );

  socket.on("coin_transfer", async ({ roomId, senderId, recipientIds, amount, giftName, giftImage, giftType, transferId, luckyGift, comboReplay, senderName, senderImage, recipientName, recipientImage, recipientMode, multiplier, quantity } = {}) => {
    const room = String(roomId || "");
    const sender = String(senderId || "");
    const value = Number(amount);
    const eventId = String(transferId || "").trim();
    const rejectTransfer = async (reason) => {
      let balance = -1;
      if (sender && socketOwnsIdentity(socket, sender)) {
        try { balance = await walletBalance(sender); } catch (_) {}
      }
      socket.emit("coin_transfer_failed", {
        roomId: room, transferId: eventId, reason, balance
      });
    };

    const recipients = Array.isArray(recipientIds)
      ? [...new Set(recipientIds.map((id) => String(id)).filter(Boolean))]
      : [];

    if (!room || !sender || !eventId || eventId.length > 120 ||
        !Number.isSafeInteger(value) || value <= 0 || value > 1000000000) {
      await rejectTransfer("invalid_transfer");
      return;
    }

    // Sender must actually be inside this room and own the sending identity.
    // Accept any identity registered on the socket (accountId/userId/room identities)
    // so the wallet/room account identifier cannot block a valid gift transfer.
    if (
      String(socket.roomId || "") !== room ||
      !socketOwnsIdentity(socket, sender)
    ) {
      await rejectTransfer("not_in_room");
      return;
    }

    const roomMap = roomUsers.get(room);
    if (!roomMap || recipients.length === 0) {
      await rejectTransfer("invalid_recipients");
      return;
    }

    // Only users currently present in this room can receive the diamonds.
    // GiftPicker sends accountId, while roomUsers is keyed by userId.
    // Accept either identity and always emit the canonical accountId so the
    // selected user (including the sender/self) receives the diamonds.
    const validRecipients = recipients
      .map((id) => {
        const direct = roomMap.get(id);
        if (direct) return String(direct.accountId || direct.userId || id);

        for (const [userId, user] of roomMap.entries()) {
          if (
            String(userId) === id ||
            String(user?.userId || "") === id ||
            String(user?.accountId || "") === id
          ) {
            return String(user?.accountId || user?.userId || userId);
          }
        }
        return null;
      })
      .filter(Boolean)
      .filter((id, index, arr) => arr.indexOf(id) === index);

    if (validRecipients.length === 0 || validRecipients.length !== recipients.length) {
      await rejectTransfer("recipient_unavailable");
      return;
    }

    const isLucky = luckyGift === true || String(giftType || "") === "Lucky";
    // GiftPicker sends the aggregate spend (unit gift price × recipient count).
    // Credit one unit gift to each resolved recipient, not the aggregate to every user.
    const diamondAmount = Math.floor(value / validRecipients.length);
    if (diamondAmount <= 0 || diamondAmount * validRecipients.length !== value) {
      await rejectTransfer("invalid_amount");
      return;
    }

    let senderUser = null;
    for (const [userId, user] of roomMap.entries()) {
      if (
        String(userId) === sender ||
        String(user?.userId || "") === sender ||
        String(user?.accountId || "") === sender
      ) {
        senderUser = user;
        break;
      }
    }

    let firstRecipient = null;
    const firstRecipientId = validRecipients[0];
    for (const [userId, user] of roomMap.entries()) {
      if (
        String(userId) === String(firstRecipientId) ||
        String(user?.userId || "") === String(firstRecipientId) ||
        String(user?.accountId || "") === String(firstRecipientId)
      ) {
        firstRecipient = user;
        break;
      }
    }

    // Wafa-style Lucky return: most sends return nothing; occasional rewards
    // follow the published Lucky odds/multipliers. Seed by transfer ID so retries
    // always reproduce the exact same reward and cannot reroll the result.
    const luckyRoll = require("crypto").createHash("sha256").update(eventId).digest().readUInt32BE(0) / 0xFFFFFFFF * 100;
    const luckyReturnMultiplier = !isLucky ? 0
      : luckyRoll < 10 ? 1
      : luckyRoll < 18 ? 2
      : luckyRoll < 26 ? 4
      : luckyRoll < 30 ? 5
      : luckyRoll < 33 ? 10
      : luckyRoll < 35 ? 15
      : luckyRoll < 37 ? 20
      : luckyRoll < 37.8 ? 50
      : luckyRoll < 38.6 ? 100
      : 0;
    const luckyReturnPercent = luckyReturnMultiplier;
    const luckyReturnAmount = luckyReturnMultiplier > 0
      ? Math.floor(value * luckyReturnMultiplier)
      : 0;

    const transferPayload = {
      roomId: room,
      senderId: sender,
      recipientIds: validRecipients,
      amount: value,
      diamondAmount,
      giftName: String(giftName || "Gift"),
      giftImage: String(giftImage || ""),
      giftType: String(giftType || ""),
      luckyGift: isLucky,
      comboReplay: comboReplay === true,
      senderName: String(senderName || senderUser?.name || "User"),
      senderImage: String(senderImage || senderUser?.image || "/default-avatar.png"),
      recipientName: String(recipientName || firstRecipient?.name || "User"),
      recipientImage: String(recipientImage || firstRecipient?.image || "/default-avatar.png"),
      quantity: Math.max(1, Number(quantity) || 1),
      multiplier: Math.max(1, Number(multiplier) || 1),
      luckyReturnPercent,
      luckyReturnAmount,
      transferId: eventId || undefined,
      recipientMode: String(recipientMode || "single"),
      timestamp: Date.now(),
    };

    // The server alone decides Lucky return amounts. Apply every wallet delta with
    // a durable per-user transfer marker before publishing the success event.
    try {
      if (!db) throw new Error("GitHub storage wallet unavailable");
      const paid = isLucky
        ? await applyLuckySenderDelta(sender, Math.floor(value), luckyReturnAmount, eventId)
        : await applyCoinTransferDelta(sender, Math.floor(value), eventId,
            "coinTransferDebits", "coins", -1);
      if (paid) {
        try {
          await applyGiftSpendLevelExp(sender, Math.floor(value), eventId);
        } catch (levelExpError) {
          console.error("gift spend level EXP update failed:", levelExpError.message);
        }
      }
      if (!paid) {
        let balance = -1;
        try { balance = await walletBalance(sender); } catch (_) {}
        socket.emit("coin_transfer_failed", {
          roomId: room, transferId: eventId, reason: "insufficient_coins", balance
        });
        return;
      }
      const diamondCredit = Math.max(0, Math.floor(diamondAmount));
      // Recipient documents are independent: persist all credits concurrently.
      // The Lucky sender debit+return has already been settled atomically above.
      const walletDeltas = validRecipients.map((recipientId) =>
        applyCoinTransferDelta(recipientId, diamondCredit, eventId,
          "coinTransferDiamondCredits", "diamonds", 1)
      );
      await Promise.all(walletDeltas);

      // Persist one Room Cup row per successful transfer before announcing it.
      // The transfer ID is the document key, so reconnect/replay cannot inflate totals.
      try {
        const senderAliases = [...new Set([
          sender, senderUser?.userId, senderUser?.accountId, senderUser?.uid, senderUser?.id,
          senderUser?.profile?.uid, senderUser?.profile?.id, senderUser?.profile?.appLongId,
          senderUser?.profile?.accountId, senderUser?.profile?.accountNumber
        ].map(value => String(value || "").trim()).filter(Boolean))];
        const senderProfile = senderUser?.profile || await db.collection("users").findOne({
          $or: [
            { uid: sender }, { id: sender }, { userId: sender }, { appLongId: sender },
            { accountId: sender }, { accountNumber: sender }, { displayUserNumber: sender }
          ]
        });
        const canonicalSenderId = String(senderUser?.accountId || senderUser?.userId || sender);
        const canonicalName = String(senderProfile?.name || senderProfile?.displayName || senderProfile?.userName ||
          senderUser?.name || senderName || "User").trim().slice(0, 80);
        const canonicalImage = String(senderProfile?.image || senderProfile?.avatar || senderProfile?.photoURL ||
          senderUser?.image || senderImage || "").trim().slice(0, 2048);
        const sentGiftCount = Math.max(1, Math.floor(Number(quantity) || 1)) * Math.max(1, validRecipients.length);
        await db.collection("room_gift_contributions").updateOne(
          { _id: "roomgift:" + eventId },
          { $setOnInsert: {
              roomId: room, kind: "sent", senderId: canonicalSenderId,
              senderAliases: [...new Set([...senderAliases, canonicalSenderId])],
              senderName: canonicalName, senderImage: canonicalImage,
              gender: String(senderProfile?.gender || senderProfile?.sex || senderUser?.gender || ""),
              level: Math.max(1, Number(senderProfile?.level || senderProfile?.userLevel || senderUser?.level) || 1),
              giftName: String(giftName || "Gift").trim().slice(0, 100),
              giftImage: String(giftImage || "").trim().slice(0, 2048),
              giftType: String(giftType || "").slice(0, 40),
              count: sentGiftCount, amount: Math.floor(value),
              transferId: eventId, timestamp: Date.now()
            } },
          { upsert: true }
        );
        io.to("room:" + room).emit("room_cup_updated", { roomId: room, transferId: eventId });
      } catch (cupError) {
        console.error("Room Cup contribution persistence failed:", cupError.message);
      }

      // Publish the confirmed transfer immediately after durable wallet deltas.
      // Recipient profile lookups and received-gift history are non-critical UI
      // bookkeeping; keep them off the latency-sensitive Combo acknowledgement.
      io.to("room:" + room).emit("coin_transfer_received", transferPayload);

      void (async () => {
        try {
          for (const recipientId of validRecipients) {
        const recipientProfile = await db.collection("users").findOne({
          $or: [
            { uid: recipientId }, { id: recipientId }, { appLongId: recipientId },
            { accountId: recipientId }, { accountNumber: recipientId },
            { displayUserNumber: recipientId }, { displayAccountNumber: recipientId }
          ]
        });
        const roomAliases = [...roomMap.entries()]
          .filter(([roomUserId, roomUser]) =>
            String(roomUserId) === recipientId ||
            String(roomUser?.userId || "") === recipientId ||
            String(roomUser?.accountId || "") === recipientId
          )
          .flatMap(([roomUserId, roomUser]) => [
            roomUserId, roomUser?.userId, roomUser?.accountId
          ]);
        const recipientAliases = [...new Set([
          recipientId, ...roomAliases,
          recipientProfile?.uid, recipientProfile?.id, recipientProfile?.appLongId,
          recipientProfile?.accountId, recipientProfile?.accountNumber,
          recipientProfile?.displayUserNumber, recipientProfile?.displayAccountNumber
        ].map((id) => String(id || "").trim()).filter(Boolean))];
        const giftNameValue = String(giftName || "Gift").trim().slice(0, 100) || "Gift";
        const giftImageValue = String(giftImage || "").trim().slice(0, 2048);
        if (giftImageValue) {
          const giftKey = crypto.createHash("sha256")
            .update(recipientId + ":" + giftNameValue + ":" + giftImageValue)
            .digest("hex");
          await db.collection("received_gifts").updateOne(
            { _id: giftKey },
            {
              $setOnInsert: {
                recipientId,
                recipientIds: recipientAliases,
                giftName: giftNameValue,
                giftImage: giftImageValue,
                createdAt: Date.now()
              },
              $addToSet: { transferIds: eventId },
              $set: { updatedAt: Date.now() }
            },
            { upsert: true }
          );
        }
          }
        } catch (historyError) {
          console.error("received_gifts history update failed:", historyError.message);
        }
      })();
      const normalizedGiftName = String(giftName || "").trim().toLowerCase();
      const normalizedGiftType = String(giftType || "").trim().toLowerCase();
      if (normalizedGiftType.includes("luxury") ||
          normalizedGiftName === "myalo princess" ||
          normalizedGiftName === "mysalo princess" ||
          normalizedGiftName === "dragon flames" ||
          normalizedGiftName === "dragon flame") {
        io.emit("zyora_luxury_gift_notification", {
          id: String(eventId || "gift") + ":luxury",
          senderName: transferPayload.senderName,
          senderImage: transferPayload.senderImage,
          recipientName: transferPayload.recipientName,
          giftName: transferPayload.giftName,
          giftImage: transferPayload.giftImage,
          video: "gemini_generated_video_9da434d9~2.mp4",
          timestamp: transferPayload.timestamp
        });
      }
      socket.emit("wallet_balance_updated", {
        userId: sender, balance: await walletBalance(sender), transferId: eventId
      });
    } catch (error) {
      console.error("coin_transfer wallet persistence failed:", error.message);
      let balance = -1;
      try { balance = await walletBalance(sender); } catch (_) {}
      socket.emit("coin_transfer_failed", {
        roomId: room, transferId: eventId, reason: "wallet_unavailable", balance
      });
    }
  });

  // Room voice: all room members listen; only an occupied, unmuted seat may publish.
  socket.on("room_voice_start", ({ roomId } = {}) => {
    const room = String(roomId || "");
    if (!room || !socketIsInRoom(socket, room)) return;
    const accountId = String(socket.roomAccountId || socket.accountId || "");
    const hasSeat = getRoomSeats(room).some((seat) =>
      seat?.isOccupied && !seat?.isMuted &&
      roomSeatBelongsToSocket(seat, socket)
    );
    socket.roomVoiceActive = hasSeat;
    socket.roomVoiceRoomId = hasSeat ? room : null;
    socket.emit("room_voice_permission", { roomId: room, allowed: hasSeat });
  });

  // Music has its own publisher channel, independent of microphone mute.
  // Only an occupied seat may publish; socket.to excludes the local sender.
  socket.on("room_music_chunk", (data = {}, binaryAudio) => {
    const room = String(data.roomId || "");
    if (!room || !socketIsInRoom(socket, room)) return;
    const accountId = String(socket.roomAccountId || socket.accountId || "");
    const hasOccupiedSeat = getRoomSeats(room).some((seat) =>
      seat?.isOccupied &&
      roomSeatBelongsToSocket(seat, socket)
    );
    if (!hasOccupiedSeat) return;
    const audio = (Buffer.isBuffer(binaryAudio) || Array.isArray(binaryAudio)) ? binaryAudio : data.audio;
    const validAudio = Buffer.isBuffer(audio) ? audio.length > 0 && audio.length <= 4096
      : Array.isArray(audio) && audio.length > 0 && audio.length <= 4096;
    if (!validAudio) return;
    // Preserve Socket.IO room fanout: it reliably reaches every other joined
    // client socket while excluding this publishing socket.
    socket.to("room:" + room).emit("room_music_chunk", { roomId: room, userId: accountId }, audio);
  });

  socket.on("room_voice_chunk", (data = {}, binaryAudio) => {
    const room = String(data.roomId || "");
    if (!room || !socket.roomVoiceActive || socket.roomVoiceRoomId !== room ||
        !socketIsInRoom(socket, room)) return;
    const accountId = String(socket.roomAccountId || socket.accountId || "");
    const hasSeat = getRoomSeats(room).some((seat) =>
      seat?.isOccupied && !seat?.isMuted &&
      roomSeatBelongsToSocket(seat, socket)
    );
    if (!hasSeat) {
      socket.roomVoiceActive = false;
      socket.roomVoiceRoomId = null;
      socket.emit("room_voice_permission", { roomId: room, allowed: false });
      socket.to(`room:${room}`).emit("room_voice_speaker", { roomId: room, userId: accountId, speaking: false });
      return;
    }
    const audio = (Buffer.isBuffer(binaryAudio) || Array.isArray(binaryAudio)) ? binaryAudio : data.audio;
    // Mic protocol is fixed at 20 ms, 16 kHz, mono, signed 16-bit PCM.
    // Reject malformed/oversized packets before they reach every room listener.
    const validAudio = Buffer.isBuffer(audio) ? audio.length === 640
      : Array.isArray(audio) && audio.length === 640;
    if (!validAudio) return;
    // Preserve Socket.IO room fanout so every other joined client receives
    // the microphone frame; the sender socket is excluded automatically.
    socket.to("room:" + room).emit("room_voice_chunk", { roomId: room, userId: accountId }, audio);
  });

  socket.on("room_voice_activity", (data = {}) => {
    const room = String(data.roomId || "");
    if (!room || !socket.roomVoiceActive || socket.roomVoiceRoomId !== room ||
        !socketIsInRoom(socket, room)) return;
    const accountId = String(socket.roomAccountId || socket.accountId || "");
    socket.to(`room:${room}`).emit("room_voice_speaker", {
      roomId: room, userId: accountId, speaking: Boolean(data.speaking)
    });
  });

  socket.on("room_voice_stop", ({ roomId } = {}) => {
    const room = String(roomId || socket.roomVoiceRoomId || "");
    if (socket.roomVoiceRoomId && room === socket.roomVoiceRoomId) {
      const accountId = String(socket.roomAccountId || socket.accountId || "");
      socket.roomVoiceActive = false;
      socket.roomVoiceRoomId = null;
      if (socketIsInRoom(socket, room)) {
        socket.to(`room:${room}`).emit("room_voice_speaker", { roomId: room, userId: accountId, speaking: false });
      }
    }
  });

  socket.on(
    "room_leave",
    ({ roomId, userId, accountId } = {}) => {
      const room = roomId
        ? String(roomId)
        : socket.roomId;

      if (!room) return;

      // A client can leave only the room this socket actually joined.
      // This prevents stale UI events from removing another live session's presence.
      if (!socketIsInRoom(socket, room)) return;

      // A client cannot remove another user's room presence.
      const requestedId = String(accountId || userId || "").trim();
      if (requestedId && !socketOwnsIdentity(socket, requestedId)) return;

      const id = String(
        socket.roomPresenceKey ||
        socket.roomAccountId ||
        accountId ||
        userId ||
        socket.accountId ||
        socket.roomUserId ||
        socket.userId ||
        ""
      );

      // Revoke the microphone publisher before leaving so a stale room voice
      // session cannot survive a room switch/re-entry on the same Socket.IO socket.
      if (socket.roomVoiceRoomId === room) {
        socket.roomVoiceActive = false;
        socket.roomVoiceRoomId = null;
        socket.to(`room:${room}`).emit("room_voice_speaker", {
          roomId: room, userId: String(socket.roomAccountId || socket.accountId || id), speaking: false
        });
      }
      socket.leave(`room:${room}`);

      // Leaving the room ends the complete room session, whether the user was
      // seated or listening. Release every seat for this account immediately;
      // do not depend on a separate seat-button event being sent by the client.
      if (clearUserSeat(room, id)) {
        emitRoomSeats(room);
      }
      cancelPendingSeatDisconnect(room, id);
      removeUserFromRoom(room, id);

      socket
        .to(`room:${room}`)
        .emit("room_user_offline", {
          roomId: room,
          userId: id,
        });

      emitRoomPresence(room);

      const loginId = String(socket.roomUserId || userId || id);
      if (socket.roomId === room) {
        socket.roomId = null;
        socket.roomUserId = null;
        socket.roomAccountId = null;
        socket.roomPresenceKey = null;
      }

      emitGlobalRoomPresence();
      emitUserRoomStatus(loginId, id);
    }
  );

  socket.on("room_seats_request", ({ roomId } = {}) => {
    if (!roomId) return;

    const room = String(roomId);

    // Only return seats for a room this socket has actually joined.
    if (String(socket.roomId || "") !== room) {
      return;
    }

    socket.emit("room_seats", {
      roomId: room,
      seats: getRoomSeats(room),
    });
  });

  socket.on("room_seat_action", async (data = {}) => {
    const roomId = String(data.roomId || "");
    const actorId = String(data.userId || "");
    const action = String(data.action || "");
    const seatNumber = Number(data.seatNumber);

    if (!roomId || !actorId || !Number.isInteger(seatNumber) || seatNumber < 1) return;
    if (!socketIsInRoom(socket, roomId) || !socketOwnsIdentity(socket, actorId)) return;

    // Resolve the owner from socket-bound identities first. Owners do not need
    // a MongoDB admin-list lookup for every seat mute/lock tap.
    const actorIdentityIds = new Set([
      actorId, socket.roomAccountId, socket.accountId,
      socket.roomUserId, socket.userId
    ].map(value => String(value || "").trim()).filter(Boolean));
    const ownerIds = new Set([
      socket.roomOwnerId, roomId
    ].map(value => String(value || "").trim()).filter(Boolean));
    const isRoomOwner = [...actorIdentityIds].some(id => ownerIds.has(id));

    let roomAdmins = [];
    if (!isRoomOwner && db &&
        (action === "leave" || action === "lock" || action === "owner_mute" || action === "mute")) {
      try {
        const roomDoc = await db.collection("rooms").findOne({
          $or: [{ accountId: roomId }, { roomId }, { id: roomId }]
        });
        const rawAdmins = Array.isArray(roomDoc?.admin) ? roomDoc.admin : [];
        // Admin entries may be account IDs, Firebase UIDs, or objects with either.
        roomAdmins = rawAdmins.flatMap(value => {
          if (value && typeof value === "object") {
            return [value.accountId, value.userId, value.id, value.uid]
              .map(id => String(id || "").trim()).filter(Boolean);
          }
          return [String(value || "").trim()].filter(Boolean);
        });
      } catch (error) {
        console.warn("Room seat permission lookup failed:", error.message);
        // Fail closed for privileged seat actions if admin permissions cannot be verified.
      }
    }

    const isRoomAdmin = roomAdmins.some(id => actorIdentityIds.has(id));
    const canModerateSeats = isRoomOwner || isRoomAdmin;

    if (!roomSeats.has(roomId)) roomSeats.set(roomId, new Map());
    const seats = roomSeats.get(roomId);
    const current = seats.get(seatNumber) || {
      number: seatNumber, isOccupied: false, isLocked: false,
      isMuted: false, isSpeaking: false,
    };

    if (action === "take") {
      // Validate target first. Never release an existing seat for an invalid target.
      if ((current.isLocked && !canModerateSeats && !current.isOccupied) ||
          (current.isOccupied && String(current.user?.accountId || current.user?.userId || "") !== actorId)) {
        emitRoomSeats(roomId);
        return;
      }

      for (const [number, seat] of seats.entries()) {
        if (seat?.isOccupied &&
            String(seat?.user?.accountId || seat?.user?.userId || "") === actorId &&
            Number(number) !== seatNumber) {
          seats.set(number, {
            ...seat, isOccupied: false, user: undefined,
            isMuted: false, isSpeaking: false, gif: undefined,
          });
        }
      }

      seats.set(seatNumber, {
        ...current, number: seatNumber, isOccupied: true, isLocked: false,
        user: {
          name: data.user?.name || "User",
          image: data.user?.image || "/default-avatar.png",
          accountId: actorId,
          userId: String(socket.roomUserId || socket.userId || actorId),
        },
        isMuted: false, isSpeaking: false, gif: undefined,
        socketId: String(socket.id),
      });
    }

    if (action === "leave") {
      const targetId = String(data.targetUserId || actorId);
      const isSelfLeave = targetId === actorId;
      if (!isSelfLeave && !canModerateSeats) return;
      if (current.isOccupied &&
          String(current.user?.accountId || current.user?.userId || "") === targetId) {
        seats.set(seatNumber, {
          ...current, isOccupied: false, user: undefined,
          isMuted: false, isSpeaking: false, gif: undefined, socketId: undefined,
        });
      }
    }

    if (action === "owner_mute") {
      // Owner/admin can toggle mute on occupied, empty, or locked seats.
      // Empty/locked seat mute state is retained until a user takes that seat.
      if (!canModerateSeats) return;
      seats.set(seatNumber, { ...current, isMuted: Boolean(data.isMuted) });
    }

    if (action === "mute") {
      // A regular user can only mute their own occupied seat.
      if (current.isOccupied &&
          String(current.user?.accountId || current.user?.userId || "") === actorId) {
        seats.set(seatNumber, { ...current, isMuted: Boolean(data.isMuted) });
      }
    }

    if (action === "self_mute") {
      if (current.isOccupied &&
          String(current.user?.accountId || current.user?.userId || "") === actorId) {
        seats.set(seatNumber, { ...current, isMuted: Boolean(data.isMuted) });
      }
    }

    if (action === "lock") {
      if (!canModerateSeats) return;
      const shouldLock = Boolean(data.isLocked);
      seats.set(seatNumber, shouldLock
        ? {
            ...current, isLocked: true, isOccupied: false, user: undefined,
            isMuted: Boolean(current.isMuted), isSpeaking: false, gif: undefined, socketId: undefined,
          }
        : { ...current, isLocked: false });
    }

    if (action === "emoji") {
      const emojiSource = typeof data.src === "string" ? data.src.trim() : "";
      if (current.isOccupied &&
          String(current.user?.accountId || current.user?.userId || "") === actorId &&
          emojiSource) {
        const emojiTimestamp = Number(data.timestamp || Date.now());
        const emojiScale = Number(data.scale);
        seats.set(seatNumber, {
          ...current,
          gif: {
            src: emojiSource,
            timestamp: emojiTimestamp,
            scale: Number.isFinite(emojiScale) ? Math.max(0.45, Math.min(1.15, emojiScale)) : 0.8,
          },
        });
        setTimeout(() => {
          const currentSeats = roomSeats.get(roomId);
          const seat = currentSeats?.get(seatNumber);
          if (seat?.gif && Number(seat.gif.timestamp) === emojiTimestamp) {
            currentSeats.set(seatNumber, { ...seat, gif: undefined });
            emitRoomSeats(roomId);
          }
        }, 5000);
      }
    }

    if (action === "lucky_image") io.to(`room:${roomId}`).emit("room_seat_action", data);

    // Revoke an active mic publisher immediately when their seat is left, muted,
    // or locked. Do not wait for another audio frame to discover lost permission.
    if (socket.roomVoiceRoomId === roomId && socket.roomVoiceActive) {
      const stillAllowedToSpeak = getRoomSeats(roomId).some((seat) =>
        seat?.isOccupied && !seat?.isMuted && roomSeatBelongsToSocket(seat, socket)
      );
      if (!stillAllowedToSpeak) {
        const publisherId = String(socket.roomAccountId || socket.accountId || actorId);
        socket.roomVoiceActive = false;
        socket.roomVoiceRoomId = null;
        socket.emit("room_voice_permission", { roomId, allowed: false });
        socket.to(`room:${roomId}`).emit("room_voice_speaker", {
          roomId, userId: publisherId, speaking: false
        });
      }
    }
    emitRoomSeats(roomId);
  });

  socket.on("room_settings_update", (data = {}) => {
    if (!data || !data.roomId) return;
    const roomId = String(data.roomId);
    if (!socketIsInRoom(socket, roomId)) return;
    if (data.userId && !socketOwnsIdentity(socket, data.userId)) return;

    const requestedMicMode = Number(data.micMode);
    const normalizedData = {
      ...data,
      ...(Number.isFinite(requestedMicMode) && [5, 10, 15].includes(requestedMicMode)
        ? { micMode: requestedMicMode }
        : {})
    };
    const locked = Boolean(data.isLocked);
    const ownerId = String(data.roomOwnerId || data.userId || socket.roomAccountId || socket.accountId || "");
    lockedRooms.set(roomId, { locked, ownerId, updatedAt: Date.now() });

    // Settings are persisted by PUT /api/rooms; Socket.IO distributes confirmed
    // values to all clients currently joined to this room.
    if (Object.prototype.hasOwnProperty.call(data, "announcement") || Object.prototype.hasOwnProperty.call(data, "message")) {
      const announcementText = String(data.announcement !== undefined ? data.announcement : (data.message || "")).trim();
      if (db) {
        db.collection("rooms").updateOne(
          { $or: [{ accountId: roomId }, { id: roomId }, { roomId }] },
          { $set: { announcementChatVisible: announcementText.length > 0, announcementChatUpdatedAt: Date.now() } }
        ).catch((error) => console.error("Persist room announcement chat visibility failed:", error));
      }
      normalizedData.announcementChatVisible = announcementText.length > 0;
    }
    io.to(`room:${roomId}`).emit("room_settings_updated", normalizedData);

    if (locked) {
      for (const client of io.sockets.sockets.values()) {
        if (String(client.roomId || "") !== roomId) continue;
        const clientId = String(client.roomAccountId || client.accountId || client.roomUserId || client.userId || "");
        if (clientId === ownerId) continue;
        client.emit("room_locked", { roomId, ownerId });
        client.leave(`room:${roomId}`);
        client.roomId = null;
        removeUserFromRoom(roomId, clientId);
      }
      emitRoomPresence(roomId);
      emitGlobalRoomPresence();
    }
  });
  socket.on("gift_video_play", (data = {}) => {
    if (!data?.roomId || !data?.video) return;
    const roomId = String(data.roomId);
    if (!socketIsInRoom(socket, roomId)) return;
    if (data.senderId && !socketOwnsIdentity(socket, data.senderId)) return;
    io.to(`room:${roomId}`).emit("gift_video_play", {
      roomId, senderId: String(data.senderId || ""), giftName: data.giftName || "",
      video: String(data.video), videoStyle: data.videoStyle || "fade", timestamp: Number(data.timestamp || Date.now())
    });
  });

  socket.on("room_message", async (message) => {
    if (!message?.roomId || !message?.senderId) return;
    const roomId = String(message.roomId);
    if (!socketIsInRoom(socket, roomId)) return;
    if (!socketOwnsIdentity(socket, message.senderId)) return;
    const senderId = String(message.senderId);
    const senderAccountId = String(message.senderAccountId || socket.accountId || senderId);
    const roomMembers = roomUsers.get(roomId);
    let roomMember = roomMembers?.get(senderAccountId) || roomMembers?.get(senderId);
    if (!roomMember && roomMembers) {
      roomMember = Array.from(roomMembers.values()).find((member) =>
        String(member?.accountId || "") === senderAccountId ||
        String(member?.userId || "") === senderId
      );
    }
    let authoritativeLevel = roomMember
      ? roomLevelFromProfile(roomMember.profile, roomMember.level || 1)
      : 1;
    // Refresh from MongoDB when this sender has no roster level yet; do not
    // trust a client-supplied Lv.1 over the account's saved profile level.
    if (authoritativeLevel <= 1 && db) {
      try {
        const profile = await findCanonicalLevelUser(senderId, senderAccountId);
        if (profile) authoritativeLevel = roomLevelFromProfile(profile, authoritativeLevel);
      } catch (error) {
        console.error("Room chat sender level lookup failed:", error.message);
      }
    }
    const normalizedMessage = {
      ...message,
      senderAccountId,
      senderLevel: Math.max(
        1,
        Math.min(100, authoritativeLevel, 100),
        Math.min(100, Math.max(1, Number(message.senderLevel) || 1))
      )
    };
    io.to(`room:${roomId}`).emit("room_message", normalizedMessage);
  });

  socket.on("room_clear_chat", async (data = {}) => {
    const roomId = data?.roomId ? String(data.roomId) : "";
    if (!roomId || !socketIsInRoom(socket, roomId)) return;
    if (data.userId && !socketOwnsIdentity(socket, data.userId)) return;
    const clearedAt = Date.now();
    // Hide it from chat for every member without deleting the saved Room Settings value.
    if (db) {
      try {
        await db.collection("rooms").updateOne(
          { $or: [{ accountId: roomId }, { id: roomId }, { roomId }] },
          { $set: { announcementChatVisible: false, announcementChatClearedAt: clearedAt } }
        );
        if (redis) await redis.del("rooms:list:v1");
      } catch (error) {
        console.error("Persist room chat clear state failed:", error);
      }
    }
    io.to(`room:${roomId}`).emit("room_chat_cleared", { roomId, timestamp: clearedAt });
  });

  socket.on("private_message", async (message = {}) => {
    if (!message?.senderId || !message?.receiverId) return;
    if (!socketOwnsIdentity(socket, message.senderId)) return;

    const senderId = String(message.senderId);
    const senderAccountId = String(message.senderAccountId || socket.accountId || senderId);
    const receiverId = String(message.receiverId);
    const receiverAccountId = String(message.receiverAccountId || receiverId);
    const type = String(message.type || "message");
    const text = String(message.text || "");
    if (!text && type !== "image" && type !== "voice" && type !== "gift") return;

    if (db) {
      const blockRecord = await db.collection("blocks").findOne({
        blockerId: receiverAccountId,
        blockedId: senderAccountId
      });
      if (blockRecord) return;
    }

    const normalizedMessage = {
      id: String(message.id || `${senderId}_${Date.now()}`),
      senderId, senderAccountId, receiverId, receiverAccountId,
      senderName: String(message.senderName || message.otherUserName || "User"),
      senderPhoto: String(message.senderPhoto || message.otherUserPhoto || "/default-avatar.png"),
      receiverName: String(message.receiverName || "User"),
      receiverPhoto: String(message.receiverPhoto || "/default-avatar.png"),
      text, type,
      imageUrl: message.imageUrl || undefined,
      giftName: message.giftName || undefined,
      giftImage: message.giftImage || undefined,
      giftType: message.giftType || undefined,
      amount: Number(message.amount || 0),
      audioMimeType: message.audioMimeType || undefined,
      audioBase64: message.audioBase64 || undefined,
      durationSec: Number(message.durationSec || 0),
      roomData: message.roomData || undefined,
      replyTo: message.replyTo || null,
      timestamp: Number(message.timestamp || Date.now()),
    };

    // Native clients persist private chat history in their own index.db.
    // Owner Panel stores its live monitor stream in browser IndexedDB.

    const targetIds = [...new Set([receiverId, receiverAccountId].filter(Boolean))];
    const targetRooms = targetIds.map((id) => `user:${id}`);
    const connectedRecipients = await io.in(targetRooms).fetchSockets();
    if (connectedRecipients.length) {
      // Socket.IO room-array union prevents duplicate delivery to clients
      // registered under both their Firebase UID and stable Zyora account ID.
      io.to(targetRooms).emit("private_message", normalizedMessage);
    } else if (redis) {
      try {
        const queueKey = `private_messages:pending:${receiverAccountId || receiverId}`;
        await redis.rpush(queueKey, JSON.stringify(normalizedMessage));
        await redis.expire(queueKey, 60 * 60 * 24 * 7);
      } catch (error) {
        console.error("Could not queue offline private message:", error.message);
      }
    }
    livePrivateMessageMonitorBuffer.set(String(normalizedMessage.id || `${normalizedMessage.senderId || ""}_${normalizedMessage.timestamp || Date.now()}`), normalizedMessage);
    while (livePrivateMessageMonitorBuffer.size > 5000) livePrivateMessageMonitorBuffer.delete(livePrivateMessageMonitorBuffer.keys().next().value);
    io.to("owner-panel").emit("private_message_monitor", normalizedMessage);
  });

  socket.on("owner_private_message_history_request", () => {
    if (!socket.ownerPanelAuthorized) {
      socket.emit("owner_private_message_history_response", { messages: [], error: "owner_access_required" });
      return;
    }
    socket.emit("owner_private_message_history_response", {
      messages: Array.from(livePrivateMessageMonitorBuffer.values()).sort((a, b) => Number(a.timestamp || 0) - Number(b.timestamp || 0))
    });
  });

  socket.on("private_message_history_request", async (data = {}) => {
    const currentIds = [...new Set([
      String(socket.userId || ""), String(socket.accountId || ""),
      String(data.userId || ""), String(data.accountId || "")
    ].filter(Boolean))];
    const peerIds = [...new Set([
      String(data.otherUserId || ""), String(data.otherAccountId || "")
    ].filter(Boolean))];
    if (!currentIds.length || !peerIds.length || !socket.isPresenceRegistered) {
      socket.emit("private_message_history", { chatId: data.chatId || "", messages: [] });
      return;
    }
    // Durable chat history is read locally from each native client's index.db.
    // The backend only relays messages and does not store private chat history.
    socket.emit("private_message_history", { chatId: data.chatId || "", messages: [] });
  });

  socket.on("private_message_clear", (data = {}) => {
    const userId = String(data.userId || "");
    const otherUserId = String(data.otherUserId || "");
    if (!userId || !otherUserId || !socketOwnsIdentity(socket, userId)) return;

    // Local-only chat clearing: notify both clients; never touch GitHub storage.
    io.to(`user:${userId}`).emit("private_message_cleared", { chatId: data.chatId || "" });
    io.to(`user:${otherUserId}`).emit("private_message_cleared", { chatId: data.chatId || "" });
  });

  socket.on("private_message_delete", (data = {}) => {
    const userId = String(data.userId || "");
    const otherUserId = String(data.otherUserId || "");
    const messageId = String(data.messageId || "");
    if (!userId || !otherUserId || !messageId || !socketOwnsIdentity(socket, userId)) return;

    const payload = { chatId: data.chatId || "", messageId };
    io.to(`user:${userId}`).emit("private_message_deleted", payload);
    io.to(`user:${otherUserId}`).emit("private_message_deleted", payload);
  });

  socket.on("private_message_delete_many", (data = {}) => {
    const userId = String(data.userId || "");
    const otherUserId = String(data.otherUserId || "");
    const messageIds = Array.isArray(data.messageIds) ? data.messageIds.map(String).filter(Boolean) : [];
    if (!userId || !otherUserId || !messageIds.length || !socketOwnsIdentity(socket, userId)) return;

    const payload = { chatId: data.chatId || "", messageIds };
    io.to(`user:${userId}`).emit("private_messages_deleted", payload);
    io.to(`user:${otherUserId}`).emit("private_messages_deleted", payload);
  });

  socket.on("ai_support_message", (data = {}, acknowledge) => {
    const userId = String(data.userId || "").trim();
    if (!userId) {
      if (typeof acknowledge === "function") acknowledge({ ok: false, error: "Missing userId" });
      return;
    }

    const payload = {
      userId,
      userName: String(data.userName || "User"),
      userEmail: String(data.userEmail || ""),
      userPhoto: String(data.userPhoto || data.userImage || ""),
      userAccountId: String(data.userAccountId || ""),
      messages: Array.isArray(data.messages) ? data.messages : [],
      lastMessage: data.lastMessage || data.message || null,
      timestamp: Number(data.timestamp || Date.now()),
    };

    // Volatile reconnect handoff only. Durable chat history remains in native index.db
    // and the Owner Panel's own IndexedDB; never persist AI chat in MongoDB/Redis/GitHub.
    liveAiSupportBuffer.set(userId, payload);
    while (liveAiSupportBuffer.size > 200) {
      liveAiSupportBuffer.delete(liveAiSupportBuffer.keys().next().value);
    }
    io.to("owner-panel").emit("ai_support_message", payload);
    if (typeof acknowledge === "function") acknowledge({ ok: true, userId, timestamp: payload.timestamp });
  });

  socket.on("ai_support_history_request", () => {
    if (!socket.ownerPanelAuthorized) return;
    // Replay only the in-memory handoff window; the Owner Panel merges it with its local IndexedDB copy.
    socket.emit("ai_support_history_response", {
      chats: Array.from(liveAiSupportBuffer.values()).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0))
    });
  });


  socket.on("user_report", async (data = {}, acknowledge) => {
    const reportId = String(data.id || `report_${Date.now()}`);

    const payload = {
      id: reportId,
      senderId: String(data.senderId || ""),
      senderName: String(data.senderName || "User"),
      senderPhoto: String(data.senderPhoto || ""),
      reportedId: String(data.reportedId || ""),
      reportedName: String(data.reportedName || "User"),
      reportedPhoto: String(data.reportedPhoto || ""),
      category: String(data.category || ""),
      description: String(data.description || ""),
      proofImage: data.proofImage ? String(data.proofImage) : null,
      timestamp: Number(data.timestamp || Date.now()),
    };

    // Keep a bounded in-memory handoff so reports submitted while Owner Panel is
    // reconnecting are replayed. Durable owner-side copies remain in browser IndexedDB.
    liveUserReports.set(reportId, payload);
    while (liveUserReports.size > 1000) liveUserReports.delete(liveUserReports.keys().next().value);
    io.to("owner-panel").emit("user_report", payload);
    if (typeof acknowledge === "function") acknowledge({ ok: true, id: reportId, timestamp: payload.timestamp });
  });

  socket.on("lucky_bag_history_request", () => {
    socket.emit("lucky_bag_history_response", { transactions: Array.from(liveLuckyBagTransactions.values()).sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0)) });
  });

  socket.on("user_report_history_request", () => {
    if (!socket.ownerPanelAuthorized) return;
    socket.emit("user_report_history_response", {
      reports: Array.from(liveUserReports.values()).sort((a, b) => Number(b.timestamp || 0) - Number(a.timestamp || 0))
    });
  });

  socket.on("user_feedback", async (data = {}, acknowledge) => {
    const feedbackId = String(data.id || `fb_${Date.now()}`);

    const payload = {
      id: feedbackId,
      userId: String(data.userId || ""),
      userName: String(data.userName || "User"),
      userAccountId: String(data.userAccountId || ""),
      userPhoto: String(data.userPhoto || ""),
      type: String(data.type || ""),
      typeLabel: String(data.typeLabel || "Feedback"),
      description: String(data.description || ""),
      contactInfo: String(data.contactInfo || ""),
      evidenceUri: String(data.evidenceUri || ""),
      createdAt: data.createdAt || new Date().toISOString(),
      timestamp: Number(data.timestamp || Date.now()),
      status: String(data.status || "pending")
    };

    // Live-only relay. Feedback is stored locally by clients/Owner IndexedDB;
    // never write feedback content to GitHub storage.
    liveFeedbackBuffer.set(feedbackId, payload);
    while (liveFeedbackBuffer.size > 500) liveFeedbackBuffer.delete(liveFeedbackBuffer.keys().next().value);
    io.to("owner-panel").emit("user_feedback", payload);
    if (typeof acknowledge === "function") acknowledge({ ok: true, id: feedbackId });
  });

  socket.on("user_feedback_history_request", () => {
    if (!socket.ownerPanelAuthorized) return;
    // Replay only the volatile handoff window; Owner Panel persists received items in browser IndexedDB.
    socket.emit("user_feedback_history_response", { feedbacks: Array.from(liveFeedbackBuffer.values()) });
  });

  // Owner Panel sends a private official message to one selected Zyora account.
  // It uses the normal private_message delivery event; native clients save it in index.db.
  // No MongoDB or Redis chat-history write is performed for these messages.
  socket.on("send_official_private_message", async (data = {}, acknowledge) => {
    const senderId = String(data.senderId || "");
    const receiverId = String(data.receiverId || "").trim();
    const receiverAccountId = String(data.receiverAccountId || "").trim();
    const type = String(data.type || "message");
    const text = String(data.text || "");
    if (senderId !== "hurry_team_official" && senderId !== "hurry_system_official") {
      if (typeof acknowledge === "function") acknowledge({ ok: false, error: "Invalid official sender" });
      return;
    }
    if (!receiverId || !receiverAccountId || (!text && type !== "image")) {
      if (typeof acknowledge === "function") acknowledge({ ok: false, error: "Recipient and message are required" });
      return;
    }
    const normalizedMessage = {
      id: String(data.id || "official_private_" + Date.now()),
      senderId,
      senderAccountId: senderId,
      receiverId,
      receiverAccountId,
      senderName: senderId === "hurry_team_official" ? "Zyora Team" : "Zyora System",
      senderPhoto: String(data.senderPhoto || ""),
      receiverName: String(data.receiverName || "User"),
      receiverPhoto: String(data.receiverPhoto || "/default-avatar.png"),
      text,
      type,
      imageUrl: data.imageUrl || undefined,
      timestamp: Number(data.timestamp || Date.now()),
      isOfficialPrivateMessage: true
    };
    const targetRooms = [...new Set([receiverId, receiverAccountId])].map((id) => "user:" + id);
    const recipients = await io.in(targetRooms).fetchSockets();
    if (!recipients.length) {
      if (redis) {
        try {
          const queueKey = "private_messages:pending:" + receiverAccountId;
          await redis.rpush(queueKey, JSON.stringify(normalizedMessage));
          await redis.expire(queueKey, 60 * 60 * 24 * 7);
          if (typeof acknowledge === "function") acknowledge({ ok: true, queued: true, id: normalizedMessage.id });
          return;
        } catch (error) {
          console.error("Could not queue offline official private message:", error.message);
        }
      }
      if (typeof acknowledge === "function") acknowledge({ ok: false, error: "User is offline and message queue is unavailable." });
      return;
    }
    io.to(targetRooms).emit("private_message", normalizedMessage);
    // Also deliver to the dedicated Zyora System/Team chat socket, but only for this recipient.
    io.to(targetRooms).emit("official_broadcast_message", normalizedMessage);
    if (typeof acknowledge === "function") acknowledge({ ok: true, id: normalizedMessage.id });
  });

  // Official messages are never persisted on the server. Socket.IO only relays them live;
  // each native client stores received messages in its own local index.db.
  socket.on("send_official_message", async (data = {}, acknowledge) => {
    const reply = (result) => {
      if (typeof acknowledge === "function") acknowledge(result);
    };
    try {
      const rawSenderId = String(data.senderId || "");
      if (rawSenderId !== "hurry_team_official" && rawSenderId !== "hurry_system_official") {
        reply({ ok: false, error: "Invalid official sender" });
        return;
      }
      const text = String(data.text || "").trim();
      const type = data.type || (data.imageUrl ? "image" : "message");
      if (!text && type !== "image") {
        reply({ ok: false, error: "Message is empty" });
        return;
      }
      if (!db) {
        reply({ ok: false, error: "Registered-user database is unavailable. Please retry." });
        return;
      }

      const isTeam = rawSenderId === "hurry_team_official";
      const timestamp = Number(data.timestamp || Date.now());
      const payload = {
        id: String(data.id || `official_${timestamp}_${Math.random().toString(36).substring(2, 7)}`),
        senderId: rawSenderId,
        senderAccountId: rawSenderId,
        senderName: isTeam ? "Zyora Team" : "Zyora System",
        senderPhoto: isTeam ? "/logo.png" : "/file_00000000a66881f8aa9e15d2fe2b9a0c.png",
        text, type, imageUrl: data.imageUrl || undefined, timestamp,
        isOfficialBroadcast: true,
      };

      // Build recipients from the registered-user activity window, then merge every
      // currently connected identity. This prevents a missing/stale Mongo activity
      // timestamp from excluding a user who is online right now.
      const cutoff = Date.now() - 7 * 24 * 60 * 60 * 1000;
      const activeUsers = await db.collection("users").find({
        $or: [
          { lastOnlineAt: { $gte: cutoff } },
          { lastActiveAt: { $gte: cutoff } }
        ]
      }).toArray();

      const recipientsByAccount = new Map();
      const addRecipient = (userId, accountId, name = "User", photo = "/default-avatar.png") => {
        const uid = String(userId || accountId || "").trim();
        const aid = String(accountId || userId || "").trim();
        const key = aid || uid;
        if (!key) return;
        const previous = recipientsByAccount.get(key) || {};
        recipientsByAccount.set(key, {
          userId: uid || previous.userId || aid,
          accountId: aid || previous.accountId || uid,
          name: name || previous.name || "User",
          photo: photo || previous.photo || "/default-avatar.png"
        });
      };

      for (const user of activeUsers) {
        const userId = String(user.uid || user.userId || user.id || user.appLongId || user._id || "");
        const accountId = String(user.accountId || user.accountNumber || user.displayUserNumber || user.displayAccountNumber || user.hurryId || userId);
        addRecipient(userId, accountId, user.name || user.displayName || "User", user.image || user.dp || user.photoURL || user.avatar || "/default-avatar.png");
      }

      // Use actual connected sockets as the authoritative online delivery targets.
      // Do not depend on Socket.IO room membership for broadcasts.
      const connectedSockets = await io.fetchSockets();
      const socketsByIdentity = new Map();
      for (const connectedSocket of connectedSockets) {
        const identities = [...new Set([
          connectedSocket.userId,
          connectedSocket.presenceAccountId,
          connectedSocket.accountId,
          connectedSocket.roomUserId,
          connectedSocket.roomAccountId
        ].map(value => String(value || "").trim()).filter(Boolean))];
        if (!identities.length) continue;
        for (const identity of identities) {
          if (!socketsByIdentity.has(identity)) socketsByIdentity.set(identity, []);
          socketsByIdentity.get(identity).push(connectedSocket);
        }
        // Connected users are included even if their Mongo activity timestamp
        // has not yet been backfilled or matched to the current account schema.
        addRecipient(
          connectedSocket.userId || connectedSocket.roomUserId || connectedSocket.accountId,
          connectedSocket.presenceAccountId || connectedSocket.accountId || connectedSocket.roomAccountId || connectedSocket.userId,
          "User",
          "/default-avatar.png"
        );
      }

      let liveCount = 0;
      let queuedCount = 0;
      let skippedCount = 0;
      const recipients = Array.from(recipientsByAccount.values());
      for (let offset = 0; offset < recipients.length; offset += 100) {
        const batch = recipients.slice(offset, offset + 100);
        const results = await Promise.all(batch.map(async (recipient) => {
          const targetIds = [...new Set([recipient.userId, recipient.accountId].filter(Boolean))];
          const targetSockets = [...new Map(
            targetIds.flatMap(id => socketsByIdentity.get(id) || []).map(target => [target.id, target])
          ).values()];
          const recipientPayload = {
            ...payload,
            receiverId: recipient.userId,
            receiverAccountId: recipient.accountId,
            receiverName: recipient.name || "User",
            receiverPhoto: recipient.photo || "/default-avatar.png",
          };
          if (targetSockets.length) {
            for (const targetSocket of targetSockets) {
              targetSocket.emit("private_message", recipientPayload);
              targetSocket.emit("official_broadcast_message", recipientPayload);
            }
            return "live";
          }
          if (!redis) return "skipped";
          try {
            const queueKey = `private_messages:pending:${recipient.accountId || recipient.userId}`;
            await redis.rpush(queueKey, JSON.stringify(recipientPayload));
            await redis.expire(queueKey, 60 * 60 * 24 * 7);
            return "queued";
          } catch (queueError) {
            console.error("Could not queue official broadcast for active user:", queueError.message);
            return "skipped";
          }
        }));
        for (const result of results) {
          if (result === "live") liveCount += 1;
          else if (result === "queued") queuedCount += 1;
          else skippedCount += 1;
        }
      }

      const eligibleCount = recipientsByAccount.size;
      const deliveredCount = liveCount + queuedCount;
      reply({
        ok: skippedCount === 0,
        id: payload.id,
        deliveredCount,
        liveCount,
        queuedCount,
        skippedCount,
        eligibleCount,
        error: skippedCount ? `Could not queue ${skippedCount} active users. Check Redis and retry.` : undefined
      });
    } catch (error) {
      console.error("Official broadcast delivery failed:", error);
      reply({ ok: false, error: "Broadcast delivery failed on server. Please retry." });
    }
  });

  socket.on("official_message_history_request", () => {
    // History is device-local (index.db), so the server does not return database history.
    socket.emit("official_message_history_response", { messages: [] });
  });

  socket.on("disconnect", () => {
    const room = socket.roomId;
    // roomUsers is keyed by accountId, not necessarily the Firebase UID in roomUserId.
    const userId =
      socket.roomPresenceKey ||
      socket.roomAccountId ||
      socket.accountId ||
      socket.roomUserId ||
      socket.userId;

    if (room && userId) {
      // Closing the app/socket ends the room session and releases this user's
      // seat immediately. The socket-id guard prevents an older connection's
      // delayed disconnect from clearing a seat already rebound to a new socket.
      if (clearUserSeat(String(room), String(userId), String(socket.id))) {
        emitRoomSeats(String(room));
      }

      removeUserFromRoom(
        String(room),
        String(userId)
      );

      socket
        .to(`room:${room}`)
        .emit("room_user_offline", {
          roomId: String(room),
          userId: String(userId),
        });

      emitRoomPresence(room);
      emitUserRoomStatus(socket.roomUserId || userId, socket.roomAccountId || userId);
    }

    markUserOffline(socket);

    emitGlobalRoomPresence();

    console.log(
      "User disconnected:",
      socket.id
    );
  });
});



// ==============================================================
// BANS ENDPOINTS
// ==============================================================

app.get("/api/bans", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "DB not connected" });
    const bans = await db.collection("bans").find().toArray();
    res.json({ bans });
  } catch (err) {
    console.error("GET /api/bans error:", err);
    res.status(500).json({ error: "Internal error" });
  }
});

app.post("/api/bans", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "DB not connected" });
    const requesterId = String(req.headers["x-requester-id"] || "");
    const OFFICIAL_IDS = ["500001", "500002", "500003", "500004", "500005", "700001", "700002", "700003", "100002", "100003"];
    if (!OFFICIAL_IDS.includes(requesterId)) return res.status(403).json({ error: "Forbidden: Not an admin" });
    const data = req.body || {};
    const accountId = String(data.accountId || "").trim();
    if (!accountId) return res.status(400).json({ error: "Missing accountId" });
    const ban = { ...data, accountId, userId: String(data.userId || ""), description: String(data.description || "").trim(),
      deviceId: String(data.deviceId || ""), ipAddress: String(data.ipAddress || ""),
      banTime: Number(data.banTime || Date.now()), unbanTime: Number(data.unbanTime ?? -1) };
    if (ban.timeOption === "Device Ban" && !ban.deviceId && !ban.ipAddress) {
      return res.status(400).json({ error: "No registered device or IP is available for this user." });
    }
    await db.collection("bans").updateOne(
      ban.timeOption === "Device Ban" ? { accountId, timeOption: "Device Ban" } : { accountId },
      { $set: ban }, { upsert: true }
    );
    // Disconnect account sessions immediately; native clients also enforce the ban on their live session poll.
    if (ban.timeOption !== "Device Ban") {
      const sockets = await io.fetchSockets();
      for (const client of sockets) {
        const identities = [client.userId, client.accountId, client.roomUserId, client.roomAccountId, client.presenceAccountId]
          .map(value => String(value || ""));
        if (identities.includes(accountId) || (ban.userId && identities.includes(ban.userId))) {
          client.emit("banned_logout", { accountId, userId: ban.userId, reason: ban.description });
          client.disconnect(true);
        }
      }
    }
    io.emit("banned_logout", { accountId, userId: ban.userId, type: ban.type, timeOption: ban.timeOption, reason: ban.description });
    res.json({ success: true });
  } catch (err) {
    console.error("POST /api/bans error:", err);
    res.status(500).json({ error: "Internal error" });
  }
});

app.post("/api/bans/unban", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "DB not connected" });
    const requesterId = String(req.headers["x-requester-id"] || "");
    const OFFICIAL_IDS = ["500001", "500002", "500003", "500004", "500005", "700001", "700002", "700003", "100002", "100003"];
    if (!OFFICIAL_IDS.includes(requesterId)) return res.status(403).json({ error: "Forbidden: Not an admin" });
    const accountId = String(req.body?.accountId || "").trim();
    if (!accountId) return res.status(400).json({ error: "Missing accountId" });
    await db.collection("bans").deleteMany({ accountId });
    io.emit("ban_lifted", { accountId });
    res.json({ success: true });
  } catch (err) {
    console.error("POST /api/bans/unban error:", err);
    res.status(500).json({ error: "Internal error" });
  }
});

app.post("/api/check-ban", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "DB not connected" });
    const accountId = String(req.body?.accountId || "").trim();
    const deviceId = String(req.body?.deviceId || "").trim();
    const forwarded = String(req.headers["x-forwarded-for"] || "").split(",")[0].trim();
    const ipAddress = forwarded || String(req.socket?.remoteAddress || "").replace(/^::ffff:/, "");
    const candidates = await db.collection("bans").find({
      $or: [
        ...(accountId ? [{ accountId, timeOption: { $ne: "Device Ban" } }] : []),
        ...(deviceId ? [{ deviceId, timeOption: "Device Ban" }] : []),
        ...(ipAddress ? [{ ipAddress, timeOption: "Device Ban" }] : [])
      ]
    }).toArray();
    const now = Date.now();
    const active = candidates.find(ban => Number(ban.unbanTime) === -1 || Number(ban.unbanTime) > now);
    if (!active) return res.json({ banned: false });
    return res.json({ banned: true, banData: active, reason: String(active.description || "") });
  } catch (err) {
    console.error("POST /api/check-ban error:", err);
    res.status(500).json({ error: "Internal error" });
  }
});

// ==============================================================
 // DAILY CHECK-IN PERSISTENCE
 // Browser/WebView storage remains the fast local cache, while this
 // record survives APK uninstall/reinstall for the same user ID.
 // ==============================================================
const DAILY_CHECKIN_REWARDS = {
  1: { coins: 5000 },
  2: { coins: 5000 },
  3: { items: [{ itemId: "daily-frame-day3", name: "Daily Reward Frame", tab: "Avatar Frame", image: "file_00000000882882088d745d793bd43e06.png", durationDays: 2 }] },
  4: { coins: 10000 },
  5: { coins: 10000, items: [{ itemId: "daily-frame-day5", name: "Daily Reward Frame", tab: "Avatar Frame", image: "IMG_20260903_141944.png", durationDays: 1 }] },
  6: { coins: 10000, items: [{ itemId: "daily-theme-day6", name: "Daily Reward Theme", tab: "Theme", image: "IMG-20260903-WA0076.jpg", durationDays: 2 }] },
  7: { coins: 15000, items: [
    { itemId: "daily-frame-day7", name: "Big Reward Frame", tab: "Avatar Frame", image: "file_0000000044388211996656afc9ce9c03.png", durationDays: 3 },
    { itemId: "daily-room-theme-day7", name: "Big Reward Room Theme", tab: "Room Theme", image: "IMG-20260903-WA0077.jpg", durationDays: 3 }
  ] }
};
function indiaDateKey() {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Kolkata", year: "numeric", month: "2-digit", day: "2-digit"
  }).format(new Date());
}
app.get("/api/daily-checkin", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "GitHub storage is not connected" });
    const userId = String(req.query.userId || "").trim();
    if (!userId) return res.status(400).json({ error: "Missing userId" });
    const record = await db.collection("dailyCheckIns").findOne({ userId });
    // Repair older daily-check-in inventory rows that were incorrectly stored
    // as permanent. Expiry is anchored to the original grant time, not this GET.
    const dailyInventory = db.collection("storeInventory");
    for (const [rewardDay, reward] of Object.entries(DAILY_CHECKIN_REWARDS)) {
      for (const item of (reward.items || [])) {
        const durationDays = Math.max(1, Math.min(30, Number(item.durationDays) || 1));
        const existingItem = await dailyInventory.findOne({ userId, itemId: item.itemId, source: "daily_checkin" });
        if (!existingItem) continue;
        const grantedAt = Number(existingItem.purchasedAt) || Date.now();
        const expiresAt = grantedAt + durationDays * 24 * 60 * 60 * 1000;
        await dailyInventory.updateOne(
          { userId, itemId: item.itemId, source: "daily_checkin" },
          { $set: {
            duration: `${durationDays} Days`,
            expiresAt,
            ...(expiresAt <= Date.now() ? { equipped: false } : {})
          } }
        );
      }
    }
    const today = indiaDateKey();
    const claimedToday = String(record?.claimedDate || "") === today;
    res.json({
      success: true,
      currentDay: claimedToday
        ? Math.min(7, Math.max(1, Number(record?.lastRewardDay || 1)))
        : Math.min(7, Math.max(1, Number(record?.currentDay || 1))),
      claimedDate: String(record?.claimedDate || ""),
      claimedToday
    });
  } catch (err) {
    console.error("GET /api/daily-checkin error:", err);
    res.status(500).json({ error: "Internal error" });
  }
});
app.post("/api/daily-checkin", async (req, res) => {
  try {
    if (!db) return res.status(503).json({ error: "GitHub storage is not connected" });
    const userId = String(req.body?.userId || "").trim();
    if (!userId) return res.status(400).json({ error: "userId required" });

    const today = indiaDateKey();
    const checkins = db.collection("dailyCheckIns");
    await checkins.updateOne(
      { userId },
      { $setOnInsert: { userId, currentDay: 1, claimedDate: "" } },
      { upsert: true }
    );
    const existing = await checkins.findOne({ userId });
    const alreadyClaimed = String(existing?.claimedDate || "") === today;
    const day = alreadyClaimed
      ? Math.min(7, Math.max(1, Number(existing?.lastRewardDay || existing?.currentDay || 1)))
      : Math.min(7, Math.max(1, Number(existing?.currentDay || 1)));
    const reward = DAILY_CHECKIN_REWARDS[day] || {};
    const creditKey = "daily-checkin:" + today + ":day:" + day;

    // Credit first with a deterministic idempotency key stored on the canonical
    // users document. A retry repairs a previous interrupted claim without
    // crediting twice, even if the check-in marker was already written.
    let coinsAwarded = 0;
    if (Number(reward.coins || 0) > 0) {
      const walletTransactions = db.collection("walletTransactions");
      const priorCredit = await walletTransactions.findOne({
        userId, type: "daily_checkin", dateKey: today, day
      });
      if (priorCredit) {
        // Older successful claims wrote this transaction only after wallet credit.
        // Migrate its idempotency marker without awarding the same reward twice.
        await db.collection("users").updateOne(
          walletUserQuery(userId), { $addToSet: { dailyCheckInCredits: creditKey } }
        );
      } else {
        const creditedNow = await creditWalletOnce(userId, Number(reward.coins), creditKey);
        if (creditedNow) coinsAwarded = Number(reward.coins);
      }
      await walletTransactions.updateOne(
        { userId, type: "daily_checkin", dateKey: today, day },
        { $setOnInsert: {
          userId, type: "daily_checkin", amount: Number(reward.coins),
          day, dateKey: today, creditKey, createdAt: Date.now()
        } },
        { upsert: true }
      );
    }

    if (!alreadyClaimed) {
      const nextDay = day === 7 ? 1 : day + 1;
      const claim = await checkins.updateOne(
        { userId, claimedDate: { $ne: today } },
        { $set: { claimedDate: today, currentDay: nextDay, lastRewardDay: day, updatedAt: Date.now() } }
      );
      if (!claim.modifiedCount) {
        const latest = await checkins.findOne({ userId });
        if (String(latest?.claimedDate || "") !== today) {
          throw new Error("Daily check-in claim could not be finalized");
        }
      }
    }

    if (!alreadyClaimed && Array.isArray(reward.items)) {
      const inventory = db.collection("storeInventory");
      for (const item of reward.items) {
        // One inventory grant per user, reward item, and India-local claim date.
        // Repeated POST retries for today's completed claim cannot refresh/regrant it.
        const durationDays = Math.max(1, Math.min(30, Number(item.durationDays) || 1));
        const grantedAt = Date.now();
        const expiresAt = grantedAt + durationDays * 24 * 60 * 60 * 1000;
        const { durationDays: _durationDays, ...inventoryItem } = item;
        await inventory.updateOne(
          { userId, itemId: item.itemId, source: "daily_checkin", claimDate: today },
          {
            $setOnInsert: {
              ...inventoryItem,
              itemId: item.itemId,
              userId,
              duration: `${durationDays} Days`,
              purchasedAt: grantedAt,
              expiresAt,
              source: "daily_checkin",
              claimDate: today,
              rewardDay: day,
              price: 0,
              equipped: false
            }
          },
          { upsert: true }
        );
      }
    }

    const nextDay = day === 7 ? 1 : day + 1;
    const balance = await walletBalance(userId);
    res.set("Cache-Control", "no-store");
    return res.json({
      success: true,
      alreadyClaimed,
      day,
      currentDay: alreadyClaimed ? day : nextDay,
      claimedDate: today,
      coinsAwarded,
      itemsAwarded: reward.items || [],
      balance
    });
  } catch (err) {
    console.error("POST /api/daily-checkin error:", err);
    res.status(500).json({ error: "Could not claim daily reward" });
  }
});

const PORT = process.env.PORT || 10000;

app.get("/health", (_req, res) => {
  res.status(200).json({
    status: "ok",
    service: "Zyora Backend",
    socket: "ready",
    database: db ? "github-database-connected" : "github-database-unavailable",
    imageStorage: mediaDb ? "mongodb-connected" : (process.env.MONGODB_URI || process.env.MONGO_URL ? "mongodb-connecting" : "mongodb-uri-missing"),
  });
});

let githubConnectInProgress = false;
async function connectGitHubDatabase() {
  if (githubConnectInProgress || db) return;
  githubConnectInProgress = true;
  try {
    await databaseClient.connect();
    db = databaseClient.db();
    console.log("GitHub document database ready");
    // Lucky Bags are intentionally not restored from persistent storage.
    // Their active state is server-memory only; Owner history is browser IndexedDB.
  } catch (error) {
    console.error("GitHub database connection/restore failed:", error.message);
  } finally {
    githubConnectInProgress = false;
  }
}
function startGitHubRetryLoop() {
  void connectGitHubDatabase();
  const retryTimer = setInterval(() => { if (!db) void connectGitHubDatabase(); }, 5000);
  if (typeof retryTimer.unref === "function") retryTimer.unref();
}
server.listen(PORT, "0.0.0.0", () => {
  console.log(`Zyora Backend listening on port ${PORT}`);
  startGitHubRetryLoop();
  void connectMediaMongo();
});
