package com.chatappbackend.backend.service.auth;

import com.chatappbackend.backend.dto.auth.*;
import com.chatappbackend.backend.entity.PasswordResetToken;
import com.chatappbackend.backend.entity.User;
import com.chatappbackend.backend.exception.BadRequestException;
import com.chatappbackend.backend.exception.ResourceNotFoundException;
import com.chatappbackend.backend.mapper.AuthMapper;
import com.chatappbackend.backend.repository.PasswordResetTokenRepository;
import com.chatappbackend.backend.repository.UserRepository;
import com.chatappbackend.backend.util.JwtUtil;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class AuthServiceImplTest {
    @Mock
    private JwtUtil jwtUtil;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock
    private JavaMailSender javaMailSender;
    @Mock
    private AuthMapper authMapper;

    private AuthServiceImpl authService;
    User user;
    LoginRequestDTO loginRequest;
    RegisterRequestDTO registerRequest;
    ForgotPasswordRequestDTO forgotPasswordRequest;
    PasswordResetToken passwordResetToken;
    ResetPasswordRequestDTO resetPasswordRequest;

    @Captor
    private ArgumentCaptor<User> userCaptor;
    @Captor
    private ArgumentCaptor<PasswordResetToken> resetPasswordTokenArgumentCaptor;
    @Captor
    private ArgumentCaptor<SimpleMailMessage> simpleMailMessageArgumentCaptor;

    @BeforeEach
    void setUp(){
        authService = new AuthServiceImpl(jwtUtil, userRepository, passwordEncoder, passwordResetTokenRepository, javaMailSender, authMapper);

        user = new User();
        user.setId(1L);
        user.setName("User");
        user.setEmail("email@test.com");
        user.setPasswordHash("password123");

        loginRequest = new LoginRequestDTO();
        loginRequest.setEmail(user.getEmail());
        loginRequest.setPassword("password");

        registerRequest = new RegisterRequestDTO();
        registerRequest.setName("Name");
        registerRequest.setSurname("Surname");
        registerRequest.setNickname("Nickname");
        registerRequest.setEmail(user.getEmail());
        registerRequest.setPassword("password");
        registerRequest.setConfirmPassword("password");
        registerRequest.setPhoneNumber("1234567890");

        forgotPasswordRequest = new ForgotPasswordRequestDTO();
        forgotPasswordRequest.setEmail(user.getEmail());

        passwordResetToken = new PasswordResetToken();
        passwordResetToken.setUsed(false);
        passwordResetToken.setUser(user);
        passwordResetToken.setToken("123456");
        passwordResetToken.setExpiresAt(LocalDateTime.now().plusMinutes(10));

        resetPasswordRequest = new ResetPasswordRequestDTO();
        resetPasswordRequest.setConfirmPassword("password");
        resetPasswordRequest.setEmail(user.getEmail());
        resetPasswordRequest.setNewPassword("password");
        resetPasswordRequest.setToken(passwordResetToken.getToken());
    }

    //Method: login

    @Test
    void login_throws_when_user_not_found(){
        String email = loginRequest.getEmail();

        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> authService.login(loginRequest));

        assertEquals("User not found", exception.getMessage());

        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(jwtUtil, never()).generateToken(anyLong());
        verify(authMapper, never()).toAuthResponseDTO(any(User.class), anyString());
    }

    @Test
    void login_throws_when_password_mismatch(){
        String email = loginRequest.getEmail();
        String rawPassword = loginRequest.getPassword();
        String dbPassword = user.getPasswordHash();

        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(rawPassword, dbPassword)).thenReturn(false);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> authService.login(loginRequest));

        assertEquals("Invalid password", exception.getMessage());

        verify(jwtUtil, never()).generateToken(anyLong());
        verify(authMapper, never()).toAuthResponseDTO(any(User.class), anyString());
    }

    @Test
    void login_user_found_password_matches_successfully(){
        String email = loginRequest.getEmail();
        String rawPassword = loginRequest.getPassword();
        Long userId = user.getId();
        String dbPassword = user.getPasswordHash();
        String mockToken = "jwtToken";

        AuthResponseDTO response = new AuthResponseDTO();
        response.setId(userId);
        response.setEmail(email);
        response.setToken(mockToken);

        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(rawPassword, dbPassword)).thenReturn(true);
        when(jwtUtil.generateToken(userId)).thenReturn(mockToken);
        when(authMapper.toAuthResponseDTO(user, mockToken)).thenReturn(response);

        AuthResponseDTO responseDto = authService.login(loginRequest);

        assertSame(response, responseDto);

        verify(jwtUtil).generateToken(userId);
        verify(authMapper).toAuthResponseDTO(user, mockToken);
    }

    //Method: register

    @Test
    void register_throws_email_already_exists(){
        String email = registerRequest.getEmail();

        when(userRepository.existsByEmail(email)).thenReturn(true);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> authService.register(registerRequest));

        assertEquals("Email already in use", exception.getMessage());

        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any());
        verify(jwtUtil, never()).generateToken(anyLong());
        verify(authMapper, never()).toAuthResponseDTO(any(User.class), anyString());
    }

    @Test
    void register_throws_when_passwords_do_not_match(){
        registerRequest.setConfirmPassword("passDifferent");

        String email = registerRequest.getEmail();

        when(userRepository.existsByEmail(email)).thenReturn(false);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> authService.register(registerRequest));

        assertEquals("Passwords do not match", exception.getMessage());

        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any());
        verify(jwtUtil, never()).generateToken(anyLong());
        verify(authMapper, never()).toAuthResponseDTO(any(User.class), anyString());
    }

    @Test
    void register_user_created_successfully(){
        String email = registerRequest.getEmail();
        String rawPassword = registerRequest.getPassword();
        String hashedPassword = "hashedPassword";
        String mockToken = "jwtToken";
        Long userId = user.getId();

        AuthResponseDTO response = new AuthResponseDTO();

        when(userRepository.existsByEmail(email)).thenReturn(false);
        when(passwordEncoder.encode(rawPassword)).thenReturn(hashedPassword);
        when(userRepository.save(any(User.class))).thenReturn(user);
        when(jwtUtil.generateToken(userId)).thenReturn(mockToken);
        when(authMapper.toAuthResponseDTO(any(User.class), eq(mockToken))).thenReturn(response);

        AuthResponseDTO result = authService.register(registerRequest);

        assertSame(response, result);

        verify(userRepository).save(userCaptor.capture());

        User saved = userCaptor.getValue();

        assertEquals(registerRequest.getName(), saved.getName());
        assertEquals(registerRequest.getSurname(), saved.getSurname());
        assertEquals(registerRequest.getNickname(), saved.getNickname());
        assertEquals(registerRequest.getEmail(), saved.getEmail());
        assertEquals(registerRequest.getPhoneNumber(), saved.getPhoneNumber());
        assertEquals(hashedPassword, saved.getPasswordHash());
        assertEquals("uploads/avatars/default-avatar.png", saved.getProfilePicture());
        assertNotNull(saved.getCreatedAt());

        verify(jwtUtil).generateToken(userId);
        verify(authMapper).toAuthResponseDTO(saved, mockToken);
    }

    //Method: forgotPassword

    @Test
    void forgotPassword_throws_user_not_found(){
        String email = forgotPasswordRequest.getEmail();

        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> authService.forgotPassword(forgotPasswordRequest));

        assertEquals("User not found", exception.getMessage());

        verify(passwordResetTokenRepository, never()).save(any());
        verify(javaMailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void forgotPassword_saves_token_and_sends_email_successfully(){
        String email = forgotPasswordRequest.getEmail();

        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));

        LocalDateTime before = LocalDateTime.now();

        authService.forgotPassword(forgotPasswordRequest);

        LocalDateTime after = LocalDateTime.now();

        verify(passwordResetTokenRepository).save(resetPasswordTokenArgumentCaptor.capture());
        verify(javaMailSender).send(simpleMailMessageArgumentCaptor.capture());

        PasswordResetToken capturedResetPasswordToken = resetPasswordTokenArgumentCaptor.getValue();
        SimpleMailMessage capturedSimpleMailMessage = simpleMailMessageArgumentCaptor.getValue();

        assertSame(user, capturedResetPasswordToken.getUser());
        assertFalse(capturedResetPasswordToken.getExpiresAt().isBefore(before.plusMinutes(10)));
        assertFalse(capturedResetPasswordToken.getExpiresAt().isAfter(after.plusMinutes(10)));
        assertTrue(capturedResetPasswordToken.getToken().matches("\\d{6}"));
        assertFalse(capturedResetPasswordToken.getUsed());

        assertEquals(user.getEmail(), Objects.requireNonNull(capturedSimpleMailMessage.getTo())[0]);
        assertEquals("Password reset code", capturedSimpleMailMessage.getSubject());
        assertEquals("Your password reset code is: " + capturedResetPasswordToken.getToken() + "\nExpires in 10 minutes.", capturedSimpleMailMessage.getText());
    }

    //Method: resetPassword

    @Test
    void resetPassword_throws_when_token_not_found(){
        String token = resetPasswordRequest.getToken();

        when(passwordResetTokenRepository.findByToken(token)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> authService.resetPassword(resetPasswordRequest));

        assertEquals("Token not found", exception.getMessage());

        verify(userRepository, never()).findByEmail(anyString());
        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any(User.class));
        verify(passwordResetTokenRepository, never()).save(any(PasswordResetToken.class));
    }

    @Test
    void resetPassword_throws_when_token_expires(){
        passwordResetToken.setExpiresAt(LocalDateTime.now().minusHours(1));

        String token = resetPasswordRequest.getToken();

        when(passwordResetTokenRepository.findByToken(token)).thenReturn(Optional.of(passwordResetToken));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> authService.resetPassword(resetPasswordRequest));

        assertEquals("Token has expired", exception.getMessage());

        verify(userRepository, never()).findByEmail(anyString());
        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any(User.class));
        verify(passwordResetTokenRepository, never()).save(any(PasswordResetToken.class));
    }

    @Test
    void resetPassword_throws_when_token_has_been_used_already(){
        passwordResetToken.setUsed(true);

        String token = resetPasswordRequest.getToken();

        when(passwordResetTokenRepository.findByToken(token)).thenReturn(Optional.of(passwordResetToken));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> authService.resetPassword(resetPasswordRequest));

        assertEquals("Token has already been used before", exception.getMessage());

        verify(userRepository, never()).findByEmail(anyString());
        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any(User.class));
        verify(passwordResetTokenRepository, never()).save(any(PasswordResetToken.class));
    }

    @Test
    void resetPassword_throws_when_confirmPassword_mismatches_newPassword(){
        resetPasswordRequest.setNewPassword("password");
        resetPasswordRequest.setConfirmPassword("diffPassword");

        String token = resetPasswordRequest.getToken();

        when(passwordResetTokenRepository.findByToken(token)).thenReturn(Optional.of(passwordResetToken));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> authService.resetPassword(resetPasswordRequest));

        assertEquals("Confirm password is different from ney password", exception.getMessage());

        verify(userRepository, never()).findByEmail(anyString());
        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any(User.class));
        verify(passwordResetTokenRepository, never()).save(any(PasswordResetToken.class));
    }

    @Test
    void resetPassword_throws_when_user_not_found(){
        String token = resetPasswordRequest.getToken();
        String email = resetPasswordRequest.getEmail();

        when(passwordResetTokenRepository.findByToken(token)).thenReturn(Optional.of(passwordResetToken));
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> authService.resetPassword(resetPasswordRequest));

        assertEquals("User not found", exception.getMessage());

        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any(User.class));
        verify(passwordResetTokenRepository, never()).save(any(PasswordResetToken.class));
    }

    @Test
    void resetPassword_resets_password_successfully(){
        String token = resetPasswordRequest.getToken();
        String email = resetPasswordRequest.getEmail();
        String rawPassword = resetPasswordRequest.getNewPassword();
        String hashedPassword = "hashedPassword";

        when(passwordResetTokenRepository.findByToken(token)).thenReturn(Optional.of(passwordResetToken));
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode(rawPassword)).thenReturn(hashedPassword);

        authService.resetPassword(resetPasswordRequest);

        assertEquals(hashedPassword, user.getPasswordHash());
        assertTrue(passwordResetToken.getUsed());

        verify(userRepository).save(user);
        verify(passwordResetTokenRepository).save(passwordResetToken);
    }
}