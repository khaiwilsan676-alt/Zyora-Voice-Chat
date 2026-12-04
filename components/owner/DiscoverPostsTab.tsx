'use client';

import React, { useCallback, useEffect, useState } from 'react';
import { socket } from '@/src/lib/socket';

type DiscoverPost = {
  id: string;
  authorId?: string;
  authorName?: string;
  images?: string[];
  text?: string;
  createdAt?: number;
};

const DB_NAME = 'zyora-owner-discover';
const STORE_NAME = 'posts';
const MAX_POSTS = 20;
const POST_TTL_MS = 24 * 60 * 60 * 1000;

function openDiscoverDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(DB_NAME, 1);
    request.onupgradeneeded = () => {
      const db = request.result;
      if (!db.objectStoreNames.contains(STORE_NAME)) db.createObjectStore(STORE_NAME, { keyPath: 'id' });
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

async function readLocalPosts(): Promise<DiscoverPost[]> {
  const db = await openDiscoverDb();
  return new Promise((resolve, reject) => {
    const request = db.transaction(STORE_NAME, 'readonly').objectStore(STORE_NAME).getAll();
    request.onsuccess = () => {
      const cutoff = Date.now() - POST_TTL_MS;
      resolve((request.result as DiscoverPost[])
        .filter((post) => Number(post.createdAt || 0) >= cutoff)
        .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0))
        .slice(0, MAX_POSTS));
      db.close();
    };
    request.onerror = () => { db.close(); reject(request.error); };
  });
}

async function saveLocalPosts(posts: DiscoverPost[]) {
  const db = await openDiscoverDb();
  return new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    const store = tx.objectStore(STORE_NAME);
    const cutoff = Date.now() - POST_TTL_MS;
    const sorted = posts.filter((post) => Number(post.createdAt || 0) >= cutoff)
      .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0))
      .slice(0, MAX_POSTS);
    store.clear();
    sorted.forEach((post) => store.put(post));
    tx.oncomplete = () => { db.close(); resolve(); };
    tx.onerror = () => { db.close(); reject(tx.error); };
    tx.onabort = () => { db.close(); reject(tx.error); };
  });
}

async function cacheImageLocally(src: string): Promise<string> {
  if (!/^https?:\\/\\//i.test(src)) return src;
  try {
    const response = await fetch(src, { mode: 'cors', cache: 'force-cache' });
    if (!response.ok) return src;
    const blob = await response.blob();
    if (!blob.type.startsWith('image/')) return src;
    return await new Promise<string>((resolve) => {
      const reader = new FileReader();
      reader.onload = () => resolve(typeof reader.result === 'string' ? reader.result : src);
      reader.onerror = () => resolve(src);
      reader.readAsDataURL(blob);
    });
  } catch {
    return src;
  }
}

export default function DiscoverPostsTab() {
  const [posts, setPosts] = useState<DiscoverPost[]>([]);
  const [loading, setLoading] = useState(true);

  const mergePosts = useCallback(async (incoming: any[]) => {
    const cached = new Map<string, DiscoverPost>();
    setPosts((current) => {
      current.forEach((post) => cached.set(String(post.id), post));
      return current;
    });

    const normalized: DiscoverPost[] = await Promise.all(incoming
      .filter((post) => post?.id)
      .map(async (post) => {
        const id = String(post.id);
        const old = cached.get(id);
        const rawImages = Array.isArray(post.images) ? post.images.filter((url: unknown) =>
          typeof url === 'string' && (url.startsWith('https://') || url.startsWith('http://') ||
            /^data:image\\/(jpeg|png|webp);base64,[A-Za-z0-9+/=]+$/.test(url))
        ) : [];
        const images = await Promise.all(rawImages.map(async (src: string, index: number) => {
          const oldImage = old?.images?.[index];
          if (oldImage?.startsWith('data:image/')) return oldImage;
          return cacheImageLocally(src);
        }));
        return {
          id,
          authorId: String(post.authorId || ''),
          authorName: String(post.authorName || ''),
          images,
          text: String(post.text || ''),
          createdAt: Number(post.createdAt || 0),
        };
      }));

    setPosts((current) => {
      const byId = new Map(current.map((post) => [String(post.id), post]));
      normalized.forEach((post) => byId.set(post.id, post));
      const next = Array.from(byId.values())
        .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0))
        .slice(0, MAX_POSTS);
      void saveLocalPosts(next).catch(() => undefined);
      return next;
    });
  }, []);

  const requestPosts = useCallback(() => {
    socket.emit('discover_posts_request', {}, (response: any) => {
      if (response?.ok && Array.isArray(response.posts)) void mergePosts(response.posts);
      setLoading(false);
    });
  }, [mergePosts]);

  useEffect(() => {
    let active = true;
    void readLocalPosts().then((saved) => {
      if (active && saved.length) setPosts(saved);
    }).catch(() => undefined).finally(() => {
      if (active) setLoading(false);
    });
    const handleCreated = (post: any) => { void mergePosts([post]); };
    const handleUpdated = (post: any) => { void mergePosts([post]); };
    const handleConnect = () => requestPosts();

    socket.on('discover_post_created', handleCreated);
    socket.on('discover_post_updated', handleUpdated);
    socket.on('connect', handleConnect);
    if (socket.connected) requestPosts();

    return () => {
      active = false;
      socket.off('discover_post_created', handleCreated);
      socket.off('discover_post_updated', handleUpdated);
      socket.off('connect', handleConnect);
    };
  }, [mergePosts, requestPosts]);

  const formatTime = (value?: number) => {
    if (!value) return '—';
    return new Date(value).toLocaleString();
  };

  return (
    <section className="h-full w-full overflow-y-auto p-4 md:p-8">
      <div className="mx-auto w-full max-w-6xl">
        <div className="mb-5 flex items-center justify-between">
          <h2 className="text-xl font-bold text-slate-800">Post</h2>
          <span className="text-sm text-slate-500">{posts.length} posts</span>
        </div>
        <div className="overflow-x-auto rounded-xl border border-slate-200 bg-white shadow-sm">
          <table className="w-full min-w-[680px] text-left text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-600">
              <tr>
                <th className="px-4 py-3 font-semibold">ID</th>
                <th className="px-4 py-3 font-semibold">Media</th>
                <th className="px-4 py-3 font-semibold">Text</th>
                <th className="px-4 py-3 font-semibold">Time</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {posts.map((post) => (
                <tr key={post.id} className="align-top">
                  <td className="px-4 py-3 font-medium text-slate-700">{post.authorId || post.id}</td>
                  <td className="px-4 py-3">
                    {post.images?.length ? (
                      <div className="flex max-w-[280px] flex-wrap gap-2">
                        {post.images.map((src, index) => (
                          <a key={post.id + index} href={src} target="_blank" rel="noreferrer" title="Open Discover media">
                            <img src={src} alt="Discover post media" loading="lazy" className="h-16 w-16 rounded-lg border border-slate-200 object-cover" />
                          </a>
                        ))}
                      </div>
                    ) : <span className="text-slate-400">—</span>}
                  </td>
                  <td className="max-w-[420px] whitespace-pre-wrap break-words px-4 py-3 text-slate-700">{post.text || '—'}</td>
                  <td className="whitespace-nowrap px-4 py-3 text-slate-500">{formatTime(post.createdAt)}</td>
                </tr>
              ))}
              {!posts.length && (
                <tr>
                  <td colSpan={4} className="px-4 py-10 text-center text-slate-500">
                    {loading ? 'Loading posts…' : 'No Discover posts yet.'}
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>
    </section>
  );
}
