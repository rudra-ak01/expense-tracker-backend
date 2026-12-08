package com.expensetracker.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

class UserSessionManagerTest {

    private final UserDetails alice = User.withUsername("alice@example.com").password("x").authorities("ROLE_USER").build();
    private final UserDetails bob = User.withUsername("bob@example.com").password("x").authorities("ROLE_USER").build();

    private SessionRegistry registry;
    private UserSessionManager manager;
    private MockHttpServletRequest request;
    private String originalId;

    @BeforeEach
    void setUp() {
        registry = new SessionRegistryImpl();
        manager = new UserSessionManager(registry);

        MockHttpSession session = new MockHttpSession();
        request = new MockHttpServletRequest();
        request.setSession(session);
        originalId = session.getId();

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(alice, null, alice.getAuthorities()));

        registry.registerNewSession(originalId, alice);
        registry.registerNewSession("alice-laptop", alice);
        registry.registerNewSession("attacker-copy", alice);
        registry.registerNewSession("bob-phone", bob);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void expiresAllOtherSessionsOfTheUser() {
        manager.endOtherSessionsAndRotate(request);

        assertThat(registry.getSessionInformation("alice-laptop").isExpired()).isTrue();
        assertThat(registry.getSessionInformation("attacker-copy").isExpired()).isTrue();
    }

    @Test
    void leavesOtherUsersAlone() {
        manager.endOtherSessionsAndRotate(request);

        assertThat(registry.getSessionInformation("bob-phone").isExpired()).isFalse();
    }

    @Test
    void currentSessionGetsANewIdAndStaysActive() {
        manager.endOtherSessionsAndRotate(request);

        String newId = request.getSession(false).getId();
        assertThat(newId).isNotEqualTo(originalId);
        assertThat(registry.getSessionInformation(originalId))
                .as("the old ID is gone, so a copied cookie no longer matches")
                .isNull();
        assertThat(registry.getSessionInformation(newId).isExpired()).isFalse();
    }
}
