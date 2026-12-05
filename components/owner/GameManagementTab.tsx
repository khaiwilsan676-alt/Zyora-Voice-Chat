'use client';

import React, { useEffect, useMemo, useState } from 'react';
import { socket } from '@/src/lib/socket';

type GameTab = 'game_wild_party' | 'game_fruit_rottle' | 'game_dragon_battle' | 'game_lucky_777';
type GameKey = 'wildparty' | 'fruitparty' | 'dragonbattle' | 'lucky777';
type GameResult = { game: GameKey; round: number; winnerKey?: string; winnerMode?: string; winnerImages?: string[]; winnerImage?: string; timestamp?: number };

type GameManagementTabProps = {
  activeTab: GameTab;
  isLoggedIn: boolean;
  ownerSessionToken: string;
};

const GAMES: Record<GameTab, { key: GameKey; title: string }> = {
  game_wild_party: { key: 'wildparty', title: 'Wild Party' },
  game_fruit_rottle: { key: 'fruitparty', title: 'Fruit Rottle' },
  game_dragon_battle: { key: 'dragonbattle', title: 'Dragon Battle' },
  game_lucky_777: { key: 'lucky777', title: 'Lucky 777' },
};


export default function GameManagementTab({
  activeTab,
  isLoggedIn,
  ownerSessionToken,
}: GameManagementTabProps) {
  const [winningChances, setWinningChances] = useState<Partial<Record<GameKey, string>>>({});
  const selectedGame = GAMES[activeTab];
  const winningChance = winningChances[selectedGame.key] ?? '10';
  const [connectionState, setConnectionState] = useState<'connecting' | 'live' | 'offline'>('connecting');

  useEffect(() => {
    if (!isLoggedIn || !ownerSessionToken) {
      setConnectionState('offline');
      return;
    }

    let active = true;
    const authenticateAndRequest = () => {
      if (!socket.connected) return;
      socket.emit('owner_panel_authenticate', { token: ownerSessionToken }, (result: any) => {
        if (!active) return;
        if (!result?.ok) {
          setConnectionState('offline');
          return;
        }
        setConnectionState('live');
        socket.emit('owner_game_round_results_request');
      });
    };

    const handleConnect = () => authenticateAndRequest();
    const handleDisconnect = () => active && setConnectionState('offline');


    socket.on('connect', handleConnect);
    socket.on('disconnect', handleDisconnect);
    if (socket.connected) authenticateAndRequest();
    else {
      setConnectionState('connecting');
      socket.connect();
    }

    return () => {
      active = false;
      socket.off('connect', handleConnect);
      socket.off('disconnect', handleDisconnect);
    };
  }, [isLoggedIn, ownerSessionToken]);



  return (
    <div className="h-full w-full overflow-y-auto bg-[#f5f6f8]">
      <div className="mx-auto w-full max-w-7xl space-y-6 p-5 md:p-8">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <h1 className="text-2xl font-extrabold tracking-tight text-slate-900 md:text-3xl">Game Management</h1>
          </div>
          <div className="flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3 py-2 text-xs font-bold text-slate-600 shadow-sm">
            <span className={`h-2 w-2 rounded-full ${connectionState === 'live' ? 'bg-emerald-500' : connectionState === 'connecting' ? 'bg-amber-500' : 'bg-slate-400'}`} />
            {connectionState === 'live' ? 'LIVE CONNECTION' : connectionState === 'connecting' ? 'CONNECTING' : 'OFFLINE'}
          </div>
        </div>

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
          {[
            ['Total Users', '—'],
            ['Round No.', latestRound ? latestRound.toLocaleString() : '—'],
            ['Total Win Coins', '—'],
            ['Total Loss Coins', '—'],
          ].map(([title, value]) => (
            <div key={title} className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <p className="text-xs font-bold uppercase tracking-wide text-slate-500">{title}</p>
              <p className="mt-4 text-3xl font-extrabold tracking-tight text-slate-900">{value}</p>
            </div>
          ))}
        </div>

        <div className="max-w-md">
          <label htmlFor={`game-probability-${selectedGame.key}`} className="mb-3 block text-base font-extrabold text-slate-900">Game Probability</label>
          <div className="flex items-center gap-2">
            <input
              id={`game-probability-${selectedGame.key}`}
              type="number"
              min="0"
              max="100"
              step="1"
              value={winningChance}
              onChange={(event) => setWinningChances((previous) => ({ ...previous, [selectedGame.key]: event.target.value }))}
              className="h-12 w-full rounded-xl border border-slate-300 bg-white px-4 text-lg font-bold text-slate-900 outline-none transition focus:border-[#197477] focus:ring-2 focus:ring-[#197477]/10"
            />
            <span className="text-lg font-bold text-slate-500">%</span>
          </div>
        </div>
      </div>
    </div>
  );
}
