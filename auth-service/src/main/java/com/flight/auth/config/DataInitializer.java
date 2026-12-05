package com.flight.auth.config;

import com.flight.auth.entity.Role;
import com.flight.auth.entity.User;
import com.flight.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(DataInitializer.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${app.seed.admin.enabled:true}")
    private boolean seedAdminEnabled;

    @Value("${app.seed.admin.email:admin@example.com}")
    private String adminEmail;

    @Value("${app.seed.admin.password:Password123}")
    private String adminPassword;

    @Value("${app.seed.admin.fullName:System Administrator}")
    private String adminFullName;

    /** Set app.seed.demo-users.enabled=false to skip the sample customer and staff accounts. */
    @Value("${app.seed.demo-users.enabled:true}")
    private boolean seedDemoUsers;

    @Override
    public void run(String... args) {
        if (seedAdminEnabled) {
            // The administrator comes from configuration (app.seed.admin.*), not from literals in code
            seedUserIfNotExists(adminEmail, adminPassword, adminFullName, Role.ADMIN);
            if (seedDemoUsers) {
                seedUserIfNotExists("customer@example.com", "Password123", "John Customer", Role.CUSTOMER);
                seedUserIfNotExists("support@example.com", "Password123", "Support Specialist", Role.SUPPORT);
                seedUserIfNotExists("airport@example.com", "Password123", "Airport Operations Lead", Role.AIRPORT_ADMIN);
                seedUserIfNotExists("aircraft@example.com", "Password123", "Fleet Operations Lead", Role.AIRCRAFT_COMPANY_ADMIN);
            }
        }
    }

    private void seedUserIfNotExists(String email, String password, String fullName, Role role) {
        if (!userRepository.existsByEmail(email)) {
            User user = new User();
            user.setFullName(fullName);
            user.setEmail(email);
            user.setPassword(passwordEncoder.encode(password));
            user.setRole(role);
            user.setEnabled(true);

            userRepository.save(user);
            logger.info("Initialized default {} user: {}", role, email);
        } else {
            logger.info("User with email {} already exists. Skipping initialization.", email);
        }
    }
}
