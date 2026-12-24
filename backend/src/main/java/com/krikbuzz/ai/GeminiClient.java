package com.krikbuzz.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.config.AppProps;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Server-side Gemini calls. Returns empty on any failure; callers decide the fallback. */
@Component
public class GeminiClient {
    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final AppProps.Gemini config;
    private final ObjectMapper json;

    public GeminiClient(AppProps props, ObjectMapper json) {
        this.config = props.gemini();
        this.json = json;
    }

    public Optional<JsonNode> askForJson(String instruction, String input) {
        if (config.apiKey().isBlank()) return Optional.empty();
        try {
            // Instructions and untrusted input travel in separate fields.
            var body = Map.of(
                    "systemInstruction", Map.of("parts", List.of(Map.of("text", instruction))),
                    "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", input)))),
                    "generationConfig", Map.of("responseMimeType", "application/json"));
            var request = HttpRequest.newBuilder(URI.create(
                            config.baseUrl() + "/v1beta/models/" + config.model() + ":generateContent"))
                    .timeout(Duration.ofSeconds(6))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", config.apiKey()) // header, so the key is never in a URL log
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                    .build();
            for (int attempt = 0; attempt < 2; attempt++) { // one retry, server errors only
                var response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() >= 500) continue;
                if (response.statusCode() != 200) {
                    log.warn("Gemini returned HTTP {}", response.statusCode());
                    return Optional.empty();
                }
                String text = json.readTree(response.body())
                        .path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("");
                return text.isBlank() ? Optional.empty() : Optional.of(json.readTree(text));
            }
        } catch (IOException e) {
            log.warn("Gemini call failed: {}", e.getClass().getSimpleName()); // no user text in logs
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return Optional.empty();
    }
}
