"use client";
import React, { useEffect, useState } from "react";
import { socket } from "@/src/lib/socket";

export const ROOM_API_BASE = "https://zyora-server-emo9.onrender.com";

// User DPs returned by the API may be server-relative paths. Resolve them
// against the active Render backend, not the GitHub Pages/Owner Panel origin.
export const ownerUserImageValue = (user: any): unknown => {
  const readImage = (value: any, depth = 0): string => {
    if (typeof value === "string") {
      const image = value.trim();
      return image && image !== "null" && image !== "undefined" ? image : "";
    }
    if (!value || typeof value !== "object" || depth >= 3) return "";
    for (const key of ["url", "uri", "src", "href", "path", "downloadURL", "downloadUrl", "image", "photo", "avatar"]) {
      const found = readImage(value[key], depth + 1);
      if (found) return found;
    }
    return "";
  };
  const candidates = [
    user?.image, user?.dp, user?.profilePicture, user?.profilePic, user?.profilePhoto,
    user?.photo, user?.photoURL, user?.photoUrl, user?.avatar, user?.avatarUrl,
    user?.profileImage, user?.profileImageUrl, user?.profile_image, user?.imageUrl,
    user?.picture, user?.pictureUrl, user?.profile?.image, user?.profile?.avatar,
    user?.profile?.photo, user?.profile?.photoURL, user?.profile?.picture,
    user?.userData?.image, user?.userData?.avatar, user?.userData?.photo,
    user?.userData?.photoURL, user?.userData?.profileImage, user?.userData?.picture
  ];
  for (const candidate of candidates) {
    const image = readImage(candidate);
    if (image) return image;
  }
  return "";
};

export const ownerUserImageUrl = (value: unknown): string => {
  const image = typeof value === "string" ? value.trim() : "";
  if (!image || image === "null" || image === "undefined") return "";
  if (/^(data:|blob:)/i.test(image)) return image;
  if (image.startsWith("//")) return `https:${image}`;
  if (/^https?:\/\//i.test(image)) {
    try {
      const parsed = new URL(image);
      if (/^zyora-server(?:-[^.]+)?\.onrender\.com$/i.test(parsed.hostname)) {
        return `${ROOM_API_BASE}${parsed.pathname}${parsed.search}${parsed.hash}`;
      }
      return image;
    } catch { return image; }
  }
  return `${ROOM_API_BASE}/${image.replace(/^\/+/, "")}`;
};

// ==============================================================
// INDEXEDDB HELPERS
// ==============================================================
export const loadAllFeedbacksFromIndexedDB = async (): Promise<any[]> => {
  if (typeof window === 'undefined') return [];
  return new Promise((resolve) => {
    try {
      const request = indexedDB.open("HurryFeedbackDB", 1);
      request.onerror = () => resolve([]);
      request.onupgradeneeded = (e: any) => {
        const db = e.target.result;
        if (!db.objectStoreNames.contains("userFeedbacks")) {
          db.createObjectStore("userFeedbacks", { keyPath: "id" });
        }
      };
      request.onsuccess = () => {
        const db = request.result;
        if (!db.objectStoreNames.contains("userFeedbacks")) {
          db.close();
          resolve([]);
          return;
        }
        const transaction = db.transaction(["userFeedbacks"], "readonly");
        const store = transaction.objectStore("userFeedbacks");
        const getAllReq = store.getAll();
        getAllReq.onsuccess = () => {
          db.close();
          resolve(getAllReq.result || []);
        };
        getAllReq.onerror = () => {
          db.close();
          resolve([]);
        };
      };
    } catch (err) {
      resolve([]);
    }
  });
};

export const saveFeedbackToIndexedDB = async (feedbackData: any) => {
  if (typeof window === 'undefined' || !feedbackData?.id) return;
  try {
    const db = await new Promise<IDBDatabase>((resolve, reject) => {
      const request = indexedDB.open("HurryFeedbackDB", 1);
      request.onerror = () => reject(request.error);
      request.onsuccess = () => resolve(request.result);
      request.onupgradeneeded = (e: any) => {
        const database = e.target.result;
        if (!database.objectStoreNames.contains("userFeedbacks")) {
          database.createObjectStore("userFeedbacks", { keyPath: "id" });
        }
      };
    });
    const transaction = db.transaction(["userFeedbacks"], "readwrite");
    const store = transaction.objectStore("userFeedbacks");
    store.put(feedbackData);
    publishOwnerSharedRecord("userFeedbacks", feedbackData);
    db.close();
  } catch (err) {
    console.error("Error saving user feedback to IndexedDB:", err);
  }
};

export const loadAllSupportChatsFromIndexedDB = async (): Promise<any[]> => {
  if (typeof window === 'undefined') return [];
  return new Promise((resolve) => {
    try {
      const request = indexedDB.open("HurrySupportDB", 1);
      request.onerror = () => resolve([]);
      request.onupgradeneeded = (e: any) => {
        const db = e.target.result;
        if (!db.objectStoreNames.contains("supportChats")) {
          db.createObjectStore("supportChats", { keyPath: "userId" });
        }
      };
      request.onsuccess = () => {
        const db = request.result;
        if (!db.objectStoreNames.contains("supportChats")) {
          db.close();
          resolve([]);
          return;
        }
        const transaction = db.transaction(["supportChats"], "readonly");
        const store = transaction.objectStore("supportChats");
        const getAllReq = store.getAll();
        getAllReq.onsuccess = () => {
          db.close();
          resolve(getAllReq.result || []);
        };
        getAllReq.onerror = () => {
          db.close();
          resolve([]);
        };
      };
    } catch (err) {
      resolve([]);
    }
  });
};

export const saveSupportChatToIndexedDB = async (chatData: any) => {
  if (typeof window === 'undefined' || !chatData?.userId) return;
  try {
    const db = await new Promise<IDBDatabase>((resolve, reject) => {
      const request = indexedDB.open("HurrySupportDB", 1);
      request.onerror = () => reject(request.error);
      request.onsuccess = () => resolve(request.result);
      request.onupgradeneeded = (e: any) => {
        const database = e.target.result;
        if (!database.objectStoreNames.contains("supportChats")) {
          database.createObjectStore("supportChats", { keyPath: "userId" });
        }
      };
    });
    const transaction = db.transaction(["supportChats"], "readwrite");
    const store = transaction.objectStore("supportChats");
    store.put(chatData);
    publishOwnerSharedRecord("supportChats", chatData);
    db.close();
  } catch (err) {
    console.error("Error saving support chat to IndexedDB:", err);
  }
};

// ==============================================================

// ==============================================================
 // OWNER PRIVATE CHAT — browser IndexedDB only (no MongoDB)
export const OWNER_PRIVATE_CHAT_DB = "ZyoraPrivateMessagesDB";
export const OWNER_PRIVATE_CHAT_STORE = "privateMessages";
export const openOwnerPrivateChatDB = (): Promise<IDBDatabase> => new Promise((resolve, reject) => {
  if (typeof window === "undefined" || !window.indexedDB) return reject(new Error("IndexedDB unavailable"));
  const request = indexedDB.open(OWNER_PRIVATE_CHAT_DB, 1);
  request.onupgradeneeded = () => {
    if (!request.result.objectStoreNames.contains(OWNER_PRIVATE_CHAT_STORE)) {
      request.result.createObjectStore(OWNER_PRIVATE_CHAT_STORE, { keyPath: "id" });
    }
  };
  request.onsuccess = () => resolve(request.result);
  request.onerror = () => reject(request.error || new Error("Could not open private chat IndexedDB"));
});
export const loadOwnerPrivateMessagesFromIndexedDB = async (): Promise<any[]> => {
  const db = await openOwnerPrivateChatDB();
  try {
    return await new Promise<any[]>((resolve, reject) => {
      const request = db.transaction(OWNER_PRIVATE_CHAT_STORE, "readonly").objectStore(OWNER_PRIVATE_CHAT_STORE).getAll();
      request.onsuccess = () => resolve(Array.isArray(request.result) ? request.result : []);
      request.onerror = () => reject(request.error);
    });
  } finally { db.close(); }
};
export const saveOwnerPrivateMessagesToIndexedDB = async (messages: any[]): Promise<void> => {
  if (!Array.isArray(messages) || !messages.length) return;
  const db = await openOwnerPrivateChatDB();
  try {
    await new Promise<void>((resolve, reject) => {
      const transaction = db.transaction(OWNER_PRIVATE_CHAT_STORE, "readwrite");
      const store = transaction.objectStore(OWNER_PRIVATE_CHAT_STORE);
      messages.forEach((message) => {
        if (!message) return;
        const id = String(message.id || `${message.senderId || ""}_${message.timestamp || 0}`);
        const normalized = { ...message, id };
        store.put(normalized);
        publishOwnerSharedRecord("privateMessages", normalized);
      });
      transaction.oncomplete = () => resolve();
      transaction.onerror = () => reject(transaction.error);
      transaction.onabort = () => reject(transaction.error || new Error("Private chat IndexedDB save aborted"));
    });
  } finally { db.close(); }
};

// ==============================================================
// ==============================================================
// MASTER WALLET HISTORY — IndexedDB only
// ==============================================================
export const LUCKY_BAG_DB = "ZyoraOwnerLuckyBagDB";
export const LUCKY_BAG_STORE = "transactions";
export const openLuckyBagDB = (): Promise<IDBDatabase> => new Promise((resolve, reject) => {
  if (typeof window === "undefined" || !window.indexedDB) return reject(new Error("IndexedDB unavailable"));
  const request = window.indexedDB.open(LUCKY_BAG_DB, 1);
  request.onupgradeneeded = () => {
    if (!request.result.objectStoreNames.contains(LUCKY_BAG_STORE)) request.result.createObjectStore(LUCKY_BAG_STORE, { keyPath: "id" });
  };
  request.onsuccess = () => resolve(request.result);
  request.onerror = () => reject(request.error || new Error("Could not open Lucky Bag history"));
});
export const loadLuckyBagHistory = async (): Promise<any[]> => {
  try {
    const db = await openLuckyBagDB();
    const rows = await new Promise<any[]>((resolve, reject) => {
      const request = db.transaction(LUCKY_BAG_STORE, "readonly").objectStore(LUCKY_BAG_STORE).getAll();
      request.onsuccess = () => resolve(Array.isArray(request.result) ? request.result : []);
      request.onerror = () => reject(request.error);
    });
    db.close();
    return rows.sort((x, y) => Number(y.createdAt || 0) - Number(x.createdAt || 0));
  } catch (error) { console.error("Lucky Bag IndexedDB history load failed:", error); return []; }
};
export const saveLuckyBagHistory = async (record: any): Promise<void> => {
  if (!record?.id || !record?.userId || !record?.type) return;
  const db = await openLuckyBagDB();
  await new Promise<void>((resolve, reject) => {
    const transaction = db.transaction(LUCKY_BAG_STORE, "readwrite");
    const normalized = { id: String(record.id), userId: String(record.userId), type: String(record.type), amount: Number(record.amount || 0), bagId: String(record.bagId || ""), createdAt: Number(record.createdAt || Date.now()) };
    transaction.objectStore(LUCKY_BAG_STORE).put(normalized);
    publishOwnerSharedRecord("transactions", normalized);
    transaction.oncomplete = () => resolve();
    transaction.onerror = () => reject(transaction.error);
    transaction.onabort = () => reject(transaction.error || new Error("Lucky Bag history save aborted"));
  });
  db.close();
};

export const MASTER_WALLET_DB = "ZyoraMasterWalletDB";
export const MASTER_WALLET_STORE = "transferHistory";

export const openMasterWalletDB = (): Promise<IDBDatabase> => new Promise((resolve, reject) => {
  if (typeof window === "undefined" || !window.indexedDB) return reject(new Error("IndexedDB unavailable"));
  const request = window.indexedDB.open(MASTER_WALLET_DB, 1);
  request.onupgradeneeded = () => {
    if (!request.result.objectStoreNames.contains(MASTER_WALLET_STORE)) {
      request.result.createObjectStore(MASTER_WALLET_STORE, { keyPath: "id" });
    }
  };
  request.onsuccess = () => resolve(request.result);
  request.onerror = () => reject(request.error || new Error("Could not open wallet history"));
});

export const loadMasterWalletHistory = async (): Promise<any[]> => {
  try {
    const db = await openMasterWalletDB();
    const rows = await new Promise<any[]>((resolve, reject) => {
      const request = db.transaction(MASTER_WALLET_STORE, "readonly").objectStore(MASTER_WALLET_STORE).getAll();
      request.onsuccess = () => resolve(Array.isArray(request.result) ? request.result : []);
      request.onerror = () => reject(request.error);
    });
    db.close();
    return rows.sort((a, b) => Number(b.timestamp || 0) - Number(a.timestamp || 0));
  } catch (error) {
    console.error("Master wallet IndexedDB history load failed:", error);
    return [];
  }
};

export const saveMasterWalletHistory = async (record: any): Promise<void> => {
  if (!record?.id || !record?.userId || !Number.isSafeInteger(Number(record.amount)) || Number(record.amount) <= 0) {
    throw new Error("Invalid master wallet history record");
  }
  const db = await openMasterWalletDB();
  await new Promise<void>((resolve, reject) => {
    const transaction = db.transaction(MASTER_WALLET_STORE, "readwrite");
    const normalized = { id: String(record.id), userId: String(record.userId), accountId: String(record.accountId || ""), name: String(record.name || "User"), avatar: String(record.avatar || ""), destinationWallet: record.destinationWallet === "coins" ? "coins" : "seller", amount: Number(record.amount), timestamp: Number(record.timestamp || Date.now()), status: "completed" };
    transaction.objectStore(MASTER_WALLET_STORE).put(normalized);
    publishOwnerSharedRecord("transferHistory", normalized);
    transaction.oncomplete = () => resolve();
    transaction.onerror = () => reject(transaction.error);
    transaction.onabort = () => reject(transaction.error || new Error("History save aborted"));
  });
  db.close();
};

export const INVITE_BIND_DB = "ZyoraOwnerInviteDB";
export const openInviteBindDB = (): Promise<IDBDatabase> => new Promise((resolve, reject) => {
  const request = indexedDB.open(INVITE_BIND_DB, 1);
  request.onupgradeneeded = () => { if (!request.result.objectStoreNames.contains("bindUserIds")) request.result.createObjectStore("bindUserIds", { keyPath: "id" }); };
  request.onsuccess = () => resolve(request.result);
  request.onerror = () => reject(request.error || new Error("Invite IndexedDB unavailable"));
});
export const saveInviteBindIds = async (rows: any[]) => {
  const db = await openInviteBindDB();
  try { await new Promise<void>((resolve, reject) => {
    const tx = db.transaction("bindUserIds", "readwrite");
    rows.forEach(row => { if (row?.id && row?.inviterId) { const normalized = { id: String(row.id), inviterId: String(row.inviterId), timestamp: Number(row.timestamp || Date.now()) }; tx.objectStore("bindUserIds").put(normalized); publishOwnerSharedRecord("bindUserIds", normalized); } });
    tx.oncomplete = () => resolve(); tx.onerror = () => reject(tx.error); tx.onabort = () => reject(tx.error);
  }); } finally { db.close(); }
};
export const loadInviteBindIds = async (): Promise<any[]> => {
  const db = await openInviteBindDB();
  try { return await new Promise((resolve, reject) => {
    const request = db.transaction("bindUserIds", "readonly").objectStore("bindUserIds").getAll();
    request.onsuccess = () => resolve(Array.isArray(request.result) ? request.result.sort((a: any,b: any) => Number(b.timestamp)-Number(a.timestamp)) : []);
    request.onerror = () => reject(request.error);
  }); } finally { db.close(); }
};





// Shared Owner Panel IndexedDB replication. IndexedDB remains a local cache;
// the authenticated backend collection is the cross-device source of truth.
export const OWNER_SHARED_DB_STORES = [
  { db: "HurryFeedbackDB", store: "userFeedbacks", key: "id" },
  { db: "HurrySupportDB", store: "supportChats", key: "userId" },
  { db: "ZyoraPrivateMessagesDB", store: "privateMessages", key: "id" },
  { db: "ZyoraOwnerLuckyBagDB", store: "transactions", key: "id" },
  { db: "ZyoraMasterWalletDB", store: "transferHistory", key: "id" },
  { db: "ZyoraOwnerInviteDB", store: "bindUserIds", key: "id" },
  { db: "ZyoraReportsDB", store: "userReports", key: "id" },
] as const;

export const readOwnerSharedStore = async (config: typeof OWNER_SHARED_DB_STORES[number]): Promise<any[]> => {
  if (typeof window === "undefined" || !window.indexedDB) return [];
  return new Promise((resolve) => {
    const request = window.indexedDB.open(config.db, 1);
    request.onerror = () => resolve([]);
    request.onupgradeneeded = () => {
      if (!request.result.objectStoreNames.contains(config.store)) {
        request.result.createObjectStore(config.store, { keyPath: config.key });
      }
    };
    request.onsuccess = () => {
      const database = request.result;
      if (!database.objectStoreNames.contains(config.store)) { database.close(); resolve([]); return; }
      const read = database.transaction(config.store, "readonly").objectStore(config.store).getAll();
      read.onsuccess = () => { const rows = Array.isArray(read.result) ? read.result : []; database.close(); resolve(rows); };
      read.onerror = () => { database.close(); resolve([]); };
    };
  });
};

export const writeOwnerSharedStore = async (config: typeof OWNER_SHARED_DB_STORES[number], rows: any[]): Promise<void> => {
  if (typeof window === "undefined" || !window.indexedDB || !Array.isArray(rows) || !rows.length) return;
  await new Promise<void>((resolve) => {
    const request = window.indexedDB.open(config.db, 1);
    request.onerror = () => resolve();
    request.onupgradeneeded = () => {
      if (!request.result.objectStoreNames.contains(config.store)) request.result.createObjectStore(config.store, { keyPath: config.key });
    };
    request.onsuccess = () => {
      const database = request.result;
      const tx = database.transaction(config.store, "readwrite");
      const store = tx.objectStore(config.store);
      rows.forEach((row) => {
        if (!row || row[config.key] == null) return;
        const lookup = store.get(row[config.key]);
        lookup.onsuccess = () => {
          const current = lookup.result;
          const incomingVersion = Number(row.updatedAt || row.timestamp || row.createdAt || 0);
          const currentVersion = Number(current?.updatedAt || current?.timestamp || current?.createdAt || 0);
          if (!current || incomingVersion >= currentVersion) store.put(row);
        };
      });
      tx.oncomplete = () => { database.close(); resolve(); };
      tx.onerror = () => { database.close(); resolve(); };
      tx.onabort = () => { database.close(); resolve(); };
    };
  });
};

export const publishOwnerSharedRecord = (store: string, record: any) => {
  if (!record || !socket.connected) return;
  const updatedAt = Date.now();
  socket.emit("owner_shared_records_upsert", {
    records: [{ store, record: { ...record, updatedAt }, updatedAt }]
  });
};

// TYPES & DATA
// ==============================================================
export interface UserRecord {
  id: string;
  name: string;
  username: string;
  hurryId: string;
  email: string;
  role: string;
  image?: string;
  registerTime?: string | number;
  lastLoginAt?: string | number;
  longId?: string;
  appLongId?: string;
  vipId?: string;
  vipIdDays?: number;
  vipIdExpiresAt?: number;
  vipIdBadge?: boolean;
  uid?: string;
  appShortId?: string;
  country?: string;
  accountStatus?: string;
  deviceName?: string;
  ipAddress?: string;
}

export const fallbackUsers: UserRecord[] = [];

// User membership is always fetched from MongoDB; never retain a stale user snapshot.

export const AVAILABLE_TAGS = [
  { id: 'adminTag', name: 'Admin', emoji: '🛡️' },
  { id: 'officialTag', name: 'Official', emoji: '✅' },
  { id: 'vipTag', name: 'VIP', emoji: '⭐' },
  { id: 'premiumTag', name: 'Premium', emoji: '💎' },
];

export const ALL_STORE_THEMES = [
  { id: "t1", name: "Seafood Deluxe", image: "/IMG-20260904-WA0004.jpg", category: "Theme", stars: 4, price: "2,700,000", duration: "30D" },
  { id: "t2", name: "Night Sky Aurora", image: "/IMG-20260904-WA0005.jpg", category: "Theme", stars: 5, price: "2,400,000", duration: "30D" },
  { id: "t3", name: "Seafood Coral", image: "/IMG-20260904-WA0006.jpg", category: "Theme", stars: 4, price: "2,700,000", duration: "30D" },
  { id: "t4", name: "Night Sky Galaxy", image: "/IMG-20260904-WA0007.jpg", category: "Theme", stars: 5, price: "2,400,000", duration: "30D" },
  { id: "t5", name: "Seafood Lagoon", image: "/IMG-20260904-WA0040.jpg", category: "Theme", stars: 4, price: "2,700,000", duration: "30D" },
  { id: "t6", name: "Night Sky Midnight", image: "/IMG-20260904-WA0041.jpg", category: "Theme", stars: 5, price: "2,400,000", duration: "30D" },
];

export const ALL_GIFTS = [
  { id: 1, name: "Rose", coins: 10, image: "/IMG_20260815_103351.jpg", type: "Hot" },
  { id: 2, name: "Heart", coins: 99, image: "/IMG_20260815_103351.jpg", type: "Hot" },
  { id: 3, name: "Car", coins: 500, image: "/IMG_20260815_103351.jpg", type: "Hot" },
  { id: 4, name: "Crown", coins: 1000, image: "/IMG_20260815_103351.jpg", type: "Hot" },
  { id: 5, name: "Rocket", coins: 2000, image: "/IMG_20260815_103351.jpg", type: "Hot" },
  { id: 6, name: "Castle", coins: 5000, image: "/IMG_20260815_103351.jpg", type: "Hot" },
  { id: 7, name: "Diamond", coins: 10000, image: "/IMG_20260815_103351.jpg", type: "Hot" },
  { id: 8, name: "Yacht", coins: 20000, image: "/IMG_20260815_103351.jpg", type: "Hot" },
  { id: 9, name: "Plane", coins: 50000, image: "/IMG_20260815_103351.jpg", type: "Hot" },
  { id: 10, name: "Island", coins: 100000, image: "/IMG_20260815_103351.jpg", type: "Hot" },
  { id: 11, name: "Star", coins: 500000, image: "/IMG_20260815_103351.jpg", type: "Hot" },
  { id: 12, name: "Galaxy", coins: 1000000, image: "/IMG_20260815_103351.jpg", type: "Hot" },
  { id: 101, name: "Kiss", coins: 1999, image: "/IMG_20260906_000443.png", type: "Lucky" },
  { id: 102, name: "Nut", coins: 3999, image: "/IMG_20260906_000508.png", type: "Lucky" },
  { id: 103, name: "Mahjong", coins: 5999, image: "/IMG_20260906_000521.png", type: "Lucky" },
  { id: 104, name: "Clover", coins: 4250, image: "/IMG_20260906_000541.png", type: "Lucky" },
  { id: 105, name: "Charm", coins: 7000, image: "/IMG_20260906_000624.png", type: "Lucky" },
  { id: 106, name: "Bouquet", coins: 10999, image: "/IMG_20260906_000643.png", type: "Lucky" },
  { id: 107, name: "Leaves", coins: 6799, image: "/IMG_20260906_000713.png", type: "Lucky" },
  { id: 108, name: "Crystal", coins: 2999, image: "/IMG_20260906_000756.png", type: "Lucky" },
  { id: 109, name: "Candy", coins: 15499, image: "/IMG_20260906_000814.png", type: "Lucky" },
  { id: 110, name: "Pop", coins: 4000, image: "/IMG_20260906_000832.png", type: "Lucky" },
  { id: 111, name: "Scarecrow", coins: 7500, image: "/IMG_20260906_000850.png", type: "Lucky" },
];

export const FRUIT_DETAILS: Record<number, { name: string; emoji: string; img: string; mult: string }> = {
  0: { name: 'Apple', emoji: '🍎', img: '/IMG_20260908_192143.png', mult: '5x' },
  1: { name: 'Orange', emoji: '🍊', img: '/IMG_20260908_192120.png', mult: '10x' },
  2: { name: 'Grapes', emoji: '🍇', img: '/IMG_20260908_191941.png', mult: '5x' },
  3: { name: 'Watermelon', emoji: '🍉', img: '/IMG_20260908_192013.png', mult: '10x' },
  5: { name: 'Strawberry', emoji: '🍓', img: '/IMG_20260908_192050.png', mult: '15x' },
  6: { name: 'Banana', emoji: '🍌', img: '/IMG_20260908_191930.png', mult: '5x' },
  7: { name: 'Peach', emoji: '🍑', img: '/IMG_20260908_191906.png', mult: '15x' },
  8: { name: 'Pineapple', emoji: '🍍', img: '/IMG_20260908_192203.png', mult: '5x' },
  10: { name: 'BAR 100x', emoji: '🎰', img: '/IMG_20260910_114515.png', mult: '100x' },
  11: { name: 'BAR 50x', emoji: '💎', img: '/IMG_20260910_114613.png', mult: '50x' },
};

export const WILD_DETAILS: Record<number, { name: string; emoji: string; img: string; mult: string }> = {
  0: { name: 'Lion', emoji: '🦁', img: '/IMG_20260908_192143.png', mult: '5x' },
  1: { name: 'Tiger', emoji: '🐯', img: '/IMG_20260908_192120.png', mult: '10x' },
  2: { name: 'Bear', emoji: '🐻', img: '/IMG_20260908_191941.png', mult: '5x' },
  3: { name: 'Wolf', emoji: '🐺', img: '/IMG_20260908_192013.png', mult: '10x' },
  5: { name: 'Elephant', emoji: '🐘', img: '/IMG_20260908_192050.png', mult: '15x' },
  6: { name: 'Eagle', emoji: '🦅', img: '/IMG_20260908_191930.png', mult: '5x' },
  7: { name: 'Rhino', emoji: '🦏', img: '/IMG_20260908_191906.png', mult: '15x' },
  8: { name: 'Leopard', emoji: '🐆', img: '/IMG_20260908_192203.png', mult: '5x' },
  10: { name: 'Golden Dragon', emoji: '🐉', img: '/IMG_20260910_114515.png', mult: '100x' },
  11: { name: 'Phoenix', emoji: '🔥', img: '/IMG_20260910_114613.png', mult: '50x' },
};

// ==============================================================
export function OwnerCustomRoomThemes({ ownerSessionToken }: { ownerSessionToken: string }) {
  const [items, setItems] = useState<any[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState<string>("");
  const [error, setError] = useState("");
  const load = async () => {
    try {
      const response = await fetch(`${ROOM_API_BASE}/api/owner/custom-room-themes`, { headers: { Authorization: `Bearer ${ownerSessionToken}` }, cache: "no-store" });
      const data = await response.json();
      if (!response.ok) throw new Error(data.error || "Could not load theme requests");
      setItems(Array.isArray(data.items) ? data.items : []);
      setError("");
    } catch (e: any) { setError(e?.message || "Theme requests unavailable"); }
    finally { setLoading(false); }
  };
  useEffect(() => { void load(); }, [ownerSessionToken]);
  const approve = async (id: string) => {
    if (busy) return;
    setBusy(id);
    try {
      const response = await fetch(`${ROOM_API_BASE}/api/owner/custom-room-themes/${encodeURIComponent(id)}/approve`, {
        method: "POST", headers: { "Content-Type": "application/json", Authorization: `Bearer ${ownerSessionToken}` }, body: "{}"
      });
      const data = await response.json();
      if (!response.ok || !data.success) throw new Error(data.error || "Approval failed");
      setItems(previous => previous.filter(item => item.id !== id));
    } catch (e: any) { setError(e?.message || "Approval failed"); }
    finally { setBusy(""); }
  };
  return (
    <section className="mt-8">
      <div className="flex items-center justify-between mb-4 border-b border-slate-200 pb-3">
        <h3 className="text-lg font-bold text-slate-800">Custom Room Theme Requests</h3>
        <button onClick={() => { setLoading(true); void load(); }} className="rounded-lg border border-slate-200 px-3 py-2 text-xs font-bold text-slate-600">Refresh</button>
      </div>
      {error && <p className="mb-3 text-sm text-red-600">{error}</p>}
      {loading ? <p className="py-8 text-center text-sm text-slate-400">Loading requests...</p> :
        items.length === 0 ? <p className="rounded-xl border border-slate-100 bg-white py-8 text-center text-sm text-slate-400">No pending custom themes</p> :
        <div className="flex flex-col gap-2">
          <div className="hidden md:flex items-center gap-4 rounded-xl bg-slate-100 px-5 py-3 text-[11px] font-extrabold uppercase tracking-wider text-slate-500">
            <span className="w-10">Image</span><span className="flex-1">User / Theme</span><span className="w-32">Coins</span><span className="w-28 text-right">Action</span>
          </div>
          {items.map(item => (
            <div key={item.id} className="flex flex-col gap-3 rounded-xl border border-slate-100 bg-white px-4 py-4 md:flex-row md:items-center md:gap-4 md:px-5">
              <img src={item.image} alt={item.name} className="h-16 w-12 rounded-lg border border-slate-200 object-cover" />
              <div className="min-w-0 flex-1">
                <div className="flex items-center gap-2">
                  <img src={ownerUserImageUrl(item.userAvatar) || "/default-avatar.png"} alt={item.userName || "User"} className="h-8 w-8 rounded-full border border-slate-200 object-cover" />
                  <div className="min-w-0">
                    <p className="truncate text-sm font-bold text-slate-800">{item.userName || "User"} · {item.name}</p>
                    <p className="text-xs text-slate-500">ID: {item.userId} · {new Date(item.createdAt).toLocaleString()}</p>
                  </div>
                </div>
              </div>
              <div className="w-32 text-sm font-bold text-slate-700">🪙 {Number(item.price || 0).toLocaleString("en-IN")}</div>
              <button disabled={busy !== ""} onClick={() => void approve(item.id)} className="rounded-lg bg-[#197477] px-5 py-2.5 text-sm font-bold text-white disabled:opacity-50">{busy === item.id ? "Approving..." : "Approve"}</button>
            </div>
          ))}
        </div>
      }
    </section>
  );
}
