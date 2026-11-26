package com.chatappbackend.backend.service.blocked;

import com.chatappbackend.backend.dto.friend.FriendResponseDTO;
import com.chatappbackend.backend.entity.BlockedUser;
import com.chatappbackend.backend.entity.User;
import com.chatappbackend.backend.exception.BadRequestException;
import com.chatappbackend.backend.exception.ResourceNotFoundException;
import com.chatappbackend.backend.mapper.UserMapper;
import com.chatappbackend.backend.repository.BlockedUserRepository;
import com.chatappbackend.backend.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class BlockedUserServiceImplTest {
    @Mock
    private UserRepository userRepository;
    @Mock
    private BlockedUserRepository blockedUserRepository;
    @Mock
    private UserMapper userMapper;

    private BlockedUserServiceImpl blockedUserService;
    private User user;
    private User target;

    @Captor
    private ArgumentCaptor<BlockedUser> blockedUserArgumentCaptor;

    @BeforeEach
    void setUp(){
        blockedUserService = new BlockedUserServiceImpl(userRepository, blockedUserRepository, userMapper);

        user = new User();
        user.setId(1L);
        user.setName("User");

        target = new User();
        target.setId(2L);
        target.setName("Target");
    }

    //Method: blockUser

    @Test
    void blockUser_throws_when_blocker_not_found(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> blockedUserService.blockUser(userId, targetId));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository, never()).findById(targetId);
        verify(blockedUserRepository, never()).save(any());
    }

    @Test
    void blockUser_throws_when_blocked_not_found(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(targetId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> blockedUserService.blockUser(userId, targetId));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(targetId);
        verify(blockedUserRepository, never()).save(any());
    }

    @Test
    void blockUser_throws_when_already_blocked(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(blockedUserRepository.existsByBlockerIdAndBlockedId(user, target)).thenReturn(true);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> blockedUserService.blockUser(userId, targetId));

        assertEquals("User is already blocked", exception.getMessage());

        verify(blockedUserRepository, never()).save(any());
    }

    @Test
    void blockUser_block_successfully(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(blockedUserRepository.existsByBlockerIdAndBlockedId(user, target)).thenReturn(false);

        blockedUserService.blockUser(userId, targetId);

        verify(blockedUserRepository).save(blockedUserArgumentCaptor.capture());

        BlockedUser saved = blockedUserArgumentCaptor.getValue();

        assertEquals(user, saved.getBlockerId());
        assertEquals(target, saved.getBlockedId());
        assertNotNull(saved.getBlockedAt());
    }

    //Method: unblockUser

    @Test
    void unblockUser_throws_when_blocker_not_found(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> blockedUserService.unblockUser(userId, targetId));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository, never()).findById(targetId);
        verify(blockedUserRepository, never()).deleteByBlockerIdAndBlockedId(user, target);
    }

    @Test
    void unblockUser_throws_when_blocked_not_found(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(targetId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> blockedUserService.unblockUser(userId, targetId));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(targetId);
        verify(blockedUserRepository, never()).deleteByBlockerIdAndBlockedId(user, target);
    }

    @Test
    void unblockUser_throws_when_not_blocked(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(blockedUserRepository.existsByBlockerIdAndBlockedId(user, target)).thenReturn(false);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> blockedUserService.unblockUser(userId, targetId));

        assertEquals("User is not blocked", exception.getMessage());

        verify(blockedUserRepository, never()).deleteByBlockerIdAndBlockedId(user, target);
    }

    @Test
    void unblockUser_unblock_successfully(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(blockedUserRepository.existsByBlockerIdAndBlockedId(user, target)).thenReturn(true);

        blockedUserService.unblockUser(userId, targetId);

        verify(blockedUserRepository).deleteByBlockerIdAndBlockedId(user, target);
    }

    //Method: isBlocked

    @Test
    void isBlocked_throws_when_blocker_not_found(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> blockedUserService.isBlocked(userId, targetId));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository, never()).findById(targetId);
        verify(blockedUserRepository, never()).existsByBlockerIdAndBlockedId(user, target);
        verify(blockedUserRepository, never()).existsByBlockerIdAndBlockedId(target, user);
    }

    @Test
    void isBlocked_throws_when_blocked_not_found(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(targetId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> blockedUserService.isBlocked(userId, targetId));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(targetId);
        verify(blockedUserRepository, never()).existsByBlockerIdAndBlockedId(user, target);
        verify(blockedUserRepository, never()).existsByBlockerIdAndBlockedId(target, user);
    }

    @Test
    void isBlocked_true_when_user_blocked_target(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(blockedUserRepository.existsByBlockerIdAndBlockedId(user, target)).thenReturn(true);

        boolean result = blockedUserService.isBlocked(userId, targetId);

        assertTrue(result);

        verify(blockedUserRepository).existsByBlockerIdAndBlockedId(user, target);
        verify(blockedUserRepository, never()).existsByBlockerIdAndBlockedId(target, user);
    }

    @Test
    void isBlocked_true_when_only_target_blocked_user(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(blockedUserRepository.existsByBlockerIdAndBlockedId(user, target)).thenReturn(false);
        when(blockedUserRepository.existsByBlockerIdAndBlockedId(target, user)).thenReturn(true);

        boolean result = blockedUserService.isBlocked(userId, targetId);

        assertTrue(result);

        verify(blockedUserRepository).existsByBlockerIdAndBlockedId(target, user);
        verify(blockedUserRepository).existsByBlockerIdAndBlockedId(user, target);
    }

    @Test
    void isBlocked_false_when_neither_blocked(){
        Long userId = user.getId();
        Long targetId = target.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(blockedUserRepository.existsByBlockerIdAndBlockedId(user, target)).thenReturn(false);
        when(blockedUserRepository.existsByBlockerIdAndBlockedId(target, user)).thenReturn(false);

        boolean result = blockedUserService.isBlocked(userId, targetId);

        assertFalse(result);

        verify(blockedUserRepository).existsByBlockerIdAndBlockedId(user, target);
        verify(blockedUserRepository).existsByBlockerIdAndBlockedId(target, user);
    }

    //Method: getBlockedUsers

    @Test
    void getBlockedUsers_throws_when_user_not_found(){
        Long userId = user.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> blockedUserService.getBlockedUsers(userId));

        assertEquals("User not found", exception.getMessage());

        verify(blockedUserRepository, never()).findByBlockerId(any());
    }

    @Test
    void getBlockedUsers_when_user_found_and_no_block(){
        Long userId = user.getId();

        List<BlockedUser> blockedUserList = new ArrayList<>();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(blockedUserRepository.findByBlockerId(user)).thenReturn(blockedUserList);

        List<FriendResponseDTO> response = blockedUserService.getBlockedUsers(userId);

        assertTrue(response.isEmpty());
    }

    @Test
    void getBlockedUsers_when_user_found_and_one_block(){
        Long userId = user.getId();

        BlockedUser blockedUser = new BlockedUser();
        blockedUser.setBlockerId(user);
        blockedUser.setBlockedId(target);
        blockedUser.setBlockedAt(LocalDateTime.now());

        List<BlockedUser> blockedUserList = new ArrayList<>();
        blockedUserList.add(blockedUser);

        FriendResponseDTO friendResponseDTO = new FriendResponseDTO();
        friendResponseDTO.setName("Blocked1");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(blockedUserRepository.findByBlockerId(user)).thenReturn(blockedUserList);
        when(userMapper.toFriendResponseDTO(target)).thenReturn(friendResponseDTO);

        List<FriendResponseDTO> response = blockedUserService.getBlockedUsers(userId);

        assertEquals(1, response.size());
        assertEquals("Blocked1", response.getFirst().getName());
    }

    @Test
    void getBlockedUsers_when_user_found_and_multiple_blocks(){
        Long userId = user.getId();

        User testUser1 = new User();
        testUser1.setId(3L);

        User testUser2 = new User();
        testUser2.setId(4L);

        BlockedUser blockedUser1 = new BlockedUser();
        blockedUser1.setBlockerId(user);
        blockedUser1.setBlockedId(target);
        blockedUser1.setBlockedAt(LocalDateTime.now());

        BlockedUser blockedUser2 = new BlockedUser();
        blockedUser2.setBlockerId(user);
        blockedUser2.setBlockedId(testUser1);
        blockedUser2.setBlockedAt(LocalDateTime.now());

        BlockedUser blockedUser3 = new BlockedUser();
        blockedUser3.setBlockerId(user);
        blockedUser3.setBlockedId(testUser2);
        blockedUser3.setBlockedAt(LocalDateTime.now());

        List<BlockedUser> blockedUserList = new ArrayList<>();
        blockedUserList.add(blockedUser1);
        blockedUserList.add(blockedUser2);
        blockedUserList.add(blockedUser3);

        FriendResponseDTO friendResponseDTO1 = new FriendResponseDTO();
        friendResponseDTO1.setName("Blocked1");

        FriendResponseDTO friendResponseDTO2 = new FriendResponseDTO();
        friendResponseDTO2.setName("Blocked2");

        FriendResponseDTO friendResponseDTO3 = new FriendResponseDTO();
        friendResponseDTO3.setName("Blocked3");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(blockedUserRepository.findByBlockerId(user)).thenReturn(blockedUserList);
        when(userMapper.toFriendResponseDTO(target)).thenReturn(friendResponseDTO1);
        when(userMapper.toFriendResponseDTO(testUser1)).thenReturn(friendResponseDTO2);
        when(userMapper.toFriendResponseDTO(testUser2)).thenReturn(friendResponseDTO3);

        List<FriendResponseDTO> response = blockedUserService.getBlockedUsers(userId);

        assertEquals(3, response.size());
        assertEquals("Blocked1", response.get(0).getName());
        assertEquals("Blocked2", response.get(1).getName());
        assertEquals("Blocked3", response.get(2).getName());
    }
}