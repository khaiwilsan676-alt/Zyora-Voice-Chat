'use client';

import React, { useMemo, useState } from 'react';

export type ThemeRecord = {
  id: string;
  ownerName: string;
  ownerId: string;
  name: string;
  media?: string | null;
  state: 'Active' | 'Pending' | 'Approved' | string;
  createdAt: string;
  raw?: any;
};

type ManageThemesProps = {
  themes?: ThemeRecord[];
  loading?: boolean;
  onApprove?: (theme: ThemeRecord) => Promise<void> | void;
};

const PAGE_SIZE = 20;

const formatDateParts = (value?: string) => {
  if (!value) return { date: '—', time: '' };
  const trimmed = value.trim();
  if (trimmed.includes(' ') && !trimmed.includes('T')) {
    const [date, time = ''] = trimmed.split(' ');
    return { date, time };
  }
  const parsed = new Date(trimmed);
  if (Number.isNaN(parsed.getTime())) return { date: trimmed, time: '' };
  const pad = (n: number) => String(n).padStart(2, '0');
  const date = `${parsed.getFullYear()}-${pad(parsed.getMonth() + 1)}-${pad(parsed.getDate())}`;
  const time = `${pad(parsed.getHours())}:${pad(parsed.getMinutes())}:${pad(parsed.getSeconds())}`;
  return { date, time };
};

export default function ManageThemes({
  themes: initialThemes = [],
  loading = false,
  onApprove
}: ManageThemesProps) {
  const [localThemes, setLocalThemes] = useState<ThemeRecord[]>(initialThemes);
  const [searchQuery, setSearchQuery] = useState('');
  const [stateFilter, setStateFilter] = useState<'all' | 'active' | 'pending'>('all');
  const [currentPage, setCurrentPage] = useState(1);
  const [approvingId, setApprovingId] = useState<string | null>(null);

  const items = initialThemes.length > 0 ? initialThemes : localThemes;

  const filteredThemes = useMemo(() => {
    const query = searchQuery.trim().toLowerCase();
    return items.filter((item) => {
      const matchesQuery =
        !query ||
        [item.ownerName, item.ownerId, item.name, item.id].some((val) =>
          String(val || '').toLowerCase().includes(query)
        );
      const normalizedState = String(item.state || 'Active').toLowerCase();
      const matchesState =
        stateFilter === 'all' ||
        (stateFilter === 'active' && (normalizedState === 'active' || normalizedState === 'approved')) ||
        (stateFilter === 'pending' && normalizedState === 'pending');
      return matchesQuery && matchesState;
    });
  }, [items, searchQuery, stateFilter]);

  const totalPages = Math.max(1, Math.ceil(filteredThemes.length / PAGE_SIZE));
  const safePage = Math.min(currentPage, totalPages);

  const paginatedThemes = useMemo(() => {
    const start = (safePage - 1) * PAGE_SIZE;
    return filteredThemes.slice(start, start + PAGE_SIZE);
  }, [filteredThemes, safePage]);

  const handleApprove = async (theme: ThemeRecord) => {
    if (approvingId) return;
    setApprovingId(theme.id);
    try {
      if (onApprove) {
        await onApprove(theme);
      } else {
        setLocalThemes((prev) =>
          prev.map((row) => (row.id === theme.id ? { ...row, state: 'Active' } : row))
        );
      }
    } finally {
      setApprovingId(null);
    }
  };

  return (
    <div className="flex flex-col h-full bg-[#f5f6f8]">
      {/* Top Header */}
      <div className="px-6 pt-5 pb-3 bg-[#f5f6f8]">
        <h2 className="text-xl font-semibold text-slate-800 leading-tight">Theme</h2>
        <p className="text-xs text-slate-400 font-medium mt-0.5">
          Total Themes: {items.length}
        </p>
      </div>

      <div className="px-6 pb-6 flex-1 overflow-y-auto">
        {/* Search & State Filter Bar */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 items-end max-w-3xl mb-5">
          <div>
            <label className="block text-[11px] font-medium text-slate-500 mb-1">
              Search
            </label>
            <input
              type="text"
              value={searchQuery}
              onChange={(event) => {
                setSearchQuery(event.target.value);
                setCurrentPage(1);
              }}
              className="w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-xs text-slate-800 outline-none focus:border-[#197477]"
            />
          </div>

          <div>
            <label className="block text-[11px] font-medium text-slate-500 mb-1">
              State
            </label>
            <select
              value={stateFilter}
              onChange={(event) => {
                setStateFilter(event.target.value as 'all' | 'active' | 'pending');
                setCurrentPage(1);
              }}
              className="w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-xs text-slate-700 outline-none focus:border-[#197477]"
            >
              <option value="all">All</option>
              <option value="active">Active</option>
              <option value="pending">Pending</option>
            </select>
          </div>

          <div>
            <button
              type="button"
              onClick={() => setCurrentPage(1)}
              className="w-full rounded-md bg-[#197477] hover:bg-[#17696c] px-4 py-2 text-xs font-semibold text-white transition-colors"
            >
              Filter
            </button>
          </div>
        </div>

        {/* Main Table Card */}
        <div className="rounded-xl border border-slate-200/80 bg-white shadow-sm overflow-hidden">
          {loading ? (
            <div className="py-12 text-center text-slate-400 font-medium text-xs">
              Loading themes...
            </div>
          ) : (
            <div className="w-full overflow-x-auto">
              <table className="w-full text-left border-collapse min-w-[760px]">
                <thead>
                  <tr className="border-b border-slate-100 text-[10px] font-semibold text-slate-400 uppercase tracking-wider">
                    <th className="py-3.5 pl-5 pr-3">OWNER</th>
                    <th className="py-3.5 px-3">NAME</th>
                    <th className="py-3.5 px-3">MEDIA</th>
                    <th className="py-3.5 px-3">STATE</th>
                    <th className="py-3.5 px-3">CREATED</th>
                    <th className="py-3.5 pl-3 pr-5 text-right"> </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 text-xs">
                  {paginatedThemes.map((item) => {
                    const { date, time } = formatDateParts(item.createdAt);
                    const stateLabel = item.state || 'Active';
                    const isActive =
                      stateLabel.toLowerCase() === 'active' ||
                      stateLabel.toLowerCase() === 'approved';
                    const isApproving = approvingId === item.id;

                    return (
                      <tr key={item.id} className="hover:bg-slate-50/60 transition-colors">
                        <td className="py-3 pl-5 pr-3 align-middle">
                          <div className="flex flex-col">
                            <span className="font-medium text-slate-700 leading-snug">
                              {item.ownerName || '—'}
                            </span>
                            <span className="text-[11px] text-slate-400 leading-snug">
                              {item.ownerId || '—'}
                            </span>
                          </div>
                        </td>

                        <td className="py-3 px-3 align-middle text-slate-700 max-w-[220px] break-words">
                          {item.name || '—'}
                        </td>

                        <td className="py-3 px-3 align-middle">
                          {item.media ? (
                            <img
                              src={item.media}
                              alt={item.name}
                              className="w-12 h-12 rounded-md object-cover border border-slate-200 bg-slate-100"
                            />
                          ) : (
                            <span className="text-slate-400 text-xs">None</span>
                          )}
                        </td>

                        <td className="py-3 px-3 align-middle whitespace-nowrap">
                          <span
                            className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${
                              isActive
                                ? 'bg-emerald-50 text-emerald-600'
                                : 'bg-amber-50 text-amber-600'
                            }`}
                          >
                            {stateLabel}
                          </span>
                        </td>

                        <td className="py-3 px-3 align-middle whitespace-nowrap text-slate-500 leading-snug">
                          <div>{date}</div>
                          {time && <div>{time}</div>}
                        </td>

                        <td className="py-3 pl-3 pr-5 align-middle text-right whitespace-nowrap">
                          <button
                            type="button"
                            disabled={isApproving}
                            onClick={() => handleApprove(item)}
                            className="rounded-md bg-[#197477] hover:bg-[#17696c] px-4 py-1.5 text-xs font-medium text-white transition-colors disabled:opacity-50"
                          >
                            {isApproving ? 'Approving...' : 'Approved'}
                          </button>
                        </td>
                      </tr>
                    );
                  })}

                  {!paginatedThemes.length && (
                    <tr>
                      <td
                        colSpan={6}
                        className="py-12 text-center text-xs font-medium text-slate-400"
                      >
                        No themes found
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          )}
        </div>

        {/* Pagination Footer */}
        {!loading && filteredThemes.length > 0 && (
          <div className="mt-4 flex items-center justify-end gap-2">
            <button
              type="button"
              disabled={safePage <= 1}
              onClick={() => setCurrentPage((page) => Math.max(1, page - 1))}
              className="rounded-md border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-600 hover:bg-slate-50 disabled:opacity-40"
            >
              Previous
            </button>
            <span className="px-2 text-xs font-medium text-slate-600">
              Page {safePage}
            </span>
            <button
              type="button"
              disabled={safePage >= totalPages}
              onClick={() => setCurrentPage((page) => Math.min(totalPages, page + 1))}
              className="rounded-md border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-600 hover:bg-slate-50 disabled:opacity-40"
            >
              Next
            </button>
          </div>
        )}
      </div>
    </div>
  );
}
