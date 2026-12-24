package com.krikbuzz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.krikbuzz.ai.GeminiClient;
import com.krikbuzz.data.Repos;
import com.krikbuzz.match.MatchEngine;
import com.krikbuzz.match.Simulator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Needs a real, EMPTY PostgreSQL database. Run `docker compose up -d` first;
 * it creates krikbuzz_test. Gemini is mocked.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/krikbuzz_test",
        "app.jwt-secret=test-secret-test-secret-test-secret-123",
        "app.simulator-enabled=false",
        "app.admin-email=admin@test.local",
        "app.admin-password=admin-password-123",
        "app.redis-enabled=false",
        "app.allowed-origins=http://localhost:5173"})
@AutoConfigureMockMvc
class ApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired MatchEngine engine;
    @Autowired Simulator simulator;
    @Autowired Repos.Users users;
    @MockitoBean GeminiClient gemini;
    @LocalServerPort int port;

    private org.springframework.test.web.servlet.ResultActions send(String path, String body, String token)
            throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) request.header("Authorization", "Bearer " + token);
        return mvc.perform(request);
    }

    private String signup(String extraField) throws Exception {
        String email = "fan" + System.nanoTime() + "@test.local";
        var body = "{\"email\":\"%s\",\"password\":\"Password123!\",\"name\":\"Fan\"%s}".formatted(email, extraField);
        var result = send("/api/auth/signup", body, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("FAN")).andReturn();
        String hash = users.findByEmail(email).orElseThrow().passwordHash;
        assertTrue(hash.startsWith("$2"));
        send("/api/auth/login", "{\"email\":\"%s\",\"password\":\"wrong-password\"}".formatted(email), null)
                .andExpect(status().isUnauthorized());
        return json.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private void moderationSays(String decision) {
        when(gemini.askForJson(anyString(), anyString())).thenReturn(Optional.of(
                JsonNodeFactory.instance.objectNode().put("decision", decision).put("reason", "test")));
    }

    @Test void healthAndSecurity() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
        send("/api/matches/demo/chat", "{\"text\":\"hi\"}", null).andExpect(status().isUnauthorized());
        send("/api/matches/demo/chat", "{\"text\":\"hi\"}", "forged.token.here").andExpect(status().isUnauthorized());
        // Asking for ADMIN at signup is ignored.
        String fan = signup(",\"role\":\"ADMIN\"");
        send("/api/matches/demo/simulate", "{}", fan).andExpect(status().isForbidden());
        send("/api/auth/signup", "{\"email\":\"bad\",\"password\":\"1\",\"name\":\"\"}", null)
                .andExpect(status().isBadRequest());
    }

    @Test void adminCanSimulate() throws Exception {
        var result = send("/api/auth/login",
                "{\"email\":\"admin@test.local\",\"password\":\"admin-password-123\"}", null).andReturn();
        String token = json.readTree(result.getResponse().getContentAsString()).get("token").asText();
        send("/api/matches/demo/simulate", "{}", token).andExpect(status().isOk());
    }

    @Test void ballsAreSavedInSequence() throws Exception {
        for (int i = 0; i < 20; i++) engine.bowl("demo", Duration.ZERO, true);
        var body = mvc.perform(get("/api/matches/demo/balls?since=0")).andReturn().getResponse().getContentAsString();
        var balls = json.readTree(body).get("balls");
        for (int i = 1; i < balls.size(); i++) {
            assertEquals(balls.get(i - 1).get("seq").asLong() + 1, balls.get(i).get("seq").asLong());
        }
    }

    @Test void onlyOneOfManyIdenticalPredictionsSucceeds() throws Exception {
        String token = signup("");
        var state = json.readTree(mvc.perform(get("/api/matches/demo/state")).andReturn()
                .getResponse().getContentAsString());
        String body = "{\"innings\":%d,\"over\":%d,\"bucket\":\"6-10\"}".formatted(
                state.get("open").get("innings").asInt(), state.get("open").get("over").asInt());
        var pool = Executors.newFixedThreadPool(8);
        var calls = Collections.<Callable<Integer>>nCopies(8,
                () -> send("/api/matches/demo/predictions", body, token).andReturn().getResponse().getStatus());
        var codes = new ArrayList<Integer>();
        for (var future : pool.invokeAll(calls)) codes.add(future.get());
        pool.shutdown();
        assertEquals(1, Collections.frequency(codes, 201));
        assertEquals(7, Collections.frequency(codes, 409));
    }

    @Test void chatModerationAndRateLimit() throws Exception {
        String token = signup("");
        moderationSays("BLOCK");
        send("/api/matches/demo/chat", "{\"text\":\"abuse\"}", token).andExpect(status().isUnprocessableEntity());
        when(gemini.askForJson(anyString(), anyString())).thenReturn(Optional.empty());
        send("/api/matches/demo/chat", "{\"text\":\"hello\"}", token).andExpect(status().isServiceUnavailable());
        moderationSays("ALLOW");
        for (int i = 0; i < 3; i++) {
            send("/api/matches/demo/chat", "{\"text\":\"six!\"}", token).andExpect(status().isCreated());
        }
        send("/api/matches/demo/chat", "{\"text\":\"six!\"}", token).andExpect(status().isTooManyRequests());
    }

    @Test void unknownQuestionIsRefusedWhenAiIsDown() throws Exception {
        String token = signup("");
        engine.bowl("demo", Duration.ZERO, true);
        when(gemini.askForJson(anyString(), anyString())).thenReturn(Optional.empty());
        send("/api/matches/demo/ask", "{\"question\":\"Who won the 2011 World Cup?\"}", token)
                .andExpect(jsonPath("$.answer").value("The available match data cannot answer that question."));
    }

    @Test void twoSocketsReplayThenReceiveLiveInOrder() throws Exception {
        engine.bowl("demo", Duration.ZERO, true);
        var first = new Collector();
        var second = new Collector();
        var one = first.connect(0);
        var two = second.connect(0);
        for (int i = 0; i < 5; i++) simulator.bowlOne(Duration.ZERO, true);
        Thread.sleep(1500);
        for (var collector : List.of(first, second)) {
            List<Long> seqs = List.copyOf(collector.seqs);
            assertFalse(seqs.isEmpty());
            for (int i = 0; i < seqs.size(); i++) assertEquals(seqs.get(0) + i, seqs.get(i));
        }
        assertEquals(first.seqs, second.seqs);
        one.close();
        two.close();
    }

    class Collector extends TextWebSocketHandler {
        final List<Long> seqs = new CopyOnWriteArrayList<>();

        WebSocketSession connect(long since) throws Exception {
            var headers = new WebSocketHttpHeaders();
            headers.setOrigin("http://localhost:5173");
            return new StandardWebSocketClient().execute(this, headers,
                    URI.create("ws://localhost:" + port + "/ws?matchId=demo&since=" + since)).get(5, TimeUnit.SECONDS);
        }

        @Override protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
            var node = json.readTree(message.getPayload());
            if (node.get("type").asText().equals("ball")) seqs.add(node.get("seq").asLong());
        }
    }
}
