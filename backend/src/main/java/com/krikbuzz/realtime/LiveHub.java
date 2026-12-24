package com.krikbuzz.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.core.CursorSender;
import com.krikbuzz.data.Repos;
import com.krikbuzz.match.BallViews;
import com.krikbuzz.match.BallViews.BallView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.concurrent.*;

/** Keeps the connected clients of this server instance and a small cache of recent balls. */
@Component
public class LiveHub {
    private static final Logger log = LoggerFactory.getLogger(LiveHub.class);
    private static final int CACHE_SIZE = 300;
    private static final int MAX_CLIENTS = 2000; // protects memory; raise only after load testing

    private record Client(String matchId, WebSocketSession socket, CursorSender<BallView> sender) { }

    private final Map<String, Client> clients = new ConcurrentHashMap<>();
    private final Map<String, NavigableMap<Long, BallView>> cache = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final BallViews views;
    private final Repos.Matches matches;
    private final ObjectMapper json;

    public LiveHub(BallViews views, Repos.Matches matches, ObjectMapper json) {
        this.views = views;
        this.matches = matches;
        this.json = json;
    }

    public void connect(WebSocketSession raw, String matchId, Long since) throws IOException {
        var match = matches.findById(matchId).orElse(null);
        if (match == null || clients.size() >= MAX_CLIENTS) {
            raw.close(match == null ? CloseStatus.BAD_DATA : CloseStatus.SERVICE_OVERLOAD);
            return;
        }
        // A slow client is disconnected rather than allowed to use unlimited memory.
        var socket = new ConcurrentWebSocketSessionDecorator(raw, 5_000, 1024 * 1024);
        long start = since == null ? match.lastSeq : Math.max(0, Math.min(since, match.lastSeq));
        var sender = new CursorSender<BallView>(start, after -> after(matchId, after), BallView::seq,
                ball -> send(socket, ball), executor, e -> drop(socket, e));
        clients.put(raw.getId(), new Client(matchId, socket, sender)); // register first...
        sender.signal(); // ...then replay. A ball saved in between signals again, so none is missed.
    }

    public void disconnect(WebSocketSession socket) {
        clients.remove(socket.getId());
    }

    /** Loads newly committed balls into the cache, then wakes the clients of that match. */
    public void newBalls(String matchId) {
        var recent = cache.computeIfAbsent(matchId, id -> new ConcurrentSkipListMap<>());
        synchronized (recent) {
            long last = recent.isEmpty()
                    ? matches.findById(matchId).map(m -> Math.max(0, m.lastSeq - CACHE_SIZE)).orElse(0L)
                    : recent.lastKey();
            views.after(matchId, last, CACHE_SIZE).forEach(b -> recent.put(b.seq(), b));
            while (recent.size() > CACHE_SIZE) recent.pollFirstEntry();
        }
        clients.values().stream().filter(c -> c.matchId().equals(matchId)).forEach(c -> c.sender().signal());
    }

    /** Safety net: Redis Pub/Sub can drop a signal, so also check every few seconds. */
    @Scheduled(fixedDelay = 3000)
    void catchUp() {
        clients.values().stream().map(Client::matchId).distinct().forEach(this::newBalls);
    }

    private List<BallView> after(String matchId, long seq) {
        var recent = cache.get(matchId);
        if (recent != null) {
            synchronized (recent) {
                // Use the cache only if it starts early enough to have no hole after `seq`.
                if (!recent.isEmpty() && recent.firstKey() <= seq + 1) {
                    return List.copyOf(recent.tailMap(seq, false).values());
                }
            }
        }
        return views.after(matchId, seq, 200);
    }

    public void commentaryReady(String matchId, long seq) {
        var updated = views.after(matchId, seq - 1, 1);
        if (updated.isEmpty() || updated.get(0).seq() != seq) return;
        var recent = cache.get(matchId);
        if (recent != null) {
            synchronized (recent) { recent.replace(seq, updated.get(0)); }
        }
        broadcast(matchId, Map.of("type", "commentary", "matchId", matchId, "seq", seq,
                "commentary", updated.get(0).commentary(), "commentarySource", updated.get(0).commentarySource()));
    }

    public void broadcast(String matchId, Object message) {
        clients.values().stream().filter(c -> c.matchId().equals(matchId))
                .forEach(c -> executor.execute(() -> {
                    try {
                        send(c.socket(), message);
                    } catch (RuntimeException e) {
                        drop(c.socket(), e);
                    }
                }));
    }

    private void send(WebSocketSession socket, Object message) {
        try {
            socket.sendMessage(new TextMessage(json.writeValueAsString(message)));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void drop(WebSocketSession socket, RuntimeException cause) {
        log.debug("Closing socket: {}", cause.toString());
        clients.remove(socket.getId());
        try {
            socket.close(CloseStatus.SESSION_NOT_RELIABLE);
        } catch (IOException ignored) {
            // already closed
        }
    }
}
