package com.armastay.security;

import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class AuthenticatedUserResolver {

    @Autowired
    private UserRepository userRepository;

    public User requireCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new OurException("Unauthorized", 401);
        }

        String email = authentication.getName();
        if (email == null || email.isBlank()) {
            throw new OurException("Unauthorized", 401);
        }

        return userRepository.findByEmail(email)
                .orElseThrow(() -> new OurException("User not found", 401));
    }

    public User requireUserByEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new OurException("Unauthorized", 401);
        }
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new OurException("User not found", 401));
    }
}
