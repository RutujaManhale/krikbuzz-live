# 20-minute walkthrough

Rehearse only after the backend runs. Do not claim anything you have not seen working.

| Min | Show | Say |
|---|---|---|
| 0–2 | Landing, match centre | The problem and the one-picture architecture (ARCHITECTURE.md) |
| 2–5 | `Cricket.java`, `Simulator.java` | **1. Simulator.** A server timer. `simulate` picks a weighted random delivery; `State.apply` is a pure function for score, strike, wickets. Wides and no-balls do not add a legal ball. |
| 5–6 | `MatchEngine.bowl` | **2. Sequence numbers.** Lock the match row, `++lastSeq`, save, commit. A rollback reverts both, so there are no gaps. Unique (match, seq) is the backstop. |
| 6–9 | `CursorSender.java` | **3. Reconnect.** The client sends its last seq. **4. Race.** No separate replay and live modes: register first, then "send everything after my cursor". A signal during a drain causes another pass. |
| 9–12 | `predict`, `scoreOver` | **5. Predictions.** Same lock as bowling, so an over cannot start between check and insert. Only the next over is open. Scored in the ball's transaction. |
| 12–14 | `MatchQuestionService` | **6. No invented stats.** Facts from the database, AI cites them, numbers and names are checked, fixed sentences or refusal otherwise. Admit the limit: a right number on the wrong player could pass if both are cited. |
| 14–15 | `MatchController.chat` | **7. Moderation.** Auth, size, rate, AI check, then save. No answer from AI means 503. |
| 15–17 | Diagram | **8. At 100,000 users** one instance's sockets and fan-out fail first, then reconnect reads on the database. Nothing is load tested. **9. Redis** only carries "something changed"; every instance reads PostgreSQL. A 3 s catch-up covers lost messages. The row lock and last-ball time stop double bowling. |
| 17–19 | SECURITY.md | **10. Security.** Roles from the server, BCrypt, signed JWT, limits, escaping, accepted risks. |
| 19–20 | | Limitations and next steps |

## Likely questions
- *Why not replay then subscribe?* A ball saved between the two steps is lost.
- *Why is AI off the broadcast path?* It takes seconds; the ball is published first and commentary follows as a second message.
- *What if the commentary queue fills?* The oldest job is dropped and that ball keeps no commentary.
