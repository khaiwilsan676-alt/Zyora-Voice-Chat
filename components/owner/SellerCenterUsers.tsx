'use client';

import React, { useEffect, useMemo, useState } from 'react';
import {
  ArrowLeft,
  ArrowUpRight,
  BadgeCheck,
  Clock,
  Coins,
  RefreshCw,
  Search,
  ShieldCheck,
  Sparkles,
  Wallet,
  X,
} from 'lucide-react';
import { apiUrl } from '@/src/lib/api';
import { loadMasterWalletHistory } from '@/components/owner/ownerShared';

type SellerUser = {
  id: string;
  uid: string;
  accountId: string;
  name: string;
  image: string;
  active: boolean;
  coins?: number;
};

type SellerTransaction = {
  id: string;
  userId: string;
  coins: number;
  time: number;
  isOfficial?: boolean;
};

type SellerDashboardData = {
  sellerWallet: number;
  totalRecharge: number;
  officialRecharge: number;
  transactions: SellerTransaction[];
};

const valueOf = (...values: unknown[]) => {
  const value = values.find(
    (item) =>
      item !== undefined &&
      item !== null &&
      String(item).trim() &&
      String(item).trim() !== 'null'
  );
  return value === undefined ? '' : String(value).trim();
};

async function readApiResponse(response: Response) {
  const raw = await response.text();
  if (!raw.trim()) throw new Error(`Server returned an empty response (HTTP ${response.status})`);
  let data: any;
  try {
    data = JSON.parse(raw);
  } catch {
    const contentType = response.headers.get('content-type') || '';
    const hint =
      contentType.includes('text/html') || /^<!doctype html|^<html/i.test(raw.trim())
        ? 'Backend returned an HTML page instead of JSON. Check the backend URL/deployment.'
        : 'Backend returned an invalid JSON response.';
    throw new Error(`${hint} (HTTP ${response.status})`);
  }
  if (!response.ok) throw new Error(data?.error || `Request failed (HTTP ${response.status})`);
  return data;
}

function formatTransactionTime(value: unknown): string {
  const num = Number(value);
  const date = Number.isFinite(num) && num > 0 ? new Date(num) : new Date(String(value || ''));
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: true,
  });
}

type SellerCenterUsersProps = { onOpenUser: (user: SellerUser) => void | Promise<void> };

export default function SellerCenterUsers({ onOpenUser }: SellerCenterUsersProps) {
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState<'all' | 'active' | 'inactive'>('all');
  const [users, setUsers] = useState<SellerUser[]>([]);
  const [loading, setLoading] = useState(true);
  const [updating, setUpdating] = useState<string | null>(null);
  const [message, setMessage] = useState('');

  // Selected Seller Dashboard state
  const [selectedSeller, setSelectedSeller] = useState<SellerUser | null>(null);
  const [dashboardLoading, setDashboardLoading] = useState(false);
  const [dashboardError, setDashboardError] = useState('');
  const [dashboardData, setDashboardData] = useState<SellerDashboardData>({
    sellerWallet: 0,
    totalRecharge: 0,
    officialRecharge: 0,
    transactions: [],
  });

  // Load active sellers when query is empty; search full directory when query is typed
  useEffect(() => {
    const term = query.trim();
    let mounted = true;

    const loadActiveSellers = async () => {
      setLoading(true);
      setMessage('');
      try {
        const response = await fetch(apiUrl('/api/owner/seller-center'), {
          cache: 'no-store',
          headers: { Accept: 'application/json' },
        });
        const data = await readApiResponse(response);
        const rows = Array.isArray(data?.users) ? data.users : [];
        if (!mounted) return;
        setUsers(
          rows
            .map((user: any) => ({
              id: valueOf(user._id, user.id, user.uid, user.accountId),
              uid: valueOf(user.uid, user.id, user.appLongId, user._id),
              accountId: valueOf(
                user.accountId,
                user.accountNumber,
                user.displayAccountNumber,
                user.displayUserNumber,
                user.id,
                user.uid
              ),
              name: valueOf(user.name, user.displayName, user.userName) || 'User',
              image: valueOf(
                user.image,
                user.dp,
                user.avatar,
                user.photoURL,
                user.photoUrl,
                user.profileImage,
                user.picture
              ),
              active:
                user.coinSellerTag === true ||
                user.coinSeller === true ||
                user.sellerTag === true,
            }))
            .filter((user: SellerUser) => user.active)
        );
      } catch (error) {
        if (mounted) {
          setUsers([]);
          setMessage(
            error instanceof Error ? error.message : 'Could not load Seller Center users'
          );
        }
      } finally {
        if (mounted) setLoading(false);
      }
    };

    if (!term) {
      void loadActiveSellers();
      return () => {
        mounted = false;
      };
    }

    const timer = window.setTimeout(async () => {
      setLoading(true);
      setMessage('');
      try {
        const response = await fetch(apiUrl(`/api/users?q=${encodeURIComponent(term)}`), {
          cache: 'no-store',
          headers: { Accept: 'application/json' },
        });
        const data = await readApiResponse(response);
        const rows = Array.isArray(data?.users) ? data.users : data?.user ? [data.user] : [];
        if (!mounted) return;
        setUsers(
          rows.map((user: any) => ({
            id: valueOf(user._id, user.id, user.uid, user.accountId),
            uid: valueOf(user.uid, user.id, user.appLongId, user._id),
            accountId: valueOf(
              user.accountId,
              user.accountNumber,
              user.displayAccountNumber,
              user.displayUserNumber,
              user.id,
              user.uid
            ),
            name: valueOf(user.name, user.displayName, user.userName) || 'User',
            image: valueOf(
              user.image,
              user.dp,
              user.avatar,
              user.photoURL,
              user.photoUrl,
              user.profileImage,
              user.picture
            ),
            active:
              user.coinSellerTag === true ||
              user.coinSeller === true ||
              user.sellerTag === true,
          }))
        );
      } catch (error) {
        if (mounted) {
          setUsers([]);
          setMessage(error instanceof Error && !/404/.test(error.message) ? error.message : '');
        }
      } finally {
        if (mounted) setLoading(false);
      }
    }, 250);

    return () => {
      mounted = false;
      window.clearTimeout(timer);
    };
  }, [query]);

  const toggleSeller = async (user: SellerUser) => {
    const next = !user.active;
    setUpdating(user.id);
    setMessage('');
    try {
      const response = await fetch(apiUrl('/api/owner/seller-center'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        body: JSON.stringify({ uid: user.uid, accountId: user.accountId, active: next }),
      });
      await readApiResponse(response);
      setUsers((current) =>
        next
          ? current.map((item) => (item.id === user.id ? { ...item, active: true } : item))
          : query.trim()
          ? current.map((item) => (item.id === user.id ? { ...item, active: false } : item))
          : current.filter((item) => item.id !== user.id)
      );
      setSelectedSeller((current) =>
        current && current.id === user.id ? { ...current, active: next } : current
      );
    } catch (error) {
      setMessage(error instanceof Error ? error.message : 'Could not update Seller Center');
    } finally {
      setUpdating(null);
    }
  };

  const loadSellerDashboard = async (user: SellerUser) => {
    setSelectedSeller(user);
    setDashboardLoading(true);
    setDashboardError('');

    try {
      const response = await fetch(
        apiUrl(`/api/seller/wallet/${encodeURIComponent(user.uid || user.accountId)}`),
        {
          cache: 'no-store',
          headers: { Accept: 'application/json', 'Cache-Control': 'no-cache' },
        }
      );
      const wallet = await readApiResponse(response);
      const sellerWalletBalance = Math.max(
        0,
        Number(wallet?.balance ?? wallet?.sellerBalance ?? wallet?.coins ?? 0)
      );

      // Extract transaction records from backend response if present
      const rawApiTx: any[] = Array.isArray(wallet?.transactions)
        ? wallet.transactions
        : Array.isArray(wallet?.history)
        ? wallet.history
        : Array.isArray(wallet?.transfers)
        ? wallet.transfers
        : Array.isArray(wallet?.logs)
        ? wallet.logs
        : Array.isArray(wallet?.records)
        ? wallet.records
        : [];

      const sellerIdSet = new Set(
        [user.uid, user.accountId, user.id].filter(Boolean).map((v) => String(v))
      );

      // Also include Master Wallet official credits stored in Owner IndexedDB for this seller
      let localOfficialTx: SellerTransaction[] = [];
      try {
        const masterRows = await loadMasterWalletHistory();
        localOfficialTx = masterRows
          .filter((row: any) => {
            const matchesSeller = [row?.userId, row?.accountId, row?.uid]
              .filter(Boolean)
              .some((v) => sellerIdSet.has(String(v)));
            const isSellerDest = !row?.destinationWallet || row.destinationWallet === 'seller';
            return matchesSeller && isSellerDest;
          })
          .map((row: any, idx: number) => ({
            id: String(row.id || `master_${idx}_${row.timestamp || 0}`),
            userId: valueOf(row.accountId, row.userId, user.accountId) || '—',
            coins: Math.max(0, Number(row.amount || row.coins || 0)),
            time: Number(row.timestamp || row.createdAt || 0),
            isOfficial: true,
          }));
      } catch {
        localOfficialTx = [];
      }

      const apiTx: SellerTransaction[] = rawApiTx.map((tx: any, idx: number) => {
        const typeStr = String(tx?.type || tx?.source || tx?.category || '').toLowerCase();
        const isOfficial =
          Boolean(tx?.masterWallet) ||
          Boolean(tx?.isOfficial) ||
          typeStr.includes('official') ||
          typeStr.includes('master') ||
          typeStr.includes('owner');

        const parsedTime = Number(tx?.completedAt || tx?.timestamp || tx?.createdAt || 0);
        const fallbackTime =
          Number.isFinite(parsedTime) && parsedTime > 0
            ? parsedTime
            : Date.parse(String(tx?.createdAt || tx?.date || tx?.time || '')) || 0;

        return {
          id: String(tx?.id || tx?._id || tx?.transferId || `tx_${idx}_${fallbackTime}`),
          userId:
            valueOf(
              tx?.recipientAccountId,
              tx?.targetAccountId,
              tx?.targetUid,
              tx?.receiverAccountId,
              tx?.receiverId,
              tx?.toAccountId,
              tx?.toUserId,
              tx?.accountId,
              tx?.userId,
              tx?.uid
            ) || '—',
          coins: Math.max(0, Number(tx?.amount ?? tx?.coins ?? tx?.value ?? 0)),
          time: fallbackTime,
          isOfficial,
        };
      });

      // Deduplicate by id & sort newest first
      const txMap = new Map<string, SellerTransaction>();
      [...apiTx, ...localOfficialTx].forEach((tx) => {
        if (!txMap.has(tx.id)) txMap.set(tx.id, tx);
      });
      const mergedTransactions = Array.from(txMap.values()).sort((a, b) => b.time - a.time);

      const computedOfficialRecharge =
        wallet?.officialRecharge !== undefined && wallet?.officialRecharge !== null
          ? Math.max(0, Number(wallet.officialRecharge))
          : mergedTransactions
              .filter((tx) => tx.isOfficial)
              .reduce((sum, tx) => sum + tx.coins, 0);

      const computedTotalRecharge =
        wallet?.totalRecharge !== undefined && wallet?.totalRecharge !== null
          ? Math.max(0, Number(wallet.totalRecharge))
          : mergedTransactions
              .filter((tx) => !tx.isOfficial)
              .reduce((sum, tx) => sum + tx.coins, 0) ||
            mergedTransactions.reduce((sum, tx) => sum + tx.coins, 0);

      setDashboardData({
        sellerWallet: sellerWalletBalance,
        totalRecharge: computedTotalRecharge,
        officialRecharge: computedOfficialRecharge,
        transactions: mergedTransactions,
      });
      setSelectedSeller({ ...user, coins: sellerWalletBalance });
    } catch (error) {
      setDashboardError(
        error instanceof Error ? error.message : 'Could not load Seller Center wallet'
      );
      setDashboardData({
        sellerWallet: Math.max(0, Number(user.coins || 0)),
        totalRecharge: 0,
        officialRecharge: 0,
        transactions: [],
      });
    } finally {
      setDashboardLoading(false);
    }
  };

  const filteredUsers = useMemo(() => {
    if (statusFilter === 'active') return users.filter((u) => u.active);
    if (statusFilter === 'inactive') return users.filter((u) => !u.active);
    return users;
  }, [users, statusFilter]);

  const activeCount = useMemo(() => users.filter((u) => u.active).length, [users]);

  // ==============================================================
  // SELLER DASHBOARD VIEW (On click Open)
  // ==============================================================
  if (selectedSeller) {
    return (
      <div className="flex flex-col h-full bg-[#f4f6fb]">
        {/* Top Bar */}
        <div className="px-5 md:px-7 py-4 bg-white border-b border-slate-200/80 flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setSelectedSeller(null)}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-200 bg-slate-50 hover:bg-slate-100 text-xs font-bold text-slate-700 transition-colors"
            >
              <ArrowLeft className="w-4 h-4" />
              <span>Back</span>
            </button>

            <div className="flex items-center gap-3 min-w-0">
              <div className="w-11 h-11 rounded-full p-[2px] bg-gradient-to-tr from-[#197477] via-teal-400 to-rose-400 shrink-0">
                <div className="w-full h-full rounded-full overflow-hidden bg-white flex items-center justify-center text-sm font-black text-[#197477]">
                  {selectedSeller.image ? (
                    <img
                      src={selectedSeller.image}
                      alt={selectedSeller.name}
                      className="w-full h-full object-cover"
                    />
                  ) : (
                    selectedSeller.name.charAt(0).toUpperCase()
                  )}
                </div>
              </div>
              <div className="min-w-0">
                <div className="flex items-center gap-2">
                  <h2 className="text-base md:text-lg font-extrabold text-slate-900 truncate">
                    {selectedSeller.name}
                  </h2>
                  {selectedSeller.active && (
                    <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-emerald-50 border border-emerald-200 text-[10px] font-bold text-emerald-700 shrink-0">
                      <BadgeCheck className="w-3 h-3" />
                      Active Seller
                    </span>
                  )}
                </div>
                <p className="text-xs font-semibold text-slate-500">
                  User ID: <span className="font-mono text-slate-700">{selectedSeller.accountId || '—'}</span>
                </p>
              </div>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={dashboardLoading}
              onClick={() => void loadSellerDashboard(selectedSeller)}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-xs font-bold text-slate-700 transition-colors disabled:opacity-50"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${dashboardLoading ? 'animate-spin' : ''}`} />
              <span>Refresh</span>
            </button>
            <button
              type="button"
              onClick={() =>
                void onOpenUser({ ...selectedSeller, coins: dashboardData.sellerWallet })
              }
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#197477] hover:bg-[#145e61] text-white text-xs font-bold shadow-sm transition-colors"
            >
              <span>User Profile</span>
              <ArrowUpRight className="w-3.5 h-3.5" />
            </button>
          </div>
        </div>

        {/* Dashboard Body */}
        <div className="p-5 md:p-7 flex-1 overflow-y-auto">
          <div className="mx-auto max-w-6xl space-y-6">
            {dashboardError && (
              <div className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-xs font-semibold text-rose-700">
                {dashboardError}
              </div>
            )}

            {/* 3 Stat Cards: Total Recharge, Official Recharge, Seller Wallet */}
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
              <div className="relative overflow-hidden rounded-2xl border border-slate-200/80 bg-white p-5 shadow-[0_2px_10px_rgba(15,23,42,0.04)]">
                <div className="flex items-start justify-between gap-3">
                  <div>
                    <p className="text-xs font-bold uppercase tracking-wider text-slate-400">
                      Total Recharge
                    </p>
                    <p className="mt-2.5 text-2xl md:text-3xl font-black tracking-tight text-slate-900 tabular-nums">
                      {dashboardLoading
                        ? '—'
                        : dashboardData.totalRecharge.toLocaleString()}
                    </p>
                  </div>
                  <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-gradient-to-br from-rose-500/15 to-pink-500/15 text-rose-600">
                    <Sparkles className="w-5 h-5" />
                  </span>
                </div>
                <p className="mt-3 text-[11px] font-medium text-slate-400">
                  Total seller recharge volume
                </p>
              </div>

              <div className="relative overflow-hidden rounded-2xl border border-slate-200/80 bg-white p-5 shadow-[0_2px_10px_rgba(15,23,42,0.04)]">
                <div className="flex items-start justify-between gap-3">
                  <div>
                    <p className="text-xs font-bold uppercase tracking-wider text-slate-400">
                      Official Recharge
                    </p>
                    <p className="mt-2.5 text-2xl md:text-3xl font-black tracking-tight text-slate-900 tabular-nums">
                      {dashboardLoading
                        ? '—'
                        : dashboardData.officialRecharge.toLocaleString()}
                    </p>
                  </div>
                  <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-gradient-to-br from-indigo-500/15 to-violet-500/15 text-indigo-600">
                    <ShieldCheck className="w-5 h-5" />
                  </span>
                </div>
                <p className="mt-3 text-[11px] font-medium text-slate-400">
                  Credited from Master Wallet
                </p>
              </div>

              <div className="relative overflow-hidden rounded-2xl border border-[#197477]/25 bg-gradient-to-br from-[#197477] to-[#115557] p-5 text-white shadow-[0_6px_20px_rgba(25,116,119,0.22)]">
                <div className="flex items-start justify-between gap-3">
                  <div>
                    <p className="text-xs font-bold uppercase tracking-wider text-teal-100/90">
                      Seller Wallet
                    </p>
                    <p className="mt-2.5 text-2xl md:text-3xl font-black tracking-tight text-white tabular-nums">
                      {dashboardLoading
                        ? '—'
                        : dashboardData.sellerWallet.toLocaleString()}
                    </p>
                  </div>
                  <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-white/15 text-white backdrop-blur-sm">
                    <Wallet className="w-5 h-5" />
                  </span>
                </div>
                <p className="mt-3 text-[11px] font-medium text-teal-100/80">
                  Current available seller balance
                </p>
              </div>
            </div>

            {/* Transaction History Table: Sno, User ID, Coins, Time */}
            <section className="overflow-hidden rounded-2xl border border-slate-200/80 bg-white shadow-[0_2px_10px_rgba(15,23,42,0.04)]">
              <div className="flex items-center justify-between gap-3 border-b border-slate-100 px-5 py-4">
                <div>
                  <h3 className="text-sm md:text-base font-extrabold text-slate-900">
                    Transaction History
                  </h3>
                  <p className="text-[11px] font-medium text-slate-400 mt-0.5">
                    All recharge &amp; coin transactions for this seller
                  </p>
                </div>
                <span className="rounded-full bg-slate-100 px-3 py-1 text-[11px] font-bold text-slate-600">
                  {dashboardData.transactions.length} Records
                </span>
              </div>

              <div className="overflow-x-auto">
                <table className="w-full min-w-[560px] border-collapse text-left">
                  <thead>
                    <tr className="border-b border-slate-100 bg-slate-50/70 text-[11px] font-bold uppercase tracking-wider text-slate-500">
                      <th className="py-3.5 pl-5 pr-3 w-20">S.No</th>
                      <th className="py-3.5 px-3">User ID</th>
                      <th className="py-3.5 px-3">Coins</th>
                      <th className="py-3.5 pl-3 pr-5 text-right">Time</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 text-xs">
                    {dashboardLoading ? (
                      <tr>
                        <td colSpan={4} className="py-12 text-center text-slate-400 font-medium">
                          Loading transaction history...
                        </td>
                      </tr>
                    ) : dashboardData.transactions.length === 0 ? (
                      <tr>
                        <td colSpan={4} className="py-12 text-center text-slate-400 font-medium">
                          No transaction history found.
                        </td>
                      </tr>
                    ) : (
                      dashboardData.transactions.map((tx, idx) => (
                        <tr key={tx.id} className="hover:bg-slate-50/80 transition-colors">
                          <td className="py-3.5 pl-5 pr-3 font-bold text-slate-500 tabular-nums">
                            {idx + 1}
                          </td>
                          <td className="py-3.5 px-3">
                            <div className="flex items-center gap-2">
                              <span className="font-mono text-xs font-bold text-slate-800">
                                {tx.userId}
                              </span>
                              {tx.isOfficial && (
                                <span className="rounded-full bg-indigo-50 border border-indigo-100 px-2 py-0.5 text-[10px] font-bold text-indigo-600">
                                  Official
                                </span>
                              )}
                            </div>
                          </td>
                          <td className="py-3.5 px-3">
                            <span className="inline-flex items-center gap-1.5 font-extrabold text-emerald-700 tabular-nums">
                              <Coins className="w-3.5 h-3.5 text-amber-500" />
                              {tx.coins.toLocaleString()}
                            </span>
                          </td>
                          <td className="py-3.5 pl-3 pr-5 text-right text-slate-500 font-medium whitespace-nowrap">
                            <span className="inline-flex items-center gap-1">
                              <Clock className="w-3 h-3 text-slate-400" />
                              {formatTransactionTime(tx.time)}
                            </span>
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </section>
          </div>
        </div>
      </div>
    );
  }

  // ==============================================================
  // MAIN SELLER CENTER LIST VIEW
  // ==============================================================
  return (
    <div className="flex flex-col h-full bg-[#f4f6fb]">
      {/* Stylish Modern Header */}
      <div className="px-5 md:px-7 py-5 bg-white border-b border-slate-200/80">
        <div className="mx-auto max-w-6xl flex flex-wrap items-center justify-between gap-4">
          <div>
            <div className="flex items-center gap-2.5">
              <h2 className="text-xl md:text-2xl font-black tracking-tight text-slate-900">
                Seller Center
              </h2>
              <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 border border-emerald-200/80 px-2.5 py-0.5 text-[11px] font-bold text-emerald-700">
                <span className="h-1.5 w-1.5 rounded-full bg-emerald-500" />
                {activeCount} Active
              </span>
            </div>
            <p className="text-xs font-medium text-slate-400 mt-1">
              Manage official coin sellers, toggle status &amp; track recharge wallets
            </p>
          </div>

          {/* Filter Pills */}
          <div className="inline-flex items-center rounded-full bg-slate-100 p-1">
            {(
              [
                { id: 'all', label: 'All' },
                { id: 'active', label: 'Active' },
                { id: 'inactive', label: 'Inactive' },
              ] as const
            ).map((pill) => (
              <button
                key={pill.id}
                type="button"
                onClick={() => setStatusFilter(pill.id)}
                className={`px-3.5 py-1.5 rounded-full text-xs font-bold transition-all ${
                  statusFilter === pill.id
                    ? 'bg-white text-slate-900 shadow-sm'
                    : 'text-slate-500 hover:text-slate-800'
                }`}
              >
                {pill.label}
              </button>
            ))}
          </div>
        </div>

        {/* Sleek Search Bar */}
        <div className="mx-auto max-w-6xl mt-4">
          <div className="relative w-full max-w-xl">
            <Search className="w-4 h-4 text-slate-400 absolute left-4 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="text"
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder="Search seller by name or Zyora ID..."
              className="w-full h-11 pl-11 pr-10 rounded-full bg-slate-50 border border-slate-200/90 text-sm font-medium text-slate-900 placeholder:text-slate-400 shadow-[inset_0_1px_2px_rgba(15,23,42,0.03)] outline-none transition-all focus:bg-white focus:border-[#197477] focus:ring-4 focus:ring-[#197477]/10"
            />
            {query && (
              <button
                type="button"
                aria-label="Clear search"
                onClick={() => setQuery('')}
                className="absolute right-3 top-1/2 -translate-y-1/2 p-1 rounded-full text-slate-400 hover:bg-slate-200/70 hover:text-slate-700 transition-colors"
              >
                <X className="w-3.5 h-3.5" />
              </button>
            )}
          </div>
        </div>
      </div>

      {/* Main List Container */}
      <div className="p-5 md:p-7 flex-1 overflow-y-auto">
        <div className="mx-auto max-w-6xl">
          {message && (
            <div className="mb-4 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-xs font-semibold text-rose-700">
              {message}
            </div>
          )}

          {loading ? (
            <div className="rounded-2xl border border-slate-200/80 bg-white py-16 text-center shadow-sm">
              <div className="mx-auto h-7 w-7 animate-spin rounded-full border-2 border-[#197477] border-t-transparent" />
              <p className="mt-3 text-xs font-semibold text-slate-400">Loading sellers...</p>
            </div>
          ) : (
            <div className="w-full overflow-x-auto rounded-2xl border border-slate-200/80 bg-white shadow-[0_2px_12px_rgba(15,23,42,0.04)]">
              <table className="w-full text-left border-collapse min-w-[680px]">
                <thead>
                  <tr className="border-b border-slate-100 bg-slate-50/70 text-[11px] font-bold text-slate-500 uppercase tracking-wider">
                    <th className="py-3.5 pl-5 pr-2 w-16">S.No</th>
                    <th className="py-3.5 px-3">Seller</th>
                    <th className="py-3.5 px-3">User ID</th>
                    <th className="py-3.5 px-3">Status</th>
                    <th className="py-3.5 pl-3 pr-5 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {filteredUsers.map((user, index) => {
                    const isBusy = updating === user.id;
                    return (
                      <tr
                        key={user.id}
                        className="group hover:bg-slate-50/80 transition-colors"
                      >
                        <td className="py-3.5 pl-5 pr-2 text-xs font-bold text-slate-400 tabular-nums">
                          {index + 1}
                        </td>

                        <td className="py-3.5 px-3">
                          <div className="flex items-center gap-3">
                            <div
                              className={`w-10 h-10 rounded-full p-[2px] shrink-0 ${
                                user.active
                                  ? 'bg-gradient-to-tr from-[#197477] via-teal-400 to-rose-400'
                                  : 'bg-slate-200'
                              }`}
                            >
                              <div className="w-full h-full rounded-full overflow-hidden bg-white flex items-center justify-center text-[#197477] font-extrabold text-sm">
                                {user.image ? (
                                  <img
                                    src={user.image}
                                    alt={user.name}
                                    className="w-full h-full object-cover"
                                  />
                                ) : (
                                  user.name.charAt(0).toUpperCase()
                                )}
                              </div>
                            </div>
                            <div className="min-w-0">
                              <p className="text-sm font-bold text-slate-900 truncate max-w-[200px]">
                                {user.name}
                              </p>
                              <p className="text-[11px] font-medium text-slate-400">
                                {user.active ? 'Verified Seller' : 'Standard User'}
                              </p>
                            </div>
                          </div>
                        </td>

                        <td className="py-3.5 px-3">
                          <span className="inline-flex items-center rounded-lg bg-slate-100 px-2.5 py-1 font-mono text-xs font-bold text-slate-700">
                            {user.accountId || '—'}
                          </span>
                        </td>

                        <td className="py-3.5 px-3">
                          <button
                            type="button"
                            disabled={isBusy}
                            onClick={() => void toggleSeller(user)}
                            className={`inline-flex items-center gap-2 rounded-full px-3.5 py-1.5 text-xs font-bold transition-all disabled:opacity-50 cursor-pointer ${
                              user.active
                                ? 'bg-emerald-50 text-emerald-700 border border-emerald-200 hover:bg-emerald-100/80 shadow-xs'
                                : 'bg-white text-slate-700 border border-slate-300 hover:border-[#197477] hover:text-[#197477]'
                            }`}
                          >
                            <span
                              className={`h-2 w-2 rounded-full ${
                                isBusy
                                  ? 'bg-amber-400 animate-pulse'
                                  : user.active
                                  ? 'bg-emerald-500'
                                  : 'bg-slate-300'
                              }`}
                            />
                            <span>
                              {isBusy
                                ? 'Updating...'
                                : user.active
                                ? 'Active'
                                : 'Activate Seller'}
                            </span>
                          </button>
                        </td>

                        <td className="py-3.5 pl-3 pr-5 text-right">
                          <button
                            type="button"
                            onClick={() => void loadSellerDashboard(user)}
                            className="inline-flex items-center gap-1 rounded-full bg-gradient-to-r from-[#197477] to-[#1f8a8e] hover:from-[#156366] hover:to-[#197477] px-4 py-1.5 text-xs font-bold text-white shadow-sm transition-all active:scale-95 cursor-pointer"
                          >
                            <span>Open</span>
                            <ArrowUpRight className="w-3.5 h-3.5" />
                          </button>
                        </td>
                      </tr>
                    );
                  })}

                  {!filteredUsers.length && (
                    <tr>
                      <td
                        colSpan={5}
                        className="py-14 text-center text-sm font-semibold text-slate-400"
                      >
                        {query.trim()
                          ? 'No users found matching your search.'
                          : 'No active Seller Center users.'}
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
