'use client';

import React, { useEffect, useMemo, useState } from 'react';
import { Search, X } from 'lucide-react';
import { apiUrl } from '@/src/lib/api';

type AssetType =
  | 'Chat bubble'
  | 'Voice'
  | 'Theme'
  | 'Frame'
  | 'Vehicle'
  | 'Level Entry'
  | 'Level Frame'
  | 'Level Medal'
  | 'Family Reward'
  | 'Daily Check-in'
  | 'Profile Tag';

type Asset = {
  id: string;
  name: string;
  tab: string;
  image: string;
  video?: string;
  type: AssetType;
  source?: 'zyora';
};

const RENDER_API_BASE = 'https://zyora-server-emo9.onrender.com';
const ASSET_BASE = 'https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/';
const HISTORY_PAGE_SIZE = 20;

const ASSETS: Asset[] = [
  { id: 'c1', name: 'Hi~ Welcome', tab: 'Chat Bubble', type: 'Chat bubble', image: '' },
  { id: 'c2', name: 'Royal Trophy', tab: 'Chat Bubble', type: 'Chat bubble', image: '' },
  { id: 'tag-head', name: 'Official Head', tab: 'Public Profile Tags', type: 'Profile Tag', image: 'file_000000005c388246a5d95dba880d7eb9.png', source: 'zyora' },
  { id: 'tag-official', name: 'Official', tab: 'Public Profile Tags', type: 'Profile Tag', image: 'IMG_20261027_102250.png', source: 'zyora' },
  { id: 'tag-admin', name: 'Admin', tab: 'Public Profile Tags', type: 'Profile Tag', image: 'IMG_20261027_114117.png', source: 'zyora' },
  { id: 'tag-service', name: 'Service', tab: 'Public Profile Tags', type: 'Profile Tag', image: 'IMG_20261027_102207.png', source: 'zyora' },
  { id: 'tag-host', name: 'Host', tab: 'Public Profile Tags', type: 'Profile Tag', image: 'IMG_20261028_154914.png', source: 'zyora' },
  { id: 'tag-seller', name: 'Coin Seller', tab: 'Public Profile Tags', type: 'Profile Tag', image: 'IMG_20261027_105359.png', source: 'zyora' },
  { id: 'tag-vip', name: 'VIP', tab: 'Public Profile Tags', type: 'Profile Tag', image: 'IMG_20261027_102250.png', source: 'zyora' },
  { id: 'tag-premium', name: 'Premium', tab: 'Public Profile Tags', type: 'Profile Tag', image: 'IMG_20261027_102250.png', source: 'zyora' },
  { id: 'vw1', name: 'Emerald Wave', tab: 'Voice', type: 'Voice', image: '' },
  { id: 't1', name: 'Seafood', tab: 'Theme', type: 'Theme', image: 'IMG-20260904-WA0004.jpg' },
  { id: 't2', name: 'Night Sky', tab: 'Theme', type: 'Theme', image: 'IMG-20260904-WA0005.jpg' },
  { id: 't3', name: 'Seafood', tab: 'Theme', type: 'Theme', image: 'IMG-20260904-WA0006.jpg' },
  { id: 't4', name: 'Night Sky', tab: 'Theme', type: 'Theme', image: 'IMG-20260904-WA0007.jpg' },
  { id: 't5', name: 'Seafood', tab: 'Theme', type: 'Theme', image: 'IMG-20260904-WA0040.jpg' },
  { id: 't6', name: 'Night Sky', tab: 'Theme', type: 'Theme', image: 'IMG-20260904-WA0041.jpg' },
  { id: 't7', name: 'Painted Skies', tab: 'Theme', type: 'Theme', image: 'IMG_20261024-WA0021.jpg' },
  { id: 't8', name: 'Solace nature', tab: 'Theme', type: 'Theme', image: 'IMG_20261024-WA0022.jpg' },
  { id: 't9', name: 'Time light', tab: 'Theme', type: 'Theme', image: 'IMG_20261024-WA0023.jpg' },
  { id: 'a1', name: 'Crown Wings', tab: 'Avatar Frame', type: 'Frame', image: 'IMG_20261021_192009.png', video: 'VID_20260905_024534_955_bsl.mp4' },
  { id: 'a2', name: 'Host Wings', tab: 'Avatar Frame', type: 'Frame', image: 'IMG_20261021_192044.png', video: 'VID_20260905_024726_660_bsl.mp4' },
  { id: 'a3', name: 'Mystic Wings', tab: 'Avatar Frame', type: 'Frame', image: 'file_00000000c67c81fba9294a82cd14d3ca.png', video: 'VID_20260905_083446_619_bsl.mp4' },
  { id: 'a4', name: 'Ninja Neo', tab: 'Avatar Frame', type: 'Frame', image: 'file_00000000b8048211813166b471b0cdf6.png' },
  { id: 'a5', name: 'Gemshine', tab: 'Avatar Frame', type: 'Frame', image: 'file_00000000a77c8211a913aef88c4d9a4d.png' },
  { id: 'a6', name: 'Love Beat', tab: 'Avatar Frame', type: 'Frame', image: 'file_00000000445482119241b60988ca201a.png' },
  { id: 'a7', name: 'Golden Aura', tab: 'Avatar Frame', type: 'Frame', image: 'file_00000000406482119e4e67fbbe323a54.png' },
  { id: 'a8', name: 'Happy birthday', tab: 'Avatar Frame', type: 'Frame', image: 'file_00000000c21482118a018264cecee76c.png', video: 'gemini_generated_video_c02dfa3d~2.mp4' },
  { id: 'a9', name: 'Official Frame', tab: 'Avatar Frame', type: 'Frame', image: 'IMG_20261126_214336.png', video: 'VID_20261126_065126_533_bsl.mp4', source: 'zyora' },
  { id: 'v1', name: 'Leopard Roar', tab: 'Vehicle', type: 'Vehicle', image: 'IMG_20261023_124625.png', video: 'VID_20260905_095157_269_bsl.mp4' },
  { id: 'v10', name: 'Shadow Beast', tab: 'Vehicle', type: 'Vehicle', image: 'file_0000000009a482118ab17c8d0629d193.png', video: 'Screenrecorder-2026-10-23-16-01-27-317~2.mp4' },
  { id: 'v2', name: 'Speedster', tab: 'Vehicle', type: 'Vehicle', image: 'IMG_20261023_125302.png', video: 'alioss_19_2025090317293759938~2.mp4' },
  { id: 'v3', name: 'Blaze Runner', tab: 'Vehicle', type: 'Vehicle', image: 'IMG_20261023_125318.png', video: 'alioss_19_2025120517555513292~2.mp4' },
  { id: 'v4', name: 'Star Rider', tab: 'Vehicle', type: 'Vehicle', image: 'IMG_20261023_125335.png', video: 'alioss_19_2025121720314422497~2.mp4' },
  { id: 'v5', name: 'Sky Drift', tab: 'Vehicle', type: 'Vehicle', image: 'IMG_20261023_125357.png', video: 'alioss_19_2026021110563339968~2.mp4' },
  { id: 'v6', name: 'Neon Flash', tab: 'Vehicle', type: 'Vehicle', image: 'IMG_20261023_125133.png', video: 'alioss_16_2025092202374953873~2.mp4' },
  { id: 'v7', name: 'Royal Cruiser', tab: 'Vehicle', type: 'Vehicle', image: 'IMG_20261023_125152.png', video: 'alioss_16_2025080802251364763~2.mp4' },
  { id: 'v8', name: 'Shadow Wing', tab: 'Vehicle', type: 'Vehicle', image: 'IMG_20261023_125210.png', video: 'alioss_16_2025092202291646319~2.mp4' },
  { id: 'v9', name: 'Galaxy Surfer', tab: 'Vehicle', type: 'Vehicle', image: 'IMG_20261023_125416.png', video: 'alioss_17_2025041211424496804~2.mp4' },

  // Level page rewards (same images and previews used by native Level.kt).
  { id: 'le25', name: 'Lv.25 Entry', tab: 'Vehicle', type: 'Level Entry', image: 'IMG_20261025_124343.png', video: 'alioss_16_2025080802181154988~2.mp4', source: 'zyora' },
  { id: 'le45', name: 'Lv.45 Entry', tab: 'Vehicle', type: 'Level Entry', image: 'IMG_20261025_124403.png', video: 'alioss_17_2025110614082840769~2.mp4', source: 'zyora' },
  { id: 'le60', name: 'Lv.60 Entry', tab: 'Vehicle', type: 'Level Entry', image: 'IMG_20261025_124423.png', video: 'alioss_17_2025111717234047534~2.mp4', source: 'zyora' },
  { id: 'le75', name: 'Lv.75 Entry', tab: 'Vehicle', type: 'Level Entry', image: 'IMG_20261025_124548.png', video: 'alioss_17_2025110916541444937~2.mp4', source: 'zyora' },
  { id: 'le90', name: 'Lv.90 Entry', tab: 'Vehicle', type: 'Level Entry', image: 'IMG_20261025_124608.png', video: 'alioss_17_2025103016391722282~2.mp4', source: 'zyora' },
  { id: 'lf5', name: 'Lv.5 Frame', tab: 'Avatar Frame', type: 'Level Frame', image: 'IMG_20261025_135250.png', source: 'zyora' },
  { id: 'lf10', name: 'Lv.10 Frame', tab: 'Avatar Frame', type: 'Level Frame', image: 'IMG_20261025_135305.png', source: 'zyora' },
  { id: 'lf25', name: 'Lv.25 Frame', tab: 'Avatar Frame', type: 'Level Frame', image: 'IMG_20261025_135331.png', source: 'zyora' },
  { id: 'lf40', name: 'Lv.40 Frame', tab: 'Avatar Frame', type: 'Level Frame', image: 'IMG_20261025_135358.png', source: 'zyora' },
  { id: 'lf55', name: 'Lv.55 Frame', tab: 'Avatar Frame', type: 'Level Frame', image: 'IMG_20261025_135714.png', source: 'zyora' },
  { id: 'lf80', name: 'Lv.80 Frame', tab: 'Avatar Frame', type: 'Level Frame', image: 'IMG_20261025_135736.png', source: 'zyora' },
  { id: 'lf100', name: 'Lv.100 Frame', tab: 'Avatar Frame', type: 'Level Frame', image: 'IMG_20261025_140657.png', source: 'zyora' },
  { id: 'lm5', name: 'Lv.5 Medal', tab: 'Medal', type: 'Level Medal', image: 'IMG_20261024_153426.png', video: '1000220021-background.mp4', source: 'zyora' },
  { id: 'lm15', name: 'Lv.15 Medal', tab: 'Medal', type: 'Level Medal', image: 'file_00000000bd988211840a0dcbe09101ee.png', video: '1000220022-background.mp4', source: 'zyora' },
  { id: 'lm30', name: 'Lv.30 Medal', tab: 'Medal', type: 'Level Medal', image: 'IMG_20261024_153407.png', video: '1000220023-background.mp4', source: 'zyora' },
  { id: 'lm50', name: 'Lv.50 Medal', tab: 'Medal', type: 'Level Medal', image: 'IMG_20261024_153322.png', video: '1000220024-background.mp4', source: 'zyora' },
  { id: 'lm65', name: 'Lv.65 Medal', tab: 'Medal', type: 'Level Medal', image: 'IMG_20261024_153346.png', video: '1000220025-background.mp4', source: 'zyora' },
  { id: 'lm75', name: 'Lv.75 Medal', tab: 'Medal', type: 'Level Medal', image: 'IMG_20261024_153248.png', video: '1000220026-background.mp4', source: 'zyora' },
  { id: 'lm90', name: 'Lv.90 Medal', tab: 'Medal', type: 'Level Medal', image: 'IMG_20261024_153322.png', video: '1000220027-background.mp4', source: 'zyora' },

  // Family leaderboard rewards.
  { id: 'fr1f', name: 'Family TOP1 Frame 7 Days', tab: 'Avatar Frame', type: 'Family Reward', image: 'IMG_20261117_222458.png', video: 'VID_20261119_100449_690_bsl.mp4', source: 'zyora' },
  { id: 'fr1m', name: 'Family TOP1 Medal 7 Days', tab: 'Medal', type: 'Family Reward', image: 'IMG_20261117_210225.png', source: 'zyora' },
  { id: 'fr1t', name: 'Family TOP1 Tag 7 Days', tab: 'Family Tag', type: 'Family Reward', image: 'IMG_20261117_193617.png', source: 'zyora' },
  { id: 'fr1e', name: 'Family TOP1 Entry 7 Days', tab: 'Vehicle', type: 'Family Reward', image: 'IMG_20260918_141104.jpg', video: 'gemini_generated_video_e407ad86~2.mp4', source: 'zyora' },
  { id: 'fr1c', name: 'Family TOP1 5 Lakh Coins', tab: 'Family Reward', type: 'Family Reward', image: 'file_00000000b2d481fd8cd233482dbeb9ef.png', source: 'zyora' },
  { id: 'fr1th', name: 'Family TOP1 Room Theme 7 Days', tab: 'Theme', type: 'Family Reward', image: 'IMG-20260914-WA0043.jpg', source: 'zyora' },
  { id: 'fr2f', name: 'Family TOP2 Frame 7 Days', tab: 'Avatar Frame', type: 'Family Reward', image: 'IMG_20261117_222526.png', video: 'VID_20261119_100523_352_bsl.mp4', source: 'zyora' },
  { id: 'fr2m', name: 'Family TOP2 Medal 7 Days', tab: 'Medal', type: 'Family Reward', image: 'IMG_20261117_210250.png', source: 'zyora' },
  { id: 'fr2t', name: 'Family TOP2 Tag 7 Days', tab: 'Family Tag', type: 'Family Reward', image: 'IMG_20261117_193700.png', source: 'zyora' },
  { id: 'fr2th', name: 'Family TOP2 Room Theme 7 Days', tab: 'Theme', type: 'Family Reward', image: 'IMG-20260914-WA0045.jpg', source: 'zyora' },
  { id: 'fr3f', name: 'Family TOP3 Frame 7 Days', tab: 'Avatar Frame', type: 'Family Reward', image: 'IMG_20261117_222701.png', video: 'VID_20261119_100548_604_bsl.mp4', source: 'zyora' },
  { id: 'fr3m', name: 'Family TOP3 Medal 7 Days', tab: 'Medal', type: 'Family Reward', image: 'IMG_20261117_210313.png', source: 'zyora' },
  { id: 'fr3t', name: 'Family TOP3 Tag 7 Days', tab: 'Family Tag', type: 'Family Reward', image: 'IMG_20261117_193640.png', source: 'zyora' },
  { id: 'fr3th', name: 'Family TOP3 Room Theme 7 Days', tab: 'Theme', type: 'Family Reward', image: 'IMG-20260914-WA0046.jpg', source: 'zyora' },
  { id: 'fr410f', name: 'Family TOP4-10 Frame 3 Days', tab: 'Avatar Frame', type: 'Family Reward', image: 'IMG_20261117_222718.png', video: 'VID_20261119_100632_615_bsl.mp4', source: 'zyora' },
  { id: 'fr410m', name: 'Family TOP4-10 Medal 3 Days', tab: 'Medal', type: 'Family Reward', image: 'IMG_20261117_210200.png', source: 'zyora' },

  // Daily check-in rewards, including the Day 3 x2 reward and Days 5-7 bonus items.
  { id: 'dc1coin', name: 'Daily Check-in Coins', tab: 'Daily Check-in', type: 'Daily Check-in', image: 'file_00000000b2d481fd8cd233482dbeb9ef.png', source: 'zyora' },
  { id: 'dc3x2', name: 'Daily Check-in Day 3 ×2 Days', tab: 'Daily Check-in', type: 'Daily Check-in', image: 'file_00000000882882088d745d793bd43e06.png', source: 'zyora' },
  { id: 'dc5', name: 'Daily Check-in Day 5 ×1 Day', tab: 'Daily Check-in', type: 'Daily Check-in', image: 'IMG_20260903_141944.png', source: 'zyora' },
  { id: 'dc6', name: 'Daily Check-in Day 6 ×2 Days', tab: 'Daily Check-in', type: 'Daily Check-in', image: 'IMG-20260903-WA0076.jpg', source: 'zyora' },
  { id: 'dc7a', name: 'Daily Check-in Day 7 ×3 Days', tab: 'Daily Check-in', type: 'Daily Check-in', image: 'file_0000000044388211996656afc9ce9c03.png', source: 'zyora' },
  { id: 'dc7b', name: 'Daily Check-in Day 7 Bonus ×3 Days', tab: 'Daily Check-in', type: 'Daily Check-in', image: 'IMG-20260903-WA0077.jpg', source: 'zyora' },
];

function StoreChatBubblePreview({ itemId, className = 'h-12 w-28' }: { itemId: string; className?: string }) {
  const asset = (file: string) => ASSET_BASE + file;
  if (itemId === 'c2') {
    return (
      <svg viewBox="0 0 100 40" preserveAspectRatio="none" className={className} role="img" aria-label="Royal Trophy chat bubble">
        <defs>
          <linearGradient id="royalBody" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0" stopColor="#390501"/><stop offset=".35" stopColor="#520902"/><stop offset=".72" stopColor="#6B1003"/><stop offset="1" stopColor="#7D1605"/>
          </linearGradient>
          <linearGradient id="royalGold" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0" stopColor="#FFF0A6"/><stop offset=".18" stopColor="#FCD34D"/><stop offset=".5" stopColor="#D98718"/><stop offset=".82" stopColor="#EFA826"/><stop offset="1" stopColor="#FDE68A"/>
          </linearGradient>
          <linearGradient id="royalShine" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0" stopColor="#FFFCE0" stopOpacity=".78"/><stop offset=".25" stopColor="#FFFCE0" stopOpacity="0"/><stop offset=".78" stopColor="#FFFCE0" stopOpacity="0"/><stop offset="1" stopColor="#FFF5BA" stopOpacity=".52"/>
          </linearGradient>
          <radialGradient id="royalGlow"><stop stopColor="#9C1D07" stopOpacity=".34"/><stop offset="1" stopColor="#9C1D07" stopOpacity="0"/></radialGradient>
        </defs>
        <rect x="7.5" y="6.8" width="85" height="27.2" rx="7.62" fill="none" stroke="#F59E0B" strokeOpacity=".22" strokeWidth="4.5"/>
        <rect x="7.5" y="6.8" width="85" height="27.2" rx="7.62" fill="url(#royalBody)"/>
        <rect x="7.5" y="6.8" width="85" height="27.2" rx="7.62" fill="url(#royalGlow)"/>
        <rect x="8.8" y="8.1" width="82.4" height="24.6" rx="6.6" fill="none" stroke="#180200" strokeOpacity=".33" strokeWidth="1.2"/>
        <rect x="7.5" y="6.8" width="85" height="27.2" rx="7.62" fill="none" stroke="url(#royalGold)" strokeWidth="1.31"/>
        <rect x="8.2" y="7.5" width="83.6" height="25.8" rx="6.9" fill="none" stroke="url(#royalShine)" strokeWidth=".42"/>
        <text x="50" y="23.4" textAnchor="middle" fill="white" fontSize="7.5" fontWeight="400" style={{filter:'drop-shadow(0 1px 1.5px #000)'}}>Hi~ Welcome</text>
        <image href={asset('IMG_20261130_221446.png')} x="0" y="0" width="28" height="18" preserveAspectRatio="xMidYMid meet"/>
        <image href={asset('IMG_20261130_221503.png')} x="0" y="24" width="31" height="16" preserveAspectRatio="xMidYMid meet"/>
        <image href={asset('IMG_20261130_221544.png')} x="77" y="2" width="19" height="17" preserveAspectRatio="xMidYMid meet"/>
        <image href={asset('IMG_20261130_221524.png')} x="70" y="18" width="25" height="22" preserveAspectRatio="xMidYMid meet"/>
      </svg>
    );
  }
  return (
    <svg viewBox="0 0 100 40" preserveAspectRatio="none" className={className} role="img" aria-label="Hi Welcome pink heart chat bubble">
      <defs>
        <linearGradient id="pinkPill" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#F393A7"/><stop offset=".16" stopColor="#E76B88"/><stop offset=".5" stopColor="#D73A64"/><stop offset=".82" stopColor="#C41B47"/><stop offset="1" stopColor="#B0113A"/>
        </linearGradient>
        <linearGradient id="pinkRim" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#FFF2F6" stopOpacity=".92"/><stop offset=".35" stopColor="#FFB5C8" stopOpacity=".68"/><stop offset=".75" stopColor="#E84C73" stopOpacity=".5"/><stop offset="1" stopColor="#FF8FAB" stopOpacity=".62"/>
        </linearGradient>
        <linearGradient id="pinkGloss" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="white" stopOpacity=".42"/><stop offset=".45" stopColor="white" stopOpacity=".12"/><stop offset="1" stopColor="white" stopOpacity="0"/>
        </linearGradient>
        <linearGradient id="heartGloss" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#FFF0F5"/><stop offset=".42" stopColor="#FF8FAB"/><stop offset="1" stopColor="#C9184A"/>
        </linearGradient>
        <filter id="pinkShadow" x="-30%" y="-30%" width="160%" height="180%"><feGaussianBlur stdDeviation="1.2"/></filter>
      </defs>
      <rect x="4" y="8.1" width="85" height="27.2" rx="13.6" fill="#C9184A" opacity=".22" filter="url(#pinkShadow)"/>
      <rect x="3.5" y="7.6" width="85" height="27.2" rx="13.6" fill="url(#pinkPill)"/>
      <rect x="3.5" y="7.6" width="85" height="27.2" rx="13.6" fill="none" stroke="url(#pinkRim)" strokeWidth=".9"/>
      <rect x="8" y="8.6" width="76" height="12.5" rx="6" fill="url(#pinkGloss)"/>
      <rect x="8" y="27" width="76" height="5.5" rx="3" fill="#FF99B4" opacity=".22"/>
      <text x="46" y="24.1" textAnchor="middle" fill="white" fontSize="7.5" fontWeight="400" style={{filter:'drop-shadow(0 1px 1.5px #800F2F)'}}>Hi~ Welcome</text>
      <path d="M83 3 C78 -1 72 3 74 8 C75 11 81 15 84 17 C87 14 93 9 92 5 C91 1 86 0 83 3Z" fill="url(#heartGloss)" stroke="#FFE2EA" strokeWidth=".55"/>
      <path d="M88 19 C83 14 76 18 78 24 C79 28 86 33 90 35 C94 31 99 25 97 21 C96 17 91 16 88 19Z" fill="url(#heartGloss)" stroke="#FFD0DE" strokeWidth=".55"/>
      <path d="M76 6 C73 4 70 6 71 9 C72 11 75 13 77 14 C79 12 82 9 81 7 C80 5 78 5 76 6Z" fill="url(#heartGloss)"/>
      <path d="M91 11 C88 9 85 11 86 14 C87 16 90 18 92 19 C94 17 97 14 96 12 C95 10 93 10 91 11Z" fill="url(#heartGloss)"/>
    </svg>
  );
}

function StoreVoiceWavePreview({ className = 'h-12 w-12' }: { className?: string }) {
  return <svg viewBox="0 0 100 100" className={className} aria-label="Emerald Wave" role="img">
    <defs>
      <radialGradient id="emeraldHalo"><stop offset="44%" stopColor="#00E676" stopOpacity="0"/><stop offset="62%" stopColor="#00E676" stopOpacity=".35"/><stop offset="84%" stopColor="#059669" stopOpacity=".25"/><stop offset="100%" stopColor="#064E3B" stopOpacity="0"/></radialGradient>
      <filter id="emeraldGlow"><feGaussianBlur stdDeviation="2.2" result="blur"/><feMerge><feMergeNode in="blur"/><feMergeNode in="SourceGraphic"/></feMerge></filter>
    </defs>
    <circle cx="50" cy="50" r="48" fill="url(#emeraldHalo)"/>
    {[29,34,39].map((r,i)=><circle key={r} cx="50" cy="50" r={r} fill="none" stroke={i===0?'#00E676':i===1?'#34D399':'#86EFAC'} strokeWidth={i===0?3.8:2.2} opacity={i===0?.72:.86} strokeDasharray={i===1?'3 2':undefined} filter="url(#emeraldGlow)"/>)}
    {Array.from({length:10},(_,i)=>{const a=(i*36-90)*Math.PI/180;const x=50+42*Math.cos(a),y=50+42*Math.sin(a);return <circle key={i} cx={x} cy={y} r={i%2?1.4:2.1} fill={i%3?'#69F0AE':'#FFEA00'} opacity=".9"/>;})}
  </svg>;
}

function ProfileTagPreview({ image, name }: { image: string; name: string }) {
  return <img src={ASSET_BASE + image} alt={name} title={name} className="h-7 max-w-[112px] object-contain" />;
}

function extractSpecialIdCandidate(rawInput: string): string | null {
  const trimmed = rawInput.trim();
  if (!trimmed) return null;
  // Direct numeric Special ID (3 to 15 digits, so chat bubbles 1-6 don't collide)
  if (/^\d{3,15}$/.test(trimmed)) return trimmed;
  // Prefixed like "Special ID 7777", "Special ID: 7777", "VIP ID 8888", "ID 9999"
  const prefixed = trimmed.match(/^(?:special\s*id|vip\s*id|id)\s*[:#-]?\s*(\d{2,15})$/i);
  return prefixed ? prefixed[1] : null;
}

function resolveRenderAvatarUrl(rawValue: unknown): string {
  const raw = String(rawValue ?? '').trim();
  if (!raw || raw === 'null' || raw === 'undefined') {
    return `${RENDER_API_BASE}/default-avatar.png`;
  }
  if (/^(https?:|data:|blob:)/i.test(raw)) {
    return raw.replace(/^http:\/\/zyora-server-emo9\.onrender\.com/i, RENDER_API_BASE);
  }
  if (raw.startsWith('//')) {
    return `https:${raw}`;
  }
  if (raw.startsWith('/')) {
    return `${RENDER_API_BASE}${raw}`;
  }
  return `${RENDER_API_BASE}/${raw}`;
}

function pickUserAvatar(record: any, directory: any[] = []): string {
  const direct =
    record?.avatar ||
    record?.image ||
    record?.dp ||
    record?.photo ||
    record?.photoURL ||
    record?.photoUrl ||
    record?.avatarUrl ||
    record?.profileImage ||
    record?.profileImageUrl ||
    record?.userPhoto ||
    record?.picture ||
    '';

  if (String(direct).trim() && String(direct).trim() !== 'null') {
    return resolveRenderAvatarUrl(direct);
  }

  const targetIds = [record?.accountId, record?.uid, record?.userId, record?.id]
    .filter(Boolean)
    .map((v) => String(v));

  if (targetIds.length && Array.isArray(directory) && directory.length) {
    const matched = directory.find((u) =>
      [u?.accountId, u?.hurryId, u?.longId, u?.uid, u?.id, u?._id]
        .filter(Boolean)
        .some((v) => targetIds.includes(String(v)))
    );
    const matchedImg =
      matched?.image ||
      matched?.avatar ||
      matched?.dp ||
      matched?.photoURL ||
      matched?.photoUrl ||
      matched?.profileImage ||
      '';
    if (String(matchedImg).trim()) {
      return resolveRenderAvatarUrl(matchedImg);
    }
  }

  return `${RENDER_API_BASE}/default-avatar.png`;
}

function UserAvatar({
  src,
  name,
  className = 'h-9 w-9',
}: {
  src: string;
  name?: string;
  className?: string;
}) {
  const [imgSrc, setImgSrc] = useState(src);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setImgSrc(src);
    setFailed(false);
  }, [src]);

  if (failed) {
    return (
      <div
        className={`${className} shrink-0 rounded-full border border-slate-200 bg-slate-100 flex items-center justify-center text-xs font-bold text-[#197477]`}
      >
        {(name || 'U').trim().charAt(0).toUpperCase()}
      </div>
    );
  }

  return (
    <img
      src={imgSrc}
      alt={name || ''}
      className={`${className} shrink-0 rounded-full border border-slate-200 bg-slate-100 object-cover`}
      onError={() => {
        const fallback = `${RENDER_API_BASE}/default-avatar.png`;
        if (imgSrc !== fallback) {
          setImgSrc(fallback);
        } else {
          setFailed(true);
        }
      }}
    />
  );
}

export default function OwnerAssetsPanel({ ownerSessionToken, users = [] }: { ownerSessionToken: string; users?: any[] }) {
  const [userQuery, setUserQuery] = useState('');
  const [user, setUser] = useState<any>(null);
  const [selected, setSelected] = useState<Asset | null>(null);
  const [selectedSpecialId, setSelectedSpecialId] = useState<string | null>(null);
  const [assetNameQuery, setAssetNameQuery] = useState('');
  const [showAssetResults, setShowAssetResults] = useState(false);
  const [days, setDays] = useState('30');
  // Title format: "Emerald Wave, Popular, New" (asset first, then tags).
  const titleParts = useMemo(() => assetNameQuery.split(',').map((part) => part.trim()).filter(Boolean), [assetNameQuery]);
  const selectedTags = useMemo(() => Array.from(new Set(titleParts.slice(1))).slice(0, 8), [titleParts]);
  const [history, setHistory] = useState<any[]>([]);
  const [historyPage, setHistoryPage] = useState(1);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');

  const assetUrl = (asset: Asset) =>
    (asset.source === 'zyora'
      ? 'https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/'
      : ASSET_BASE) + asset.image;

  // Match across ALL assets when typing in Title input
  const matchingAssets = useMemo(() => {
    const query = (titleParts[0] || '').toLowerCase();
    if (!query) return [];
    return ASSETS.filter(
      (asset) =>
        asset.name.toLowerCase().includes(query) ||
        asset.tab.toLowerCase().includes(query) ||
        asset.type.toLowerCase().includes(query)
    );
  }, [titleParts]);

  const exactMatchedAsset = useMemo(() => {
    const query = (titleParts[0] || '').toLowerCase();
    if (!query) return null;
    return ASSETS.find((asset) => asset.name.toLowerCase() === query) || null;
  }, [titleParts]);

  const specialIdCandidate = useMemo(
    () => extractSpecialIdCandidate(titleParts[0] || ''),
    [assetNameQuery]
  );

  const isTypingSpecialIdWord = useMemo(
    () => /^(special|vip)/i.test((titleParts[0] || '').trim()) && !specialIdCandidate,
    [titleParts, specialIdCandidate]
  );

  const activeAsset = selected || exactMatchedAsset;
  const activeSpecialId = selectedSpecialId || (!activeAsset ? specialIdCandidate : null);
  const canSend = Boolean(user && (activeAsset || activeSpecialId));

  const loadHistory = async () => {
    try {
      const response = await fetch(apiUrl('/api/owner/assets/sent'), {
        headers: { Authorization: `Bearer ${ownerSessionToken}` },
        cache: 'no-store',
      });
      if (response.ok) {
        const data = await response.json();
        setHistory(Array.isArray(data.items) ? data.items : []);
      }
    } catch {
      /* keep last visible history */
    }
  };

  useEffect(() => {
    void loadHistory();
  }, [ownerSessionToken]);

  useEffect(() => {
    const query = userQuery.trim();
    if (!/^\d{4,20}$/.test(query)) {
      setUser(null);
      return;
    }
    let active = true;
    const timer = window.setTimeout(async () => {
      try {
        const response = await fetch(apiUrl('/api/seller/user/' + encodeURIComponent(query)), {
          cache: 'no-store',
        });
        const data = await response.json();
        if (!active) return;
        if (response.ok && data.user) {
          setUser(data.user);
        } else {
          setUser(null);
        }
      } catch {
        if (active) setUser(null);
      }
    }, 250);
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [userQuery]);

  const totalHistoryPages = Math.max(1, Math.ceil(history.length / HISTORY_PAGE_SIZE));
  const safeHistoryPage = Math.min(historyPage, totalHistoryPages);
  const paginatedHistory = useMemo(() => {
    const start = (safeHistoryPage - 1) * HISTORY_PAGE_SIZE;
    return history.slice(start, start + HISTORY_PAGE_SIZE);
  }, [history, safeHistoryPage]);

  const sendAsset = async () => {
    if (!user?.accountId || (!activeAsset && !activeSpecialId) || !/^\d{1,4}$/.test(days) || Number(days) < 1 || Number(days) > 3650) {
      setNotice('Select a user, asset or Special ID and valid days (1–3650).');
      return;
    }
    setBusy(true);
    setNotice('');
    try {
      const payload = activeAsset
        ? {
            recipientAccountId: user.accountId,
            itemId: activeAsset.id,
            name: activeAsset.name,
            tab: activeAsset.tab,
            image: activeAsset.image,
            video: activeAsset.video || '',
            tags: selectedTags,
            days: Number(days),
          }
        : {
            recipientAccountId: user.accountId,
            itemId: `special_id_${activeSpecialId}`,
            name: String(activeSpecialId),
            tab: 'Special ID',
            specialId: String(activeSpecialId),
            vipId: String(activeSpecialId),
            vipIdDays: Number(days),
            image: '',
            video: '',
            days: Number(days),
          };

      const response = await fetch(apiUrl('/api/owner/assets/grant'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${ownerSessionToken}` },
        body: JSON.stringify(payload),
      });
      const data = await response.json();
      if (!response.ok || !data.success) throw new Error(data.error || 'Could not send item');
      setNotice(
        data.notification === 'delivered'
          ? `${activeAsset ? 'Asset' : 'Special ID'} sent successfully. Zyora System message delivered.`
          : data.notification === 'queued'
          ? `${activeAsset ? 'Asset' : 'Special ID'} sent successfully. Zyora System message queued.`
          : `${activeAsset ? 'Asset' : 'Special ID'} granted, but System message could not be queued. Check Render Redis connection.`
      );
      setHistoryPage(1);
      await loadHistory();
    } catch (error: any) {
      setNotice(error?.message || 'Could not send item.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="w-full max-w-none rounded-xl border border-slate-200 bg-white p-5 shadow-sm md:p-6">
      <div className="space-y-4">
        {/* Top Search Input */}
        <div className="space-y-1.5">
          <label className="block text-xs font-bold text-slate-600" htmlFor="owner-asset-user-search">
            Search User ID
          </label>
          <div className="relative w-full max-w-md">
            <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              id="owner-asset-user-search"
              value={userQuery}
              onChange={(event) => setUserQuery(event.target.value)}
              placeholder="Search User ID..."
              inputMode="numeric"
              className="h-11 w-full rounded-lg border border-slate-200 bg-slate-50 pl-10 pr-9 text-sm font-medium text-slate-900 placeholder:text-slate-400 outline-none transition-colors focus:border-[#197477] focus:bg-white"
            />
            {userQuery && (
              <button
                type="button"
                aria-label="Clear search"
                onClick={() => {
                  setUserQuery('');
                  setUser(null);
                }}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded-full p-1 text-slate-400 hover:bg-slate-200/70 hover:text-slate-700"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            )}
          </div>
        </div>

        {/* Selected User Preview with Render DP URL */}
        {user && (
          <div className="flex items-center gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-3 max-w-md">
            <UserAvatar src={pickUserAvatar(user, users)} name={user.name} className="h-10 w-10" />
            <div className="min-w-0">
              <div className="truncate text-sm font-bold text-slate-800">{user.name}</div>
              <div className="text-xs text-slate-500">ID: {user.accountId}</div>
            </div>
          </div>
        )}

        {/* Unified Title Input: Asset Name OR Special ID */}
        <div className="space-y-2">
          <label className="block text-xs font-bold text-slate-600" htmlFor="owner-asset-title">
            Title
          </label>
          <div className="relative flex w-full max-w-md items-center rounded-lg border border-slate-200 bg-slate-50 px-3 focus-within:border-[#197477] focus-within:bg-white">
            {selected && (selected.type === 'Chat bubble' ? (
              <StoreChatBubblePreview itemId={selected.id} className="mr-2.5 h-8 w-12 shrink-0" />
            ) : selected.type === 'Voice' ? (
              <StoreVoiceWavePreview className="mr-2.5 h-8 w-8 shrink-0" />
            ) : selected.type === 'Profile Tag' ? (
              <ProfileTagPreview image={selected.image} name={selected.name} />
            ) : selected.image ? (
              <img src={assetUrl(selected)} alt={selected.name} className="mr-2.5 h-8 w-8 shrink-0 rounded-md border border-slate-200 bg-white object-contain p-0.5" />
            ) : (
              <span className="mr-2.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-[#062E24] shadow-[0_0_10px_rgba(16,185,129,.35)]" aria-label="Emerald Wave">
                <svg viewBox="0 0 32 32" className="h-7 w-7" role="img" aria-hidden="true">
                  <circle cx="16" cy="16" r="12.2" fill="none" stroke="#00E676" strokeOpacity=".42" strokeWidth="2.2"/>
                  <path d="M5 16c3-7 5 7 8 0s5-7 8 0 5 7 6 0" fill="none" stroke="#34D399" strokeWidth="2.2" strokeLinecap="round"/>
                  <path d="M7 19c3-5 5 5 8 0s5-5 8 0 4 5 5 0" fill="none" stroke="#A7F3D0" strokeWidth="1.2" strokeLinecap="round"/>
                </svg>
              </span>
            ))}
            {selectedSpecialId && !selected && (
              <span className="mr-2.5 shrink-0 rounded-md bg-[#197477] px-2 py-1 text-[10px] font-extrabold tracking-wide text-white">
                ID
              </span>
            )}
            <input
              id="owner-asset-title"
              type="text"
              value={assetNameQuery}
              onFocus={() => {
                if (assetNameQuery.trim() && !selected && !selectedSpecialId) {
                  setShowAssetResults(true);
                }
              }}
              onChange={(event) => {
                const nextVal = event.target.value;
                setAssetNameQuery(nextVal);
                setSelected(null);
                setSelectedSpecialId(null);
                setShowAssetResults(Boolean(nextVal.trim()));
              }}
              placeholder="Asset name / Special ID, Tags..."
              className="h-11 w-full bg-transparent text-sm font-semibold text-slate-900 placeholder:text-slate-400 outline-none"
            />
            {(assetNameQuery || selected || selectedSpecialId) && (
              <button
                type="button"
                aria-label="Clear title"
                onClick={() => {
                  setAssetNameQuery('');
                  setSelected(null);
                  setSelectedSpecialId(null);
                  setShowAssetResults(false);
                }}
                className="ml-1 shrink-0 rounded-full p-1 text-slate-400 hover:bg-slate-200/70 hover:text-slate-700"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            )}
          </div>

          {selectedTags.length > 0 && (
            <div className="flex max-w-md flex-wrap items-center gap-2 pt-1">
              {selectedTags.map((tag) => {
                const normalizedTag = tag.trim().toLowerCase().replace(/\s*\/\s*cs$/, '');
                const tagAsset = ASSETS.find((asset) => asset.type === 'Profile Tag' && asset.name.toLowerCase() === normalizedTag);
                return tagAsset ? <ProfileTagPreview key={tag} image={tagAsset.image} name={tagAsset.name} /> : null;
              })}
            </div>
          )}

          {/* Matching Asset Images & Special ID Card Input ke Neeche */}
          {showAssetResults && assetNameQuery.trim() && (
            <div className="w-full max-w-2xl rounded-xl border border-slate-200 bg-white p-3 shadow-sm space-y-2.5">
              {specialIdCandidate && (
                <button
                  type="button"
                  onClick={() => {
                    setSelected(null);
                    setSelectedSpecialId(specialIdCandidate);
                    setAssetNameQuery(`Special ID: ${specialIdCandidate}`);
                    setShowAssetResults(false);
                  }}
                  className="flex w-full items-center gap-3 rounded-lg border border-[#197477]/30 bg-[#197477]/5 px-3 py-2.5 text-left transition-all hover:border-[#197477] hover:bg-[#197477]/10"
                >
                  <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-lg bg-[#197477] text-xs font-black text-white">
                    ID
                  </span>
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-xs font-extrabold text-slate-900">
                      Special ID: {specialIdCandidate}
                    </p>
                    <p className="text-[10px] font-semibold text-slate-500">
                      Click to select Special ID for {days || '30'} days
                    </p>
                  </div>
                  <span className="text-xs font-bold text-[#197477]">Select</span>
                </button>
              )}

              {matchingAssets.length > 0 ? (
                <div className="grid grid-cols-3 gap-2.5 sm:grid-cols-4 md:grid-cols-5 max-h-64 overflow-y-auto pr-1">
                  {matchingAssets.map((asset) => (
                    <button
                      key={asset.id}
                      type="button"
                      onClick={() => {
                        setSelected(asset);
                        setSelectedSpecialId(null);
                        setAssetNameQuery(asset.name);
                        setShowAssetResults(false);
                      }}
                      className="flex flex-col items-center gap-1.5 rounded-lg border border-slate-200 bg-slate-50/70 p-2 text-center transition-all hover:border-[#197477] hover:bg-[#197477]/5"
                    >
                      {asset.type === 'Chat bubble' ? (
                        <StoreChatBubblePreview itemId={asset.id} className="h-14 w-full" />
                      ) : asset.type === 'Voice' ? (
                        <StoreVoiceWavePreview className="h-14 w-14" />
                      ) : asset.type === 'Profile Tag' ? (
                        <div className="flex h-14 w-full items-center justify-center"><ProfileTagPreview image={asset.image} name={asset.name} /></div>
                      ) : asset.image ? (
                        <img src={assetUrl(asset)} alt={asset.name} className="h-14 w-14 rounded-md bg-white object-contain p-1" />
                      ) : null}
                      <span className="w-full truncate text-[11px] font-bold text-slate-800">
                        {asset.name}
                      </span>
                      <span className="w-full truncate text-[9px] font-semibold text-slate-400">
                        {asset.tab}
                      </span>
                    </button>
                  ))}
                </div>
              ) : !specialIdCandidate ? (
                <p className="py-3 text-center text-xs font-medium text-slate-400">
                  {isTypingSpecialIdWord
                    ? 'Enter Special ID number (e.g. Special ID 77777)'
                    : 'No matching asset found'}
                </p>
              ) : null}
            </div>
          )}
        </div>

        {/* Days Input */}
        <div className="flex items-center gap-3">
          <label className="w-20 shrink-0 text-xs font-bold text-slate-600" htmlFor="owner-asset-days">
            Days
          </label>
          <input
            id="owner-asset-days"
            value={days}
            onChange={(event) => setDays(event.target.value)}
            inputMode="numeric"
            className="h-11 w-24 rounded-lg border border-slate-200 bg-slate-50 px-3 text-sm font-semibold text-slate-900 outline-none focus:border-[#197477] focus:bg-white"
          />
        </div>

        {/* Send Button */}
        <button
          type="button"
          onClick={sendAsset}
          disabled={busy || !canSend}
          className="w-full rounded-xl bg-[#197477] px-4 py-3 text-sm font-extrabold text-white transition-colors hover:bg-[#17696c] disabled:cursor-not-allowed disabled:opacity-40"
        >
          {busy ? 'Sending…' : 'Send'}
        </button>
        {notice && <p className="text-xs font-semibold text-slate-600">{notice}</p>}
      </div>

      {/* Sent Assets Table - Pure White Header + Render User DP + 20 Per Page */}
      <div className="mt-8 w-full overflow-x-auto rounded-xl border border-slate-200 bg-white">
        <table className="w-full min-w-[920px] border-collapse bg-white text-left">
          <thead className="bg-white">
            <tr className="border-b border-slate-200 bg-white text-[11px] font-bold uppercase tracking-wide text-slate-800">
              <th className="bg-white py-3.5 pl-4 pr-2">User</th>
              <th className="bg-white py-3.5 px-2">ID</th>
              <th className="bg-white py-3.5 px-2">Assets Type</th>
              <th className="bg-white py-3.5 px-2">Assets</th>
              <th className="bg-white py-3.5 pr-4">Days</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100 bg-white">
            {paginatedHistory.map((item) => {
              const isSpecialIdRecord =
                String(item.tab || '').toLowerCase() === 'special id' ||
                Boolean(item.specialId || item.vipId);
              const matchedKnown = ASSETS.find((asset) => asset.image === item.image);
              const sentAssetImg = item.image
                ? matchedKnown
                  ? assetUrl(matchedKnown)
                  : String(item.image).startsWith('http')
                  ? item.image
                  : ASSET_BASE + item.image
                : `${RENDER_API_BASE}/default-avatar.png`;

              return (
                <tr key={item.id} className="bg-white hover:bg-slate-50">
                  <td className="py-3 pl-4 pr-2">
                    <div className="flex items-center gap-2.5">
                      <UserAvatar
                        src={pickUserAvatar(item, users)}
                        name={item.name}
                        className="h-9 w-9"
                      />
                      <span className="max-w-36 truncate text-xs font-bold text-slate-800">
                        {item.name}
                      </span>
                    </div>
                  </td>
                  <td className="px-2 py-3 text-xs text-slate-700 tabular-nums">
                    {item.accountId}
                  </td>
                  <td className="px-2 py-3 text-xs text-slate-700"><div>{item.tab}</div>{Array.isArray(item.tags) && item.tags.length > 0 && <div className="mt-1 flex flex-wrap gap-1">{item.tags.map((tag: string) => <span key={tag} className="rounded-full bg-[#197477]/10 px-2 py-0.5 text-[9px] font-bold text-[#197477]">{tag}</span>)}</div>}</td>
                  <td className="px-2 py-3">
                    {isSpecialIdRecord && !item.image ? (
                      <span className="inline-flex items-center rounded-md bg-[#197477]/10 px-2.5 py-1 font-mono text-xs font-bold text-[#197477]">
                        {item.specialId || item.vipId || item.assetName || item.name}
                      </span>
                    ) : (
                      item.tab === 'Voice' && !item.image ? (
                        <StoreVoiceWavePreview className="h-9 w-9" />
                      ) : item.tab === 'Chat Bubble' && (item.itemId === 'c1' || item.itemId === 'c2' || !item.image) ? (
                        <StoreChatBubblePreview itemId={String(item.itemId || 'c1')} className="h-9 w-20" />
                      ) : item.tab === 'Public Profile Tags' && item.image ? (
                        <img src={sentAssetImg} alt={item.assetName || item.name || 'Profile tag'} className="h-7 max-w-[112px] object-contain" />
                      ) : (
                        <img src={sentAssetImg} alt={item.assetName || item.name || 'Sent asset'} className="h-9 w-9 rounded-lg border border-slate-100 bg-white object-contain p-1" />
                      )
                    )}
                  </td>
                  <td className="py-3 pr-4 text-xs text-slate-700">{item.days}</td>
                </tr>
              );
            })}
            {history.length === 0 && (
              <tr>
                <td colSpan={5} className="px-4 py-8 text-center text-xs text-slate-400">
                  No sent assets
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>

      {/* Pagination Controls (20 per page - Previous / Next) */}
      {history.length > 0 && (
        <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
          <span className="text-xs font-medium text-slate-500">
            Showing {(safeHistoryPage - 1) * HISTORY_PAGE_SIZE + 1}–
            {Math.min(safeHistoryPage * HISTORY_PAGE_SIZE, history.length)} of {history.length}
          </span>
          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={safeHistoryPage <= 1}
              onClick={() => setHistoryPage((page) => Math.max(1, page - 1))}
              className="rounded-md border border-slate-200 bg-white px-3.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
            >
              Previous
            </button>
            <span className="px-2 text-xs font-semibold text-slate-600">
              Page {safeHistoryPage} of {totalHistoryPages}
            </span>
            <button
              type="button"
              disabled={safeHistoryPage >= totalHistoryPages}
              onClick={() => setHistoryPage((page) => Math.min(totalHistoryPages, page + 1))}
              className="rounded-md border border-slate-200 bg-white px-3.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
            >
              Next
            </button>
          </div>
        </div>
      )}
    </section>
  );
}
