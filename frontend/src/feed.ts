export type Ball = {
  type: 'ball'; seq: number; matchId: string; inningsId: number; innings: number; over: number; ball: number;
  batter: string; bowler: string; runs: number; extraType: string; extraRuns: number;
  wicketType: string | null; dismissed: string | null; score: number; wickets: number; legalBalls: number;
  runRate: number; target: number | null; inningsEnd: boolean; open: { innings: number; over: number };
  commentary: string | null; commentarySource: string | null; createdAt: string;
};

export type Feed = { balls: Ball[]; lastSeq: number };

/** Adds one live ball. 'gap' means something is missing and we must resync. */
export function addBall(feed: Feed, ball: Ball): Feed | 'gap' {
  if (ball.seq <= feed.lastSeq) return feed; // duplicate or old
  if (ball.seq !== feed.lastSeq + 1) return 'gap';
  // Keep only the innings being played.
  const same = feed.balls.filter((b) => b.inningsId === ball.inningsId);
  return { balls: [...same, ball], lastSeq: ball.seq };
}

export const overs = (legalBalls: number) => `${Math.floor(legalBalls / 6)}.${legalBalls % 6}`;

/** Short label for a delivery: 4, W, 1wd, 2nb, 1b, 1lb or a dot. */
export function label(b: Ball): string {
  if (b.wicketType) return 'W';
  const total = b.runs + b.extraRuns;
  const suffix: Record<string, string> = { WIDE: 'wd', NO_BALL: 'nb', BYE: 'b', LEG_BYE: 'lb' };
  if (suffix[b.extraType]) return `${total}${suffix[b.extraType]}`;
  return total === 0 ? '•' : String(total);
}
