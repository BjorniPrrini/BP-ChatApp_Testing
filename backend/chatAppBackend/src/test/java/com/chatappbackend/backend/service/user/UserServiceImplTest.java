package com.chatappbackend.backend.service.user;

import com.chatappbackend.backend.dto.user.UserResponseDTO;
import com.chatappbackend.backend.entity.User;
import com.chatappbackend.backend.exception.ResourceNotFoundException;
import com.chatappbackend.backend.mapper.UserMapper;
import com.chatappbackend.backend.repository.FriendRequestRepository;
import com.chatappbackend.backend.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class UserServiceImplTest {
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private FriendRequestRepository friendRequestRepository;
    @Mock
    private SimpMessagingTemplate messagingTemplate;
    @Mock
    private UserMapper userMapper;

    private UserServiceImpl userService;
    User user;

    @BeforeEach
    void setUp(){
        userService = new UserServiceImpl(userRepository, passwordEncoder, friendRequestRepository, messagingTemplate, userMapper);

        user = new User();
        user.setId(1L);
        user.setName("User1");
    }

    //Method: getUserById

    @Test
    void getUserById_throws_when_user_not_found(){
        Long userId = user.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> userService.getUserById(userId));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(userMapper, never()).toUserResponseDTO(any(User.class));
    }

    @Test
    void getUserById_returns_user_successfully(){
        Long userId = user.getId();

        UserResponseDTO responseDTO = new UserResponseDTO();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.getUserById(userId);

        assertSame(responseDTO, result);

        verify(userRepository).findById(userId);
        verify(userMapper).toUserResponseDTO(user);
    }
}