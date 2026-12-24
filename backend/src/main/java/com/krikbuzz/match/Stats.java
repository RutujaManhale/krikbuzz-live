package com.krikbuzz.match;

import com.krikbuzz.data.Entities.Ball;

import java.util.*;

/** Player figures calculated from stored balls. */
public final class Stats {
    public record Batter(String name, int runs, int balls, boolean out) { }
    public record Bowler(String name, int wickets, int runs, int legalBalls) { }

    public static List<Batter> batting(List<Ball> balls) {
        var map = new LinkedHashMap<String, Batter>();
        for (Ball b : balls) {
            var old = map.getOrDefault(b.batter, new Batter(b.batter, 0, 0, false));
            map.put(b.batter, new Batter(b.batter, old.runs() + b.runsBat,
                    old.balls() + (b.extraType.equals("WIDE") ? 0 : 1),
                    old.out() || b.batter.equals(b.dismissed)));
        }
        return List.copyOf(map.values());
    }

    public static List<Bowler> bowling(List<Ball> balls) {
        var map = new LinkedHashMap<String, Bowler>();
        for (Ball b : balls) {
            var old = map.getOrDefault(b.bowler, new Bowler(b.bowler, 0, 0, 0));
            boolean bye = b.extraType.endsWith("BYE"); // byes are not the bowler's fault
            boolean legal = !b.extraType.equals("WIDE") && !b.extraType.equals("NO_BALL");
            boolean credit = b.wicketType != null && !b.wicketType.equals("RUN_OUT");
            map.put(b.bowler, new Bowler(b.bowler, old.wickets() + (credit ? 1 : 0),
                    old.runs() + b.runsBat + (bye ? 0 : b.extraRuns),
                    old.legalBalls() + (legal ? 1 : 0)));
        }
        return List.copyOf(map.values());
    }

    private Stats() { }
}
