'use client';

import React, { useMemo, useState } from 'react';
import { MessageSquare, Search } from 'lucide-react';

type Props = { privateMessages: any[]; loadingPrivateMessages: boolean };

const getText = (message: any) => String(message?.text || message?.message || message?.content || message?.messageText || '');
const getId = (message: any, side: 'sender' | 'receiver') => String(message?.[side + 'Id'] || message?.[side + 'Uid'] || message?.[side + 'AccountId'] || 'Unknown');
const getName = (message: any, side: 'sender' | 'receiver') => String(message?.[side + 'Name'] || message?.[side + 'Username'] || getId(message, side));
const getPhoto = (message: any, side: 'sender' | 'receiver') => String(message?.[side + 'Photo'] || message?.[side + 'Image'] || message?.[side + 'Avatar'] || '');

export default function PrivateChatTab({ privateMessages, loadingPrivateMessages }: Props) {
  const [query, setQuery] = useState('');
  const [selectedKey, setSelectedKey] = useState('');
  const conversations = useMemo(() => {
    const grouped = new Map<string, any>();
    [...privateMessages].sort((a,b) => Number(a.timestamp || 0) - Number(b.timestamp || 0)).forEach((m) => {
      const senderId = getId(m, 'sender'), receiverId = getId(m, 'receiver');
      const key = [senderId, receiverId].sort().join('::');
      const current = grouped.get(key) || { key, senderId, receiverId, senderName: getName(m,'sender'), receiverName: getName(m,'receiver'), senderPhoto: getPhoto(m,'sender'), receiverPhoto: getPhoto(m,'receiver'), messages: [] };
      current.messages.push(m);
      if (m.timestamp >= (current.timestamp || 0)) { current.timestamp = Number(m.timestamp || 0); current.lastMessage = getText(m); }
      grouped.set(key, current);
    });
    const q = query.trim().toLowerCase();
    return Array.from(grouped.values()).filter((c) => !q || [c.senderId,c.receiverId,c.senderName,c.receiverName,c.lastMessage].some((v) => String(v || '').toLowerCase().includes(q))).sort((a,b) => b.timestamp-a.timestamp);
  }, [privateMessages, query]);
  const selected = conversations.find((c) => c.key === selectedKey);
  return <section className="flex h-full min-h-0 flex-col overflow-hidden bg-[#f5f6f8]">
    {selected ? <>
      <header className="flex items-center gap-3 border-b border-slate-200 bg-white px-5 py-4"><button onClick={() => setSelectedKey('')} className="rounded-lg border border-slate-200 px-3 py-1.5 text-sm font-semibold text-slate-600">Back</button><div className="min-w-0"><h2 className="text-lg font-bold text-slate-800">Private Chat</h2><p className="truncate text-xs text-slate-500">{selected.senderName} ↔ {selected.receiverName}</p></div></header>
      <div className="flex-1 space-y-3 overflow-y-auto p-5">{selected.messages.map((m:any,i:number) => <article key={String(m.id || m.timestamp || i)} className="max-w-3xl rounded-xl border border-slate-200 bg-white p-3 shadow-sm"><div className="mb-1 flex items-center justify-between gap-3"><b className="text-xs text-slate-700">{getName(m,'sender')}</b><time className="text-[10px] text-slate-400">{m.timestamp ? new Date(Number(m.timestamp)).toLocaleString() : ''}</time></div><p className="whitespace-pre-wrap break-words text-sm text-slate-700">{getText(m) || (m.image || m.imageUrl ? '[Image]' : '[Message]')}</p></article>)}</div>
    </> : <>
      <header className="border-b border-slate-200 bg-white px-6 py-4"><h2 className="text-xl font-black text-slate-800">Private Chat</h2></header>
      <div className="border-b border-slate-100 px-6 py-4"><div className="relative w-full max-w-2xl"><Search className="absolute left-3.5 top-3 h-4 w-4 text-slate-400"/><input value={query} onChange={(e)=>setQuery(e.target.value)} placeholder="Search by user name, ID..." className="w-full rounded-lg border border-slate-200 bg-slate-50 py-2.5 pl-10 pr-4 text-sm font-medium text-slate-900 outline-none"/></div></div>
      <div className="hidden shrink-0 items-center gap-4 border-b border-slate-100 bg-slate-50 px-6 py-3 text-[11px] font-extrabold uppercase tracking-wider text-slate-500 md:flex"><span className="w-10">S.No</span><span className="flex-1">Sender</span><span className="flex-1">Receiver</span><span className="w-40">Date Time</span><span className="w-24 text-right">Action</span></div>
      <div className="flex-1 overflow-y-auto">{loadingPrivateMessages && !privateMessages.length ? <div className="flex h-40 items-center justify-center"><div className="h-8 w-8 animate-spin rounded-full border-b-2 border-indigo-500"/></div> : !conversations.length ? <div className="flex h-40 flex-col items-center justify-center text-slate-400"><MessageSquare className="mb-3 h-12 w-12 text-slate-200"/><p className="text-sm">No private messages found.</p></div> : conversations.map((c,i)=><button key={c.key} onClick={()=>setSelectedKey(c.key)} className="flex w-full items-center gap-4 border-b border-slate-100 px-6 py-3.5 text-left transition-colors hover:bg-slate-50"><span className="w-10 text-xs font-bold text-slate-500">{i+1}</span><span className="min-w-0 flex-1"><b className="block truncate text-sm text-slate-800">{c.senderName}</b><small className="text-[10px] font-semibold text-slate-500">ID: {c.senderId}</small></span><span className="min-w-0 flex-1"><b className="block truncate text-sm text-slate-800">{c.receiverName}</b><small className="text-[10px] font-semibold text-slate-500">ID: {c.receiverId}</small></span><span className="w-40 text-xs text-slate-500">{c.timestamp ? new Date(c.timestamp).toLocaleString() : ''}</span><span className="w-24 text-right text-xs font-bold text-[#197477]">Open</span></button>)}</div>
    </>}
  </section>;
}
