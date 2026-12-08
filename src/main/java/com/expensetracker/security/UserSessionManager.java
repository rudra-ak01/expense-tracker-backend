package com.expensetracker.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * Ends a user's browser sessions server-side. Used after a password change so
 * that a stolen session cookie stops working the moment the user secures the account.
 */
@Component
public class UserSessionManager {

    private final SessionRegistry sessionRegistry;

    public UserSessionManager(SessionRegistry sessionRegistry) {
        this.sessionRegistry = sessionRegistry;
    }

    /**
     * Expires every other session of the signed-in user and gives the current
     * session a fresh ID, so any copy of the old cookie is worthless.
     */
    public void endOtherSessionsAndRotate(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        HttpSession current = request.getSession(false);
        String currentId = current != null ? current.getId() : null;

        if (auth != null) {
            for (SessionInformation info : sessionRegistry.getAllSessions(auth.getPrincipal(), false)) {
                if (!info.getSessionId().equals(currentId)) {
                    info.expireNow();
                }
            }
        }

        if (currentId != null) {
            String newId = request.changeSessionId();
            sessionRegistry.removeSessionInformation(currentId);
            if (auth != null) {
                sessionRegistry.registerNewSession(newId, auth.getPrincipal());
            }
        }
    }
}
