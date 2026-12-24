package com.krikbuzz.ai;

import com.krikbuzz.config.AppProps;
import com.krikbuzz.core.Grounding;
import com.krikbuzz.core.RateLimiter;
import com.krikbuzz.data.Entities.Ball;
import com.krikbuzz.data.Entities.Commentary;
import com.krikbuzz.data.Repos;
import com.krikbuzz.match.Teams;
import com.krikbuzz.realtime.EventBus;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.concurrent.*;

/**
 * Runs on its own small, bounded pool. If the queue is full, old jobs are dropped: the ball has
 * already been delivered. A per-minute budget protects the API quota; other balls get a
 * template line, labelled TEMPLATE.
 */
@Service
public class CommentaryService {
    private static final String INSTRUCTION = """
            Write one short, lively cricket commentary line (under 25 words) about exactly the delivery
            described. Use only its names, numbers and events. Do not mention totals, history or anything
            not stated. Reply as JSON: {"line":"..."}""";

    private final GeminiClient gemini;
    private final Repos.Commentaries commentaries;
    private final EventBus bus;
    private final RateLimiter budget;
    private final ExecutorService pool = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(50), new ThreadPoolExecutor.DiscardOldestPolicy());

    public CommentaryService(GeminiClient gemini, Repos.Commentaries commentaries, EventBus bus, AppProps props) {
        this.gemini = gemini;
        this.commentaries = commentaries;
        this.bus = bus;
        this.budget = new RateLimiter(props.gemini().commentaryPerMinute(), 60_000, System::currentTimeMillis);
    }

    public void enqueue(Ball ball) {
        pool.execute(() -> write(ball));
    }

    private void write(Ball ball) {
        try {
            String facts = describe(ball);
            String line = null;
            // Spend the AI budget on the moments that matter.
            boolean bigMoment = ball.wicketType != null || ball.runsBat >= 4;
            if (bigMoment && budget.tryAcquire("commentary")) {
                line = gemini.askForJson(INSTRUCTION, facts)
                        .map(reply -> reply.path("line").asText())
                        .filter(text -> Grounding.isGrounded(text, facts, Teams.all()))
                        .orElse(null);
            }
            var row = new Commentary();
            row.ballId = ball.id;
            row.text = line != null ? line : template(ball);
            row.source = line != null ? "AI" : "TEMPLATE";
            commentaries.save(row);
            bus.publish(new EventBus.Event("commentary", ball.matchId, ball.seq, null));
        } catch (RuntimeException e) {
            LoggerFactory.getLogger(getClass()).warn("Commentary skipped for seq {}", ball.seq);
        }
    }

    static String describe(Ball b) {
        return "Bowler: " + b.bowler + ". Batter: " + b.batter + ". Over " + b.overNo + ", ball " + b.ballNo
                + ". Runs off the bat: " + b.runsBat + (b.runsBat == 4 ? " (a four)" : b.runsBat == 6 ? " (a six)" : "")
                + ". Extra: " + b.extraType + " " + b.extraRuns + "."
                + (b.wicketType == null ? " No wicket."
                : " WICKET: " + b.dismissed + " is out " + b.wicketType + ".");
    }

    static String template(Ball b) {
        if (b.wicketType != null) {
            return b.dismissed + " is out, " + b.wicketType.toLowerCase().replace('_', ' ') + "! Breakthrough with "
                    + b.bowler + " bowling.";
        }
        return switch (b.extraType) {
            case "WIDE" -> "Wide from " + b.bowler + ".";
            case "NO_BALL" -> "No ball by " + b.bowler + ".";
            case "BYE" -> "Byes taken off " + b.bowler + ".";
            case "LEG_BYE" -> "Leg bye off the pads.";
            default -> switch (b.runsBat) {
                case 0 -> "Dot ball. " + b.bowler + " keeps " + b.batter + " quiet.";
                case 4 -> "FOUR! " + b.batter + " finds the boundary.";
                case 6 -> "SIX! " + b.batter + " sends it over the rope.";
                default -> b.batter + " works it away for " + b.runsBat + ".";
            };
        };
    }
}
