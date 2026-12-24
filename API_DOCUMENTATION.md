# API

Errors are always `{"status":409,"error":"message"}`. Protected calls need `Authorization: Bearer <token>`.

| Method and path | Auth | Request → response |
|---|---|---|
| GET /api/health | none | `{"status":"ok"}` |
| POST /api/auth/signup | none | `{email,password,name}` → 201 `{token,user{id,name,email,role}}` |
| POST /api/auth/login | none | `{email,password}` → same shape |
| GET /api/matches | none | `{matches:[{id,teamA,teamB,status}]}` |
| GET /api/matches/{id}/balls?since=seq | none | `{balls:[...]}`, max 1000, page with the last seq |
| GET /api/matches/{id}/state | none | snapshot of the current innings, `lastSeq`, `open` |
| GET /api/matches/{id}/insights | none | runs per over, batters, bowlers, summary |
| GET /api/matches/{id}/leaderboard | none | `{leaderboard:[{userId,name,points,correct,total}]}` |
| GET /api/matches/{id}/chat | none | `{messages:[...]}` last 50 |
| GET /api/matches/{id}/predictions/me | user | your last 20 |
| POST /api/matches/{id}/predictions | user | `{innings,over,bucket}` → 201; 409 if closed or duplicate |
| POST /api/matches/{id}/chat | user | `{text}` → 201; 422 blocked, 429 too fast, 503 cannot moderate |
| POST /api/matches/{id}/ask | user | `{question}` → `{answer}` |
| POST /api/matches/{id}/simulate | ADMIN | optional `{action:"ball"\|"pause"\|"resume"}` |

`over` is 1-based (1 to 20). Buckets: `0-5`, `6-10`, `11+`.

## WebSocket: `/ws?matchId=demo&since=123`
Server to client only; sending anything closes the socket. Without `since` you get live balls only.
With it, every retained ball with a higher seq arrives first, in order, then live ones.

- `{"type":"ball","seq":124,"matchId":"demo", ...score, players, commentary, open}`
- `{"type":"commentary","seq":124,"matchId":"demo","commentary":"...","commentarySource":"AI"}`
- `{"type":"chat","id":7,"userId":"...","name":"...","text":"...","createdAt":"..."}`

Client rule: ignore `seq <= lastSeq`; if `seq > lastSeq + 1`, reload `/state`.
