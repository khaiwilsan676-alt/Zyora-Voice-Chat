'use client';

import React from 'react';
import { ownerUserImageUrl, UserRecord } from '@/components/owner/ownerShared';

type OwnerUserModalsProps = {
  isTagModalOpen: boolean;
  setIsTagModalOpen: React.Dispatch<React.SetStateAction<boolean>>;
  selectedTagUserData: UserRecord | null;
  setSelectedTagUserData: React.Dispatch<React.SetStateAction<UserRecord | null>>;
  isUserProfileEditOpen: boolean;
  setIsUserProfileEditOpen: React.Dispatch<React.SetStateAction<boolean>>;
  editedUserName: string;
  setEditedUserName: React.Dispatch<React.SetStateAction<string>>;
  editedUserImage: string;
  setEditedUserImage: React.Dispatch<React.SetStateAction<string>>;
  setUsers: React.Dispatch<React.SetStateAction<UserRecord[]>>;
};

export default function OwnerUserModals({
  isTagModalOpen,
  setIsTagModalOpen,
  selectedTagUserData,
  setSelectedTagUserData,
  isUserProfileEditOpen,
  setIsUserProfileEditOpen,
  editedUserName,
  setEditedUserName,
  editedUserImage,
  setEditedUserImage,
  setUsers,
}: OwnerUserModalsProps) {
  return (
    <>
      {isTagModalOpen && selectedTagUserData && (
        <div
          className="fixed inset-0 z-[70] flex items-center justify-center bg-black/50 p-4"
          onClick={() => setIsTagModalOpen(false)}
        >
          <div
            className="w-full max-w-2xl overflow-hidden rounded-2xl bg-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center gap-4 border-b border-slate-100 px-6 py-5">
              <div className="h-14 w-14 shrink-0 overflow-hidden rounded-full bg-slate-100">
                {selectedTagUserData.image ? (
                  <img
                    src={ownerUserImageUrl(selectedTagUserData.image)}
                    alt={selectedTagUserData.name}
                    className="h-full w-full object-cover"
                  />
                ) : (
                  <div className="flex h-full w-full items-center justify-center text-xl font-bold text-slate-500">
                    {selectedTagUserData.name.charAt(0).toUpperCase()}
                  </div>
                )}
              </div>
              <span className="min-w-0 flex-1 truncate text-lg font-bold text-slate-900">
                {selectedTagUserData.name}
              </span>
              <button
                type="button"
                onClick={() => {
                  setEditedUserName(selectedTagUserData.name || '');
                  setEditedUserImage(selectedTagUserData.image || '');
                  setIsUserProfileEditOpen(true);
                }}
                className="shrink-0 rounded-lg px-3 py-1.5 text-sm font-bold text-[#197477] hover:bg-[#197477]/10"
              >
                Edit
              </button>
            </div>
            <div className="grid grid-cols-1 gap-x-10 px-6 py-3 text-sm sm:grid-cols-2">
              <div className="flex min-w-0 items-center gap-2 border-b border-slate-100 py-4 sm:col-span-2">
                <span className="shrink-0 font-semibold text-slate-500">App ID:</span>
                <b className="min-w-0 break-all text-slate-900">{selectedTagUserData.longId || '—'}</b>
              </div>
              <div className="flex min-w-0 items-center gap-2 border-b border-slate-100 py-4 sm:col-span-2">
                <span className="shrink-0 font-semibold text-slate-500">App. Long ID:</span>
                <b className="min-w-0 break-all text-slate-900">{selectedTagUserData.appLongId || '—'}</b>
              </div>
              <div className="flex min-w-0 items-center gap-2 border-b border-slate-100 py-4">
                <span className="shrink-0 font-semibold text-slate-500">VIP ID:</span>
                <b className="min-w-0 break-all text-slate-900">{selectedTagUserData.vipId || '—'}</b>
              </div>
              <div className="flex min-w-0 items-center gap-2 border-b border-slate-100 py-4">
                <span className="shrink-0 font-semibold text-slate-500">Country:</span>
                <b className="min-w-0 break-words text-slate-900">{selectedTagUserData.country || '—'}</b>
              </div>
              <div className="flex min-w-0 items-center gap-2 border-b border-slate-100 py-4">
                <span className="shrink-0 font-semibold text-slate-500">Current Status:</span>
                <b className="min-w-0 break-words text-slate-900">{selectedTagUserData.accountStatus || 'Using'}</b>
              </div>
              <div className="flex min-w-0 items-center gap-2 border-b border-slate-100 py-4">
                <span className="shrink-0 font-semibold text-slate-500">User Device:</span>
                <b className="min-w-0 break-words text-slate-900">{selectedTagUserData.deviceName || '—'}</b>
              </div>
              <div className="flex min-w-0 items-center gap-2 py-4">
                <span className="shrink-0 font-semibold text-slate-500">IP Address:</span>
                <b className="min-w-0 break-all text-slate-900">{selectedTagUserData.ipAddress || '—'}</b>
              </div>
            </div>
          </div>
        </div>
      )}

      {isUserProfileEditOpen && selectedTagUserData && (
        <div
          className="fixed inset-0 z-[90] flex items-center justify-center bg-black/50 p-4"
          onClick={() => setIsUserProfileEditOpen(false)}
        >
          <div
            className="w-full max-w-md rounded-2xl bg-white p-5 shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <h3 className="mb-4 text-lg font-extrabold text-slate-900">Edit User Profile</h3>
            <label className="mb-1 block text-xs font-bold text-slate-600">User Name</label>
            <input
              value={editedUserName}
              onChange={(e) => setEditedUserName(e.target.value)}
              maxLength={40}
              className="mb-4 w-full rounded-lg border border-slate-200 px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-[#197477]"
            />
            <label className="mb-1 block text-xs font-bold text-slate-600">Avatar Image URL</label>
            <input
              value={editedUserImage}
              onChange={(e) => setEditedUserImage(e.target.value)}
              placeholder="https://..."
              className="mb-5 w-full rounded-lg border border-slate-200 px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-[#197477]"
            />
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setIsUserProfileEditOpen(false)}
                className="rounded-lg px-4 py-2 text-sm font-semibold text-slate-600 hover:bg-slate-100"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={!editedUserName.trim()}
                onClick={() => {
                  const updated = {
                    ...selectedTagUserData,
                    name: editedUserName.trim(),
                    image: editedUserImage.trim(),
                  };
                  setSelectedTagUserData(updated);
                  setUsers((previous) =>
                    previous.map((user) =>
                      String(user.id) === String(updated.id)
                        ? { ...user, name: updated.name, image: updated.image }
                        : user
                    )
                  );
                  setIsUserProfileEditOpen(false);
                }}
                className="rounded-lg bg-[#197477] px-4 py-2 text-sm font-bold text-white hover:bg-[#17696c] disabled:opacity-50"
              >
                Save
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
