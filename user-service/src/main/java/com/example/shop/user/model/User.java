package com.example.shop.user.model;

import java.time.Instant;

import org.hibernate.annotations.ColumnDefault;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A user account. Its owner signs in with a password, with Google, or with either. */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Always lower case, so that the unique constraint ignores case. */
    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status = UserStatus.ACTIVE;

    /** Whether the owner has shown that they can read mail sent to this address. Needed to log in with a password. */
    @ColumnDefault("false")   // for the accounts that existed before this column
    @Column(nullable = false)
    private boolean emailVerified;

    /** Google's permanent id ("sub") for this person. Empty until they first sign in. */
    @JsonIgnore
    @Column(unique = true)
    private String googleSubject;

    /** Empty until the owner chooses a password, at sign-up or with a reset link. */
    @JsonIgnore
    private String passwordHash;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected User() {
    }

    public User(String email, String fullName, UserRole role) {
        // owasp-ignore-next-line A09:2021-003 -- only sets fields, UserService logs the change
        update(email, fullName, role);
    }

    // owasp-ignore-next-line A09:2021-003 -- only sets fields, UserService logs the change
    public final void update(String email, String fullName, UserRole role) {
        if (!email.equals(this.email)) {
            this.emailVerified = false;
        }
        this.email = email;
        this.fullName = fullName;
        this.role = role;
    }

    public void activate() {
        this.status = UserStatus.ACTIVE;
    }

    public void deactivate() {
        this.status = UserStatus.DEACTIVATED;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public void verifyEmail() {
        this.emailVerified = true;
    }

    /**
     * Also removes the password. Someone else may have signed up with this address, and its owner
     * may have opened the link in the email without thinking. Google has confirmed whose address it
     * is, and the owner can choose a new password with a reset link.
     */
    public void linkGoogle(String subject) {
        this.googleSubject = subject;
        this.passwordHash = null;
        this.emailVerified = true;
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public UserRole getRole() { return role; }
    public UserStatus getStatus() { return status; }
    public boolean isEmailVerified() { return emailVerified; }
    public String getGoogleSubject() { return googleSubject; }
    public String getPasswordHash() { return passwordHash; }
    public Instant getCreatedAt() { return createdAt; }
}
