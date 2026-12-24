import { useQuery } from '@tanstack/react-query';
import { motion } from 'framer-motion';
import { api, Empty, ErrorBox, Skeleton, useAuth } from '../ui';

type Row = { userId: string; name: string; points: number; correct: number; total: number };

export default function Leaderboard({ matchId }: { matchId: string }) {
  const { session } = useAuth();
  const board = useQuery({
    queryKey: ['leaderboard', matchId],
    queryFn: () => api<{ leaderboard: Row[] }>(`/matches/${matchId}/leaderboard`).then((r) => r.leaderboard),
    refetchInterval: 15_000,
  });
  if (board.isPending) return <Skeleton />;
  if (board.isError) return <ErrorBox message={board.error.message} onRetry={() => board.refetch()} />;
  if (!board.data.length) return <Empty>No scores yet. Predict an over to claim first place.</Empty>;
  return (
    <div>
      <ol aria-label="Top three" className="mb-4 flex items-end justify-center gap-2">
        {board.data.slice(0, 3).map((r, i) => (
          <motion.li layout key={r.userId} style={{ order: [2, 1, 3][i], height: [144, 112, 96][i] }}
            className="flex w-28 flex-col items-center justify-end rounded-t-xl bg-gradient-to-t from-lime/5 to-lime/25 p-2">
            <span className="font-display text-3xl font-extrabold">{i + 1}</span>
            <span className="w-full truncate text-center text-sm">{r.name}</span>
            <span className="text-lime">{r.points} pts</span>
          </motion.li>
        ))}
      </ol>
      <table className="w-full text-sm">
        <thead className="text-muted">
          <tr><th className="text-left">Rank</th><th className="text-left">Fan</th><th>Points</th><th>Correct</th><th>Total</th></tr>
        </thead>
        <tbody>
          {board.data.map((r, i) => (
            <motion.tr layout key={r.userId}
              className={r.userId === session?.user.id ? 'bg-lime/15' : 'border-t border-white/5'}>
              <td className="py-2">{i + 1}</td>
              <td>{r.name}{r.userId === session?.user.id && ' (you)'}</td>
              <td className="text-center">{r.points}</td>
              <td className="text-center">{r.correct}</td>
              <td className="text-center">{r.total}</td>
            </motion.tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
