# Security decisions

These are implemented in code. The Spring parts have not yet been run or tested.

| Risk | Decision |
|---|---|
| Stolen passwords | BCrypt cost 12; 8 to 72 bytes; dummy hash hides which emails exist |
| Forged tokens | HS256, secret of 32+ characters required at startup, 12 hour expiry |
| Privilege escalation, mass assignment | request records have no role or user id; admin only from server env; an existing FAN is never promoted |
| IDOR | user id is taken from the verified token |
| CSRF | no cookies, Bearer header only |
| XSS | React escaping, no raw HTML, CSP in `vercel.json` |
| SQL injection | JPA parameter binding only |
| Brute force and spam | login/signup 10 per minute per email, chat 5 per 10 s, ask 10 per minute |
| Oversized input | 10 KB body limit, field length limits, 1 KB WebSocket inbound limit |
| Cross-origin | exact origin list for REST and WebSocket |
| Prompt injection | instructions and user text sent separately; JSON output; strict parsing; fact check |
| Abusive chat | moderated before save; unavailable means refused (503) |
| Leaks | API key only on server, sent as a header; no message text or secrets logged |

## Accepted risks
- The token lives in localStorage, so successful XSS could read it.
- No token revocation or logout on the server; tokens expire.
- No email verification.
- Rate limits are per instance and keyed by email, so someone can lock out another email for a minute.
- The WebSocket feed is public and has no per-IP connection limit (global cap 2000).
- A JWT keeps its role until it expires.
