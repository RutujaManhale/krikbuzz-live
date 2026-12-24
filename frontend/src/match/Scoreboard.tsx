import { AnimatePresence, motion } from 'framer-motion';
import { label, overs, type Ball } from '../feed';

export function chipColour(b: Ball) {
  if (b.wicketType) return 'bg-danger text-ink';
  if (b.runs === 6) return 'bg-lime text-ink';
  if (b.runs === 4) return 'bg-white text-ink';
  if (b.extraType !== 'NONE') return 'border border-amber-400 text-amber-300';
  return 'bg-white/10';
}

export default function Scoreboard({ balls, teams }: { balls: Ball[]; teams: [string, string] }) {
  const last = balls[balls.length - 1];
  if (!last) return <div className="card text-center text-muted">Waiting for the first ball…</div>;

  const batting = teams[last.innings - 1];
  const faced = (name: string) => {
    const mine = balls.filter((b) => b.batter === name);
    return { runs: mine.reduce((n, b) => n + b.runs, 0), balls: mine.filter((b) => b.extraType !== 'WIDE').length };
  };
  const bowled = balls.filter((b) => b.bowler === last.bowler);
  const figures = {
    wickets: bowled.filter((b) => b.wicketType && b.wicketType !== 'RUN_OUT').length,
    runs: bowled.reduce((n, b) => n + b.runs + (b.extraType.endsWith('BYE') ? 0 : b.extraRuns), 0),
  };
  const need = last.target ? Math.max(0, last.target - last.score) : null;
  const left = 120 - last.legalBalls;
  const moment = last.wicketType ? 'WICKET!' : last.runs === 6 ? 'SIX!' : last.runs === 4 ? 'FOUR!' : null;
  const batter = faced(last.batter);

  return (
    <section aria-label="Scoreboard" className="card relative overflow-hidden bg-gradient-to-br from-lime/10 to-transparent">
      <AnimatePresence>
        {moment && (
          <motion.div key={last.seq} initial={{ scale: 0.6, opacity: 0 }} animate={{ scale: 1, opacity: 1 }}
            exit={{ opacity: 0 }}
            className={`absolute right-4 top-4 font-display text-3xl font-extrabold italic ${last.wicketType ? 'text-danger' : 'text-lime'}`}>
            {moment}
          </motion.div>
        )}
      </AnimatePresence>
      <p className="text-sm text-muted">Innings {last.innings} · {teams[0]} v {teams[1]}</p>
      <div className="mt-2 flex flex-wrap items-end gap-x-4" aria-live="polite">
        <span aria-hidden className="grid size-12 place-items-center rounded-full bg-lime font-bold text-ink">
          {batting.split(' ').map((w) => w[0]).join('')}
        </span>
        <h2 className="font-display text-2xl font-bold uppercase">{batting}</h2>
        <motion.p key={`${last.score}-${last.wickets}`} initial={{ y: -8, opacity: 0.3 }} animate={{ y: 0, opacity: 1 }}
          className="font-display text-6xl font-extrabold tabular-nums">
          {last.score}/{last.wickets}
        </motion.p>
        <p className="pb-2 text-muted">{overs(last.legalBalls)} overs · RR {last.runRate.toFixed(2)}</p>
      </div>
      {need !== null && (
        <p className="mt-1 text-lime">
          Target {last.target} · need {need} from {left} balls · RRR {left ? ((need * 6) / left).toFixed(2) : '0.00'}
        </p>
      )}
      {last.inningsEnd && <p className="mt-1 font-semibold">Innings complete</p>}
      <dl className="mt-4 grid gap-2 text-sm sm:grid-cols-2">
        <div><dt className="text-muted">Batter on last ball</dt><dd>{last.batter} · {batter.runs} ({batter.balls})</dd></div>
        <div><dt className="text-muted">Bowler</dt><dd>{last.bowler} · {figures.wickets}/{figures.runs}</dd></div>
      </dl>
      <div className="mt-4 rounded-xl bg-emerald-950/60 p-3">
        <p className="mb-2 text-xs text-muted">Last six deliveries</p>
        <ol className="flex gap-2">
          {balls.slice(-6).map((b) => (
            <motion.li layout initial={{ scale: 0 }} animate={{ scale: 1 }} key={b.seq}
              className={`grid size-10 place-items-center rounded-full text-sm font-bold ${chipColour(b)}`}>
              {label(b)}
            </motion.li>
          ))}
        </ol>
      </div>
    </section>
  );
}
