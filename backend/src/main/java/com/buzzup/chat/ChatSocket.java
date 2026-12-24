package com.buzzup.chat;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.*;

// only tells a browser "something new arrived"; messages are fetched over the authorised REST API
@Configuration @EnableWebSocket
public class ChatSocket extends TextWebSocketHandler implements WebSocketConfigurer {
    private final JwtDecoder jwt;
    private final Map<String, Set<WebSocketSession>> sessions = new ConcurrentHashMap<>();
    ChatSocket(JwtDecoder jwt) { this.jwt = jwt; }

    @Override public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) { registry.addHandler(this, "/ws"); }

    // the first message is the access token, which keeps it out of URLs and logs
    @Override protected void handleTextMessage(WebSocketSession s, TextMessage m) throws Exception {
        try {
            String user = jwt.decode(m.getPayload()).getSubject();
            s.getAttributes().put("user", user);
            sessions.computeIfAbsent(user, k -> ConcurrentHashMap.newKeySet()).add(new ConcurrentWebSocketSessionDecorator(s, 5000, 8192));
        } catch (Exception e) { s.close(CloseStatus.POLICY_VIOLATION); }
    }

    @Override public void afterConnectionClosed(WebSocketSession s, CloseStatus status) {
        Object user = s.getAttributes().get("user");
        if (user != null && sessions.containsKey(user.toString()))
            sessions.get(user.toString()).removeIf(x -> x.getId().equals(s.getId()));
    }

    void ping(UUID user) {
        for (var s : sessions.getOrDefault(user.toString(), Set.of())) {
            try { s.sendMessage(new TextMessage("new")); } catch (Exception ignored) { /* polling covers it */ }
        }
    }
}
