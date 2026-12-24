package com.krikbuzz.ai;

import com.krikbuzz.core.Grounding;
import com.krikbuzz.data.Entities.Ball;
import com.krikbuzz.data.Repos;
import com.krikbuzz.match.Stats;
import com.krikbuzz.match.Teams;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.stereotype.Service;

import java.util.Comparator;

/** Writes one summary when an innings ends, off the simulator thread. */
@Service
@EnableAsync
public class SummaryService {
    private static final String INSTRUCTION = """
            Summarise this cricket innings in two sentences using only these facts.
            Reply as JSON: {"summary":"..."}""";

    private final GeminiClient gemini;
    private final Repos.InningsRepo inningsRepo;
    private final Repos.Balls balls;

    public SummaryService(GeminiClient gemini, Repos.InningsRepo inningsRepo, Repos.Balls balls) {
        this.gemini = gemini;
        this.inningsRepo = inningsRepo;
        this.balls = balls;
    }

    @Async
    public void summarise(long inningsId) {
        var innings = inningsRepo.findById(inningsId).orElseThrow();
        var bowled = balls.findByInningsIdOrderBySeq(inningsId);
        var top = Stats.batting(bowled).stream().max(Comparator.comparingInt(Stats.Batter::runs));
        String facts = "Total " + innings.score + " for " + innings.wickets + " in " + innings.legalBalls / 6 + "."
                + innings.legalBalls % 6 + " overs."
                + top.map(b -> " Top scorer " + b.name() + " with " + b.runs() + " runs.").orElse("");
        innings.summary = gemini.askForJson(INSTRUCTION, facts)
                .map(reply -> reply.path("summary").asText())
                .filter(text -> Grounding.isGrounded(text, facts, Teams.all()))
                .orElse(facts);
        inningsRepo.save(innings);
    }
}
