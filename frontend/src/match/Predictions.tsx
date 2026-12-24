import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Lock } from 'lucide-react';
import { Link } from 'react-router-dom';
import { api, useAuth, useToast } from '../ui';

type Mine = { id: number; innings: number; over: number; bucket: string; status: string; points: number; overRuns: number | null };

export default function Predictions({ matchId, open, ballsUntilLock }:
  { matchId: string; open: { innings: number; over: number }; ballsUntilLock: number }) {
  const { session } = useAuth();
  const toast = useToast();
  const queries = useQueryClient();
  const mine = useQuery({
    queryKey: ['mine', matchId, session?.user.id],
    queryFn: () => api<{ predictions: Mine[] }>(`/matches/${matchId}/predictions/me`).then((r) => r.predictions),
    enabled: !!session,
  });
  const predict = useMutation({
    mutationFn: (bucket: string) =>
      api(`/matches/${matchId}/predictions`, { innings: open.innings, over: open.over, bucket }),
    onSuccess: () => toast('Prediction locked in'),
    onError: (e) => toast(e.message, true),
    onSettled: () => queries.invalidateQueries({ queryKey: ['mine'] }),
  });

  if (!session) return <p><Link className="text-lime underline" to="/login">Sign in</Link> to predict the next over.</p>;
  const chosen = mine.data?.find((p) => p.status === 'PENDING' && p.innings === open.innings && p.over === open.over);

  return (
    <div>
      <h3 className="font-display text-2xl font-bold">
        {open.over ? `Runs in over ${open.over}, innings ${open.innings}` : 'Last over in progress'}
      </h3>
      <p className="mb-3 flex items-center gap-1 text-sm text-muted">
        <Lock size={14} />
        {open.over === 0 ? 'Predictions reopen with the next innings.'
          : ballsUntilLock === 0 ? `Locks when over ${open.over} starts: next ball.`
          : `Locks in about ${ballsUntilLock} ball${ballsUntilLock > 1 ? 's' : ''}.`}
      </p>
      <div className="grid grid-cols-3 gap-2">
        {['0-5', '6-10', '11+'].map((bucket) => (
          <button key={bucket} aria-pressed={chosen?.bucket === bucket}
            disabled={!open.over || !!chosen || predict.isPending} onClick={() => predict.mutate(bucket)}
            className={`btn-ghost h-24 flex-col ${chosen?.bucket === bucket ? '!border-lime bg-lime/15 !opacity-100' : ''}`}>
            <span className="font-display text-3xl font-bold">{bucket}</span>
            <span className="text-xs text-muted">runs</span>
          </button>
        ))}
      </div>
      <p className="mt-2 text-xs text-muted">Right bucket 10 points · next-door bucket 3 points</p>
      <ul className="mt-4 space-y-1 text-sm">
        {mine.data?.slice(0, 5).map((p) => (
          <li key={p.id} className="flex justify-between rounded-lg bg-white/5 px-3 py-2">
            <span>Inn {p.innings}, over {p.over}: {p.bucket}</span>
            <span className={p.points ? 'text-lime' : 'text-muted'}>
              {p.status === 'SCORED' ? `${p.overRuns} runs · +${p.points}` : p.status.toLowerCase()}
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}
