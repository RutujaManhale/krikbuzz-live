import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import Chat from '../match/Chat';
import Commentary from '../match/Commentary';
import Intelligence from '../match/Intelligence';
import Leaderboard from '../match/Leaderboard';
import Predictions from '../match/Predictions';
import Scoreboard from '../match/Scoreboard';
import { api, Confirm, ErrorBox, Skeleton, useAuth, useToast } from '../ui';
import { useLiveMatch } from '../useLiveMatch';

const TABS = ['Commentary', 'Predict', 'Leaderboard', 'Chat', 'AI'] as const;

export default function MatchCentre() {
  const [matchId, setMatchId] = useState('demo');
  const [tab, setTab] = useState<(typeof TABS)[number]>('Commentary');
  const [confirm, setConfirm] = useState<'pause' | 'resume' | null>(null);
  const { session } = useAuth();
  const toast = useToast();
  const live = useLiveMatch(matchId);
  const matches = useQuery({
    queryKey: ['matches'],
    queryFn: () => api<{ matches: { id: string; teamA: string; teamB: string }[] }>('/matches').then((r) => r.matches),
  });

  const simulate = (action: string) =>
    api(`/matches/${matchId}/simulate`, { action })
      .then(() => toast(`Simulator: ${action} done`))
      .catch((e: Error) => toast(e.message, true));

  if (!live.snapshot) {
    return live.error ? <ErrorBox message={live.error} onRetry={live.retry} /> : <Skeleton rows={5} />;
  }
  const last = live.feed.balls[live.feed.balls.length - 1];
  const open = last?.open ?? live.snapshot.open;
  // Balls left in the over now being bowled (legal balls only).
  const ballsUntilLock = !last || last.inningsEnd ? 0 : (6 - (last.legalBalls % 6)) % 6;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <label className="flex items-center gap-2 text-sm text-muted">
          Match
          <select className="field w-auto" value={matchId} onChange={(e) => setMatchId(e.target.value)}>
            {(matches.data ?? []).map((m) => <option key={m.id} value={m.id}>{m.teamA} v {m.teamB}</option>)}
          </select>
        </label>
        <p role="status" className="flex items-center gap-2 text-sm">
          <span className={`size-2.5 rounded-full ${live.status === 'live' ? 'animate-pulse bg-lime' : 'bg-danger'}`} />
          {live.status === 'live' ? 'Live' : 'Reconnecting… missed balls will be replayed'}
        </p>
        {session?.user.role === 'ADMIN' && (
          <div className="flex gap-2">
            <button className="btn-ghost" onClick={() => simulate('ball')}>Bowl one</button>
            <button className="btn-ghost" onClick={() => setConfirm('pause')}>Pause</button>
            <button className="btn-ghost" onClick={() => setConfirm('resume')}>Resume</button>
          </div>
        )}
      </div>
      <Confirm open={!!confirm} title={`${confirm === 'pause' ? 'Pause' : 'Resume'} the live match for everyone?`}
        onNo={() => setConfirm(null)} onYes={() => { simulate(confirm!); setConfirm(null); }} />

      <div className="grid grid-cols-[minmax(0,1fr)] gap-4 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)] lg:items-start">
        <Scoreboard balls={live.feed.balls} teams={live.snapshot.teams} />
        <div className="card">
          <div role="tablist" aria-label="Match sections" className="mb-4 flex gap-1 overflow-x-auto">
            {TABS.map((t) => (
              <button key={t} role="tab" aria-selected={tab === t} onClick={() => setTab(t)}
                className={`min-h-11 cursor-pointer rounded-lg px-3 text-sm font-semibold ${tab === t ? 'bg-lime text-ink' : 'text-muted'}`}>
                {t}
              </button>
            ))}
          </div>
          <div role="tabpanel" aria-label={tab}>
            {tab === 'Commentary' && <Commentary balls={live.feed.balls} />}
            {tab === 'Predict' && <Predictions matchId={matchId} open={open} ballsUntilLock={ballsUntilLock} />}
            {tab === 'Leaderboard' && <Leaderboard matchId={matchId} />}
            {tab === 'Chat' && <Chat matchId={matchId} messages={live.chat} onSent={live.addChat} />}
            {tab === 'AI' && <Intelligence matchId={matchId} />}
          </div>
        </div>
      </div>
    </div>
  );
}
