'use client';

import { Search } from 'lucide-react';

type ManageUsersProps = {
  users: any[];
  selectedManageUser: any | null;
  setSelectedManageUser: (user: any | null) => void;
  loadingUsers: boolean;
  searchQuery: string;
  handleSearchQueryChange: (event: any) => void;
  selectedUserStatusFilter: 'All' | 'Online' | 'Offline' | 'Banned';
  setSelectedUserStatusFilter: (value: 'All' | 'Online' | 'Offline' | 'Banned') => void;
  selectedRoleFilter: string;
  setSelectedRoleFilter: (value: string) => void;
  setUsersPage: (value: any) => void;
  usersPage: number;
  usersPageSize: number;
  usersPageCount: number;
  paginatedUsers: any[];
  filteredUsers: any[];
  ownerUserImageUrl: (value: any) => string;
};

export default function ManageUsers({
  users, selectedManageUser, setSelectedManageUser, loadingUsers,
  searchQuery, handleSearchQueryChange, selectedUserStatusFilter,
  setSelectedUserStatusFilter, selectedRoleFilter, setSelectedRoleFilter,
  setUsersPage, usersPage, usersPageSize, usersPageCount,
  paginatedUsers, filteredUsers, ownerUserImageUrl
}: ManageUsersProps) {
  return (
    <>
        {!selectedManageUser && (
          <div className="flex flex-col h-full bg-[#f5f6f8]">
            <div className="px-6 py-5 border-b border-slate-200 bg-white shadow-sm">
              <div className="flex items-center justify-between gap-4">
                <h2 className="text-xl font-bold text-slate-800">Users</h2>
                <span className="text-xs font-semibold px-3 py-1 bg-slate-100 text-slate-600 rounded-full">Total Users: {users.length.toLocaleString()}</span>
              </div>
              <div className="mt-5 flex flex-nowrap items-center gap-3 overflow-x-auto">
                <div className="relative w-[140px] md:w-[220px] shrink-0">
                  <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-3" />
                  <input
                    type="text"
                    value={searchQuery}
                    onChange={handleSearchQueryChange}
                    placeholder="Search by ID or name..."
                    className="w-full pl-10 pr-4 py-2.5 bg-slate-50 border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-blue-400 font-medium text-slate-900 placeholder:text-slate-400 caret-slate-900"
                  />
                </div>
                <div className="flex flex-nowrap items-center gap-2 shrink-0">
                  {(['All', 'Online', 'Offline', 'Banned'] as const).map((filter) => (
                    <button
                      key={filter}
                      type="button"
                      onClick={() => { setSelectedUserStatusFilter(filter); setUsersPage(1); }}
                      className={`px-4 py-2 rounded-lg text-xs font-bold transition-colors ${selectedUserStatusFilter === filter ? 'bg-[#197477] text-white' : 'bg-slate-100 text-slate-600 hover:bg-slate-200'}`}
                    >
                      {filter}
                    </button>
                  ))}
                  <select
                    value={selectedRoleFilter}
                    onChange={(e) => { setSelectedRoleFilter(e.target.value); setUsersPage(1); }}
                    aria-label="Filter by role"
                    className="px-3 py-2 bg-white border border-slate-200 rounded-lg text-xs font-semibold text-slate-700 outline-none hover:bg-slate-50 cursor-pointer"
                  >
                    <option value="All Roles">Filter</option>
                    <option>NORMAL</option>
                    <option>HOST</option>
                    <option>AGENCY</option>
                    <option>ADMIN</option>
                  </select>
                  <span className="px-3 py-2 rounded-lg bg-slate-50 border border-slate-200 text-xs font-bold text-slate-600">A–Z</span>
                </div>
              </div>
            </div>

            <div className="p-5 md:p-6 flex-1 overflow-y-auto">

              {loadingUsers ? (
                <div className="py-12 text-center text-slate-400 font-medium text-sm">
                  Loading real user database...
                </div>
              ) : (
                <div className="w-full overflow-x-auto rounded-xl border border-slate-200 bg-white shadow-sm">
                  <table className="w-full text-left border-collapse min-w-[920px]">
                    <thead>
                      <tr className="border-b border-slate-100 text-[10px] font-semibold text-slate-500 uppercase tracking-wide">
                        <th className="py-3 pl-4 pr-2 w-14">S.No</th>
                        <th className="py-3 px-2">User</th>
                        <th className="py-3 px-2">ID Number</th>
                        <th className="py-3 px-2">Gmail</th>
                        <th className="py-3 px-2">State</th>
                        <th className="py-3 px-2">Coins</th>
                        <th className="py-3 px-2">Diamond</th>
                        <th className="py-3 px-2">Rooms</th>
                        <th className="py-3 pr-4 text-right">Action</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {paginatedUsers.map((u, idx) => {
                        const userData = u as any;
                        const isOnline = Boolean(userData.isOnline || userData.online || userData.onlineStatus || userData.roomId || userData.currentRoomId);
                        const userState = String(userData.accountStatus || userData.state || (userData.isBlocked ? 'Blocked' : 'Active'));
                        const coins = Number(userData.coins ?? 0);
                        const diamonds = Number(userData.diamonds ?? 0);
                        const roomsCreated = Number(userData.roomsCreated ?? 0);
                        return (
                          <tr key={u.id} className="hover:bg-slate-50/70 transition-colors">
                            <td className="py-3 pl-4 pr-2 text-xs text-slate-500 tabular-nums">{(usersPage - 1) * usersPageSize + idx + 1}</td>
                            <td className="py-3 px-2">
                              <div className="flex items-center gap-2.5 min-w-0">
                                {u.image ? (
                                  <div className="w-9 h-9 rounded-full overflow-hidden border border-slate-200 shrink-0 bg-slate-50">
                                    <img
                                      src={ownerUserImageUrl(u.image)}
                                      alt={u.name}
                                      className="w-full h-full object-cover"
                                      onError={(e) => {
                                        (e.target as HTMLImageElement).style.display = 'none';
                                        const parent = (e.target as HTMLImageElement).parentElement;
                                        if (parent && !parent.querySelector('.avatar-fallback')) {
                                          const div = document.createElement('div');
                                          div.className = 'avatar-fallback w-full h-full bg-slate-100 text-slate-600 font-semibold flex items-center justify-center text-sm';
                                          div.textContent = u.name.charAt(0).toUpperCase();
                                          parent.appendChild(div);
                                        }
                                      }}
                                    />
                                  </div>
                                ) : (
                                  <div className="w-9 h-9 rounded-full bg-slate-100 text-slate-600 flex items-center justify-center font-semibold text-sm shrink-0">
                                    {u.name.charAt(0).toUpperCase()}
                                  </div>
                                )}
                                <div className="flex flex-col min-w-0">
                                  <span className="text-xs font-medium text-slate-800 truncate max-w-[150px]">{u.name}</span>
                                </div>
                              </div>
                            </td>
                            <td className="py-3 px-2 text-xs text-slate-600 tabular-nums">{u.hurryId || u.id || '—'}</td>
                            <td className="py-3 px-2 text-xs text-slate-600">
                              <span className="block max-w-[220px] truncate" title={u.email || ''}>{u.email && u.email !== '—' ? u.email : '—'}</span>
                            </td>
                            <td className="py-3 px-2">
                              <span className={`inline-flex px-2 py-1 rounded-full text-[10px] font-medium ${/active/i.test(userState) ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-600'}`}>
                                {userState}
                              </span>
                            </td>
                            <td className="py-3 px-2 text-xs text-slate-600 tabular-nums">{Number(coins || 0).toLocaleString()}</td>
                            <td className="py-3 px-2 text-xs text-slate-600 tabular-nums">{Number(diamonds || 0).toLocaleString()}</td>
                            <td className="py-3 px-2 text-xs text-slate-600 tabular-nums">{roomsCreated}</td>
                            <td className="py-3 pr-4 text-right">
                              <button
                                type="button"
                                onClick={() => setSelectedManageUser(userData)}
                                className="px-3 py-1.5 rounded-md bg-[#197477] hover:bg-[#17696c] text-white text-[10px] font-semibold transition-colors"
                              >
                                Open
                              </button>
                            </td>
                          </tr>
                        );
                      })}
                      {filteredUsers.length === 0 && (
                        <tr>
                          <td colSpan={9} className="py-8 text-center text-slate-400 font-medium text-sm">
                            No users found matching query
                          </td>
                        </tr>
                      )}
                    </tbody>
                  </table>
                </div>
              )}
              {!loadingUsers && filteredUsers.length > 0 && (
                <div className="mt-5 flex items-center justify-between border-t border-slate-100 pt-4">
                  <span className="text-xs font-medium text-slate-500">
                    Showing {(usersPage - 1) * usersPageSize + 1}–{Math.min(usersPage * usersPageSize, filteredUsers.length)} of {filteredUsers.length} users
                  </span>
                  <div className="flex items-center gap-2">
                    <button type="button" disabled={usersPage <= 1} onClick={() => setUsersPage(page => Math.max(1, page - 1))} className="rounded-lg border border-slate-200 px-3 py-2 text-xs font-semibold text-slate-600 disabled:cursor-not-allowed disabled:opacity-40">Previous</button>
                    <span className="min-w-[74px] text-center text-xs font-semibold text-slate-600">Page {usersPage} of {usersPageCount}</span>
                    <button type="button" disabled={usersPage >= usersPageCount} onClick={() => setUsersPage(page => Math.min(usersPageCount, page + 1))} className="rounded-lg border border-slate-200 px-3 py-2 text-xs font-semibold text-slate-600 disabled:cursor-not-allowed disabled:opacity-40">Next</button>
                  </div>
                </div>
              )}
            </div>
          </div>
        )}

        {selectedManageUser && (
          <div className="flex-1 min-h-0 overflow-y-auto bg-[#f5f6fa] p-4 md:p-6">
            <div className="mx-auto max-w-5xl space-y-4">
              <div className="flex items-center justify-between gap-3">
                <div>
                  <h2 className="text-xl font-bold text-slate-800">User</h2>
                  <p className="text-xs text-slate-400">User Details</p>
                </div>
                <button type="button" onClick={() => setSelectedManageUser(null)} className="rounded-md bg-[#197477] px-4 py-2 text-xs font-semibold text-white hover:bg-[#17696c]">Back to Users</button>
              </div>

              <section className="rounded-md border border-slate-200 bg-white p-4 shadow-sm">
                <h3 className="mb-3 text-sm font-semibold text-slate-800">User Details</h3>
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
                  {[
                    ["Name", selectedManageUser.name || ""],
                    ["Username", selectedManageUser.username || ""],
                    ["Country", selectedManageUser.country || ""],
                    ["Birthday", selectedManageUser.birthday || selectedManageUser.birthDate || ""],
                    ["Comment", selectedManageUser.comment || ""],
                    ["Avatar", selectedManageUser.image || ""],
                    ["Gender", selectedManageUser.gender ?? selectedManageUser.genderType ?? selectedManageUser.sex ?? "—"],
                    ["Position", selectedManageUser.position || selectedManageUser.role || "User"],
                    ["State", selectedManageUser.accountStatus || selectedManageUser.state || "Active"]
                  ].map(([label, value]) => (
                    <label key={label} className="block min-w-0 text-[11px] font-medium text-slate-600">
                      <span className="mb-1 block">{label}</span>
                      <input readOnly value={String(value ?? "")} className="w-full rounded border border-slate-200 bg-white px-2.5 py-2 text-xs text-slate-700 outline-none" />
                    </label>
                  ))}
                </div>
              </section>

              <section className="rounded-md border border-slate-200 bg-white p-4 shadow-sm">
                <h3 className="mb-3 text-sm font-semibold text-slate-800">Controls</h3>
                <div className="space-y-3">
                  <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                    <label className="block text-[11px] font-medium text-slate-600">Coins<input readOnly value={Number(selectedManageUser.coins ?? selectedManageUser.coin ?? selectedManageUser.walletCoins ?? selectedManageUser.balance ?? selectedManageUser.wallet?.coins ?? selectedManageUser.wallet?.coin ?? 0).toLocaleString("en-IN")} className="mt-1 w-full rounded border border-slate-200 bg-slate-50 px-2.5 py-2 text-xs text-slate-700" /></label>
                    <label className="block text-[11px] font-medium text-slate-600">Diamonds<input readOnly value={Number(selectedManageUser.diamonds ?? selectedManageUser.diamond ?? selectedManageUser.walletDiamonds ?? selectedManageUser.wallet?.diamonds ?? selectedManageUser.wallet?.diamond ?? 0).toLocaleString("en-IN")} className="mt-1 w-full rounded border border-slate-200 bg-slate-50 px-2.5 py-2 text-xs text-slate-700" /></label>
                  </div>
                  <label className="block text-[11px] font-medium text-slate-600">Coins delta · Current: {Number(selectedManageUser.coins ?? selectedManageUser.coin ?? selectedManageUser.walletCoins ?? selectedManageUser.balance ?? selectedManageUser.wallet?.coins ?? selectedManageUser.wallet?.coin ?? 0).toLocaleString("en-IN")}<input type="number" defaultValue="0" className="mt-1 w-full rounded border border-slate-200 px-2.5 py-2 text-xs text-slate-700" /></label>
                  <label className="block text-[11px] font-medium text-slate-600">Diamond delta · Current: {Number(selectedManageUser.diamonds ?? selectedManageUser.diamond ?? selectedManageUser.walletDiamonds ?? selectedManageUser.wallet?.diamonds ?? selectedManageUser.wallet?.diamond ?? 0).toLocaleString("en-IN")}<input type="number" defaultValue="0" className="mt-1 w-full rounded border border-slate-200 px-2.5 py-2 text-xs text-slate-700" /></label>
                  <label className="block text-[11px] font-medium text-slate-600">Note<input defaultValue="admin adjustment" className="mt-1 w-full rounded border border-slate-200 px-2.5 py-2 text-xs text-slate-700" /></label>
                  <button type="button" disabled title="Balance adjustment API is not connected" className="w-full rounded bg-[#197477] px-3 py-2 text-xs font-semibold text-white opacity-60">Adjust balance</button>
                  <label className="block text-[11px] font-medium text-slate-600">VIP plan<select defaultValue="VIP 1 - 30 days" className="mt-1 w-full rounded border border-slate-200 bg-white px-2.5 py-2 text-xs text-slate-700"><option>VIP 1 - 30 days</option><option>VIP 2 - 30 days</option><option>VIP 3 - 30 days</option></select></label>
                  <label className="block text-[11px] font-medium text-slate-600">Days override<input type="number" min="1" className="mt-1 w-full rounded border border-slate-200 px-2.5 py-2 text-xs text-slate-700" /></label>
                  <button type="button" disabled title="VIP grant API is not connected" className="w-full rounded bg-[#197477] px-3 py-2 text-xs font-semibold text-white opacity-60">Grant VIP</button>
                  <button type="button" disabled title="VIP cancellation API is not connected" className="rounded bg-[#197477] px-3 py-2 text-xs font-semibold text-white opacity-60">Cancel active VIP</button>
                </div>
              </section>

              {(["VIP History", "Wallet Activity", "Gift Activity"] as const).map((heading) => (
                <section key={heading} className="rounded-md border border-slate-200 bg-white p-4 shadow-sm">
                  <h3 className="mb-3 text-sm font-semibold text-slate-800">{heading}</h3>
                  <p className="py-2 text-[11px] text-slate-400">No records loaded.</p>
                </section>
              ))}
            </div>
          </div>
        )}
    </>
  );
}
