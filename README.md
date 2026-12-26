# 

# \# KRIKBUZZ LIVE

# Every Ball. Every Fan. Every Moment.

# 

# \## Project Status

# 

# | Part | State |

# |---|---|

# | Core Java logic (rules, scoring, replay sender, rate limit, AI checks) | 11 tests pass |

# | Database migration | Applied successfully to PostgreSQL |

# | Frontend | Type-checks, builds, 6 tests pass |

# | Spring Boot backend | Compiled and runs successfully; 18 Maven tests pass |

# | AI integration | AI features tested locally; real Gemini API calls not verified |

# | Deployment | Pending |

# 

# The backend and frontend have been tested locally. Public deployment is still pending.

# 

# \## Run it on your computer

# 

# Install: JDK 21, Maven 3.9+, Node.js 22, Git, Docker Desktop (start it).

# 

# 1\. Unzip and open a terminal in the `krikbuzz-live` folder.

# 2\. Copy the settings file: `cp .env.example .env` (Windows: `copy .env.example .env`).

# 3\. In `.env` set `JWT\_SECRET` (32+ random characters), `GEMINI\_API\_KEY`, and optionally

# &#x20;  `ADMIN\_EMAIL` / `ADMIN\_PASSWORD`.

# 4\. `docker compose up -d`

# 5\. Terminal 1: `cd backend` then `mvn test`, then `mvn spring-boot:run`

# 6\. Terminal 2: `cd frontend` then `npm install`, then `npm run dev`

# 7\. Open http://localhost:5173. Check http://localhost:8080/api/health shows `{"status":"ok"}`.

# 

# Stop with Ctrl+C, then `docker compose down`.

# 

# \## Common problems

# 

# | Symptom | Cause |

# |---|---|

# | `JWT\_SECRET must be at least 32 characters` | `.env` is missing or the secret is short |

# | Connection refused on 5432 | Docker is not running, or another PostgreSQL uses the port |

# | Chat says moderation is unavailable | missing or wrong `GEMINI\_API\_KEY` or model (intended: fail closed) |

# | Commentary never shows the AI tag | same as above, or the AI line failed the fact check |

# 

# \## More

# 

# \[Architecture](ARCHITECTURE.md) · \[API](API\_DOCUMENTATION.md) · \[Security](SECURITY.md) ·

# \[Testing](TESTING.md) · \[Deployment](DEPLOYMENT.md) · \[Walkthrough](WALKTHROUGH.md)

# 

# \## Known limitations

# 

# \- No free hit, wide runs beyond 1, retired batters or super over.

# \- One demo match; the selector lists whatever the database holds.

# \- Rate limits are per server instance.

# \- AI number checking cannot catch every wrong pairing of a correct number and name.

# \- Balls and chat older than `RETENTION\_HOURS` are deleted.

# \- The frontend ships as one large bundle (about 268 KB gzipped).

# \- Spring Boot 3.5 no longer receives open-source updates; the spec asked for Spring Boot 3.

# 

