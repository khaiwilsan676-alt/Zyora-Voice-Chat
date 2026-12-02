'use client';

import React, { useState } from 'react';
import { ArrowLeft, ArrowRight, MessageSquare, Search, X } from 'lucide-react';

type FeedbackTabProps = {
  feedbacks: any[];
};

export default function FeedbackTab({ feedbacks }: FeedbackTabProps) {
  const [selectedFeedback, setSelectedFeedback] = useState<any | null>(null);
  const [feedbackSearchQuery, setFeedbackSearchQuery] = useState('');
  const [selectedFeedbackTypeFilter, setSelectedFeedbackTypeFilter] = useState('All');
  const [appliedFeedbackSearchQuery, setAppliedFeedbackSearchQuery] = useState('');
  const [appliedFeedbackTypeFilter, setAppliedFeedbackTypeFilter] = useState('All');
  const [feedbackPage, setFeedbackPage] = useState(1);

  const filteredFeedbacks = feedbacks.filter((fb) => {
    const q = appliedFeedbackSearchQuery.trim().toLowerCase();
    const matchesSearch =
      !q ||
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
  const paginatedFeedbacks = filteredFeedbacks.slice(
    (feedbackPage - 1) * feedbackPageSize,
    feedbackPage * feedbackPageSize
  );

  return (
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
            onClick={() => {
              setAppliedFeedbackSearchQuery(feedbackSearchQuery);
              setAppliedFeedbackTypeFilter(selectedFeedbackTypeFilter);
              setFeedbackPage(1);
            }}
            className="px-5 py-2.5 bg-[#197477] hover:bg-[#17696c] text-white rounded-lg text-sm font-bold transition-colors"
          >
            Filter
          </button>
        </div>
      </div>

      <div className="hidden md:flex items-center gap-4 px-6 py-3 text-[11px] font-extrabold text-slate-500 uppercase tracking-wider bg-slate-50 border-b border-slate-100 shrink-0">
        <span className="w-10">S.No</span>
        <span className="w-12">Avatar</span>
        <span className="flex-1">Name</span>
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
                <span
                  className={`inline-block px-2.5 py-1 rounded-full text-[10px] font-extrabold uppercase tracking-wide border ${
                    fb.type === 'bug'
                      ? 'bg-red-50 text-red-600 border-red-100'
                      : fb.type === 'account'
                      ? 'bg-orange-50 text-orange-600 border-orange-100'
                      : fb.type === 'recharge'
                      ? 'bg-emerald-50 text-emerald-600 border-emerald-100'
                      : 'bg-[#197477]/10 text-[#197477] border-[#197477]/20'
                  }`}
                >
                  {fb.typeLabel || fb.type || 'Feedback'}
                </span>
              </div>
              <div className="w-40 shrink-0">
                <span className="text-[11px] text-slate-400 font-medium">
                  {fb.timestamp
                    ? new Date(fb.timestamp).toLocaleString([], {
                        month: 'short',
                        day: 'numeric',
                        hour: '2-digit',
                        minute: '2-digit',
                      })
                    : ''}
                </span>
              </div>
              <div className="w-24 flex justify-end shrink-0">
                <button
                  onClick={() => setSelectedFeedback(fb)}
                  className="px-4 py-2 bg-[#197477] hover:bg-[#17696c] text-white rounded-lg text-xs font-bold"
                >
                  Open
                </button>
              </div>
            </div>
          ))
        )}
      </div>

      {filteredFeedbacks.length > 0 && (
        <div className="px-6 py-3 border-t border-slate-100 flex items-center justify-between shrink-0">
          <span className="text-xs text-slate-500 font-medium">
            Page {feedbackPage} of {feedbackTotalPages} · {filteredFeedbacks.length} feedbacks
          </span>
          <div className="flex items-center gap-2">
            <button
              disabled={feedbackPage <= 1}
              onClick={() => setFeedbackPage((p) => Math.max(1, p - 1))}
              className="p-2 rounded-lg border border-slate-200 text-slate-600 disabled:opacity-40 disabled:cursor-not-allowed hover:bg-slate-50"
            >
              <ArrowLeft className="w-4 h-4" />
            </button>
            <button
              disabled={feedbackPage >= feedbackTotalPages}
              onClick={() => setFeedbackPage((p) => Math.min(feedbackTotalPages, p + 1))}
              className="p-2 rounded-lg border border-slate-200 text-slate-600 disabled:opacity-40 disabled:cursor-not-allowed hover:bg-slate-50"
            >
              <ArrowRight className="w-4 h-4" />
            </button>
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
                <span
                  className={`inline-block px-3 py-1 rounded-lg text-xs font-bold border ${
                    selectedFeedback.type === 'bug'
                      ? 'bg-red-50 text-red-600 border-red-100'
                      : selectedFeedback.type === 'account'
                      ? 'bg-orange-50 text-orange-600 border-orange-100'
                      : selectedFeedback.type === 'recharge'
                      ? 'bg-emerald-50 text-emerald-600 border-emerald-100'
                      : 'bg-[#197477]/10 text-[#197477] border-[#197477]/20'
                  }`}
                >
                  {selectedFeedback.typeLabel || selectedFeedback.type}
                </span>
              </div>

              <div>
                <span className="text-[11px] font-bold text-slate-400 uppercase tracking-wider block mb-1">
                  Feedback Description
                </span>
                <div className="bg-slate-50 p-4 rounded-2xl border border-slate-200 text-xs font-medium text-slate-800 leading-relaxed whitespace-pre-line max-h-60 overflow-y-auto">
                  {selectedFeedback.description}
                </div>
              </div>

              <div className="grid grid-cols-2 gap-3 pt-2">
                <div className="bg-slate-50 p-3 rounded-xl border border-slate-100">
                  <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wider block mb-0.5">
                    Contact Info
                  </span>
                  <span className="text-xs font-bold text-slate-700 break-all">{selectedFeedback.contactInfo || 'N/A'}</span>
                </div>
                <div className="bg-slate-50 p-3 rounded-xl border border-slate-100">
                  <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wider block mb-0.5">
                    Submitted At
                  </span>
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
  );
}
