package com.flight.auth.service;

import com.flight.auth.dto.*;
import com.flight.auth.entity.Role;
import com.flight.auth.entity.User;
import com.flight.auth.exception.ResourceNotFoundException;
import com.flight.auth.exception.UnauthorizedException;
import com.flight.auth.exception.UserAlreadyExistsException;
import com.flight.auth.messaging.AuthEventPublisher;
import com.flight.auth.repository.UserRepository;
import com.flight.auth.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private AuthEventPublisher authEventPublisher;

    @InjectMocks
    private UserServiceImpl userService;

    private User sampleUser;

    @BeforeEach
    void setUp() {
        sampleUser = new User();
        sampleUser.setId(1L);
        sampleUser.setFullName("John Doe");
        sampleUser.setEmail("john.doe@example.com");
        sampleUser.setPassword("encodedSecret");
        sampleUser.setRole(Role.CUSTOMER);
        sampleUser.setEnabled(true);
        sampleUser.setCreatedAt(LocalDateTime.now());
    }

    @Test
    @DisplayName("register - Success creates new user and returns AuthResponse")
    void testRegister_Success() {
        RegisterRequest request = new RegisterRequest("John Doe", "john.doe@example.com", "plainPassword", Role.CUSTOMER);

        when(userRepository.existsByEmail("john.doe@example.com")).thenReturn(false);
        when(passwordEncoder.encode("plainPassword")).thenReturn("encodedSecret");
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);
        when(jwtTokenProvider.generateToken(any(), any(), any(), any())).thenReturn("mockJwtToken");

        AuthResponse response = userService.register(request);

        assertNotNull(response);
        assertEquals("mockJwtToken", response.getAccessToken());
        assertEquals("john.doe@example.com", response.getEmail());
        assertEquals(Role.CUSTOMER, response.getRole());
        verify(userRepository, times(1)).save(any(User.class));
        verify(authEventPublisher, times(1)).publishUserRegisteredEvent(any());
    }

    @Test
    @DisplayName("register - Throws UserAlreadyExistsException when email is taken")
    void testRegister_EmailAlreadyExists() {
        RegisterRequest request = new RegisterRequest("John Doe", "john.doe@example.com", "plainPassword");
        when(userRepository.existsByEmail("john.doe@example.com")).thenReturn(true);

        assertThrows(UserAlreadyExistsException.class, () -> userService.register(request));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("login - Success authenticates and returns AuthResponse")
    void testLogin_Success() {
        LoginRequest request = new LoginRequest("john.doe@example.com", "plainPassword");

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class))).thenReturn(null);
        when(userRepository.findByEmail("john.doe@example.com")).thenReturn(Optional.of(sampleUser));
        when(jwtTokenProvider.generateToken(any(), any(), any(), any())).thenReturn("mockJwtToken");

        AuthResponse response = userService.login(request);

        assertNotNull(response);
        assertEquals("mockJwtToken", response.getAccessToken());
        assertEquals(1L, response.getUserId());
        assertEquals(Role.CUSTOMER, response.getRole());
    }

    @Test
    @DisplayName("login - Bad credentials throws UnauthorizedException")
    void testLogin_BadCredentials() {
        LoginRequest request = new LoginRequest("john.doe@example.com", "wrongPassword");

        doThrow(new BadCredentialsException("Bad credentials"))
                .when(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));

        assertThrows(UnauthorizedException.class, () -> userService.login(request));
    }

    @Test
    @DisplayName("login - Deactivated account throws UnauthorizedException")
    void testLogin_AccountDisabled() {
        sampleUser.setEnabled(false);
        LoginRequest request = new LoginRequest("john.doe@example.com", "plainPassword");

        when(authenticationManager.authenticate(any())).thenReturn(null);
        when(userRepository.findByEmail("john.doe@example.com")).thenReturn(Optional.of(sampleUser));

        assertThrows(UnauthorizedException.class, () -> userService.login(request));
    }

    @Test
    @DisplayName("createUserByAdmin - Success creates staff user")
    void testCreateUserByAdmin_Success() {
        CreateUserRequest request = new CreateUserRequest();
        request.setFullName("Admin Staff");
        request.setEmail("staff@example.com");
        request.setPassword("admin123");
        request.setRole(Role.ADMIN);

        User savedAdmin = new User();
        savedAdmin.setId(2L);
        savedAdmin.setFullName("Admin Staff");
        savedAdmin.setEmail("staff@example.com");
        savedAdmin.setRole(Role.ADMIN);
        savedAdmin.setEnabled(true);

        when(userRepository.existsByEmail("staff@example.com")).thenReturn(false);
        when(passwordEncoder.encode("admin123")).thenReturn("encodedAdminPass");
        when(userRepository.save(any(User.class))).thenReturn(savedAdmin);

        UserResponse response = userService.createUserByAdmin(request);

        assertNotNull(response);
        assertEquals(2L, response.getId());
        assertEquals(Role.ADMIN, response.getRole());
        verify(authEventPublisher, times(1)).publishUserRegisteredEvent(any());
    }

    @Test
    @DisplayName("getAllUsers - Returns mapped user responses")
    void testGetAllUsers() {
        when(userRepository.findAll()).thenReturn(Arrays.asList(sampleUser));

        List<UserResponse> list = userService.getAllUsers();

        assertNotNull(list);
        assertEquals(1, list.size());
        assertEquals("John Doe", list.get(0).getFullName());
    }

    @Test
    @DisplayName("getUserById - Success returns UserResponse")
    void testGetUserById_Success() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));

        UserResponse response = userService.getUserById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
    }

    @Test
    @DisplayName("getUserById - Throws ResourceNotFoundException when user absent")
    void testGetUserById_NotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> userService.getUserById(99L));
    }

    @Test
    @DisplayName("updateUserRole - Updates role successfully")
    void testUpdateUserRole_Success() {
        RoleUpdateRequest request = new RoleUpdateRequest();
        request.setRole(Role.AIRPORT_ADMIN);

        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);

        UserResponse response = userService.updateUserRole(1L, request);

        assertNotNull(response);
        assertEquals(Role.AIRPORT_ADMIN, sampleUser.getRole());
        verify(userRepository, times(1)).save(sampleUser);
    }

    @Test
    @DisplayName("updateUserStatus - Updates enabled flag")
    void testUpdateUserStatus_Success() {
        StatusUpdateRequest request = new StatusUpdateRequest();
        request.setEnabled(false);

        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);

        UserResponse response = userService.updateUserStatus(1L, request);

        assertNotNull(response);
        assertFalse(sampleUser.isEnabled());
    }

    @Test
    @DisplayName("deleteUser - Deletes user if found")
    void testDeleteUser_Success() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));

        userService.deleteUser(1L);

        verify(userRepository, times(1)).delete(sampleUser);
    }

    @Test
    @DisplayName("changePassword - Success changes password when old matches")
    void testChangePassword_Success() {
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setOldPassword("oldPass");
        request.setNewPassword("newPass");

        when(userRepository.findByEmail("john.doe@example.com")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.matches("oldPass", sampleUser.getPassword())).thenReturn(true);
        when(passwordEncoder.encode("newPass")).thenReturn("encodedNewPass");

        MessageResponse response = userService.changePassword("john.doe@example.com", request);

        assertNotNull(response);
        assertEquals(200, response.getStatus());
        verify(userRepository, times(1)).save(sampleUser);
    }

    @Test
    @DisplayName("changePassword - Throws UnauthorizedException when old password is wrong")
    void testChangePassword_IncorrectOldPassword() {
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setOldPassword("wrongOldPass");
        request.setNewPassword("newPass");

        when(userRepository.findByEmail("john.doe@example.com")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.matches("wrongOldPass", sampleUser.getPassword())).thenReturn(false);

        assertThrows(UnauthorizedException.class, () -> userService.changePassword("john.doe@example.com", request));
    }

    @Test
    @DisplayName("forgotPassword - Generates reset token and publishes event")
    void testForgotPassword_Success() {
        ForgotPasswordRequest request = new ForgotPasswordRequest();
        request.setEmail("john.doe@example.com");

        when(userRepository.findByEmail("john.doe@example.com")).thenReturn(Optional.of(sampleUser));

        MessageResponse response = userService.forgotPassword(request);

        assertNotNull(response);
        assertEquals(200, response.getStatus());
        assertNotNull(sampleUser.getResetToken());
        assertNotNull(sampleUser.getResetTokenExpiry());
        verify(userRepository, times(1)).save(sampleUser);
        verify(authEventPublisher, times(1)).publishPasswordResetRequested(any());
    }

    @Test
    @DisplayName("resetPassword - Successfully updates password with matching token")
    void testResetPassword_Success() {
        sampleUser.setResetToken("TOKEN123");
        sampleUser.setResetTokenExpiry(LocalDateTime.now().plusMinutes(10));

        ResetPasswordRequest request = new ResetPasswordRequest();
        request.setEmail("john.doe@example.com");
        request.setToken("TOKEN123");
        request.setNewPassword("newSecretPassword");

        when(userRepository.findByEmail("john.doe@example.com")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.encode("newSecretPassword")).thenReturn("encodedNewSecret");

        MessageResponse response = userService.resetPassword(request);

        assertNotNull(response);
        assertEquals(200, response.getStatus());
        assertNull(sampleUser.getResetToken());
        verify(userRepository, times(1)).save(sampleUser);
    }

    @Test
    @DisplayName("register - a role sent by the client is ignored: new accounts are always CUSTOMER")
    void testRegister_IgnoresClientSuppliedRole() {
        RegisterRequest request = new RegisterRequest("Eve Test", "eve@test.com", "secret1", Role.ADMIN);

        when(userRepository.existsByEmail("eve@test.com")).thenReturn(false);
        when(passwordEncoder.encode("secret1")).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);
        when(jwtTokenProvider.generateToken(any(), any(), any(), any())).thenReturn("jwt");

        userService.register(request);

        org.mockito.ArgumentCaptor<User> saved = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertEquals(Role.CUSTOMER, saved.getValue().getRole());
    }

    @Test
    @DisplayName("forgotPassword - the response never contains the reset token")
    void testForgotPassword_DoesNotLeakToken() {
        ForgotPasswordRequest request = new ForgotPasswordRequest();
        request.setEmail("john.doe@example.com");
        when(userRepository.findByEmail("john.doe@example.com")).thenReturn(Optional.of(sampleUser));

        MessageResponse response = userService.forgotPassword(request);

        assertNotNull(sampleUser.getResetToken());
        assertFalse(response.getMessage().contains(sampleUser.getResetToken()));
    }

    @Test
    @DisplayName("forgotPassword - an unknown email gets the same answer and triggers nothing")
    void testForgotPassword_UnknownEmailIsNotRevealed() {
        ForgotPasswordRequest request = new ForgotPasswordRequest();
        request.setEmail("nobody@example.com");
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        MessageResponse response = userService.forgotPassword(request);

        assertEquals(200, response.getStatus());
        verify(userRepository, never()).save(any(User.class));
        verify(authEventPublisher, never()).publishPasswordResetRequested(any());
    }

    @Test
    @DisplayName("resetPassword - rejected when no token is supplied")
    void testResetPassword_RequiresToken() {
        sampleUser.setResetToken("TOKEN123");
        sampleUser.setResetTokenExpiry(LocalDateTime.now().plusMinutes(10));
        ResetPasswordRequest request = new ResetPasswordRequest();
        request.setEmail("john.doe@example.com");
        request.setNewPassword("newSecretPassword");
        when(userRepository.findByEmail("john.doe@example.com")).thenReturn(Optional.of(sampleUser));

        assertThrows(UnauthorizedException.class, () -> userService.resetPassword(request));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("resetPassword - rejected for a wrong token")
    void testResetPassword_WrongToken() {
        sampleUser.setResetToken("TOKEN123");
        sampleUser.setResetTokenExpiry(LocalDateTime.now().plusMinutes(10));
        ResetPasswordRequest request = new ResetPasswordRequest();
        request.setEmail("john.doe@example.com");
        request.setToken("WRONG999");
        request.setNewPassword("newSecretPassword");
        when(userRepository.findByEmail("john.doe@example.com")).thenReturn(Optional.of(sampleUser));

        assertThrows(UnauthorizedException.class, () -> userService.resetPassword(request));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("resetPassword - rejected for an expired token")
    void testResetPassword_ExpiredToken() {
        sampleUser.setResetToken("TOKEN123");
        sampleUser.setResetTokenExpiry(LocalDateTime.now().minusMinutes(1));
        ResetPasswordRequest request = new ResetPasswordRequest();
        request.setEmail("john.doe@example.com");
        request.setToken("TOKEN123");
        request.setNewPassword("newSecretPassword");
        when(userRepository.findByEmail("john.doe@example.com")).thenReturn(Optional.of(sampleUser));

        assertThrows(UnauthorizedException.class, () -> userService.resetPassword(request));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("validateToken - Returns valid response when token is valid")
    void testValidateToken_Valid() {
        when(jwtTokenProvider.validateToken("validToken")).thenReturn(true);
        when(jwtTokenProvider.extractEmail("validToken")).thenReturn("john.doe@example.com");
        when(jwtTokenProvider.extractRole("validToken")).thenReturn("CUSTOMER");
        when(jwtTokenProvider.extractUserId("validToken")).thenReturn(1L);

        TokenValidationResponse response = userService.validateToken("Bearer validToken");

        assertNotNull(response);
        assertTrue(response.isValid());
        assertEquals("john.doe@example.com", response.getEmail());
        assertEquals(Role.CUSTOMER, response.getRole());
    }

    @Test
    @DisplayName("validateToken - Returns invalid response when token is invalid")
    void testValidateToken_Invalid() {
        when(jwtTokenProvider.validateToken("invalidToken")).thenReturn(false);

        TokenValidationResponse response = userService.validateToken("invalidToken");

        assertNotNull(response);
        assertFalse(response.isValid());
    }
}
