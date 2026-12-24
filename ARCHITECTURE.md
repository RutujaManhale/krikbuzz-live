# Architecture

```
React (Vercel)  --REST-->  Spring Boot (Render)  -->  PostgreSQL (Neon)
      ^                      |  simulator (server timer)
      +------WebSocket-------+  Redis Pub/Sub (optional, multi-instance)
                             +--> Gemini (async, server side only)
```

## Ball pipeline
1. Timer calls `MatchEngine.tick()`.
2. In ONE transaction: lock the match row (`SELECT ... FOR UPDATE`), assign `seq = last_seq + 1`,
   save the ball, update the innings, score predictions if the over ended.
3. After commit: publish a small "wake up" signal (local, or Redis).
4. Each WebSocket session reads everything after its own cursor and sends it in order.
5. Commentary is generated later on a separate bounded thread pool.

## Why reconnect cannot lose or duplicate balls (`core/CursorSender`)
There is no replay mode and no live mode. A session only remembers `cursor`, the last seq it sent,
and a signal means "send everything after cursor". The session is registered BEFORE the first read,
so a ball committed during replay raises a signal that triggers another read. One drain runs at a
time per session. Because one locked writer assigns seq inside the transaction, when seq N is
visible, every seq below N is visible too.

## Duplicate simulators
Every instance runs a timer, but a tick is skipped if, under the row lock, the last ball is too
recent. So any number of instances produces one stream, with no leader election.

## Database
| table | key constraints |
|---|---|
| users | unique email, role FAN/ADMIN |
| matches | `last_seq`, `game_no`, `last_ball_at` |
| innings | unique (match, game_no, number) |
| balls | unique (match, seq); score snapshot after the ball |
| ai_commentary | 1:1 with balls |
| predictions | unique (user, innings, over) |
| leaderboard_entries | unique (user, match) |
| chat_messages, audit_events | indexed by time |

The demo match runs forever as game 1, 2, 3... Innings stay 1 or 2 in the API. `game_no` makes
"per user, match, innings, over" unique within each game.

## Decisions where the spec was open
- A fan can predict only the next over that has not started.
- If an innings ends mid-over, that over is scored. Overs never bowled are VOID.
- `GET /api/matches` returns `{"matches":[]}`; leaderboard returns `{"leaderboard":[]}`.
- Reading scores, chat history and the leaderboard is public. Writing needs a token.
- Added read endpoints: `/state`, `/insights`, `GET /chat`, `/predictions/me`.

## Scaling: what breaks first
1. WebSocket fan-out on one instance (memory, sockets, bandwidth). Add instances with Redis.
2. Database reads from many reconnects. The in-memory ball cache serves recent balls.
3. In-memory rate limits are per instance. Move them to Redis.
No capacity is claimed: nothing has been load tested.

## Risks
Token theft through XSS (token is in localStorage; no raw HTML rendering, CSP set), prompt
injection through chat or questions (delimited input, structured output, validation), AI quota
exhaustion (commentary budget with template fallback), database growth (retention job).
