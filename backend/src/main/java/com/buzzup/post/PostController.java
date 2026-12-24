package com.buzzup.post;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/posts")
public class PostController {
    record NewPost(@NotBlank @Size(max = 2000) String body) {}
    record NewComment(@NotBlank @Size(max = 500) String body) {}

    // a post is visible to its author, their college and their followers, unless either side blocked the other
    private static final String VISIBLE = """
         from posts p join users u on u.id=p.author_id join users m on m.id=:me
         where (u.institution_id=m.institution_id
             or exists(select 1 from follows f where f.follower_id=m.id and f.followee_id=u.id))
           and not exists(select 1 from user_blocks b where (b.blocker_id=m.id and b.blocked_id=u.id) or (b.blocker_id=u.id and b.blocked_id=m.id))
        """;
    private final JdbcClient db;
    private final MediaStorage media;
    PostController(JdbcClient db, MediaStorage media) { this.db = db; this.media = media; }

    @GetMapping("/feed") List<Map<String, Object>> feed(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "0") int page) {
        // followed authors get a 12 hour head start, so the feed stays mostly chronological
        return db.sql("""
            select p.id, p.body, p.media_url, p.media_type, p.created_at, u.full_name as author, u.avatar_url, p.author_id=m.id as mine,
              (select count(*) from post_likes l where l.post_id=p.id) as likes,
              exists(select 1 from post_likes l where l.post_id=p.id and l.user_id=m.id) as liked,
              (select count(*) from comments c where c.post_id=p.id) as comments
            """ + VISIBLE + """
            order by p.created_at + case when exists(select 1 from follows f where f.follower_id=m.id and f.followee_id=u.id)
              then interval '12 hours' else interval '0' end desc, p.id limit 20 offset :offset""")
            .param("me", id(jwt)).param("offset", Math.clamp(page, 0, 10_000) * 20).query().listOfRows();
    }

    @PostMapping(consumes = "multipart/form-data")
    void create(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "") String body,
            @RequestParam(required = false) org.springframework.web.multipart.MultipartFile file) {
        String text = body.replace("\r\n", "\n").trim();
        boolean attached = file != null && !file.isEmpty();
        if (text.length() > 2000 || (text.isEmpty() && !attached))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add up to 2000 characters or a file");
        var m = attached ? media.upload(file) : null;
        db.sql("insert into posts(author_id, body, media_url, media_id, media_type) values (?,?,?,?,?)")
            .params(id(jwt), text, m == null ? null : m.url(), m == null ? null : m.id(), m == null ? null : m.type()).update();
    }

    @DeleteMapping("/{post}") void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID post) {
        var row = db.sql("delete from posts where id=? and author_id=? returning media_type, media_id")
            .params(post, id(jwt)).query().listOfRows().stream().findFirst().orElseThrow(PostController::notFound);
        if (row.get("media_id") != null) media.delete((String) row.get("media_type"), (String) row.get("media_id"));
    }

    @PostMapping("/{post}/like") void like(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID post) {
        requireVisible(id(jwt), post);
        db.sql("insert into post_likes values (?,?) on conflict do nothing").params(post, id(jwt)).update();
    }

    @DeleteMapping("/{post}/like") void unlike(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID post) {
        db.sql("delete from post_likes where post_id=? and user_id=?").params(post, id(jwt)).update();
    }

    @GetMapping("/{post}/comments") List<Map<String, Object>> comments(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID post) {
        requireVisible(id(jwt), post);
        return db.sql("""
            select c.id, c.body, u.full_name as author from comments c join users u on u.id=c.author_id
            where c.post_id=:post and not exists(select 1 from user_blocks b
              where (b.blocker_id=:me and b.blocked_id=u.id) or (b.blocker_id=u.id and b.blocked_id=:me))
            order by c.created_at limit 100""").param("post", post).param("me", id(jwt)).query().listOfRows();
    }

    @PostMapping("/{post}/comments") void comment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID post, @Valid @RequestBody NewComment c) {
        requireVisible(id(jwt), post);
        db.sql("insert into comments(post_id, author_id, body) values (?,?,?)").params(post, id(jwt), c.body().trim()).update();
    }

    private void requireVisible(UUID me, UUID post) {
        int found = db.sql("select count(*) " + VISIBLE + " and p.id=:post").param("me", me).param("post", post).query(Integer.class).single();
        if (found == 0) throw notFound();
    }
    private static UUID id(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
    private static ResponseStatusException notFound() { return new ResponseStatusException(HttpStatus.NOT_FOUND, "Post not found"); }
}
