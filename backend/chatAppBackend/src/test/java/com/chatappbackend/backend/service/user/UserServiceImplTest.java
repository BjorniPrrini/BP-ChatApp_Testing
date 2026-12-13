package com.chatappbackend.backend.service.user;

import com.chatappbackend.backend.dto.user.UserRequestDTO;
import com.chatappbackend.backend.dto.user.UserResponseDTO;
import com.chatappbackend.backend.entity.User;
import com.chatappbackend.backend.exception.ResourceNotFoundException;
import com.chatappbackend.backend.mapper.UserMapper;
import com.chatappbackend.backend.repository.FriendRequestRepository;
import com.chatappbackend.backend.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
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
    UserRequestDTO userRequestDTO;

    @Captor
    private ArgumentCaptor<User> userArgumentCaptor;

    @BeforeEach
    void setUp(){
        userService = new UserServiceImpl(userRepository, passwordEncoder, friendRequestRepository, messagingTemplate, userMapper);

        user = new User();
        user.setId(1L);

        userRequestDTO = new UserRequestDTO();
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

    //Method: updateProfile

    @Test
    void updateProfile_throws_when_user_not_found(){
        Long userId = user.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> userService.updateProfile(userId, userRequestDTO));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(userRepository, never()).save(any(User.class));
        verify(userMapper, never()).toUserResponseDTO(any(User.class));
    }

    @Test
    void updateProfile_keeps_name_when_name_is_null(){
        user.setName("UserName");
        userRequestDTO.setName(null);

        Long userId = user.getId();
        String originalName = user.getName();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(originalName, user.getName());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_keeps_name_when_name_is_blank(){
        user.setName("UserName");
        userRequestDTO.setName(" ");

        Long userId = user.getId();
        String originalName = user.getName();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(originalName, user.getName());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_updates_name_when_name_is_valid(){
        user.setName("UserOldName");
        userRequestDTO.setName("UserNewName");

        Long userId = user.getId();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(userRequestDTO.getName(), user.getName());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_keeps_surname_when_surname_is_null(){
        user.setSurname("UserSurname");
        userRequestDTO.setSurname(null);

        Long userId = user.getId();
        String originalSurname = user.getSurname();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(originalSurname, user.getSurname());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_keeps_surname_when_surname_is_blank(){
        user.setSurname("UserSurname");
        userRequestDTO.setSurname(" ");

        Long userId = user.getId();
        String originalSurname = user.getSurname();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(originalSurname, user.getSurname());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_updates_surname_when_surname_is_valid(){
        user.setSurname("UserOldSurname");
        userRequestDTO.setSurname("UserNewSurname");

        Long userId = user.getId();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(userRequestDTO.getSurname(), user.getSurname());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_keeps_nickname_when_nickname_is_null(){
        user.setNickname("UserNickname");
        userRequestDTO.setNickname(null);

        Long userId = user.getId();
        String originalNickname = user.getNickname();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(originalNickname, user.getNickname());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_updates_nickname_when_nickname_is_provided(){
        user.setNickname("UserNickname");
        userRequestDTO.setNickname("UserNewNickname");

        Long userId = user.getId();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(userRequestDTO.getNickname(), user.getNickname());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_keeps_phone_number_when_phone_number_is_null(){
        user.setPhoneNumber("+355691234567");
        userRequestDTO.setPhoneNumber(null);

        Long userId = user.getId();
        String originalPhoneNumber = user.getPhoneNumber();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(originalPhoneNumber, user.getPhoneNumber());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_clears_phone_number_when_phone_number_is_blank(){
        user.setPhoneNumber("+355691234567");
        userRequestDTO.setPhoneNumber(" ");

        Long userId = user.getId();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertNull(user.getPhoneNumber());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_updates_phone_number_when_phone_number_is_valid(){
        user.setPhoneNumber("+355691234567");
        userRequestDTO.setPhoneNumber("+355697654321");

        Long userId = user.getId();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(userRequestDTO.getPhoneNumber(), user.getPhoneNumber());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }
}