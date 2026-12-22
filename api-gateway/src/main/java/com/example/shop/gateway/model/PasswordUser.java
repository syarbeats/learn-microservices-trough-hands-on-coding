package com.example.shop.gateway.model;

import java.io.Serializable;
import java.security.Principal;

/** The user kept in the session after signing in with a password. */
public class PasswordUser implements SignedInUser, Principal, Serializable {

    private final Account account;

    public PasswordUser(Account account) {
        this.account = account;
    }

    @Override
    public Account getAccount() {
        return account;
    }

    @Override
    public String getName() {
        return account.email();
    }

    /** Equal for the same account, so that all its sessions can be found. */
    @Override
    public boolean equals(Object other) {
        return other instanceof PasswordUser user && account.id().equals(user.account.id());
    }

    @Override
    public int hashCode() {
        return account.id().hashCode();
    }
}
