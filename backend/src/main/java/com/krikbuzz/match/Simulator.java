package com.krikbuzz.match;

import com.krikbuzz.ai.CommentaryService;
import com.krikbuzz.ai.SummaryService;
import com.krikbuzz.config.AppProps;
import com.krikbuzz.data.Entities.Ball;
import com.krikbuzz.data.Repos;
import com.krikbuzz.realtime.EventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/** Server-owned match clock. Starts with the application. */
@Component
public class Simulator {
    private static final Logger log = LoggerFactory.getLogger(Simulator.class);
    public static final String MATCH_ID = "demo";

    private final MatchEngine engine;
    private final EventBus bus;
    private final CommentaryService commentary;
    private final SummaryService summaries;
    private final AppProps props;
    private final Repos.Balls balls;
    private final Repos.Chats chats;

    public Simulator(MatchEngine engine, EventBus bus, CommentaryService commentary, SummaryService summaries,
                     AppProps props, Repos.Balls balls, Repos.Chats chats) {
        this.engine = engine;
        this.bus = bus;
        this.commentary = commentary;
        this.summaries = summaries;
        this.props = props;
        this.balls = balls;
        this.chats = chats;
    }

    @Scheduled(fixedRateString = "${app.simulator-interval-ms}")
    void tick() {
        if (!props.simulatorEnabled()) return;
        try {
            // 80% of the interval: tolerates timer jitter but stops a second instance bowling too.
            bowlOne(Duration.ofMillis(props.simulatorIntervalMs() * 8 / 10), false);
        } catch (RuntimeException e) {
            log.error("Simulator tick failed; will retry", e);
        }
    }

    public boolean bowlOne(Duration minGap, boolean ignorePause) {
        var saved = engine.bowl(MATCH_ID, minGap, ignorePause); // committed here
        saved.ifPresent(this::announce);
        return saved.isPresent();
    }

    private void announce(Ball ball) {
        bus.publish(new EventBus.Event("ball", ball.matchId, ball.seq, null)); // broadcast first
        commentary.enqueue(ball); // AI later, on its own threads
        if (ball.inningsEnd) summaries.summarise(ball.inningsId);
    }

    /** Stops an endless match from filling a small database. */
    @Scheduled(fixedDelay = 3_600_000, initialDelay = 60_000)
    void prune() {
        var cutoff = Instant.now().minus(Duration.ofHours(props.retentionHours()));
        balls.deleteOlderThan(cutoff);
        chats.deleteOlderThan(cutoff);
    }
}
