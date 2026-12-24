import { motion } from 'framer-motion';
import { useEffect, useRef } from 'react';
import { label, type Ball } from '../feed';
import { Empty } from '../ui';
import { chipColour } from './Scoreboard';

/** Oldest first; the box follows the newest ball unless the reader has scrolled up. */
export default function Commentary({ balls }: { balls: Ball[] }) {
  const box = useRef<HTMLOListElement>(null);
  const atBottom = useRef(true); // start at the newest ball
  const lastSeq = balls[balls.length - 1]?.seq;
  useEffect(() => {
    if (atBottom.current && box.current) box.current.scrollTop = box.current.scrollHeight;
  }, [lastSeq]);
  if (!balls.length) return <Empty>No deliveries yet in this innings.</Empty>;
  return (
    <ol ref={box} onScroll={(e) => {
      const el = e.currentTarget;
      atBottom.current = el.scrollHeight - el.scrollTop - el.clientHeight < 80;
    }}
      className="max-h-[32rem] space-y-2 overflow-y-auto" aria-label="Ball by ball commentary" tabIndex={0}>
      {balls.map((b) => (
        <motion.li key={b.seq}
          initial={{ opacity: 0, x: -10 }} animate={{ opacity: 1, x: 0 }}
          className={`flex gap-3 rounded-xl p-3 ${b.wicketType ? 'bg-danger/15' : b.runs >= 4 ? 'bg-lime/10' : 'bg-white/5'}`}>
          <span className={`grid size-10 shrink-0 place-items-center rounded-full text-sm font-bold ${chipColour(b)}`}>{label(b)}</span>
          <div>
            <p className="text-xs text-muted">#{b.seq} · {b.over - 1}.{b.ball} · {b.bowler} to {b.batter}</p>
            <p>{b.commentary ?? <span className="text-muted">Commentary on the way…</span>}
              {b.commentarySource === 'AI' && <span className="ml-2 text-xs text-lime">AI</span>}</p>
            <p className="text-xs text-muted">
              Runs {b.runs} · Extras {b.extraRuns ? `${b.extraRuns} ${b.extraType.toLowerCase().replace('_', ' ')}` : 'none'}
              {b.wicketType && ` · ${b.dismissed} out (${b.wicketType.toLowerCase().replace('_', ' ')})`}
            </p>
          </div>
        </motion.li>
      ))}
    </ol>
  );
}
