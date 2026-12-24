package com.buzzup.user;
import com.buzzup.post.MediaStorage;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class AvatarController {
    private final JdbcClient db;
    private final MediaStorage media;
    AvatarController(JdbcClient db, MediaStorage media) { this.db = db; this.media = media; }

    @PostMapping("/api/users/me/avatar")
    void upload(@AuthenticationPrincipal Jwt jwt, @RequestParam MultipartFile file) {
        if (!String.valueOf(file.getContentType()).startsWith("image/"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a JPG, PNG or WebP image");
        UUID me = UUID.fromString(jwt.getSubject());
        var old = db.sql("select avatar_id from users where id=?").param(me).query().singleRow().get("avatar_id");
        var image = media.upload(file);
        db.sql("update users set avatar_url=?, avatar_id=? where id=?")
            .params(image.url().replace("/upload/", "/upload/c_fill,g_face,w_200,h_200/"), image.id(), me).update();
        if (old != null) media.delete("image", (String) old);
    }
}
