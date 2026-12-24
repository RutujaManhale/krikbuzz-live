package com.krikbuzz.data;

import java.util.UUID;

/** One leaderboard row. */
public record Standing(UUID userId, String name, int points, int correct, int total) { }
