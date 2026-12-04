'use client';

import React, { useEffect, useMemo, useState } from 'react';
import { Search, Send } from 'lucide-react';
import { apiUrl } from '@/src/lib/api';
import {
  ownerUserImageUrl,
  loadMasterWalletHistory,
  saveMasterWalletHistory,
} from '@/components/owner/ownerShared';

type MasterWalletTabProps = {
  ownerSessionToken: string;
  masterWalletHistory: any[];
  setMasterWalletHistory: React.Dispatch<React.SetStateAction<any[]>>;
};

const HISTORY_PAGE_SIZE = 15;

function formatCompactNumber(value: number): string {
  const num = Number(value || 0);
  if (!Number.isFinite(num)) return '0';
  const abs = Math.abs(num);
  const sign = num < 0 ? '-' : '';
  const clean = (n: number) => n.toFixed(1).replace(/\.0$/, '');
  if (abs >= 1_000_000_000) return `${sign}${clean(abs / 1_000_000_000)}B`;
  if (abs >= 1_000_000) return `${sign}${clean(abs / 1_000_000)}M`;
  if (abs >= 1_000) return `${sign}${clean(abs / 1_000)}K`;
  return num.toLocaleString();
}

export default function MasterWalletTab({
  ownerSessionToken,
  masterWalletHistory,
  setMasterWalletHistory,
}: MasterWalletTabProps) {
  const [masterWalletSearch, setMasterWalletSearch] = useState('');
  const [masterWalletResults, setMasterWalletResults] = useState<any[]>([]);
  const [masterWalletSelectedUser, setMasterWalletSelectedUser] = useState<any | null>(null);
  const [masterWalletSearching, setMasterWalletSearching] = useState(false);
  const [masterWalletAmount, setMasterWalletAmount] = useState('');
  const [masterWalletDestination, setMasterWalletDestination] = useState<'seller' | 'coins'>('seller');
  const [masterWalletTransferring, setMasterWalletTransferring] = useState(false);
  const [historyPage, setHistoryPage] = useState(1);

  useEffect(() => {
    let active = true;
    loadMasterWalletHistory()
      .then(async (rows) => {
        if (!active) return;
        setMasterWalletHistory(rows);
        // Older transferHistory rows may predate avatar capture. Resolve missing
        // DPs from the canonical user profile endpoint and persist the result
        // back into the same Owner Panel IndexedDB history.
        const missingAvatarRows = rows.filter(
          (item) => !String(item.avatar || '').trim() && String(item.accountId || item.userId || '').trim()
        );
        const uniqueIds = [...new Set(missingAvatarRows.map((item) => String(item.accountId || item.userId).trim()))];
        const profiles = new Map<string, string>();
        await Promise.all(
          uniqueIds.map(async (accountId) => {
            try {
              const response = await fetch(apiUrl('/api/users?accountId=' + encodeURIComponent(accountId)), {
                cache: 'no-store',
                headers: { Accept: 'application/json' },
              });
              if (!response.ok) return;
              const data = await response.json();
              const user = (Array.isArray(data?.users) ? data.users : data?.user ? [data.user] : [])[0];
              const avatar = ownerUserImageUrl(
                user?.image ||
                  user?.dp ||
                  user?.photo ||
                  user?.photoURL ||
                  user?.photoUrl ||
                  user?.avatar ||
                  user?.avatarUrl ||
                  user?.profileImage ||
                  user?.profileImageUrl ||
                  user?.profile_image ||
                  user?.imageUrl ||
                  user?.picture ||
                  ''
              );
              if (avatar && avatar !== '/default-avatar.png') profiles.set(accountId, avatar);
            } catch (error) {
              console.warn('Master wallet avatar refresh failed for', accountId, error);
            }
          })
        );
        if (!active || profiles.size === 0) return;
        const refreshed = await Promise.all(
          rows.map(async (item) => {
            const accountId = String(item.accountId || item.userId || '').trim();
            const avatar = String(item.avatar || '').trim() || profiles.get(accountId) || '';
            if (avatar && avatar !== item.avatar) {
              const updated = { ...item, avatar };
              await saveMasterWalletHistory(updated);
              return updated;
            }
            return item;
          })
        );
        if (active) setMasterWalletHistory(refreshed);
      })
      .catch((error) => console.error('Master wallet history load failed:', error));
    return () => {
      active = false;
    };
  }, [setMasterWalletHistory]);

  useEffect(() => {
    let active = true;
    const term = masterWalletSearch.trim();
    if (!term || masterWalletSelectedUser) {
      setMasterWalletResults([]);
      setMasterWalletSearching(false);
      return;
    }
    setMasterWalletSearching(true);
    const timer = window.setTimeout(async () => {
      try {
        const response = await fetch(apiUrl('/api/users?q=' + encodeURIComponent(term)), {
          cache: 'no-store',
          headers: { Accept: 'application/json' },
        });
        const data = await response.json();
        if (!response.ok) throw new Error(data?.error || 'User search failed');
        const rows = Array.isArray(data?.users) ? data.users : data?.user ? [data.user] : [];
        if (active)
          setMasterWalletResults(
            rows
              .map((user: any) => ({
                uid: String(user.uid || user.id || user.appLongId || user._id || ''),
                accountId: String(
                  user.accountId ||
                    user.accountNumber ||
                    user.displayAccountNumber ||
                    user.displayUserNumber ||
                    user.id ||
                    user.uid ||
                    ''
                ),
                name: String(user.name || user.displayName || user.userName || 'User'),
                image: String(
                  user.image || user.dp || user.avatar || user.photoURL || user.photoUrl || user.profileImage || user.picture || ''
                ),
                isSeller: Boolean(user.coinSellerTag || user.coinSeller || user.sellerTag),
              }))
              .filter((user: any) => user.uid && user.accountId)
          );
      } catch (error) {
        if (active) {
          setMasterWalletResults([]);
          console.error('Master wallet user search failed:', error);
        }
      } finally {
        if (active) setMasterWalletSearching(false);
      }
    }, 250);
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [masterWalletSearch, masterWalletSelectedUser]);

  const creditedSellersCount = useMemo(
    () => new Set(masterWalletHistory.map((item) => item.userId)).size,
    [masterWalletHistory]
  );

  const distributedCoinsTotal = useMemo(
    () => masterWalletHistory.reduce((sum, item) => sum + Number(item.amount || 0), 0),
    [masterWalletHistory]
  );

  const totalHistoryPages = Math.max(1, Math.ceil(masterWalletHistory.length / HISTORY_PAGE_SIZE));
  const safeHistoryPage = Math.min(historyPage, totalHistoryPages);

  const paginatedHistory = useMemo(() => {
    const start = (safeHistoryPage - 1) * HISTORY_PAGE_SIZE;
    return masterWalletHistory.slice(start, start + HISTORY_PAGE_SIZE);
  }, [masterWalletHistory, safeHistoryPage]);

  return (
    <div className="h-full w-full overflow-y-auto bg-[#f5f6f8] p-4 md:p-6">
      <div className="mx-auto max-w-6xl space-y-6">
        <div>
          <h1 className="text-2xl font-black tracking-tight text-slate-900 md:text-3xl">Master Wallet</h1>
        </div>

        {/* 3 Stat Cards - No bottom grey line, K / M / B compact format */}
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <div className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm">
            <div className="text-xs font-bold text-slate-500">Seller Wallets credited</div>
            <div className="mt-2 text-2xl font-black text-slate-900">
              {formatCompactNumber(creditedSellersCount)}
            </div>
          </div>
          <div className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm">
            <div className="text-xs font-bold text-slate-500">Coins distributed</div>
            <div className="mt-2 text-2xl font-black text-slate-900">
              {formatCompactNumber(distributedCoinsTotal)}
            </div>
          </div>
          <div className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm">
            <div className="text-xs font-bold text-slate-500">Transactions</div>
            <div className="mt-2 text-2xl font-black text-slate-900">
              {formatCompactNumber(masterWalletHistory.length)}
            </div>
          </div>
        </div>

        <section className="rounded-3xl border border-slate-200/80 bg-white p-5 shadow-sm md:p-6">
          <div className="mb-5">
            <h2 className="text-lg font-black text-slate-900">Coins</h2>
          </div>

          {/* ID & Add To Wallet - Same Row */}
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2 items-start">
            <div className="relative">
              <label className="mb-2 block text-[11px] font-extrabold uppercase tracking-wider text-slate-500">
                ID
              </label>
              <div className="relative">
                <Search className="absolute left-3.5 top-3.5 h-4 w-4 text-slate-400" />
                <input
                  value={masterWalletSearch}
                  onChange={(e) => {
                    setMasterWalletSearch(e.target.value);
                    setMasterWalletSelectedUser(null);
                  }}
                  placeholder="Enter user ID..."
                  className="h-12 w-full rounded-xl border border-slate-200 bg-slate-50 pl-10 pr-4 text-sm font-semibold text-slate-800 outline-none transition focus:border-[#197477] focus:bg-white focus:ring-4 focus:ring-indigo-500/10"
                />
              </div>
              {masterWalletSearching && <p className="mt-2 text-xs text-slate-400">Searching users...</p>}
              {masterWalletResults.length > 0 && !masterWalletSelectedUser && (
                <div className="absolute left-0 right-0 z-20 mt-2 max-h-52 overflow-y-auto rounded-xl border border-slate-200 bg-white shadow-lg">
                  {masterWalletResults.slice(0, 7).map((user) => (
                    <button
                      key={user.uid + ':' + user.accountId}
                      type="button"
                      onClick={() => {
                        setMasterWalletSelectedUser(user);
                        setMasterWalletSearch(user.accountId);
                        setMasterWalletResults([]);
                      }}
                      className="flex w-full items-center gap-3 border-b border-slate-100 px-3 py-3 text-left last:border-0 hover:bg-[#197477]/10"
                    >
                      <span className="flex h-10 w-10 shrink-0 items-center justify-center overflow-hidden rounded-full bg-slate-100 text-sm font-black text-slate-500">
                        {user.image ? (
                          <img src={ownerUserImageUrl(user.image)} alt="" className="h-full w-full object-cover" />
                        ) : (
                          user.name.slice(0, 1).toUpperCase()
                        )}
                      </span>
                      <span className="min-w-0 flex-1">
                        <span className="block truncate text-sm font-bold text-slate-800">{user.name}</span>
                        <span className="text-xs text-slate-500">ID: {user.accountId}</span>
                      </span>
                      <span className="text-xs font-bold text-[#197477]">Select</span>
                    </button>
                  ))}
                </div>
              )}
            </div>

            <div>
              <label className="mb-2 block text-[11px] font-extrabold uppercase tracking-wider text-slate-500">
                Add To Wallet
              </label>
              <select
                value={masterWalletDestination}
                onChange={(e) => setMasterWalletDestination(e.target.value as 'seller' | 'coins')}
                className="h-12 w-full rounded-xl border border-slate-200 bg-slate-50 px-4 text-sm font-bold text-slate-900 outline-none focus:border-[#197477]"
              >
                <option value="seller">Seller Wallet</option>
                <option value="coins">Coins Wallet</option>
              </select>
              {masterWalletDestination === 'seller' && masterWalletSelectedUser && !masterWalletSelectedUser.isSeller && (
                <p className="mt-2 text-xs font-bold text-rose-600">
                  This user is not an active Seller. Seller Wallet credit is not allowed.
                </p>
              )}
            </div>
          </div>

          {masterWalletSelectedUser && (
            <div className="mt-3 flex items-center gap-3 rounded-2xl border border-emerald-200 bg-emerald-50/70 p-3">
              <span className="flex h-12 w-12 shrink-0 items-center justify-center overflow-hidden rounded-full border-2 border-white bg-white text-base font-black text-emerald-700 shadow-sm">
                {masterWalletSelectedUser.image ? (
                  <img src={ownerUserImageUrl(masterWalletSelectedUser.image)} alt="" className="h-full w-full object-cover" />
                ) : (
                  masterWalletSelectedUser.name.slice(0, 1).toUpperCase()
                )}
              </span>
              <span className="min-w-0 flex-1">
                <span className="block truncate text-sm font-black text-slate-900">{masterWalletSelectedUser.name}</span>
                <span className="text-xs font-semibold text-slate-600">ID: {masterWalletSelectedUser.accountId}</span>
              </span>
              <button
                type="button"
                onClick={() => {
                  setMasterWalletSelectedUser(null);
                  setMasterWalletSearch('');
                }}
                className="rounded-lg px-2 py-1 text-xs font-bold text-rose-600 hover:bg-rose-50"
              >
                Change
              </button>
            </div>
          )}

          <div className="mt-5">
            <label className="mb-2 block text-[11px] font-extrabold uppercase tracking-wider text-slate-500">
              Coins amount
            </label>
            <input
              type="number"
              min="1"
              step="1"
              inputMode="numeric"
              value={masterWalletAmount}
              onChange={(e) => setMasterWalletAmount(e.target.value)}
              placeholder="Enter coin amount"
              className="w-full rounded-xl border border-slate-200 bg-slate-50 px-4 py-4 text-lg font-black text-slate-900 outline-none focus:border-[#197477] focus:bg-white focus:ring-4 focus:ring-indigo-500/10"
            />
          </div>

          <button
            type="button"
            disabled={
              masterWalletTransferring ||
              !masterWalletSelectedUser ||
              (masterWalletDestination === 'seller' && !masterWalletSelectedUser.isSeller) ||
              !Number.isSafeInteger(Number(masterWalletAmount)) ||
              Number(masterWalletAmount) <= 0
            }
            onClick={async () => {
              if (!masterWalletSelectedUser) {
                alert('Please select a Zyora user first.');
                return;
              }
              const amount = Number(masterWalletAmount);
              if (!Number.isSafeInteger(amount) || amount <= 0) {
                alert('Enter a valid coin amount.');
                return;
              }
              setMasterWalletTransferring(true);
              try {
                const transferId = `master_${Date.now()}_${Math.random().toString(36).slice(2, 10)}`;
                const response = await fetch(apiUrl('/api/seller/transfer'), {
                  method: 'POST',
                  headers: {
                    'Content-Type': 'application/json',
                    Accept: 'application/json',
                    Authorization: `Bearer ${ownerSessionToken}`,
                  },
                  body: JSON.stringify({
                    transferId,
                    recipientAccountId: masterWalletSelectedUser.accountId,
                    amount,
                    masterWallet: true,
                    destinationWallet: masterWalletDestination,
                  }),
                });
                const responseText = await response.text();
                let data: any;
                try {
                  data = JSON.parse(responseText);
                } catch {
                  throw new Error(
                    responseText.trim().startsWith('<')
                      ? 'Zyora server returned an HTML error. Please wait for the backend deployment to finish and retry.'
                      : 'Invalid server response. Please retry.'
                  );
                }
                if (!response.ok || !data?.success) throw new Error(data?.error || 'Coin transfer failed');
                await saveMasterWalletHistory({
                  id: transferId,
                  userId: masterWalletSelectedUser.uid,
                  accountId: masterWalletSelectedUser.accountId,
                  name: masterWalletSelectedUser.name,
                  avatar: masterWalletSelectedUser.image,
                  destinationWallet: masterWalletDestination,
                  amount,
                  timestamp: data.transfer?.completedAt || Date.now(),
                });
                setMasterWalletHistory(await loadMasterWalletHistory());
                setHistoryPage(1);
                setMasterWalletAmount('');
                alert(
                  `Successfully added ${amount.toLocaleString()} coins to ${
                    masterWalletDestination === 'seller' ? 'Seller Wallet' : 'Coins Wallet'
                  }.`
                );
              } catch (error: any) {
                alert(error?.message || 'Coin transfer failed. Please try again.');
              } finally {
                setMasterWalletTransferring(false);
              }
            }}
            className="mt-5 flex w-full items-center justify-center gap-2 rounded-xl bg-[#197477] px-5 py-3.5 text-sm font-black text-white shadow-sm transition hover:bg-[#17696c] disabled:cursor-not-allowed disabled:opacity-50"
          >
            <Send className="h-4 w-4" /> {masterWalletTransferring ? 'Adding...' : 'Add to Seller Wallet'}
          </button>
        </section>

        <section className="overflow-hidden rounded-3xl border border-slate-200/80 bg-white shadow-sm">
          <div className="border-b border-slate-100 px-5 py-5 md:px-6">
            <h2 className="text-lg font-black text-slate-900">Master Wallet Credit History</h2>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[820px] border-collapse text-left">
              <thead>
                <tr className="border-b border-slate-100 bg-slate-50 text-[10px] font-extrabold uppercase tracking-wider text-slate-500">
                  <th className="px-5 py-3 whitespace-nowrap">S.No</th>
                  <th className="px-4 py-3 whitespace-nowrap">Avatar</th>
                  <th className="px-4 py-3 whitespace-nowrap">Name</th>
                  <th className="px-4 py-3 whitespace-nowrap">Zyora ID</th>
                  <th className="px-4 py-3 whitespace-nowrap">Wallet</th>
                  <th className="px-4 py-3 text-right whitespace-nowrap">Coins</th>
                  <th className="px-5 py-3 text-right whitespace-nowrap">Date Time</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {paginatedHistory.length > 0 ? (
                  paginatedHistory.map((item, idx) => (
                    <tr key={item.id} className="transition-colors hover:bg-slate-50">
                      <td className="px-5 py-3 text-xs font-bold text-slate-500 whitespace-nowrap tabular-nums">
                        {(safeHistoryPage - 1) * HISTORY_PAGE_SIZE + idx + 1}
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex h-10 w-10 items-center justify-center overflow-hidden rounded-full bg-slate-100 text-sm font-black text-slate-500">
                          {item.avatar ? (
                            <img src={item.avatar} alt={item.name || 'User'} className="h-full w-full object-cover" />
                          ) : (
                            String(item.name || 'U').slice(0, 1).toUpperCase()
                          )}
                        </div>
                      </td>
                      <td className="px-4 py-3 text-sm font-bold text-slate-800 whitespace-nowrap">
                        {item.name || 'User'}
                      </td>
                      <td className="px-4 py-3 text-xs font-bold text-slate-700 whitespace-nowrap">
                        {item.accountId || item.userId}
                      </td>
                      <td className="px-4 py-3 text-xs font-bold text-slate-700 whitespace-nowrap">
                        {item.destinationWallet === 'coins' ? 'Coins Wallet' : 'Seller Wallet'}
                      </td>
                      <td className="px-4 py-3 text-right text-sm font-black tabular-nums text-emerald-700 whitespace-nowrap">
                        +{Number(item.amount || 0).toLocaleString()}
                      </td>
                      <td className="px-5 py-3 text-right text-xs font-semibold text-slate-500 whitespace-nowrap">
                        {item.timestamp
                          ? new Date(item.timestamp).toLocaleString([], {
                              month: 'short',
                              day: 'numeric',
                              year: 'numeric',
                              hour: '2-digit',
                              minute: '2-digit',
                            })
                          : '—'}
                      </td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={7} className="px-5 py-14 text-center text-sm font-medium text-slate-400">
                      No transfer history yet
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>

          {/* Pagination (15 per page - Previous / Next) */}
          {masterWalletHistory.length > 0 && (
            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-5 py-4 md:px-6">
              <span className="text-xs font-medium text-slate-500">
                Showing {(safeHistoryPage - 1) * HISTORY_PAGE_SIZE + 1}–
                {Math.min(safeHistoryPage * HISTORY_PAGE_SIZE, masterWalletHistory.length)} of{' '}
                {masterWalletHistory.length}
              </span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={safeHistoryPage <= 1}
                  onClick={() => setHistoryPage((page) => Math.max(1, page - 1))}
                  className="rounded-lg border border-slate-200 bg-white px-3.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  Previous
                </button>
                <span className="px-2 text-xs font-semibold text-slate-600">
                  Page {safeHistoryPage} of {totalHistoryPages}
                </span>
                <button
                  type="button"
                  disabled={safeHistoryPage >= totalHistoryPages}
                  onClick={() => setHistoryPage((page) => Math.min(totalHistoryPages, page + 1))}
                  className="rounded-lg border border-slate-200 bg-white px-3.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  Next
                </button>
              </div>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
