package com.buzzup.user;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api")
public class RecommendationController {
    // override any weight in application.properties
    @Value("${app.weights.college:50}") int college;
    @Value("${app.weights.department:15}") int department;
    @Value("${app.weights.semester:10}") int semester;
    @Value("${app.weights.interests:10}") int interests;
    @Value("${app.weights.mutual:15}") int mutual;
    @Value("${app.weights.active:5}") int active;
    private final JdbcClient db;
    RecommendationController(JdbcClient db) { this.db = db; }

    @GetMapping("/recommendations")
    List<Map<String, Object>> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "0") int page) {
        UUID me = UUID.fromString(jwt.getSubject());
        db.sql("update users set last_active_at=now() where id=?").param(me).update();
        return db.sql("""
            select u.id, u.full_name as name, u.avatar_url, p.username, p.department, i.name as college,
              (case when u.institution_id=m.institution_id then :college else 0 end
               + case when lower(p.department)=lower(mp.department) and p.department<>'' then :department else 0 end
               + case when p.semester=mp.semester then :semester else 0 end
               + case when p.interests && mp.interests then :interests else 0 end
               + case when exists(select 1 from follows a join follows b on b.follower_id=a.followee_id
                   where a.follower_id=m.id and b.followee_id=u.id) then :mutual else 0 end
               + case when u.last_active_at > now() - interval '7 days' then :active else 0 end) as score
            from users u
            join user_profiles p on p.user_id=u.id
            join institutions i on i.id=u.institution_id
            join users m on m.id=:me
            left join user_profiles mp on mp.user_id=m.id
            where u.id<>m.id and p.discoverable
              and not exists(select 1 from follows f where f.follower_id=m.id and f.followee_id=u.id)
              and not exists(select 1 from recommendation_interactions r where r.user_id=m.id and r.target_id=u.id and r.action='DISMISS')
              and not exists(select 1 from user_blocks b where (b.blocker_id=m.id and b.blocked_id=u.id) or (b.blocker_id=u.id and b.blocked_id=m.id))
            order by score desc, u.id limit 20 offset :offset""")
            .param("college", college).param("department", department).param("semester", semester)
            .param("interests", interests).param("mutual", mutual).param("active", active)
            .param("me", me).param("offset", Math.clamp(page, 0, 10_000) * 20).query().listOfRows();
    }

    @PostMapping("/recommendations/{target}/dismiss")
    void dismiss(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID target) { record(UUID.fromString(jwt.getSubject()), target, "DISMISS"); }

    @Transactional @PostMapping("/users/{target}/follow")
    public void follow(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID target) {
        UUID me = UUID.fromString(jwt.getSubject());
        int added = db.sql("""
            insert into follows(follower_id, followee_id)
            select ?, u.id from users u join user_profiles p on p.user_id=u.id
            where u.id=? and u.id<>? and p.discoverable
              and not exists(select 1 from user_blocks b where (b.blocker_id=? and b.blocked_id=u.id) or (b.blocker_id=u.id and b.blocked_id=?))
            on conflict do nothing""").params(me, target, me, me, me).update();
        if (added == 1) record(me, target, "FOLLOW");
    }

    @DeleteMapping("/users/{target}/follow")
    void unfollow(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID target) {
        db.sql("delete from follows where follower_id=? and followee_id=?").params(UUID.fromString(jwt.getSubject()), target).update();
    }

    private void record(UUID me, UUID target, String action) {
        db.sql("insert into recommendation_interactions(user_id,target_id,action) select ?, id, ? from users where id=? on conflict do nothing")
            .params(me, action, target).update();
    }
}
