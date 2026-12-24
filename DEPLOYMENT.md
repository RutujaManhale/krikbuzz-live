# Deployment (not yet performed)

Do this only after `mvn test` passes locally. Push the project to GitHub first.

1. **Neon:** create a database. Convert the connection string to JDBC form:
   `jdbc:postgresql://HOST/DB?sslmode=require`, with user and password in separate variables.
2. **Render:** new Web Service, root directory `backend`, runtime Docker, health check `/api/health`.
   Set `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`, `JWT_SECRET`, `GEMINI_API_KEY`,
   `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ALLOWED_ORIGINS`.
3. **Vercel:** import the repo, root directory `frontend`, set `VITE_API_URL=https://YOUR.onrender.com`.
4. Set Render's `ALLOWED_ORIGINS` to the exact Vercel address (no trailing slash) and redeploy.
5. If your backend is not on `onrender.com`, edit `connect-src` in `frontend/vercel.json`.
6. Verify from a phone: health URL, live score over HTTPS, chat, a prediction.

## Free tier limits that affect an always-live match
- Render free services sleep when idle, which stops the simulator.
- Neon Free gives 100 compute hours a month, about 400 hours at 0.25 CU. A match writing every
  2.5 s never lets the database sleep, so it would run out after about 16 days.
  Storage is 1 GB; `RETENTION_HOURS` keeps usage bounded.
- Gemini free quotas are limited. `COMMENTARY_PER_MINUTE` caps commentary calls; chat and questions
  use the same key.

For a hackathon, deploy shortly before judging. For a permanent demo, use paid tiers.
Redis is only needed with more than one backend instance (`REDIS_ENABLED=true`, `REDIS_URL`).
