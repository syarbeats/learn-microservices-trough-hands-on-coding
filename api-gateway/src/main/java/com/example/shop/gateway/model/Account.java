package com.example.shop.gateway.model;

import java.io.Serializable;

/** The shop account of a signed-in user, as user-service returns it. */
public record Account(Long id, String email, String fullName, String role, String status, boolean emailVerified)
        implements Serializable {
}
