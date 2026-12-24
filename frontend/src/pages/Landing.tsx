import { motion } from 'framer-motion';
import { Activity, MessageSquare, Sparkles, Target } from 'lucide-react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { overs, type Ball } from '../feed';
import { api, Skeleton } from '../ui';

const FEATURES = [
  [Activity, 'Live score', 'Every delivery arrives over a WebSocket. Drop off and the balls you missed are replayed.'],
  [Sparkles, 'AI commentary', 'Lines written from the delivery data, checked against it before you see them.'],
  [Target, 'Over predictions', 'Call the next over. Score 10 for the right bucket, 3 for a near miss.'],
  [MessageSquare, 'Fan chat', 'A moderated room that reacts with you, ball by ball.'],
] as const;

function Preview() {
  const state = useQuery({
    queryKey: ['preview'],
    queryFn: () => api<{ balls: Ball[]; teams: string[] }>('/matches/demo/state'),
    refetchInterval: 3000,
  });
  if (state.isPending) return <Skeleton />;
  const last = state.data?.balls.at(-1);
  if (!state.data || !last) return <p className="card text-muted">The live preview appears when the server is reachable.</p>;
  return (
    <div className="card">
      <p className="flex items-center gap-2 text-sm"><span className="size-2 animate-pulse rounded-full bg-lime" />Live now</p>
      <p className="mt-2 font-display text-2xl uppercase">{state.data.teams[last.innings - 1]}</p>
      <motion.p key={last.seq} initial={{ opacity: 0.4 }} animate={{ opacity: 1 }}
        className="font-display text-7xl font-extrabold tabular-nums">{last.score}/{last.wickets}</motion.p>
      <p className="text-muted">{overs(last.legalBalls)} overs · {last.bowler} to {last.batter}</p>
    </div>
  );
}

export default function Landing() {
  return (
    <div className="space-y-20">
      <section className="grid items-center gap-8 py-8 lg:grid-cols-[1.3fr_1fr]">
        <motion.div initial={{ opacity: 0, y: 20 }} animate={{ opacity: 1, y: 0 }}>
          <h1 className="font-display text-6xl font-extrabold uppercase italic leading-none sm:text-8xl">
            Krikbuzz <span className="text-lime">Live</span>
          </h1>
          <p className="mt-4 text-xl text-muted">Every Ball. Every Fan. Every Moment.</p>
          <div className="mt-8 flex flex-wrap gap-3">
            <Link className="btn" to="/match">Watch Live Match</Link>
            <a className="btn-ghost" href="#features">Explore Features</a>
          </div>
        </motion.div>
        <Preview />
      </section>
      <section id="features" aria-labelledby="f">
        <h2 id="f" className="mb-6 font-display text-4xl font-bold uppercase">Built for the second screen</h2>
        <div className="grid gap-4 sm:grid-cols-2">
          {FEATURES.map(([Icon, title, text]) => (
            <article key={title} className="card">
              <Icon className="text-lime" aria-hidden />
              <h3 className="mt-3 text-lg font-semibold">{title}</h3>
              <p className="text-muted">{text}</p>
            </article>
          ))}
        </div>
      </section>
      <section aria-labelledby="h">
        <h2 id="h" className="mb-6 font-display text-4xl font-bold uppercase">How it works</h2>
        <ol className="grid gap-4 sm:grid-cols-3">
          {['Open the match centre and watch the score move.', 'Sign up and call the next over before it starts.',
            'Climb the leaderboard and talk it through in chat.'].map((step, i) => (
            <li key={step} className="border-l-2 border-lime pl-4">
              <span className="font-display text-3xl font-bold">{i + 1}</span><p>{step}</p>
            </li>
          ))}
        </ol>
      </section>
      <section aria-labelledby="t">
        <h2 id="t" className="mb-3 font-display text-4xl font-bold uppercase">Technology</h2>
        <p className="text-muted">React and TypeScript · Spring Boot · PostgreSQL · WebSocket · Gemini</p>
      </section>
      <footer className="border-t border-white/10 py-6 text-sm text-muted">
        KRIKBUZZ LIVE · A hackathon project. Teams and players are fictional.
      </footer>
    </div>
  );
}
