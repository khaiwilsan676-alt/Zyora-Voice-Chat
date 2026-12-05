'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { apiUrl } from '@/src/lib/api';

type Banner = {
  id: string;
  name: string;
  days: number;
  link: string;
  imageUrl: string;
  expiresAt: number;
};

type Props = { ownerSessionToken: string };

export default function BannerTab({ ownerSessionToken }: Props) {
  const [banners, setBanners] = useState<Banner[]>([]);
  const [name, setName] = useState('');
  const [days, setDays] = useState('1');
  const [link, setLink] = useState('');
  const [imageData, setImageData] = useState('');
  const [imageName, setImageName] = useState('');
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const fileRef = useRef<HTMLInputElement>(null);

  const headers = { Authorization: `Bearer ${ownerSessionToken}`, Accept: 'application/json' };

  const loadBanners = useCallback(async () => {
    setLoading(true);
    try {
      const response = await fetch(apiUrl('/api/owner/banners'), { headers, cache: 'no-store' });
      const result = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(result.error || 'Could not load banners');
      setBanners(Array.isArray(result.banners) ? result.banners : []);
      setError('');
    } catch (err: any) {
      setError(err?.message || 'Could not load banners');
    } finally {
      setLoading(false);
    }
  }, [ownerSessionToken]);

  useEffect(() => { void loadBanners(); }, [loadBanners]);

  const chooseImage = (file?: File) => {
    if (!file) return;
    if (!['image/jpeg', 'image/png', 'image/webp', 'image/gif'].includes(file.type)) {
      setError('Choose a JPG, PNG, WEBP or GIF image.');
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      setError('Image must be 5 MB or smaller.');
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      setImageData(typeof reader.result === 'string' ? reader.result : '');
      setImageName(file.name);
      setError('');
    };
    reader.onerror = () => setError('Could not read the selected image.');
    reader.readAsDataURL(file);
  };

  const addBanner = async () => {
    if (saving) return;
    if (!imageData) return setError('Select a banner image first.');
    if (!name.trim()) return setError('Enter a banner name.');
    if (link.trim() && !/^https?:\/\//i.test(link.trim())) return setError('Link must start with https:// or http://');
    setSaving(true);
    setError('');
    try {
      const response = await fetch(apiUrl('/api/owner/banners'), {
        method: 'POST',
        headers: { ...headers, 'Content-Type': 'application/json' },
        body: JSON.stringify({ name: name.trim(), days: Number(days), link: link.trim(), imageData }),
      });
      const result = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(result.error || 'Banner upload failed');
      setName('');
      setDays('1');
      setLink('');
      setImageData('');
      setImageName('');
      if (fileRef.current) fileRef.current.value = '';
      await loadBanners();
    } catch (err: any) {
      setError(err?.message || 'Banner upload failed');
    } finally {
      setSaving(false);
    }
  };

  const removeBanner = async (id: string) => {
    if (!id) return;
    setError('');
    try {
      const response = await fetch(apiUrl('/api/owner/banners/' + encodeURIComponent(id)), {
        method: 'DELETE', headers,
      });
      const result = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(result.error || 'Could not remove banner');
      setBanners(current => current.filter(item => item.id !== id));
    } catch (err: any) {
      setError(err?.message || 'Could not remove banner');
    }
  };

  return (
    <div className="h-full w-full overflow-y-auto bg-[#f5f6f8] p-5 md:p-6">
      <div className="mx-auto max-w-6xl space-y-5">
        <h2 className="text-xl font-bold text-slate-800">Banner</h2>

        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex flex-col gap-4 sm:flex-row">
            <button type="button" onClick={() => fileRef.current?.click()} className="flex h-40 w-40 shrink-0 items-center justify-center overflow-hidden rounded-xl border-2 border-dashed border-slate-300 bg-slate-50 text-sm font-semibold text-slate-500 hover:border-[#197477]">
              {imageData ? <img src={imageData} alt="Banner preview" className="h-full w-full object-cover" /> : <span className="px-3 text-center">＋ Upload Banner Image</span>}
            </button>
            <input ref={fileRef} type="file" accept="image/jpeg,image/png,image/webp,image/gif" className="hidden" onChange={event => chooseImage(event.target.files?.[0])} />
            <div className="grid min-w-0 flex-1 grid-cols-1 gap-3 sm:grid-cols-2">
              <label className="text-xs font-semibold text-slate-600">Name
                <input value={name} onChange={event => setName(event.target.value)} maxLength={80} placeholder="Banner name" className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2.5 text-sm font-normal text-slate-800 outline-none focus:border-[#197477]" />
              </label>
              <label className="text-xs font-semibold text-slate-600">Days
                <select value={days} onChange={event => setDays(event.target.value)} className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2.5 text-sm text-slate-800 outline-none focus:border-[#197477]">
                  <option value="1">24hrs</option>
                  <option value="7">7 Days</option>
                </select>
              </label>
              <label className="text-xs font-semibold text-slate-600 sm:col-span-2">Link
                <input value={link} onChange={event => setLink(event.target.value)} maxLength={2048} placeholder="https://example.com (optional)" inputMode="url" className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2.5 text-sm font-normal text-slate-800 outline-none focus:border-[#197477]" />
              </label>
              {imageName && <p className="sm:col-span-2 truncate text-xs text-slate-400">{imageName}</p>}
              <div className="sm:col-span-2">
                <button type="button" onClick={addBanner} disabled={saving} className="rounded-lg bg-[#197477] px-5 py-2.5 text-sm font-semibold text-white disabled:opacity-60">{saving ? 'Uploading…' : 'Add Banner'}</button>
              </div>
            </div>
          </div>
          {error && <p role="alert" className="mt-3 text-xs font-medium text-red-600">{error}</p>}
        </section>

        <section className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="border-b border-slate-100 px-4 py-3 text-sm font-bold text-slate-800">Banner List</div>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[680px] text-left">
              <thead className="bg-slate-50 text-[10px] font-bold uppercase tracking-wide text-slate-500">
                <tr><th className="px-4 py-3">Sno</th><th className="px-4 py-3">Media</th><th className="px-4 py-3">Name</th><th className="px-4 py-3">Days</th><th className="px-4 py-3">Action</th></tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {banners.map((banner, index) => (
                  <tr key={banner.id}>
                    <td className="px-4 py-3 text-xs text-slate-500">{index + 1}</td>
                    <td className="px-4 py-3"><img src={banner.imageUrl} alt={banner.name} className="h-16 w-24 rounded-md border border-slate-200 object-cover" /></td>
                    <td className="px-4 py-3 text-xs font-semibold text-slate-700">{banner.name}</td>
                    <td className="px-4 py-3 text-xs text-slate-600">{banner.days === 1 ? '24hrs' : '7 Days'}</td>
                    <td className="px-4 py-3"><button type="button" onClick={() => void removeBanner(banner.id)} className="rounded-md bg-red-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-red-700">Remove</button></td>
                  </tr>
                ))}
                {!loading && banners.length === 0 && <tr><td colSpan={5} className="px-4 py-8 text-center text-xs text-slate-400">No active banners.</td></tr>}
                {loading && <tr><td colSpan={5} className="px-4 py-8 text-center text-xs text-slate-400">Loading banners…</td></tr>}
              </tbody>
            </table>
          </div>
        </section>
      </div>
    </div>
  );
}
