package com.example.shop.gateway;

import java.time.Instant;
import java.util.Map;

import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

import com.example.shop.gateway.model.Account;
import com.example.shop.gateway.model.ShopUser;

final class TestUsers {

    static Authentication signedIn(String email, String role) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(60), Map.of("sub", "g-1"));
        ShopUser user = new ShopUser(new DefaultOidcUser(null, token),
                new Account(1L, email, "Test User", role, "ACTIVE", true));
        return new TestingAuthenticationToken(user, null, user.getAuthorities().stream().toList());
    }

    private TestUsers() {
    }
}
