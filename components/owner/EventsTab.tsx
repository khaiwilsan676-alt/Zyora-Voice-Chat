'use client';

import React from 'react';

type Props = { inviteBindRows: any[]; setInviteBindRows: React.Dispatch<React.SetStateAction<any[]>>; isLoggedIn: boolean };

export default function EventsTab({ inviteBindRows }: Props) {
  return <section className="mx-auto w-full max-w-5xl p-5 md:p-8">
    <div className="rounded-2xl border border-slate-200 bg-white p-5">
      <h2 className="mb-4 text-xl font-extrabold text-slate-800">Bind User ID</h2>
      <div className="grid grid-cols-[1fr_170px] gap-3 rounded-lg bg-slate-50 px-3 py-2 text-[11px] font-extrabold uppercase text-slate-500"><span>Inviter User ID</span><span className="text-right">Date</span></div>
      <div className="max-h-[65vh] divide-y divide-slate-100 overflow-y-auto">{inviteBindRows.map((row,index)=><div key={row.id||index} className="grid grid-cols-[1fr_170px] gap-3 px-3 py-3 text-sm"><span className="font-bold text-slate-800">{row.inviterId||row.userId||'—'}</span><span className="text-right text-xs text-slate-500">{row.timestamp?new Date(Number(row.timestamp)).toLocaleString():''}</span></div>)}{!inviteBindRows.length&&<p className="py-8 text-center text-xs text-slate-400">No bound users yet.</p>}</div>
    </div>
  </section>;
}
