package com.example.shop.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.example.shop.user.dto.PasswordSignIn;
import com.example.shop.user.dto.SignUpRequest;
import com.example.shop.user.dto.UserRequest;
import com.example.shop.user.model.EmailPurpose;
import com.example.shop.user.model.User;
import com.example.shop.user.model.UserRole;
import com.example.shop.user.model.UserStatus;
import com.example.shop.user.repository.UserRepository;
import com.example.shop.user.service.UserService.UnknownUserException;
import com.example.shop.user.service.UserService.UserConflictException;

/** Unit test of the account rules with the repository mocked. */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    UserRepository users;
    @Mock
    EmailTokenService emailTokens;
    @Mock
    PasswordEncoder passwordEncoder;

    UserService service;

    @BeforeEach
    void setUp() {
        service = new UserService(users, emailTokens, passwordEncoder);
    }

    @Test
    void newUsersAreActiveAndTheirEmailIsLowerCase() {
        when(users.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        User user = service.create(new UserRequest("Cara@Example.com", " Cara Lim ", UserRole.CUSTOMER));

        assertThat(user.getEmail()).isEqualTo("cara@example.com");
        assertThat(user.getFullName()).isEqualTo("Cara Lim");
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void aDuplicateEmailIsAConflict() {
        when(users.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("unique constraint"));

        assertThatThrownBy(() -> service.create(new UserRequest("ana@example.com", "Ana", UserRole.CUSTOMER)))
                .isInstanceOf(UserConflictException.class)
                .hasMessage("Another user already has the email ana@example.com");
    }

    @Test
    void whoeverSignsUpIsACustomerWithAHashedPassword() {
        when(users.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(passwordEncoder.encode("secret-123")).thenReturn("hash");

        User user = service.signUp(new SignUpRequest("Dewi@Example.com", " Dewi ", "secret-123"));

        assertThat(user.getEmail()).isEqualTo("dewi@example.com");
        assertThat(user.getRole()).isEqualTo(UserRole.CUSTOMER);
        assertThat(user.getPasswordHash()).isEqualTo("hash");
        assertThat(user.isEmailVerified()).isFalse();
        verify(emailTokens).send(user, EmailPurpose.VERIFY_EMAIL);
    }

    @Test
    void anAccountWithoutAPasswordNeverMatches() {
        when(users.findByEmail("ana@example.com"))
                .thenReturn(Optional.of(new User("ana@example.com", "Ana", UserRole.CUSTOMER)));

        assertThat(service.findByPassword(new PasswordSignIn("ana@example.com", ""))).isEmpty();
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void onlyAccountsThatNeedItGetAnotherVerificationEmail() {
        User verified = withPassword("verified@example.com");
        verified.verifyEmail();
        User deactivated = withPassword("deactivated@example.com");
        deactivated.deactivate();
        User passwordless = new User("google@example.com", "G", UserRole.CUSTOMER);
        User unverified = withPassword("unverified@example.com");
        for (User user : List.of(verified, deactivated, passwordless, unverified)) {
            when(users.lockByEmail(user.getEmail())).thenReturn(Optional.of(user));
            service.resendVerification(user.getEmail());
        }
        service.resendVerification("nobody@example.com");

        verify(emailTokens).send(unverified, EmailPurpose.VERIFY_EMAIL);
        verifyNoMoreInteractions(emailTokens);
    }

    @Test
    void aDeactivatedAccountGetsNoResetLink() {
        User deactivated = withPassword("deactivated@example.com");
        deactivated.deactivate();
        when(users.lockByEmail(deactivated.getEmail())).thenReturn(Optional.of(deactivated));

        service.requestPasswordReset(deactivated.getEmail());

        verifyNoInteractions(emailTokens);
    }

    @Test
    void aNewEmailAddressHasToBeVerifiedAgain() {
        User user = existing(5L, UserRole.CUSTOMER);
        user.verifyEmail();
        when(users.saveAndFlush(user)).thenReturn(user);
        activeAdmins(user(1L, UserRole.ADMIN));

        service.update(5L, new UserRequest(user.getEmail(), "New Name", UserRole.CUSTOMER));
        assertThat(user.isEmailVerified()).isTrue();
        verifyNoInteractions(emailTokens);

        service.update(5L, new UserRequest("other@example.com", "New Name", UserRole.CUSTOMER));
        assertThat(user.isEmailVerified()).isFalse();
        verify(emailTokens).revokeAll(user);
    }

    private static User withPassword(String email) {
        User user = new User(email, "Test", UserRole.CUSTOMER);
        user.setPasswordHash("hash");
        return user;
    }

    @Test
    void theOnlyActiveAdminCannotBeDeactivatedOrDemoted() {
        User admin = existing(1L, UserRole.ADMIN);
        activeAdmins(admin);

        assertThatThrownBy(() -> service.deactivate(1L)).isInstanceOf(UserConflictException.class);
        assertThatThrownBy(() -> service.update(1L, new UserRequest("a@example.com", "A", UserRole.CUSTOMER)))
                .isInstanceOf(UserConflictException.class);

        assertThat(admin.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void anAdminCanBeDeactivatedWhileAnotherOneIsActive() {
        User admin = existing(1L, UserRole.ADMIN);
        activeAdmins(admin, user(2L, UserRole.ADMIN));

        assertThat(service.deactivate(1L).getStatus()).isEqualTo(UserStatus.DEACTIVATED);
    }

    @Test
    void aCustomerCanBeDeactivatedAndActivatedAgain() {
        existing(5L, UserRole.CUSTOMER);
        activeAdmins(user(1L, UserRole.ADMIN));

        assertThat(service.deactivate(5L).getStatus()).isEqualTo(UserStatus.DEACTIVATED);
        assertThat(service.activate(5L).getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void anUnknownUserIsReported() {
        when(users.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deactivate(99L))
                .isInstanceOf(UnknownUserException.class)
                .hasMessage("Unknown user 99");
    }

    private User existing(Long id, UserRole role) {
        User user = user(id, role);
        when(users.findById(id)).thenReturn(Optional.of(user));
        return user;
    }

    private void activeAdmins(User... admins) {
        when(users.findByRoleAndStatusOrderById(UserRole.ADMIN, UserStatus.ACTIVE)).thenReturn(List.of(admins));
    }

    private static User user(Long id, UserRole role) {
        User user = new User("user" + id + "@example.com", "User " + id, role);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
