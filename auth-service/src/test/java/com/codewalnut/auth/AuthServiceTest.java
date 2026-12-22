package com.codewalnut.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {
    private final PasswordEncoder encoder = spy(new BCryptPasswordEncoder(4)); // low cost: fast tests, same algorithm
    private final UserRepository users = mock(UserRepository.class);
    private final TokenService tokens = mock(TokenService.class);
    private AuthService service;
    private UserAccount viewer;

    @BeforeEach
    void setUp() {
        viewer = new UserAccount("viewer", encoder.encode("ViewerDemo123!"), "VIEWER");
        when(users.findById("viewer")).thenReturn(Optional.of(viewer));
        when(users.findById("nobody")).thenReturn(Optional.empty());
        when(tokens.issue(any())).thenReturn("signed.jwt.token");
        service = new AuthService(users, encoder, tokens);
        clearInvocations(encoder);
    }

    @Test
    void correctPasswordIssuesTokenWithStoredRole() {
        AuthService.LoginResult result = service.login("viewer", "ViewerDemo123!");
        assertThat(result.accessToken()).isEqualTo("signed.jwt.token");
        assertThat(result.role()).isEqualTo("VIEWER");
        verify(tokens).issue(viewer);
    }

    @Test
    void wrongPasswordIsRejectedAndNoTokenIssued() {
        assertThatThrownBy(() -> service.login("viewer", "ViewerDemo123?"))
                .isInstanceOf(AuthService.InvalidCredentialsException.class)
                .hasMessage("Invalid username or password");
        verify(tokens, never()).issue(any());
    }

    @Test
    void unknownUserGetsSameErrorAndStillPaysBcryptCost() {
        assertThatThrownBy(() -> service.login("nobody", "ViewerDemo123!"))
                .isInstanceOf(AuthService.InvalidCredentialsException.class)
                .hasMessage("Invalid username or password");
        verify(encoder).matches(eq("ViewerDemo123!"), anyString());
        verify(tokens, never()).issue(any());
    }

    @Test
    void passwordOverBcryptLimitIsRejectedWithoutEncoderException() {
        String tooLong = "ViewerDemo123!" + "x".repeat(AuthService.BCRYPT_MAX_PASSWORD_BYTES);
        assertThatThrownBy(() -> service.login("viewer", tooLong))
                .isInstanceOf(AuthService.InvalidCredentialsException.class);
        verify(encoder, never()).matches(anyString(), anyString());
    }

    @Test
    void storedHashIsBcryptNotPlaintext() {
        assertThat(viewer.passwordHash()).startsWith("$2a$").doesNotContain("ViewerDemo123!");
        assertThat(encoder.matches("ViewerDemo123!", viewer.passwordHash())).isTrue();
    }
}
