'use client';

import React, { useState, useEffect, useRef } from 'react';
import { MoreVertical, X, ChevronDown, ChevronLeft, ChevronRight, ArrowRight, Search, Star, Sparkles, Gamepad2, Timer, Send, ImageIcon, Megaphone, CheckCircle2, MessageSquare, Bot, ArrowLeft, User, Key, Lock, Camera, ShieldAlert, Eye, EyeOff } from 'lucide-react';
import { auth } from '@/src/lib/firebase';
import { onAuthStateChanged } from 'firebase/auth';
import { socket } from '@/src/lib/socket';
import { ROOM_API_BASE, ownerUserImageValue, ownerUserImageUrl, loadAllFeedbacksFromIndexedDB, saveFeedbackToIndexedDB, loadAllSupportChatsFromIndexedDB, saveSupportChatToIndexedDB, OWNER_PRIVATE_CHAT_DB, OWNER_PRIVATE_CHAT_STORE, openOwnerPrivateChatDB, loadOwnerPrivateMessagesFromIndexedDB, saveOwnerPrivateMessagesToIndexedDB, LUCKY_BAG_DB, LUCKY_BAG_STORE, openLuckyBagDB, loadLuckyBagHistory, saveLuckyBagHistory, MASTER_WALLET_DB, MASTER_WALLET_STORE, openMasterWalletDB, loadMasterWalletHistory, saveMasterWalletHistory, INVITE_BIND_DB, openInviteBindDB, saveInviteBindIds, loadInviteBindIds, OWNER_SHARED_DB_STORES, readOwnerSharedStore, writeOwnerSharedStore, publishOwnerSharedRecord, UserRecord, fallbackUsers, AVAILABLE_TAGS, ALL_STORE_THEMES, ALL_GIFTS, FRUIT_DETAILS, WILD_DETAILS, OwnerCustomRoomThemes } from "@/components/owner/ownerShared";
import Reports from '@/components/Reports';
import Dashboard from '@/components/owner/Dashboard';
import OwnerBan from '@/components/ownerban';
import ManageRooms from '@/components/owner/ManageRooms';
import ManageUsers from '@/components/owner/ManageUsers';
import SellerCenterUsers from '@/components/owner/SellerCenterUsers';
import OwnerAssetsPanel from '@/components/owner/OwnerAssetsPanel';
import SpecialIdsPanel from '@/components/owner/SpecialIdsPanel';
import { apiUrl } from "@/src/lib/api";

export default function OwnerAddedTabs(props: Record<string, any>) {
  const { activeTab, appStaffPageCount, appliedFeedbackSearchQuery, appliedFeedbackTypeFilter, appliedSupportSearchQuery, appliedSupportStatusFilter, authChecked, compressImage, daisyEnabled, editedUserImage, editedUserName, enlargedThemeImage, feedbackPage, feedbackPageSize, feedbackSearchQuery, feedbackTotalPages, feedbacks, filteredAppStaff, filteredFeedbacks, filteredGifts, filteredPrivateMessages, filteredSupportChats, filteredThemes, filteredUsers, gameRoundResults, giftSearchQuery, giftTabFilter, handleAssignTags, handleLoginSuccess, handleSearchQueryChange, inviteBindRows, isLoggedIn, isSidebarOpen, isTagModalOpen, isUserProfileEditOpen, loadingPrivateMessages, loadingUsers, luckyBagHistory, masterWalletAmount, masterWalletDestination, masterWalletHistory, masterWalletResults, masterWalletSearch, masterWalletSearching, masterWalletSelectedUser, masterWalletTransferring, officialFileInputRef, officialHistory, officialImage, officialRecipient, officialRecipientLoading, officialRecipientQuery, officialRecipientResults, officialSender, officialSending, officialSuccess, officialText, openTagModal, ownerSessionToken, ownerSupportDraft, paginatedAppStaff, paginatedFeedbacks, paginatedSupportChats, paginatedUsers, privateChatEndRef, privateConversations, privateMessageSearchQuery, privateMessages, searchQuery, selectedFeedback, selectedFeedbackTypeFilter, selectedManageUser, selectedPair, selectedPrivateMessages, selectedRoleFilter, selectedSupportUserId, selectedTagUserData, selectedTags, selectedUserStatusFilter, setActiveTab, setAppliedFeedbackSearchQuery, setAppliedFeedbackTypeFilter, setAppliedSupportSearchQuery, setAppliedSupportStatusFilter, setAuthChecked, setDaisyEnabled, setEditedUserImage, setEditedUserName, setEnlargedThemeImage, setFeedbackPage, setFeedbackSearchQuery, setFeedbacks, setFilteredPrivateMessages, setGameRoundResults, setGiftSearchQuery, setGiftTabFilter, setInviteBindRows, setIsLoggedIn, setIsSidebarOpen, setIsTagModalOpen, setIsUserProfileEditOpen, setLoadingPrivateMessages, setLoadingUsers, setLuckyBagHistory, setMasterWalletAmount, setMasterWalletDestination, setMasterWalletHistory, setMasterWalletResults, setMasterWalletSearch, setMasterWalletSearching, setMasterWalletSelectedUser, setMasterWalletTransferring, setOfficialHistory, setOfficialImage, setOfficialRecipient, setOfficialRecipientLoading, setOfficialRecipientQuery, setOfficialRecipientResults, setOfficialSender, setOfficialSending, setOfficialSuccess, setOfficialText, setOwnerSessionToken, setOwnerSupportDraft, setPrivateMessageSearchQuery, setPrivateMessages, setSearchQuery, setSelectedFeedback, setSelectedFeedbackTypeFilter, setSelectedManageUser, setSelectedPair, setSelectedRoleFilter, setSelectedSupportUserId, setSelectedTagUserData, setSelectedTags, setSelectedUserStatusFilter, setSupportChatPage, setSupportChats, setSupportFilterOpen, setSupportSearchQuery, setSupportStatusFilter, setTagSuccess, setThemeSearchQuery, setUsers, setUsersPage, staffTagKeys, supportChatEndRef, supportChatPage, supportChatPageSize, supportChatTotalPages, supportChats, supportFilterOpen, supportSearchQuery, supportStatusFilter, tagSuccess, themeSearchQuery, toggleTag, users, usersPage, usersPageCount, usersPageSize } = props;
  return (
    <>
        {activeTab === 'host_apps' && (
          <div className="flex flex-col h-full bg-[#f5f6f8]">
            <div className="px-6 py-5 border-b border-slate-200 bg-white shadow-sm">
              <div className="flex items-center justify-between gap-4">
                <h2 className="text-xl font-bold text-slate-800">App Staff</h2>
                <span className="text-xs font-semibold px-3 py-1 bg-slate-100 text-slate-600 rounded-full">Total App Staff: {filteredAppStaff.length.toLocaleString()}</span>
              </div>
              <div className="mt-5 relative w-[140px] md:w-[220px]">
                <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-3" />
                <input type="text" value={searchQuery} onChange={handleSearchQueryChange} placeholder="Search by ID or name..." className="w-full pl-10 pr-4 py-2.5 bg-slate-50 border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-blue-400 font-medium text-slate-900 placeholder:text-slate-400 caret-slate-900" />
              </div>
            </div>
            <div className="p-5 md:p-6 flex-1 overflow-y-auto">
              {loadingUsers ? <div className="py-12 text-center text-slate-400 font-medium text-sm">Loading real user database...</div> : (
                <div className="w-full overflow-x-auto rounded-xl border border-slate-200 bg-white shadow-sm">
                  <table className="w-full text-left border-collapse min-w-[620px]">
                    <thead><tr className="border-b border-slate-100 text-[10px] font-semibold text-slate-500 uppercase tracking-wide"><th className="py-3 pl-4 pr-2 w-14">S.No</th><th className="py-3 px-2">Staff</th><th className="py-3 px-2">App ID</th><th className="py-3 px-2">Tags</th></tr></thead>
                    <tbody className="divide-y divide-slate-100">
                      {paginatedAppStaff.map((u: any, idx: number) => {
                        const tagLabels = [{key:'officialHeadTag',label:'Official Head'},{key:'officialTag',label:'Official'},{key:'adminTag',label:'Admin'},{key:'serviceTag',label:'Service'},{key:'csTag',label:'CS'},{key:'hostTag',label:'Host'},{key:'isHost',label:'Host'},{key:'coinSellerTag',label:'Seller'},{key:'coinSeller',label:'Seller'},{key:'sellerTag',label:'Seller'},{key:'vipTag',label:'VIP'},{key:'premiumTag',label:'Premium'},{key:'ownerImageTag',label:'Owner'},{key:'familyRewardTag',label:'Family'},{key:'familyRewardTagImage',label:'Family'}].filter(tag => Boolean(u[tag.key]));
                        return <tr key={u.id} className="hover:bg-slate-50/70 transition-colors"><td className="py-3 pl-4 pr-2 text-xs text-slate-500 tabular-nums">{(usersPage - 1) * 20 + idx + 1}</td><td className="py-3 px-2"><div className="flex items-center gap-2.5 min-w-0">{u.image ? <img src={ownerUserImageUrl(u.image)} alt={u.name} className="w-9 h-9 rounded-full object-cover border border-slate-200 shrink-0" /> : <div className="w-9 h-9 rounded-full bg-slate-100 text-slate-600 flex items-center justify-center font-semibold text-sm shrink-0">{String(u.name || '?').charAt(0).toUpperCase()}</div>}<span className="text-xs font-medium text-slate-800 truncate">{u.name}</span></div></td><td className="py-3 px-2 text-xs text-slate-600 tabular-nums">{u.hurryId || u.appShortId || u.id || '—'}</td><td className="py-3 px-2"><div className="flex flex-wrap gap-1">{tagLabels.map(tag => <span key={tag.key} className="inline-flex px-2 py-1 rounded-full bg-slate-100 text-slate-600 text-[10px] font-semibold">{tag.label}</span>)}</div></td></tr>;
                      })}
                      {filteredAppStaff.length === 0 && <tr><td colSpan={4} className="py-8 text-center text-slate-400 font-medium text-sm">No tagged App Staff found</td></tr>}
                    </tbody>
                  </table>
                </div>
              )}
              {!loadingUsers && filteredAppStaff.length > 0 && <div className="mt-5 flex items-center justify-between border-t border-slate-100 pt-4"><span className="text-xs font-medium text-slate-500">Showing {(usersPage - 1) * 20 + 1}–{Math.min(usersPage * 20, filteredAppStaff.length)} of {filteredAppStaff.length} staff</span><div className="flex items-center gap-2"><button type="button" disabled={usersPage <= 1} onClick={() => setUsersPage(page => Math.max(1, page - 1))} className="rounded-lg border border-slate-200 px-3 py-2 text-xs font-semibold text-slate-600 disabled:cursor-not-allowed disabled:opacity-40">Previous</button><span className="min-w-[74px] text-center text-xs font-semibold text-slate-600">Page {usersPage} of {appStaffPageCount}</span><button type="button" disabled={usersPage >= appStaffPageCount} onClick={() => setUsersPage(page => Math.min(appStaffPageCount, page + 1))} className="rounded-lg border border-slate-200 px-3 py-2 text-xs font-semibold text-slate-600 disabled:cursor-not-allowed disabled:opacity-40">Next</button></div></div>}
            </div>
          </div>
        )}

        {activeTab === 'manage_rooms' && <ManageRooms />}
      {activeTab === 'seller_center' && (
        <SellerCenterUsers onOpenUser={(seller) => {
          const matched = users.find((user: any) =>
            [user.id, user.uid, user.hurryId, user.appLongId, user.longId, user.accountId]
              .filter(Boolean)
              .some((value: any) => [seller.uid, seller.accountId, seller.id].filter(Boolean).includes(String(value)))
          );
          setSelectedManageUser(matched ? { ...matched, coins: seller.coins } : {
            id: seller.id, uid: seller.uid, accountId: seller.accountId,
            name: seller.name, image: seller.image, username: '', email: '', coins: seller.coins,
            accountStatus: seller.active ? 'Active' : 'Inactive'
          });
          setActiveTab('manage_users');
        }} />
      )}

        {activeTab === 'game_wild_party' && (
          <div className="p-8 max-w-5xl mx-auto w-full h-full overflow-y-auto">
            <h2 className="text-2xl font-bold text-slate-800 mb-6 flex items-center gap-2">
              <span>🦁</span> Wild Party
            </h2>
            <div className="bg-white p-8 rounded-3xl shadow-sm border border-slate-100 space-y-6">
              <div className="flex items-center gap-2 border-b border-slate-100 pb-4">
                <Gamepad2 className="w-6 h-6 text-orange-600" />
                <h3 className="text-xl font-bold text-slate-800">Actual Round Winner</h3>
              </div>
              <div className="flex flex-col md:flex-row items-center justify-between gap-8 bg-[#f8f9fa] border border-slate-200 p-8 rounded-2xl">
                <div className="flex flex-col items-center md:items-start gap-3">
                  <span className="text-xs text-slate-500 font-bold uppercase tracking-wider">Round ID</span>
                  <span className="text-4xl font-black text-slate-800">#{gameRoundResults.wildparty?.round ?? '—'}</span>
                  <span className="text-xs font-bold text-slate-500 uppercase tracking-wider">Confirmed game result</span>
                </div>
                <div className="flex flex-col items-center gap-3">
                  <div className="flex items-center gap-1.5 bg-emerald-100 text-emerald-800 px-3 py-1 rounded-full font-extrabold text-xs tracking-wider border border-emerald-200">
                    <Sparkles className="w-3.5 h-3.5" />
                    <span>ACTUAL WINNER</span>
                  </div>
                  <div className="min-h-40 min-w-40 max-w-full bg-gradient-to-br from-amber-500 via-orange-500 to-red-500 p-1 rounded-3xl shadow-2xl flex items-center justify-center">
                    <div className="min-h-40 min-w-40 rounded-[22px] bg-white flex flex-wrap items-center justify-center gap-2 p-4">
                      {(gameRoundResults.wildparty?.winnerImages || []).map((src: string, index: number) => (
                        <img key={index} src={src} alt="Wild Party actual winning animal" className="h-20 w-20 object-contain drop-shadow-md" />
                      ))}
                      {!gameRoundResults.wildparty?.winnerImages?.length && <span className="text-sm font-semibold text-slate-400">Waiting for game result</span>}
                    </div>
                  </div>
                  {gameRoundResults.wildparty?.winnerKey && <span className="font-black text-slate-800 text-base">{gameRoundResults.wildparty.winnerKey}</span>}
                </div>
              </div>
            </div>
          </div>
        )}

        {activeTab === 'game_dragon_battle' && (
          <div className="p-8 max-w-5xl mx-auto w-full h-full overflow-y-auto">
            <h2 className="text-2xl font-bold text-slate-800 mb-6 flex items-center gap-2">
              <span>🐉</span> Dragon Battle
            </h2>
            <div className="bg-white p-8 rounded-3xl shadow-sm border border-slate-100 space-y-6">
              <div className="flex items-center gap-2 border-b border-slate-100 pb-4">
                <Gamepad2 className="w-6 h-6 text-red-600" />
                <h3 className="text-xl font-bold text-slate-800">Actual Round Winner</h3>
              </div>
              <div className="flex flex-col md:flex-row items-center justify-between gap-8 bg-[#f8f9fa] border border-slate-200 p-8 rounded-2xl">
                <div className="flex flex-col items-center md:items-start gap-3">
                  <span className="text-xs text-slate-500 font-bold uppercase tracking-wider">Round ID</span>
                  <span className="text-4xl font-black text-slate-800">#{gameRoundResults.dragonbattle?.round ?? '—'}</span>
                  <span className="text-xs font-bold text-slate-500 uppercase tracking-wider">Confirmed game result</span>
                </div>
                <div className="flex flex-col items-center gap-3">
                  <div className="flex items-center gap-1.5 bg-emerald-100 text-emerald-800 px-3 py-1 rounded-full font-extrabold text-xs tracking-wider border border-emerald-200">
                    <Sparkles className="w-3.5 h-3.5" />
                    <span>ACTUAL WINNER</span>
                  </div>
                  <div className="w-44 h-44 bg-gradient-to-br from-red-600 via-orange-500 to-amber-400 p-1 rounded-3xl shadow-2xl">
                    <div className="w-full h-full bg-white rounded-[22px] flex items-center justify-center p-3">
                      {gameRoundResults.dragonbattle?.winnerImage ? (
                        <img src={gameRoundResults.dragonbattle.winnerImage} alt="Dragon Battle actual winning dragon" className="w-36 h-36 object-contain drop-shadow-md" />
                      ) : (
                        <span className="text-sm font-semibold text-slate-400">Waiting for game result</span>
                      )}
                    </div>
                  </div>
                  {gameRoundResults.dragonbattle?.winnerKey && <span className="font-black text-slate-800 text-base">{gameRoundResults.dragonbattle.winnerKey}</span>}
                </div>
              </div>
            </div>
          </div>
        )}

        {activeTab === 'themes' && (
          <div className="p-5 md:p-6 max-w-6xl mx-auto w-full h-full overflow-y-auto">
            <div className="flex items-center justify-between mb-6 border-b border-slate-200 pb-4">
              <h2 className="text-2xl font-bold text-slate-800">All Store Themes</h2>
              <span className="text-xs font-bold bg-indigo-50 text-[#197477] px-3 py-1 rounded-full">
                {ALL_STORE_THEMES.length} Themes Active
              </span>
            </div>

            <div className="mb-6">
              <div className="relative w-full max-w-3xl">
                <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-3" />
                <input
                  type="text"
                  value={themeSearchQuery}
                  onChange={(e) => setThemeSearchQuery(e.target.value)}
                  placeholder="Search themes by name..."
                  className="w-full pl-10 pr-4 py-2.5 bg-slate-50 border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-[#197477] font-medium text-slate-900 placeholder:text-slate-400 caret-slate-900"
                />
              </div>
            </div>

            <div className="hidden md:flex items-center gap-4 px-5 py-3 text-[11px] font-extrabold text-slate-500 uppercase tracking-wider bg-slate-100 rounded-xl mb-2">
              <span className="w-10">S.No</span>
              <span className="flex-1">Name</span>
              <span className="w-40">Prize</span>
              <span className="w-24">Star</span>
              <span className="w-20">Theme</span>
              <span className="w-20 text-right">Days</span>
            </div>

            <div className="flex flex-col gap-2">
              {filteredThemes.map((theme, idx) => (
                <div
                  key={theme.id}
                  className="flex flex-col md:flex-row md:items-center gap-3 md:gap-4 px-4 md:px-5 py-4 bg-white border border-slate-100 rounded-xl hover:shadow-sm transition-all"
                >
                  <div className="w-10 text-xs font-bold text-slate-500">{idx + 1}</div>
                  <div className="flex-1 flex items-center gap-3 min-w-0">
                    <span className="font-bold text-slate-800 text-sm truncate">{theme.name}</span>
                  </div>
                  <div className="md:w-40 flex items-center gap-1.5 text-sm font-bold text-slate-700">
                    <span>🪙 {theme.price}</span>
                  </div>
                  <div className="md:w-24 flex items-center gap-1">
                    <span className="flex items-center gap-0.5 text-yellow-400">
                      {Array.from({ length: theme.stars }).map((_, i) => (
                        <Star key={i} className="w-3.5 h-3.5 fill-yellow-400" />
                      ))}
                    </span>
                  </div>
                  <div className="md:w-20">
                    <button
                      onClick={() => setEnlargedThemeImage(theme.image)}
                      className="w-12 h-12 rounded-lg overflow-hidden border border-slate-200 bg-slate-100 shrink-0 hover:ring-2 hover:ring-indigo-400 transition-all cursor-pointer"
                    >
                      <img
                        src={theme.image}
                        alt={theme.name}
                        className="w-full h-full object-cover"
                        onError={(e) => { (e.target as HTMLImageElement).src = '/default-theme.png'; }}
                      />
                    </button>
                  </div>
                  <div className="md:w-20 text-sm font-semibold text-slate-600 md:text-right">
                    {theme.duration}
                  </div>
                </div>
              ))}

              {filteredThemes.length === 0 && (
                <div className="py-10 text-center text-slate-400 text-sm font-medium bg-white rounded-xl border border-slate-100">
                  No themes found
                </div>
              )}
            </div>
            <OwnerCustomRoomThemes ownerKey={LEGACY_OWNER_API_KEY} />
          </div>
        )}

        {activeTab === 'special_ids' && (
          <div className="p-5 md:p-6 max-w-6xl mx-auto w-full h-full overflow-y-auto">
            <h2 className="mb-5 text-xl font-bold text-slate-800">Special ID / Tags</h2>
            <SpecialIdsPanel users={users} ownerKey={LEGACY_OWNER_API_KEY} />
          </div>
        )}

        {activeTab === 'gift_catalog' && (
          <div className="p-5 md:p-6 w-full h-full overflow-y-auto">
            <h2 className="mb-5 text-xl font-bold text-slate-800">Assets</h2>
            <OwnerAssetsPanel ownerKey={LEGACY_OWNER_API_KEY} />
          </div>
        )}

        {activeTab === 'tickets' && (
          <div className="flex flex-col h-full bg-[#f5f6f8] overflow-hidden">
            {!selectedPair ? (
              <>
                <div className="px-6 py-4 border-b border-slate-200 shrink-0">
                  <h2 className="text-xl font-black text-slate-800">Private Chat</h2>
                </div>

                <div className="px-6 py-4 border-b border-slate-100 shrink-0">
                  <div className="relative w-full max-w-2xl">
                    <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-3" />
                    <input
                      type="text"
                      value={privateMessageSearchQuery}
                      onChange={(e) => setPrivateMessageSearchQuery(e.target.value)}
                      placeholder="Search by user name, ID..."
                      className="w-full pl-10 pr-4 py-2.5 bg-slate-50 rounded-lg text-sm focus:outline-none font-medium text-slate-900 placeholder:text-slate-400 caret-slate-900"
                    />
                  </div>
                </div>

                <div className="hidden md:flex items-center gap-4 px-6 py-3 text-[11px] font-extrabold text-slate-500 uppercase tracking-wider bg-slate-50 border-b border-slate-100 shrink-0">
                  <span className="w-10">S.No</span>
                  <span className="flex-1">Sender</span>
                  <span className="flex-1">Receiver</span>
                  <span className="w-40">Date Time</span>
                  <span className="w-24 text-right">Action</span>
                </div>

                <div className="flex-1 overflow-y-auto">
                  {loadingPrivateMessages && privateMessages.length === 0 ? (
                    <div className="flex justify-center items-center h-40">
                      <div className="animate-spin rounded-full h-8 w-8 border-b-2 border-indigo-500"></div>
                    </div>
                  ) : privateConversations.length === 0 ? (
                    <div className="flex flex-col items-center justify-center h-40 text-slate-400">
                      <MessageSquare className="w-12 h-12 mb-3 text-slate-200" />
                      <p className="text-sm">No private messages found.</p>
                    </div>
                  ) : (
                    privateConversations.map((conv, idx) => (
                      <div
                        key={conv.key}
                        onClick={() => setSelectedPair(conv)}
                        className="flex items-center gap-4 px-6 py-3.5 border-b border-slate-100 hover:bg-slate-50 cursor-pointer transition-colors"
                      >
                        <div className="w-10 text-xs font-bold text-slate-500">{idx + 1}</div>

                        <div className="flex-1 flex items-center gap-2 min-w-0">
                          <div className="w-9 h-9 rounded-full overflow-hidden border border-slate-200 bg-slate-100 shrink-0">
                            {conv.senderPhoto ? (
                              <img src={conv.senderPhoto} alt={conv.senderName} className="w-full h-full object-cover" onError={(e) => { (e.target as HTMLImageElement).style.display = 'none'; }} />
                            ) : (
                              <div className="w-full h-full flex items-center justify-center text-slate-500 font-bold text-xs">
                                {(conv.senderName || 'U').charAt(0).toUpperCase()}
                              </div>
                            )}
                          </div>
                          <div className="min-w-0">
                            <div className="font-bold text-sm text-slate-800 truncate">{conv.senderName}</div>
                            <div className="text-[10px] text-black font-semibold truncate">ID: {conv.senderId}</div>
                          </div>
                        </div>

                        <div className="flex-1 flex items-center gap-2 min-w-0">
                          <div className="w-9 h-9 rounded-full overflow-hidden border border-slate-200 bg-slate-100 shrink-0">
                            {conv.receiverPhoto ? (
                              <img src={conv.receiverPhoto} alt={conv.receiverName} className="w-full h-full object-cover" onError={(e) => { (e.target as HTMLImageElement).style.display = 'none'; }} />
                            ) : (
                              <div className="w-full h-full flex items-center justify-center text-slate-500 font-bold text-xs">
                                {(conv.receiverName || 'U').charAt(0).toUpperCase()}
                              </div>
                            )}
                          </div>
                          <div className="min-w-0">
                            <div className="font-bold text-sm text-slate-800 truncate">{conv.receiverName}</div>
                            <div className="text-[10px] text-black font-semibold truncate">ID: {conv.receiverId}</div>
                          </div>
                        </div>

                        <div className="w-48 text-[11px] text-slate-400 font-medium text-right shrink-0">
                          {conv.timestamp ? new Date(conv.timestamp).toLocaleString([], { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' }) : ''}                        </div>
                      </div>
                    ))
                  )}
                </div>
              </>
            ) : (
              <div className="flex flex-col h-full">
                <div className="px-4 py-3 border-b border-slate-200 flex items-center gap-3 shrink-0 bg-white">
                  <button
                    onClick={() => setSelectedPair(null)}
                    className="p-2 -ml-1 text-slate-600 hover:bg-slate-100 rounded-lg active:scale-95 transition-transform"
                  >
                    <ArrowLeft className="w-5 h-5" />
                  </button>

                  <div className="flex items-center -space-x-2">
                    <div className="w-9 h-9 rounded-full overflow-hidden border-2 border-white bg-slate-100 shadow-sm">
                      {selectedPair.senderPhoto ? (
                        <img src={selectedPair.senderPhoto} alt={selectedPair.senderName} className="w-full h-full object-cover" />
                      ) : (
                        <div className="w-full h-full flex items-center justify-center text-slate-500 font-bold text-xs">
                          {(selectedPair.senderName || 'U').charAt(0).toUpperCase()}
                        </div>
                      )}
                    </div>
                    <div className="w-9 h-9 rounded-full overflow-hidden border-2 border-white bg-slate-100 shadow-sm">
                      {selectedPair.receiverPhoto ? (
                        <img src={selectedPair.receiverPhoto} alt={selectedPair.receiverName} className="w-full h-full object-cover" />
                      ) : (
                        <div className="w-full h-full flex items-center justify-center text-slate-500 font-bold text-xs">
                          {(selectedPair.receiverName || 'U').charAt(0).toUpperCase()}
                        </div>
                      )}
                    </div>
                  </div>

                  <div className="flex-1 min-w-0">
                    <div className="font-bold text-sm text-slate-800 truncate">
                      {selectedPair.senderName} ↔ {selectedPair.receiverName}
                    </div>
                    <div className="text-[11px] text-[#197477] font-semibold truncate">
                      {selectedPair.senderId} • {selectedPair.receiverId}
                    </div>
                  </div>
                </div>

                <div className="flex-1 overflow-y-auto p-4 space-y-2 bg-[#f8fafc]">
                  {selectedPrivateMessages.map((msg, idx) => {
                    const isSenderSide = String(msg.senderId || msg.senderAccountId || '') === selectedPair.senderId;
                    return (
                      <div
                        key={msg.id || idx}
                        className={`flex ${isSenderSide ? 'justify-start' : 'justify-end'}`}
                      >
                        <div className={`max-w-[75%] px-3 py-2 rounded-2xl shadow-sm ${
                          isSenderSide
                            ? 'bg-white border border-slate-200 text-slate-800 rounded-tl-none'
                            : 'bg-[#197477] text-white rounded-tr-none'
                        }`}>
                          {msg.imageUrl && (
                            <div className="mb-1.5 rounded-lg overflow-hidden border border-white/20">
                              <img src={msg.imageUrl} alt="Attachment" className="max-w-full max-h-60 object-contain" />
                            </div>
                          )}
                          {msg.type === 'voice' && msg.audioBase64 && (
                            <audio controls preload="none" className="max-w-full" src={`data:${msg.audioMimeType || 'audio/mp4'};base64,${msg.audioBase64}`} />
                          )}
                          {msg.text && (
                            <p className="text-xs whitespace-pre-line leading-relaxed break-words">{msg.text}</p>
                          )}
                          <div className={`text-[9px] mt-1 ${isSenderSide ? 'text-slate-400' : 'text-indigo-200'}`}>
                            {msg.timestamp ? new Date(msg.timestamp).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : ''}
                          </div>
                        </div>
                      </div>
                    );
                  })}
                  {selectedPrivateMessages.length === 0 && (
                    <div className="flex flex-col items-center justify-center h-full text-slate-400 text-sm">
                      <MessageSquare className="w-10 h-10 mb-2 text-slate-300" />
                      <p>No messages in this conversation.</p>
                    </div>
                  )}
                  <div ref={privateChatEndRef} />
                </div>
              </div>
            )}
          </div>
        )}

        {activeTab === 'ai_chats' && (
          <div className="flex h-full flex-col overflow-y-auto bg-slate-50 p-5 md:p-8">
            {!selectedSupportUserId ? (
              <div className="mx-auto w-full max-w-7xl space-y-5">
                <h2 className="text-2xl font-bold text-slate-800">AI Chat</h2>

                <div className="flex flex-col gap-3 sm:flex-row">
                  <input
                    type="search"
                    placeholder="Search AI chats by user name, ID, email..."
                    value={supportSearchQuery}
                    onChange={(e) => setSupportSearchQuery(e.target.value)}
                    className="min-w-0 flex-1 rounded-xl border border-slate-200 bg-white px-4 py-3 text-sm font-medium text-slate-900 outline-none focus:border-[#197477] placeholder:text-slate-400"
                  />
                  <div className="relative">
                    <button
                      type="button"
                      onClick={() => setSupportFilterOpen((open) => !open)}
                      className="flex w-full items-center justify-between gap-3 rounded-xl border border-slate-200 bg-white px-4 py-3 text-sm font-semibold text-slate-700 sm:min-w-40"
                    >
                      {supportStatusFilter} <ChevronDown size={16} />
                    </button>
                    {supportFilterOpen && (
                      <div className="absolute right-0 z-20 mt-2 w-full min-w-40 overflow-hidden rounded-xl border border-slate-200 bg-white shadow-lg">
                        {['All', 'Open', 'Ignored', 'Handled'].map((status) => (
                          <button
                            key={status}
                            type="button"
                            onClick={() => { setSupportStatusFilter(status); setSupportFilterOpen(false); }}
                            className={`block w-full px-4 py-2.5 text-left text-sm hover:bg-[#197477]/10 ${supportStatusFilter === status ? 'font-bold text-[#197477]' : 'text-slate-700'}`}
                          >
                            {status}
                          </button>
                        ))}
                      </div>
                    )}
                  </div>
                  <button
                    type="button"
                    onClick={() => { setAppliedSupportSearchQuery(supportSearchQuery); setAppliedSupportStatusFilter(supportStatusFilter); setSupportChatPage(1); setSupportFilterOpen(false); }}
                    className="rounded-xl bg-[#197477] px-6 py-3 text-sm font-bold text-white hover:bg-[#17696c]"
                  >
                    Filter
                  </button>
                </div>

                <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
                  <div className="border-b border-slate-100 px-5 py-4">
                    <h3 className="text-lg font-bold text-slate-800">AI Chats</h3>
                  </div>
                  <div className="overflow-x-auto">
                    <table className="w-full min-w-[850px] text-left">
                      <thead className="bg-slate-50 text-[11px] font-extrabold uppercase tracking-wide text-slate-500">
                        <tr>
                          {['S.No', 'Avatar', 'Name', 'ID', 'Date Time', 'Action'].map((heading) => (
                            <th key={heading} className="px-4 py-3">{heading}</th>
                          ))}
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-100">
                        {paginatedSupportChats.map((chat, index) => (
                          <tr key={chat.userId} className="text-sm text-slate-700 hover:bg-slate-50">
                            <td className="px-4 py-4 font-semibold">{(supportChatPage - 1) * supportChatPageSize + index + 1}</td>
                            <td className="px-4 py-4">
                              <div className="h-9 w-9 overflow-hidden rounded-full border border-slate-200 bg-gradient-to-r from-blue-400 to-indigo-500">
                                {chat.userPhoto ? (
                                  <img src={chat.userPhoto} alt={chat.userName || 'User'} className="h-full w-full object-cover" onError={(e) => { (e.target as HTMLImageElement).style.display = 'none'; }} />
                                ) : (
                                  <div className="flex h-full w-full items-center justify-center text-xs font-bold text-white">{(chat.userName || 'U').charAt(0).toUpperCase()}</div>
                                )}
                              </div>
                            </td>
                            <td className="px-4 py-4 font-semibold">{chat.userName || 'User'}</td>
                            <td className="px-4 py-4 font-semibold text-black">{chat.userAccountId || chat.userId}</td>
                            <td className="whitespace-nowrap px-4 py-4 text-xs text-slate-500">{chat.timestamp ? new Date(chat.timestamp).toLocaleString() : '—'}</td>
                            <td className="px-4 py-4">
                              <button type="button" onClick={() => setSelectedSupportUserId(chat.userId)} className="rounded-lg bg-[#197477] px-4 py-2 text-xs font-bold text-white hover:bg-[#17696c]">
                                Open
                              </button>
                            </td>
                          </tr>
                        ))}
                        {paginatedSupportChats.length === 0 && (
                          <tr><td colSpan={6} className="px-4 py-14 text-center text-sm font-medium text-slate-400">No AI chats found.</td></tr>
                        )}
                      </tbody>
                    </table>
                  </div>
                  <div className="flex items-center justify-center gap-5 border-t border-slate-100 px-4 py-4">
                    <button
                      type="button"
                      aria-label="Previous page"
                      disabled={supportChatPage <= 1}
                      onClick={() => setSupportChatPage((current) => Math.max(1, current - 1))}
                      className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-30"
                    >
                      <ChevronLeft size={20} />
                    </button>
                    <span className="text-sm font-semibold text-slate-600">Previous&nbsp;&nbsp; {supportChatPage} / {supportChatTotalPages} &nbsp;&nbsp;Next</span>
                    <button
                      type="button"
                      aria-label="Next page"
                      disabled={supportChatPage >= supportChatTotalPages}
                      onClick={() => setSupportChatPage((current) => Math.min(supportChatTotalPages, current + 1))}
                      className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-30"
                    >
                      <ChevronRight size={20} />
                    </button>
                  </div>
                </section>
              </div>            ) : (() => {
              const activeChat = supportChats.find(c => c.userId === selectedSupportUserId);
              if (!activeChat) return null;
              const msgs = Array.isArray(activeChat.messages) ? activeChat.messages : [];

              return (
                <div className="flex flex-col h-full">
                  <div className="px-4 py-3 border-b border-slate-200 flex items-center gap-3 shrink-0 bg-white">
                    <button
                      onClick={() => setSelectedSupportUserId(null)}
                      className="p-2 -ml-1 text-slate-600 hover:bg-slate-100 rounded-lg active:scale-95 transition-transform"
                    >
                      <ArrowLeft className="w-5 h-5" />
                    </button>
                    <div className="w-10 h-10 rounded-full bg-gradient-to-r from-blue-400 to-indigo-500 flex items-center justify-center overflow-hidden border-2 border-white shadow-sm shrink-0">
                      {activeChat.userPhoto ? (
                        <img src={activeChat.userPhoto} alt={activeChat.userName} className="w-full h-full object-cover" />
                      ) : (
                        <span className="text-white font-bold text-sm">{(activeChat.userName || 'U').charAt(0).toUpperCase()}</span>
                      )}
                    </div>
                    <div className="flex-1 min-w-0">
                      <div className="font-bold text-sm text-slate-800 truncate">{activeChat.userName || 'User'}</div>
                      <div className="text-[11px] text-black font-semibold truncate">
                        ID: {activeChat.userAccountId || activeChat.userId}
                      </div>
                    </div>
                  </div>

                  <div className="flex-1 overflow-y-auto p-4 space-y-3 bg-[#f8fafc]">
                    {msgs.map((msg: any, idx: number) => {
                      const isBot = msg.isBot;
                      return (
                        <div key={idx} className={`flex items-start gap-2.5 ${isBot ? '' : 'flex-row-reverse'}`}>
                          <div className={`w-8 h-8 rounded-full flex items-center justify-center shrink-0 shadow-sm overflow-hidden border ${
                            isBot ? 'bg-gradient-to-r from-pink-400 to-purple-500 text-white border-pink-200' : 'bg-[#197477] text-white border-[#197477]'
                          }`}>
                            {isBot ? (
                              <img src="/1785612362650~2.jpg" alt="Daisy AI" className="w-full h-full object-cover" />
                            ) : activeChat.userPhoto ? (
                              <img src={activeChat.userPhoto} alt="User" className="w-full h-full object-cover" />
                            ) : (
                              <span className="text-xs font-bold">{(activeChat.userName || 'U').charAt(0).toUpperCase()}</span>
                            )}
                          </div>

                          <div className={`max-w-[75%] rounded-2xl p-3 shadow-sm ${
                            isBot
                              ? 'bg-white rounded-tl-none border border-slate-200 text-slate-800'
                              : 'bg-[#197477] rounded-tr-none text-white'
                          }`}>
                            <div className="flex items-center justify-between gap-3 mb-1">
                              <span className={`text-[10px] font-extrabold ${isBot ? 'text-purple-600' : 'text-blue-200'}`}>
                                {isBot ? '🤖 Daisy AI' : `👤 ${activeChat.userName || 'User'}`}
                              </span>
                              {msg.timestamp && (
                                <span className={`text-[9px] font-medium ${isBot ? 'text-slate-400' : 'text-blue-100'}`}>
                                  {new Date(msg.timestamp).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                                </span>
                              )}
                            </div>

                            {msg.text && (
                              <p className="text-xs whitespace-pre-line leading-relaxed">{msg.text}</p>
                            )}

                            {msg.image && (
                              <div className="mt-2 rounded-xl overflow-hidden border border-slate-200 shadow-sm">
                                {msg.mediaType === "video" ? (
                                  <video src={msg.image} controls playsInline preload="metadata" className="max-h-60 max-w-full bg-slate-100" />
                                ) : (
                                  <img src={msg.image} alt="Attachment" className="max-h-60 max-w-full object-contain bg-slate-100" />
                                )}
                              </div>
                            )}
                          </div>
                        </div>
                      );
                    })}
                    <div ref={supportChatEndRef} />
                  </div>
                  <div className="shrink-0 space-y-2 border-t border-slate-200 bg-white p-3">
                    <div className="flex items-center justify-between">
                      <span className="text-xs font-bold text-slate-700">Daisy AI: {daisyEnabled ? 'ON' : 'STOPPED'}</span>
                      <button type="button" onClick={() => socket.emit('daisy_mode_set', { enabled: !daisyEnabled })} className={`rounded-lg px-4 py-2 text-xs font-bold text-white ${daisyEnabled ? 'bg-red-600' : 'bg-emerald-600'}`}>{daisyEnabled ? 'Stop' : 'Start'}</button>
                    </div>
                    <div className="flex gap-2">
                      <input value={ownerSupportDraft} onChange={(e) => setOwnerSupportDraft(e.target.value)} onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); const text = ownerSupportDraft.trim(); if (!text) return; socket.emit('owner_support_reply', { userId: activeChat.userId, userAccountId: activeChat.userAccountId || activeChat.userId, userName: activeChat.userName || 'User', userPhoto: activeChat.userPhoto || '' , text }, (result: any) => { if (result?.ok) setOwnerSupportDraft(current => current === text ? '' : current); else console.error('Daisy support reply was not delivered:', result?.error || 'No delivery acknowledgement'); }); } }} placeholder="Reply as Zyora Team..." className="min-w-0 flex-1 rounded-xl border border-slate-200 px-3 py-2 text-sm text-slate-900 outline-none focus:border-[#197477]" />
                      <button type="button" disabled={!ownerSupportDraft.trim()} onClick={() => { const text = ownerSupportDraft.trim(); if (!text) return; socket.emit('owner_support_reply', { userId: activeChat.userId, userAccountId: activeChat.userAccountId || activeChat.userId, userName: activeChat.userName || 'User', userPhoto: activeChat.userPhoto || '' , text }, (result: any) => { if (result?.ok) setOwnerSupportDraft(current => current === text ? '' : current); else console.error('Daisy support reply was not delivered:', result?.error || 'No delivery acknowledgement'); }); }} className="rounded-xl bg-[#197477] px-4 py-2 text-xs font-bold text-white disabled:opacity-40">Send</button>
                    </div>
                  </div>
                </div>
              );
            })()}
          </div>
        )}

        {activeTab === 'wallet' && (
          <div className="h-full w-full overflow-y-auto bg-[#f5f6f8] p-4 md:p-6">
            <div className="mx-auto max-w-6xl space-y-6">
              <div>
                <h1 className="text-2xl font-black tracking-tight text-slate-900 md:text-3xl">Master Wallet</h1>
              </div>

              <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                <div className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm">
                  <div className="text-xs font-bold text-slate-500">Seller Wallets credited</div>
                  <div className="mt-2 text-2xl font-black text-slate-900">{new Set(masterWalletHistory.map(item => item.userId)).size.toLocaleString()}</div>
                  <div className="mt-1 text-[11px] text-slate-400">Saved on this Owner Panel device</div>
                </div>
                <div className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm">
                  <div className="text-xs font-bold text-slate-500">Coins distributed</div>
                  <div className="mt-2 text-2xl font-black text-slate-900">{masterWalletHistory.reduce((sum, item) => sum + Number(item.amount || 0), 0).toLocaleString()}</div>
                  <div className="mt-1 text-[11px] text-slate-400">Completed local history total</div>
                </div>
                <div className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm">
                  <div className="text-xs font-bold text-slate-500">Transactions</div>
                  <div className="mt-2 text-2xl font-black text-slate-900">{masterWalletHistory.length.toLocaleString()}</div>
                  <div className="mt-1 text-[11px] text-slate-400">Master wallet history entries</div>
                </div>
              </div>

              <section className="rounded-3xl border border-slate-200/80 bg-white p-5 shadow-sm md:p-6">
                <div className="mb-5">
                  <h2 className="text-lg font-black text-slate-900">Add Seller Wallet Coins</h2>
                  <p className="mt-1 text-xs text-slate-500">Credit coins only to the selected user’s separate Seller Wallet</p>
                </div>
                <label className="mb-2 block text-[11px] font-extrabold uppercase tracking-wider text-slate-500">Search by Zyora ID</label>
                <div className="relative">
                  <Search className="absolute left-3.5 top-3.5 h-4 w-4 text-slate-400" />
                  <input value={masterWalletSearch} onChange={e => { setMasterWalletSearch(e.target.value); setMasterWalletSelectedUser(null); }} placeholder="Enter user ID..." className="w-full rounded-xl border border-slate-200 bg-slate-50 py-3 pl-10 pr-4 text-sm font-semibold text-slate-800 outline-none transition focus:border-[#197477] focus:bg-white focus:ring-4 focus:ring-indigo-500/10" />
                </div>
                {masterWalletSearching && <p className="mt-2 text-xs text-slate-400">Searching users...</p>}
                {masterWalletResults.length > 0 && !masterWalletSelectedUser && (
                  <div className="mt-2 max-h-52 overflow-y-auto rounded-xl border border-slate-200 bg-white shadow-lg">
                    {masterWalletResults.slice(0, 7).map(user => (
                      <button key={user.uid + ':' + user.accountId} type="button" onClick={() => { setMasterWalletSelectedUser(user); setMasterWalletSearch(user.accountId); setMasterWalletResults([]); }} className="flex w-full items-center gap-3 border-b border-slate-100 px-3 py-3 text-left last:border-0 hover:bg-[#197477]/10">
                        <span className="flex h-10 w-10 shrink-0 items-center justify-center overflow-hidden rounded-full bg-slate-100 text-sm font-black text-slate-500">{user.image ? <img src={ownerUserImageUrl(user.image)} alt="" className="h-full w-full object-cover" /> : user.name.slice(0,1).toUpperCase()}</span>
                        <span className="min-w-0 flex-1"><span className="block truncate text-sm font-bold text-slate-800">{user.name}</span><span className="text-xs text-slate-500">ID: {user.accountId}</span></span>
                        <span className="text-xs font-bold text-[#197477]">Select</span>
                      </button>
                    ))}
                  </div>
                )}
                {masterWalletSelectedUser && (
                  <div className="mt-3 flex items-center gap-3 rounded-2xl border border-emerald-200 bg-emerald-50/70 p-3">
                    <span className="flex h-12 w-12 shrink-0 items-center justify-center overflow-hidden rounded-full border-2 border-white bg-white text-base font-black text-emerald-700 shadow-sm">{masterWalletSelectedUser.image ? <img src={ownerUserImageUrl(masterWalletSelectedUser.image)} alt="" className="h-full w-full object-cover" /> : masterWalletSelectedUser.name.slice(0,1).toUpperCase()}</span>
                    <span className="min-w-0 flex-1"><span className="block truncate text-sm font-black text-slate-900">{masterWalletSelectedUser.name}</span><span className="text-xs font-semibold text-slate-600">ID: {masterWalletSelectedUser.accountId}</span></span>
                    <button type="button" onClick={() => { setMasterWalletSelectedUser(null); setMasterWalletSearch(''); }} className="rounded-lg px-2 py-1 text-xs font-bold text-rose-600 hover:bg-rose-50">Change</button>
                  </div>
                )}
                <div className="mt-5">
                  <label className="mb-2 block text-[11px] font-extrabold uppercase tracking-wider text-slate-500">Add To Wallet</label>
                  <select value={masterWalletDestination} onChange={e => setMasterWalletDestination(e.target.value as 'seller' | 'coins')} className="w-full rounded-xl border border-slate-200 bg-slate-50 px-4 py-3.5 text-sm font-bold text-slate-900 outline-none focus:border-[#197477]">
                    <option value="seller">Seller Wallet</option>
                    <option value="coins">Coins Wallet</option>
                  </select>
                  {masterWalletDestination === 'seller' && masterWalletSelectedUser && !masterWalletSelectedUser.isSeller && (
                    <p className="mt-2 text-xs font-bold text-rose-600">This user is not an active Seller. Seller Wallet credit is not allowed.</p>
                  )}
                </div>
                <div className="mt-5">
                  <label className="mb-2 block text-[11px] font-extrabold uppercase tracking-wider text-slate-500">Coins amount</label>
                  <input type="number" min="1" step="1" inputMode="numeric" value={masterWalletAmount} onChange={e => setMasterWalletAmount(e.target.value)} placeholder="Enter coin amount" className="w-full rounded-xl border border-slate-200 bg-slate-50 px-4 py-4 text-lg font-black text-slate-900 outline-none focus:border-[#197477] focus:bg-white focus:ring-4 focus:ring-indigo-500/10" />
                </div>
                <button
                  type="button"
                  disabled={masterWalletTransferring || !masterWalletSelectedUser || (masterWalletDestination === 'seller' && !masterWalletSelectedUser.isSeller) || !Number.isSafeInteger(Number(masterWalletAmount)) || Number(masterWalletAmount) <= 0}
                  onClick={async () => {
                    if (!masterWalletSelectedUser) { alert('Please select a Zyora user first.'); return; }
                    const amount = Number(masterWalletAmount);
                    if (!Number.isSafeInteger(amount) || amount <= 0) { alert('Enter a valid coin amount.'); return; }
                    setMasterWalletTransferring(true);
                    try {
                      const transferId = `master_${Date.now()}_${Math.random().toString(36).slice(2, 10)}`;
                      const response = await fetch(apiUrl('/api/seller/transfer'), {
                        method: 'POST',
                        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
                        body: JSON.stringify({ transferId, recipientAccountId: masterWalletSelectedUser.accountId, amount, masterWallet: true, destinationWallet: masterWalletDestination })
                      });
                      const responseText = await response.text();
                      let data: any;
                      try { data = JSON.parse(responseText); }
                      catch { throw new Error(responseText.trim().startsWith('<') ? 'Zyora server returned an HTML error. Please wait for the backend deployment to finish and retry.' : 'Invalid server response. Please retry.'); }
                      if (!response.ok || !data?.success) throw new Error(data?.error || 'Coin transfer failed');
                      await saveMasterWalletHistory({
                        id: transferId,
                        userId: masterWalletSelectedUser.uid,
                        accountId: masterWalletSelectedUser.accountId,
                        name: masterWalletSelectedUser.name,
                        avatar: masterWalletSelectedUser.image,
                        destinationWallet: masterWalletDestination,
                        amount,
                        timestamp: data.transfer?.completedAt || Date.now()
                      });
                      setMasterWalletHistory(await loadMasterWalletHistory());
                      setMasterWalletAmount('');
                      alert(`Successfully added ${amount.toLocaleString()} coins to ${masterWalletDestination === 'seller' ? 'Seller Wallet' : 'Coins Wallet'}.`);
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
                  <table className="w-full min-w-[760px] border-collapse text-left">
                    <thead>
                      <tr className="border-b border-slate-100 bg-slate-50 text-[10px] font-extrabold uppercase tracking-wider text-slate-500">
                        <th className="px-5 py-3">S.No</th>
                        <th className="px-4 py-3">Avatar</th>
                        <th className="px-4 py-3">Name</th>
                        <th className="px-4 py-3">Zyora ID</th>
                        <th className="px-4 py-3">Wallet</th>
                        <th className="px-4 py-3 text-right">Coins</th>
                        <th className="px-5 py-3 text-right">Date Time</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {masterWalletHistory.length > 0 ? masterWalletHistory.map((item, idx) => (
                        <tr key={item.id} className="transition-colors hover:bg-slate-50">
                          <td className="px-5 py-3 text-xs font-bold text-slate-500">{idx + 1}</td>
                          <td className="px-4 py-3">
                            <div className="flex h-10 w-10 items-center justify-center overflow-hidden rounded-full bg-slate-100 text-sm font-black text-slate-500">
                              {item.avatar ? <img src={item.avatar} alt={item.name || 'User'} className="h-full w-full object-cover" /> : String(item.name || 'U').slice(0,1).toUpperCase()}
                            </div>
                          </td>
                          <td className="px-4 py-3 text-sm font-bold text-slate-800">{item.name || 'User'}</td>
                          <td className="px-4 py-3 text-xs font-bold text-slate-700">{item.accountId || item.userId}</td>
                          <td className="px-4 py-3 text-xs font-bold text-slate-700">{item.destinationWallet === "coins" ? "Coins Wallet" : "Seller Wallet"}</td>
                          <td className="px-4 py-3 text-right text-sm font-black tabular-nums text-emerald-700">+{Number(item.amount || 0).toLocaleString()}</td>
                          <td className="px-5 py-3 text-right text-xs font-semibold text-slate-500">{item.timestamp ? new Date(item.timestamp).toLocaleString([], { month: 'short', day: 'numeric', year: 'numeric', hour: '2-digit', minute: '2-digit' }) : '—'}</td>
                        </tr>
                      )) : (
                        <tr><td colSpan={6} className="px-5 py-14 text-center text-sm font-medium text-slate-400">No transfer history yet</td></tr>
                      )}
                    </tbody>
                  </table>
                </div>
              </section>
            </div>
          </div>
        )}
        {activeTab === 'reports' && (
          <Reports />
        )}

        {activeTab === 'bans' && (
          <div className="h-full w-full overflow-y-auto">
            <OwnerBan />
          </div>
        )}

        {activeTab === 'feedback' && (
          <div className="flex flex-col h-full bg-[#f5f6f8] overflow-hidden">
            <div className="px-6 py-4 border-b border-slate-200 shrink-0">
              <h2 className="text-xl font-black text-slate-800">User Feedback</h2>
            </div>

            <div className="px-6 py-4 border-b border-slate-100 shrink-0">
              <div className="flex flex-wrap items-center gap-2">
                <div className="relative flex-1 min-w-[220px] max-w-2xl">
                  <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-3" />
                  <input
                    type="text"
                    value={feedbackSearchQuery}
                    onChange={(e) => setFeedbackSearchQuery(e.target.value)}
                    placeholder="Search feedback..."
                    className="w-full pl-10 pr-4 py-2.5 bg-slate-50 border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-[#197477] font-medium text-slate-900 placeholder:text-slate-400 caret-slate-900"
                  />
                </div>
                <select
                  value={selectedFeedbackTypeFilter}
                  onChange={(e) => setSelectedFeedbackTypeFilter(e.target.value)}
                  className="px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-lg text-sm font-semibold text-slate-700 outline-none cursor-pointer"
                >
                  <option value="All">All</option>
                  <option value="bug">Bug</option>
                  <option value="account">Account</option>
                  <option value="recharge">Recharge</option>
                  <option value="other">Other</option>
                </select>
                <button
                  onClick={() => { setAppliedFeedbackSearchQuery(feedbackSearchQuery); setAppliedFeedbackTypeFilter(selectedFeedbackTypeFilter); setFeedbackPage(1); }}
                  className="px-5 py-2.5 bg-[#197477] hover:bg-[#17696c] text-white rounded-lg text-sm font-bold transition-colors"
                >Filter</button>
              </div>
            </div>

            <div className="hidden md:flex items-center gap-4 px-6 py-3 text-[11px] font-extrabold text-slate-500 uppercase tracking-wider bg-slate-50 border-b border-slate-100 shrink-0">
              <span className="w-10">S.No</span>
              <span className="w-12">Avatar</span>              <span className="flex-1">Name</span>
              <span className="w-40">ID</span>
              <span className="w-28">Type</span>
              <span className="w-40">Date Time</span>
              <span className="w-24 text-right">Action</span>
            </div>

            <div className="flex-1 overflow-y-auto">
              {paginatedFeedbacks.length === 0 ? (
                <div className="py-16 text-center text-slate-400 text-sm font-medium">
                  <MessageSquare className="w-10 h-10 text-slate-300 mx-auto mb-2" />
                  <p className="font-bold text-slate-700">No user feedback found</p>
                </div>
              ) : (
                paginatedFeedbacks.map((fb, idx) => (
                  <div
                    key={fb.id}
                    className="flex items-center gap-4 px-6 py-3.5 border-b border-slate-100 hover:bg-slate-50 transition-colors"
                  >
                    <div className="w-10 text-xs font-bold text-slate-500">{idx + 1}</div>
                    <div className="w-12 shrink-0">
                      <div className="w-10 h-10 rounded-full bg-gradient-to-r from-indigo-500 to-purple-600 text-white font-bold flex items-center justify-center shadow-sm overflow-hidden border border-indigo-100">
                        {fb.userPhoto ? (
                          <img src={fb.userPhoto} alt={fb.userName} className="w-full h-full object-cover" />
                        ) : (
                          <span className="text-sm">{(fb.userName || 'U').charAt(0).toUpperCase()}</span>
                        )}
                      </div>
                    </div>
                    <div className="flex-1 min-w-0">
                      <div className="font-bold text-sm text-slate-800 truncate">{fb.userName || 'User'}</div>
                    </div>
                    <div className="w-40 shrink-0">
                      <span className="text-xs font-bold text-black truncate block">ID: {fb.userAccountId || fb.userId || 'N/A'}</span>
                    </div>
                    <div className="w-28 shrink-0">
                      <span className={`inline-block px-2.5 py-1 rounded-full text-[10px] font-extrabold uppercase tracking-wide border ${
                        fb.type === 'bug' ? 'bg-red-50 text-red-600 border-red-100' :
                        fb.type === 'account' ? 'bg-orange-50 text-orange-600 border-orange-100' :
                        fb.type === 'recharge' ? 'bg-emerald-50 text-emerald-600 border-emerald-100' :
                        'bg-[#197477]/10 text-[#197477] border-[#197477]/20'
                      }`}>
                        {fb.typeLabel || fb.type || 'Feedback'}
                      </span>
                    </div>
                    <div className="w-40 shrink-0">
                      <span className="text-[11px] text-slate-400 font-medium">
                        {fb.timestamp ? new Date(fb.timestamp).toLocaleString([], { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' }) : ''}
                      </span>
                    </div>
                    <div className="w-24 flex justify-end shrink-0">
                      <button onClick={() => setSelectedFeedback(fb)} className="px-4 py-2 bg-[#197477] hover:bg-[#17696c] text-white rounded-lg text-xs font-bold">Open</button>
                    </div>
                  </div>
                )))}


            </div>

            {filteredFeedbacks.length > 0 && (
              <div className="px-6 py-3 border-t border-slate-100 flex items-center justify-between shrink-0">
                <span className="text-xs text-slate-500 font-medium">Page {feedbackPage} of {feedbackTotalPages} · {filteredFeedbacks.length} feedbacks</span>
                <div className="flex items-center gap-2">
                  <button disabled={feedbackPage <= 1} onClick={() => setFeedbackPage(p => Math.max(1, p - 1))} className="p-2 rounded-lg border border-slate-200 text-slate-600 disabled:opacity-40 disabled:cursor-not-allowed hover:bg-slate-50"><ArrowLeft className="w-4 h-4" /></button>
                  <button disabled={feedbackPage >= feedbackTotalPages} onClick={() => setFeedbackPage(p => Math.min(feedbackTotalPages, p + 1))} className="p-2 rounded-lg border border-slate-200 text-slate-600 disabled:opacity-40 disabled:cursor-not-allowed hover:bg-slate-50"><ArrowRight className="w-4 h-4" /></button>
                </div>
              </div>
            )}

            {selectedFeedback && (
              <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
                <div className="bg-white rounded-3xl p-6 w-full max-w-lg shadow-2xl relative border border-slate-100">
                  <button
                    onClick={() => setSelectedFeedback(null)}
                    className="absolute top-4 right-4 text-slate-400 hover:text-slate-600 p-1 rounded-full hover:bg-slate-100 transition-colors"
                  >
                    <X className="w-5 h-5" />
                  </button>

                  <div className="flex items-center gap-3 mb-5 border-b border-slate-100 pb-4">
                    <div className="w-12 h-12 rounded-full bg-gradient-to-r from-indigo-500 to-purple-600 text-white font-bold flex items-center justify-center text-lg shadow-md overflow-hidden shrink-0">
                      {selectedFeedback.userPhoto ? (
                        <img src={selectedFeedback.userPhoto} alt={selectedFeedback.userName} className="w-full h-full object-cover" />
                      ) : (
                        <span>{(selectedFeedback.userName || 'U').charAt(0).toUpperCase()}</span>
                      )}
                    </div>
                    <div>
                      <h3 className="text-base font-bold text-slate-800">{selectedFeedback.userName || 'User'}</h3>
                      <div className="text-xs font-semibold text-slate-500 mt-0.5">
                        User ID: <strong className="text-black">{selectedFeedback.userAccountId || selectedFeedback.userId}</strong>
                      </div>
                    </div>
                  </div>

                  <div className="space-y-4">
                    <div>
                      <span className="text-[11px] font-bold text-slate-400 uppercase tracking-wider block mb-1">Issue Category</span>
                      <span className={`inline-block px-3 py-1 rounded-lg text-xs font-bold border ${
                        selectedFeedback.type === 'bug' ? 'bg-red-50 text-red-600 border-red-100' :
                        selectedFeedback.type === 'account' ? 'bg-orange-50 text-orange-600 border-orange-100' :
                        selectedFeedback.type === 'recharge' ? 'bg-emerald-50 text-emerald-600 border-emerald-100' :
                        'bg-[#197477]/10 text-[#197477] border-[#197477]/20'
                      }`}>
                        {selectedFeedback.typeLabel || selectedFeedback.type}
                      </span>
                    </div>

                    <div>
                      <span className="text-[11px] font-bold text-slate-400 uppercase tracking-wider block mb-1">Feedback Description</span>
                      <div className="bg-slate-50 p-4 rounded-2xl border border-slate-200 text-xs font-medium text-slate-800 leading-relaxed whitespace-pre-line max-h-60 overflow-y-auto">
                        {selectedFeedback.description}
                      </div>
                    </div>

                    <div className="grid grid-cols-2 gap-3 pt-2">
                      <div className="bg-slate-50 p-3 rounded-xl border border-slate-100">
                        <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wider block mb-0.5">Contact Info</span>
                        <span className="text-xs font-bold text-slate-700 break-all">{selectedFeedback.contactInfo || 'N/A'}</span>
                      </div>
                      <div className="bg-slate-50 p-3 rounded-xl border border-slate-100">
                        <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wider block mb-0.5">Submitted At</span>
                        <span className="text-xs font-bold text-slate-700">
                          {selectedFeedback.timestamp ? new Date(selectedFeedback.timestamp).toLocaleString() : 'N/A'}
                        </span>
                      </div>
                    </div>
                  </div>

                  <div className="mt-6 pt-4 border-t border-slate-100 flex justify-end">
                    <button
                      onClick={() => setSelectedFeedback(null)}
                      className="px-6 py-2.5 text-xs font-bold bg-[#197477] text-white rounded-xl shadow-md hover:bg-[#17696c] transition-colors"
                    >
                      Close Details
                    </button>
                  </div>
                </div>
              </div>
            )}
          </div>
        )}

        {activeTab === 'official_msg' && (
          <div className="flex flex-col h-full bg-slate-50 overflow-y-auto p-6 md:p-8">
            <div className="max-w-3xl mx-auto w-full space-y-6">

              <div>
                <label className="block text-[11px] font-extrabold text-slate-600 uppercase tracking-wider mb-2">
                  Search User ID
                </label>
                <input
                  type="text"
                  value={officialRecipientQuery}
                  onChange={(e) => {
                    setOfficialRecipientQuery(e.target.value);
                    setOfficialRecipient(null);
                  }}
                  placeholder="Enter a user's real Zyora ID..."
                  className="w-full px-4 py-3 bg-white border border-slate-200 rounded-xl text-sm font-medium text-slate-900 placeholder:text-slate-400 focus:outline-none focus:border-[#197477]"
                />
                {officialRecipientLoading && <p className="mt-2 text-xs text-slate-500">Searching users...</p>}
                {!officialRecipientLoading && officialRecipientQuery.trim() && officialRecipientResults.length > 0 && (
                  <div className="mt-2 overflow-hidden rounded-xl border border-slate-200 bg-white">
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
                        <div className="w-10 h-10 rounded-full overflow-hidden bg-slate-100 flex items-center justify-center shrink-0">
                          {user.image ? <img src={ownerUserImageUrl(user.image)} alt={user.name} className="w-full h-full object-cover" /> : <span className="font-bold text-slate-500">{user.name.charAt(0).toUpperCase()}</span>}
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
                {!officialRecipientLoading && officialRecipientQuery.trim() && !officialRecipient && officialRecipientResults.length === 0 && (
                  <p className="mt-2 text-xs text-slate-500">No matching user selected. Search by ID and select the correct account.</p>
                )}
                {officialRecipient && (
                  <div className="mt-2 flex items-center gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-3">
                    <div className="w-10 h-10 rounded-full overflow-hidden bg-white flex items-center justify-center shrink-0">
                      {officialRecipient.image ? <img src={ownerUserImageUrl(officialRecipient.image)} alt={officialRecipient.name} className="w-full h-full object-cover" /> : <span className="font-bold text-slate-500">{officialRecipient.name.charAt(0).toUpperCase()}</span>}
                    </div>
                    <div className="min-w-0">
                      <p className="truncate text-sm font-bold text-slate-800">{officialRecipient.name}</p>
                      <p className="text-xs text-slate-600">Selected ID: {officialRecipient.accountId}</p>
                    </div>
                    <button type="button" onClick={() => { setOfficialRecipient(null); setOfficialRecipientQuery(''); }} className="ml-auto text-xs font-bold text-red-600">Change</button>
                  </div>
                )}
              </div>

              <div>
                <label className="block text-[11px] font-extrabold text-slate-600 uppercase tracking-wider mb-2">
                  Select ID
                </label>
                <select
                  value={officialSender}
                  onChange={(e) => setOfficialSender(e.target.value as any)}
                  className="w-full px-4 py-3 bg-white border border-slate-200 rounded-xl text-sm font-bold text-slate-900 focus:outline-none focus:border-[#197477] cursor-pointer"
                >
                  <option value="hurry_team_official">Zyora Team (ID: hurry_team_official)</option>
                  <option value="hurry_system_official">Zyora System (ID: hurry_system_official)</option>
                </select>
              </div>

              <h2 className="text-2xl font-black text-slate-800">Official msg</h2>

              <div className="bg-white rounded-md border border-slate-200 p-5 space-y-4">
                <textarea
                  rows={3}
                  value={officialText}
                  onChange={(e) => setOfficialText(e.target.value)}
                  placeholder="Type your official message here..."
                  className="w-full p-3 bg-slate-50 border border-slate-200 rounded-md text-sm font-medium focus:outline-none focus:border-[#197477] text-slate-900 placeholder:text-slate-400 caret-slate-900"
                />

                <div>
                  <span className="block text-[11px] font-extrabold text-slate-600 uppercase tracking-wider mb-2">
                    Image
                  </span>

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
                    onClick={() => {
                      if (!officialRecipient) {
                        alert('Please search and select one user ID first.');
                        return;
                      }
                      if (!officialText.trim() && !officialImage) {
                        alert('Please enter text or select an image.');
                        return;
                      }

                      setOfficialSending(true);
                      const senderName = officialSender === 'hurry_team_official' ? 'Zyora Team' : 'Zyora System';
                      const senderPhoto = officialSender === 'hurry_team_official' ? '/logo.png' : '/file_00000000a66881f8aa9e15d2fe2b9a0c.png';
                      const payload = {
                        id: `official_private_${Date.now()}_${Math.random().toString(36).substring(2, 7)}`,
                        senderId: officialSender,
                        senderAccountId: officialSender,
                        senderName,
                        senderPhoto,
                        receiverId: officialRecipient.uid,
                        receiverAccountId: officialRecipient.accountId,
                        receiverName: officialRecipient.name,
                        receiverPhoto: officialRecipient.image || '/default-avatar.png',
                        text: officialText.trim(),
                        type: officialImage ? 'image' : 'message',
                        imageUrl: officialImage || undefined,
                        timestamp: Date.now()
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
                    }}
                    disabled={officialSending || !officialRecipient || (!officialText.trim() && !officialImage)}
                    className="px-6 py-2.5 bg-gradient-to-r from-blue-600 to-indigo-600 text-white text-sm font-extrabold rounded-md shadow-md hover:from-blue-700 hover:to-indigo-700 disabled:opacity-50 transition-all flex items-center gap-2 cursor-pointer"
                  >
                    <Send className="w-4 h-4" />
                    <span>{officialSending ? 'Sending...' : 'Send'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      if (!officialText.trim() && !officialImage) {
                        alert('Please enter text or select an image.');
                        return;
                      }
                      if (!window.confirm('Broadcast this message to all registered Zyora users?')) return;
                      setOfficialSending(true);
                      socket.timeout(600000).emit('send_official_message', {
                        id: `official_broadcast_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
                        senderId: officialSender,
                        text: officialText.trim(),
                        type: officialImage ? 'image' : 'message',
                        imageUrl: officialImage || undefined,
                        timestamp: Date.now()
                      }, (timeoutError: any, result: any) => {
                        setOfficialSending(false);
                        if (timeoutError || !result?.ok) {
                          alert(result?.error || 'Broadcast delivery was not confirmed. Please retry.');
                          return;
                        }
                        setOfficialSuccess(`Broadcast delivered to ${result.deliveredCount} active users (${result.liveCount || 0} live, ${result.queuedCount || 0} queued).`);
                        setOfficialText('');
                        setOfficialImage('');
                        if (officialFileInputRef.current) officialFileInputRef.current.value = '';
                        setTimeout(() => setOfficialSuccess(''), 4000);
                      });
                    }}
                    disabled={officialSending || (!officialText.trim() && !officialImage)}
                    className="px-6 py-2.5 bg-[#197477] text-white text-sm font-extrabold rounded-md shadow-md disabled:opacity-50 transition-all flex items-center gap-2 cursor-pointer"
                  >
                    <Send className="w-4 h-4" />
                    <span>{officialSending ? 'Sending...' : 'Broadcast to all users'}</span>
                  </button>
                </div>

                {officialSuccess && (
                  <div className="text-xs font-bold text-emerald-600 text-right">{officialSuccess}</div>
                )}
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
                        {item.timestamp ? new Date(item.timestamp).toLocaleString([], { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' }) : ''}
                      </span>
                    </div>
                  ))}
                  {officialHistory.length === 0 && (
                    <div className="py-8 text-center text-slate-400 text-xs font-medium">
                      No messages sent yet.
                    </div>
                  )}
                </div>
              </div>

            </div>
          </div>
        )}

    </>
  );
}
