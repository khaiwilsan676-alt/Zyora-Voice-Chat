'use client';

import React, { useMemo, useState } from 'react';

type DashboardProps = {
  users: any[];
  feedbacks: any[];
  supportChats: any[];
  privateMessages: any[];
  loadingUsers: boolean;
  onNavigate: (tab: string) => void;
  userImageUrl: (image: unknown) => string;
  apiBase: string;
  onLogout?: () => void;
  adminName?: string;
  adminEmail?: string;
  onSaveProfile?: (payload: {
    displayName: string;
    currentPassword: string;
    newPassword: string;
  }) => Promise<void> | void;
};

function formatDateTime(value: unknown): string {
  if (!value) return '—';
  const d = new Date(String(value));
  if (Number.isNaN(d.getTime())) return '—';
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export default function Dashboard({
  users,
  feedbacks,
  supportChats,
  privateMessages,
  loadingUsers,
  onNavigate,
  userImageUrl,
  apiBase,
  onLogout,
  adminName = 'Demo Admin',
  adminEmail = 'admin@zyora.com',
  onSaveProfile,
}: DashboardProps) {
  const [language, setLanguage] = useState('English');
  const [showProfileSettings, setShowProfileSettings] = useState(false);

  // Profile settings form state
  const [displayName, setDisplayName] = useState(adminName);
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [profileNotice, setProfileNotice] = useState<{
    type: 'success' | 'error';
    text: string;
  } | null>(null);
  const [savingProfile, setSavingProfile] = useState(false);

  const recentUsers = useMemo(() => {
    return users
      .slice()
      .sort(
        (a, b) =>
          new Date(b.registerTime || b.lastLoginAt || 0).getTime() -
          new Date(a.registerTime || a.lastLoginAt || 0).getTime()
      )
      .slice(0, 8);
  }, [users]);

  const recentFeedbacks = useMemo(() => {
    return feedbacks.slice(0, 5);
  }, [feedbacks]);

  const specialRoleCount = useMemo(() => {
    return users.filter(
      (u) =>
        Boolean(u?.isVip) ||
        Number(u?.vipLevel || 0) > 0 ||
        (u?.role && String(u.role).toLowerCase() !== 'user')
    ).length;
  }, [users]);

  const openFeedbackCount = useMemo(() => {
    return feedbacks.filter((f) => {
      const status = String(f?.status || '').toLowerCase();
      return !f?.resolved && status !== 'resolved' && status !== 'closed';
    }).length;
  }, [feedbacks]);

  const activeName = displayName.trim() || adminName;

  const adminInitials = useMemo(() => {
    const parts = activeName.trim().split(/\s+/).filter(Boolean);
    if (parts.length >= 2) return `${parts[0][0]}${parts[1][0]}`.toUpperCase();
    return activeName.slice(0, 2).toUpperCase() || 'DA';
  }, [activeName]);

  const statCards = [
    { label: 'Total users', value: users.length, tab: 'manage_users' },
    { label: 'Feedback inbox', value: feedbacks.length, tab: 'feedback' },
    { label: 'Support chats', value: supportChats.length, tab: 'ai_chats' },
    { label: 'Private messages', value: privateMessages.length, tab: 'tickets' },
    { label: 'VIP / Staff users', value: specialRoleCount, tab: 'manage_users' },
    { label: 'Open reports', value: openFeedbackCount, tab: 'reports' },
  ];

  const quickActions = [
    { label: 'Manage users', detail: 'Profiles, roles and account controls', tab: 'manage_users' },
    { label: 'Live room management', detail: 'Room list and room controls', tab: 'manage_rooms' },
    { label: 'Wallet & seller center', detail: 'Master wallet and seller accounts', tab: 'wallet' },
    { label: 'Reports & moderation', detail: 'Review reports and account bans', tab: 'reports' },
    { label: 'Gift catalogue', detail: 'Manage available gifts and prices', tab: 'gift_catalog' },
    { label: 'Game management', detail: 'Wild Party and Dragon Battle', tab: 'game_wild_party' },
  ];

  const handleSaveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    setProfileNotice(null);

    const anyPasswordFilled = Boolean(currentPassword || newPassword || confirmPassword);
    if (anyPasswordFilled) {
      if (!currentPassword) {
        setProfileNotice({ type: 'error', text: 'Please enter your current password.' });
        return;
      }
      if (newPassword.length < 10) {
        setProfileNotice({
          type: 'error',
          text: 'New password must be at least 10 characters long.',
        });
        return;
      }
      if (newPassword !== confirmPassword) {
        setProfileNotice({ type: 'error', text: 'New password and confirmation do not match.' });
        return;
      }
    }

    try {
      setSavingProfile(true);
      if (onSaveProfile) {
        await onSaveProfile({
          displayName: activeName,
          currentPassword,
          newPassword,
        });
      }
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setProfileNotice({ type: 'success', text: 'Profile saved successfully.' });
    } catch (err: any) {
      setProfileNotice({
        type: 'error',
        text: err?.message || 'Unable to save profile right now.',
      });
    } finally {
      setSavingProfile(false);
    }
  };

  return (
    <div className="h-full overflow-y-auto bg-[#f4f6f9] px-4 py-5 md:px-7 md:py-6">
      <div className="mx-auto w-full max-w-[1440px] space-y-5">
        {/* Top Header Bar */}
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-xl font-bold tracking-tight text-slate-800 md:text-2xl">
              {showProfileSettings ? 'Profile settings' : 'Dashboard'}
            </h2>
            <div className="mt-0.5 flex items-center gap-2 text-xs font-medium text-slate-400">
              <span>{activeName}</span>
              {showProfileSettings && (
                <>
                  <span>·</span>
                  <button
                    type="button"
                    onClick={() => setShowProfileSettings(false)}
                    className="font-semibold text-[#197477] hover:underline"
                  >
                    Back to Dashboard
                  </button>
                </>
              )}
            </div>
          </div>

          <div className="flex items-center gap-2.5">
            <div className="relative">
              <select
                aria-label="Language"
                value={language}
                onChange={(e) => setLanguage(e.target.value)}
                className="h-9 appearance-none rounded-lg border border-slate-200 bg-white pl-3 pr-8 text-xs font-medium text-slate-600 shadow-[0_1px_2px_rgba(15,23,42,0.04)] outline-none transition-colors focus:border-[#197477]"
              >
                <option value="English">English</option>
                <option value="Hindi">Hindi</option>
              </select>
              <span className="pointer-events-none absolute right-2.5 top-1/2 -translate-y-1/2 text-[10px] text-slate-400">
                ▾
              </span>
            </div>

            <button
              type="button"
              onClick={() => (onLogout ? onLogout() : onNavigate('manage_users'))}
              className="h-9 rounded-lg bg-[#197477] px-4 text-xs font-semibold text-white shadow-[0_1px_2px_rgba(15,23,42,0.08)] transition-colors hover:bg-[#145e61]"
            >
              Logout
            </button>

            <button
              type="button"
              onClick={() => {
                setProfileNotice(null);
                setShowProfileSettings((prev) => !prev);
              }}
              title={showProfileSettings ? 'Back to Dashboard' : 'Profile settings'}
              aria-pressed={showProfileSettings}
              className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-[#197477] text-xs font-bold tracking-wide text-white shadow-[0_1px_3px_rgba(15,23,42,0.12)] transition-all hover:scale-105 ${
                showProfileSettings ? 'ring-2 ring-[#197477] ring-offset-2 ring-offset-[#f4f6f9]' : ''
              }`}
            >
              {adminInitials}
            </button>
          </div>
        </div>

        {showProfileSettings ? (
          /* Profile Settings View - Exact Screenshot UI */
          <section className="rounded-xl border border-slate-200/80 bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.03)] md:p-6">
            <h3 className="text-base font-bold text-slate-800">Your profile</h3>

            <form onSubmit={handleSaveProfile} className="mt-5 space-y-5">
              {/* Profile Image Row */}
              <div className="flex flex-col items-start gap-4 sm:flex-row sm:items-center">
                <div className="flex h-16 w-16 shrink-0 items-center justify-center rounded-full bg-[#197477] text-lg font-bold tracking-wide text-white">
                  {adminInitials}
                </div>

                <div className="w-full flex-1 space-y-1.5">
                  <label className="block text-xs font-medium text-slate-600">
                    Profile image
                  </label>
                  <div className="flex w-full items-center gap-3 rounded-lg border border-slate-200 bg-white px-2 py-1.5">
                    <button
                      type="button"
                      disabled
                      className="cursor-not-allowed rounded-md bg-[#197477]/55 px-3.5 py-1.5 text-xs font-semibold text-white"
                    >
                      Upload file
                    </button>
                    <span className="truncate text-xs text-slate-400">No file selected</span>
                  </div>
                  <p className="text-[11px] text-slate-400">
                    Profile image uploads are temporarily unavailable.
                  </p>
                </div>
              </div>

              {/* Display Name & Email Grid */}
              <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
                <div>
                  <label
                    htmlFor="profile-display-name"
                    className="mb-1.5 block text-xs font-medium text-slate-600"
                  >
                    Display name
                  </label>
                  <input
                    id="profile-display-name"
                    type="text"
                    value={displayName}
                    onChange={(e) => setDisplayName(e.target.value)}
                    placeholder="Display name"
                    className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-700 outline-none transition-colors focus:border-[#197477]"
                  />
                </div>

                <div>
                  <label
                    htmlFor="profile-email"
                    className="mb-1.5 block text-xs font-medium text-slate-600"
                  >
                    Email
                  </label>
                  <input
                    id="profile-email"
                    type="email"
                    value={adminEmail}
                    disabled
                    readOnly
                    className="h-10 w-full cursor-not-allowed rounded-lg border border-slate-200 bg-slate-100 px-3 text-sm text-slate-500 outline-none"
                  />
                  <p className="mt-1.5 text-[11px] text-slate-400">
                    Your email address cannot be changed.
                  </p>
                </div>
              </div>

              {/* Change Password Fieldset */}
              <fieldset className="rounded-lg border border-slate-200 px-4 pb-4 pt-2.5">
                <legend className="px-1.5 text-xs font-medium text-slate-600">
                  Change password
                </legend>
                <p className="text-xs leading-relaxed text-slate-400">
                  Leave all password fields empty to keep your current password. Use at least 10
                  characters for a new password.
                </p>

                <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-2">
                  <div>
                    <label
                      htmlFor="profile-current-password"
                      className="mb-1.5 block text-xs font-medium text-slate-600"
                    >
                      Current password
                    </label>
                    <input
                      id="profile-current-password"
                      type="password"
                      value={currentPassword}
                      onChange={(e) => setCurrentPassword(e.target.value)}
                      autoComplete="current-password"
                      className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-700 outline-none transition-colors focus:border-[#197477]"
                    />
                  </div>

                  <div>
                    <label
                      htmlFor="profile-new-password"
                      className="mb-1.5 block text-xs font-medium text-slate-600"
                    >
                      New password
                    </label>
                    <input
                      id="profile-new-password"
                      type="password"
                      value={newPassword}
                      onChange={(e) => setNewPassword(e.target.value)}
                      autoComplete="new-password"
                      className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-700 outline-none transition-colors focus:border-[#197477]"
                    />
                  </div>

                  <div>
                    <label
                      htmlFor="profile-confirm-password"
                      className="mb-1.5 block text-xs font-medium text-slate-600"
                    >
                      Confirm new password
                    </label>
                    <input
                      id="profile-confirm-password"
                      type="password"
                      value={confirmPassword}
                      onChange={(e) => setConfirmPassword(e.target.value)}
                      autoComplete="new-password"
                      className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-700 outline-none transition-colors focus:border-[#197477]"
                    />
                  </div>
                </div>
              </fieldset>

              {profileNotice && (
                <p
                  className={`text-xs font-medium ${
                    profileNotice.type === 'error' ? 'text-rose-600' : 'text-emerald-600'
                  }`}
                >
                  {profileNotice.text}
                </p>
              )}

              <div>
                <button
                  type="submit"
                  disabled={savingProfile}
                  className="h-9 rounded-lg bg-[#197477] px-4 text-xs font-semibold text-white shadow-[0_1px_2px_rgba(15,23,42,0.08)] transition-colors hover:bg-[#145e61] disabled:cursor-not-allowed disabled:opacity-60"
                >
                  {savingProfile ? 'Saving…' : 'Save profile'}
                </button>
              </div>
            </form>
          </section>
        ) : (
          /* Main Dashboard View */
          <>
            {/* 6 Stat Cards - 3x2 minimalist white card grid */}
            <div className="grid grid-cols-2 gap-3.5 md:grid-cols-3">
              {statCards.map((item) => (
                <button
                  key={item.label}
                  type="button"
                  onClick={() => onNavigate(item.tab)}
                  className="rounded-xl border border-slate-200/80 bg-white px-4 py-3.5 text-left shadow-[0_1px_2px_rgba(15,23,42,0.03)] transition-all hover:border-[#197477]/40 hover:shadow-sm"
                >
                  <p className="text-xs font-medium text-slate-400">{item.label}</p>
                  <p className="mt-1.5 text-2xl font-bold tracking-tight text-slate-800">
                    {Number(item.value || 0).toLocaleString()}
                  </p>
                </button>
              ))}
            </div>

            {/* Recent Reports / Feedback Card */}
            <section className="rounded-xl border border-slate-200/80 bg-white px-5 py-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)]">
              <div className="flex items-center justify-between gap-2">
                <h3 className="text-sm font-bold text-slate-800">Recent Reports &amp; Feedback</h3>
                <button
                  type="button"
                  onClick={() => onNavigate('feedback')}
                  className="text-xs font-semibold text-[#197477] hover:underline"
                >
                  View all
                </button>
              </div>

              {recentFeedbacks.length === 0 ? (
                <p className="mt-2.5 text-xs text-slate-400">No records.</p>
              ) : (
                <div className="mt-3 divide-y divide-slate-100">
                  {recentFeedbacks.map((fb, idx) => (
                    <div
                      key={fb.id || fb._id || idx}
                      className="flex flex-wrap items-center justify-between gap-2 py-2.5 text-xs"
                    >
                      <div className="min-w-0 flex-1">
                        <p className="truncate font-medium text-slate-700">
                          {fb.message || fb.content || fb.subject || fb.title || 'Feedback entry'}
                        </p>
                        <p className="mt-0.5 text-[11px] text-slate-400">
                          {fb.userName || fb.name || fb.uid || 'User'}
                        </p>
                      </div>
                      <span className="shrink-0 text-[11px] text-slate-400">
                        {formatDateTime(fb.createdAt || fb.date || fb.timestamp)}
                      </span>
                    </div>
                  ))}
                </div>
              )}
            </section>

            {/* Recent Users Table Card */}
            <section className="overflow-hidden rounded-xl border border-slate-200/80 bg-white shadow-[0_1px_2px_rgba(15,23,42,0.03)]">
              <div className="flex items-center justify-between gap-2 px-5 py-4">
                <h3 className="text-sm font-bold text-slate-800">Recently Registered Users</h3>
                <button
                  type="button"
                  onClick={() => onNavigate('manage_users')}
                  className="text-xs font-semibold text-[#197477] hover:underline"
                >
                  View all
                </button>
              </div>

              <div className="overflow-x-auto">
                <table className="w-full min-w-[680px] border-collapse text-left">
                  <thead>
                    <tr className="border-y border-slate-100 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                      <th className="px-5 py-2.5">User</th>
                      <th className="px-4 py-2.5">App ID</th>
                      <th className="px-4 py-2.5">UID</th>
                      <th className="px-4 py-2.5">Role</th>
                      <th className="px-4 py-2.5">Status</th>
                      <th className="px-5 py-2.5">Created At</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 text-xs text-slate-600">
                    {recentUsers.map((user, index) => (
                      <tr
                        key={user.id || user.uid || index}
                        className="transition-colors hover:bg-slate-50/70"
                      >
                        <td className="px-5 py-2.5">
                          <div className="flex items-center gap-2.5">
                            <div className="h-7 w-7 shrink-0 overflow-hidden rounded-full bg-slate-100">
                              {user.image ? (
                                <img
                                  src={userImageUrl(user.image)}
                                  alt=""
                                  className="h-full w-full object-cover"
                                  onError={(e) => {
                                    e.currentTarget.onerror = null;
                                    e.currentTarget.src = `${apiBase}/default-avatar.png`;
                                  }}
                                />
                              ) : (
                                <img
                                  src={`${apiBase}/default-avatar.png`}
                                  alt=""
                                  className="h-full w-full object-cover"
                                />
                              )}
                            </div>
                            <span className="max-w-[180px] truncate font-medium text-slate-700">
                              {user.name || 'Unnamed user'}
                            </span>
                          </div>
                        </td>
                        <td className="px-4 py-2.5 font-mono text-[11px] text-slate-500">
                          {user.longId || user.hurryId || '—'}
                        </td>
                        <td className="px-4 py-2.5 font-mono text-[11px] text-slate-500">
                          {user.uid || user.id || '—'}
                        </td>
                        <td className="px-4 py-2.5 text-slate-600">
                          {user.role || 'User'}
                        </td>
                        <td className="px-4 py-2.5 text-slate-500">
                          {user.isBanned || user.banned ? 'Banned' : 'Active'}
                        </td>
                        <td className="px-5 py-2.5 font-mono text-[11px] text-slate-400">
                          {formatDateTime(user.registerTime || user.lastLoginAt)}
                        </td>
                      </tr>
                    ))}

                    {recentUsers.length === 0 && (
                      <tr>
                        <td colSpan={6} className="px-5 py-8 text-center text-xs text-slate-400">
                          {loadingUsers ? 'Loading users…' : 'No records.'}
                        </td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            </section>

            {/* Quick Administration */}
            <section className="rounded-xl border border-slate-200/80 bg-white px-5 py-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)]">
              <h3 className="text-sm font-bold text-slate-800">Quick Administration</h3>
              <div className="mt-3 grid grid-cols-1 gap-2.5 sm:grid-cols-2 lg:grid-cols-3">
                {quickActions.map((item) => (
                  <button
                    key={item.tab}
                    type="button"
                    onClick={() => onNavigate(item.tab)}
                    className="flex items-center justify-between rounded-lg border border-slate-100 bg-slate-50/50 px-3.5 py-2.5 text-left transition-colors hover:border-[#197477]/35 hover:bg-[#197477]/5"
                  >
                    <div className="min-w-0 pr-2">
                      <p className="truncate text-xs font-semibold text-slate-700">{item.label}</p>
                      <p className="mt-0.5 truncate text-[11px] text-slate-400">{item.detail}</p>
                    </div>
                    <span className="text-sm text-slate-300">›</span>
                  </button>
                ))}
              </div>
            </section>
          </>
        )}
      </div>
    </div>
  );
}
