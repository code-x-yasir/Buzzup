package com.buzzup.auth;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api")
public class AuthController {
    record Register(@NotBlank @Size(max = 80) String fullName, @NotBlank @Email String email, @Size(min = 8, max = 72) String password) {}
    record Verify(@NotNull UUID id, @Pattern(regexp = "\\d{6}") @NotNull String code) {}
    record Resend(@NotNull UUID id) {}
    record Login(@NotBlank String email, @NotBlank @Size(max = 72) String password) {}
    private final AuthService auth;
    @Value("${app.cookie-secure}") boolean secure;

    AuthController(AuthService auth) { this.auth = auth; }

    @PostMapping("/auth/register") Map<String, UUID> register(@Valid @RequestBody Register r) {
        return Map.of("id", auth.register(r.fullName(), r.email(), r.password()));
    }
    @PostMapping("/auth/resend-otp") void resend(@Valid @RequestBody Resend r) { auth.resend(r.id()); }
    @PostMapping("/auth/verify-otp") Map<String, String> verify(@Valid @RequestBody Verify v, HttpServletResponse res) {
        return reply(auth.verify(v.id(), v.code()), res);
    }
    @PostMapping("/auth/login") Map<String, String> login(@Valid @RequestBody Login l, HttpServletResponse res) {
        return reply(auth.login(l.email(), l.password()), res);
    }
    @PostMapping("/auth/refresh") Map<String, String> refresh(@CookieValue("refresh") String token, HttpServletResponse res) {
        return reply(auth.refresh(token), res);
    }
    @PostMapping("/auth/logout") void logout(@CookieValue(value = "refresh", defaultValue = "") String token, HttpServletResponse res) {
        auth.logout(token);
        cookie(res, "", 0);
    }
    private Map<String, String> reply(AuthService.Tokens t, HttpServletResponse res) {
        cookie(res, t.refresh(), 14 * 86400);
        return Map.of("accessToken", t.access());
    }
    private void cookie(HttpServletResponse res, String value, long age) {
        res.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("refresh", value).httpOnly(true).secure(secure)
            .sameSite("Strict").path("/api/auth").maxAge(age).build().toString());
    }
}
