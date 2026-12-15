package com.armastay.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

public final class UserRoles {

    public static final String USER = "USER";
    public static final String ADMIN = "ADMIN";
    public static final String LANDLORD = "LANDLORD";

    private UserRoles() {
    }

    public static boolean isAllowedSelfRegistrationRole(String role) {
        return USER.equals(role) || LANDLORD.equals(role);
    }

    /**
     * Hosts may sign in as Guest with the same email. Guests cannot sign in as Host
     * until they register a host account. Admins always stay ADMIN.
     */
    public static String resolveSessionRole(String accountRole, String loginAs) {
        if (accountRole == null || accountRole.isBlank()) {
            throw new IllegalArgumentException("Account role is required");
        }
        String stored = accountRole.trim().toUpperCase();
        if (ADMIN.equals(stored)) {
            return ADMIN;
        }
        if (loginAs == null || loginAs.isBlank()) {
            return stored;
        }
        String requested = loginAs.trim().toUpperCase();
        if (USER.equals(requested)) {
            if (USER.equals(stored) || LANDLORD.equals(stored)) {
                return USER;
            }
            throw new IllegalArgumentException("This email cannot sign in as Guest");
        }
        if (LANDLORD.equals(requested)) {
            if (LANDLORD.equals(stored)) {
                return LANDLORD;
            }
            throw new IllegalArgumentException("This email has no Host account. Register as Host first.");
        }
        throw new IllegalArgumentException("Choose Guest or Host");
    }

    /**
     * A signed token keeps its role for 24h. Re-check it against the current account role
     * so a token minted before a role change cannot keep the old rights.
     */
    public static boolean isSessionRoleAllowed(String accountRole, String sessionRole) {
        if (accountRole == null || sessionRole == null) {
            return false;
        }
        String stored = accountRole.trim().toUpperCase();
        String session = sessionRole.trim().toUpperCase();
        if (ADMIN.equals(stored)) {
            return ADMIN.equals(session);
        }
        if (LANDLORD.equals(stored)) {
            return LANDLORD.equals(session) || USER.equals(session);
        }
        return USER.equals(stored) && USER.equals(session);
    }

    /**
     * JWT session role (Guest/Host/Admin), not the stored account role.
     * Hosts signed in as Guest must stay USER for the rest of that request.
     */
    public static String currentSessionRole() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getAuthorities() == null) {
            return null;
        }
        for (GrantedAuthority granted : authentication.getAuthorities()) {
            if (granted == null) {
                continue;
            }
            String authority = granted.getAuthority();
            if (USER.equals(authority) || LANDLORD.equals(authority) || ADMIN.equals(authority)) {
                return authority;
            }
        }
        return null;
    }

    public static boolean isAdminSession() {
        return ADMIN.equals(currentSessionRole());
    }

    public static boolean isSelf(Long currentUserId, Long targetUserId) {
        return currentUserId != null && currentUserId.equals(targetUserId);
    }

    public static boolean isSelfOrAdmin(Long currentUserId, Long targetUserId) {
        return isAdminSession() || isSelf(currentUserId, targetUserId);
    }
}
