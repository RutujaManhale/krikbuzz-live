package com.krikbuzz.match;

import com.krikbuzz.core.Cricket;
import com.krikbuzz.core.PredictionRules;
import com.krikbuzz.data.Entities.*;
import com.krikbuzz.data.Repos;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * The only code that changes match state. Every method that writes first locks the match row,
 * so bowling and predicting can never interleave.
 */
@Service
public class MatchEngine {
    private final Repos.Matches matches;
    private final Repos.InningsRepo inningsRepo;
    private final Repos.Balls balls;
    private final Repos.Predictions predictions;
    private final Repos.Leaderboard leaderboard;
    private final Random random = new Random();

    public MatchEngine(Repos.Matches matches, Repos.InningsRepo inningsRepo, Repos.Balls balls,
                       Repos.Predictions predictions, Repos.Leaderboard leaderboard) {
        this.matches = matches;
        this.inningsRepo = inningsRepo;
        this.balls = balls;
        this.predictions = predictions;
        this.leaderboard = leaderboard;
    }

    /**
     * Bowls one ball. Returns empty if paused or another instance bowled within minGap.
     * The ball is committed when this method returns, so callers broadcast only saved balls.
     */
    @Transactional
    public Optional<Ball> bowl(String matchId, Duration minGap, boolean ignorePause) {
        Match match = lock(matchId);
        Instant now = Instant.now();
        if (match.paused && !ignorePause) return Optional.empty();
        if (match.lastBallAt != null && match.lastBallAt.plus(minGap).isAfter(now)) return Optional.empty();

        Innings innings = currentInnings(match);
        int number = innings.number;
        var state = new Cricket.State(innings.score, innings.wickets, innings.legalBalls,
                innings.striker, innings.nonStriker, innings.nextBatter, innings.target);
        var delivery = Cricket.simulate(random);
        var after = state.apply(delivery);
        int over = state.over();

        Ball ball = new Ball();
        ball.matchId = matchId;
        ball.inningsId = innings.id;
        ball.seq = ++match.lastSeq;
        ball.overNo = over;
        ball.ballNo = state.legalBalls() % 6 + 1;
        ball.batter = Teams.batting(number).get(state.striker());
        ball.bowler = Teams.bowling(number).get(Cricket.bowlerPosition(over));
        ball.runsBat = delivery.runsBat();
        ball.extraType = delivery.extra().name();
        ball.extraRuns = delivery.extraRuns();
        if (delivery.wicket() != null) {
            ball.wicketType = delivery.wicket().name();
            ball.dismissed = ball.batter;
        }
        ball.score = after.score();
        ball.wickets = after.wickets();
        ball.legalBalls = after.legalBalls();
        ball.target = after.target();
        ball.inningsEnd = after.complete();
        ball.createdAt = now;

        innings.score = after.score();
        innings.wickets = after.wickets();
        innings.legalBalls = after.legalBalls();
        innings.striker = after.striker();
        innings.nonStriker = after.nonStriker();
        innings.nextBatter = after.nextBatter();
        innings.startedOver = over; // predictions for this over are now locked
        innings.complete = after.complete();
        match.lastBallAt = now;

        ball.openInnings = number;
        ball.openOver = over < Cricket.MAX_OVERS ? over + 1 : 0;
        if (after.complete()) {
            Innings next = startNextInnings(match, innings);
            ball.openInnings = next.number;
            ball.openOver = 1;
        }
        balls.saveAndFlush(ball);

        boolean overFinished = delivery.legal() && after.legalBalls() % 6 == 0;
        if (overFinished || after.complete()) scoreOver(match.id, innings.id, over);
        if (after.complete()) voidRemaining(innings.id);
        return Optional.of(ball);
    }

    private Innings startNextInnings(Match match, Innings finished) {
        var next = new Innings();
        next.matchId = match.id;
        if (finished.number == 1) {
            next.number = 2;
            next.target = finished.score + 1;
        } else {
            match.gameNo++; // the demo never ends: a new game starts
            next.number = 1;
        }
        next.gameNo = match.gameNo;
        return inningsRepo.save(next);
    }

    private void scoreOver(String matchId, Long inningsId, int over) {
        int runs = balls.findByInningsIdOrderBySeq(inningsId).stream()
                .filter(b -> b.overNo == over)
                .mapToInt(b -> b.runsBat + b.extraRuns)
                .sum();
        for (Prediction p : predictions.findByInningsIdAndOverNoAndStatus(inningsId, over, "PENDING")) {
            p.points = PredictionRules.points(p.bucket, runs);
            p.overRuns = runs;
            p.status = "SCORED";
            var entry = leaderboard.findByUserIdAndMatchId(p.userId, matchId).orElseGet(() -> {
                var e = new LeaderboardEntry();
                e.userId = p.userId;
                e.matchId = matchId;
                return leaderboard.save(e);
            });
            entry.points += p.points;
            entry.total++;
            if (p.points == 10) entry.correct++;
        }
    }

    private void voidRemaining(Long inningsId) {
        predictions.findByInningsIdAndStatus(inningsId, "PENDING").forEach(p -> p.status = "VOID");
    }

    /** The match lock makes "is this over still open?" and the insert one atomic step. */
    @Transactional
    public Prediction predict(String matchId, UUID userId, int inningsNumber, int over, String bucket) {
        Match match = lock(matchId);
        Innings current = currentInnings(match);
        if (current.number != inningsNumber || over != current.startedOver + 1 || over > Cricket.MAX_OVERS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Predictions for that over are not open");
        }
        if (predictions.existsByUserIdAndInningsIdAndOverNo(userId, current.id, over)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already predicted this over");
        }
        var prediction = new Prediction();
        prediction.userId = userId;
        prediction.inningsId = current.id;
        prediction.overNo = over;
        prediction.bucket = bucket;
        return predictions.saveAndFlush(prediction);
    }

    @Transactional
    public void setPaused(String matchId, boolean paused) {
        lock(matchId).paused = paused;
    }

    public Innings currentInnings(Match match) {
        return inningsRepo.findFirstByMatchIdAndGameNoAndCompleteFalseOrderByNumber(match.id, match.gameNo)
                .orElseThrow(() -> new IllegalStateException("No open innings"));
    }

    /** Innings of the current game, for read endpoints. */
    public List<Innings> currentGame(Match match) {
        return inningsRepo.findByMatchIdAndGameNoOrderByNumber(match.id, match.gameNo);
    }

    private Match lock(String matchId) {
        return matches.lock(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
    }
}
