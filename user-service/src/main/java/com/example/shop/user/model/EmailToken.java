package com.example.shop.user.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * The secret in an emailed link. Whoever has it can read the user's mail. Only a hash is stored,
 * and a user has at most one per purpose, so a new link replaces the previous one.
 */
@Entity
@Table(name = "email_tokens", uniqueConstraints = @UniqueConstraint(columnNames = {"userId", "purpose"}))
public class EmailToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private EmailPurpose purpose;

    @Column(nullable = false, unique = true)
    private String tokenHash;

    @Column(nullable = false)
    private Instant issuedAt;

    protected EmailToken() {
    }

    public EmailToken(Long userId, EmailPurpose purpose) {
        this.userId = userId;
        this.purpose = purpose;
    }

    public void renew(String tokenHash, Instant issuedAt) {
        this.tokenHash = tokenHash;
        this.issuedAt = issuedAt;
    }

    public boolean isExpired() {
        return issuedAt.plus(purpose.getValidity()).isBefore(Instant.now());
    }

    public Long getUserId() { return userId; }
    public EmailPurpose getPurpose() { return purpose; }
    public Instant getIssuedAt() { return issuedAt; }
}
