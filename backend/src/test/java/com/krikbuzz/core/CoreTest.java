package com.krikbuzz.core;

import com.krikbuzz.core.Cricket.Delivery;
import com.krikbuzz.core.Cricket.Extra;
import com.krikbuzz.core.Cricket.State;
import com.krikbuzz.core.Cricket.Wicket;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;

class CoreTest {
    private static Delivery runs(int n) { return new Delivery(n, Extra.NONE, 0, null); }

    @Test void wideAndNoBallAreNotLegalBalls() {
        State s = State.start(null)
                .apply(new Delivery(0, Extra.WIDE, 1, null))
                .apply(new Delivery(4, Extra.NO_BALL, 1, null));
        assertEquals(6, s.score());
        assertEquals(0, s.legalBalls());
        assertEquals(0, s.striker());
    }

    @Test void byesCountAsLegalBallsAndOddRunsChangeStrike() {
        State s = State.start(null).apply(new Delivery(0, Extra.BYE, 1, null));
        assertEquals(1, s.legalBalls());
        assertEquals(1, s.striker());
    }

    @Test void strikeChangesAtEndOfOver() {
        State s = State.start(null);
        for (int i = 0; i < 6; i++) s = s.apply(runs(0));
        assertEquals(1, s.striker());
        assertEquals(2, s.over());
    }

    @Test void wicketBringsInNextBatter() {
        State s = State.start(null).apply(new Delivery(0, Extra.NONE, 0, Wicket.BOWLED));
        assertEquals(1, s.wickets());
        assertEquals(2, s.striker());
    }

    @Test void chaseEndsWhenTargetReached() {
        State s = State.start(4).apply(runs(4));
        assertTrue(s.complete());
        assertThrows(IllegalStateException.class, () -> s.apply(runs(1)));
    }

    @Test void runRateUsesLegalBalls() {
        assertEquals(8.0, Cricket.runRate(8, 6));
        assertEquals(0.0, Cricket.runRate(3, 0));
    }

    @Test void simulatorAlwaysFinishesAnInningsWithinLimits() {
        for (int seed = 0; seed < 500; seed++) {
            Random random = new Random(seed);
            State s = State.start(null);
            while (!s.complete()) s = s.apply(Cricket.simulate(random));
            assertTrue(s.wickets() <= 10 && s.legalBalls() <= 120);
            assertTrue(s.striker() <= 10 && s.nonStriker() <= 10);
        }
    }

    @Test void predictionPoints() {
        assertEquals(10, PredictionRules.points("6-10", 6));
        assertEquals(3, PredictionRules.points("6-10", 5));
        assertEquals(3, PredictionRules.points("6-10", 11));
        assertEquals(0, PredictionRules.points("0-5", 11));
    }

    @Test void replayThenLiveHasNoGapsOrDuplicatesUnderConcurrentWrites() throws Exception {
        for (int round = 0; round < 50; round++) {
            var log = new ConcurrentSkipListSet<Long>();
            LongStream.rangeClosed(1, 100).forEach(log::add);
            List<Long> received = Collections.synchronizedList(new ArrayList<>());
            var pool = Executors.newFixedThreadPool(4);
            var sender = new CursorSender<Long>(40,
                    since -> log.tailSet(since, false).stream().limit(7).toList(),
                    Long::longValue, received::add, pool, e -> fail(e));
            var writer = new Thread(() -> {
                for (long i = 101; i <= 400; i++) { log.add(i); sender.signal(); }
            });
            writer.start();
            sender.signal();
            writer.join();
            long deadline = System.currentTimeMillis() + 3000;
            while (received.size() < 360 && System.currentTimeMillis() < deadline) Thread.onSpinWait();
            pool.shutdown();
            assertEquals(LongStream.rangeClosed(41, 400).boxed().toList(), received);
        }
    }

    @Test void rateLimiterAllowsFivePerTenSeconds() {
        var now = new AtomicInteger();
        var limiter = new RateLimiter(5, 10_000, now::get);
        for (int i = 0; i < 5; i++) assertTrue(limiter.tryAcquire("u"));
        assertFalse(limiter.tryAcquire("u"));
        assertTrue(limiter.tryAcquire("other"));
        now.set(10_000);
        assertTrue(limiter.tryAcquire("u"));
    }

    @Test void groundingRejectsInventedNumbersAndPlayers() {
        List<String> players = List.of("Arjun Rao", "Kabir Sen");
        String facts = "Top scorer: Arjun Rao with 42 runs from 30 balls.";
        assertTrue(Grounding.isGrounded("Arjun Rao leads with 42 runs.", facts, players));
        assertFalse(Grounding.isGrounded("Arjun Rao leads with 52 runs.", facts, players));
        assertFalse(Grounding.isGrounded("Kabir Sen leads with 42 runs.", facts, players));
        assertFalse(Grounding.isGrounded("Rao has fifty.", facts, players));
    }
}
