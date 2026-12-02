'use client';

import React, { useState, useEffect } from 'react';
import { ChevronDown } from 'lucide-react';
import { auth } from '@/src/lib/firebase';
import { onAuthStateChanged } from 'firebase/auth';
import { socket } from '@/src/lib/socket';
import {
  ROOM_API_BASE,
  ownerUserImageValue,
  ownerUserImageUrl,
  loadAllFeedbacksFromIndexedDB,
  saveFeedbackToIndexedDB,
  loadAllSupportChatsFromIndexedDB,
  saveSupportChatToIndexedDB,
  loadOwnerPrivateMessagesFromIndexedDB,
  saveOwnerPrivateMessagesToIndexedDB,
  loadLuckyBagHistory,
  saveLuckyBagHistory,
  OWNER_SHARED_DB_STORES,
  readOwnerSharedStore,
  writeOwnerSharedStore,
  UserRecord,
} from '@/components/owner/ownerShared';

import Reports from '@/components/Reports';
import Dashboard from '@/components/owner/Dashboard';
import OwnerBan from '@/components/ownerban';
import ManageRooms from '@/components/owner/ManageRooms';
import ManageUsers from '@/components/owner/ManageUsers';
import SellerCenterUsers from '@/components/owner/SellerCenterUsers';
import OwnerAssetsPanel from '@/components/owner/OwnerAssetsPanel';
import SpecialIdsPanel from '@/components/owner/SpecialIdsPanel';
import AppStaffTab from '@/components/owner/AppStaffTab';
import GameManagementTab from '@/components/owner/GameManagementTab';
import ThemesTab from '@/components/owner/ThemesTab';
import PrivateChatTab from '@/components/owner/PrivateChatTab';
import AiChatsTab from '@/components/owner/AiChatsTab';
import MasterWalletTab from '@/components/owner/MasterWalletTab';
import FeedbackTab from '@/components/owner/FeedbackTab';
import OfficialMsgTab from '@/components/owner/OfficialMsgTab';
import EventsTab from '@/components/owner/EventsTab';
import OwnerUserModals from '@/components/owner/OwnerUserModals';
import { apiUrl } from '@/src/lib/api';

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
                ${
                  activeItem === item.id
                    ? 'text-white bg-[#197477]/25 border-l-[3px] border-[#42b8ae]'
                    : 'text-gray-300 hover:text-white hover:bg-white/5 border-l-[3px] border-transparent'
                }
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

  const translations: Record<
    string,
    { language: string; email: string; password: string; login: string; loggingIn: string; invalid: string; failed: string }
  > = {
    English: {
      language: 'Language',
      email: 'Email',
      password: 'Password',
      login: 'Login',
      loggingIn: 'Logging in...',
      invalid: 'Invalid email or password.',
      failed: 'Login failed. Please try again.',
    },
    Hindi: {
      language: 'भाषा',
      email: 'ईमेल',
      password: 'पासवर्ड',
      login: 'लॉगिन',
      loggingIn: 'लॉगिन हो रहा है...',
      invalid: 'ईमेल या पासवर्ड गलत है।',
      failed: 'लॉगिन विफल। दोबारा कोशिश करें।',
    },
    Bengali: {
      language: 'ভাষা',
      email: 'ইমেইল',
      password: 'পাসওয়ার্ড',
      login: 'লগইন',
      loggingIn: 'লগইন হচ্ছে...',
      invalid: 'ভুল ইমেইল বা পাসওয়ার্ড।',
      failed: 'লগইন ব্যর্থ হয়েছে। আবার চেষ্টা করুন।',
    },
    Urdu: {
      language: 'زبان',
      email: 'ای میل',
      password: 'پاس ورڈ',
      login: 'لاگ اِن',
      loggingIn: 'لاگ اِن ہو رہا ہے...',
      invalid: 'ای میل یا پاس ورڈ غلط ہے۔',
      failed: 'لاگ اِن ناکام۔ دوبارہ کوشش کریں۔',
    },
    Arabic: {
      language: 'اللغة',
      email: 'البريد الإلكتروني',
      password: 'كلمة المرور',
      login: 'تسجيل الدخول',
      loggingIn: 'جارٍ تسجيل الدخول...',
      invalid: 'البريد الإلكتروني أو كلمة المرور غير صحيحة.',
      failed: 'فشل تسجيل الدخول. حاول مرة أخرى.',
    },
    Spanish: {
      language: 'Idioma',
      email: 'Correo electrónico',
      password: 'Contraseña',
      login: 'Iniciar sesión',
      loggingIn: 'Iniciando sesión...',
      invalid: 'Correo o contraseña incorrectos.',
      failed: 'No se pudo iniciar sesión. Inténtalo de nuevo.',
    },
    French: {
      language: 'Langue',
      email: 'E-mail',
      password: 'Mot de passe',
      login: 'Connexion',
      loggingIn: 'Connexion...',
      invalid: 'E-mail ou mot de passe incorrect.',
      failed: 'Échec de connexion. Réessayez.',
    },
    Portuguese: {
      language: 'Idioma',
      email: 'E-mail',
      password: 'Senha',
      login: 'Entrar',
      loggingIn: 'Entrando...',
      invalid: 'E-mail ou senha inválidos.',
      failed: 'Falha no login. Tente novamente.',
    },
    Indonesian: {
      language: 'Bahasa',
      email: 'Email',
      password: 'Kata sandi',
      login: 'Masuk',
      loggingIn: 'Sedang masuk...',
      invalid: 'Email atau kata sandi salah.',
      failed: 'Gagal masuk. Silakan coba lagi.',
    },
    Turkish: {
      language: 'Dil',
      email: 'E-posta',
      password: 'Şifre',
      login: 'Giriş yap',
      loggingIn: 'Giriş yapılıyor...',
      invalid: 'E-posta veya şifre hatalı.',
      failed: 'Giriş başarısız. Tekrar deneyin.',
    },
    Russian: {
      language: 'Язык',
      email: 'Электронная почта',
      password: 'Пароль',
      login: 'Войти',
      loggingIn: 'Вход...',
      invalid: 'Неверная почта или пароль.',
      failed: 'Не удалось войти. Попробуйте ещё раз.',
    },
    Chinese: {
      language: '语言',
      email: '电子邮箱',
      password: '密码',
      login: '登录',
      loggingIn: '正在登录...',
      invalid: '邮箱或密码错误。',
      failed: '登录失败，请重试。',
    },
    Japanese: {
      language: '言語',
      email: 'メールアドレス',
      password: 'パスワード',
      login: 'ログイン',
      loggingIn: 'ログイン中...',
      invalid: 'メールアドレスまたはパスワードが違います。',
      failed: 'ログインに失敗しました。もう一度お試しください。',
    },
    Korean: {
      language: '언어',
      email: '이메일',
      password: '비밀번호',
      login: '로그인',
      loggingIn: '로그인 중...',
      invalid: '이메일 또는 비밀번호가 올바르지 않습니다.',
      failed: '로그인에 실패했습니다. 다시 시도하세요.',
    },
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
        body: JSON.stringify({ email: email.trim(), password }),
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
        <label htmlFor="owner-login-language" className="text-[9px] text-slate-500">
          {t.language}
        </label>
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
          body: JSON.stringify({ token: saved }),
        });
        if (!response.ok) throw new Error('Owner session expired');
        if (active) {
          setOwnerSessionToken(saved);
          setIsLoggedIn(true);
        }
      } catch (error) {
        if (error instanceof Error && error.message === 'Owner session expired') {
          localStorage.removeItem('zyora_owner_panel_session_v2');
        }
      } finally {
        if (active) setAuthChecked(true);
      }
    };
    void verifySavedSession();
    return () => {
      active = false;
    };
  }, []);

  const handleLoginSuccess = (token: string) => {
    localStorage.setItem('zyora_owner_panel_session_v2', token);
    setOwnerSessionToken(token);
    setIsLoggedIn(true);
  };

  const [activeTab, setActiveTab] = useState('dashboard');
  const [isSidebarOpen, setIsSidebarOpen] = useState(true);

  const [inviteBindRows, setInviteBindRows] = useState<any[]>([]);
  const [users, setUsers] = useState<UserRecord[]>([]);
  const [loadingUsers, setLoadingUsers] = useState(true);
  const [searchQuery, setSearchQuery] = useState('');
  const [usersPage, setUsersPage] = useState(1);
  const [selectedRoleFilter, setSelectedRoleFilter] = useState('All Roles');
  const [selectedUserStatusFilter, setSelectedUserStatusFilter] = useState<'All' | 'Online' | 'Offline' | 'Banned'>('All');

  const [isTagModalOpen, setIsTagModalOpen] = useState(false);
  const [selectedTagUserData, setSelectedTagUserData] = useState<UserRecord | null>(null);
  const [selectedManageUser, setSelectedManageUser] = useState<any | null>(null);
  const [isUserProfileEditOpen, setIsUserProfileEditOpen] = useState(false);
  const [editedUserName, setEditedUserName] = useState('');
  const [editedUserImage, setEditedUserImage] = useState('');

  const [feedbacks, setFeedbacks] = useState<any[]>([]);
  const [supportChats, setSupportChats] = useState<any[]>([]);
  const [daisyEnabled, setDaisyEnabled] = useState(true);
  const [privateMessages, setPrivateMessages] = useState<any[]>([]);
  const [loadingPrivateMessages, setLoadingPrivateMessages] = useState(false);
  const [officialHistory, setOfficialHistory] = useState<any[]>([]);
  const [masterWalletHistory, setMasterWalletHistory] = useState<any[]>([]);
  const [, setLuckyBagHistory] = useState<any[]>([]);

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
        id: String(incoming?.id || current?.id || ''),
        status: incoming?.status || current?.status || 'pending',
        timestamp: Math.max(Number(current?.timestamp || 0), Number(incoming?.timestamp || 0)),
      });

      const handleFeedbackHistoryResponse = (data: any) => {
        if (!isMounted || !Array.isArray(data?.feedbacks)) return;
        setFeedbacks((prev) => {
          const map = new Map<string, any>();
          prev.forEach((item) => map.set(String(item.id), item));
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
        setFeedbacks((prev) => {
          const map = new Map<string, any>();
          prev.forEach((item) => map.set(String(item.id), item));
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
        const latest = incomingTime >= currentTime ? incoming : current;
        return {
          ...(current || {}),
          ...(latest || {}),
          userId: String(incoming?.userId || current?.userId || ''),
          messages: Array.isArray(latest?.messages)
            ? latest.messages
            : Array.isArray(current?.messages)
            ? current.messages
            : [],
          status: incoming?.status || current?.status || 'Open',
          timestamp: Math.max(currentTime, incomingTime),
        };
      };

      const handleHistoryResponse = (data: any) => {
        if (!isMounted || !Array.isArray(data?.chats)) return;
        setSupportChats((prev) => {
          const map = new Map<string, any>();
          prev.forEach((item) => map.set(String(item.userId), item));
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
        setSupportChats((prev) => {
          const map = new Map<string, any>();
          prev.forEach((item) => map.set(String(item.userId), item));
          const userId = String(data.userId);
          const merged = mergeSupportChatSnapshot(map.get(userId), data);
          map.set(userId, merged);
          void saveSupportChatToIndexedDB(merged);
          return Array.from(map.values()).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0));
        });
      };

      socket.on('user_feedback_history_response', handleFeedbackHistoryResponse);
      socket.on('user_feedback', handleUserFeedback);
      socket.on('ai_support_history_response', handleHistoryResponse);
      socket.on('ai_support_message', handleAiSupportMessage);
      const handleDaisyMode = (data: any) => {
        if (typeof data?.enabled === 'boolean') setDaisyEnabled(data.enabled);
      };
      socket.on('daisy_mode', handleDaisyMode);
      const handleUserReport = (data: any) => {
        if (!isMounted || !data?.id || typeof window === 'undefined' || !window.indexedDB) return;
        const report = { ...data, status: data.status || 'Open' };
        const request = window.indexedDB.open('ZyoraReportsDB', 1);
        request.onupgradeneeded = () => {
          const db = request.result;
          if (!db.objectStoreNames.contains('userReports')) {
            db.createObjectStore('userReports', { keyPath: 'id' });
          }
        };
        request.onsuccess = () => {
          const db = request.result;
          const transaction = db.transaction('userReports', 'readwrite');
          transaction.objectStore('userReports').put(report);
          transaction.oncomplete = () => db.close();
          transaction.onerror = () => db.close();
          transaction.onabort = () => db.close();
        };
        request.onerror = () => console.error('Owner report IndexedDB open failed:', request.error);
      };

      const handleUserReportHistory = (data: any) => {
        if (!isMounted || !Array.isArray(data?.reports)) return;
        data.reports.forEach((report: any) => handleUserReport(report));
      };

      socket.on('user_report', handleUserReport);
      socket.on('user_report_history_response', handleUserReportHistory);

      const handleOfficialHistoryResponse = (data: any) => {
        if (!isMounted || !Array.isArray(data?.messages)) return;
        setOfficialHistory(data.messages.sort((a: any, b: any) => (b.timestamp || 0) - (a.timestamp || 0)));
      };

      const handleOfficialBroadcast = (data: any) => {
        if (!isMounted || !data?.id) return;
        setOfficialHistory((prev) => {
          if (prev.some((m) => m.id === data.id)) return prev;
          return [data, ...prev].sort((a: any, b: any) => (b.timestamp || 0) - (a.timestamp || 0));
        });
      };

      const handleLuckyBagTransaction = (data: any) => {
        if (!isMounted || !data?.id || !data?.userId || !data?.type) return;
        const record = { ...data, id: String(data.id), createdAt: Number(data.createdAt || Date.now()) };
        void saveLuckyBagHistory(record)
          .then(async () => {
            const rows = await loadLuckyBagHistory();
            if (isMounted) setLuckyBagHistory(rows);
          })
          .catch((error) => console.error('Owner Lucky Bag IndexedDB save failed:', error));
      };
      const handleLuckyBagHistory = (data: any) => {
        if (!isMounted || !Array.isArray(data?.transactions)) return;
        data.transactions.forEach((record: any) => handleLuckyBagTransaction(record));
      };
      socket.on('lucky_bag_transaction', handleLuckyBagTransaction);
      socket.on('lucky_bag_history_response', handleLuckyBagHistory);
      socket.on('official_message_history_response', handleOfficialHistoryResponse);
      socket.on('official_broadcast_message', handleOfficialBroadcast);

      const requestOwnerHistories = () => {
        socket.emit('user_feedback_history_request');
        socket.emit('ai_support_history_request');
        socket.emit('user_report_history_request');
        socket.emit('official_message_history_request');
        socket.emit('lucky_bag_history_request');
      };
      socket.on('connect', requestOwnerHistories);
      if (socket.connected) requestOwnerHistories();

      return () => {
        isMounted = false;
        socket.off('connect', requestOwnerHistories);
        socket.off('user_feedback_history_response', handleFeedbackHistoryResponse);
        socket.off('user_feedback', handleUserFeedback);
        socket.off('ai_support_history_response', handleHistoryResponse);
        socket.off('ai_support_message', handleAiSupportMessage);
        socket.off('daisy_mode', handleDaisyMode);
        socket.off('user_report', handleUserReport);
        socket.off('user_report_history_response', handleUserReportHistory);
        socket.off('lucky_bag_transaction', handleLuckyBagTransaction);
        socket.off('lucky_bag_history_response', handleLuckyBagHistory);
        socket.off('official_message_history_response', handleOfficialHistoryResponse);
        socket.off('official_broadcast_message', handleOfficialBroadcast);
      };
    }
  }, []);

  useEffect(() => {
    if (!isLoggedIn || !ownerSessionToken) return;
    let active = true;
    const knownKeys = new Set<string>();
    const serverVersions = new Map<string, number>();
    const authenticateAndLoad = () => {
      socket.emit('owner_panel_authenticate', { token: ownerSessionToken }, (authResult: any) => {
        if (!active || !authResult?.ok) return;
        socket.emit('owner_shared_snapshot_request');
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
        const config = OWNER_SHARED_DB_STORES.find((item) => item.store === String(entry.store));
        const keyField = config?.key || 'id';
        if (entry.record[keyField] != null) {
          const key = String(entry.store) + ':' + String(entry.record[keyField]);
          knownKeys.add(key);
          serverVersions.set(
            key,
            Number(entry.updatedAt || entry.record.updatedAt || entry.record.timestamp || entry.record.createdAt || 0)
          );
        }
      });
      for (const config of OWNER_SHARED_DB_STORES) {
        const rows = grouped.get(config.store) || [];
        if (rows.length) await writeOwnerSharedStore(config, rows);
      }
      const feedbackRows = grouped.get('userFeedbacks') || [];
      if (feedbackRows.length)
        setFeedbacks((prev) => {
          const map = new Map<string, any>(prev.map((row) => [String(row.id), row]));
          feedbackRows.forEach((row) => map.set(String(row.id), { ...map.get(String(row.id)), ...row }));
          return Array.from(map.values()).sort((x, y) => Number(y.timestamp || 0) - Number(x.timestamp || 0));
        });
      const supportRows = grouped.get('supportChats') || [];
      if (supportRows.length)
        setSupportChats((prev) => {
          const map = new Map<string, any>(prev.map((row) => [String(row.userId), row]));
          supportRows.forEach((row) => {
            const id = String(row.userId);
            const old = map.get(id);
            if (!old || Number(row.timestamp || 0) >= Number(old.timestamp || 0)) map.set(id, { ...old, ...row });
          });
          return Array.from(map.values()).sort((x, y) => Number(y.timestamp || 0) - Number(x.timestamp || 0));
        });
      const privateRows = grouped.get('privateMessages') || [];
      if (privateRows.length)
        setPrivateMessages((prev) => {
          const map = new Map<string, any>();
          [...prev, ...privateRows].forEach((row) => {
            const id = String(row.id || row.senderId + '_' + row.timestamp);
            map.set(id, { ...row, id });
          });
          return Array.from(map.values()).sort((x, y) => Number(x.timestamp || 0) - Number(y.timestamp || 0));
        });
      const luckyRows = grouped.get('transactions') || [];
      if (luckyRows.length)
        setLuckyBagHistory((prev) => {
          const map = new Map<string, any>(prev.map((row) => [String(row.id), row]));
          luckyRows.forEach((row) => map.set(String(row.id), { ...map.get(String(row.id)), ...row }));
          return Array.from(map.values()).sort((x, y) => Number(y.createdAt || 0) - Number(x.createdAt || 0));
        });
      const walletRows = grouped.get('transferHistory') || [];
      if (walletRows.length)
        setMasterWalletHistory((prev) => {
          const map = new Map<string, any>(prev.map((row) => [String(row.id), row]));
          walletRows.forEach((row) => map.set(String(row.id), { ...map.get(String(row.id)), ...row }));
          return Array.from(map.values()).sort((x, y) => Number(y.timestamp || 0) - Number(x.timestamp || 0));
        });
      const inviteRows = grouped.get('bindUserIds') || [];
      if (inviteRows.length)
        setInviteBindRows((prev) => {
          const map = new Map<string, any>(prev.map((row) => [String(row.id), row]));
          inviteRows.forEach((row) => map.set(String(row.id), { ...map.get(String(row.id)), ...row }));
          return Array.from(map.values()).sort((x, y) => Number(y.timestamp || 0) - Number(x.timestamp || 0));
        });
      if (payload.snapshot === true && !payload.error) {
        const missing: any[] = [];
        for (const config of OWNER_SHARED_DB_STORES) {
          const rows = await readOwnerSharedStore(config);
          rows.forEach((record) => {
            const key = String(config.store) + ':' + String(record?.[config.key]);
            const localVersion = Number(record?.updatedAt || record?.timestamp || record?.createdAt || 0);
            if (
              record?.[config.key] != null &&
              (!knownKeys.has(key) || localVersion > Number(serverVersions.get(key) || 0))
            ) {
              missing.push({
                store: config.store,
                record,
                updatedAt: Number(record.updatedAt || record.timestamp || record.createdAt || Date.now()),
              });
              knownKeys.add(key);
            }
          });
        }
        for (let offset = 0; offset < missing.length; offset += 100) {
          socket.emit('owner_shared_records_upsert', { records: missing.slice(offset, offset + 100) });
        }
      }
    };
    socket.on('owner_shared_records', handleSharedRecords);
    socket.on('connect', authenticateAndLoad);
    if (socket.connected) authenticateAndLoad();
    else socket.connect();
    return () => {
      active = false;
      socket.off('owner_shared_records', handleSharedRecords);
      socket.off('connect', authenticateAndLoad);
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
        console.error('Owner private chat IndexedDB save failed:', error)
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
        console.error('Owner private chat IndexedDB load failed:', error);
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
    let isMounted = true;

    const parseOwnerUsersXml = (xmlText: string): any[] => {
      const document = new DOMParser().parseFromString(xmlText, 'application/xml');
      if (document.querySelector('parsererror')) throw new Error('Invalid Owner users XML');
      const readField = (field: Element): any => {
        const type = field.getAttribute('type') || 'string';
        if (type === 'null') return null;
        if (type === 'array') return Array.from(field.children).map(readField);
        if (type === 'object')
          return Object.fromEntries(
            Array.from(field.children).map((child) => [child.getAttribute('name') || '', readField(child)])
          );
        const value = field.textContent || '';
        if (type === 'boolean') return value === 'true';
        if (type === 'number') return Number(value || 0);
        return value;
      };
      return Array.from(document.querySelectorAll('response > users > user')).map((user) =>
        Object.fromEntries(Array.from(user.children).map((field) => [field.getAttribute('name') || '', readField(field)]))
      );
    };

    const loadRealUsers = async () => {
      try {
        setLoadingUsers(true);
        let fetchedList: UserRecord[] = [];
        let rawUsers: any[] = [];
        let createdRoomAccountIds = new Set<string>();

        try {
          const response = await fetch(`${ROOM_API_BASE}/api/owner/users.xml`, {
            method: 'GET',
            cache: 'no-store',
            headers: { Accept: 'application/xml', 'Cache-Control': 'no-cache' },
          });
          if (!response.ok) throw new Error(`Owner XML users API failed: ${response.status}`);
          rawUsers = parseOwnerUsersXml(await response.text());
          fetchedList = rawUsers.map((u: any, index: number) => ({
            id: String(u._id || u.id || u.uid || index + 1),
            name: String(u.name || u.displayName || u.userName || 'User'),
            username: String(u.username || u.userName || `@${String(u.name || 'user').toLowerCase().replace(/\\s+/g, '')}`),
            hurryId: String(
              u.accountId ||
                u.accountNumber ||
                u.displayAccountNumber ||
                u.displayUserNumber ||
                u['Account ID'] ||
                u['Account Number'] ||
                u.hurryId ||
                u.zyoraId ||
                u.publicUserId ||
                u.id ||
                u.uid ||
                u.appLongId ||
                u._id ||
                '—'
            ),
            email: String(u.email || u.gmail || u.emailPhone || u.emailAddress || '—'),
            role: String(u.role || 'NORMAL'),
            image: ownerUserImageUrl(ownerUserImageValue(u)),
            longId: String(
              u.longId ||
                u.longID ||
                u.userLongId ||
                u.accountId ||
                u.accountNumber ||
                u.displayAccountNumber ||
                u.publicUserId ||
                u.hurryId ||
                '—'
            ),
            appLongId: String(u.firebaseUid || u.firebaseUID || u.uid || '—'),
            vipId: String(u.vipId || u.vipID || u.vipUserId || u.vipAccountId || ''),
            vipIdDays: Number(u.vipIdDays || 0),
            vipIdExpiresAt: Number(u.vipIdExpiresAt || 0),
            vipIdBadge: Boolean(u.vipIdBadge),
            ownerImageTag: String(u.ownerImageTag || ''),
            ownerImageTagExpiresAt: Number(u.ownerImageTagExpiresAt || 0),
            officialHeadTag: Boolean(u.officialHeadTag),
            officialHeadTagExpiresAt: Number(u.officialHeadTagExpiresAt || 0),
            officialTag: Boolean(u.officialTag),
            officialTagExpiresAt: Number(u.officialTagExpiresAt || 0),
            adminTag: Boolean(u.adminTag),
            adminTagExpiresAt: Number(u.adminTagExpiresAt || 0),
            serviceTag: Boolean(u.serviceTag),
            serviceTagExpiresAt: Number(u.serviceTagExpiresAt || 0),
            hostTag: Boolean(u.hostTag),
            hostTagExpiresAt: Number(u.hostTagExpiresAt || 0),
            coinSellerTag: Boolean(u.coinSellerTag),
            coinSellerTagExpiresAt: Number(u.coinSellerTagExpiresAt || 0),
            sellerTag: Boolean(u.sellerTag),
            coinSeller: Boolean(u.coinSeller),
            csTag: Boolean(u.csTag),
            familyRewardTagImage: String(u.familyRewardTagImage || ''),
            familyRewardTag: Boolean(u.familyRewardTag),
            vipTag: Boolean(u.vipTag),
            vipTagExpiresAt: Number(u.vipTagExpiresAt || 0),
            premiumTag: Boolean(u.premiumTag),
            premiumTagExpiresAt: Number(u.premiumTagExpiresAt || 0),
            uid: String(u.uid || u.firebaseUid || u.firebaseUID || u.userId || ''),
            appShortId: String(u.appShortId || u.appShortID || u.shortId || u.shortID || u.id || '—'),
            country: String(u.country || u.countryName || u.profile?.country || u.userData?.country || '—'),
            accountStatus: String(u.accountStatus || u.status || (u.isDeleted ? 'Delete' : u.isActive === false ? 'Delete' : 'Using')),
            isOnline: Boolean(u.isOnline || u.online || u.onlineStatus || u.roomId || u.currentRoomId),
            isBanned: Boolean(u.isBanned || u.isBlocked || /banned|blocked/i.test(String(u.accountStatus || u.status || ''))),
            deviceName: String(
              u.deviceName || u.deviceModel || u.lastDeviceName || u.userDevice || u.device?.name || u.lastDevice?.name || u.deviceInfo?.model || '—'
            ),
            ipAddress: String(u.ipAddress || u.lastIpAddress || u.lastIP || u.ip || u.lastLoginIp || u.lastLogin?.ip || '—'),
            coins: Number(u.coins ?? u.coin ?? u.walletCoins ?? u.balance ?? u.wallet?.coins ?? u.wallet?.coin ?? 0),
            diamonds: Number(u.diamonds ?? u.diamond ?? u.walletDiamonds ?? u.wallet?.diamonds ?? u.wallet?.diamond ?? 0),
            roomsCreated: [u.accountId, u.accountNumber, u.uid, u.firebaseUid, u.userId, u._id, u.id]
              .filter(Boolean)
              .some((value: any) => createdRoomAccountIds.has(String(value)))
              ? 1
              : 0,
          }));
        } catch (err) {
          console.warn('Socket.IO owner users load failed; trying HTTP users API:', err);
        }

        try {
          const roomsResponse = await fetch('https://zyora-server-emo9.onrender.com/api/rooms', {
            method: 'GET',
            cache: 'no-store',
            headers: { Accept: 'application/json' },
          });
          if (roomsResponse.ok) {
            const roomsData = await roomsResponse.json();
            const roomList = Array.isArray(roomsData?.rooms) ? roomsData.rooms : [];
            createdRoomAccountIds = new Set(
              roomList.flatMap((room: any) =>
                [room.accountId, room.id, room.roomId, room.ownerUid, room.ownerId, room.userId]
                  .filter(Boolean)
                  .map((value: any) => String(value))
              )
            );
          }
        } catch (roomLoadError) {
          console.warn('Manage Users room ownership lookup failed:', roomLoadError);
        }

        if (!rawUsers.length) {
          const response = await fetch(`${ROOM_API_BASE}/api/owner/users.xml`, {
            method: 'GET',
            cache: 'no-store',
            headers: { Accept: 'application/xml' },
          });
          if (!response.ok) throw new Error(`Owner XML users API failed: ${response.status}`);
          rawUsers = parseOwnerUsersXml(await response.text());
        }
        if (rawUsers.length) {
          fetchedList = rawUsers.map((u: any, index: number) => ({
            id: String(u._id || u.id || u.uid || index + 1),
            name: String(u.name || u.displayName || u.userName || 'User'),
            username: String(u.username || u.userName || `@${String(u.name || 'user').toLowerCase().replace(/\\s+/g, '')}`),
            hurryId: String(
              u.accountId ||
                u.accountNumber ||
                u.displayAccountNumber ||
                u.displayUserNumber ||
                u['Account ID'] ||
                u['Account Number'] ||
                u.hurryId ||
                u.zyoraId ||
                u.publicUserId ||
                u.id ||
                u.uid ||
                u.appLongId ||
                u._id ||
                '—'
            ),
            email: String(u.email || u.gmail || u.emailPhone || u.emailAddress || '—'),
            role: String(u.role || 'NORMAL'),
            image: ownerUserImageUrl(ownerUserImageValue(u)),
            longId: String(
              u.longId ||
                u.longID ||
                u.userLongId ||
                u.accountId ||
                u.accountNumber ||
                u.displayAccountNumber ||
                u.publicUserId ||
                u.hurryId ||
                '—'
            ),
            appLongId: String(u.appLongId || u.appLongID || u.uid || u.userId || u._id || '—'),
            vipId: String(u.vipId || u.vipID || u.vipUserId || u.vipAccountId || ''),
            vipIdDays: Number(u.vipIdDays || 0),
            vipIdExpiresAt: Number(u.vipIdExpiresAt || 0),
            vipIdBadge: Boolean(u.vipIdBadge),
            ownerImageTag: String(u.ownerImageTag || ''),
            ownerImageTagExpiresAt: Number(u.ownerImageTagExpiresAt || 0),
            officialHeadTag: Boolean(u.officialHeadTag),
            officialHeadTagExpiresAt: Number(u.officialHeadTagExpiresAt || 0),
            officialTag: Boolean(u.officialTag),
            officialTagExpiresAt: Number(u.officialTagExpiresAt || 0),
            adminTag: Boolean(u.adminTag),
            adminTagExpiresAt: Number(u.adminTagExpiresAt || 0),
            serviceTag: Boolean(u.serviceTag),
            serviceTagExpiresAt: Number(u.serviceTagExpiresAt || 0),
            hostTag: Boolean(u.hostTag || u.isHost),
            isHost: Boolean(u.isHost || u.hostTag),
            coinSellerTag: Boolean(u.coinSellerTag || u.coinSeller || u.sellerTag),
            coinSeller: Boolean(u.coinSeller),
            sellerTag: Boolean(u.sellerTag),
            csTag: Boolean(u.csTag),
            familyRewardTag: Boolean(u.familyRewardTag),
            familyRewardTagImage: String(u.familyRewardTagImage || ''),
            vipTag: Boolean(u.vipTag),
            vipTagExpiresAt: Number(u.vipTagExpiresAt || 0),
            premiumTag: Boolean(u.premiumTag),
            premiumTagExpiresAt: Number(u.premiumTagExpiresAt || 0),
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
            roomsCreated: [u.accountId, u.accountNumber, u.uid, u.firebaseUid, u.userId, u._id, u.id]
              .filter(Boolean)
              .some((value: any) => createdRoomAccountIds.has(String(value)))
              ? 1
              : 0,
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

        let currentAccountId = '';
        let currentUserUsername = '';
        if (typeof window !== 'undefined') {
          const localUserData = localStorage.getItem('userData') || localStorage.getItem('user');
          if (localUserData) {
            try {
              const parsed = JSON.parse(localUserData);
              currentAccountId = String(
                parsed.accountId ||
                  parsed.accountNumber ||
                  parsed.displayAccountNumber ||
                  parsed.zyoraId ||
                  parsed.hurryId ||
                  parsed.publicUserId ||
                  ''
              );
              currentUserId = String(parsed.uid || parsed.userId || currentUserId || '');
              currentUserName = String(parsed.name || parsed.displayName || parsed.userName || currentUserName || '');
              currentUserUsername = String(parsed.username || parsed.userName || '');
              currentUserPhoto = ownerUserImageUrl(
                parsed.image ||
                  parsed.dp ||
                  parsed.photoURL ||
                  parsed.photoUrl ||
                  parsed.avatar ||
                  parsed.avatarUrl ||
                  parsed.profileImage ||
                  currentUserPhoto ||
                  ''
              );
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
          image: currentUserPhoto,
        };

        if (matchedIndex >= 0) {
          const existing = fetchedList[matchedIndex];
          fetchedList[matchedIndex] = {
            ...existing,
            name: (!existing.name || existing.name === 'User') && sessionRecord.name !== 'User' ? sessionRecord.name : existing.name,
            username: existing.username || sessionRecord.username,
            hurryId: !existing.hurryId || existing.hurryId === '—' ? sessionRecord.hurryId : existing.hurryId,
            email:
              !existing.email ||
              existing.email === '—' ||
              existing.email.endsWith('@hurry.app') ||
              existing.email === 'user@gmail.com'
                ? sessionRecord.email
                : existing.email,
            image: existing.image || sessionRecord.image,
          };
        }

        if (isMounted) {
          setUsers([]);
          if (fetchedList.length) {
            const firstBatch = fetchedList.slice(0, 2);
            setUsers(firstBatch);
            setLoadingUsers(false);
            for (let offset = 2; offset < fetchedList.length; offset += 2) {
              await new Promise((resolve) => window.setTimeout(resolve, 120));
              if (!isMounted) return;
              const nextBatch = fetchedList.slice(offset, offset + 2);
              setUsers((prev) => [...prev, ...nextBatch]);
            }
          }
        }
      } catch (error) {
        console.error('Error loading users:', error);
        if (isMounted) {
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
        setUsers((prev) =>
          prev.map((u) => {
            if (u.id === authUser.uid || u.hurryId === authUser.uid) {
              return { ...u, email: authUser.email || u.email };
            }
            return u;
          })
        );
      }
    });

    return () => {
      isMounted = false;
      socket.off('owner_users_changed', handleOwnerUsersChanged);
      unsubscribe();
    };
  }, []);

  const handleSearchQueryChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const val = e.target.value;
    setSearchQuery(val);
    setUsersPage(1);
  };

  const filteredUsers = users
    .filter((u) => {
      const q = searchQuery.trim().toLowerCase();
      const userData = u as any;
      const matchesSearch =
        !q ||
        u.name.toLowerCase().includes(q) ||
        u.username.toLowerCase().includes(q) ||
        u.email.toLowerCase().includes(q) ||
        u.hurryId.toLowerCase().includes(q);
      const matchesRole = selectedRoleFilter === 'All Roles' || u.role.toUpperCase() === selectedRoleFilter.toUpperCase();
      const isBanned = Boolean(
        userData.isBanned || userData.isBlocked || /banned|blocked/i.test(String(userData.accountStatus || userData.state || ''))
      );
      const isOnline = Boolean(userData.isOnline || userData.online || userData.onlineStatus || userData.roomId || userData.currentRoomId);
      const matchesStatus =
        selectedUserStatusFilter === 'All' ||
        (selectedUserStatusFilter === 'Banned' && isBanned) ||
        (selectedUserStatusFilter === 'Online' && !isBanned && isOnline) ||
        (selectedUserStatusFilter === 'Offline' && !isBanned && !isOnline);
      return matchesSearch && matchesRole && matchesStatus;
    })
    .sort((a, b) => a.name.localeCompare(b.name, undefined, { sensitivity: 'base' }));

  const usersPageSize = 20;
  const usersPageCount = Math.max(1, Math.ceil(filteredUsers.length / usersPageSize));
  const paginatedUsers = filteredUsers.slice((usersPage - 1) * usersPageSize, usersPage * usersPageSize);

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
          <div
            className="flex items-center gap-3 px-6 py-3 text-[14px] font-bold text-white hover:bg-white/5 cursor-pointer transition-colors"
            onClick={() => setActiveTab('dashboard')}
          >
            <span className="text-[16px] drop-shadow-md">🏠</span>
            <span>Dashboard</span>
          </div>

          <SidebarCategory
            icon="👥"
            title="User Center"
            activeItem={activeTab}
            setActiveItem={setActiveTab}
            setIsSidebarOpen={setIsSidebarOpen}
            items={[
              { id: 'manage_users', label: 'Manage Users', icon: '👤' },
              { id: 'host_apps', label: 'App Staff', icon: '📝' },
            ]}
          />
          <SidebarCategory
            icon="🎙️"
            title="Live Rooms"
            activeItem={activeTab}
            setActiveItem={setActiveTab}
            setIsSidebarOpen={setIsSidebarOpen}
            items={[{ id: 'manage_rooms', label: 'Manage Rooms', icon: '📻' }]}
          />
          <SidebarCategory
            icon="🛒"
            title="Store"
            activeItem={activeTab}
            setActiveItem={setActiveTab}
            setIsSidebarOpen={setIsSidebarOpen}
            items={[
              { id: 'themes', label: 'Themes', icon: '🎨' },
              { id: 'special_ids', label: 'Special ID / Tags', icon: '💎' },
              { id: 'gift_catalog', label: 'Gift Catalog', icon: '🎁' },
            ]}
          />
          <SidebarCategory
            icon="💰"
            title="Economy"
            activeItem={activeTab}
            setActiveItem={setActiveTab}
            setIsSidebarOpen={setIsSidebarOpen}
            items={[
              { id: 'wallet', label: 'Master Wallet', icon: '💳' },
              { id: 'seller_center', label: 'Seller Center', icon: '🛒' },
              { id: 'revenue', label: 'Bean Revenue', icon: '📈' },
            ]}
          />
          <SidebarCategory
            icon="📁"
            title="Content"
            activeItem={activeTab}
            setActiveItem={setActiveTab}
            setIsSidebarOpen={setIsSidebarOpen}
            items={[
              { id: 'events', label: 'Events', icon: '🎪' },
              { id: 'banners', label: 'Banners', icon: '🖼️' },
            ]}
          />
          <SidebarCategory
            icon="🛡️"
            title="Moderation"
            activeItem={activeTab}
            setActiveItem={setActiveTab}
            setIsSidebarOpen={setIsSidebarOpen}
            items={[
              { id: 'feedback', label: 'User Feedback', icon: '💬' },
              { id: 'ai_chats', label: 'AI Chats', icon: '🤖' },
              { id: 'reports', label: 'Reports', icon: '🚫' },
              { id: 'bans', label: 'ID Ban', icon: '⛔' },
              { id: 'tickets', label: 'Private Chat', icon: '🎫' },
              { id: 'official_msg', label: 'Official Msg', icon: '📢' },
            ]}
          />
          <SidebarCategory
            icon="⚙️"
            title="Platform"
            activeItem={activeTab}
            setActiveItem={setActiveTab}
            setIsSidebarOpen={setIsSidebarOpen}
            items={[
              { id: 'analytics', label: 'Analytics', icon: '📊' },
              { id: 'agency', label: 'Agency Mgmt', icon: '🏢' },
            ]}
          />

          <SidebarCategory
            icon="🎮"
            title="Game Management"
            activeItem={activeTab}
            setActiveItem={setActiveTab}
            setIsSidebarOpen={setIsSidebarOpen}
            items={[
              { id: 'game_wild_party', label: 'Wild Party', icon: '🦁' },
              { id: 'game_dragon_battle', label: 'Dragon Battle', icon: '🐉' },
            ]}
          />

          <div
            className="flex items-center gap-3 px-6 py-3 text-[14px] font-bold text-white hover:bg-white/5 cursor-pointer transition-colors mt-2"
            onClick={() => setActiveTab('system')}
          >
            <span className="text-[16px] drop-shadow-md">🛠️</span>
            <span>System</span>
          </div>
        </nav>
      </aside>

      <main className="zyora-owner-main flex-1 flex flex-col h-full bg-[#f5f6f8] overflow-hidden md:pl-[260px]">
        {activeTab === 'dashboard' && (
          <Dashboard
            users={users}
            feedbacks={feedbacks}
            supportChats={supportChats}
            privateMessages={privateMessages}
            loadingUsers={loadingUsers}
            onNavigate={setActiveTab}
            userImageUrl={ownerUserImageUrl}
            apiBase={ROOM_API_BASE}
          />
        )}

        {activeTab === 'manage_users' && (
          <ManageUsers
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
          />
        )}

        {activeTab === 'host_apps' && (
          <AppStaffTab
            users={users}
            loadingUsers={loadingUsers}
            searchQuery={searchQuery}
            handleSearchQueryChange={handleSearchQueryChange}
            usersPage={usersPage}
            setUsersPage={setUsersPage}
          />
        )}

        {activeTab === 'manage_rooms' && <ManageRooms />}

        {activeTab === 'seller_center' && (
          <SellerCenterUsers
            onOpenUser={(seller) => {
              const matched = users.find((user: any) =>
                [user.id, user.uid, user.hurryId, user.appLongId, user.longId, user.accountId]
                  .filter(Boolean)
                  .some((value: any) => [seller.uid, seller.accountId, seller.id].filter(Boolean).includes(String(value)))
              );
              setSelectedManageUser(
                matched
                  ? { ...matched, coins: seller.coins }
                  : {
                      id: seller.id,
                      uid: seller.uid,
                      accountId: seller.accountId,
                      name: seller.name,
                      image: seller.image,
                      username: '',
                      email: '',
                      coins: seller.coins,
                      accountStatus: seller.active ? 'Active' : 'Inactive',
                    }
              );
              setActiveTab('manage_users');
            }}
          />
        )}

        {(activeTab === 'game_wild_party' || activeTab === 'game_dragon_battle') && (
          <GameManagementTab
            activeTab={activeTab}
            isLoggedIn={isLoggedIn}
            ownerSessionToken={ownerSessionToken}
          />
        )}

        {activeTab === 'themes' && <ThemesTab ownerKey={LEGACY_OWNER_API_KEY} />}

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
          <PrivateChatTab
            privateMessages={privateMessages}
            loadingPrivateMessages={loadingPrivateMessages}
          />
        )}

        {activeTab === 'ai_chats' && (
          <AiChatsTab supportChats={supportChats} daisyEnabled={daisyEnabled} />
        )}

        {activeTab === 'wallet' && (
          <MasterWalletTab
            masterWalletHistory={masterWalletHistory}
            setMasterWalletHistory={setMasterWalletHistory}
          />
        )}

        {activeTab === 'reports' && <Reports />}

        {activeTab === 'bans' && (
          <div className="h-full w-full overflow-y-auto">
            <OwnerBan />
          </div>
        )}

        {activeTab === 'feedback' && <FeedbackTab feedbacks={feedbacks} />}

        {activeTab === 'official_msg' && <OfficialMsgTab officialHistory={officialHistory} />}

        {activeTab === 'events' && (
          <EventsTab
            inviteBindRows={inviteBindRows}
            setInviteBindRows={setInviteBindRows}
            isLoggedIn={isLoggedIn}
          />
        )}

        {activeTab !== 'wallet' &&
          activeTab !== 'manage_users' &&
          activeTab !== 'game_wild_party' &&
          activeTab !== 'game_dragon_battle' &&
          activeTab !== 'themes' &&
          activeTab !== 'gift_catalog' &&
          activeTab !== 'special_ids' &&
          activeTab !== 'ai_chats' &&
          activeTab !== 'feedback' &&
          activeTab !== 'official_msg' &&
          activeTab !== 'reports' &&
          activeTab !== 'bans' &&
          activeTab !== 'tickets' &&
          activeTab !== 'dashboard' && (
            <div className="p-8 max-w-5xl mx-auto w-full">
              <div className="bg-white p-8 rounded-3xl shadow-sm border border-slate-100">
                <h2 className="text-xl font-bold text-slate-800 capitalize">{activeTab.replace(/_/g, ' ')}</h2>
                <p className="text-slate-500 mt-2">This section is active and ready for configuration.</p>
              </div>
            </div>
          )}
      </main>

      <OwnerUserModals
        isTagModalOpen={isTagModalOpen}
        setIsTagModalOpen={setIsTagModalOpen}
        selectedTagUserData={selectedTagUserData}
        setSelectedTagUserData={setSelectedTagUserData}
        isUserProfileEditOpen={isUserProfileEditOpen}
        setIsUserProfileEditOpen={setIsUserProfileEditOpen}
        editedUserName={editedUserName}
        setEditedUserName={setEditedUserName}
        editedUserImage={editedUserImage}
        setEditedUserImage={setEditedUserImage}
        setUsers={setUsers}
      />
    </div>
  );
}

