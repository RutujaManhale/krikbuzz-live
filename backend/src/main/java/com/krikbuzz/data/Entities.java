package com.krikbuzz.data;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/** Database rows. Public fields keep them short; they are never accepted from a request body. */
public final class Entities {

    @Entity(name = "User") @Table(name = "users")
    public static class User {
        @Id public UUID id = UUID.randomUUID();
        public String email;
        public String name;
        @Column(name = "password_hash") public String passwordHash;
        public String role = "FAN";
        @Column(name = "created_at") public Instant createdAt = Instant.now();
    }

    @Entity(name = "Match") @Table(name = "matches")
    public static class Match {
        @Id public String id;
        @Column(name = "team_a") public String teamA;
        @Column(name = "team_b") public String teamB;
        @Column(name = "game_no") public int gameNo;
        @Column(name = "last_seq") public long lastSeq;
        @Column(name = "last_ball_at") public Instant lastBallAt;
        public boolean paused;
    }

    @Entity(name = "Innings") @Table(name = "innings")
    public static class Innings {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
        @Column(name = "match_id") public String matchId;
        @Column(name = "game_no") public int gameNo;
        public int number;
        public int score;
        public int wickets;
        @Column(name = "legal_balls") public int legalBalls;
        @Column(name = "started_over") public int startedOver;
        public int striker = 0;
        @Column(name = "non_striker") public int nonStriker = 1;
        @Column(name = "next_batter") public int nextBatter = 2;
        public Integer target;
        public boolean complete;
        public String summary;
        @Column(name = "created_at") public Instant createdAt = Instant.now();
    }

    @Entity(name = "Ball") @Table(name = "balls")
    public static class Ball {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
        @Column(name = "match_id") public String matchId;
        @Column(name = "innings_id") public Long inningsId;
        public long seq;
        @Column(name = "over_no") public int overNo;
        @Column(name = "ball_no") public int ballNo;
        public String batter;
        public String bowler;
        @Column(name = "runs_bat") public int runsBat;
        @Column(name = "extra_type") public String extraType;
        @Column(name = "extra_runs") public int extraRuns;
        @Column(name = "wicket_type") public String wicketType;
        public String dismissed;
        public int score;
        public int wickets;
        @Column(name = "legal_balls") public int legalBalls;
        public Integer target;
        @Column(name = "innings_end") public boolean inningsEnd;
        @Column(name = "open_innings") public int openInnings;
        @Column(name = "open_over") public int openOver;
        @Column(name = "created_at") public Instant createdAt = Instant.now();
    }

    @Entity(name = "Commentary") @Table(name = "ai_commentary")
    public static class Commentary {
        @Id @Column(name = "ball_id") public Long ballId;
        public String text;
        public String source;
        @Column(name = "created_at") public Instant createdAt = Instant.now();
    }

    @Entity(name = "Prediction") @Table(name = "predictions")
    public static class Prediction {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
        @Column(name = "user_id") public UUID userId;
        @Column(name = "innings_id") public Long inningsId;
        @Column(name = "over_no") public int overNo;
        public String bucket;
        public String status = "PENDING";
        public int points;
        @Column(name = "over_runs") public Integer overRuns;
        @Column(name = "created_at") public Instant createdAt = Instant.now();
    }

    @Entity(name = "LeaderboardEntry") @Table(name = "leaderboard_entries")
    public static class LeaderboardEntry {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
        @Column(name = "user_id") public UUID userId;
        @Column(name = "match_id") public String matchId;
        public int points;
        public int correct;
        public int total;
    }

    @Entity(name = "ChatMessage") @Table(name = "chat_messages")
    public static class ChatMessage {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
        @Column(name = "match_id") public String matchId;
        @Column(name = "user_id") public UUID userId;
        @Column(name = "user_name") public String userName;
        public String text;
        @Column(name = "created_at") public Instant createdAt = Instant.now();
    }

    @Entity(name = "AuditEvent") @Table(name = "audit_events")
    public static class AuditEvent {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
        public String type;
        @Column(name = "user_id") public UUID userId;
        @Column(name = "created_at") public Instant createdAt = Instant.now();

        public AuditEvent() { }
        public AuditEvent(String type, UUID userId) { this.type = type; this.userId = userId; }
    }

    private Entities() { }
}
