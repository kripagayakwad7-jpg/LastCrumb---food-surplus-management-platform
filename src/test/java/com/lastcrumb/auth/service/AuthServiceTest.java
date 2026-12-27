package com.lastcrumb.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lastcrumb.auth.dto.AuthResponse;
import com.lastcrumb.auth.dto.LoginRequest;
import com.lastcrumb.auth.dto.RegisterRequest;
import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import com.lastcrumb.common.exception.ConflictException;
import com.lastcrumb.common.exception.ForbiddenOperationException;
import com.lastcrumb.common.exception.InvalidCredentialsException;
import com.lastcrumb.common.security.JwtTokenService;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtTokenService jwtTokenService;

    @InjectMocks
    private AuthService authService;

    @Test
    void registerNormalizesEmailToLowercaseAndIssuesJwt() {
        RegisterRequest req = new RegisterRequest("  Asha@Example.COM  ", "strongpass1", "9876543210", UserRole.CUSTOMER);
        when(userRepository.existsByEmail("asha@example.com")).thenReturn(false);
        when(passwordEncoder.encode("strongpass1")).thenReturn("hashed");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            ReflectionTestUtils.setField(u, "id", 10L);
            return u;
        });
        when(jwtTokenService.issueToken(any(User.class)))
                .thenReturn(new JwtTokenService.IssuedToken("jwt-token", Instant.parse("2030-01-01T00:00:00Z")));

        AuthResponse response = authService.register(req);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("asha@example.com");
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("hashed");
        assertThat(response.accessToken()).isEqualTo("jwt-token");
        assertThat(response.user().id()).isEqualTo(10L);
        assertThat(response.user().email()).isEqualTo("asha@example.com");
    }

    @Test
    void registerRejectsAdminSelfRegistration() {
        RegisterRequest req = new RegisterRequest("admin@example.com", "strongpass1", null, UserRole.ADMIN);

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void registerRejectsDuplicateEmailAfterNormalization() {
        RegisterRequest req = new RegisterRequest("USER@example.com", "strongpass1", null, UserRole.CUSTOMER);
        when(userRepository.existsByEmail("user@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void loginNormalizesEmailAndRejectsWrongPassword() {
        User user = new User("user@example.com", "hashed", null, UserRole.CUSTOMER);
        ReflectionTestUtils.setField(user, "id", 1L);
        when(userRepository.findByEmailAndDeletedAtIsNull("user@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrongpass", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("  User@Example.com ", "wrongpass")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginRejectsSoftDeletedUser() {
        when(userRepository.findByEmailAndDeletedAtIsNull("gone@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("gone@example.com", "strongpass1")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginChecksPasswordBeforeRevealingBlockedAccount() {
        User blockedUser = new User("blocked@example.com", "hashed", null, UserRole.CUSTOMER);
        ReflectionTestUtils.setField(blockedUser, "id", 5L);
        ReflectionTestUtils.setField(blockedUser, "blocked", true);
        when(userRepository.findByEmailAndDeletedAtIsNull("blocked@example.com"))
                .thenReturn(Optional.of(blockedUser));
        when(passwordEncoder.matches("wrongpass", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("blocked@example.com", "wrongpass")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginReturnsForbiddenForBlockedAccountOnlyAfterValidPassword() {
        User blockedUser = new User("blocked@example.com", "hashed", null, UserRole.CUSTOMER);
        ReflectionTestUtils.setField(blockedUser, "id", 5L);
        ReflectionTestUtils.setField(blockedUser, "blocked", true);
        when(userRepository.findByEmailAndDeletedAtIsNull("blocked@example.com"))
                .thenReturn(Optional.of(blockedUser));
        when(passwordEncoder.matches("correctpass", "hashed")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(new LoginRequest("blocked@example.com", "correctpass")))
                .isInstanceOf(ForbiddenOperationException.class);
    }
}
