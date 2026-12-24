package com.buzzup.config;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
    @Value("${app.jwt-secret}") String secret;

    private SecretKeySpec key() {
        if (secret.length() < 32) throw new IllegalStateException("JWT_SECRET needs 32+ characters");
        return new SecretKeySpec(secret.getBytes(), "HmacSHA256");
    }
    @Bean JwtEncoder encoder() { return new NimbusJwtEncoder(new ImmutableSecret<>(key())); }
    @Bean JwtDecoder decoder() { return NimbusJwtDecoder.withSecretKey(key()).macAlgorithm(MacAlgorithm.HS256).build(); }
    @Bean BCryptPasswordEncoder passwords() { return new BCryptPasswordEncoder(12); }

    // CSRF is off: APIs use a bearer header, and the refresh cookie is SameSite=Strict
    @Bean SecurityFilterChain chain(HttpSecurity http) throws Exception {
        return http.csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a.requestMatchers("/api/auth/**", "/error", "/ws").permitAll().requestMatchers("/api/**").authenticated().anyRequest().permitAll())
            .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))
            .build();
    }
}
