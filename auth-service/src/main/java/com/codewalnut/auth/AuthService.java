package com.codewalnut.auth;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Credential verification and token issuance. No HTTP concerns here. */
@Service
public class AuthService {
    /** BCrypt only considers the first 72 bytes; Spring's encoder rejects longer input with an exception. */
    static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    /** Compared against when the user does not exist, so unknown users cost the same BCrypt work as known ones. */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwords, TokenService tokens) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.dummyHash = passwords.encode("timing-equalizer-not-a-credential");
    }

    public record LoginResult(String accessToken, String role) {}

    /** @throws InvalidCredentialsException for an unknown user or wrong password (indistinguishable to callers). */
    public LoginResult login(String username, String password) {
        Optional<UserAccount> account = users.findById(username);
        boolean withinBcryptLimit = password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_PASSWORD_BYTES;
        String hash = account.map(UserAccount::passwordHash).orElse(dummyHash);
        boolean matches = withinBcryptLimit && passwords.matches(password, hash);
        if (account.isEmpty() || !matches) {
            throw new InvalidCredentialsException();
        }
        UserAccount user = account.get();
        // Role always comes from the stored account, never from the request.
        return new LoginResult(tokens.issue(user), user.role());
    }

    public static class InvalidCredentialsException extends RuntimeException {
        public static final String MESSAGE = "Invalid username or password";
        public InvalidCredentialsException() { super(MESSAGE); }
    }
}
