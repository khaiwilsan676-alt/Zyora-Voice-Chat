'use client';

import React, { useState, useEffect, useRef } from 'react';
import { MoreVertical, X, ChevronDown, ChevronLeft, ChevronRight, ArrowRight, Search, Star, Sparkles, Gamepad2, Timer, Send, ImageIcon, Megaphone, CheckCircle2, MessageSquare, Bot, ArrowLeft, User, Key, Lock, Camera, ShieldAlert, Eye, EyeOff } from 'lucide-react';
import { auth } from '@/src/lib/firebase';
import { onAuthStateChanged } from 'firebase/auth';
import { socket } from '@/src/lib/socket';
import { ROOM_API_BASE, ownerUserImageValue, ownerUserImageUrl, loadAllFeedbacksFromIndexedDB, saveFeedbackToIndexedDB, loadAllSupportChatsFromIndexedDB, saveSupportChatToIndexedDB, OWNER_PRIVATE_CHAT_DB, OWNER_PRIVATE_CHAT_STORE, openOwnerPrivateChatDB, loadOwnerPrivateMessagesFromIndexedDB, saveOwnerPrivateMessagesToIndexedDB, LUCKY_BAG_DB, LUCKY_BAG_STORE, openLuckyBagDB, loadLuckyBagHistory, saveLuckyBagHistory, MASTER_WALLET_DB, MASTER_WALLET_STORE, openMasterWalletDB, loadMasterWalletHistory, saveMasterWalletHistory, INVITE_BIND_DB, openInviteBindDB, saveInviteBindIds, loadInviteBindIds, OWNER_SHARED_DB_STORES, readOwnerSharedStore, writeOwnerSharedStore, publishOwnerSharedRecord, UserRecord, fallbackUsers, AVAILABLE_TAGS, ALL_STORE_THEMES, ALL_GIFTS, FRUIT_DETAILS, WILD_DETAILS, OwnerCustomRoomThemes } from "@/components/owner/ownerShared";

import Reports from '@/components/Reports';
import OwnerAddedTabs from '@/components/owner/OwnerAddedTabs';
import Dashboard from '@/components/owner/Dashboard';
import OwnerBan from '@/components/ownerban';
import ManageRooms from '@/components/owner/ManageRooms';
import ManageUsers from '@/components/owner/ManageUsers';
import SellerCenterUsers from '@/components/owner/SellerCenterUsers';
import OwnerAssetsPanel from '@/components/owner/OwnerAssetsPanel';
import SpecialIdsPanel from '@/components/owner/SpecialIdsPanel';
import { apiUrl } from "@/src/lib/api";

// SIDEBAR ACCORDION COMPONENT
// ==============================================================
const SidebarCategory = ({ icon, title, items, activeItem, setActiveItem, setIsSidebarOpen }: any) => {
  const hasActiveChild = items.some((item: any) => item.id === activeItem);
  const [isExpanded, setIsExpanded] = useState(hasActiveChild);

  return (
    <div className="mb-2">
      <div
        onClick={() => setIsExpanded(!isExpanded)}
        className="flex items-center gap-3 px-6 py-2 text-[14px] font-bold text-white hover:bg-white/5 cursor-pointer transition-colors"
      >
        <span className="text-[16px] drop-shadow-md">{icon}</span>
        <span>{title}</span>
        <ChevronDown className={`w-4 h-4 ml-auto opacity-70 transition-transform duration-200 ${isExpanded ? 'rotate-180' : ''}`} />
      </div>

      {isExpanded && (
        <div className="flex flex-col mt-1">
          {items.map((item: any) => (
            <button
              key={item.id}
              onClick={() => {
                setActiveItem(item.id);
              }}
              className={`flex items-center gap-3 px-6 py-2.5 pl-[52px] text-[13px] font-bold transition-colors w-full text-left
                ${activeItem === item.id
                  ? 'text-white bg-[#197477]/25 border-l-[3px] border-[#42b8ae]'
                  : 'text-gray-300 hover:text-white hover:bg-white/5 border-l-[3px] border-transparent'}
              `}
            >
              <span className="text-[14px] drop-shadow-sm">{item.icon}</span>
              {item.label}
            </button>
          ))}
        </div>
      )}
    </div>
  );
};

// Existing owner-management APIs still use their legacy owner-key contract.
// This key does not authenticate the Owner Panel or authorize private-message monitoring.
const LEGACY_OWNER_API_KEY = '18 July 2026';

// ==============================================================
// LOGIN FORM COMPONENT
// ==============================================================
const LoginForm = ({ onLoginSuccess }: { onLoginSuccess: (token: string) => void }) => {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [language, setLanguage] = useState('English');

  const translations: Record<string, { language: string; email: string; password: string; login: string; loggingIn: string; invalid: string; failed: string }> = {
    English: { language: 'Language', email: 'Email', password: 'Password', login: 'Login', loggingIn: 'Logging in...', invalid: 'Invalid email or password.', failed: 'Login failed. Please try again.' },
    Hindi: { language: 'भाषा', email: 'ईमेल', password: 'पासवर्ड', login: 'लॉगिन', loggingIn: 'लॉगिन हो रहा है...', invalid: 'ईमेल या पासवर्ड गलत है।', failed: 'लॉगिन विफल। दोबारा कोशिश करें।' },
    Bengali: { language: 'ভাষা', email: 'ইমেইল', password: 'পাসওয়ার্ড', login: 'লগইন', loggingIn: 'লগইন হচ্ছে...', invalid: 'ভুল ইমেইল বা পাসওয়ার্ড।', failed: 'লগইন ব্যর্থ হয়েছে। আবার চেষ্টা করুন।' },
    Urdu: { language: 'زبان', email: 'ای میل', password: 'پاس ورڈ', login: 'لاگ اِن', loggingIn: 'لاگ اِن ہو رہا ہے...', invalid: 'ای میل یا پاس ورڈ غلط ہے۔', failed: 'لاگ اِن ناکام۔ دوبارہ کوشش کریں۔' },
    Arabic: { language: 'اللغة', email: 'البريد الإلكتروني', password: 'كلمة المرور', login: 'تسجيل الدخول', loggingIn: 'جارٍ تسجيل الدخول...', invalid: 'البريد الإلكتروني أو كلمة المرور غير صحيحة.', failed: 'فشل تسجيل الدخول. حاول مرة أخرى.' },
    Spanish: { language: 'Idioma', email: 'Correo electrónico', password: 'Contraseña', login: 'Iniciar sesión', loggingIn: 'Iniciando sesión...', invalid: 'Correo o contraseña incorrectos.', failed: 'No se pudo iniciar sesión. Inténtalo de nuevo.' },
    French: { language: 'Langue', email: 'E-mail', password: 'Mot de passe', login: 'Connexion', loggingIn: 'Connexion...', invalid: 'E-mail ou mot de passe incorrect.', failed: 'Échec de connexion. Réessayez.' },
    Portuguese: { language: 'Idioma', email: 'E-mail', password: 'Senha', login: 'Entrar', loggingIn: 'Entrando...', invalid: 'E-mail ou senha inválidos.', failed: 'Falha no login. Tente novamente.' },
    Indonesian: { language: 'Bahasa', email: 'Email', password: 'Kata sandi', login: 'Masuk', loggingIn: 'Sedang masuk...', invalid: 'Email atau kata sandi salah.', failed: 'Gagal masuk. Silakan coba lagi.' },
    Turkish: { language: 'Dil', email: 'E-posta', password: 'Şifre', login: 'Giriş yap', loggingIn: 'Giriş yapılıyor...', invalid: 'E-posta veya şifre hatalı.', failed: 'Giriş başarısız. Tekrar deneyin.' },
    Russian: { language: 'Язык', email: 'Электронная почта', password: 'Пароль', login: 'Войти', loggingIn: 'Вход...', invalid: 'Неверная почта или пароль.', failed: 'Не удалось войти. Попробуйте ещё раз.' },
    Chinese: { language: '语言', email: '电子邮箱', password: '密码', login: '登录', loggingIn: '正在登录...', invalid: '邮箱或密码错误。', failed: '登录失败，请重试。' },
    Japanese: { language: '言語', email: 'メールアドレス', password: 'パスワード', login: 'ログイン', loggingIn: 'ログイン中...', invalid: 'メールアドレスまたはパスワードが違います。', failed: 'ログインに失敗しました。もう一度お試しください。' },
    Korean: { language: '언어', email: '이메일', password: '비밀번호', login: '로그인', loggingIn: '로그인 중...', invalid: '이메일 또는 비밀번호가 올바르지 않습니다.', failed: '로그인에 실패했습니다. 다시 시도하세요.' }
  };
  const t = translations[language] || translations.English;
  const isRtl = language === 'Urdu' || language === 'Arabic';

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (loading) return;
    setLoading(true);
    setError('');
    try {
      const response = await fetch(apiUrl('/api/owner/login'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        cache: 'no-store',
        body: JSON.stringify({ email: email.trim(), password })
      });
      const result = await response.json().catch(() => ({}));
      if (!response.ok || !result?.token) {
        throw new Error(result?.error || t.invalid);
      }
      onLoginSuccess(String(result.token));
    } catch (err: any) {
      setError(err?.message || t.failed);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div dir={isRtl ? 'rtl' : 'ltr'} className="min-h-screen w-full flex items-center justify-center bg-[#f4f6fb] p-4 relative">
      <div className="absolute top-3 right-3 flex flex-col items-start gap-1">
        <label htmlFor="owner-login-language" className="text-[9px] text-slate-500">{t.language}</label>
        <select
          id="owner-login-language"
          value={language}
          onChange={(e) => setLanguage(e.target.value)}
          className="h-7 min-w-[112px] px-2 bg-white border border-[#9bbfc0] rounded text-[10px] text-slate-600 outline-none"
        >
          <option value="English">English</option>
          <option value="Hindi">हिन्दी</option>
          <option value="Bengali">বাংলা</option>
          <option value="Urdu">اردو</option>
          <option value="Arabic">العربية</option>
          <option value="Spanish">Español</option>
          <option value="French">Français</option>
          <option value="Portuguese">Português</option>
          <option value="Indonesian">Bahasa Indonesia</option>
          <option value="Turkish">Türkçe</option>
          <option value="Russian">Русский</option>
          <option value="Chinese">中文</option>
          <option value="Japanese">日本語</option>
          <option value="Korean">한국어</option>
        </select>
      </div>
      <div className="w-full max-w-[290px] bg-white rounded-md border border-slate-200 shadow-sm p-4">
        <h1 className="text-[16px] font-semibold text-slate-800 mb-3">Zyora App</h1>
        <form onSubmit={handleSubmit} className="space-y-3">
          <div>
            <label className="block text-[10px] font-medium text-slate-600 mb-1">{t.email}</label>
            <input
              type="email"
              autoComplete="username"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder={t.email}
              className="w-full h-7 px-2 bg-white border border-slate-200 rounded text-[12px] text-slate-900 placeholder:text-slate-400 focus:outline-none focus:border-[#197477]"
            />
          </div>
          <div>
            <label className="block text-[10px] font-medium text-slate-600 mb-1">{t.password}</label>
            <input
              type="password"
              autoComplete="current-password"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder={t.password}
              className="w-full h-7 px-2 bg-white border border-slate-200 rounded text-[12px] text-slate-900 placeholder:text-slate-400 focus:outline-none focus:border-[#197477]"
            />
          </div>
          {error && <div className="text-[10px] font-medium text-red-600">{error}</div>}
          <button
            type="submit"
            disabled={loading}
            className="w-full h-7 bg-[#197477] hover:bg-[#17696c] disabled:opacity-70 text-white text-[11px] font-semibold rounded"
          >
            {loading ? t.loggingIn : t.login}
          </button>
        </form>
      </div>
    </div>
  );
};

// ==============================================================
// MAIN PAGE
// ==============================================================


export default function StaffPanel() {
  const [isLoggedIn, setIsLoggedIn] = useState(false);
  const [authChecked, setAuthChecked] = useState(false);
  const [ownerSessionToken, setOwnerSessionToken] = useState('');

  useEffect(() => {
    let active = true;
    const verifySavedSession = async () => {
      const saved = typeof window !== 'undefined' ? localStorage.getItem('zyora_owner_panel_session_v2') : null;
      if (!saved) {
        if (active) setAuthChecked(true);
        return;
      }
      try {
        const response = await fetch(apiUrl('/api/owner/verify'), {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
          cache: 'no-store',
          body: JSON.stringify({ token: saved })
        });
        if (!response.ok) throw new Error('Owner session expired');
        if (active) {
          setOwnerSessionToken(saved);
          setIsLoggedIn(true);
        }
      } catch (error) {
        // Keep the saved token on transient network/server failures. Only clear
        // it when the server explicitly confirms that the token is invalid.
        if (error instanceof Error && error.message === 'Owner session expired') {
          localStorage.removeItem('zyora_owner_panel_session_v2');
        }
      } finally {
        if (active) setAuthChecked(true);
      }
    };
    void verifySavedSession();
    return () => { active = false; };
  }, []);

  const handleLoginSuccess = (token: string) => {
    localStorage.setItem('zyora_owner_panel_session_v2', token);
    setOwnerSessionToken(token);
    setIsLoggedIn(true);
  };

  const ownerTabProps = { activeTab, appStaffPageCount, appliedFeedbackSearchQuery, appliedFeedbackTypeFilter, appliedSupportSearchQuery, appliedSupportStatusFilter, authChecked, compressImage, daisyEnabled, editedUserImage, editedUserName, enlargedThemeImage, feedbackPage, feedbackPageSize, feedbackSearchQuery, feedbackTotalPages, feedbacks, filteredAppStaff, filteredFeedbacks, filteredGifts, filteredPrivateMessages, filteredSupportChats, filteredThemes, filteredUsers, gameRoundResults, giftSearchQuery, giftTabFilter, handleAssignTags, handleLoginSuccess, handleSearchQueryChange, inviteBindRows, isLoggedIn, isSidebarOpen, isTagModalOpen, isUserProfileEditOpen, loadingPrivateMessages, loadingUsers, luckyBagHistory, masterWalletAmount, masterWalletDestination, masterWalletHistory, masterWalletResults, masterWalletSearch, masterWalletSearching, masterWalletSelectedUser, masterWalletTransferring, officialFileInputRef, officialHistory, officialImage, officialRecipient, officialRecipientLoading, officialRecipientQuery, officialRecipientResults, officialSender, officialSending, officialSuccess, officialText, openTagModal, ownerSessionToken, ownerSupportDraft, paginatedAppStaff, paginatedFeedbacks, paginatedSupportChats, paginatedUsers, privateChatEndRef, privateConversations, privateMessageSearchQuery, privateMessages, searchQuery, selectedFeedback, selectedFeedbackTypeFilter, selectedManageUser, selectedPair, selectedPrivateMessages, selectedRoleFilter, selectedSupportUserId, selectedTagUserData, selectedTags, selectedUserStatusFilter, setActiveTab, setAppliedFeedbackSearchQuery, setAppliedFeedbackTypeFilter, setAppliedSupportSearchQuery, setAppliedSupportStatusFilter, setAuthChecked, setDaisyEnabled, setEditedUserImage, setEditedUserName, setEnlargedThemeImage, setFeedbackPage, setFeedbackSearchQuery, setFeedbacks, setFilteredPrivateMessages, setGameRoundResults, setGiftSearchQuery, setGiftTabFilter, setInviteBindRows, setIsLoggedIn, setIsSidebarOpen, setIsTagModalOpen, setIsUserProfileEditOpen, setLoadingPrivateMessages, setLoadingUsers, setLuckyBagHistory, setMasterWalletAmount, setMasterWalletDestination, setMasterWalletHistory, setMasterWalletResults, setMasterWalletSearch, setMasterWalletSearching, setMasterWalletSelectedUser, setMasterWalletTransferring, setOfficialHistory, setOfficialImage, setOfficialRecipient, setOfficialRecipientLoading, setOfficialRecipientQuery, setOfficialRecipientResults, setOfficialSender, setOfficialSending, setOfficialSuccess, setOfficialText, setOwnerSessionToken, setOwnerSupportDraft, setPrivateMessageSearchQuery, setPrivateMessages, setSearchQuery, setSelectedFeedback, setSelectedFeedbackTypeFilter, setSelectedManageUser, setSelectedPair, setSelectedRoleFilter, setSelectedSupportUserId, setSelectedTagUserData, setSelectedTags, setSelectedUserStatusFilter, setSupportChatPage, setSupportChats, setSupportFilterOpen, setSupportSearchQuery, setSupportStatusFilter, setTagSuccess, setThemeSearchQuery, setUsers, setUsersPage, staffTagKeys, supportChatEndRef, supportChatPage, supportChatPageSize, supportChatTotalPages, supportChats, supportFilterOpen, supportSearchQuery, supportStatusFilter, tagSuccess, themeSearchQuery, toggleTag, users, usersPage, usersPageCount, usersPageSize };
  const [activeTab, setActiveTab] = useState('dashboard');
  useEffect(() => {
    if (!isLoggedIn || !ownerSessionToken || !['game_wild_party', 'game_dragon_battle'].includes(activeTab)) return;
    let active = true;
    let refreshTimer: ReturnType<typeof setInterval> | null = null;
    const authenticateAndRequest = () => {
      socket.emit('owner_panel_authenticate', { token: ownerSessionToken }, (result: any) => {
        if (!active || !result?.ok) return;
        socket.emit('owner_game_round_results_request');
        // Keep the live winner preview in sync even if the initial Socket.IO
        // broadcast was missed while the owner tab was reconnecting.
        if (refreshTimer === null) {
          refreshTimer = setInterval(() => {
            if (active && socket.connected) socket.emit('owner_game_round_results_request');
          }, 2000);
        }
      });
    };
    const handleResult = (result: any) => {
      if (!active || !result?.game || !['wildparty', 'dragonbattle'].includes(result.game)) return;
      setGameRoundResults(prev => ({ ...prev, [result.game]: result }));
    };
    socket.on('owner_game_round_result', handleResult);
    socket.on('connect', authenticateAndRequest);
    if (!socket.connected) socket.connect();
    else authenticateAndRequest();
    return () => {
      active = false;
      if (refreshTimer !== null) clearInterval(refreshTimer);
      socket.off('owner_game_round_result', handleResult);
      socket.off('connect', authenticateAndRequest);
    };
  }, [activeTab, isLoggedIn, ownerSessionToken]);


  const [inviteBindRows, setInviteBindRows] = useState<any[]>([]);
  useEffect(() => {
    if (activeTab !== 'events' || !isLoggedIn) return;
    let active = true;
    loadInviteBindIds().then(rows => { if (active) setInviteBindRows(rows); }).catch(console.error);
    const handleBind = async (row: any) => {
      if (!row?.id || !row?.inviterId) return;
      await saveInviteBindIds([row]).catch(console.error);
      if (active) setInviteBindRows(rows => [row, ...rows.filter(item => item.id !== row.id)]);
    };
    socket.on('owner_bind_user_id', handleBind);
    socket.timeout(15000).emit('owner_invites_request', async (error: any, result: any) => {
      if (error || !Array.isArray(result?.binds)) return;
      await saveInviteBindIds(result.binds).catch(console.error);
      if (active) setInviteBindRows(result.binds.sort((a: any,b: any) => Number(b.timestamp)-Number(a.timestamp)));
    });
    return () => { active = false; socket.off('owner_bind_user_id', handleBind); };
  }, [activeTab, isLoggedIn]);
  const [isSidebarOpen, setIsSidebarOpen] = useState(true);

  const [users, setUsers] = useState<UserRecord[]>([]);
  const [loadingUsers, setLoadingUsers] = useState(true);
  const [searchQuery, setSearchQuery] = useState('');
  const [usersPage, setUsersPage] = useState(1);
  const [selectedRoleFilter, setSelectedRoleFilter] = useState('All Roles');
  const [selectedUserStatusFilter, setSelectedUserStatusFilter] = useState<'All' | 'Online' | 'Offline' | 'Banned'>('All');

  const [giftTabFilter, setGiftTabFilter] = useState<'All' | 'Hot' | 'Lucky'>('All');
  const [giftSearchQuery, setGiftSearchQuery] = useState('');

  const [themeSearchQuery, setThemeSearchQuery] = useState('');
  const [enlargedThemeImage, setEnlargedThemeImage] = useState<string | null>(null);

  const [gameRoundResults, setGameRoundResults] = useState<Record<string, any>>({});

  const [isTagModalOpen, setIsTagModalOpen] = useState(false);
  const [selectedTagUserData, setSelectedTagUserData] = useState<UserRecord | null>(null);
  const [selectedManageUser, setSelectedManageUser] = useState<any | null>(null);
  const [isUserProfileEditOpen, setIsUserProfileEditOpen] = useState(false);
  const [editedUserName, setEditedUserName] = useState('');
  const [editedUserImage, setEditedUserImage] = useState('');
  const [selectedTags, setSelectedTags] = useState<string[]>([]);
  const [tagSuccess, setTagSuccess] = useState('');

  const [feedbacks, setFeedbacks] = useState<any[]>([]);
  const [selectedFeedback, setSelectedFeedback] = useState<any | null>(null);
  const [feedbackSearchQuery, setFeedbackSearchQuery] = useState('');
  const [selectedFeedbackTypeFilter, setSelectedFeedbackTypeFilter] = useState('All');
  const [appliedFeedbackSearchQuery, setAppliedFeedbackSearchQuery] = useState('');
  const [appliedFeedbackTypeFilter, setAppliedFeedbackTypeFilter] = useState('All');
  const [feedbackPage, setFeedbackPage] = useState(1);

  const [supportChats, setSupportChats] = useState<any[]>([]);
  const [daisyEnabled, setDaisyEnabled] = useState(true);
  const [ownerSupportDraft, setOwnerSupportDraft] = useState('');

  const [privateMessages, setPrivateMessages] = useState<any[]>([]);
  const [filteredPrivateMessages, setFilteredPrivateMessages] = useState<any[]>([]);
  const [privateMessageSearchQuery, setPrivateMessageSearchQuery] = useState('');
  const [loadingPrivateMessages, setLoadingPrivateMessages] = useState(false);

  const [selectedSupportUserId, setSelectedSupportUserId] = useState<string | null>(null);
  const [supportSearchQuery, setSupportSearchQuery] = useState('');
  const [appliedSupportSearchQuery, setAppliedSupportSearchQuery] = useState('');
  const [supportStatusFilter, setSupportStatusFilter] = useState('All');
  const [appliedSupportStatusFilter, setAppliedSupportStatusFilter] = useState('All');
  const [supportFilterOpen, setSupportFilterOpen] = useState(false);
  const [supportChatPage, setSupportChatPage] = useState(1);

  const [selectedPair, setSelectedPair] = useState<any | null>(null);

  const supportChatEndRef = useRef<HTMLDivElement>(null);
  const privateChatEndRef = useRef<HTMLDivElement>(null);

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

  const [officialSender, setOfficialSender] = useState<'hurry_team_official' | 'hurry_system_official'>('hurry_system_official');
  const [officialRecipientQuery, setOfficialRecipientQuery] = useState('');
  const [officialRecipientResults, setOfficialRecipientResults] = useState<any[]>([]);
  const [officialRecipient, setOfficialRecipient] = useState<any | null>(null);
  const [officialRecipientLoading, setOfficialRecipientLoading] = useState(false);
  const [officialText, setOfficialText] = useState('');
  const [officialImage, setOfficialImage] = useState('');
  const [officialSending, setOfficialSending] = useState(false);
  const [officialSuccess, setOfficialSuccess] = useState('');
  const [officialHistory, setOfficialHistory] = useState<any[]>([]);
  const [masterWalletHistory, setMasterWalletHistory] = useState<any[]>([]);
  const [luckyBagHistory, setLuckyBagHistory] = useState<any[]>([]);
  const [masterWalletSearch, setMasterWalletSearch] = useState('');
  const [masterWalletResults, setMasterWalletResults] = useState<any[]>([]);
  const [masterWalletSelectedUser, setMasterWalletSelectedUser] = useState<any | null>(null);
  const [masterWalletSearching, setMasterWalletSearching] = useState(false);
  const [masterWalletAmount, setMasterWalletAmount] = useState('');
  const [masterWalletDestination, setMasterWalletDestination] = useState<'seller' | 'coins'>('seller');
  const [masterWalletTransferring, setMasterWalletTransferring] = useState(false);

  const officialFileInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    let active = true;
    if (activeTab === 'wallet') {
      loadMasterWalletHistory().then(async rows => {
        if (!active) return;
        setMasterWalletHistory(rows);
        // Older transferHistory rows may predate avatar capture. Resolve missing
        // DPs from the canonical user profile endpoint and persist the result
        // back into the same Owner Panel IndexedDB history.
        const missingAvatarRows = rows.filter(item => !String(item.avatar || '').trim() && String(item.accountId || item.userId || '').trim());
        const uniqueIds = [...new Set(missingAvatarRows.map(item => String(item.accountId || item.userId).trim()))];
        const profiles = new Map<string, string>();
        await Promise.all(uniqueIds.map(async accountId => {
          try {
            const response = await fetch(apiUrl('/api/users?accountId=' + encodeURIComponent(accountId)), {
              cache: 'no-store',
              headers: { Accept: 'application/json' }
            });
            if (!response.ok) return;
            const data = await response.json();
            const user = (Array.isArray(data?.users) ? data.users : data?.user ? [data.user] : [])[0];
            const avatar = ownerUserImageUrl(user?.image || user?.dp || user?.photo || user?.photoURL || user?.photoUrl || user?.avatar || user?.avatarUrl || user?.profileImage || user?.profileImageUrl || user?.profile_image || user?.imageUrl || user?.picture || '');
            if (avatar && avatar !== '/default-avatar.png') profiles.set(accountId, avatar);
          } catch (error) {
            console.warn('Master wallet avatar refresh failed for', accountId, error);
          }
        }));
        if (!active || profiles.size === 0) return;
        const refreshed = await Promise.all(rows.map(async item => {
          const accountId = String(item.accountId || item.userId || '').trim();
          const avatar = String(item.avatar || '').trim() || profiles.get(accountId) || '';
          if (avatar && avatar !== item.avatar) {
            const updated = { ...item, avatar };
            await saveMasterWalletHistory(updated);
            return updated;
          }
          return item;
        }));
        if (active) setMasterWalletHistory(refreshed);
      }).catch(error => console.error('Master wallet history load failed:', error));
    }
    return () => { active = false; };
  }, [activeTab]);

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
        const response = await fetch(apiUrl('/api/users?q=' + encodeURIComponent(term)), { cache: 'no-store', headers: { Accept: 'application/json' } });
        const data = await response.json();
        if (!response.ok) throw new Error(data?.error || 'User search failed');
        const rows = Array.isArray(data?.users) ? data.users : data?.user ? [data.user] : [];
        if (active) setMasterWalletResults(rows.map((user: any) => ({
          uid: String(user.uid || user.id || user.appLongId || user._id || ''),
          accountId: String(user.accountId || user.accountNumber || user.displayAccountNumber || user.displayUserNumber || user.id || user.uid || ''),
          name: String(user.name || user.displayName || user.userName || 'User'),
          image: String(user.image || user.dp || user.avatar || user.photoURL || user.photoUrl || user.profileImage || user.picture || ''),
          isSeller: Boolean(user.coinSellerTag || user.coinSeller || user.sellerTag)
        })).filter((user: any) => user.uid && user.accountId));
      } catch (error) {
        if (active) { setMasterWalletResults([]); console.error('Master wallet user search failed:', error); }
      } finally {
        if (active) setMasterWalletSearching(false);
      }
    }, 250);
    return () => { active = false; window.clearTimeout(timer); };
  }, [masterWalletSearch, masterWalletSelectedUser]);

  useEffect(() => {
    let active = true;
    const term = officialRecipientQuery.trim();
    if (!term) {
      setOfficialRecipientResults([]);
      setOfficialRecipientLoading(false);
      return;
    }
    setOfficialRecipientLoading(true);
    const searchUsers = async () => {
      try {
        const response = await fetch(apiUrl('/api/users?q=' + encodeURIComponent(term)), {
          cache: 'no-store',
          headers: { Accept: 'application/json' }
        });
        const data = await response.json();
        if (!response.ok) throw new Error(data?.error || 'User search failed');
        const rows = Array.isArray(data?.users) ? data.users : data?.user ? [data.user] : [];
        if (active) setOfficialRecipientResults(rows.map((user: any) => ({
          uid: String(user.uid || user.id || user.appLongId || user._id || ''),
          accountId: String(user.accountId || user.accountNumber || user.displayAccountNumber || user.displayUserNumber || user.id || user.uid || ''),
          name: String(user.name || user.displayName || user.userName || 'User'),
          image: String(user.image || user.dp || user.avatar || user.photoURL || user.photoUrl || user.profileImage || user.picture || '')
        })).filter((user: any) => user.uid && user.accountId));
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
    return () => { active = false; };
  }, [officialRecipientQuery]);


  useEffect(() => {
    let isMounted = true;

    const initData = async () => {
      const localFeedbacks = await loadAllFeedbacksFromIndexedDB();
      if (isMounted && localFeedbacks.length > 0) {
        setFeedbacks(localFeedbacks.sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0)));
      }

      const localChats = await loadAllSupportChatsFromIndexedDB();
      if (isMounted && localChats.length > 0) {
        setSupportChats(localChats.sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0)));
      }
    };

    initData();

    if (typeof window !== 'undefined') {
      if (!socket.connected) {
        socket.connect();
      }

      const mergeFeedbackRecord = (current: any, incoming: any) => ({
        ...(current || {}),
        ...(incoming || {}),
        id: String(incoming?.id || current?.id || ""),
        // Keep locally applied Owner status when a stale server snapshot has no
        // status update; preserve all submission fields from the latest record.
        status: incoming?.status || current?.status || "pending",
        timestamp: Math.max(Number(current?.timestamp || 0), Number(incoming?.timestamp || 0)),
      });

      const handleFeedbackHistoryResponse = (data: any) => {
        if (!isMounted || !Array.isArray(data?.feedbacks)) return;
        setFeedbacks(prev => {
          const map = new Map<string, any>();
          prev.forEach(item => map.set(String(item.id), item));
          data.feedbacks.forEach((item: any) => {
            if (!item?.id) return;
            const id = String(item.id);
            const merged = mergeFeedbackRecord(map.get(id), item);
            map.set(id, merged);
            void saveFeedbackToIndexedDB(merged);
          });
          return Array.from(map.values()).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0));
        });
      };

      const handleUserFeedback = (data: any) => {
        if (!isMounted || !data?.id) return;
        setFeedbacks(prev => {
          const map = new Map<string, any>();
          prev.forEach(item => map.set(String(item.id), item));
          const id = String(data.id);
          const merged = mergeFeedbackRecord(map.get(id), data);
          map.set(id, merged);
          void saveFeedbackToIndexedDB(merged);
          return Array.from(map.values()).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0));
        });
      };

      const mergeSupportChatSnapshot = (current: any, incoming: any) => {
        const currentTime = Number(current?.timestamp || 0);
        const incomingTime = Number(incoming?.timestamp || 0);
        // Ignore delayed/out-of-order snapshots so an older history response
        // cannot replace a newer live conversation already shown in this panel.
        const latest = incomingTime >= currentTime ? incoming : current;
        return {
          ...(current || {}),
          ...(latest || {}),
          userId: String(incoming?.userId || current?.userId || ""),
          messages: Array.isArray(latest?.messages)
            ? latest.messages
            : (Array.isArray(current?.messages) ? current.messages : []),
          status: incoming?.status || current?.status || "Open",
          timestamp: Math.max(currentTime, incomingTime)
        };
      };

      const handleHistoryResponse = (data: any) => {
        if (!isMounted || !Array.isArray(data?.chats)) return;
        setSupportChats(prev => {
          const map = new Map<string, any>();
          prev.forEach(item => map.set(String(item.userId), item));
          data.chats.forEach((item: any) => {
            if (!item?.userId) return;
            const userId = String(item.userId);
            const merged = mergeSupportChatSnapshot(map.get(userId), item);
            map.set(userId, merged);
            void saveSupportChatToIndexedDB(merged);
          });
          return Array.from(map.values()).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0));
        });
      };

      const handleAiSupportMessage = (data: any) => {
        if (!isMounted || !data?.userId || !Array.isArray(data.messages)) return;
        setSupportChats(prev => {
          const map = new Map<string, any>();
          prev.forEach(item => map.set(String(item.userId), item));
          const userId = String(data.userId);
          const merged = mergeSupportChatSnapshot(map.get(userId), data);
          map.set(userId, merged);
          void saveSupportChatToIndexedDB(merged);
          return Array.from(map.values()).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0));
        });
      };

      socket.on("user_feedback_history_response", handleFeedbackHistoryResponse);
      socket.on("user_feedback", handleUserFeedback);
      socket.on("ai_support_history_response", handleHistoryResponse);
      socket.on("ai_support_message", handleAiSupportMessage);
      const handleDaisyMode = (data: any) => { if (typeof data?.enabled === "boolean") setDaisyEnabled(data.enabled); };
      socket.on("daisy_mode", handleDaisyMode);
      const handleUserReport = (data: any) => {
        if (!isMounted || !data?.id || typeof window === "undefined" || !window.indexedDB) return;
        const report = { ...data, status: data.status || "Open" };
        const request = window.indexedDB.open("ZyoraReportsDB", 1);
        request.onupgradeneeded = () => {
          const db = request.result;
          if (!db.objectStoreNames.contains("userReports")) {
            db.createObjectStore("userReports", { keyPath: "id" });
          }
        };
        request.onsuccess = () => {
          const db = request.result;
          const transaction = db.transaction("userReports", "readwrite");
          transaction.objectStore("userReports").put(report);
          transaction.oncomplete = () => db.close();
          transaction.onerror = () => db.close();
          transaction.onabort = () => db.close();
        };
        request.onerror = () => console.error("Owner report IndexedDB open failed:", request.error);
      };

      const handleUserReportHistory = (data: any) => {
        if (!isMounted || !Array.isArray(data?.reports)) return;
        data.reports.forEach((report: any) => handleUserReport(report));
      };

      socket.on("user_report", handleUserReport);
      socket.on("user_report_history_response", handleUserReportHistory);

      const handleOfficialHistoryResponse = (data: any) => {
        if (!isMounted || !Array.isArray(data?.messages)) return;
        setOfficialHistory(data.messages.sort((a: any, b: any) => (b.timestamp || 0) - (a.timestamp || 0)));
      };

      const handleOfficialBroadcast = (data: any) => {
        if (!isMounted || !data?.id) return;
        setOfficialHistory(prev => {
          if (prev.some(m => m.id === data.id)) return prev;
          return [data, ...prev].sort((a: any, b: any) => (b.timestamp || 0) - (a.timestamp || 0));
        });
      };

      const handleLuckyBagTransaction = (data: any) => {
        if (!isMounted || !data?.id || !data?.userId || !data?.type) return;
        const record = { ...data, id: String(data.id), createdAt: Number(data.createdAt || Date.now()) };
        void saveLuckyBagHistory(record).then(async () => {
          const rows = await loadLuckyBagHistory();
          if (isMounted) setLuckyBagHistory(rows);
        }).catch(error => console.error("Owner Lucky Bag IndexedDB save failed:", error));
      };
      const handleLuckyBagHistory = (data: any) => {
        if (!isMounted || !Array.isArray(data?.transactions)) return;
        data.transactions.forEach((record: any) => handleLuckyBagTransaction(record));
      };
      socket.on("lucky_bag_transaction", handleLuckyBagTransaction);
      socket.on("lucky_bag_history_response", handleLuckyBagHistory);
      socket.on("official_message_history_response", handleOfficialHistoryResponse);
      socket.on("official_broadcast_message", handleOfficialBroadcast);

      // Register all response listeners before requesting snapshots. Socket.IO may
      // deliver a fast history response immediately; emitting first loses that response.
      const requestOwnerHistories = () => {
        socket.emit("user_feedback_history_request");
        socket.emit("ai_support_history_request");
        socket.emit("user_report_history_request");
        socket.emit("official_message_history_request");
        socket.emit("lucky_bag_history_request");
      };
      // Keep the Owner Panel synchronized after both initial connection and mobile-network reconnects.
      socket.on("connect", requestOwnerHistories);
      if (socket.connected) requestOwnerHistories();

      return () => {
        isMounted = false;
        socket.off("connect", requestOwnerHistories);
        socket.off("user_feedback_history_response", handleFeedbackHistoryResponse);
        socket.off("user_feedback", handleUserFeedback);
        socket.off("ai_support_history_response", handleHistoryResponse);
        socket.off("ai_support_message", handleAiSupportMessage);
        socket.off("daisy_mode", handleDaisyMode);
        socket.off("user_report", handleUserReport);
        socket.off("user_report_history_response", handleUserReportHistory);
        socket.off("lucky_bag_transaction", handleLuckyBagTransaction);
        socket.off("lucky_bag_history_response", handleLuckyBagHistory);
        socket.off("official_message_history_response", handleOfficialHistoryResponse);
        socket.off("official_broadcast_message", handleOfficialBroadcast);
      };
    }
  }, []);

  useEffect(() => {
    if (selectedSupportUserId) {
      supportChatEndRef.current?.scrollIntoView({ behavior: 'smooth' });
    }
  }, [supportChats, selectedSupportUserId]);

  useEffect(() => {
    if (selectedPair) {
      privateChatEndRef.current?.scrollIntoView({ behavior: 'smooth' });
    }
  }, [privateMessages, selectedPair]);

  useEffect(() => {
    if (!isLoggedIn || !ownerSessionToken) return;
    let active = true;
    let knownKeys = new Set<string>();
    let serverVersions = new Map<string, number>();
    const authenticateAndLoad = () => {
      socket.emit("owner_panel_authenticate", { token: ownerSessionToken }, (authResult: any) => {
        if (!active || !authResult?.ok) return;
        socket.emit("owner_shared_snapshot_request");
      });
    };
    const handleSharedRecords = async (payload: any) => {
      if (!active || !Array.isArray(payload?.records)) return;
      const grouped = new Map<string, any[]>();
      payload.records.forEach((entry: any) => {
        if (!entry?.store || !entry?.record) return;
        const list = grouped.get(String(entry.store)) || [];
        const sharedRecord = { ...entry.record, updatedAt: Number(entry.updatedAt || entry.record.updatedAt || 0) };
        list.push(sharedRecord);
        grouped.set(String(entry.store), list);
        const config = OWNER_SHARED_DB_STORES.find(item => item.store === String(entry.store));
        const keyField = config?.key || "id";
        if (entry.record[keyField] != null) {
          const key = String(entry.store) + ":" + String(entry.record[keyField]);
          knownKeys.add(key);
          serverVersions.set(key, Number(entry.updatedAt || entry.record.updatedAt || entry.record.timestamp || entry.record.createdAt || 0));
        }
      });
      for (const config of OWNER_SHARED_DB_STORES) {
        const rows = grouped.get(config.store) || [];
        if (rows.length) await writeOwnerSharedStore(config, rows);
      }
      const feedbackRows = grouped.get("userFeedbacks") || [];
      if (feedbackRows.length) setFeedbacks(prev => {
        const map = new Map<string, any>(prev.map(row => [String(row.id), row]));
        feedbackRows.forEach(row => map.set(String(row.id), { ...map.get(String(row.id)), ...row }));
        return Array.from(map.values()).sort((x, y) => Number(y.timestamp || 0) - Number(x.timestamp || 0));
      });
      const supportRows = grouped.get("supportChats") || [];
      if (supportRows.length) setSupportChats(prev => {
        const map = new Map<string, any>(prev.map(row => [String(row.userId), row]));
        supportRows.forEach(row => {
          const id = String(row.userId);
          const old = map.get(id);
          if (!old || Number(row.timestamp || 0) >= Number(old.timestamp || 0)) map.set(id, { ...old, ...row });
        });
        return Array.from(map.values()).sort((x, y) => Number(y.timestamp || 0) - Number(x.timestamp || 0));
      });
      const privateRows = grouped.get("privateMessages") || [];
      if (privateRows.length) setPrivateMessages(prev => {
        const map = new Map<string, any>();
        [...prev, ...privateRows].forEach(row => { const id = String(row.id || row.senderId + "_" + row.timestamp); map.set(id, { ...row, id }); });
        return Array.from(map.values()).sort((x, y) => Number(x.timestamp || 0) - Number(y.timestamp || 0));
      });
      const luckyRows = grouped.get("transactions") || [];
      if (luckyRows.length) setLuckyBagHistory(prev => {
        const map = new Map<string, any>(prev.map(row => [String(row.id), row]));
        luckyRows.forEach(row => map.set(String(row.id), { ...map.get(String(row.id)), ...row }));
        return Array.from(map.values()).sort((x, y) => Number(y.createdAt || 0) - Number(x.createdAt || 0));
      });
      const walletRows = grouped.get("transferHistory") || [];
      if (walletRows.length) setMasterWalletHistory(prev => {
        const map = new Map<string, any>(prev.map(row => [String(row.id), row]));
        walletRows.forEach(row => map.set(String(row.id), { ...map.get(String(row.id)), ...row }));
        return Array.from(map.values()).sort((x, y) => Number(y.timestamp || 0) - Number(x.timestamp || 0));
      });
      const inviteRows = grouped.get("bindUserIds") || [];
      if (inviteRows.length) setInviteBindRows(prev => {
        const map = new Map<string, any>(prev.map(row => [String(row.id), row]));
        inviteRows.forEach(row => map.set(String(row.id), { ...map.get(String(row.id)), ...row }));
        return Array.from(map.values()).sort((x, y) => Number(y.timestamp || 0) - Number(x.timestamp || 0));
      });
      // Migrate local-only rows only after the complete server snapshot arrives.
      // Live deltas must never be mistaken for a full snapshot.
      if (payload.snapshot === true && !payload.error) {
        const missing: any[] = [];
        for (const config of OWNER_SHARED_DB_STORES) {
          const rows = await readOwnerSharedStore(config);
          rows.forEach(record => {
            const key = String(config.store) + ":" + String(record?.[config.key]);
            const localVersion = Number(record?.updatedAt || record?.timestamp || record?.createdAt || 0);
            if (record?.[config.key] != null && (!knownKeys.has(key) || localVersion > Number(serverVersions.get(key) || 0))) {
              missing.push({ store: config.store, record, updatedAt: Number(record.updatedAt || record.timestamp || record.createdAt || Date.now()) });
              knownKeys.add(key);
            }
          });
        }
        for (let offset = 0; offset < missing.length; offset += 100) {
          socket.emit("owner_shared_records_upsert", { records: missing.slice(offset, offset + 100) });
        }
      }
    };
    socket.on("owner_shared_records", handleSharedRecords);
    socket.on("connect", authenticateAndLoad);
    if (socket.connected) authenticateAndLoad();
    else socket.connect();
    return () => {
      active = false;
      socket.off("owner_shared_records", handleSharedRecords);
      socket.off("connect", authenticateAndLoad);
    };
  }, [isLoggedIn, ownerSessionToken]);

  useEffect(() => {
    if (!isLoggedIn || !ownerSessionToken) return;
    let isMounted = true;
    const logoutExpiredOwner = () => {
      localStorage.removeItem('zyora_owner_panel_session_v2');
      setOwnerSessionToken('');
      setIsLoggedIn(false);
    };
    const mergePrivateMessages = (incoming: any[]) => {
      if (!isMounted || !Array.isArray(incoming) || !incoming.length) return;
      setPrivateMessages((current) => {
        const byId = new Map<string, any>();
        [...current, ...incoming].forEach((message) => {
          if (!message) return;
          const id = String(message.id || `${message.senderId || ''}_${message.timestamp || 0}`);
          byId.set(id, { ...message, id });
        });
        return Array.from(byId.values()).sort((a, b) => Number(a.timestamp || 0) - Number(b.timestamp || 0));
      });
      void saveOwnerPrivateMessagesToIndexedDB(incoming).catch((error) =>
        console.error("Owner private chat IndexedDB save failed:", error)
      );
    };
    const loadPrivateMessages = async () => {
      try {
        setLoadingPrivateMessages(true);
        const saved = await loadOwnerPrivateMessagesFromIndexedDB();
        if (isMounted && saved.length) {
          setPrivateMessages(saved.sort((a, b) => Number(a.timestamp || 0) - Number(b.timestamp || 0)));
        }
      } catch (error) {
        console.error("Owner private chat IndexedDB load failed:", error);
      } finally {
        if (isMounted) setLoadingPrivateMessages(false);
      }
    };
    const handlePrivateMessage = (message: any) => {
      if (!isMounted || !message) return;
      mergePrivateMessages([message]);
    };
    const handlePrivateMessageHistory = (data: any) => {
      if (!isMounted) return;
      if (data?.error === 'owner_access_required') {
        logoutExpiredOwner();
        return;
      }
      if (Array.isArray(data?.messages)) mergePrivateMessages(data.messages);
    };
    const requestPrivateMessageHistory = () => {
      socket.emit('owner_panel_authenticate', { token: ownerSessionToken }, (result: any) => {
        if (!isMounted) return;
        if (!result?.ok) {
          logoutExpiredOwner();
          return;
        }
        socket.emit('owner_private_message_history_request');
      });
    };
    const handleSocketConnect = () => requestPrivateMessageHistory();

    socket.on('private_message_monitor', handlePrivateMessage);
    socket.on('owner_private_message_history_response', handlePrivateMessageHistory);
    socket.on('connect', handleSocketConnect);
    void loadPrivateMessages();
    if (socket.connected) requestPrivateMessageHistory();
    if (!socket.connected) socket.connect();

    return () => {
      isMounted = false;
      socket.off('private_message_monitor', handlePrivateMessage);
      socket.off('owner_private_message_history_response', handlePrivateMessageHistory);
      socket.off('connect', handleSocketConnect);
    };
  }, [isLoggedIn, ownerSessionToken]);

  useEffect(() => {
    if (!privateMessageSearchQuery.trim()) {
      setFilteredPrivateMessages(privateMessages);
      return;
    }

    const query = privateMessageSearchQuery.toLowerCase();
    const filtered = privateMessages.filter((msg) => {
      return (
        (msg.text && msg.text.toLowerCase().includes(query)) ||
        (msg.senderId && msg.senderId.toLowerCase().includes(query)) ||
        (msg.receiverId && msg.receiverId.toLowerCase().includes(query)) ||
        (msg.senderName && msg.senderName.toLowerCase().includes(query))
      );
    });

    setFilteredPrivateMessages(filtered);
  }, [privateMessages, privateMessageSearchQuery]);

  useEffect(() => {
    let isMounted = true;

    const parseOwnerUsersXml = (xmlText: string): any[] => {
      const document = new DOMParser().parseFromString(xmlText, 'application/xml');
      if (document.querySelector('parsererror')) throw new Error('Invalid Owner users XML');
      const readField = (field: Element): any => {
        const type = field.getAttribute('type') || 'string';
        if (type === 'null') return null;
        if (type === 'array') return Array.from(field.children).map(readField);
        if (type === 'object') return Object.fromEntries(Array.from(field.children).map(child => [child.getAttribute('name') || '', readField(child)]));
        const value = field.textContent || '';
        if (type === 'boolean') return value === 'true';
        if (type === 'number') return Number(value || 0);
        return value;
      };
      return Array.from(document.querySelectorAll('response > users > user')).map(user =>
        Object.fromEntries(Array.from(user.children).map(field => [field.getAttribute('name') || '', readField(field)]))
      );
    };

    const loadRealUsers = async () => {
      try {
        setLoadingUsers(true);
        let fetchedList: UserRecord[] = [];
        let rawUsers: any[] = [];
        let createdRoomAccountIds = new Set<string>();

        try {
          // MongoDB is the sole source of user membership. Always fetch a fresh
          // snapshot so a deleted record cannot survive in an in-memory cache.
          const response = await fetch(`${ROOM_API_BASE}/api/owner/users.xml`, {
            method: 'GET',
            cache: 'no-store',
            headers: { Accept: 'application/xml', 'Cache-Control': 'no-cache' }
          });
          if (!response.ok) throw new Error(`Owner XML users API failed: ${response.status}`);
          rawUsers = parseOwnerUsersXml(await response.text());
          fetchedList = rawUsers.map((u: any, index: number) => ({
            id: String(u._id || u.id || u.uid || index + 1),
            name: String(u.name || u.displayName || u.userName || 'User'),
            username: String(u.username || u.userName || `@${String(u.name || 'user').toLowerCase().replace(/\\s+/g, '')}`),
            hurryId: String(u.accountId || u.accountNumber || u.displayAccountNumber || u.displayUserNumber || u["Account ID"] || u["Account Number"] || u.hurryId || u.zyoraId || u.publicUserId || u.id || u.uid || u.appLongId || u._id || '—'),
            email: String(u.email || u.gmail || u.emailPhone || u.emailAddress || '—'),
            role: String(u.role || 'NORMAL'),
            image: ownerUserImageUrl(ownerUserImageValue(u)),
            longId: String(u.longId || u.longID || u.userLongId || u.accountId || u.accountNumber || u.displayAccountNumber || u.publicUserId || u.hurryId || '—'),
            appLongId: String(u.firebaseUid || u.firebaseUID || u.uid || '—'),
            vipId: String(u.vipId || u.vipID || u.vipUserId || u.vipAccountId || ''),
            vipIdDays: Number(u.vipIdDays || 0),
            vipIdExpiresAt: Number(u.vipIdExpiresAt || 0),
            vipIdBadge: Boolean(u.vipIdBadge),
            ownerImageTag: String(u.ownerImageTag || ''),
            ownerImageTagExpiresAt: Number(u.ownerImageTagExpiresAt || 0),
            officialHeadTag: Boolean(u.officialHeadTag), officialHeadTagExpiresAt: Number(u.officialHeadTagExpiresAt || 0),
            officialTag: Boolean(u.officialTag), officialTagExpiresAt: Number(u.officialTagExpiresAt || 0),
            adminTag: Boolean(u.adminTag), adminTagExpiresAt: Number(u.adminTagExpiresAt || 0),
            serviceTag: Boolean(u.serviceTag), serviceTagExpiresAt: Number(u.serviceTagExpiresAt || 0),
            hostTag: Boolean(u.hostTag), hostTagExpiresAt: Number(u.hostTagExpiresAt || 0),
            coinSellerTag: Boolean(u.coinSellerTag), coinSellerTagExpiresAt: Number(u.coinSellerTagExpiresAt || 0),
            sellerTag: Boolean(u.sellerTag), coinSeller: Boolean(u.coinSeller), csTag: Boolean(u.csTag),
            familyRewardTagImage: String(u.familyRewardTagImage || ''), familyRewardTag: Boolean(u.familyRewardTag),
            vipTag: Boolean(u.vipTag), vipTagExpiresAt: Number(u.vipTagExpiresAt || 0),
            premiumTag: Boolean(u.premiumTag), premiumTagExpiresAt: Number(u.premiumTagExpiresAt || 0),
            uid: String(u.uid || u.firebaseUid || u.firebaseUID || u.userId || ''),
            appShortId: String(u.appShortId || u.appShortID || u.shortId || u.shortID || u.id || '—'),
            country: String(u.country || u.countryName || u.profile?.country || u.userData?.country || '—'),
            accountStatus: String(u.accountStatus || u.status || (u.isDeleted ? 'Delete' : u.isActive === false ? 'Delete' : 'Using')),
            isOnline: Boolean(u.isOnline || u.online || u.onlineStatus || u.roomId || u.currentRoomId),
            isBanned: Boolean(u.isBanned || u.isBlocked || /banned|blocked/i.test(String(u.accountStatus || u.status || ''))),
            deviceName: String(u.deviceName || u.deviceModel || u.lastDeviceName || u.userDevice || u.device?.name || u.lastDevice?.name || u.deviceInfo?.model || '—'),
            ipAddress: String(u.ipAddress || u.lastIpAddress || u.lastIP || u.ip || u.lastLoginIp || u.lastLogin?.ip || '—'),
            coins: Number(u.coins ?? u.coin ?? u.walletCoins ?? u.balance ?? u.wallet?.coins ?? u.wallet?.coin ?? 0),
            diamonds: Number(u.diamonds ?? u.diamond ?? u.walletDiamonds ?? u.wallet?.diamonds ?? u.wallet?.diamond ?? 0),
            roomsCreated: [u.accountId, u.accountNumber, u.uid, u.firebaseUid, u.userId, u._id, u.id].filter(Boolean).some((value: any) => createdRoomAccountIds.has(String(value))) ? 1 : 0
          }));
        } catch (err) {
          console.warn('Socket.IO owner users load failed; trying HTTP users API:', err);
        }

        try {
          const roomsResponse = await fetch('https://zyora-server-emo9.onrender.com/api/rooms', { method: 'GET', cache: 'no-store', headers: { Accept: 'application/json' } });
          if (roomsResponse.ok) {
            const roomsData = await roomsResponse.json();
            const roomList = Array.isArray(roomsData?.rooms) ? roomsData.rooms : [];
            createdRoomAccountIds = new Set(roomList.flatMap((room: any) =>
              [room.accountId, room.id, room.roomId, room.ownerUid, room.ownerId, room.userId]
                .filter(Boolean).map((value: any) => String(value))
            ));
          }
        } catch (roomLoadError) {
          console.warn('Manage Users room ownership lookup failed:', roomLoadError);
        }

        // Always recover through the REST endpoint when Socket.IO timed out,
        // returned an error, or returned an empty snapshot.
        if (!rawUsers.length) {
          const response = await fetch(`${ROOM_API_BASE}/api/owner/users.xml`, {
            method: 'GET',
            cache: 'no-store',
            headers: { Accept: 'application/xml' }
          });
          if (!response.ok) throw new Error(`Owner XML users API failed: ${response.status}`);
          rawUsers = parseOwnerUsersXml(await response.text());
        }
        if (rawUsers.length) {
          fetchedList = rawUsers.map((u: any, index: number) => ({
            id: String(u._id || u.id || u.uid || index + 1),
            name: String(u.name || u.displayName || u.userName || 'User'),
            username: String(u.username || u.userName || `@${String(u.name || 'user').toLowerCase().replace(/\\s+/g, '')}`),
            hurryId: String(u.accountId || u.accountNumber || u.displayAccountNumber || u.displayUserNumber || u["Account ID"] || u["Account Number"] || u.hurryId || u.zyoraId || u.publicUserId || u.id || u.uid || u.appLongId || u._id || '—'),
            email: String(u.email || u.gmail || u.emailPhone || u.emailAddress || '—'),
            role: String(u.role || 'NORMAL'),
            image: ownerUserImageUrl(ownerUserImageValue(u)),
            longId: String(u.longId || u.longID || u.userLongId || u.accountId || u.accountNumber || u.displayAccountNumber || u.publicUserId || u.hurryId || '—'),
            appLongId: String(u.appLongId || u.appLongID || u.uid || u.userId || u._id || '—'),
            vipId: String(u.vipId || u.vipID || u.vipUserId || u.vipAccountId || ''),
            vipIdDays: Number(u.vipIdDays || 0),
            vipIdExpiresAt: Number(u.vipIdExpiresAt || 0),
            vipIdBadge: Boolean(u.vipIdBadge),
            ownerImageTag: String(u.ownerImageTag || ''),
            ownerImageTagExpiresAt: Number(u.ownerImageTagExpiresAt || 0),
            officialHeadTag: Boolean(u.officialHeadTag), officialHeadTagExpiresAt: Number(u.officialHeadTagExpiresAt || 0),
            officialTag: Boolean(u.officialTag), officialTagExpiresAt: Number(u.officialTagExpiresAt || 0),
            adminTag: Boolean(u.adminTag), adminTagExpiresAt: Number(u.adminTagExpiresAt || 0),
            serviceTag: Boolean(u.serviceTag), serviceTagExpiresAt: Number(u.serviceTagExpiresAt || 0),
            hostTag: Boolean(u.hostTag || u.isHost), isHost: Boolean(u.isHost || u.hostTag),
            coinSellerTag: Boolean(u.coinSellerTag || u.coinSeller || u.sellerTag),
            coinSeller: Boolean(u.coinSeller), sellerTag: Boolean(u.sellerTag),
            csTag: Boolean(u.csTag),
            familyRewardTag: Boolean(u.familyRewardTag),
            familyRewardTagImage: String(u.familyRewardTagImage || ''),
            vipTag: Boolean(u.vipTag), vipTagExpiresAt: Number(u.vipTagExpiresAt || 0),
            premiumTag: Boolean(u.premiumTag), premiumTagExpiresAt: Number(u.premiumTagExpiresAt || 0),
            uid: String(u.uid || u.firebaseUid || u.firebaseUID || u.userId || ''),
            appShortId: String(u.appShortId || u.appShortID || u.shortId || u.shortID || u.id || '—'),
            country: String(u.country || u.countryName || u.profile?.country || u.userData?.country || '—'),
            accountStatus: String(u.accountStatus || u.status || (u.isDeleted ? 'Delete' : u.isActive === false ? 'Delete' : 'Using')),
            isOnline: Boolean(u.isOnline || u.online || u.onlineStatus || u.roomId || u.currentRoomId),
            isBanned: Boolean(u.isBanned || u.isBlocked || /banned|blocked/i.test(String(u.accountStatus || u.status || ''))),
            deviceName: String(u.deviceName || u.deviceModel || u.lastDeviceName || u.device?.name || u.lastDevice?.name || '—'),
            ipAddress: String(u.ipAddress || u.lastIpAddress || u.lastIP || u.ip || u.lastLoginIp || '—'),
            coins: Number(u.coins ?? u.coin ?? u.walletCoins ?? u.balance ?? u.wallet?.coins ?? u.wallet?.coin ?? 0),
            diamonds: Number(u.diamonds ?? u.diamond ?? u.walletDiamonds ?? u.wallet?.diamonds ?? u.wallet?.diamond ?? 0),
            roomsCreated: [u.accountId, u.accountNumber, u.uid, u.firebaseUid, u.userId, u._id, u.id].filter(Boolean).some((value: any) => createdRoomAccountIds.has(String(value))) ? 1 : 0
          }));
        }

        let currentUserEmail = '';
        let currentUserId = '';
        let currentUserName = '';
        let currentUserPhoto = '';

        if (auth?.currentUser) {
          currentUserEmail = auth.currentUser.email || '';
          currentUserId = auth.currentUser.uid;
          currentUserName = auth.currentUser.displayName || '';
          currentUserPhoto = auth.currentUser.photoURL || '';
        }

        if (typeof window !== 'undefined') {
          const storedEmail = localStorage.getItem('userEmail');
          if (storedEmail && !currentUserEmail) currentUserEmail = storedEmail;

          const localUserData = localStorage.getItem('userData') || localStorage.getItem('user');
          if (localUserData) {
            try {
              const parsed = JSON.parse(localUserData);
              if (parsed.email && !currentUserEmail) currentUserEmail = parsed.email;
              if (parsed.gmail && !currentUserEmail) currentUserEmail = parsed.gmail;
              if (parsed.name && !currentUserName) currentUserName = parsed.name;
              if (parsed.image && !currentUserPhoto) currentUserPhoto = parsed.image;
              if (parsed.accountId || parsed.uid) currentUserId = String(parsed.accountId || parsed.uid);
            } catch (e) {}
          }
        }

        // The Owner panel uses its own staff login, so Firebase auth may be empty.
        // Resolve the actual app user from the persisted session and always hydrate
        // that account's profile into Manage Users (including avatar/name/account ID).
        let currentAccountId = '';
        let currentUserUsername = '';
        if (typeof window !== 'undefined') {
          const localUserData = localStorage.getItem('userData') || localStorage.getItem('user');
          if (localUserData) {
            try {
              const parsed = JSON.parse(localUserData);
              currentAccountId = String(parsed.accountId || parsed.accountNumber || parsed.displayAccountNumber || parsed.zyoraId || parsed.hurryId || parsed.publicUserId || '');
              currentUserId = String(parsed.uid || parsed.userId || currentUserId || '');
              currentUserName = String(parsed.name || parsed.displayName || parsed.userName || currentUserName || '');
              currentUserUsername = String(parsed.username || parsed.userName || '');
              currentUserPhoto = ownerUserImageUrl(parsed.image || parsed.dp || parsed.photoURL || parsed.photoUrl || parsed.avatar || parsed.avatarUrl || parsed.profileImage || currentUserPhoto || '');
              if (parsed.email || parsed.gmail) currentUserEmail = String(parsed.email || parsed.gmail);
            } catch (e) {}
          }
        }

        const identityMatches = (u: UserRecord) =>
          (!!currentAccountId && u.hurryId === currentAccountId) ||
          (!!currentUserId && (u.id === currentUserId || u.hurryId === currentUserId)) ||
          (!!currentUserEmail && u.email.toLowerCase() === currentUserEmail.toLowerCase());

        const matchedIndex = fetchedList.findIndex(identityMatches);
        const sessionRecord: UserRecord = {
          id: currentUserId || currentAccountId || currentUserEmail || 'current-session-user',
          name: currentUserName || 'User',
          username: currentUserUsername || (currentUserName ? `@${currentUserName.toLowerCase().replace(/\\s+/g, '')}` : ''),
          hurryId: currentAccountId || currentUserId || '—',
          email: currentUserEmail || '—',
          role: 'NORMAL',
          image: currentUserPhoto
        };

        if (matchedIndex >= 0) {
          const existing = fetchedList[matchedIndex];
          fetchedList[matchedIndex] = {
            ...existing,
            name: (!existing.name || existing.name === 'User') && sessionRecord.name !== 'User' ? sessionRecord.name : existing.name,
            username: existing.username || sessionRecord.username,
            hurryId: (!existing.hurryId || existing.hurryId === '—') ? sessionRecord.hurryId : existing.hurryId,
            email: (!existing.email || existing.email === '—' || existing.email.endsWith('@hurry.app') || existing.email === 'user@gmail.com') ? sessionRecord.email : existing.email,
            image: existing.image || sessionRecord.image
          };
        }

        if (isMounted) {
          // Render users progressively in small batches so the table becomes
          // visible immediately instead of waiting for the complete list.
          setUsers([]);
          if (fetchedList.length) {
            const firstBatch = fetchedList.slice(0, 2);
            setUsers(firstBatch);
            setLoadingUsers(false);
            for (let offset = 2; offset < fetchedList.length; offset += 2) {
              await new Promise(resolve => window.setTimeout(resolve, 120));
              if (!isMounted) return;
              const nextBatch = fetchedList.slice(offset, offset + 2);
              setUsers(prev => [...prev, ...nextBatch]);
            }
          }
        }
      } catch (error) {
        console.error('Error loading users:', error);
        if (isMounted) {
          // Never keep previously rendered users when the canonical source fails.
          setUsers([]);
        }
      } finally {
        if (isMounted) {
          setLoadingUsers(false);
        }
      }
    };

    loadRealUsers();

    const handleOwnerUsersChanged = () => {
      if (isMounted) void loadRealUsers();
    };
    socket.on('owner_users_changed', handleOwnerUsersChanged);

    const unsubscribe = onAuthStateChanged(auth, (authUser) => {
      if (authUser?.email) {
        setUsers(prev => prev.map(u => {
          if (u.id === authUser.uid || u.hurryId === authUser.uid) {
            return { ...u, email: authUser.email || u.email };
          }
          return u;
        }));
      }
    });

    return () => {
      isMounted = false;
      socket.off('owner_users_changed', handleOwnerUsersChanged);
      unsubscribe();
    };
  }, []);

  const openTagModal = (user: UserRecord) => {
    setSelectedTagUserData(user);
    setIsTagModalOpen(true);
    setTagSuccess('');
    setSelectedTags([]);
  };

  const handleAssignTags = () => {
    setTagSuccess('Tags updated successfully!');
    setTimeout(() => setIsTagModalOpen(false), 1500);
  };

  const toggleTag = (tagId: string) => {
    setSelectedTags(prev =>
      prev.includes(tagId) ? prev.filter(t => t !== tagId) : [...prev, tagId]
    );
  };

  const handleSearchQueryChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const val = e.target.value;
    setSearchQuery(val);
    setUsersPage(1);

    // Search only the current MongoDB-backed list; do not merge remote matches
    // into state, which could resurrect accounts deleted from MongoDB.
  };

  const filteredUsers = users.filter(u => {
    const q = searchQuery.trim().toLowerCase();
    const userData = u as any;
    const matchesSearch = !q ||
      u.name.toLowerCase().includes(q) ||
      u.username.toLowerCase().includes(q) ||
      u.email.toLowerCase().includes(q) ||
      u.hurryId.toLowerCase().includes(q);
    const matchesRole = selectedRoleFilter === 'All Roles' ||
      u.role.toUpperCase() === selectedRoleFilter.toUpperCase();
    const isBanned = Boolean(userData.isBanned || userData.isBlocked || /banned|blocked/i.test(String(userData.accountStatus || userData.state || '')));
    const isOnline = Boolean(userData.isOnline || userData.online || userData.onlineStatus || userData.roomId || userData.currentRoomId);
    const matchesStatus = selectedUserStatusFilter === 'All' ||
      (selectedUserStatusFilter === 'Banned' && isBanned) ||
      (selectedUserStatusFilter === 'Online' && !isBanned && isOnline) ||
      (selectedUserStatusFilter === 'Offline' && !isBanned && !isOnline);
    return matchesSearch && matchesRole && matchesStatus;
  }).sort((a, b) => a.name.localeCompare(b.name, undefined, { sensitivity: 'base' }));
  const staffTagKeys = ['officialHeadTag', 'officialTag', 'adminTag', 'serviceTag', 'csTag', 'hostTag', 'coinSellerTag', 'coinSeller', 'sellerTag', 'csTag', 'isHost', 'vipTag', 'premiumTag', 'ownerImageTag', 'familyRewardTag', 'familyRewardTagImage'];
  const filteredAppStaff = users.filter((u: any) => staffTagKeys.some(key => Boolean(u[key])) && (!searchQuery.trim() || [u.name, u.hurryId, u.id, u.accountId, u.appShortId].some(value => String(value || '').toLowerCase().includes(searchQuery.trim().toLowerCase()))));
  const appStaffPageCount = Math.max(1, Math.ceil(filteredAppStaff.length / 20));
  const paginatedAppStaff = filteredAppStaff.slice((usersPage - 1) * 20, usersPage * 20);

  const usersPageSize = 20;
  const usersPageCount = Math.max(1, Math.ceil(filteredUsers.length / usersPageSize));
  const paginatedUsers = filteredUsers.slice((usersPage - 1) * usersPageSize, usersPage * usersPageSize);

  const filteredGifts = ALL_GIFTS.filter(g => {
    const typeOk = giftTabFilter === 'All' || g.type === giftTabFilter;
    const searchOk = !giftSearchQuery.trim() || g.name.toLowerCase().includes(giftSearchQuery.toLowerCase());
    return typeOk && searchOk;
  });

  const filteredThemes = ALL_STORE_THEMES.filter(t =>
    !themeSearchQuery.trim() || t.name.toLowerCase().includes(themeSearchQuery.toLowerCase())
  );

  const filteredFeedbacks = feedbacks.filter((fb) => {
    const q = appliedFeedbackSearchQuery.trim().toLowerCase();
    const matchesSearch = !q ||
      (fb.userName || '').toLowerCase().includes(q) ||
      (fb.userAccountId || '').toLowerCase().includes(q) ||
      (fb.userId || '').toLowerCase().includes(q) ||
      (fb.contactInfo || '').toLowerCase().includes(q) ||
      (fb.description || '').toLowerCase().includes(q) ||
      (fb.typeLabel || '').toLowerCase().includes(q);
    const matchesType = appliedFeedbackTypeFilter === 'All' || fb.type === appliedFeedbackTypeFilter;
    return matchesSearch && matchesType;
  });
  const feedbackPageSize = 20;
  const feedbackTotalPages = Math.max(1, Math.ceil(filteredFeedbacks.length / feedbackPageSize));
  const paginatedFeedbacks = filteredFeedbacks.slice((feedbackPage - 1) * feedbackPageSize, feedbackPage * feedbackPageSize);

  const filteredSupportChats = supportChats.filter((chat) => {
    const q = appliedSupportSearchQuery.trim().toLowerCase();
    const matchesSearch = !q ||
      (chat.userName || '').toLowerCase().includes(q) ||
      (chat.userId || '').toLowerCase().includes(q) ||
      (chat.userAccountId || '').toLowerCase().includes(q) ||
      (chat.userEmail || '').toLowerCase().includes(q);
    const status = ['Open', 'Ignored', 'Handled'].includes(chat.status) ? chat.status : 'Open';
    const matchesStatus = appliedSupportStatusFilter === 'All' || status === appliedSupportStatusFilter;
    return matchesSearch && matchesStatus;
  });
  const supportChatPageSize = 20;
  const supportChatTotalPages = Math.max(1, Math.ceil(filteredSupportChats.length / supportChatPageSize));
  const paginatedSupportChats = filteredSupportChats.slice((supportChatPage - 1) * supportChatPageSize, supportChatPage * supportChatPageSize);

  const privateConversations = React.useMemo(() => {
    const pairMap = new Map<string, any>();
    filteredPrivateMessages.forEach((msg) => {
      const sId = msg.senderId || msg.senderAccountId || '';
      const rId = msg.receiverId || msg.receiverAccountId || '';
      if (!sId || !rId) return;
      const key = [String(sId), String(rId)].sort().join('|||');
      const existing = pairMap.get(key);
      const ts = msg.timestamp || 0;
      if (!existing || ts > (existing.timestamp || 0)) {
        pairMap.set(key, {
          key,
          senderId: String(sId),
          senderName: msg.senderName || 'User',
          senderPhoto: msg.senderPhoto || '',
          receiverId: String(rId),
          receiverName: msg.receiverName || 'User',
          receiverPhoto: msg.receiverPhoto || '',
          timestamp: ts,
          lastMessage: msg.text || (msg.imageUrl ? '📷 Image' : (msg.type === 'voice' ? '🎤 Voice message' : ''))
        });
      }
    });
    return Array.from(pairMap.values()).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0));
  }, [filteredPrivateMessages]);

  const selectedPrivateMessages = React.useMemo(() => {
    if (!selectedPair) return [];
    return privateMessages
      .filter((m) => {
        const sId = String(m.senderId || m.senderAccountId || '');
        const rId = String(m.receiverId || m.receiverAccountId || '');
        const a = selectedPair.senderId;
        const b = selectedPair.receiverId;
        return (sId === a && rId === b) || (sId === b && rId === a);
      })
      .sort((a, b) => (a.timestamp || 0) - (b.timestamp || 0));
  }, [privateMessages, selectedPair]);

  if (!authChecked) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-[#1a1c29]">
        <div className="animate-spin rounded-full h-10 w-10 border-b-2 border-white"></div>
      </div>
    );
  }

  if (!isLoggedIn) {
    return <LoginForm onLoginSuccess={handleLoginSuccess} />;
  }

  return (
    <div className="flex h-screen bg-[#f5f6f8] font-sans overflow-hidden">

      <aside className="zyora-owner-sidebar fixed inset-y-0 left-0 z-50 w-[260px] bg-[#1a1c29] flex flex-col flex-shrink-0 h-full overflow-y-auto border-r border-[#2a2d3e] translate-x-0">

        <div className="p-6 pb-4 flex items-center justify-between">
          <div>
            <h1 className="text-white text-[19px] font-extrabold tracking-wide drop-shadow-md">Zyora App</h1>
            <p className="text-[10px] text-gray-300 font-bold tracking-widest mt-0.5">ADMINISTRATION</p>
          </div>
        </div>

        <nav className="flex-1 mt-2 space-y-1 pb-6">
          <div className="flex items-center gap-3 px-6 py-3 text-[14px] font-bold text-white hover:bg-white/5 cursor-pointer transition-colors" onClick={() => setActiveTab('dashboard')}>
            <span className="text-[16px] drop-shadow-md">🏠</span>
            <span>Dashboard</span>
          </div>

          <SidebarCategory
            icon="👥" title="User Center" activeItem={activeTab} setActiveItem={setActiveTab} setIsSidebarOpen={setIsSidebarOpen}
            items={[{ id: 'manage_users', label: 'Manage Users', icon: '👤' }, { id: 'host_apps', label: 'App Staff', icon: '📝' }]}
          />
          <SidebarCategory
            icon="🎙️" title="Live Rooms" activeItem={activeTab} setActiveItem={setActiveTab} setIsSidebarOpen={setIsSidebarOpen}
            items={[{ id: 'manage_rooms', label: 'Manage Rooms', icon: '📻' }]}
          />
          <SidebarCategory
            icon="🛒" title="Store" activeItem={activeTab} setActiveItem={setActiveTab} setIsSidebarOpen={setIsSidebarOpen}
            items={[{ id: 'themes', label: 'Themes', icon: '🎨' }, { id: 'special_ids', label: 'Special ID / Tags', icon: '💎' }, { id: 'gift_catalog', label: 'Gift Catalog', icon: '🎁' }]}
          />
          <SidebarCategory
            icon="💰" title="Economy" activeItem={activeTab} setActiveItem={setActiveTab} setIsSidebarOpen={setIsSidebarOpen}            items={[{ id: 'wallet', label: 'Master Wallet', icon: '💳' }, { id: 'seller_center', label: 'Seller Center', icon: '🛒' }, { id: 'revenue', label: 'Bean Revenue', icon: '📈' }]}
          />
          <SidebarCategory
            icon="📁" title="Content" activeItem={activeTab} setActiveItem={setActiveTab} setIsSidebarOpen={setIsSidebarOpen}
            items={[{ id: 'events', label: 'Events', icon: '🎪' }, { id: 'banners', label: 'Banners', icon: '🖼️' }]}
          />
          <SidebarCategory
            icon="🛡️" title="Moderation" activeItem={activeTab} setActiveItem={setActiveTab} setIsSidebarOpen={setIsSidebarOpen}
            items={[
              { id: 'feedback', label: 'User Feedback', icon: '💬' },
              { id: 'ai_chats', label: 'AI Chats', icon: '🤖' },
              { id: 'reports', label: 'Reports', icon: '🚫' },
              { id: 'bans', label: 'ID Ban', icon: '⛔' },
              { id: 'tickets', label: 'Private Chat', icon: '🎫' },
              { id: 'official_msg', label: 'Official Msg', icon: '📢' }
            ]}
          />          <SidebarCategory
            icon="⚙️" title="Platform" activeItem={activeTab} setActiveItem={setActiveTab} setIsSidebarOpen={setIsSidebarOpen}
            items={[{ id: 'analytics', label: 'Analytics', icon: '📊' }, { id: 'agency', label: 'Agency Mgmt', icon: '🏢' }]}
          />

          <SidebarCategory
            icon="🎮" title="Game Management" activeItem={activeTab} setActiveItem={setActiveTab} setIsSidebarOpen={setIsSidebarOpen}
            items={[
              { id: 'game_wild_party', label: 'Wild Party', icon: '🦁' },
              { id: 'game_dragon_battle', label: 'Dragon Battle', icon: '🐉' }
            ]}
          />

          <div className="flex items-center gap-3 px-6 py-3 text-[14px] font-bold text-white hover:bg-white/5 cursor-pointer transition-colors mt-2" onClick={() => setActiveTab('system')}>
            <span className="text-[16px] drop-shadow-md">🛠️</span>
            <span>System</span>
          </div>
        </nav>
      </aside>

      <main className="zyora-owner-main flex-1 flex flex-col h-full bg-[#f5f6f8] overflow-hidden md:pl-[260px]">

        {activeTab === 'dashboard' && <Dashboard
          users={users}
          feedbacks={feedbacks}
          supportChats={supportChats}
          privateMessages={privateMessages}
          loadingUsers={loadingUsers}
          onNavigate={setActiveTab}
          userImageUrl={ownerUserImageUrl}
          apiBase={ROOM_API_BASE}
        />}


        {activeTab === 'manage_users' && <ManageUsers
          users={users}
          selectedManageUser={selectedManageUser}
          setSelectedManageUser={setSelectedManageUser}
          loadingUsers={loadingUsers}
          searchQuery={searchQuery}
          handleSearchQueryChange={handleSearchQueryChange}
          selectedUserStatusFilter={selectedUserStatusFilter}
          setSelectedUserStatusFilter={setSelectedUserStatusFilter}
          selectedRoleFilter={selectedRoleFilter}
          setSelectedRoleFilter={setSelectedRoleFilter}
          setUsersPage={setUsersPage}
          usersPage={usersPage}
          usersPageSize={usersPageSize}
          usersPageCount={usersPageCount}
          paginatedUsers={paginatedUsers}
          filteredUsers={filteredUsers}
          ownerUserImageUrl={ownerUserImageUrl}
        />}
        
      <OwnerAddedTabs {...ownerTabProps} />
        {activeTab === 'events' && (
          <div className="p-6 md:p-8 max-w-5xl mx-auto w-full">
            <div className="bg-white rounded-2xl border border-slate-200 p-5">
              <h2 className="text-xl font-extrabold text-slate-800 mb-4">Bind User ID</h2>
              <div className="grid grid-cols-[1fr_170px] gap-3 px-3 py-2 bg-slate-50 rounded-lg text-[11px] font-extrabold uppercase text-slate-500">
                <span>Inviter User ID</span><span className="text-right">Date</span>
              </div>
              <div className="max-h-[65vh] overflow-y-auto divide-y divide-slate-100">
                {inviteBindRows.map((row, index) => <div key={row.id || index} className="grid grid-cols-[1fr_170px] gap-3 px-3 py-3 text-sm">
                  <span className="font-bold text-slate-800">{row.inviterId}</span>
                  <span className="text-right text-xs text-slate-500">{row.timestamp ? new Date(row.timestamp).toLocaleString() : ''}</span>
                </div>)}
                {!inviteBindRows.length && <p className="py-8 text-center text-xs text-slate-400">No bound users yet.</p>}
              </div>
            </div>
          </div>
        )}

        {activeTab === 'events' && (
          <div className="p-6 md:p-8 max-w-5xl mx-auto w-full">
            <div className="bg-white rounded-2xl border border-slate-200 p-5">
              <h2 className="text-xl font-extrabold text-slate-800 mb-4">Bind User ID</h2>
              <div className="px-3 py-2 bg-slate-50 rounded-lg text-[11px] font-extrabold uppercase text-slate-500">User ID</div>
              <div className="max-h-[65vh] overflow-y-auto divide-y divide-slate-100">
                {inviteBindRows.map((row, index) => <div key={row.id || index} className="px-3 py-3 text-sm font-bold text-slate-800">{row.inviterId}</div>)}
                {!inviteBindRows.length && <p className="py-8 text-center text-xs text-slate-400">No bound users yet.</p>}
              </div>
            </div>
          </div>
        )}

        {activeTab !== 'wallet' && activeTab !== 'manage_users' && activeTab !== 'game_wild_party' && activeTab !== 'game_dragon_battle' && activeTab !== 'themes' && activeTab !== 'gift_catalog' && activeTab !== 'special_ids' && activeTab !== 'ai_chats' && activeTab !== 'feedback' && activeTab !== 'official_msg' && activeTab !== 'reports' && activeTab !== 'bans' && activeTab !== 'tickets' && activeTab !== 'dashboard' && (
          <div className="p-8 max-w-5xl mx-auto w-full">
            <div className="bg-white p-8 rounded-3xl shadow-sm border border-slate-100">
              <h2 className="text-xl font-bold text-slate-800 capitalize">
                {activeTab.replace(/_/g, ' ')}
              </h2>
              <p className="text-slate-500 mt-2">This section is active and ready for configuration.</p>
            </div>
          </div>
        )}
      </main>

      {isTagModalOpen && selectedTagUserData && (
        <div className="fixed inset-0 z-[70] flex items-center justify-center bg-black/50 p-4" onClick={() => setIsTagModalOpen(false)}>
          <div className="w-full max-w-2xl overflow-hidden rounded-2xl bg-white shadow-2xl" onClick={(e) => e.stopPropagation()}>
            <div className="flex items-center gap-4 border-b border-slate-100 px-6 py-5">
              <div className="h-14 w-14 shrink-0 overflow-hidden rounded-full bg-slate-100">
                {selectedTagUserData.image ? <img src={ownerUserImageUrl(selectedTagUserData.image)} alt={selectedTagUserData.name} className="h-full w-full object-cover" /> : <div className="flex h-full w-full items-center justify-center text-xl font-bold text-slate-500">{selectedTagUserData.name.charAt(0).toUpperCase()}</div>}
              </div>
              <span className="min-w-0 flex-1 truncate text-lg font-bold text-slate-900">{selectedTagUserData.name}</span>
              <button type="button" onClick={() => { setEditedUserName(selectedTagUserData.name || ''); setEditedUserImage(selectedTagUserData.image || ''); setIsUserProfileEditOpen(true); }} className="shrink-0 rounded-lg px-3 py-1.5 text-sm font-bold text-[#197477] hover:bg-[#197477]/10">Edit</button>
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
        <div className="fixed inset-0 z-[90] flex items-center justify-center bg-black/50 p-4" onClick={() => setIsUserProfileEditOpen(false)}>
          <div className="w-full max-w-md rounded-2xl bg-white p-5 shadow-2xl" onClick={(e) => e.stopPropagation()}>
            <h3 className="mb-4 text-lg font-extrabold text-slate-900">Edit User Profile</h3>
            <label className="mb-1 block text-xs font-bold text-slate-600">User Name</label>
            <input value={editedUserName} onChange={(e) => setEditedUserName(e.target.value)} maxLength={40} className="mb-4 w-full rounded-lg border border-slate-200 px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-[#197477]" />
            <label className="mb-1 block text-xs font-bold text-slate-600">Avatar Image URL</label>
            <input value={editedUserImage} onChange={(e) => setEditedUserImage(e.target.value)} placeholder="https://..." className="mb-5 w-full rounded-lg border border-slate-200 px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-[#197477]" />
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setIsUserProfileEditOpen(false)} className="rounded-lg px-4 py-2 text-sm font-semibold text-slate-600 hover:bg-slate-100">Cancel</button>
              <button type="button" disabled={!editedUserName.trim()} onClick={() => {
                const updated = { ...selectedTagUserData, name: editedUserName.trim(), image: editedUserImage.trim() };
                setSelectedTagUserData(updated);
                setUsers(previous => previous.map(user => String(user.id) === String(updated.id) ? { ...user, name: updated.name, image: updated.image } : user));
                setIsUserProfileEditOpen(false);
              }} className="rounded-lg bg-[#197477] px-4 py-2 text-sm font-bold text-white hover:bg-[#17696c] disabled:opacity-50">Save</button>
            </div>
          </div>
        </div>
      )}

      {enlargedThemeImage && (
        <div
          className="fixed inset-0 bg-black/80 flex items-center justify-center z-[60] p-4"
          onClick={() => setEnlargedThemeImage(null)}
        >
          <div className="relative max-w-4xl max-h-[90vh] w-full">
            <button
              onClick={() => setEnlargedThemeImage(null)}
              className="absolute -top-3 -right-3 bg-white text-slate-800 p-2 rounded-full shadow-lg hover:bg-red-500 hover:text-white transition-colors z-10"
            >
              <X className="w-5 h-5" />
            </button>
            <img
              src={enlargedThemeImage}
              alt="Theme preview"
              className="w-full h-auto max-h-[85vh] object-contain rounded-2xl shadow-2xl"
              onClick={(e) => e.stopPropagation()}
            />
          </div>
        </div>
      )}
    </div>
  );
        }