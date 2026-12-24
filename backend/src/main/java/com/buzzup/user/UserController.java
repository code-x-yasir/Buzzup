package com.buzzup.user;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/users")
public class UserController {
    record Profile(@Pattern(regexp = "[a-z0-9_]{3,20}", message = "3-20 lowercase letters, digits or _") @NotNull String username,
        @Size(max = 60) String department, @Min(1) @Max(10) Integer semester, @Size(max = 300) String bio,
        @Size(max = 200) String interests, boolean discoverable) {}
    private final JdbcClient db;
    UserController(JdbcClient db) { this.db = db; }

    @GetMapping("/me") Map<String, Object> me(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("""
            select u.full_name as name, u.avatar_url, i.name as college, p.username, p.department, p.semester, p.bio,
              array_to_string(p.interests, ', ') as interests, coalesce(p.discoverable, true) as discoverable,
              (select count(*) from follows where followee_id=u.id) as followers,
              (select count(*) from follows where follower_id=u.id) as following
            from users u join institutions i on i.id=u.institution_id left join user_profiles p on p.user_id=u.id
            where u.id=?""").param(UUID.fromString(jwt.getSubject())).query().singleRow();
    }

    @PutMapping("/me") void save(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Profile p) {
        String interests = p.interests() == null ? "" : String.join(",", Arrays.stream(p.interests().split(","))
            .map(s -> s.trim().toLowerCase(Locale.ROOT)).filter(s -> !s.isEmpty()).distinct().toList());
        try {
            db.sql("""
                insert into user_profiles(user_id,username,department,semester,bio,interests,discoverable)
                values (?,?,?,?,?,string_to_array(?, ','),?)
                on conflict (user_id) do update set username=excluded.username, department=excluded.department,
                  semester=excluded.semester, bio=excluded.bio, interests=excluded.interests, discoverable=excluded.discoverable""")
                .params(UUID.fromString(jwt.getSubject()), p.username(), p.department() == null ? null : p.department().trim(),
                    p.semester(), p.bio(), interests, p.discoverable()).update();
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That username is taken");
        }
    }
}
