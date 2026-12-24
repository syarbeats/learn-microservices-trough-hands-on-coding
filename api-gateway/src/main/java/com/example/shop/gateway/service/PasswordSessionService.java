package com.example.shop.gateway.service;

import org.springframework.security.core.session.ReactiveSessionRegistry;
import org.springframework.stereotype.Service;
import org.springframework.web.server.session.DefaultWebSessionManager;
import org.springframework.web.server.session.WebSessionManager;
import org.springframework.web.server.session.WebSessionStore;

import reactor.core.publisher.Mono;

import com.example.shop.gateway.model.Account;
import com.example.shop.gateway.model.PasswordUser;

/** The sessions that were opened with a password. */
@Service
public class PasswordSessionService {

    private final ReactiveSessionRegistry sessions;
    private final WebSessionStore sessionStore;

    public PasswordSessionService(ReactiveSessionRegistry sessions, WebSessionManager sessionManager) {
        this.sessions = sessions;
        this.sessionStore = ((DefaultWebSessionManager) sessionManager).getSessionStore();
    }

    /** Logs the user out everywhere. */
    public Mono<Void> endAll(Account account) {
        return sessions.getAllSessions(new PasswordUser(account))
                // The first step only takes it off the list; the second ends the session itself.
                // owasp-ignore-next-line A01:2021-004 -- only called after a checked reset link or Google sign-in
                .flatMap(session -> session.invalidate().then(sessionStore.removeSession(session.getSessionId())))
                .then();
    }
}
