package com.example.shop.user.service;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.shop.user.dto.GoogleSignIn;
import com.example.shop.user.dto.PasswordReset;
import com.example.shop.user.dto.PasswordSignIn;
import com.example.shop.user.dto.SignUpRequest;
import com.example.shop.user.dto.UserRequest;
import com.example.shop.user.model.EmailPurpose;
import com.example.shop.user.model.User;
import com.example.shop.user.model.UserRole;
import com.example.shop.user.model.UserStatus;
import com.example.shop.user.repository.UserRepository;

/**
 * Rules for user accounts: an email address belongs to one account, accounts are deactivated
 * rather than deleted, and there is always at least one active admin.
 */
@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository users;
    private final EmailTokenService emailTokens;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository users, EmailTokenService emailTokens, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.emailTokens = emailTokens;
        this.passwordEncoder = passwordEncoder;
    }

    public List<User> findAll() {
        return users.findAllByOrderById();
    }

    public Optional<User> findById(Long id) {
        return users.findById(id);
    }

    @Transactional
    // owasp-ignore-next-line A09:2021-003 -- logs the change
    public User create(UserRequest request) {
        // owasp-ignore-next-line A09:2021-003 -- logged below
        User user = save(new User(normalize(request.email()), request.fullName().strip(), request.role()));
        log.info("User {} created as {}", user.getId(), user.getRole());
        return user;
    }

    /**
     * Opens a customer account and sends the link that verifies its email address. An existing account never gets a password this way, because we
     * can't tell whether the visitor owns that email address.
     */
    @Transactional
    public User signUp(SignUpRequest request) {
        User user = new User(normalize(request.email()), request.fullName().strip(), UserRole.CUSTOMER);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        // owasp-ignore-next-line A09:2021-003 -- logged below
        save(user, "There is already an account with this email. Log in instead.");
        emailTokens.send(user, EmailPurpose.VERIFY_EMAIL);
        log.info("User {} signed up", user.getId());
        return user;
    }

    /** Sends another verification link. Says nothing when there is no account that needs one. */
    @Transactional
    public void resendVerification(String email) {
        users.lockByEmail(normalize(email))
                .filter(user -> isActive(user) && user.getPasswordHash() != null && !user.isEmailVerified())
                .ifPresent(user -> emailTokens.send(user, EmailPurpose.VERIFY_EMAIL));
    }

    @Transactional
    public void verifyEmail(String token) {
        User user = redeem(token, EmailPurpose.VERIFY_EMAIL);
        user.verifyEmail();
        log.info("User {} verified their email address", user.getId());
    }

    /**
     * Sends a link to choose a new password, or a first one: accounts that an admin created or that
     * use Google have none. Says nothing when there is no active account with this email.
     */
    @Transactional
    public void requestPasswordReset(String email) {
        users.lockByEmail(normalize(email))
                .filter(UserService::isActive)
                .ifPresent(user -> emailTokens.send(user, EmailPurpose.RESET_PASSWORD));
    }

    /** The link came by email, so using it also verifies the address. */
    @Transactional
    public User resetPassword(PasswordReset reset) {
        User user = redeem(reset.token(), EmailPurpose.RESET_PASSWORD);
        user.setPasswordHash(passwordEncoder.encode(reset.password()));
        user.verifyEmail();
        emailTokens.revokeAll(user);
        log.info("User {} chose a new password", user.getId());
        return user;
    }

    private User redeem(String token, EmailPurpose purpose) {
        User user = users.lockById(emailTokens.findUserId(token, purpose)).orElseThrow();
        emailTokens.redeem(token);
        return user;
    }

    /**
     * The account with this email and password. It can be deactivated or unverified, which is for the
     * caller to check.
     */
    public Optional<User> findByPassword(PasswordSignIn signIn) {
        return users.findByEmail(normalize(signIn.email().strip()))
                .filter(user -> user.getPasswordHash() != null
                        && passwordEncoder.matches(signIn.password(), user.getPasswordHash()));
    }

    @Transactional
    // owasp-ignore-next-line A09:2021-003 -- logs the change
    public User update(Long id, UserRequest request) {
        User user = find(id);
        if (request.role() != UserRole.ADMIN) {
            requireAnotherAdmin(user);
        }
        String email = normalize(request.email());
        boolean emailChanged = !email.equals(user.getEmail());
        if (emailChanged) {
            emailTokens.revokeAll(user);   // they were sent to the old address
        }
        UserRole oldRole = user.getRole();
        // owasp-ignore-next-line A01:2021-004, A09:2021-003 -- admins only, see AdminAccessConfig; logged below
        user.update(email, request.fullName().strip(), request.role());
        // owasp-ignore-next-line A09:2021-003 -- logged below
        save(user);
        log.info("User {} updated: role {} -> {}, email {}", id, oldRole, user.getRole(),
                emailChanged ? "changed" : "unchanged");
        return user;
    }

    @Transactional
    public User activate(Long id) {
        User user = find(id);
        user.activate();
        log.info("User {} activated", id);
        return user;
    }

    @Transactional
    public User deactivate(Long id) {
        User user = find(id);
        requireAnotherAdmin(user);
        user.deactivate();
        log.info("User {} deactivated", id);
        return user;
    }

    /**
     * The account of someone Google has just identified. The first sign-in links an account that
     * has the same email (and removes its password), or creates a customer. After that only the
     * Google id counts, because the email of a Google account can change.
     */
    @Transactional
    public User signInWithGoogle(GoogleSignIn google) {
        return users.findByGoogleSubject(google.subject()).orElseGet(() -> {
            String email = normalize(google.email());
            User user = users.findByEmail(email)
                    .orElseGet(() -> new User(email, google.fullName().strip(), UserRole.CUSTOMER));
            if (user.getGoogleSubject() != null) {
                throw new UserConflictException(email + " is linked to another Google account");
            }
            user.linkGoogle(google.subject());
            log.info("Google account linked to {}", email);
            // owasp-ignore-next-line A09:2021-003 -- logged above
            return save(user);
        });
    }

    private User find(Long id) {
        return users.findById(id).orElseThrow(() -> new UnknownUserException(id));
    }

    /** Leaves duplicates to the unique constraint: checking first would miss a simultaneous request. */
    // owasp-ignore-next-line A09:2021-003 -- the callers log the change
    private User save(User user) {
        // owasp-ignore-next-line A09:2021-003 -- the callers log the change
        return save(user, "Another user already has the email " + user.getEmail());
    }

    // owasp-ignore-next-line A09:2021-003 -- the callers log the change
    private User save(User user, String duplicateMessage) {
        try {
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            log.warn("Refused to save user {}: the email address is taken", user.getId() == null ? "(new)" : user.getId());
            throw new UserConflictException(duplicateMessage);
        }
    }

    private void requireAnotherAdmin(User user) {
        List<User> admins = users.findByRoleAndStatusOrderById(UserRole.ADMIN, UserStatus.ACTIVE);
        if (admins.size() == 1 && admins.get(0).getId().equals(user.getId())) {
            throw new UserConflictException(user.getFullName() + " is the only active admin");
        }
    }

    private static boolean isActive(User user) {
        return user.getStatus() == UserStatus.ACTIVE;
    }

    private static String normalize(String email) {
        return email.toLowerCase(Locale.ROOT);
    }

    public static class UnknownUserException extends RuntimeException {
        public UnknownUserException(Long id) {
            super("Unknown user " + id);
        }
    }

    public static class UserConflictException extends RuntimeException {
        public UserConflictException(String message) {
            super(message);
        }
    }
}
