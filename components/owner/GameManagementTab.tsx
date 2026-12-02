'use client';

import React, { useEffect, useState } from 'react';
import { Gamepad2, Sparkles } from 'lucide-react';
import { socket } from '@/src/lib/socket';

type GameManagementTabProps = {
  activeTab: 'game_wild_party' | 'game_dragon_battle';
  isLoggedIn: boolean;
  ownerSessionToken: string;
};

export default function GameManagementTab({
  activeTab,
  isLoggedIn,
  ownerSessionToken,
}: GameManagementTabProps) {
  const [gameRoundResults, setGameRoundResults] = useState<Record<string, any>>({});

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
  }, [activeTab, isLoggedIn, ownerSessionToken]);

  if (activeTab === 'game_wild_party') {
    return (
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
                  {!gameRoundResults.wildparty?.winnerImages?.length && (
                    <span className="text-sm font-semibold text-slate-400">Waiting for game result</span>
                  )}
                </div>
              </div>
              {gameRoundResults.wildparty?.winnerKey && (
                <span className="font-black text-slate-800 text-base">{gameRoundResults.wildparty.winnerKey}</span>
              )}
            </div>
          </div>
        </div>
      </div>
    );
  }

  return (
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
            {gameRoundResults.dragonbattle?.winnerKey && (
              <span className="font-black text-slate-800 text-base">{gameRoundResults.dragonbattle.winnerKey}</span>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
