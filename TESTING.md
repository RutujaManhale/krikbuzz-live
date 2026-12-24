# Test report (25 December 2026)

## Executed
| Suite | Result |
|---|---|
| `CoreTest` (JUnit 5.10): rules, points, replay under concurrent writes, rate limit, AI fact check | 11/11 passed |
| `app.test.tsx` (Vitest): feed, notation, scoreboard, error/loading, prediction, blocked chat | 6/6 passed |
| `npm run build` | passed, bundle size warning |
| `V1__init.sql` on PostgreSQL 16 | applied; duplicate prediction rejected |
| Headless browser, 1280px and 390px, against a temporary stand-in server | no page errors, no horizontal overflow after a fix |

## Written but NOT executed
`ApiIntegrationTest`: auth, role enforcement, sequence order, concurrent predictions, moderation 422,
rate limit, refusal of unknown questions, two WebSocket clients. Run `mvn test` (needs
`docker compose up -d`).

## Not covered by any test yet
Over scoring through the database, locking after an over starts, commentary being asynchronous,
Redis with two instances, reconnect in a real browser, responsive layout in automated tests.

## Manual checks after it runs
1. Open two browsers; scores match and seq numbers have no gaps.
2. Stop the backend for 20 s and restart; the page reconnects.
3. Turn the network off in DevTools for 20 s; missed balls appear.
4. Predict, wait for the over to end, check points and leaderboard.

## Performance testing (not yet done)
Use k6: ramp WebSocket clients 100 → 500 → 2000. Record delivery latency (receive time minus
`createdAt`, 95th percentile under 1 s), heap, CPU and database connections. Stop at the first
limit, fix it, repeat. Claim only the numbers you measured.
