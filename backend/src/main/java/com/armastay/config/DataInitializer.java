package com.armastay.config;

import com.armastay.entity.User;
import com.armastay.repository.UserRepository;
import com.armastay.security.UserRoles;
import com.armastay.utils.LogPrivacy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class DataInitializer implements CommandLineRunner {

    private static final String DEFAULT_ADMIN_PASSWORD = "Test1234!";
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;

    public DataInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.email}") String adminEmail,
            @Value("${app.admin.password}") String adminPassword
    ) {
        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            throw new IllegalStateException("Dev admin credentials must be explicitly configured");
        }
        if (DEFAULT_ADMIN_PASSWORD.equals(adminPassword)) {
            throw new IllegalStateException("The default dev admin password is not allowed");
        }
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) {
        if (userRepository.existsByEmail(adminEmail)) {
            log.info("Dev admin user already exists");
            return;
        }
        User admin = new User();
        admin.setEmail(adminEmail);
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setFirstName("Admin");
        admin.setLastName("User");
        admin.setRole(UserRoles.ADMIN);
        admin.setCountryCode("+374");
        admin.setPhoneNumber("12345678");
        userRepository.save(admin);
        log.info("Dev admin user created: {}", LogPrivacy.maskEmail(adminEmail));
    }
}
