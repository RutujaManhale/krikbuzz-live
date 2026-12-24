package com.krikbuzz.match;

import com.krikbuzz.core.Cricket;
import com.krikbuzz.data.Entities.Ball;
import com.krikbuzz.data.Entities.Commentary;
import com.krikbuzz.data.Entities.Innings;
import com.krikbuzz.data.Repos;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The JSON shape of a delivery, shared by REST and WebSocket. */
@Component
public class BallViews {
    public record Open(int innings, int over) { }

    public record BallView(String type, long seq, String matchId, long inningsId, int innings, int over, int ball,
                           String batter, String bowler, int runs, String extraType, int extraRuns,
                           String wicketType, String dismissed, int score, int wickets, int legalBalls,
                           double runRate, Integer target, boolean inningsEnd, Open open,
                           String commentary, String commentarySource, String createdAt) { }

    private final Repos.Balls balls;
    private final Repos.InningsRepo inningsRepo;
    private final Repos.Commentaries commentaries;

    public BallViews(Repos.Balls balls, Repos.InningsRepo inningsRepo, Repos.Commentaries commentaries) {
        this.balls = balls;
        this.inningsRepo = inningsRepo;
        this.commentaries = commentaries;
    }

    public List<BallView> after(String matchId, long since, int limit) {
        return toViews(balls.findByMatchIdAndSeqGreaterThanOrderBySeq(matchId, since, Limit.of(limit)));
    }

    public List<BallView> toViews(List<Ball> rows) {
        var innings = inningsRepo.findAllById(rows.stream().map(b -> b.inningsId).distinct().toList()).stream()
                .collect(Collectors.toMap(i -> i.id, Function.<Innings>identity()));
        var text = commentaries.findByBallIdIn(rows.stream().map(b -> b.id).toList()).stream()
                .collect(Collectors.toMap(c -> c.ballId, Function.<Commentary>identity()));
        return rows.stream().map(b -> {
            Commentary c = text.get(b.id);
            return new BallView("ball", b.seq, b.matchId, b.inningsId, innings.get(b.inningsId).number,
                    b.overNo, b.ballNo, b.batter, b.bowler, b.runsBat, b.extraType, b.extraRuns,
                    b.wicketType, b.dismissed, b.score, b.wickets, b.legalBalls,
                    Cricket.runRate(b.score, b.legalBalls), b.target, b.inningsEnd,
                    new Open(b.openInnings, b.openOver),
                    c == null ? null : c.text, c == null ? null : c.source, b.createdAt.toString());
        }).toList();
    }
}
