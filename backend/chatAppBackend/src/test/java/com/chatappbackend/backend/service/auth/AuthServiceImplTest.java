package com.chatappbackend.backend.service.auth;

import com.chatappbackend.backend.dto.auth.AuthResponseDTO;
import com.chatappbackend.backend.dto.auth.LoginRequestDTO;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;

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
}