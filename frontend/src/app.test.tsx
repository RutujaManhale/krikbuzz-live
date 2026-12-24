import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { addBall, label, type Ball } from './feed';
import Chat from './match/Chat';
import Leaderboard from './match/Leaderboard';
import Predictions from './match/Predictions';
import Scoreboard from './match/Scoreboard';
import { Providers } from './ui';

const ball = (seq: number, extra: Partial<Ball> = {}): Ball => ({
  type: 'ball', seq, matchId: 'demo', inningsId: 1, innings: 1, over: 1, ball: 1, batter: 'Arjun Rao',
  bowler: 'Kabir Sen', runs: 4, extraType: 'NONE', extraRuns: 0, wicketType: null, dismissed: null,
  score: 4, wickets: 0, legalBalls: 1, runRate: 24, target: null, inningsEnd: false,
  open: { innings: 1, over: 2 }, commentary: null, commentarySource: null, createdAt: new Date().toISOString(), ...extra,
});

const wrap = (node: ReactNode) => render(
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter><Providers>{node}</Providers></MemoryRouter>
  </QueryClientProvider>,
);
const signIn = () => localStorage.setItem('krikbuzz.session',
  JSON.stringify({ token: 't', user: { id: 'u', name: 'Fan', email: 'f@x.y', role: 'FAN' } }));
const reply = (status: number, body: unknown) =>
  vi.fn(async () => new Response(JSON.stringify(body), { status }));

afterEach(() => { cleanup(); localStorage.clear(); vi.unstubAllGlobals(); });

describe('feed', () => {
  it('adds the next ball, ignores duplicates and detects gaps', () => {
    const feed = { balls: [ball(1)], lastSeq: 1 };
    expect(addBall(feed, ball(1))).toBe(feed);
    expect(addBall(feed, ball(3))).toBe('gap');
    expect(addBall(feed, ball(2))).toMatchObject({ lastSeq: 2 });
  });
  it('writes cricket notation', () => {
    expect(label(ball(1, { runs: 0, extraType: 'WIDE', extraRuns: 1 }))).toBe('1wd');
    expect(label(ball(1, { runs: 0, wicketType: 'BOWLED' }))).toBe('W');
  });
});

describe('components', () => {
  it('renders the score', () => {
    render(<Scoreboard balls={[ball(1)]} teams={['Mumbai Meteors', 'Delhi Dynamos']} />);
    expect(screen.getByText('4/0')).toBeTruthy();
    expect(screen.getByText('FOUR!')).toBeTruthy();
  });

  it('shows an error with a retry button', async () => {
    vi.stubGlobal('fetch', reply(500, { error: 'Something went wrong' }));
    wrap(<Leaderboard matchId="demo" />);
    expect(screen.getByLabelText('Loading')).toBeTruthy();
    expect(await screen.findByText('Try again')).toBeTruthy();
  });

  it('sends a prediction for the open over', async () => {
    signIn();
    const fetch = reply(200, { predictions: [] });
    vi.stubGlobal('fetch', fetch);
    wrap(<Predictions matchId="demo" open={{ innings: 1, over: 2 }} ballsUntilLock={3} />);
    fireEvent.click(screen.getByRole('button', { name: /6-10/ }));
    await screen.findByText('Prediction locked in');
    const post = (fetch.mock.calls as unknown as [string, RequestInit][]).find(([, init]) => init.method === 'POST')!;
    expect(JSON.parse(post[1].body as string)).toEqual({ innings: 1, over: 2, bucket: '6-10' });
  });

  it('keeps the message and explains why when chat is blocked', async () => {
    signIn();
    vi.stubGlobal('fetch', reply(422, { error: 'Message blocked by moderation' }));
    wrap(<Chat matchId="demo" messages={[]} onSent={() => {}} />);
    const input = screen.getByLabelText('Chat message') as HTMLInputElement;
    fireEvent.change(input, { target: { value: 'rude words' } });
    fireEvent.submit(input.closest('form')!);
    expect(await screen.findByText('Message blocked by moderation')).toBeTruthy();
    expect(input.value).toBe('rude words');
  });
});
