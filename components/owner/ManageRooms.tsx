'use client';

import React, { useEffect, useMemo, useState } from 'react';
import { apiUrl } from '@/src/lib/api';

const ROOM_API_BASE = 'https://zyora-server-emo9.onrender.com';
const ROOM_CUP_API_BASE = 'https://zyora-server-emo9.onrender.com';

type RoomRecord = {
  id: string; name: string; dp: string; roomId: string; ownerId: string;
  ownerName: string; ownerImage: string; raw: any;
};

type RoomCache = { rooms: RoomRecord[]; expiresAt: number };
let roomsCache: RoomCache | null = null;
const ROOM_CACHE_TTL = 20_000;
const PAGE_SIZE = 25;

const textValue = (...values: unknown[]) => {
  const value = values.find((item) => item !== undefined && item !== null && String(item).trim() && String(item).trim() !== 'null');
  return value === undefined ? '' : String(value).trim();
};
const firstValue = (source: any, keys: string[]) => textValue(...keys.map((key) => source?.[key]));
const numberValue = (source: any, keys: string[]) => {
  for (const key of keys) {
    const value = Number(source?.[key]);
    if (source?.[key] !== undefined && source?.[key] !== null && Number.isFinite(value)) return value.toLocaleString('en-IN');
  }
  return '0';
};

function TealToggle({ checked, onChange }: { checked: boolean; onChange: () => void }) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      onClick={onChange}
      className={`relative inline-flex h-6 w-11 shrink-0 cursor-pointer items-center rounded-full transition-colors ${
        checked ? 'bg-[#197477]' : 'bg-slate-300'
      }`}
    >
      <span
        className={`inline-block h-4 w-4 transform rounded-full bg-white shadow transition-transform ${
          checked ? 'translate-x-6' : 'translate-x-1'
        }`}
      />
    </button>
  );
}

function HelpBadge({ title }: { title: string }) {
  return (
    <span
      title={title}
      className="ml-1 inline-flex h-3.5 w-3.5 items-center justify-center rounded-full border border-slate-300 text-[9px] font-semibold text-slate-400"
    >
      ?
    </span>
  );
}

export default function ManageRooms({ ownerSessionToken, initialOwnerIds, embedded = false }: { ownerSessionToken: string; initialOwnerIds?: string[]; embedded?: boolean }) {
  const [rooms, setRooms] = useState<RoomRecord[]>(() => roomsCache?.rooms || []);
  const [searchQuery, setSearchQuery] = useState('');
  const [stateFilter, setStateFilter] = useState<'all' | 'active' | 'inactive'>('all');
  const [liveFilter, setLiveFilter] = useState<'all' | 'yes' | 'no'>('all');
  const [currentPage, setCurrentPage] = useState(1);
  const [loading, setLoading] = useState(() => !roomsCache || roomsCache.expiresAt <= Date.now());
  const [selectedRoom, setSelectedRoom] = useState<RoomRecord | null>(null);
  const [editValues, setEditValues] = useState({ name: '', admin: '', micMode: '15', theme: '', password: '' });
  const [allowMessages, setAllowMessages] = useState(true);
  const [allowMic, setAllowMic] = useState(true);
  const [roomLive, setRoomLive] = useState(true);
  const [roomState, setRoomState] = useState<'Active' | 'Inactive'>('Active');
  const [dailyCoins, setDailyCoins] = useState('0');
  const [weeklyCoins, setWeeklyCoins] = useState('0');
  const [saving, setSaving] = useState(false);
  const [saveMessage, setSaveMessage] = useState('');

  const isRoomLive = (room: RoomRecord) => {
    const rawLive = room.raw?.isLive ?? room.raw?.live;
    if (typeof rawLive === 'boolean') return rawLive;
    if (typeof rawLive === 'number') return rawLive !== 0;
    if (typeof rawLive === 'string') return !['false', '0', 'no', 'offline'].includes(rawLive.toLowerCase());
    return true;
  };

  const getRoomState = (room: RoomRecord): 'Active' | 'Inactive' => {
    const rawState = firstValue(room.raw, ['state', 'status', 'roomState']);
    if (!rawState) return 'Active';
    return rawState.toLowerCase() === 'inactive' || rawState === '0' ? 'Inactive' : 'Active';
  };

  useEffect(() => {
    if (!selectedRoom) return;
    setEditValues({
      name: selectedRoom.name,
      admin: (Array.isArray(selectedRoom.raw.admin) ? selectedRoom.raw.admin : Array.isArray(selectedRoom.raw.admins) ? selectedRoom.raw.admins : []).join(', '),
      micMode: String(selectedRoom.raw.micMode ?? 15),
      theme: firstValue(selectedRoom.raw, ['theme', 'roomTheme', 'themeName', 'room_theme']) || 'default',
      password: firstValue(selectedRoom.raw, ['roomPassword', 'password', 'room_password', 'roomPass', 'passcode'])
    });
    setAllowMessages(selectedRoom.raw?.allowMessages ?? selectedRoom.raw?.allow_messages ?? true);
    setAllowMic(selectedRoom.raw?.allowMic ?? selectedRoom.raw?.allow_mic ?? true);
    setRoomLive(isRoomLive(selectedRoom));
    setRoomState(getRoomState(selectedRoom));
    setSaveMessage('');
    let active = true;
    const loadTotals = async () => {
      try {
        const [daily, weekly] = await Promise.all(['daily', 'weekly'].map(period =>
          fetch(`${ROOM_CUP_API_BASE}/api/rooms/${encodeURIComponent(selectedRoom.roomId)}/contributions?period=${period}`, { cache: 'no-store', headers: { Accept: 'application/json' } })
        ));
        const [dailyData, weeklyData] = await Promise.all([
          daily.ok ? daily.json() : Promise.resolve({ totalRoomCoins: 0 }),
          weekly.ok ? weekly.json() : Promise.resolve({ totalRoomCoins: 0 })
        ]);
        if (active) {
          setDailyCoins(Number(dailyData.totalRoomCoins || 0).toLocaleString('en-IN'));
          setWeeklyCoins(Number(weeklyData.totalRoomCoins || 0).toLocaleString('en-IN'));
        }
      } catch { if (active) { setDailyCoins('0'); setWeeklyCoins('0'); } }
    };
    void loadTotals();
    return () => { active = false; };
  }, [selectedRoom]);

  const saveRoomSettings = async () => {
    if (!selectedRoom || saving) return;
    setSaving(true); setSaveMessage('');
    try {
      const admin = editValues.admin.split(',').map(value => value.trim()).filter(Boolean);
      const payload: Record<string, unknown> = {
        accountId: selectedRoom.roomId,
        dp: selectedRoom.dp || '/default-avatar.png',
        name: editValues.name.trim(),
        admin,
        micMode: Number(editValues.micMode) || 15,
        theme: editValues.theme.trim() || 'default',
        country: firstValue(selectedRoom.raw, ['country', 'Country', 'roomCountry', 'room_country', 'countryName', 'roomCountryName']) || '🇮🇳'
      };
      if (editValues.password.trim()) payload.roomPassword = editValues.password.trim();
      const response = await fetch(`${ROOM_API_BASE}/api/rooms`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json', Authorization: `Bearer ${ownerSessionToken}` },
        body: JSON.stringify(payload)
      });
      const data = await response.json().catch(() => ({}));
      if (!response.ok || !data.success) throw new Error(data.error || 'Could not save room settings');
      const savedRoom = data.room && typeof data.room === 'object' ? data.room : payload;
      const updated = { ...selectedRoom, name: editValues.name.trim(), raw: { ...selectedRoom.raw, ...savedRoom, ...payload } };
      setSelectedRoom(updated);
      setRooms(current => {
        const next = current.map(room => room.roomId === updated.roomId ? updated : room);
        roomsCache = { rooms: next, expiresAt: Date.now() + ROOM_CACHE_TTL };
        return next;
      });
      setSaveMessage('Saved');
    } catch (error) {
      setSaveMessage(error instanceof Error ? error.message : 'Save failed');
    } finally { setSaving(false); }
  };

  useEffect(() => {
    let active = true;
    if (embedded) setSelectedRoom(null);
    const loadRooms = async () => {
      try {
        const [response, usersResponse] = await Promise.all([
          fetch(`${ROOM_API_BASE}/api/rooms?ownerPanel=true`, { cache: 'no-store', headers: { Accept: 'application/json', Authorization: `Bearer ${ownerSessionToken}` } }),
          fetch(apiUrl('/api/users'), { cache: 'no-store', headers: { Accept: 'application/json' } }).catch(() => null)
        ]);
        if (!response.ok) throw new Error(`Rooms API failed: ${response.status}`);
        const data = await response.json();
        const rows = Array.isArray(data?.rooms) ? data.rooms : [];
        let users: any[] = [];
        if (usersResponse?.ok) {
          const usersData = await usersResponse.json().catch(() => ({}));
          users = Array.isArray(usersData?.users) ? usersData.users : [];
        }
        const identityValues = (source: any) => [
          source?.uid, source?.firebaseUid, source?.firebaseUID, source?.userId,
          source?.id, source?._id, source?.appLongId, source?.accountId,
          source?.accountNumber, source?.displayAccountNumber, source?.displayUserNumber,
          source?.publicUserId, source?.hurryId, source?.zyoraId,
          source?.['Account ID'], source?.['Account Number']
        ].map(value => textValue(value)).filter(Boolean);
        const ownerImageOf = (source: any) => textValue(
          source?.image, source?.dp, source?.photo, source?.photoURL, source?.photoUrl,
          source?.avatar, source?.avatarUrl, source?.profileImage, source?.profileImageUrl,
          source?.profile_image, source?.imageUrl, source?.picture,
          source?.profile?.image, source?.profile?.avatar, source?.profile?.photo,
          source?.userData?.image, source?.userData?.avatar
        );
        const mapped: RoomRecord[] = rows.map((room: any, index: number) => {
          const ownerId = textValue(
            room.ownerUid, room.ownerId, room.ownerAccountId, room.owner?.uid,
            room.owner?.id, room.owner?.accountId, room.roomOwner?.uid,
            room.roomOwner?.id, room.roomOwner?.accountId, room.roomAdmin,
            room['Room Admin']
          );
          const owner = users.find(user => ownerId && identityValues(user).includes(ownerId));
          return {
            id: textValue(room._id, room.id, room.accountId, room.roomId, index + 1),
            name: textValue(room.name, room.roomName, room['Room Name']) || 'Room',
            dp: textValue(room.dp, room.image, room.roomDp, room['Room dp']),
            roomId: textValue(room.roomId, room.accountId, room.id, room['Room Admin']) || '—',
            ownerId: ownerId || '—',
            ownerName: textValue(room.ownerName, room.roomOwnerName, room.owner?.name, room.owner?.displayName, room.roomOwner?.name, owner?.name, owner?.displayName, owner?.userName) || '—',
            ownerImage: textValue(room.ownerImage, room.owner?.image, room.owner?.avatar, room.roomOwner?.image, ownerImageOf(owner)),
            raw: room
          };
        });
        roomsCache = { rooms: mapped, expiresAt: Date.now() + ROOM_CACHE_TTL };
        if (active) {
          setRooms(mapped);
          if (embedded && initialOwnerIds?.length) {
            const wanted = new Set(initialOwnerIds.map(value => String(value).trim()).filter(Boolean));
            const ownedRoom = mapped.find(room => wanted.has(room.ownerId) || [room.raw?.ownerUid, room.raw?.ownerId, room.raw?.ownerAccountId, room.raw?.createdBy, room.raw?.hostId, room.raw?.userId, room.roomId].some(value => value && wanted.has(String(value))));
            if (ownedRoom) setSelectedRoom(ownedRoom);
          }
        }
      } catch (error) {
        console.error('Owner Manage Rooms load failed:', error);
        if (active) setRooms([]);
      } finally {
        if (active) setLoading(false);
      }
    };
    void loadRooms();
    return () => { active = false; };
  }, [embedded, initialOwnerIds?.join('|')]);

  const filteredRooms = useMemo(() => {
    const query = searchQuery.trim().toLowerCase();
    return rooms.filter((room) => {
      const matchesQuery = !query || [room.name, room.roomId, room.ownerId, room.ownerName].some((value) => value.toLowerCase().includes(query));
      const stateVal = getRoomState(room).toLowerCase();
      const matchesState = stateFilter === 'all' || stateVal === stateFilter;
      const liveText = isRoomLive(room) ? 'yes' : 'no';
      const matchesLive = liveFilter === 'all' || liveText === liveFilter;
      return matchesQuery && matchesState && matchesLive;
    });
  }, [rooms, searchQuery, stateFilter, liveFilter]);

  const totalPages = Math.max(1, Math.ceil(filteredRooms.length / PAGE_SIZE));
  const safePage = Math.min(currentPage, totalPages);
  const paginatedRooms = useMemo(() => {
    const start = (safePage - 1) * PAGE_SIZE;
    return filteredRooms.slice(start, start + PAGE_SIZE);
  }, [filteredRooms, safePage]);

  const roomReports = useMemo(() => {
    if (!selectedRoom) return [];
    const reports = selectedRoom.raw?.reports;
    return Array.isArray(reports) ? reports : [];
  }, [selectedRoom]);

  const roomMembers = useMemo(() => {
    if (!selectedRoom) return [];
    if (Array.isArray(selectedRoom.raw?.members) && selectedRoom.raw.members.length > 0) {
      return selectedRoom.raw.members.map((member: any, idx: number) => ({
        id: textValue(member.id, member._id, idx + 1),
        uid: textValue(member.uid, member.userId, member.accountId) || '—',
        name: textValue(member.name, member.displayName, member.userName) || '—',
        role: textValue(member.role) || '0',
        state: textValue(member.state, member.status) || '0',
        online: textValue(member.online, member.isOnline) || '0',
        expiresAt: textValue(member.expiresAt, member.expires_at),
        joinedAt: textValue(member.joinedAt, member.joined_at, member.createdAt),
        leftAt: textValue(member.leftAt, member.left_at, member.updatedAt)
      }));
    }

    const admins = editValues.admin.split(',').map((item) => item.trim()).filter(Boolean);
    const createdAt = firstValue(selectedRoom.raw, ['createdAt', 'created_at']);
    const updatedAt = firstValue(selectedRoom.raw, ['updatedAt', 'updated_at']);

    return [
      {
        id: selectedRoom.roomId,
        uid: selectedRoom.ownerId,
        name: selectedRoom.ownerName,
        role: 'Owner',
        state: '9',
        online: roomLive ? '1' : '0',
        expiresAt: '',
        joinedAt: createdAt,
        leftAt: updatedAt
      },
      ...admins
        .filter((adminId) => adminId !== selectedRoom.ownerId)
        .map((adminId, idx) => ({
          id: `${selectedRoom.roomId}-${idx + 1}`,
          uid: adminId,
          name: adminId,
          role: 'Admin',
          state: '9',
          online: '0',
          expiresAt: '',
          joinedAt: createdAt,
          leftAt: ''
        }))
    ];
  }, [selectedRoom, editValues.admin, roomLive]);

  // Open View: Room Details (Room Owner yahin show hoga)
  if (selectedRoom) {
    const roomType = firstValue(selectedRoom.raw, ['type', 'roomType']) || '0';

    return (
      <div className="flex flex-col h-full bg-[#f5f6f8]">
        <div className="px-6 pt-5 pb-3 bg-[#f5f6f8]">
          <div className="flex items-start justify-between gap-4">
            <div>
              <h2 className="text-2xl font-medium text-slate-800 leading-tight">Room</h2>
              <p className="text-xs text-slate-400 mt-0.5">
                {selectedRoom.ownerName !== '—' ? selectedRoom.ownerName : selectedRoom.name}
              </p>
            </div>
            <div className="flex items-center gap-2 text-xs text-slate-500">
              <span className="rounded-md border border-slate-200 bg-white px-3 py-1.5 font-medium text-slate-600">
                Daily: {dailyCoins}
              </span>
              <span className="rounded-md border border-slate-200 bg-white px-3 py-1.5 font-medium text-slate-600">
                Weekly: {weeklyCoins}
              </span>
            </div>
          </div>

          {!embedded && <div className="mt-4">
            <button
              type="button"
              onClick={() => setSelectedRoom(null)}
              className="rounded-md bg-[#197477] hover:bg-[#17696c] px-4 py-2 text-xs font-medium text-white transition-colors"
            >
              Back to Rooms
            </button>
          </div>}
        </div>

        <div className="px-6 pb-8 pt-2 flex-1 overflow-y-auto space-y-5">
          {/* Room Owner Card (Sirf Open karne par show hoga) */}
          <section className="rounded-xl border border-slate-200/80 bg-white p-5 shadow-[0_1px_2px_rgba(0,0,0,0.03)]">
            <h3 className="text-[15px] font-semibold text-slate-800 mb-3">Room Owner</h3>
            <div className="flex items-center gap-3">
              <div className="w-10 h-10 rounded-[12px] overflow-hidden border border-slate-200 bg-slate-100 shrink-0 flex items-center justify-center text-[#197477] text-sm font-bold">
                {selectedRoom.ownerImage ? (
                  <img src={selectedRoom.ownerImage} alt={selectedRoom.ownerName} className="w-full h-full object-cover" />
                ) : selectedRoom.ownerName === '—' ? (
                  '?'
                ) : (
                  selectedRoom.ownerName.charAt(0).toUpperCase()
                )}
              </div>
              <div className="min-w-0">
                <p className="text-sm font-semibold text-slate-800 truncate">{selectedRoom.ownerName}</p>
                <p className="text-xs text-slate-500">Owner ID: #{selectedRoom.ownerId}</p>
              </div>
            </div>
          </section>

          {/* Room Details Card */}
          <section className="rounded-xl border border-slate-200/80 bg-white p-5 shadow-[0_1px_2px_rgba(0,0,0,0.03)]">
            <h3 className="text-[15px] font-semibold text-slate-800 mb-4">Room Details</h3>

            <div className="grid grid-cols-2 md:grid-cols-4 gap-x-4 gap-y-4">
              {/* Row 1 */}
              <label className="min-w-0 block">
                <span className="mb-1.5 block text-xs font-medium text-slate-500">Title</span>
                <input
                  type="text"
                  value={editValues.name}
                  onChange={(event) => setEditValues((current) => ({ ...current, name: event.target.value }))}
                  className="w-full min-w-0 rounded-md border border-slate-200 bg-white px-3 py-2 text-xs text-slate-700 outline-none focus:border-[#197477]"
                />
              </label>

              <label className="min-w-0 block">
                <span className="mb-1.5 block text-xs font-medium text-slate-500">Type</span>
                <input
                  type="text"
                  value={roomType}
                  readOnly
                  className="w-full min-w-0 rounded-md border border-slate-200 bg-white px-3 py-2 text-xs text-slate-700 outline-none"
                />
              </label>

              <label className="min-w-0 block">
                <span className="mb-1.5 block text-xs font-medium text-slate-500">Icon</span>
                <input
                  type="text"
                  value={selectedRoom.dp || ''}
                  readOnly
                  className="w-full min-w-0 rounded-md border border-slate-200 bg-white px-3 py-2 text-xs text-slate-600 outline-none"
                />
              </label>

              <label className="min-w-0 block">
                <span className="mb-1.5 block text-xs font-medium text-slate-500">Bg</span>
                <input
                  type="text"
                  value={editValues.theme}
                  onChange={(event) => setEditValues((current) => ({ ...current, theme: event.target.value }))}
                  className="w-full min-w-0 rounded-md border border-slate-200 bg-white px-3 py-2 text-xs text-slate-700 outline-none focus:border-[#197477]"
                />
              </label>

              {/* Row 2 */}
              <label className="min-w-0 block">
                <span className="mb-1.5 block text-xs font-medium text-slate-500">Password</span>
                <input
                  type="text"
                  value={editValues.password}
                  onChange={(event) => setEditValues((current) => ({ ...current, password: event.target.value }))}
                  className="w-full min-w-0 rounded-md border border-slate-200 bg-white px-3 py-2 text-xs text-slate-700 outline-none focus:border-[#197477]"
                />
              </label>

              <label className="min-w-0 block">
                <span className="mb-1.5 block text-xs font-medium text-slate-500">Seat count</span>
                <input
                  type="text"
                  value={editValues.micMode}
                  onChange={(event) => setEditValues((current) => ({ ...current, micMode: event.target.value }))}
                  className="w-full min-w-0 rounded-md border border-slate-200 bg-white px-3 py-2 text-xs text-slate-700 outline-none focus:border-[#197477]"
                />
              </label>

              <div className="min-w-0">
                <span className="mb-2 flex items-center text-xs font-medium text-slate-500">
                  Allow messages
                  <HelpBadge title="Allow users to send chat messages in this room" />
                </span>
                <TealToggle checked={allowMessages} onChange={() => setAllowMessages((prev) => !prev)} />
              </div>

              <div className="min-w-0">
                <span className="mb-2 flex items-center text-xs font-medium text-slate-500">
                  Allow mic
                  <HelpBadge title="Allow users to take a mic seat in this room" />
                </span>
                <TealToggle checked={allowMic} onChange={() => setAllowMic((prev) => !prev)} />
              </div>

              {/* Row 3 */}
              <label className="min-w-0 block">
                <span className="mb-1.5 block text-xs font-medium text-slate-500">Carizma</span>
                <input
                  type="text"
                  value={weeklyCoins}
                  readOnly
                  className="w-full min-w-0 rounded-md border border-slate-200 bg-white px-3 py-2 text-xs text-slate-700 outline-none"
                />
              </label>

              <div className="min-w-0">
                <span className="mb-2 flex items-center text-xs font-medium text-slate-500">
                  Live
                  <HelpBadge title="Room live status" />
                </span>
                <TealToggle checked={roomLive} onChange={() => setRoomLive((prev) => !prev)} />
              </div>

              <label className="min-w-0 block">
                <span className="mb-1.5 block text-xs font-medium text-slate-500">State</span>
                <select
                  value={roomState}
                  onChange={(event) => setRoomState(event.target.value as 'Active' | 'Inactive')}
                  className="w-full min-w-0 rounded-md border border-slate-200 bg-white px-3 py-2 text-xs text-slate-700 outline-none focus:border-[#197477]"
                >
                  <option value="Active">Active</option>
                  <option value="Inactive">Inactive</option>
                </select>
              </label>

              <div className="min-w-0 flex items-end justify-end gap-2">
                {saveMessage && <span className="text-xs font-medium text-slate-500 pb-2">{saveMessage}</span>}
                <button
                  type="button"
                  disabled={saving}
                  onClick={saveRoomSettings}
                  className="rounded-md bg-[#197477] hover:bg-[#17696c] px-5 py-2 text-xs font-medium text-white transition-colors disabled:opacity-50"
                >
                  {saving ? 'Saving...' : 'Save'}
                </button>
              </div>
            </div>
          </section>

          {/* Moderation Card */}
          <section className="rounded-xl border border-slate-200/80 bg-white p-5 shadow-[0_1px_2px_rgba(0,0,0,0.03)]">
            <h3 className="text-[15px] font-semibold text-slate-800 mb-3">Moderation</h3>
            <p className="text-xs font-semibold text-slate-700 mb-1.5">Reports</p>
            {roomReports.length > 0 ? (
              <ul className="space-y-1.5 text-xs text-slate-600">
                {roomReports.map((report: any, idx: number) => (
                  <li key={idx} className="rounded-md bg-slate-50 px-3 py-2">
                    {typeof report === 'string' ? report : textValue(report.reason, report.message, JSON.stringify(report))}
                  </li>
                ))}
              </ul>
            ) : (
              <p className="text-xs text-slate-400">No records.</p>
            )}
          </section>

          {/* Members Card */}
          <section className="rounded-xl border border-slate-200/80 bg-white p-5 shadow-[0_1px_2px_rgba(0,0,0,0.03)]">
            <h3 className="text-[15px] font-semibold text-slate-800 mb-3">Members</h3>
            <div className="w-full overflow-x-auto pb-2">
              <table className="w-full text-left border-collapse min-w-[780px]">
                <thead>
                  <tr className="border-b border-slate-100 text-[10px] font-semibold text-slate-400 uppercase tracking-wider">
                    <th className="py-2.5 pr-4">ID</th>
                    <th className="py-2.5 px-3">UID</th>
                    <th className="py-2.5 px-3">NAME</th>
                    <th className="py-2.5 px-3">ROLE</th>
                    <th className="py-2.5 px-3">STATE</th>
                    <th className="py-2.5 px-3">ONLINE</th>
                    <th className="py-2.5 px-3">EXPIRES AT</th>
                    <th className="py-2.5 px-3">JOINED AT</th>
                    <th className="py-2.5 pl-3">LEFT AT</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 text-xs text-slate-600">
                  {roomMembers.map((member) => (
                    <tr key={`${member.role}-${member.uid}-${member.id}`} className="hover:bg-slate-50/60">
                      <td className="py-3 pr-4 whitespace-nowrap">{member.id}</td>
                      <td className="py-3 px-3 whitespace-nowrap">{member.uid}</td>
                      <td className="py-3 px-3 whitespace-nowrap font-medium text-slate-700">{member.name}</td>
                      <td className="py-3 px-3 whitespace-nowrap">{member.role}</td>
                      <td className="py-3 px-3 whitespace-nowrap">{member.state}</td>
                      <td className="py-3 px-3 whitespace-nowrap">{member.online}</td>
                      <td className="py-3 px-3 whitespace-nowrap">{member.expiresAt}</td>
                      <td className="py-3 px-3 whitespace-nowrap">{member.joinedAt}</td>
                      <td className="py-3 pl-3 whitespace-nowrap">{member.leftAt}</td>
                    </tr>
                  ))}
                  {!roomMembers.length && (
                    <tr>
                      <td colSpan={9} className="py-6 text-center text-xs text-slate-400">
                        No members found
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </section>
        </div>
      </div>
    );
  }

  // Embedded User Detail view must never fall back to the complete room list.
  if (embedded) {
    return <div className="rounded-lg border border-slate-200 bg-slate-50 p-4 text-xs text-slate-500">{loading ? 'Loading room details...' : 'No room found for this user.'}</div>;
  }

  // List View: Voice Rooms Table (S.No added, Square DP 12dp curve, Owner removed)
  return (
    <div className="flex flex-col h-full bg-[#f5f6f8]">
      <div className="px-6 py-4 border-b border-slate-200/80 bg-white flex items-center justify-between">
        <div>
          <h2 className="text-xl font-semibold text-slate-800 leading-tight">Rooms</h2>
          <p className="text-xs text-slate-400 font-medium mt-0.5">Total Rooms: {rooms.length}</p>
        </div>
      </div>

      <div className="p-5 md:p-6 flex-1 overflow-y-auto">
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 items-end mb-5">
          <div>
            <label className="block text-[11px] font-medium text-slate-500 mb-1">Search</label>
            <input
              type="text"
              value={searchQuery}
              onChange={(event) => {
                setSearchQuery(event.target.value);
                setCurrentPage(1);
              }}
              placeholder="Search room, ID, owner..."
              className="w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-xs font-medium text-slate-800 placeholder:text-slate-400 outline-none focus:border-[#197477]"
            />
          </div>

          <div>
            <label className="block text-[11px] font-medium text-slate-500 mb-1">State</label>
            <select
              value={stateFilter}
              onChange={(event) => {
                setStateFilter(event.target.value as 'all' | 'active' | 'inactive');
                setCurrentPage(1);
              }}
              className="w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-xs font-medium text-slate-700 outline-none focus:border-[#197477]"
            >
              <option value="all">All</option>
              <option value="active">Active</option>
              <option value="inactive">Inactive</option>
            </select>
          </div>

          <div>
            <label className="block text-[11px] font-medium text-slate-500 mb-1">Live</label>
            <select
              value={liveFilter}
              onChange={(event) => {
                setLiveFilter(event.target.value as 'all' | 'yes' | 'no');
                setCurrentPage(1);
              }}
              className="w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-xs font-medium text-slate-700 outline-none focus:border-[#197477]"
            >
              <option value="all">All</option>
              <option value="yes">Yes</option>
              <option value="no">No</option>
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

        <div className="rounded-xl border border-slate-200/80 bg-white shadow-sm overflow-hidden">
          <div className="px-5 pt-4 pb-3 border-b border-slate-100">
            <h3 className="text-sm font-semibold text-slate-800">Voice Rooms</h3>
          </div>

          {loading ? (
            <div className="py-12 text-center text-slate-400 font-medium text-xs">Loading rooms...</div>
          ) : (
            <div className="w-full overflow-x-auto">
              <table className="w-full text-left border-collapse min-w-[780px]">
                <thead>
                  <tr className="border-b border-slate-100 text-[10px] font-semibold text-slate-400 uppercase tracking-wider">
                    <th className="py-3 pl-5 pr-3 w-16">S.NO</th>
                    <th className="py-3 px-3">ID</th>
                    <th className="py-3 px-3">ROOM</th>
                    <th className="py-3 px-3">LIVE</th>
                    <th className="py-3 px-3">STATE</th>
                    <th className="py-3 px-3">SEATS</th>
                    <th className="py-3 px-3">COINS</th>
                    <th className="py-3 pl-3 pr-5 text-right">ACTION</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 text-xs">
                  {paginatedRooms.map((room, index) => {
                    const live = isRoomLive(room);
                    const state = getRoomState(room);
                    const seats = room.raw?.micMode ?? room.raw?.seatCount ?? 15;
                    const coins = numberValue(room.raw, ['totalRoomCoins', 'coins', 'totalCoins', 'roomCoins', 'charisma', 'weeklyCoins', 'dailyCoins']);
                    const serialNumber = (safePage - 1) * PAGE_SIZE + index + 1;

                    return (
                      <tr key={room.id} className="hover:bg-slate-50/70 transition-colors">
                        <td className="py-2.5 pl-5 pr-3 font-medium text-slate-500 whitespace-nowrap tabular-nums">
                          {serialNumber}
                        </td>
                        <td className="py-2.5 px-3 font-medium text-slate-600 whitespace-nowrap">
                          {room.roomId}
                        </td>
                        <td className="py-2.5 px-3">
                          <div className="flex items-center gap-2.5">
                            <div className="w-10 h-10 rounded-[12px] overflow-hidden border border-slate-200 bg-slate-100 shrink-0 flex items-center justify-center text-[#197477] text-xs font-bold">
                              {room.dp ? (
                                <img src={room.dp} alt={room.name} className="w-full h-full object-cover" />
                              ) : (
                                room.name.charAt(0).toUpperCase()
                              )}
                            </div>
                            <span className="font-medium text-slate-700">{room.name}</span>
                          </div>
                        </td>
                        <td className="py-2.5 px-3 text-slate-600 font-medium">
                          {live ? 'Yes' : 'No'}
                        </td>
                        <td className="py-2.5 px-3">
                          <span
                            className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${
                              state === 'Active'
                                ? 'bg-emerald-50 text-emerald-600'
                                : 'bg-slate-100 text-slate-500'
                            }`}
                          >
                            {state}
                          </span>
                        </td>
                        <td className="py-2.5 px-3 text-slate-700 font-medium">{seats}</td>
                        <td className="py-2.5 px-3 text-slate-700 font-medium whitespace-nowrap">{coins}</td>
                        <td className="py-2.5 pl-3 pr-5 text-right whitespace-nowrap">
                          <button
                            type="button"
                            onClick={() => setSelectedRoom(room)}
                            className="rounded-md bg-[#197477] hover:bg-[#17696c] px-4 py-1.5 text-xs font-semibold text-white transition-colors"
                          >
                            Open
                          </button>
                        </td>
                      </tr>
                    );
                  })}

                  {!paginatedRooms.length && (
                    <tr>
                      <td colSpan={8} className="py-12 text-center text-xs font-medium text-slate-400">
                        No rooms found
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          )}
        </div>

        {!loading && filteredRooms.length > 0 && (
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
              Page {safePage} of {totalPages}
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
