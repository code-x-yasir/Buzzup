package com.buzzup.auth;
import java.security.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    public record Tokens(String access, String refresh) {}
    private final JdbcClient db;
    private final JavaMailSender mail;
    private final BCryptPasswordEncoder passwords;
    private final JwtEncoder jwt;
    @org.springframework.beans.factory.annotation.Value("${MAIL_FROM:no-reply@buzzup.local}") String from;
    private final SecureRandom random = new SecureRandom();

    AuthService(JdbcClient db, JavaMailSender mail, BCryptPasswordEncoder passwords, JwtEncoder jwt) {
        this.db = db; this.mail = mail; this.passwords = passwords; this.jwt = jwt;
    }

    @Transactional
    public UUID register(String name, String rawEmail, String password) {
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (institution(email).isEmpty()) throw error(HttpStatus.BAD_REQUEST, "Use your approved college email");
        if (db.sql("select count(*) from users where email=?").param(email).query(Integer.class).single() > 0)
            throw error(HttpStatus.CONFLICT, "This email is already registered. Log in instead");
        db.sql("delete from email_otp_verifications where email=? and sent_at < now() - interval '60 seconds'").param(email).update();
        UUID id = UUID.randomUUID();
        String code = code();
        int added = db.sql("""
            insert into email_otp_verifications(id,email,full_name,password_hash,code_hash,expires_at)
            values (?,?,?,?,?, now() + interval '5 minutes') on conflict (email) do nothing""")
            .params(id, email, name.trim(), passwords.encode(password), passwords.encode(code)).update();
        if (added == 0) throw error(HttpStatus.TOO_MANY_REQUESTS, "Wait a minute before requesting another code");
        send(email, code);
        return id;
    }

    @Transactional
    public void resend(UUID id) {
        String code = code();
        String email = db.sql("""
            update email_otp_verifications set code_hash=?, attempts=0, sent_at=now(), expires_at=now() + interval '5 minutes'
            where id=? and sent_at < now() - interval '60 seconds' returning email""")
            .params(passwords.encode(code), id).query(String.class).optional()
            .orElseThrow(() -> error(HttpStatus.TOO_MANY_REQUESTS, "Wait a minute, or register again"));
        send(email, code);
    }

    // not transactional, so a failed attempt is still counted
    public Tokens verify(UUID id, String code) {
        String hash = db.sql("update email_otp_verifications set attempts=attempts+1 where id=? and attempts<5 and expires_at>now() returning code_hash")
            .param(id).query(String.class).optional()
            .orElseThrow(() -> error(HttpStatus.BAD_REQUEST, "Code expired or too many attempts"));
        if (!passwords.matches(code, hash)) throw error(HttpStatus.BAD_REQUEST, "Incorrect code");
        var p = db.sql("delete from email_otp_verifications where id=? returning email, full_name, password_hash")
            .param(id).query().singleRow();
        String email = (String) p.get("email");
        UUID user = db.sql("insert into users(institution_id,email,full_name,password_hash) values (?,?,?,?) returning id")
            .params(institution(email).orElseThrow(), email, p.get("full_name"), p.get("password_hash"))
            .query(UUID.class).single();
        return issue(user);
    }

    public Tokens login(String email, String password) {
        var row = db.sql("select id, password_hash from users where email=?")
            .param(email.trim().toLowerCase(Locale.ROOT)).query().listOfRows();
        if (row.isEmpty() || !passwords.matches(password, (String) row.getFirst().get("password_hash")))
            throw error(HttpStatus.UNAUTHORIZED, "Wrong email or password");
        return issue((UUID) row.getFirst().get("id"));
    }

    public Tokens refresh(String token) {
        UUID user = db.sql("delete from refresh_tokens where token_hash=? and expires_at>now() returning user_id")
            .param(sha(token)).query(UUID.class).optional()
            .orElseThrow(() -> error(HttpStatus.UNAUTHORIZED, "Please log in again"));
        return issue(user);
    }

    public void logout(String token) { db.sql("delete from refresh_tokens where token_hash=?").param(sha(token)).update(); }

    private Tokens issue(UUID user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.sql("insert into refresh_tokens values (?,?, now() + interval '14 days')").params(sha(refresh), user).update();
        var now = java.time.Instant.now();
        var claims = JwtClaimsSet.builder().subject(user.toString()).issuedAt(now).expiresAt(now.plusSeconds(900)).build();
        String access = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new Tokens(access, refresh);
    }

    private Optional<UUID> institution(String email) {
        return db.sql("select institution_id from institution_domains where domain=?")
            .param(email.substring(email.indexOf('@') + 1)).query(UUID.class).optional();
    }
    private String code() { return "%06d".formatted(random.nextInt(1_000_000)); }
    private void send(String to, String code) {
        var m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(to);
        m.setSubject("Your BuzzUp code");
        m.setText("Your code is " + code + ". It expires in 5 minutes.");
        mail.send(m);
    }
    private static String sha(String s) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes())); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static ResponseStatusException error(HttpStatus s, String message) { return new ResponseStatusException(s, message); }
}
