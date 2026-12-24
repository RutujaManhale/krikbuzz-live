package com.krikbuzz.data;

import com.krikbuzz.data.Entities.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Spring Data builds parameterized queries, so user input is never concatenated into SQL. */
public final class Repos {

    public interface Users extends JpaRepository<User, UUID> {
        Optional<User> findByEmail(String email);
    }

    public interface Matches extends JpaRepository<Match, String> {
        /** SELECT ... FOR UPDATE: only one writer per match at a time, on any instance. */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select m from Match m where m.id = ?1")
        Optional<Match> lock(String id);
    }

    public interface InningsRepo extends JpaRepository<Innings, Long> {
        Optional<Innings> findByMatchIdAndGameNoAndNumber(String matchId, int gameNo, int number);
        List<Innings> findByMatchIdAndGameNoOrderByNumber(String matchId, int gameNo);
        Optional<Innings> findFirstByMatchIdAndGameNoAndCompleteFalseOrderByNumber(String matchId, int gameNo);
    }

    public interface Balls extends JpaRepository<Ball, Long> {
        List<Ball> findByMatchIdAndSeqGreaterThanOrderBySeq(String matchId, long seq, Limit limit);
        List<Ball> findByInningsIdOrderBySeq(Long inningsId);
        Optional<Ball> findByMatchIdAndSeq(String matchId, long seq);

        @Transactional @Modifying
        @Query("delete from Ball b where b.createdAt < ?1")
        int deleteOlderThan(Instant cutoff);
    }

    public interface Commentaries extends JpaRepository<Commentary, Long> {
        List<Commentary> findByBallIdIn(List<Long> ids);
    }

    public interface Predictions extends JpaRepository<Prediction, Long> {
        List<Prediction> findByInningsIdAndOverNoAndStatus(Long inningsId, int overNo, String status);
        List<Prediction> findByInningsIdAndStatus(Long inningsId, String status);
        boolean existsByUserIdAndInningsIdAndOverNo(UUID userId, Long inningsId, int overNo);
        List<Prediction> findTop20ByUserIdOrderByIdDesc(UUID userId);
    }

    public interface Leaderboard extends JpaRepository<LeaderboardEntry, Long> {
        Optional<LeaderboardEntry> findByUserIdAndMatchId(UUID userId, String matchId);

        @Query("""
                select new com.krikbuzz.data.Standing(u.id, u.name, e.points, e.correct, e.total)
                from LeaderboardEntry e, User u
                where u.id = e.userId and e.matchId = ?1
                order by e.points desc, e.correct desc, e.total asc, u.name asc""")
        List<Standing> top(String matchId, Limit limit);
    }

    public interface Chats extends JpaRepository<ChatMessage, Long> {
        List<ChatMessage> findTop50ByMatchIdOrderByIdDesc(String matchId);

        @Transactional @Modifying
        @Query("delete from ChatMessage c where c.createdAt < ?1")
        int deleteOlderThan(Instant cutoff);
    }

    public interface Audits extends JpaRepository<AuditEvent, Long> { }

    private Repos() { }
}
