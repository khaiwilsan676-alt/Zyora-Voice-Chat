'use client';

import React, { useMemo } from 'react';
import { Search } from 'lucide-react';

type Props = {
  users: any[];
  loadingUsers: boolean;
  searchQuery: string;
  handleSearchQueryChange: (event: React.ChangeEvent<HTMLInputElement>) => void;
  usersPage: number;
  setUsersPage: React.Dispatch<React.SetStateAction<number>>;
};

const TAGS = [
  ['officialHeadTag', 'Official Head'], ['officialTag', 'Official'], ['adminTag', 'Admin'],
  ['serviceTag', 'Service'], ['csTag', 'CS'], ['hostTag', 'Host'], ['isHost', 'Host'],
  ['coinSellerTag', 'Seller'], ['coinSeller', 'Seller'], ['sellerTag', 'Seller'],
  ['vipTag', 'VIP'], ['premiumTag', 'Premium'], ['ownerImageTag', 'Owner'],
  ['familyRewardTag', 'Family'], ['familyRewardTagImage', 'Family'],
] as const;

export default function AppStaffTab({ users, loadingUsers, searchQuery, handleSearchQueryChange, usersPage, setUsersPage }: Props) {
  const staff = useMemo(() => users.filter((user) => TAGS.some(([key]) => Boolean(user?.[key]))), [users]);
  const filtered = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return staff.filter((u) => !q || [u.name, u.username, u.hurryId, u.id, u.appShortId].some((v) => String(v || '').toLowerCase().includes(q)));
  }, [staff, searchQuery]);
  const pageSize = 20;
  const pageCount = Math.max(1, Math.ceil(filtered.length / pageSize));
  const page = Math.min(Math.max(1, usersPage), pageCount);
  const rows = filtered.slice((page - 1) * pageSize, page * pageSize);

  return <section className="flex h-full min-h-0 flex-col bg-[#f5f6f8]">
    <header className="border-b border-slate-200 bg-white px-6 py-5 shadow-sm">
      <div className="flex items-center justify-between gap-4"><h2 className="text-xl font-bold text-slate-800">App Staff</h2><span className="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-600">Total App Staff: {filtered.length.toLocaleString()}</span></div>
      <div className="relative mt-5 w-full max-w-[220px]"><Search className="absolute left-3.5 top-3 h-4 w-4 text-slate-400"/><input value={searchQuery} onChange={handleSearchQueryChange} placeholder="Search by ID or name..." className="w-full rounded-lg border border-slate-200 bg-slate-50 py-2.5 pl-10 pr-4 text-sm font-medium text-slate-900 outline-none focus:border-blue-400"/></div>
    </header>
    <div className="flex-1 overflow-y-auto p-5 md:p-6">
      {loadingUsers ? <div className="py-12 text-center text-sm font-medium text-slate-400">Loading real user database...</div> : <div className="w-full overflow-x-auto rounded-xl border border-slate-200 bg-white shadow-sm">
        <table className="w-full min-w-[620px] border-collapse text-left"><thead><tr className="border-b border-slate-100 text-[10px] font-semibold uppercase tracking-wide text-slate-500"><th className="py-3 pl-4 pr-2">S.No</th><th className="px-2 py-3">Staff</th><th className="px-2 py-3">App ID</th><th className="px-2 py-3">Tags</th></tr></thead>
          <tbody className="divide-y divide-slate-100">{rows.map((u, idx) => {
            const tags = TAGS.filter(([key]) => Boolean(u?.[key]));
            return <tr key={String(u.id || u.hurryId || idx)} className="hover:bg-slate-50/70"><td className="py-3 pl-4 pr-2 text-xs tabular-nums text-slate-500">{(page - 1) * pageSize + idx + 1}</td><td className="px-2 py-3"><div className="flex min-w-0 items-center gap-2.5">{u.image ? <img src={String(u.image)} alt="" className="h-9 w-9 shrink-0 rounded-full border border-slate-200 object-cover"/> : <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-slate-100 text-sm font-semibold text-slate-600">{String(u.name || '?').charAt(0).toUpperCase()}</span>}<span className="truncate text-xs font-medium text-slate-800">{u.name || 'User'}</span></div></td><td className="px-2 py-3 text-xs tabular-nums text-slate-600">{u.hurryId || u.appShortId || u.id || '—'}</td><td className="px-2 py-3"><div className="flex flex-wrap gap-1">{tags.map(([key,label]) => <span key={key} className="inline-flex rounded-full bg-slate-100 px-2 py-1 text-[10px] font-semibold text-slate-600">{label}</span>)}</div></td></tr>;
          })}{!rows.length && <tr><td colSpan={4} className="py-8 text-center text-sm font-medium text-slate-400">No tagged App Staff found</td></tr>}</tbody>
        </table>
      </div>}
      {!loadingUsers && filtered.length > 0 && <div className="mt-5 flex items-center justify-between border-t border-slate-100 pt-4"><span className="text-xs font-medium text-slate-500">Showing {(page - 1) * pageSize + 1}–{Math.min(page * pageSize, filtered.length)} of {filtered.length} staff</span><div className="flex items-center gap-2"><button disabled={page <= 1} onClick={() => setUsersPage(Math.max(1, page - 1))} className="rounded-lg border border-slate-200 px-3 py-2 text-xs font-semibold text-slate-600 disabled:opacity-40">Previous</button><span className="min-w-[74px] text-center text-xs font-semibold text-slate-600">Page {page} of {pageCount}</span><button disabled={page >= pageCount} onClick={() => setUsersPage(Math.min(pageCount, page + 1))} className="rounded-lg border border-slate-200 px-3 py-2 text-xs font-semibold text-slate-600 disabled:opacity-40">Next</button></div></div>}
    </div>
  </section>;
}
