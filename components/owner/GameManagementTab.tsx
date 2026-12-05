'use client';

import React, { useEffect, useState } from 'react';
import { socket } from '@/src/lib/socket';

type GameTab = 'game_wild_party' | 'game_fruit_rottle' | 'game_dragon_battle' | 'game_lucky_777';
type GameKey = 'wildparty' | 'fruitparty' | 'dragonbattle' | 'lucky777';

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

const PROBABILITY_STORAGE_KEY = 'zyora-owner-game-probabilities';

export default function GameManagementTab({
  activeTab,
  isLoggedIn,
  ownerSessionToken,
}: GameManagementTabProps) {
  const [winningChances, setWinningChances] = useState<Partial<Record<GameKey, string>>>({});
  const [rounds, setRounds] = useState<Partial<Record<GameKey, number>>>({});
  const selectedGame = GAMES[activeTab];
  const winningChance = winningChances[selectedGame.key] ?? '10';
  const [connectionState, setConnectionState] = useState<'connecting' | 'live' | 'offline'>('connecting');

  useEffect(() => {
    try {
      const stored = localStorage.getItem(PROBABILITY_STORAGE_KEY);
      if (stored) setWinningChances(JSON.parse(stored));
    } catch {
      // Ignore malformed local owner-panel preferences.
    }
  }, []);

  useEffect(() => {
    if (!isLoggedIn || !ownerSessionToken) {
      setConnectionState('offline');
      return;
    }

    let active = true;
    const handleRoundResult = (result: any) => {
      if (!active || !result || !['wildparty', 'fruitparty', 'dragonbattle', 'lucky777'].includes(result.game)) return;
      const round = Number(result.round ?? result.roundId ?? result.roundID ?? result.currentRound);
      if (!Number.isSafeInteger(round) || round <= 0) return;
      setRounds(previous => ({ ...previous, [result.game as GameKey]: round }));
    };

    const authenticateAndRequest = () => {
      if (!socket.connected) return;
      socket.emit('owner_panel_authenticate', { token: ownerSessionToken }, (result: any) => {
        if (!active) return;
        if (!result?.ok) {
          setConnectionState('offline');
          return;
        }
        setConnectionState('live');
        // The server sends the latest verified round only after this request.
        socket.emit('owner_game_round_results_request');
      });
    };

    const handleConnect = () => authenticateAndRequest();
    const handleDisconnect = () => active && setConnectionState('offline');

    // Subscribe before requesting results so the initial server response is not missed.
    socket.on('owner_game_round_result', handleRoundResult);
    socket.on('connect', handleConnect);
    socket.on('disconnect', handleDisconnect);
    if (socket.connected) authenticateAndRequest();
    else {
      setConnectionState('connecting');
      socket.connect();
    }

    return () => {
      active = false;
      socket.off('owner_game_round_result', handleRoundResult);
      socket.off('connect', handleConnect);
      socket.off('disconnect', handleDisconnect);
    };
  }, [isLoggedIn, ownerSessionToken]);

  const saveProbability = () => {
    const next = { ...winningChances, [selectedGame.key]: winningChance };
    setWinningChances(next);
    try {
      localStorage.setItem(PROBABILITY_STORAGE_KEY, JSON.stringify(next));
    } catch {
      // Keep the current in-memory value if browser storage is unavailable.
    }
  };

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
            ['Round ID', rounds[selectedGame.key] ? `#${rounds[selectedGame.key]}` : '—'],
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
          <button
            type="button"
            onClick={saveProbability}
            className="mt-3 h-11 rounded-xl bg-[#197477] px-6 text-sm font-bold text-white transition hover:bg-[#145f62]"
          >
            Save
          </button>
        </div>
      </div>
    </div>
  );
}
