package com.expensetracker.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

import com.expensetracker.service.JwtService;

class JwtAuthenticationFilterTest {

    private static final String EMAIL = "user@example.com";
    private static final String PASSWORD_HASH = "$2a$10$currentPasswordHash";

    private JwtService jwtService;
    private CustomUserDetailsService userDetailsService;
    private JwtAuthenticationFilter filter;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;
    private MockFilterChain chain;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secretKey",
                "TestSecretKeyThatIsDefinitelyLongEnoughForHs256Signing!!");
        ReflectionTestUtils.setField(jwtService, "jwtExpiration", 60_000L);

        userDetailsService = mock(CustomUserDetailsService.class);
        filter = new JwtAuthenticationFilter(jwtService, userDetailsService);

        request = new MockHttpServletRequest("GET", "/api/transactions");
        response = new MockHttpServletResponse();
        chain = new MockFilterChain();
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private UserDetails userDetails() {
        return User.withUsername(EMAIL).password(PASSWORD_HASH).authorities("ROLE_USER").build();
    }

    @Test
    void validTokenAuthenticatesTheUser() throws Exception {
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(userDetails());
        request.addHeader("Authorization", "Bearer " + jwtService.generateToken(EMAIL, PASSWORD_HASH));

        filter.doFilter(request, response, chain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getName()).isEqualTo(EMAIL);
        assertThat(chain.getRequest()).as("request continues down the chain").isNotNull();
    }

    @Test
    void requestWithoutTokenContinuesUnauthenticated() throws Exception {
        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
        verify(userDetailsService, never()).loadUserByUsername(anyString());
    }

    @Test
    void malformedTokenDoesNotThrowAndLeavesRequestUnauthenticated() throws Exception {
        request.addHeader("Authorization", "Bearer x");

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void tamperedTokenDoesNotThrowAndLeavesRequestUnauthenticated() throws Exception {
        request.addHeader("Authorization", "Bearer " + jwtService.generateToken(EMAIL, PASSWORD_HASH) + "tampered");

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void expiredTokenDoesNotThrowAndLeavesRequestUnauthenticated() throws Exception {
        ReflectionTestUtils.setField(jwtService, "jwtExpiration", -1_000L);
        String expired = jwtService.generateToken(EMAIL, PASSWORD_HASH);
        request.addHeader("Authorization", "Bearer " + expired);

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void tokenForDeletedUserDoesNotThrowAndLeavesRequestUnauthenticated() throws Exception {
        when(userDetailsService.loadUserByUsername(EMAIL))
                .thenThrow(new UsernameNotFoundException("USER NOT FOUND"));
        request.addHeader("Authorization", "Bearer " + jwtService.generateToken(EMAIL, PASSWORD_HASH));

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void tokenIssuedBeforeAPasswordChangeIsRejected() throws Exception {
        String oldToken = jwtService.generateToken(EMAIL, "$2a$10$oldPasswordHash");
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(userDetails());
        request.addHeader("Authorization", "Bearer " + oldToken);

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication())
                .as("a stolen token must stop working once the password changes")
                .isNull();
        assertThat(chain.getRequest()).isNotNull();
    }
}
