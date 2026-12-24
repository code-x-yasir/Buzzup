package com.buzzup.chat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/chats")
public class ChatController {
    record Message(@NotBlank @Size(max = 2000) String body) {}
    // you can message someone if either of you follows the other and neither is blocked
    private static final String CONTACTS = """
         from users u where u.id<>:me
           and exists(select 1 from follows f where (f.follower_id=:me and f.followee_id=u.id) or (f.follower_id=u.id and f.followee_id=:me))
           and not exists(select 1 from user_blocks b where (b.blocker_id=:me and b.blocked_id=u.id) or (b.blocker_id=u.id and b.blocked_id=:me))
        """;
    private final JdbcClient db;
    private final ChatSocket socket;
    ChatController(JdbcClient db, ChatSocket socket) { this.db = db; this.socket = socket; }

    @GetMapping List<Map<String, Object>> contacts(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("""
            select u.id, u.full_name as name, u.avatar_url,
              (select count(*) from messages x where x.sender_id=u.id and x.recipient_id=:me and x.read_at is null) as unread,
              (select max(created_at) from messages x where (x.sender_id=u.id and x.recipient_id=:me) or (x.sender_id=:me and x.recipient_id=u.id)) as latest
            """ + CONTACTS + " order by latest desc nulls last, name").param("me", id(jwt)).query().listOfRows();
    }

    @GetMapping("/{other}/messages") List<Map<String, Object>> history(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID other) {
        UUID me = id(jwt);
        require(me, other);
        if (db.sql("update messages set read_at=now() where sender_id=? and recipient_id=? and read_at is null").params(other, me).update() > 0)
            socket.ping(other);
        return db.sql("""
            select * from (select id, body, created_at, sender_id=:me as mine, read_at is not null as seen from messages
              where (sender_id=:me and recipient_id=:other) or (sender_id=:other and recipient_id=:me)
              order by created_at desc limit 100) recent order by created_at""")
            .param("me", me).param("other", other).query().listOfRows();
    }

    @PostMapping("/{other}/messages") void send(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID other, @Valid @RequestBody Message m) {
        UUID me = id(jwt);
        require(me, other);
        db.sql("insert into messages(sender_id, recipient_id, body) values (?,?,?)").params(me, other, m.body().trim()).update();
        socket.ping(other);
    }

    private void require(UUID me, UUID other) {
        if (db.sql("select count(*) " + CONTACTS + " and u.id=:other").param("me", me).param("other", other).query(Integer.class).single() == 0)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Follow this person to message them");
    }
    private static UUID id(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
