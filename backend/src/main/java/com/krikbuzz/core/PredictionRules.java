package com.krikbuzz.core;

import java.util.List;

/** 10 points for the right bucket, 3 for a neighbouring bucket, 0 otherwise. */
public final class PredictionRules {
    public static final List<String> BUCKETS = List.of("0-5", "6-10", "11+");

    public static String bucketOf(int runs) {
        return runs <= 5 ? "0-5" : runs <= 10 ? "6-10" : "11+";
    }

    public static int points(String predicted, int runs) {
        int picked = BUCKETS.indexOf(predicted);
        if (picked < 0) throw new IllegalArgumentException("Unknown bucket");
        int distance = Math.abs(picked - BUCKETS.indexOf(bucketOf(runs)));
        return distance == 0 ? 10 : distance == 1 ? 3 : 0;
    }

    private PredictionRules() { }
}
