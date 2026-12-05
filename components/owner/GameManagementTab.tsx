'use client';

import React, { useEffect, useMemo, useState } from 'react';
import { Trophy, Sparkles } from 'lucide-react';
import { socket } from '@/src/lib/socket';

type GameTab = 'game_wild_party' | 'game_fruit_rottle' | 'game_dragon_battle' | 'game_lucky_777';
type GameKey = 'wildparty' | 'fruitparty' | 'dragonbattle' | 'lucky777';
type GameResult = {
  game: GameKey;
  round: number;
  winnerKey?: string;
  winnerMode?: string;
  winnerImages?: string[];
  winnerImage?: string;
  timestamp?: number;
};

type GameManagementTabProps = {
  activeTab: GameTab;
  isLoggedIn: boolean;
  ownerSessionToken: string;
};

const GAMES: Record<GameTab, { key: GameKey; title: string; emoji: string; description: string }> = {
  game_wild_party: { key: 'wildparty', title: 'Wild Party', emoji: '🦁',  },
  game_fruit_rottle: { key: 'fruitparty', title: 'Fruit Rottle', emoji: '🍎',  },
  game_dragon_battle: { key: 'dragonbattle', title: 'Dragon Battle', emoji: '🐉',  },
  game_lucky_777: { key: 'lucky777', title: 'Lucky 777', emoji: '🎰',  },
};

const formatTime = (timestamp?: number) => {
  if (!timestamp) return 'Waiting for first result';
  return new Date(timestamp).toLocaleString();
};


export default function GameManagementTab({
  activeTab,
  isLoggedIn,
  ownerSessionToken,
}: GameManagementTabProps) {
  const [gameRoundResults, setGameRoundResults] = useState<Partial<Record<GameKey, GameResult>>>({});
  const [winningChances, setWinningChances] = useState<Partial<Record<GameKey, string>>>({});
  const winningChance = winningChances[selectedGame.key] ?? '10';
  const [connectionState, setConnectionState] = useState<'connecting' | 'live' | 'offline'>('connecting');
  const selectedGame = GAMES[activeTab];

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
    const handleResult = (result: GameResult & { error?: string }) => {
      if (!active || result?.error || !result?.game || !['wildparty', 'fruitparty', 'dragonbattle', 'lucky777'].includes(result.game)) return;
      setGameRoundResults((previous) => ({ ...previous, [result.game]: result }));
    };

    socket.on('connect', handleConnect);
    socket.on('disconnect', handleDisconnect);
    socket.on('owner_game_round_result', handleResult);
    if (socket.connected) authenticateAndRequest();
    else {
      setConnectionState('connecting');
      socket.connect();
    }

    return () => {
      active = false;
      socket.off('connect', handleConnect);
      socket.off('disconnect', handleDisconnect);
      socket.off('owner_game_round_result', handleResult);
    };
  }, [isLoggedIn, ownerSessionToken]);

  const result = gameRoundResults[selectedGame.key];
  const latestRound = useMemo(
    () => Object.values(gameRoundResults).reduce((max, item) => Math.max(max, Number(item?.round || 0)), 0),
    [gameRoundResults],
  );
  const isWildParty = selectedGame.key === 'wildparty';
  const isDragonBattle = selectedGame.key === 'dragonbattle';
  const hasWinnerVisual = Boolean(result?.winnerImage || result?.winnerImages?.length || result?.winnerKey);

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

        <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 px-5 py-5 md:px-6">
            <div className="flex items-center gap-3">
              <span className="flex h-12 w-12 items-center justify-center rounded-xl bg-slate-100 text-2xl">{selectedGame.emoji}</span>
              <div>
                <h2 className="text-lg font-extrabold text-slate-900">{selectedGame.title}</h2>
              </div>
            </div>
            <span className="rounded-full bg-slate-100 px-3 py-1.5 text-xs font-bold text-slate-600">GAME MONITOR</span>
          </div>

          <div className="grid gap-5 p-5 md:grid-cols-[minmax(0,1.4fr)_minmax(260px,0.8fr)] md:p-6">
            <div className="min-w-0 rounded-2xl border border-slate-200 bg-slate-50 p-5">
              <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-2">
                  <Trophy className="h-5 w-5 text-amber-600" />
                  <h3 className="font-extrabold text-slate-900">Latest Verified Round</h3>
                </div>
                <span className={`rounded-full px-3 py-1 text-[10px] font-extrabold tracking-wider ${result ? 'bg-emerald-100 text-emerald-700' : 'bg-amber-100 text-amber-700'}`}>
                  {result ? 'RESULT RECEIVED' : 'WAITING FOR RESULT'}
                </span>
              </div>

              <div className="grid gap-5 sm:grid-cols-[150px_minmax(0,1fr)] sm:items-center">
                <div className="rounded-xl border border-slate-200 bg-white p-4 text-center">
                  <p className="text-[11px] font-bold uppercase tracking-wider text-slate-500">Round ID</p>
                  <p className="mt-2 text-3xl font-black text-slate-900">{result?.round ? `#${result.round}` : '—'}</p>
                  <p className="mt-2 text-[11px] text-slate-400">{formatTime(result?.timestamp)}</p>
                </div>
                <div className="flex min-h-[190px] flex-col items-center justify-center rounded-xl border border-slate-200 bg-white p-4">
                  {isWildParty && result?.winnerImages?.length ? (
                    <div className="flex flex-wrap items-center justify-center gap-3">
                      {result.winnerImages.map((src, index) => (
                        <img key={`${src}-${index}`} src={src} alt="Winning animal" className="h-20 w-20 object-contain" />
                      ))}
                    </div>
                  ) : isDragonBattle && result?.winnerImage ? (
                    <img src={result.winnerImage} alt="Winning dragon" className="h-36 w-36 object-contain" />
                  ) : result?.winnerImage ? (
                    <img src={result.winnerImage} alt="Winning game result" className="h-36 w-36 object-contain" />
                  ) : (
                    <div className="flex flex-col items-center gap-2 text-center">
                      <Sparkles className="h-8 w-8 text-slate-300" />
                      <p className="text-sm font-semibold text-slate-500">{hasWinnerVisual ? 'Winner details received' : 'No verified winner received yet'}</p>
                    </div>
                  )}
                  {result?.winnerKey && <p className="mt-3 text-base font-extrabold text-slate-900">{result.winnerKey}</p>}
                  {result?.winnerMode && <p className="mt-1 text-xs text-slate-500">Mode: {result.winnerMode}</p>}
                </div>
              </div>
            </div>

            <div className="min-w-0">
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
        </section>
      </div>
    </div>
  );
}
