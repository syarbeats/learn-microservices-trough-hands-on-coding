package com.example.shop.gateway.model;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

/** The user kept in the session after signing in with Google: Google's identity plus the shop account and its role. */
public class ShopUser extends DefaultOidcUser implements SignedInUser {

    private final Account account;

    public ShopUser(OidcUser google, Account account) {
        super(AuthorityUtils.createAuthorityList("ROLE_" + account.role()), google.getIdToken(), google.getUserInfo());
        this.account = account;
    }

    @Override
    public Account getAccount() {
        return account;
    }
}
