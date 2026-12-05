'use client';

import React, { useEffect, useState } from 'react';
import { Gamepad2, Sparkles } from 'lucide-react';
import { socket } from '@/src/lib/socket';

type GameTab = 'game_wild_party' | 'game_fruit_rottle' | 'game_dragon_battle' | 'game_lucky_777';
type GameKey = 'wildparty' | 'fruitparty' | 'dragonbattle' | 'lucky777';

type GameManagementTabProps = {
  activeTab: GameTab;
  isLoggedIn: boolean;
  ownerSessionToken: string;
};

const GAMES: Record<GameTab, { key: GameKey; title: string; emoji: string }> = {
  game_wild_party: { key: 'wildparty', title: 'Wild Party', emoji: '🦁' },
  game_fruit_rottle: { key: 'fruitparty', title: 'Fruit Rottle', emoji: '🍎' },
  game_dragon_battle: { key: 'dragonbattle', title: 'Dragon Battle', emoji: '🐉' },
  game_lucky_777: { key: 'lucky777', title: 'Lucky 777', emoji: '🎰' },
};

export default function GameManagementTab({
  activeTab,
  isLoggedIn,
  ownerSessionToken,
}: GameManagementTabProps) {
  const [gameRoundResults, setGameRoundResults] = useState<Record<string, any>>({});
  const selectedGame = GAMES[activeTab];

  useEffect(() => {
    if (!isLoggedIn || !ownerSessionToken) return;
    let active = true;
    let refreshTimer: ReturnType<typeof setInterval> | null = null;
    const authenticateAndRequest = () => {
      socket.emit('owner_panel_authenticate', { token: ownerSessionToken }, (result: any) => {
        if (!active || !result?.ok) return;
        socket.emit('owner_game_round_results_request');
        if (refreshTimer === null) {
          refreshTimer = setInterval(() => {
            if (active && socket.connected) socket.emit('owner_game_round_results_request');
          }, 2000);
        }
      });
    };
    const handleResult = (result: any) => {
      if (!active || !result?.game || !['wildparty', 'fruitparty', 'dragonbattle', 'lucky777'].includes(result.game)) return;
      setGameRoundResults((prev) => ({ ...prev, [result.game]: result }));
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
  }, [isLoggedIn, ownerSessionToken]);

  const result = gameRoundResults[selectedGame.key];
  const isWildParty = selectedGame.key === 'wildparty';
  const isDragonBattle = selectedGame.key === 'dragonbattle';

  return (
    <div className="p-8 max-w-5xl mx-auto w-full h-full overflow-y-auto">
      <h2 className="text-2xl font-bold text-slate-800 mb-6 flex items-center gap-2">
        <span>{selectedGame.emoji}</span> {selectedGame.title}
      </h2>
      <div className="bg-white p-8 rounded-3xl shadow-sm border border-slate-100 space-y-6">
        <div className="flex items-center gap-2 border-b border-slate-100 pb-4">
          <Gamepad2 className="w-6 h-6 text-orange-600" />
          <h3 className="text-xl font-bold text-slate-800">Actual Round Winner</h3>
        </div>
        <div className="flex flex-col md:flex-row items-center justify-between gap-8 bg-[#f8f9fa] border border-slate-200 p-8 rounded-2xl">
          <div className="flex flex-col items-center md:items-start gap-3">
            <span className="text-xs text-slate-500 font-bold uppercase tracking-wider">Round ID</span>
            <span className="text-4xl font-black text-slate-800">#{result?.round ?? '—'}</span>
            <span className="text-xs font-bold text-slate-500 uppercase tracking-wider">Confirmed game result</span>
          </div>
          <div className="flex flex-col items-center gap-3">
            <div className="flex items-center gap-1.5 bg-emerald-100 text-emerald-800 px-3 py-1 rounded-full font-extrabold text-xs tracking-wider border border-emerald-200">
              <Sparkles className="w-3.5 h-3.5" />
              <span>ACTUAL WINNER</span>
            </div>
            <div className={`min-h-40 min-w-40 max-w-full p-1 rounded-3xl shadow-2xl flex items-center justify-center ${isDragonBattle ? 'bg-gradient-to-br from-red-600 via-orange-500 to-amber-400' : 'bg-gradient-to-br from-amber-500 via-orange-500 to-red-500'}`}>
              <div className="min-h-40 min-w-40 rounded-[22px] bg-white flex flex-wrap items-center justify-center gap-2 p-4">
                {isWildParty && (result?.winnerImages || []).map((src: string, index: number) => (
                  <img key={index} src={src} alt="Wild Party winning animal" className="h-20 w-20 object-contain drop-shadow-md" />
                ))}
                {isDragonBattle && result?.winnerImage && (
                  <img src={result.winnerImage} alt="Dragon Battle winning dragon" className="h-36 w-36 object-contain drop-shadow-md" />
                )}
                {!isWildParty && !isDragonBattle && result?.winnerImage && (
                  <img src={result.winnerImage} alt={`${selectedGame.title} winning result`} className="h-36 w-36 object-contain drop-shadow-md" />
                )}
                {!result && <span className="text-sm font-semibold text-slate-400">Waiting for verified game result</span>}
                {result && !result.winnerImage && !result.winnerImages?.length && !result.winnerKey && (
                  <span className="text-sm font-semibold text-slate-400">Round result received</span>
                )}
              </div>
            </div>
            {result?.winnerKey && <span className="font-black text-slate-800 text-base">{result.winnerKey}</span>}
          </div>
        </div>
        {(['fruitparty', 'lucky777'].includes(selectedGame.key)) && (
          <p className="text-sm text-slate-500">This game tab is connected to the owner panel. Live winner details will appear when the game server publishes a verified round result.</p>
        )}
      </div>
    </div>
  );
}
