package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.entity.User;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.interfaces.IUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserControllerTest {

    @Mock
    private IUserService userService;

    @Mock
    private AuthenticatedUserResolver authenticatedUserResolver;

    @InjectMocks
    private UserController userController;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private User currentUser(Long id) {
        User user = new User();
        user.setId(id);
        return user;
    }

    @Test
    void getUserById_AllowsSelf() {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));
        Response ok = new Response(200, "successful");
        when(userService.getUserById("1")).thenReturn(ok);

        ResponseEntity<Response> response = userController.getUserById("1");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(userService).getUserById("1");
    }

    @Test
    void getUserById_RejectsOtherUser() {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));

        ResponseEntity<Response> response = userController.getUserById("2");

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        verify(userService, never()).getUserById("2");
    }

    @Test
    void getUserBookingHistory_RejectsOtherUser() {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));

        ResponseEntity<Response> response = userController.getUserBookingHistory("2");

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        verify(userService, never()).getUserBookingHistory("2");
    }

    @Test
    void getUserBookingHistory_AdminCanReadAny() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "admin@example.com",
                        "n/a",
                        List.of(new SimpleGrantedAuthority("ADMIN"))
                )
        );
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(9L));
        Response ok = new Response(200, "successful");
        when(userService.getUserBookingHistory("2")).thenReturn(ok);

        ResponseEntity<Response> response = userController.getUserBookingHistory("2");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(userService).getUserBookingHistory("2");
    }
}
