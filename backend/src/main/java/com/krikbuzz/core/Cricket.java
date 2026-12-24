package com.krikbuzz.core;

import java.util.Random;

/** The rules of cricket used by the app. Plain Java, no framework, easy to test. */
public final class Cricket {
    public static final int MAX_OVERS = 20;

    public enum Extra { NONE, WIDE, NO_BALL, BYE, LEG_BYE }

    public enum Wicket { BOWLED, CAUGHT, LBW, STUMPED, RUN_OUT }

    /** One delivery. runsBat = runs off the bat, extraRuns = wides, no-ball, byes or leg byes. */
    public record Delivery(int runsBat, Extra extra, int extraRuns, Wicket wicket) {
        public boolean legal() { return extra != Extra.WIDE && extra != Extra.NO_BALL; }
        public int total() { return runsBat + extraRuns; }
    }

    /** Score and batting order of one innings. Batters are positions 0..10. */
    public record State(int score, int wickets, int legalBalls, int striker, int nonStriker,
                        int nextBatter, Integer target) {
        public static State start(Integer target) { return new State(0, 0, 0, 0, 1, 2, target); }

        /** Over being bowled by the NEXT delivery, starting at 1. */
        public int over() { return legalBalls / 6 + 1; }

        public boolean complete() {
            return wickets >= 10 || legalBalls >= MAX_OVERS * 6 || (target != null && score >= target);
        }

        public State apply(Delivery d) {
            if (complete()) throw new IllegalStateException("Innings is over");
            int legal = legalBalls + (d.legal() ? 1 : 0);
            int s = striker, ns = nonStriker, next = nextBatter, w = wickets;
            // Batters cross when they run an odd number. A wide or no-ball penalty run is not "run".
            int ran = d.runsBat() + (d.legal() ? d.extraRuns() : d.extraRuns() - 1);
            if (ran % 2 == 1) { int t = s; s = ns; ns = t; }
            if (d.wicket() != null) {
                w++;
                if (w < 10) s = next++;
            }
            if (d.legal() && legal % 6 == 0) { int t = s; s = ns; ns = t; }
            return new State(score + d.total(), w, legal, s, ns, next, target);
        }
    }

    /** Five bowlers (team positions 6..10) take turns, one over each. */
    public static int bowlerPosition(int over) { return 10 - ((over - 1) % 5); }

    public static double runRate(int score, int legalBalls) {
        return legalBalls == 0 ? 0 : Math.round(score * 600.0 / legalBalls) / 100.0;
    }

    /** Random but realistic delivery. Pass a seeded Random for repeatable tests. */
    public static Delivery simulate(Random random) {
        int r = random.nextInt(100);
        if (r < 30) return new Delivery(0, Extra.NONE, 0, null);
        if (r < 58) return new Delivery(1, Extra.NONE, 0, null);
        if (r < 66) return new Delivery(2, Extra.NONE, 0, null);
        if (r < 67) return new Delivery(3, Extra.NONE, 0, null);
        if (r < 79) return new Delivery(4, Extra.NONE, 0, null);
        if (r < 85) return new Delivery(6, Extra.NONE, 0, null);
        if (r < 90) {
            Wicket[] kinds = Wicket.values();
            return new Delivery(0, Extra.NONE, 0, kinds[random.nextInt(kinds.length)]);
        }
        if (r < 94) return new Delivery(0, Extra.WIDE, 1, null);
        if (r < 96) return new Delivery(random.nextInt(3), Extra.NO_BALL, 1, null);
        if (r < 98) return new Delivery(0, Extra.BYE, 1 + random.nextInt(2), null);
        return new Delivery(0, Extra.LEG_BYE, 1, null);
    }

    private Cricket() { }
}
