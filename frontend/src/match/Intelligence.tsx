import { useMutation, useQuery } from '@tanstack/react-query';
import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { Bar, BarChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { api, Empty, ErrorBox, Skeleton, useAuth } from '../ui';

type Innings = {
  innings: number; summary: string | null; overs: { over: number; runs: number }[];
  batters: { name: string; runs: number; balls: number }[];
};
const EXAMPLES = ['Who is the top scorer?', 'How many wickets have fallen?', 'What is the current run rate?',
  'How many runs are required?', 'Which bowler has taken the most wickets?'];

export default function Intelligence({ matchId }: { matchId: string }) {
  const { session } = useAuth();
  const [question, setQuestion] = useState('');
  const ask = useMutation({
    mutationFn: (q: string) => api<{ answer: string }>(`/matches/${matchId}/ask`, { question: q }),
  });
  const insights = useQuery({
    queryKey: ['insights', matchId],
    queryFn: () => api<{ innings: Innings[] }>(`/matches/${matchId}/insights`).then((r) => r.innings),
  });
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (question.trim()) ask.mutate(question.trim());
  };

  return (
    <div className="space-y-6">
      <section aria-label="Ask the match">
        <h3 className="font-display text-2xl font-bold">Ask the match</h3>
        {session ? (
          <>
            <form onSubmit={submit} className="mt-2 flex gap-2">
              <input className="field" aria-label="Your question" maxLength={200} value={question}
                onChange={(e) => setQuestion(e.target.value)} placeholder="Who is the top scorer?" />
              <button className="btn" disabled={ask.isPending || !question.trim()}>Ask</button>
            </form>
            <div className="mt-2 flex flex-wrap gap-2">
              {EXAMPLES.map((q) => (
                <button key={q} className="btn-ghost text-xs" onClick={() => { setQuestion(q); ask.mutate(q); }}>{q}</button>
              ))}
            </div>
            <div aria-live="polite" className="mt-3">
              {ask.isPending && <p className="animate-pulse text-muted">Reading the scorebook…</p>}
              {ask.isError && <p className="text-danger">{ask.error.message}</p>}
              {ask.isSuccess && <p className="rounded-xl bg-lime/10 p-3">{ask.data.answer}</p>}
            </div>
          </>
        ) : <p><Link className="text-lime underline" to="/login">Sign in</Link> to ask questions.</p>}
      </section>

      {insights.isPending ? <Skeleton /> : insights.isError
        ? <ErrorBox message={insights.error.message} onRetry={() => insights.refetch()} />
        : insights.data.map((i) => (
          <section key={i.innings} aria-label={`Innings ${i.innings} insights`}>
            <h3 className="font-display text-xl font-bold">Innings {i.innings}: runs per over</h3>
            {i.summary && <p className="my-2 rounded-xl bg-white/5 p-3">{i.summary}</p>}
            {i.overs.length === 0 ? <Empty>No balls bowled yet.</Empty> : (
              <div className="h-48">
                <ResponsiveContainer>
                  <BarChart data={i.overs}>
                    <XAxis dataKey="over" stroke="#9aa59d" fontSize={12} />
                    <YAxis allowDecimals={false} width={28} stroke="#9aa59d" fontSize={12} />
                    <Tooltip cursor={{ fill: '#ffffff10' }} contentStyle={{ background: '#141916', border: 0 }} />
                    <Bar dataKey="runs" fill="#c6ff3d" radius={4} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            )}
            <ul className="text-sm text-muted">
              {[...i.batters].sort((a, b) => b.runs - a.runs).slice(0, 3).map((b) => (
                <li key={b.name}>{b.name}: {b.runs} ({b.balls})</li>
              ))}
            </ul>
          </section>
        ))}
    </div>
  );
}
