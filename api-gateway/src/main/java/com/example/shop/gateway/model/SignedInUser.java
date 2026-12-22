package com.example.shop.gateway.model;

/** Whoever is signed in, with a password or with Google. */
public interface SignedInUser {

    Account getAccount();
}
