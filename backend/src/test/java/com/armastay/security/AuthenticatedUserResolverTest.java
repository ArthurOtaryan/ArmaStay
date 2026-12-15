package com.armastay.security;

import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticatedUserResolverTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AuthenticatedUserResolver authenticatedUserResolver;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void requireCurrentUser_returnsAuthenticatedUser() {
        User user = new User();
        user.setId(1L);
        user.setEmail("user@example.com");

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user@example.com", null, java.util.List.of()));
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));

        User resolved = authenticatedUserResolver.requireCurrentUser();

        assertEquals(1L, resolved.getId());
        assertEquals("user@example.com", resolved.getEmail());
    }

    @Test
    void requireCurrentUser_throwsWhenNotAuthenticated() {
        SecurityContextHolder.clearContext();

        OurException exception = assertThrows(OurException.class,
                () -> authenticatedUserResolver.requireCurrentUser());

        assertEquals("Unauthorized", exception.getMessage());
    }
}
