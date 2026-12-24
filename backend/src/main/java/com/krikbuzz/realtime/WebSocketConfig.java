package com.krikbuzz.realtime;

import com.krikbuzz.config.AppProps;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;

/**
 * /ws?matchId=demo&since=123. The socket only sends public match data. It accepts no commands:
 * anything that writes goes through authenticated REST.
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {
    private final LiveHub hub;
    private final AppProps props;

    public WebSocketConfig(LiveHub hub, AppProps props) {
        this.hub = hub;
        this.props = props;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(new Handler(), "/ws")
                .setAllowedOrigins(props.allowedOrigins().toArray(String[]::new));
    }

    private class Handler extends TextWebSocketHandler {
        @Override
        public void afterConnectionEstablished(WebSocketSession session) throws IOException {
            session.setTextMessageSizeLimit(1024);
            var query = UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams();
            String matchId = query.getFirst("matchId");
            String since = query.getFirst("since");
            if (matchId == null || (since != null && !since.matches("\\d{1,18}"))) {
                session.close(CloseStatus.BAD_DATA);
                return;
            }
            hub.connect(session, matchId, since == null ? null : Long.parseLong(since));
        }

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
            session.close(CloseStatus.POLICY_VIOLATION); // clients have nothing to say here
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
            hub.disconnect(session);
        }
    }
}
