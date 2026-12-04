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

export default function DiscoverPostsTab() {
  const [posts, setPosts] = useState<DiscoverPost[]>([]);
  const [loading, setLoading] = useState(true);

  const mergePosts = useCallback((incoming: any[]) => {
    setPosts((current) => {
      const byId = new Map<string, DiscoverPost>();
      current.forEach((post) => byId.set(String(post.id), post));
      incoming.forEach((post) => {
        if (!post?.id) return;
        byId.set(String(post.id), {
          id: String(post.id),
          authorId: String(post.authorId || ''),
          authorName: String(post.authorName || ''),
          images: Array.isArray(post.images)
            ? post.images.filter((url: unknown) =>
                typeof url === 'string' &&
                (url.startsWith('https://') ||
                  url.startsWith('http://') ||
                  /^data:image\/(jpeg|png|webp);base64,[A-Za-z0-9+/=]+$/.test(url))
              )
            : [],
          text: String(post.text || ''),
          createdAt: Number(post.createdAt || 0),
        });
      });
      return Array.from(byId.values()).sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
    });
  }, []);

  const requestPosts = useCallback(() => {
    socket.emit('discover_posts_request', {}, (response: any) => {
      if (response?.ok && Array.isArray(response.posts)) mergePosts(response.posts);
      setLoading(false);
    });
  }, [mergePosts]);

  useEffect(() => {
    const handleCreated = (post: any) => mergePosts([post]);
    const handleUpdated = (post: any) => mergePosts([post]);
    const handleConnect = () => requestPosts();

    socket.on('discover_post_created', handleCreated);
    socket.on('discover_post_updated', handleUpdated);
    socket.on('connect', handleConnect);
    if (socket.connected) requestPosts();

    return () => {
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
                          <a key={src + index} href={src} target="_blank" rel="noreferrer" title="Open Discover media">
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
