package com.example.shop.gateway.model;

import java.io.Serializable;

/** The shop account behind a signed-in Google user, as user-service returns it. */
public record Account(Long id, String email, String fullName, String role, String status) implements Serializable {
}
