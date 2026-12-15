package com.armastay.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserRolesTest {

    @Test
    void landlordCanSignInAsGuest() {
        assertEquals(UserRoles.USER, UserRoles.resolveSessionRole(UserRoles.LANDLORD, UserRoles.USER));
    }

    @Test
    void landlordCanSignInAsHost() {
        assertEquals(UserRoles.LANDLORD, UserRoles.resolveSessionRole(UserRoles.LANDLORD, UserRoles.LANDLORD));
    }

    @Test
    void guestCannotSignInAsHost() {
        IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class,
                () -> UserRoles.resolveSessionRole(UserRoles.USER, UserRoles.LANDLORD)
        );
        assertEquals("This email has no Host account. Register as Host first.", error.getMessage());
    }

    @Test
    void adminAlwaysStaysAdmin() {
        assertEquals(UserRoles.ADMIN, UserRoles.resolveSessionRole(UserRoles.ADMIN, UserRoles.USER));
        assertEquals(UserRoles.ADMIN, UserRoles.resolveSessionRole(UserRoles.ADMIN, UserRoles.LANDLORD));
    }

    @Test
    void blankLoginAsKeepsAccountRole() {
        assertEquals(UserRoles.LANDLORD, UserRoles.resolveSessionRole(UserRoles.LANDLORD, null));
        assertEquals(UserRoles.USER, UserRoles.resolveSessionRole(UserRoles.USER, "  "));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void currentSessionRoleReadsJwtAuthority() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "host@example.com",
                        "n/a",
                        List.of(new SimpleGrantedAuthority(UserRoles.USER))
                )
        );
        assertEquals(UserRoles.USER, UserRoles.currentSessionRole());
    }

    @Test
    void currentSessionRoleIsNullWithoutAuthentication() {
        SecurityContextHolder.clearContext();
        assertNull(UserRoles.currentSessionRole());
    }

    @Test
    void isSelfOrAdminAllowsOwnerAndAdminSession() {
        assertTrue(UserRoles.isSelf(1L, 1L));
        assertFalse(UserRoles.isSelf(1L, 2L));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "admin@example.com",
                        "n/a",
                        List.of(new SimpleGrantedAuthority(UserRoles.ADMIN))
                )
        );
        assertTrue(UserRoles.isAdminSession());
        assertTrue(UserRoles.isSelfOrAdmin(9L, 2L));
    }

    @Test
    void sessionRoleMustStillFitTheAccount() {
        assertTrue(UserRoles.isSessionRoleAllowed(UserRoles.ADMIN, UserRoles.ADMIN));
        assertTrue(UserRoles.isSessionRoleAllowed(UserRoles.LANDLORD, UserRoles.LANDLORD));
        assertTrue(UserRoles.isSessionRoleAllowed(UserRoles.LANDLORD, UserRoles.USER));
        assertTrue(UserRoles.isSessionRoleAllowed(UserRoles.USER, UserRoles.USER));
        assertFalse(UserRoles.isSessionRoleAllowed(UserRoles.USER, UserRoles.LANDLORD));
        assertFalse(UserRoles.isSessionRoleAllowed(UserRoles.USER, UserRoles.ADMIN));
        assertFalse(UserRoles.isSessionRoleAllowed(UserRoles.LANDLORD, UserRoles.ADMIN));
        assertFalse(UserRoles.isSessionRoleAllowed(UserRoles.ADMIN, UserRoles.USER));
        assertFalse(UserRoles.isSessionRoleAllowed(null, UserRoles.USER));
    }
}
