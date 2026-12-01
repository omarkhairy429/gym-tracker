package com.gymtracker;

import com.gymtracker.Dto.*;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final boolean registrationEnabled;

    public AuthController(JdbcClient jdbc, PasswordEncoder encoder, JwtService jwt,
                          @Value("${app.registration-enabled}") boolean registrationEnabled) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.jwt = jwt;
        this.registrationEnabled = registrationEnabled;
    }

    @PostMapping("/auth/register")
    public AuthRes register(@Valid @RequestBody RegisterReq r) {
        if (!registrationEnabled) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Sign-ups are closed.");
        String email = r.email().trim().toLowerCase();
        boolean exists = jdbc.sql("select count(*) from users where email=:e").param("e", email)
                .query(Integer.class).single() > 0;
        if (exists) throw new ResponseStatusException(HttpStatus.CONFLICT, "That email is already registered.");
        long id = jdbc.sql("insert into users(email,password_hash,display_name) values (:e,:p,:n) returning id")
                .param("e", email).param("p", encoder.encode(r.password())).param("n", r.displayName().trim())
                .query(Long.class).single();
        return new AuthRes(jwt.create(id), new UserRes(id, email, r.displayName().trim()));
    }

    @PostMapping("/auth/login")
    public AuthRes login(@Valid @RequestBody LoginReq r) {
        String email = r.email().trim().toLowerCase();
        record Row(long id, String hash, String name) {}
        Row row = jdbc.sql("select id,password_hash,display_name from users where email=:e").param("e", email)
                .query((rs, i) -> new Row(rs.getLong("id"), rs.getString("password_hash"), rs.getString("display_name")))
                .optional().orElse(null);
        if (row == null || !encoder.matches(r.password(), row.hash()))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong email or password.");
        return new AuthRes(jwt.create(row.id()), new UserRes(row.id(), email, row.name()));
    }

    @GetMapping("/users/me")
    public UserRes me(@AuthenticationPrincipal Long userId) {
        return jdbc.sql("select id,email,display_name from users where id=:id").param("id", userId)
                .query((rs, i) -> new UserRes(rs.getLong("id"), rs.getString("email"), rs.getString("display_name")))
                .optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }
}
