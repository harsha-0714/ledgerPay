package com.ledgerpay.auth;

import com.ledgerpay.account.Account;
import com.ledgerpay.account.AccountRepository;
import com.ledgerpay.auth.AuthDtos.AuthResponse;
import com.ledgerpay.auth.AuthDtos.LoginRequest;
import com.ledgerpay.auth.AuthDtos.RegisterRequest;
import com.ledgerpay.common.ApiException;
import com.ledgerpay.security.JwtService;
import com.ledgerpay.user.User;
import com.ledgerpay.user.UserRepository;
import java.time.Clock;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UserRepository users;
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final Clock clock;

    public AuthService(UserRepository users, AccountRepository accounts, PasswordEncoder encoder,
                       JwtService jwt, Clock clock) {
        this.users = users;
        this.accounts = accounts;
        this.encoder = encoder;
        this.jwt = jwt;
        this.clock = clock;
    }

    @Transactional
    public AuthResponse register(RegisterRequest r) {
        String email = r.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "Email is already registered");
        }
        User user;
        try {
            user = users.saveAndFlush(new User(email, r.fullName().trim(), encoder.encode(r.password()), clock.instant()));
        } catch (DataIntegrityViolationException e) {   // lost a race with a concurrent registration
            throw ApiException.conflict("EMAIL_TAKEN", "Email is already registered");
        }
        Account account = accounts.save(new Account(user.getId(), "INR", false, clock.instant()));
        return new AuthResponse(jwt.issue(user.getId(), email), user.getId(), account.getId(), email, user.getFullName());
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest r) {
        String email = r.email().trim().toLowerCase(Locale.ROOT);
        User user = users.findByEmail(email).orElse(null);
        // Same message for unknown email and wrong password: no account enumeration.
        if (user == null || !encoder.matches(r.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email or password is incorrect");
        }
        Account account = accounts.findByUserId(user.getId()).orElseThrow();
        return new AuthResponse(jwt.issue(user.getId(), email), user.getId(), account.getId(), email, user.getFullName());
    }
}
