package com.example.shop.gateway.model;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

/** The signed-in user kept in the session: Google's identity plus the shop account and its role. */
public class ShopUser extends DefaultOidcUser {

    private final Account account;

    public ShopUser(OidcUser google, Account account) {
        super(AuthorityUtils.createAuthorityList("ROLE_" + account.role()), google.getIdToken(), google.getUserInfo());
        this.account = account;
    }

    public Account getAccount() {
        return account;
    }
}
