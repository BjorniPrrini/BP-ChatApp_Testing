package com.chatappbackend.backend.service.blocked;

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

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class BlockedUserServiceImplTest {
    @Mock private UserRepository userRepository;
    @Mock private BlockedUserRepository blockedUserRepository;
    @Mock private UserMapper userMapper;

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
}