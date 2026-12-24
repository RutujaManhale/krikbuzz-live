package com.krikbuzz.web;

import com.krikbuzz.ai.MatchQuestionService;
import com.krikbuzz.ai.ModerationService;
import com.krikbuzz.core.Cricket;
import com.krikbuzz.core.RateLimiter;
import com.krikbuzz.data.Entities.*;
import com.krikbuzz.data.Repos;
import com.krikbuzz.match.*;
import com.krikbuzz.realtime.EventBus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.*;

/** The user id always comes from the verified token, never from the request body. */
@RestController
@RequestMapping("/api")
public class MatchController {
    public record PredictionRequest(@Min(1) @Max(2) int innings, @Min(1) @Max(20) int over,
                                    @NotNull @Pattern(regexp = "0-5|6-10|11\\+") String bucket) { }
    public record ChatRequest(@NotBlank @Size(max = 280) String text) { }
    public record AskRequest(@NotBlank @Size(max = 200) String question) { }
    public record SimulateRequest(@Pattern(regexp = "ball|pause|resume") String action) { }

    private final Repos.Matches matches;
    private final Repos.Balls balls;
    private final Repos.Users users;
    private final Repos.Chats chats;
    private final Repos.Predictions predictions;
    private final Repos.InningsRepo inningsRepo;
    private final Repos.Leaderboard leaderboard;
    private final Repos.Audits audits;
    private final MatchEngine engine;
    private final Simulator simulator;
    private final BallViews views;
    private final ModerationService moderation;
    private final MatchQuestionService questions;
    private final EventBus bus;
    private final RateLimiter chatLimit = new RateLimiter(5, 10_000, System::currentTimeMillis);
    private final RateLimiter askLimit = new RateLimiter(10, 60_000, System::currentTimeMillis);

    public MatchController(Repos.Matches matches, Repos.Balls balls, Repos.Users users, Repos.Chats chats,
                           Repos.Predictions predictions, Repos.InningsRepo inningsRepo,
                           Repos.Leaderboard leaderboard, Repos.Audits audits, MatchEngine engine,
                           Simulator simulator, BallViews views, ModerationService moderation,
                           MatchQuestionService questions, EventBus bus) {
        this.matches = matches;
        this.balls = balls;
        this.users = users;
        this.chats = chats;
        this.predictions = predictions;
        this.inningsRepo = inningsRepo;
        this.leaderboard = leaderboard;
        this.audits = audits;
        this.engine = engine;
        this.simulator = simulator;
        this.views = views;
        this.moderation = moderation;
        this.questions = questions;
        this.bus = bus;
    }

    @GetMapping("/health")
    Map<String, String> health() {
        return Map.of("status", "ok");
    }

    @GetMapping("/matches")
    Map<String, Object> list() {
        return Map.of("matches", matches.findAll().stream().map(m -> Map.of(
                "id", m.id, "teamA", m.teamA, "teamB", m.teamB, "status", m.paused ? "PAUSED" : "LIVE")).toList());
    }

    @GetMapping("/matches/{id}/balls")
    Map<String, Object> balls(@PathVariable String id, @RequestParam(defaultValue = "0") long since) {
        find(id);
        return Map.of("balls", views.after(id, Math.max(0, since), 1000));
    }

    /** Snapshot for first load: the current innings plus where to start the WebSocket. */
    @GetMapping("/matches/{id}/state")
    Map<String, Object> state(@PathVariable String id) {
        Match match = find(id); // read lastSeq BEFORE the balls, so a newer ball is replayed, not lost
        List<Innings> game = engine.currentGame(match);
        Innings current = game.get(game.size() - 1);
        var rows = balls.findByInningsIdOrderBySeq(current.id);
        if (rows.isEmpty() && game.size() > 1) rows = balls.findByInningsIdOrderBySeq(game.get(game.size() - 2).id);
        long lastSeq = rows.isEmpty() ? match.lastSeq : Math.max(match.lastSeq, rows.get(rows.size() - 1).seq);
        var open = Map.of("innings", current.number,
                "over", current.startedOver < Cricket.MAX_OVERS ? current.startedOver + 1 : 0);
        return Map.of("lastSeq", lastSeq, "game", match.gameNo, "paused", match.paused, "open", open,
                "teams", List.of(match.teamA, match.teamB), "balls", views.toViews(rows));
    }

    @GetMapping("/matches/{id}/insights")
    Map<String, Object> insights(@PathVariable String id) {
        var innings = engine.currentGame(find(id)).stream().map(i -> {
            var rows = balls.findByInningsIdOrderBySeq(i.id);
            var overs = new TreeMap<Integer, Integer>();
            rows.forEach(b -> overs.merge(b.overNo, b.runsBat + b.extraRuns, Integer::sum));
            var view = new LinkedHashMap<String, Object>();
            view.put("innings", i.number);
            view.put("overs", overs.entrySet().stream()
                    .map(e -> Map.of("over", e.getKey(), "runs", e.getValue())).toList());
            view.put("batters", Stats.batting(rows));
            view.put("bowlers", Stats.bowling(rows));
            view.put("summary", i.summary);
            return view;
        }).toList();
        return Map.of("innings", innings);
    }

    @GetMapping("/matches/{id}/leaderboard")
    Map<String, Object> leaderboard(@PathVariable String id) {
        find(id);
        return Map.of("leaderboard", leaderboard.top(id, Limit.of(50))); // names only, never emails
    }

    @PostMapping("/matches/{id}/predictions")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Object> predict(@PathVariable String id, @Valid @RequestBody PredictionRequest request,
                                @AuthenticationPrincipal Jwt jwt) {
        Prediction p = engine.predict(id, userId(jwt), request.innings(), request.over(), request.bucket());
        return Map.of("id", p.id, "innings", request.innings(), "over", p.overNo, "bucket", p.bucket,
                "status", p.status);
    }

    @GetMapping("/matches/{id}/predictions/me")
    Map<String, Object> mine(@PathVariable String id, @AuthenticationPrincipal Jwt jwt) {
        var list = predictions.findTop20ByUserIdOrderByIdDesc(userId(jwt)).stream().map(p -> {
            var innings = inningsRepo.findById(p.inningsId).orElseThrow();
            var view = new LinkedHashMap<String, Object>();
            view.put("id", p.id);
            view.put("game", innings.gameNo);
            view.put("innings", innings.number);
            view.put("over", p.overNo);
            view.put("bucket", p.bucket);
            view.put("status", p.status);
            view.put("points", p.points);
            view.put("overRuns", p.overRuns);
            return view;
        }).toList();
        return Map.of("predictions", list);
    }

    @GetMapping("/matches/{id}/chat")
    Map<String, Object> history(@PathVariable String id) {
        find(id);
        var rows = new ArrayList<>(chats.findTop50ByMatchIdOrderByIdDesc(id));
        Collections.reverse(rows);
        return Map.of("messages", rows.stream().map(MatchController::chatView).toList());
    }

    /** Order matters: authenticate, validate, rate limit, moderate, and only then save and send. */
    @PostMapping("/matches/{id}/chat")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Object> chat(@PathVariable String id, @Valid @RequestBody ChatRequest request,
                             @AuthenticationPrincipal Jwt jwt) {
        find(id);
        User user = users.findById(userId(jwt))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
        if (!chatLimit.tryAcquire(user.id.toString())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Slow down: 5 messages per 10 seconds");
        }
        String text = request.text().strip();
        var verdict = moderation.check(text).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "Chat moderation is unavailable. Please try again shortly."));
        if (!verdict.allowed()) {
            audits.save(new AuditEvent("CHAT_BLOCKED", user.id));
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Message blocked by moderation");
        }
        var message = new ChatMessage();
        message.matchId = id;
        message.userId = user.id;
        message.userName = user.name;
        message.text = text;
        chats.save(message);
        var view = chatView(message);
        bus.publish(new EventBus.Event("chat", id, 0, view));
        return view;
    }

    @PostMapping("/matches/{id}/ask")
    Map<String, String> ask(@PathVariable String id, @Valid @RequestBody AskRequest request,
                            @AuthenticationPrincipal Jwt jwt) {
        if (!askLimit.tryAcquire(userId(jwt).toString())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many questions. Wait a minute.");
        }
        return Map.of("answer", questions.answer(find(id), request.question().strip()));
    }

    /** ADMIN only (enforced in SecurityConfig). Body is optional; the default bowls one ball. */
    @PostMapping("/matches/{id}/simulate")
    Map<String, Object> simulate(@PathVariable String id,
                                 @Valid @RequestBody(required = false) SimulateRequest request,
                                 @AuthenticationPrincipal Jwt jwt) {
        find(id);
        if (!id.equals(Simulator.MATCH_ID)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only the demo match can be simulated");
        }
        String action = request == null || request.action() == null ? "ball" : request.action();
        if (action.equals("ball")) simulator.bowlOne(Duration.ZERO, true);
        else engine.setPaused(id, action.equals("pause"));
        audits.save(new AuditEvent("SIMULATE_" + action.toUpperCase(Locale.ROOT), userId(jwt)));
        return Map.of("action", action);
    }

    private static Map<String, Object> chatView(ChatMessage m) {
        return Map.of("type", "chat", "id", m.id, "userId", m.userId.toString(), "name", m.userName,
                "text", m.text, "createdAt", m.createdAt.toString());
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private Match find(String id) {
        return matches.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
    }
}
