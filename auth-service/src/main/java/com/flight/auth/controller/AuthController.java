package com.flight.auth.controller;

import com.flight.auth.dto.*;
import com.flight.auth.service.UserService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger logger = LoggerFactory.getLogger(AuthController.class);

    @Autowired
    private UserService userService;

    // ==========================================
    // PUBLIC ENDPOINTS
    // ==========================================

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        logger.info("Public registration requested for email: {}", request.getEmail());
        AuthResponse response = userService.register(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        logger.info("Login requested for email: {}", request.getEmail());
        AuthResponse response = userService.login(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping({"/google", "/oauth2/google"})
    public ResponseEntity<AuthResponse> loginWithGoogle(@RequestBody GoogleAuthRequest request) {
        logger.info("Google OAuth2 login requested for email: {}", request.getEmail());
        AuthResponse response = userService.loginWithGoogle(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        logger.info("Forgot password requested for email: {}", request.getEmail());
        MessageResponse response = userService.forgotPassword(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/reset-password")
    public ResponseEntity<MessageResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        logger.info("Reset password requested for email: {}", request.getEmail());
        MessageResponse response = userService.resetPassword(request);
        return ResponseEntity.ok(response);
    }

    // ==========================================
    // AUTHENTICATED USER ENDPOINTS
    // ==========================================

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getCurrentUser(Authentication authentication) {
        String email = authentication.getName();
        logger.info("Get current user profile requested for: {}", email);
        UserResponse response = userService.getCurrentUserProfile(email);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/logout")
    public ResponseEntity<MessageResponse> logout(Authentication authentication) {
        String email = authentication != null ? authentication.getName() : "anonymous";
        logger.info("User logged out: {}", email);
        return ResponseEntity.ok(new MessageResponse(200, "Successfully logged out"));
    }

    @PostMapping("/refresh-token")
    public ResponseEntity<AuthResponse> refreshToken(@RequestHeader("Authorization") String token) {
        logger.info("Refresh token requested");
        AuthResponse response = userService.refreshToken(token);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/validate-token")
    public ResponseEntity<TokenValidationResponse> validateToken(@RequestHeader("Authorization") String token) {
        logger.info("Validate token requested");
        TokenValidationResponse response = userService.validateToken(token);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/change-password")
    public ResponseEntity<MessageResponse> changePassword(Authentication authentication,
                                                         @Valid @RequestBody ChangePasswordRequest request) {
        String email = authentication.getName();
        logger.info("Change password requested for: {}", email);
        MessageResponse response = userService.changePassword(email, request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/verify-email")
    public ResponseEntity<MessageResponse> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        logger.info("Verify email requested for: {}", request.getEmail());
        MessageResponse response = userService.verifyEmail(request);
        return ResponseEntity.ok(response);
    }

    // ==========================================
    // ADMIN ONLY ENDPOINTS
    // ==========================================

    @PostMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> createUserByAdmin(@Valid @RequestBody CreateUserRequest request) {
        logger.info("Admin creating user with email: {} and role: {}", request.getEmail(), request.getRole());
        UserResponse response = userService.createUserByAdmin(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserResponse>> getAllUsers() {
        logger.info("Admin retrieving all users");
        List<UserResponse> users = userService.getAllUsers();
        return ResponseEntity.ok(users);
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> getUserById(@PathVariable("id") Long id) {
        logger.info("Admin retrieving user with id: {}", id);
        UserResponse user = userService.getUserById(id);
        return ResponseEntity.ok(user);
    }

    @PutMapping("/users/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> updateUserRole(@PathVariable("id") Long id,
                                                      @Valid @RequestBody RoleUpdateRequest request) {
        logger.info("Admin updating role for user id: {} to {}", id, request.getRole());
        UserResponse user = userService.updateUserRole(id, request);
        return ResponseEntity.ok(user);
    }

    @PutMapping("/users/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> updateUserStatus(@PathVariable("id") Long id,
                                                        @Valid @RequestBody StatusUpdateRequest request) {
        logger.info("Admin updating status for user id: {} to enabled={}", id, request.getEnabled());
        UserResponse user = userService.updateUserStatus(id, request);
        return ResponseEntity.ok(user);
    }

    @DeleteMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteUser(@PathVariable("id") Long id) {
        logger.info("Admin deleting user with id: {}", id);
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }
}
