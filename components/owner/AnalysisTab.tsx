'use client';

import React, { useEffect, useMemo, useState } from 'react';

type AnalysisTabProps = {
  users: any[];
  feedbacks: any[];
  supportChats: any[];
  privateMessages: any[];
  masterWalletHistory: any[];
  luckyBagHistory: any[];
  officialHistory: any[];
  loadingUsers: boolean;
  apiBase: string;
};

const number = (value: any) => {
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : 0;
};

const formatNumber = (value: number) => new Intl.NumberFormat('en-IN', { maximumFractionDigits: 0 }).format(value);

const Metric = ({ label, value, detail }: { label: string; value: string | number; detail?: string }) => (
  <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm min-w-0">
    <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">{label}</p>
    <p className="mt-2 text-2xl font-bold text-slate-800 break-words">{value}</p>
    {detail && <p className="mt-1 text-xs text-slate-500">{detail}</p>}
  </div>
);

const Breakdown = ({ title, rows }: { title: string; rows: { label: string; value: number }[] }) => {
  const total = rows.reduce((sum, row) => sum + row.value, 0);
  return (
    <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
      <h3 className="text-sm font-bold text-slate-800 mb-3">{title}</h3>
      <div className="space-y-3">
        {rows.map((row) => {
          const percent = total > 0 ? Math.min(100, (row.value / total) * 100) : 0;
          return (
            <div key={row.label}>
              <div className="flex justify-between gap-3 text-xs mb-1">
                <span className="text-slate-600">{row.label}</span>
                <span className="font-semibold text-slate-800 tabular-nums">{formatNumber(row.value)}</span>
              </div>
              <div className="h-2 rounded-full bg-slate-100 overflow-hidden">
                <div className="h-full rounded-full bg-[#197477]" style={{ width: percent + '%' }} />
              </div>
            </div>
          );
        })}
        {!rows.length && <p className="text-xs text-slate-500">No records available.</p>}
      </div>
    </section>
  );
};

export default function AnalysisTab({
  users,
  feedbacks,
  supportChats,
  privateMessages,
  masterWalletHistory,
  luckyBagHistory,
  officialHistory,
  loadingUsers,
  apiBase,
}: AnalysisTabProps) {
  const [rooms, setRooms] = useState<any[]>([]);
  const [roomsLoading, setRoomsLoading] = useState(true);
  const [roomsError, setRoomsError] = useState('');

  useEffect(() => {
    let active = true;
    const loadRooms = async () => {
      setRoomsLoading(true);
      setRoomsError('');
      try {
        const response = await fetch(`${apiBase}/api/rooms`, {
          method: 'GET',
          cache: 'no-store',
          headers: { Accept: 'application/json' },
        });
        if (!response.ok) throw new Error(`Rooms API returned ${response.status}`);
        const payload = await response.json();
        const list = Array.isArray(payload) ? payload : Array.isArray(payload?.rooms) ? payload.rooms : [];
        if (active) setRooms(list);
      } catch (error: any) {
        if (active) {
          setRooms([]);
          setRoomsError(error?.message || 'Unable to load room statistics');
        }
      } finally {
        if (active) setRoomsLoading(false);
      }
    };
    void loadRooms();
    return () => { active = false; };
  }, [apiBase]);

  const stats = useMemo(() => {
    const totalUsers = users.length;
    const onlineUsers = users.filter((user) => Boolean(user.isOnline || user.online || user.onlineStatus || user.roomId || user.currentRoomId)).length;
    const bannedUsers = users.filter((user) => Boolean(user.isBanned || user.isBlocked || /banned|blocked/i.test(String(user.accountStatus || user.status || '')))).length;
    const deletedUsers = users.filter((user) => /delete|deleted|removed/i.test(String(user.accountStatus || user.status || ''))).length;
    const activeUsers = Math.max(0, totalUsers - bannedUsers - deletedUsers);
    const coinBalance = users.reduce((sum, user) => sum + number(user.coins ?? user.coin ?? user.walletCoins ?? user.balance ?? user.wallet?.coins ?? user.wallet?.coin), 0);
    const diamondBalance = users.reduce((sum, user) => sum + number(user.diamonds ?? user.diamond ?? user.walletDiamonds ?? user.wallet?.diamonds ?? user.wallet?.diamond), 0);
    const roleCounts = new Map<string, number>();
    users.forEach((user) => {
      const role = String(user.role || 'NORMAL').toUpperCase();
      roleCounts.set(role, (roleCounts.get(role) || 0) + 1);
    });
    const feedbackPending = feedbacks.filter((item) => /pending|open|new/i.test(String(item.status || 'pending'))).length;
    const supportOpen = supportChats.filter((item) => !/closed|resolved|complete/i.test(String(item.status || 'open'))).length;
    const roomOnline = rooms.filter((room) => Boolean(room.isLive || room.isActive || room.status === 'live' || room.status === 'active' || number(room.onlineCount ?? room.memberCount ?? room.usersCount) > 0)).length;
    const transactionsValue = luckyBagHistory.reduce((sum, item) => sum + number(item.amount ?? item.coins ?? item.value), 0);
    return {
      totalUsers, onlineUsers, offlineUsers: Math.max(0, totalUsers - onlineUsers), bannedUsers, deletedUsers, activeUsers,
      coinBalance, diamondBalance, roleCounts: Array.from(roleCounts, ([label, value]) => ({ label, value })).sort((a, b) => b.value - a.value),
      feedbackPending, supportOpen, roomOnline, transactionsValue,
    };
  }, [users, feedbacks, supportChats, rooms, luckyBagHistory]);

  const refresh = () => {
    setRoomsError('');
    setRoomsLoading(true);
    fetch(`${apiBase}/api/rooms`, { cache: 'no-store', headers: { Accept: 'application/json' } })
      .then(async (response) => {
        if (!response.ok) throw new Error(`Rooms API returned ${response.status}`);
        const payload = await response.json();
        setRooms(Array.isArray(payload) ? payload : Array.isArray(payload?.rooms) ? payload.rooms : []);
      })
      .catch((error: any) => setRoomsError(error?.message || 'Unable to load room statistics'))
      .finally(() => setRoomsLoading(false));
  };

  return (
    <div className="h-full w-full overflow-y-auto p-5 md:p-6">
      <div className="flex flex-wrap items-center justify-between gap-3 mb-5">
        <div>
          <h2 className="text-xl font-bold text-slate-800">Application Analysis</h2>
          <p className="text-sm text-slate-500 mt-1">Live overview of the application data currently available to the Owner Panel.</p>
        </div>
        <button onClick={refresh} className="rounded-lg bg-[#197477] px-4 py-2 text-sm font-semibold text-white hover:bg-[#17696c]" disabled={roomsLoading}>
          {roomsLoading ? 'Refreshing…' : 'Refresh'}
        </button>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-3 mb-5">
        <Metric label="Total registered users" value={loadingUsers ? '…' : formatNumber(stats.totalUsers)} detail="Loaded from Owner users API" />
        <Metric label="Online users" value={formatNumber(stats.onlineUsers)} detail={`${formatNumber(stats.offlineUsers)} offline`} />
        <Metric label="Active users" value={formatNumber(stats.activeUsers)} detail={`${formatNumber(stats.bannedUsers)} banned · ${formatNumber(stats.deletedUsers)} deleted`} />
        <Metric label="Rooms" value={roomsLoading ? '…' : formatNumber(rooms.length)} detail={roomsError || `${formatNumber(stats.roomOnline)} currently active/live by available room fields`} />
        <Metric label="User coin balances" value={formatNumber(stats.coinBalance)} detail="Sum of balances returned for loaded users; not sales revenue" />
        <Metric label="User diamond balances" value={formatNumber(stats.diamondBalance)} detail="Sum of balances returned for loaded users" />
        <Metric label="Pending feedback" value={formatNumber(stats.feedbackPending)} detail={`${formatNumber(feedbacks.length)} feedback records loaded`} />
        <Metric label="Open support chats" value={formatNumber(stats.supportOpen)} detail={`${formatNumber(supportChats.length)} support conversations loaded`} />
      </div>

      <div className="grid grid-cols-1 xl:grid-cols-2 gap-3 mb-5">
        <Breakdown title="User status" rows={[
          { label: 'Online', value: stats.onlineUsers },
          { label: 'Offline', value: stats.offlineUsers },
          { label: 'Banned', value: stats.bannedUsers },
          { label: 'Deleted', value: stats.deletedUsers },
        ]} />
        <Breakdown title="User roles" rows={stats.roleCounts} />
      </div>

      <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm mb-5">
        <h3 className="text-sm font-bold text-slate-800 mb-3">Application activity records</h3>
        <div className="grid grid-cols-2 sm:grid-cols-3 xl:grid-cols-5 gap-3">
          <Metric label="Private messages" value={formatNumber(privateMessages.length)} />
          <Metric label="Wallet transfers" value={formatNumber(masterWalletHistory.length)} />
          <Metric label="Lucky Bag records" value={formatNumber(luckyBagHistory.length)} detail={`Recorded amount: ${formatNumber(stats.transactionsValue)}`} />
          <Metric label="Official messages" value={formatNumber(officialHistory.length)} />
          <Metric label="Support conversations" value={formatNumber(supportChats.length)} />
        </div>
      </section>

      <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-xs leading-5 text-amber-900">
        <strong>Data accuracy:</strong> These figures are calculated from records currently returned to this Owner Panel. Wallet balances are balances, not revenue; Lucky Bag totals include only the loaded transaction fields. Gift-send totals, room-cup contributions, game rounds/wins, family activity, installs, DAU/MAU, and revenue are not reported here unless the backend exposes their complete records. Missing backend metrics are intentionally not shown as zero.
      </div>
    </div>
  );
}
