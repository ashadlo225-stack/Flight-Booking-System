package com.flight.auth.service;

import com.flight.auth.dto.*;
import com.flight.auth.entity.Role;
import com.flight.auth.entity.User;
import com.flight.auth.exception.ResourceNotFoundException;
import com.flight.auth.exception.UnauthorizedException;
import com.flight.auth.exception.UserAlreadyExistsException;
import com.flight.auth.messaging.AuthEventPublisher;
import com.flight.auth.messaging.PasswordResetRequestedEvent;
import com.flight.auth.messaging.UserRegisteredEvent;
import com.flight.auth.repository.UserRepository;
import com.flight.auth.security.JwtTokenProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class UserServiceImpl implements UserService {

    private static final Logger logger = LoggerFactory.getLogger(UserServiceImpl.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private AuthEventPublisher authEventPublisher;

    @Value("${google.client.id}")
    private String googleClientId;

    @Override
    public AuthResponse register(RegisterRequest request) {
        logger.info("Public registration request for email: {}", request.getEmail());

        if (userRepository.existsByEmail(request.getEmail())) {
            throw new UserAlreadyExistsException("Email '" + request.getEmail() + "' is already registered");
        }

        User user = new User();
        user.setFullName(request.getFullName().trim());
        user.setEmail(request.getEmail().trim().toLowerCase());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        // Public registration always creates a CUSTOMER; staff are created by an ADMIN via createUser
        user.setRole(Role.CUSTOMER);
        user.setEnabled(true);

        User savedUser = userRepository.save(user);

        String token = jwtTokenProvider.generateToken(
                savedUser.getEmail(),
                savedUser.getRole(),
                savedUser.getId(),
                savedUser.getFullName()
        );

        // Publish event for notifications
        try {
            authEventPublisher.publishUserRegisteredEvent(new UserRegisteredEvent(
                    savedUser.getId(),
                    savedUser.getFullName(),
                    savedUser.getEmail(),
                    savedUser.getRole().name()
            ));
        } catch (Exception e) {
            logger.warn("Failed to publish UserRegisteredEvent: {}", e.getMessage());
        }

        return new AuthResponse(token, savedUser.getId(), savedUser.getEmail(), savedUser.getFullName(), savedUser.getRole());
    }

    @Override
    public AuthResponse login(LoginRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        logger.info("Authenticating user with email: {}", email);

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.getPassword())
            );
        } catch (BadCredentialsException e) {
            throw new UnauthorizedException("Invalid email or password");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));

        if (!user.isEnabled()) {
            throw new UnauthorizedException("User account is deactivated. Please contact support.");
        }

        String token = jwtTokenProvider.generateToken(
                user.getEmail(),
                user.getRole(),
                user.getId(),
                user.getFullName()
        );

        return new AuthResponse(token, user.getId(), user.getEmail(), user.getFullName(), user.getRole());
    }

    @Override
    public UserResponse createUserByAdmin(CreateUserRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        logger.info("Admin creating staff user with email: {} and role: {}", email, request.getRole());

        if (userRepository.existsByEmail(email)) {
            throw new UserAlreadyExistsException("Email '" + email + "' is already registered");
        }

        User user = new User();
        user.setFullName(request.getFullName().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole(request.getRole());
        user.setEnabled(true);

        User savedUser = userRepository.save(user);

        try {
            authEventPublisher.publishUserRegisteredEvent(new UserRegisteredEvent(
                    savedUser.getId(),
                    savedUser.getFullName(),
                    savedUser.getEmail(),
                    savedUser.getRole().name()
            ));
        } catch (Exception e) {
            logger.warn("Failed to publish UserRegisteredEvent: {}", e.getMessage());
        }

        return mapToUserResponse(savedUser);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .map(this::mapToUserResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        return mapToUserResponse(user);
    }

    @Override
    public UserResponse updateUserRole(Long id, RoleUpdateRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));

        user.setRole(request.getRole());
        User updated = userRepository.save(user);
        logger.info("Updated role for user id: {} to {}", id, request.getRole());
        return mapToUserResponse(updated);
    }

    @Override
    public UserResponse updateUserStatus(Long id, StatusUpdateRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));

        user.setEnabled(request.getEnabled());
        User updated = userRepository.save(user);
        logger.info("Updated status for user id: {} to enabled={}", id, request.getEnabled());
        return mapToUserResponse(updated);
    }

    @Override
    public void deleteUser(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        userRepository.delete(user);
        logger.info("Deleted user with id: {}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUserProfile(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
        return mapToUserResponse(user);
    }

    @Override
    public MessageResponse changePassword(String email, ChangePasswordRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));

        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw new UnauthorizedException("Incorrect old password");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        logger.info("Password changed successfully for user: {}", email);
        return new MessageResponse(200, "Password changed successfully");
    }

    @Override
    public MessageResponse forgotPassword(ForgotPasswordRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        String genericMessage = "If the email is registered, a verification code has been sent to it";
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            logger.info("Password reset requested for unknown email: {}", email);
            return new MessageResponse(200, genericMessage);
        }

        String resetToken = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        LocalDateTime expiry = LocalDateTime.now().plusMinutes(15);
        user.setResetToken(resetToken);
        user.setResetTokenExpiry(expiry);
        userRepository.save(user);

        logger.info("Password reset token generated for email: {}", email);

        try {
            authEventPublisher.publishPasswordResetRequested(new PasswordResetRequestedEvent(
                    user.getId(),
                    user.getFullName(),
                    user.getEmail(),
                    resetToken,
                    expiry
            ));
        } catch (Exception e) {
            logger.warn("Failed to publish PasswordResetRequestedEvent: {}", e.getMessage());
        }

        return new MessageResponse(200, genericMessage);
    }

    @Override
    public MessageResponse resetPassword(ResetPasswordRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));

        if (request.getToken() == null || request.getToken().trim().isEmpty()
                || user.getResetToken() == null || !user.getResetToken().equalsIgnoreCase(request.getToken().trim())) {
            throw new UnauthorizedException("Invalid password reset token");
        }
        if (user.getResetTokenExpiry() == null || user.getResetTokenExpiry().isBefore(LocalDateTime.now())) {
            throw new UnauthorizedException("Password reset token has expired");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setResetToken(null);
        user.setResetTokenExpiry(null);
        userRepository.save(user);
        logger.info("Password reset successfully for user: {}", email);
        return new MessageResponse(200, "Password has been reset successfully");
    }

    @Override
    public MessageResponse verifyEmail(VerifyEmailRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));

        logger.info("Email verified successfully for: {}", email);
        return new MessageResponse(200, "Email verified successfully for " + email);
    }

    @Override
    public TokenValidationResponse validateToken(String token) {
        if (token != null && token.startsWith("Bearer ")) {
            token = token.substring(7);
        }

        boolean valid = jwtTokenProvider.validateToken(token);
        if (valid) {
            String email = jwtTokenProvider.extractEmail(token);
            String roleStr = jwtTokenProvider.extractRole(token);
            Long userId = jwtTokenProvider.extractUserId(token);
            Role role = Role.valueOf(roleStr);
            return new TokenValidationResponse(true, email, role, userId);
        }

        return new TokenValidationResponse(false, null, null, null);
    }

    @Override
    public AuthResponse refreshToken(String token) {
        if (token != null && token.startsWith("Bearer ")) {
            token = token.substring(7);
        }

        if (!jwtTokenProvider.validateToken(token)) {
            throw new UnauthorizedException("Invalid or expired token");
        }

        String email = jwtTokenProvider.extractEmail(token);
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));

        if (!user.isEnabled()) {
            throw new UnauthorizedException("User account is deactivated");
        }

        String newToken = jwtTokenProvider.generateToken(
                user.getEmail(),
                user.getRole(),
                user.getId(),
                user.getFullName()
        );

        return new AuthResponse(newToken, user.getId(), user.getEmail(), user.getFullName(), user.getRole());
    }

    private String verifyGoogleAccessToken(String accessToken, String claimedEmail) {
        if (accessToken == null || accessToken.isBlank()) throw new UnauthorizedException("Google token is required");
        try {
            java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder(java.net.URI.create(
                    "https://oauth2.googleapis.com/tokeninfo?access_token="
                    + java.net.URLEncoder.encode(accessToken, java.nio.charset.StandardCharsets.UTF_8)))
                    .timeout(java.time.Duration.ofSeconds(8)).GET().build();
            java.net.http.HttpResponse<String> res = java.net.http.HttpClient.newHttpClient()
                    .send(req, java.net.http.HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) throw new UnauthorizedException("Invalid Google token");
            com.fasterxml.jackson.databind.JsonNode n = new com.fasterxml.jackson.databind.ObjectMapper().readTree(res.body());
            if (!googleClientId.equals(n.path("aud").asText(""))) throw new UnauthorizedException("Google token was not issued for this application");
            if (!"true".equalsIgnoreCase(n.path("email_verified").asText(""))) throw new UnauthorizedException("Google email is not verified");
            String email = n.path("email").asText("").trim().toLowerCase();
            if (email.isEmpty()) throw new UnauthorizedException("Google account has no email");
            if (claimedEmail != null && !claimedEmail.isBlank() && !email.equalsIgnoreCase(claimedEmail.trim()))
                throw new UnauthorizedException("Google email does not match the token");
            return email;
        } catch (UnauthorizedException e) { throw e; }
        catch (Exception e) { throw new UnauthorizedException("Could not verify Google token"); }
    }

    @Override
    public AuthResponse loginWithGoogle(GoogleAuthRequest request) {
        String email = verifyGoogleAccessToken(request.getToken(), request.getEmail());

        logger.info("Processing Google OAuth2 login for email: {}", email);

        User user = userRepository.findByEmail(email).orElseGet(() -> {
            logger.info("Creating new SkyWings user for Google OAuth2 account: {}", email);
            User newUser = new User();
            String name = request.getName() != null && !request.getName().trim().isEmpty() 
                    ? request.getName().trim() 
                    : email.split("@")[0];
            newUser.setFullName(name);
            newUser.setEmail(email);
            newUser.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
            newUser.setRole(Role.CUSTOMER);
            newUser.setEnabled(true);
            User saved = userRepository.save(newUser);

            try {
                authEventPublisher.publishUserRegisteredEvent(new UserRegisteredEvent(
                        saved.getId(),
                        saved.getFullName(),
                        saved.getEmail(),
                        saved.getRole().name()
                ));
            } catch (Exception e) {
                logger.warn("Failed to publish UserRegisteredEvent for Google OAuth user: {}", e.getMessage());
            }

            return saved;
        });

        if (!user.isEnabled()) {
            throw new UnauthorizedException("User account is deactivated. Please contact support.");
        }

        String token = jwtTokenProvider.generateToken(
                user.getEmail(),
                user.getRole(),
                user.getId(),
                user.getFullName()
        );

        return new AuthResponse(token, user.getId(), user.getEmail(), user.getFullName(), user.getRole());
    }

    private UserResponse mapToUserResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.isEnabled(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
