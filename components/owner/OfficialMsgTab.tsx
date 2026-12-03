'use client';

import React, { useEffect, useRef, useState } from 'react';
import { Camera, Send, X } from 'lucide-react';
import { socket } from '@/src/lib/socket';
import { apiUrl } from '@/src/lib/api';
import { ownerUserImageUrl } from '@/components/owner/ownerShared';

type OfficialMsgTabProps = {
  officialHistory: any[];
};

const compressImage = (file: File, maxWidth = 1200, maxHeight = 1200, quality = 0.8): Promise<string> => {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = (e) => {
      const img = new Image();
      img.onload = () => {
        let width = img.width;
        let height = img.height;
        if (width > maxWidth || height > maxHeight) {
          if (width / height > maxWidth / maxHeight) {
            height = Math.round((height * maxWidth) / width);
            width = maxWidth;
          } else {
            width = Math.round((width * maxHeight) / height);
            height = maxHeight;
          }
        }
        const canvas = document.createElement('canvas');
        canvas.width = width;
        canvas.height = height;
        const ctx = canvas.getContext('2d');
        if (!ctx) {
          resolve(e.target?.result as string);
          return;
        }
        ctx.drawImage(img, 0, 0, width, height);
        const dataUrl = canvas.toDataURL('image/jpeg', quality);
        resolve(dataUrl);
      };
      img.onerror = reject;
      img.src = e.target?.result as string;
    };
    reader.onerror = reject;
    reader.readAsDataURL(file);
  });
};

export default function OfficialMsgTab({ officialHistory }: OfficialMsgTabProps) {
  const [officialSender, setOfficialSender] = useState<'hurry_team_official' | 'hurry_system_official'>('hurry_system_official');
  const [officialRecipientQuery, setOfficialRecipientQuery] = useState('');
  const [officialRecipientResults, setOfficialRecipientResults] = useState<any[]>([]);
  const [officialRecipient, setOfficialRecipient] = useState<any | null>(null);
  const [officialRecipientLoading, setOfficialRecipientLoading] = useState(false);
  const [officialText, setOfficialText] = useState('');
  const [officialImage, setOfficialImage] = useState('');
  const [officialSending, setOfficialSending] = useState(false);
  const [officialSuccess, setOfficialSuccess] = useState('');

  const officialFileInputRef = useRef<HTMLInputElement>(null);

  const isZyoraSystem = officialSender === 'hurry_system_official';
  const isZyoraTeam = officialSender === 'hurry_team_official';

  useEffect(() => {
    if (!isZyoraSystem) {
      setOfficialRecipientResults([]);
      setOfficialRecipientLoading(false);
      return;
    }

    let active = true;
    const term = officialRecipientQuery.trim();
    if (!term || officialRecipient) {
      setOfficialRecipientResults([]);
      setOfficialRecipientLoading(false);
      return;
    }
    setOfficialRecipientLoading(true);
    const searchUsers = async () => {
      try {
        const response = await fetch(apiUrl('/api/users?q=' + encodeURIComponent(term)), {
          cache: 'no-store',
          headers: { Accept: 'application/json' },
        });
        const data = await response.json();
        if (!response.ok) throw new Error(data?.error || 'User search failed');
        const rows = Array.isArray(data?.users) ? data.users : data?.user ? [data.user] : [];
        if (active)
          setOfficialRecipientResults(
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
              }))
              .filter((user: any) => user.uid && user.accountId)
          );
      } catch (error) {
        if (active) {
          setOfficialRecipientResults([]);
          console.error('Official recipient search failed:', error);
        }
      } finally {
        if (active) setOfficialRecipientLoading(false);
      }
    };
    void searchUsers();
    return () => {
      active = false;
    };
  }, [officialRecipientQuery, officialRecipient, isZyoraSystem]);

  const handleSend = () => {
    if (!officialText.trim() && !officialImage) {
      alert('Please enter text or select an image.');
      return;
    }

    // Zyora System -> Personal Inbox (User ID required)
    if (isZyoraSystem) {
      if (!officialRecipient) {
        alert('Please search and select one user ID first.');
        return;
      }

      setOfficialSending(true);
      const payload = {
        id: `official_private_${Date.now()}_${Math.random().toString(36).substring(2, 7)}`,
        senderId: officialSender,
        senderAccountId: officialSender,
        senderName: 'Zyora System',
        senderPhoto: '/file_00000000a66881f8aa9e15d2fe2b9a0c.png',
        receiverId: officialRecipient.uid,
        receiverAccountId: officialRecipient.accountId,
        receiverName: officialRecipient.name,
        receiverPhoto: officialRecipient.image || '/default-avatar.png',
        text: officialText.trim(),
        type: officialImage ? 'image' : 'message',
        imageUrl: officialImage || undefined,
        timestamp: Date.now(),
      };

      socket.timeout(15000).emit('send_official_private_message', payload, (timeoutError: any, result: any) => {
        if (timeoutError) {
          setOfficialSending(false);
          alert('Zyora server did not confirm delivery. Please check the connection and retry.');
          return;
        }
        setOfficialSending(false);
        if (!result?.ok) {
          alert(result?.error || 'Message could not be delivered.');
          return;
        }
        setOfficialSuccess('Private message sent successfully!');
        setOfficialText('');
        setOfficialImage('');
        setOfficialRecipient(null);
        setOfficialRecipientQuery('');
        if (officialFileInputRef.current) officialFileInputRef.current.value = '';
        setTimeout(() => setOfficialSuccess(''), 3000);
      });
      return;
    }

    // Zyora Team -> Broadcast to all users (User ID NOT required)
    if (!window.confirm('Broadcast this message to all registered Zyora users?')) return;
    setOfficialSending(true);
    socket.timeout(600000).emit(
      'send_official_message',
      {
        id: `official_broadcast_${Date.now()}_${Math.random().toString(36).substring(2, 7)}`,
        senderId: officialSender,
        text: officialText.trim(),
        type: officialImage ? 'image' : 'message',
        imageUrl: officialImage || undefined,
        timestamp: Date.now(),
      },
      (timeoutError: any, result: any) => {
        setOfficialSending(false);
        if (timeoutError || !result?.ok) {
          alert(result?.error || 'Broadcast delivery was not confirmed. Please retry.');
          return;
        }
        setOfficialSuccess(
          `Broadcast delivered to ${result.deliveredCount} active users (${result.liveCount || 0} live, ${
            result.queuedCount || 0
          } queued).`
        );
        setOfficialText('');
        setOfficialImage('');
        if (officialFileInputRef.current) officialFileInputRef.current.value = '';
        setTimeout(() => setOfficialSuccess(''), 4000);
      }
    );
  };

  const canSend =
    !officialSending &&
    Boolean(officialText.trim() || officialImage) &&
    (isZyoraTeam || Boolean(officialRecipient));

  return (
    <div className="flex flex-col h-full bg-slate-50 overflow-y-auto p-6 md:p-8">
      <div className="max-w-3xl mx-auto w-full space-y-6">
        <h2 className="text-2xl font-black text-slate-800">Official msg</h2>

        {/* Search User ID & Select ID - Same Row */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4 items-start">
          <div className="relative">
            <label className="block text-[11px] font-extrabold text-slate-600 uppercase tracking-wider mb-2">
              User ID {isZyoraSystem ? <span className="text-red-500">*</span> : <span className="text-slate-400 font-semibold normal-case">(Not required)</span>}
            </label>
            <input
              type="text"
              disabled={isZyoraTeam}
              value={isZyoraTeam ? '' : officialRecipientQuery}
              onChange={(e) => {
                setOfficialRecipientQuery(e.target.value);
                setOfficialRecipient(null);
              }}
              placeholder={isZyoraTeam ? 'Broadcast to all users' : "Enter a user's real Zyora ID..."}
              className="w-full h-11 px-4 bg-white border border-slate-200 rounded-xl text-sm font-medium text-slate-900 placeholder:text-slate-400 focus:outline-none focus:border-[#197477] disabled:bg-slate-100 disabled:text-slate-400 disabled:cursor-not-allowed"
            />
            {isZyoraSystem && officialRecipientLoading && (
              <p className="mt-2 text-xs text-slate-500">Searching users...</p>
            )}
            {isZyoraSystem && !officialRecipientLoading && officialRecipientQuery.trim() && officialRecipientResults.length > 0 && (
              <div className="absolute left-0 right-0 z-20 mt-2 overflow-hidden rounded-xl border border-slate-200 bg-white shadow-lg">
                {officialRecipientResults.slice(0, 6).map((user: any) => (
                  <button
                    type="button"
                    key={user.uid + ':' + user.accountId}
                    onClick={() => {
                      setOfficialRecipient(user);
                      setOfficialRecipientQuery(user.accountId);
                      setOfficialRecipientResults([]);
                    }}
                    className="flex w-full items-center gap-3 px-4 py-3 text-left hover:bg-slate-50 border-b border-slate-100 last:border-b-0"
                  >
                    <div className="w-9 h-9 rounded-full overflow-hidden bg-slate-100 flex items-center justify-center shrink-0">
                      {user.image ? (
                        <img src={ownerUserImageUrl(user.image)} alt={user.name} className="w-full h-full object-cover" />
                      ) : (
                        <span className="font-bold text-slate-500">{user.name.charAt(0).toUpperCase()}</span>
                      )}
                    </div>
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-sm font-bold text-slate-800">{user.name}</span>
                      <span className="block text-xs text-slate-500">ID: {user.accountId}</span>
                    </span>
                    <span className="text-xs font-bold text-[#197477]">Select</span>
                  </button>
                ))}
              </div>
            )}
            {isZyoraSystem && !officialRecipientLoading && officialRecipientQuery.trim() && !officialRecipient && officialRecipientResults.length === 0 && (
              <p className="mt-2 text-xs text-slate-500">
                No matching user selected. Search by ID and select the correct account.
              </p>
            )}
          </div>

          <div>
            <label className="block text-[11px] font-extrabold text-slate-600 uppercase tracking-wider mb-2">
              Select ID
            </label>
            <select
              value={officialSender}
              onChange={(e) => {
                const nextSender = e.target.value as 'hurry_team_official' | 'hurry_system_official';
                setOfficialSender(nextSender);
                if (nextSender === 'hurry_team_official') {
                  setOfficialRecipient(null);
                  setOfficialRecipientQuery('');
                  setOfficialRecipientResults([]);
                }
              }}
              className="w-full h-11 px-4 bg-white border border-slate-200 rounded-xl text-sm font-bold text-slate-900 focus:outline-none focus:border-[#197477] cursor-pointer"
            >
              <option value="hurry_system_official">Zyora System</option>
              <option value="hurry_team_official">Zyora Team</option>
            </select>
          </div>
        </div>

        {/* Selected User Preview (Only for Zyora System) */}
        {isZyoraSystem && officialRecipient && (
          <div className="flex items-center gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-3">
            <div className="w-10 h-10 rounded-full overflow-hidden bg-white flex items-center justify-center shrink-0">
              {officialRecipient.image ? (
                <img
                  src={ownerUserImageUrl(officialRecipient.image)}
                  alt={officialRecipient.name}
                  className="w-full h-full object-cover"
                />
              ) : (
                <span className="font-bold text-slate-500">{officialRecipient.name.charAt(0).toUpperCase()}</span>
              )}
            </div>
            <div className="min-w-0">
              <p className="truncate text-sm font-bold text-slate-800">{officialRecipient.name}</p>
              <p className="text-xs text-slate-600">Selected ID: {officialRecipient.accountId}</p>
            </div>
            <button
              type="button"
              onClick={() => {
                setOfficialRecipient(null);
                setOfficialRecipientQuery('');
              }}
              className="ml-auto text-xs font-bold text-red-600"
            >
              Change
            </button>
          </div>
        )}

        <div className="bg-white rounded-md border border-slate-200 p-5 space-y-4">
          <textarea
            rows={3}
            value={officialText}
            onChange={(e) => setOfficialText(e.target.value)}
            placeholder={
              isZyoraTeam
                ? 'Type your Zyora Team broadcast message here...'
                : 'Type your personal Zyora System message here...'
            }
            className="w-full p-3 bg-slate-50 border border-slate-200 rounded-md text-sm font-medium focus:outline-none focus:border-[#197477] text-slate-900 placeholder:text-slate-400 caret-slate-900"
          />

          <div>
            <span className="block text-[11px] font-extrabold text-slate-600 uppercase tracking-wider mb-2">Image</span>

            <input
              type="file"
              ref={officialFileInputRef}
              accept="image/*"
              onChange={async (e) => {
                const file = e.target.files?.[0];
                if (!file) return;
                try {
                  const base64 = await compressImage(file, 1200, 1200, 0.85);
                  setOfficialImage(base64);
                } catch (err) {
                  console.error('Image compression error:', err);
                }
              }}
              className="hidden"
            />

            {officialImage ? (
              <div className="relative inline-block border border-slate-200 rounded-md overflow-hidden bg-slate-900 max-w-xs">
                <img src={officialImage} alt="Attachment" className="max-h-48 object-contain" />
                <button
                  onClick={() => {
                    setOfficialImage('');
                    if (officialFileInputRef.current) officialFileInputRef.current.value = '';
                  }}
                  className="absolute top-2 right-2 bg-black/70 text-white p-1.5 rounded-full hover:bg-red-600 transition-colors"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>
            ) : (
              <button
                type="button"
                onClick={() => officialFileInputRef.current?.click()}
                className="p-3 bg-slate-100 hover:bg-slate-200 rounded-md transition-colors cursor-pointer"
                title="Select Image"
              >
                <Camera className="w-5 h-5 text-slate-600" />
              </button>
            )}
          </div>

          <div className="flex justify-end pt-2">
            <button
              type="button"
              onClick={handleSend}
              disabled={!canSend}
              className="px-6 py-2.5 bg-[#197477] hover:bg-[#17696c] text-white text-sm font-extrabold rounded-md shadow-md disabled:opacity-50 transition-all flex items-center gap-2 cursor-pointer"
            >
              <Send className="w-4 h-4" />
              <span>{officialSending ? 'Sending...' : 'Send'}</span>
            </button>
          </div>

          {officialSuccess && <div className="text-xs font-bold text-emerald-600 text-right">{officialSuccess}</div>}
        </div>

        <div className="bg-white rounded-md border border-slate-200 p-5">
          <h3 className="font-extrabold text-slate-800 text-base mb-4">History</h3>

          <div className="flex items-center gap-4 px-3 py-2 text-[11px] font-extrabold text-slate-500 uppercase tracking-wider bg-slate-50 rounded-md mb-2">
            <span className="w-10">S.no</span>
            <span className="flex-1">ID Type</span>
            <span className="w-48 text-right">Date Time</span>
          </div>

          <div className="flex flex-col gap-1 max-h-96 overflow-y-auto">
            {officialHistory.map((item, idx) => (
              <div key={item.id} className="flex items-center gap-4 px-3 py-2.5 border-b border-slate-100 text-xs">
                <span className="w-10 font-bold text-slate-500">{idx + 1}</span>
                <span className="flex-1 font-bold text-slate-800">
                  {item.senderName || (item.senderId === 'hurry_team_official' ? 'Zyora Team' : 'Zyora System')}
                </span>
                <span className="w-48 text-right text-slate-400 font-medium">
                  {item.timestamp
                    ? new Date(item.timestamp).toLocaleString([], {
                        month: 'short',
                        day: 'numeric',
                        hour: '2-digit',
                        minute: '2-digit',
                      })
                    : ''}
                </span>
              </div>
            ))}
            {officialHistory.length === 0 && (
              <div className="py-8 text-center text-slate-400 text-xs font-medium">No messages sent yet.</div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
