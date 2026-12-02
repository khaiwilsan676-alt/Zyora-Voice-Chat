'use client';

import React from 'react';
import { Search } from 'lucide-react';
import { ownerUserImageUrl, UserRecord } from '@/components/owner/ownerShared';

type AppStaffTabProps = {
  users: UserRecord[];
  loadingUsers: boolean;
  searchQuery: string;
  handleSearchQueryChange: (e: React.ChangeEvent<HTMLInputElement>) => void;
  usersPage: number;
  setUsersPage: React.Dispatch<React.SetStateAction<number>>;
};

export default function AppStaffTab({
  users,
  loadingUsers,
  searchQuery,
  handleSearchQueryChange,
  usersPage,
  setUsersPage,
}: AppStaffTabProps) {
  const staffTagKeys = [
    'officialHeadTag',
    'officialTag',
    'adminTag',
    'serviceTag',
    'csTag',
    'hostTag',
    'coinSellerTag',
    'coinSeller',
    'sellerTag',
    'csTag',
    'isHost',
    'vipTag',
    'premiumTag',
    'ownerImageTag',
    'familyRewardTag',
    'familyRewardTagImage',
  ];

  const filteredAppStaff = users.filter(
    (u: any) =>
      staffTagKeys.some((key) => Boolean(u[key])) &&
      (!searchQuery.trim() ||
        [u.name, u.hurryId, u.id, u.accountId, u.appShortId].some((value) =>
          String(value || '').toLowerCase().includes(searchQuery.trim().toLowerCase())
        ))
  );
  const appStaffPageCount = Math.max(1, Math.ceil(filteredAppStaff.length / 20));
  const paginatedAppStaff = filteredAppStaff.slice((usersPage - 1) * 20, usersPage * 20);

  return (
    <div className="flex flex-col h-full bg-[#f5f6f8]">
      <div className="px-6 py-5 border-b border-slate-200 bg-white shadow-sm">
        <div className="flex items-center justify-between gap-4">
          <h2 className="text-xl font-bold text-slate-800">App Staff</h2>
          <span className="text-xs font-semibold px-3 py-1 bg-slate-100 text-slate-600 rounded-full">
            Total App Staff: {filteredAppStaff.length.toLocaleString()}
          </span>
        </div>
        <div className="mt-5 relative w-[140px] md:w-[220px]">
          <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-3" />
          <input
            type="text"
            value={searchQuery}
            onChange={handleSearchQueryChange}
            placeholder="Search by ID or name..."
            className="w-full pl-10 pr-4 py-2.5 bg-slate-50 border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-blue-400 font-medium text-slate-900 placeholder:text-slate-400 caret-slate-900"
          />
        </div>
      </div>
      <div className="p-5 md:p-6 flex-1 overflow-y-auto">
        {loadingUsers ? (
          <div className="py-12 text-center text-slate-400 font-medium text-sm">
            Loading real user database...
          </div>
        ) : (
          <div className="w-full overflow-x-auto rounded-xl border border-slate-200 bg-white shadow-sm">
            <table className="w-full text-left border-collapse min-w-[620px]">
              <thead>
                <tr className="border-b border-slate-100 text-[10px] font-semibold text-slate-500 uppercase tracking-wide">
                  <th className="py-3 pl-4 pr-2 w-14">S.No</th>
                  <th className="py-3 px-2">Staff</th>
                  <th className="py-3 px-2">App ID</th>
                  <th className="py-3 px-2">Tags</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {paginatedAppStaff.map((u: any, idx: number) => {
                  const tagLabels = [
                    { key: 'officialHeadTag', label: 'Official Head' },
                    { key: 'officialTag', label: 'Official' },
                    { key: 'adminTag', label: 'Admin' },
                    { key: 'serviceTag', label: 'Service' },
                    { key: 'csTag', label: 'CS' },
                    { key: 'hostTag', label: 'Host' },
                    { key: 'isHost', label: 'Host' },
                    { key: 'coinSellerTag', label: 'Seller' },
                    { key: 'coinSeller', label: 'Seller' },
                    { key: 'sellerTag', label: 'Seller' },
                    { key: 'vipTag', label: 'VIP' },
                    { key: 'premiumTag', label: 'Premium' },
                    { key: 'ownerImageTag', label: 'Owner' },
                    { key: 'familyRewardTag', label: 'Family' },
                    { key: 'familyRewardTagImage', label: 'Family' },
                  ].filter((tag) => Boolean(u[tag.key]));
                  return (
                    <tr key={u.id} className="hover:bg-slate-50/70 transition-colors">
                      <td className="py-3 pl-4 pr-2 text-xs text-slate-500 tabular-nums">
                        {(usersPage - 1) * 20 + idx + 1}
                      </td>
                      <td className="py-3 px-2">
                        <div className="flex items-center gap-2.5 min-w-0">
                          {u.image ? (
                            <img
                              src={ownerUserImageUrl(u.image)}
                              alt={u.name}
                              className="w-9 h-9 rounded-full object-cover border border-slate-200 shrink-0"
                            />
                          ) : (
                            <div className="w-9 h-9 rounded-full bg-slate-100 text-slate-600 flex items-center justify-center font-semibold text-sm shrink-0">
                              {String(u.name || '?').charAt(0).toUpperCase()}
                            </div>
                          )}
                          <span className="text-xs font-medium text-slate-800 truncate">{u.name}</span>
                        </div>
                      </td>
                      <td className="py-3 px-2 text-xs text-slate-600 tabular-nums">
                        {u.hurryId || u.appShortId || u.id || '—'}
                      </td>
                      <td className="py-3 px-2">
                        <div className="flex flex-wrap gap-1">
                          {tagLabels.map((tag) => (
                            <span
                              key={tag.key}
                              className="inline-flex px-2 py-1 rounded-full bg-slate-100 text-slate-600 text-[10px] font-semibold"
                            >
                              {tag.label}
                            </span>
                          ))}
                        </div>
                      </td>
                    </tr>
                  );
                })}
                {filteredAppStaff.length === 0 && (
                  <tr>
                    <td colSpan={4} className="py-8 text-center text-slate-400 font-medium text-sm">
                      No tagged App Staff found
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        )}
        {!loadingUsers && filteredAppStaff.length > 0 && (
          <div className="mt-5 flex items-center justify-between border-t border-slate-100 pt-4">
            <span className="text-xs font-medium text-slate-500">
              Showing {(usersPage - 1) * 20 + 1}–{Math.min(usersPage * 20, filteredAppStaff.length)} of{' '}
              {filteredAppStaff.length} staff
            </span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={usersPage <= 1}
                onClick={() => setUsersPage((page) => Math.max(1, page - 1))}
                className="rounded-lg border border-slate-200 px-3 py-2 text-xs font-semibold text-slate-600 disabled:cursor-not-allowed disabled:opacity-40"
              >
                Previous
              </button>
              <span className="min-w-[74px] text-center text-xs font-semibold text-slate-600">
                Page {usersPage} of {appStaffPageCount}
              </span>
              <button
                type="button"
                disabled={usersPage >= appStaffPageCount}
                onClick={() => setUsersPage((page) => Math.min(appStaffPageCount, page + 1))}
                className="rounded-lg border border-slate-200 px-3 py-2 text-xs font-semibold text-slate-600 disabled:cursor-not-allowed disabled:opacity-40"
              >
                Next
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
