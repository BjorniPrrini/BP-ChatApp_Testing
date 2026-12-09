package com.chatappbackend.backend.service.friend;

import com.chatappbackend.backend.entity.FriendRequest;
import com.chatappbackend.backend.entity.User;
import com.chatappbackend.backend.exception.BadRequestException;
import com.chatappbackend.backend.exception.ResourceNotFoundException;
import com.chatappbackend.backend.mapper.FriendRequestMapper;
import com.chatappbackend.backend.mapper.UserMapper;
import com.chatappbackend.backend.repository.FriendRequestRepository;
import com.chatappbackend.backend.repository.UserRepository;
import com.chatappbackend.backend.service.blocked.BlockedUserService;
import com.chatappbackend.backend.service.notification.NotificationService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class FriendRequestServiceImplTest {
    @Mock
    private UserRepository userRepository;
    @Mock
    private BlockedUserService blockedUserService;
    @Mock
    private FriendRequestRepository friendRequestRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private UserMapper userMapper;
    @Mock
    private FriendRequestMapper friendRequestMapper;

    private FriendRequestServiceImpl friendRequestService;
    User sender;
    User receiver;

    @Captor
    private ArgumentCaptor<FriendRequest> friendRequestArgumentCaptor;

    @BeforeEach
    void setUp(){
        friendRequestService = new FriendRequestServiceImpl(userRepository, blockedUserService, friendRequestRepository, notificationService, userMapper, friendRequestMapper);

        sender = new User();
        sender.setId(1L);
        sender.setName("SenderName");
        sender.setSurname("SenderSurname");

        receiver = new User();
        receiver.setId(2L);
        receiver.setName("ReceiverName");
        receiver.setSurname("ReceiverSurname");
    }

    //Method: sendFriendRequest

    @Test
    void sendFriendRequest_throws_when_sender_not_found(){
        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(userRepository.findById(senderId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> friendRequestService.sendFriendRequest(senderId, receiverId));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository, never()).findById(receiverId);
        verifyNoInteractions(blockedUserService, friendRequestRepository, notificationService);
    }

    @Test
    void sendFriendRequest_throws_when_receiver_not_found(){
        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
        when(userRepository.findById(receiverId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> friendRequestService.sendFriendRequest(senderId, receiverId));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(senderId);
        verify(userRepository).findById(receiverId);
        verifyNoInteractions(blockedUserService, friendRequestRepository, notificationService);
    }

    @Test
    void sendFriendRequest_throws_when_users_are_blocked(){
        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
        when(userRepository.findById(receiverId)).thenReturn(Optional.of(receiver));
        when(blockedUserService.isBlocked(senderId, receiverId)).thenReturn(true);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> friendRequestService.sendFriendRequest(senderId, receiverId));

        assertEquals("User is blocked", exception.getMessage());

        verify(userRepository).findById(senderId);
        verify(userRepository).findById(receiverId);
        verify(blockedUserService).isBlocked(senderId, receiverId);
        verifyNoInteractions(friendRequestRepository, notificationService);
    }

    @Test
    void sendFriendRequest_throws_when_request_already_sent_by_user(){
        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
        when(userRepository.findById(receiverId)).thenReturn(Optional.of(receiver));
        when(blockedUserService.isBlocked(senderId, receiverId)).thenReturn(false);
        when(friendRequestRepository.existsBySenderIdAndReceiverId(senderId, receiverId)).thenReturn(true);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> friendRequestService.sendFriendRequest(senderId, receiverId));

        assertEquals("Request already sent", exception.getMessage());

        verify(userRepository).findById(senderId);
        verify(userRepository).findById(receiverId);
        verify(blockedUserService).isBlocked(senderId, receiverId);
        verify(friendRequestRepository).existsBySenderIdAndReceiverId(senderId, receiverId);
        verify(friendRequestRepository, never()).existsBySenderIdAndReceiverId(receiverId, senderId);
        verify(friendRequestRepository, never()).save(any(FriendRequest.class));
        verify(notificationService, never()).notifyUser(eq(receiverId), anyString(), anyString(), anyString());
    }

    @Test
    void sendFriendRequest_throws_when_request_already_sent_by_receiver(){
        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
        when(userRepository.findById(receiverId)).thenReturn(Optional.of(receiver));
        when(blockedUserService.isBlocked(senderId, receiverId)).thenReturn(false);
        when(friendRequestRepository.existsBySenderIdAndReceiverId(senderId, receiverId)).thenReturn(false);
        when(friendRequestRepository.existsBySenderIdAndReceiverId(receiverId, senderId)).thenReturn(true);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> friendRequestService.sendFriendRequest(senderId, receiverId));

        assertEquals("Request already sent", exception.getMessage());

        verify(userRepository).findById(senderId);
        verify(userRepository).findById(receiverId);
        verify(blockedUserService).isBlocked(senderId, receiverId);
        verify(friendRequestRepository).existsBySenderIdAndReceiverId(senderId, receiverId);
        verify(friendRequestRepository).existsBySenderIdAndReceiverId(receiverId, senderId);
        verify(friendRequestRepository, never()).save(any(FriendRequest.class));
        verify(notificationService, never()).notifyUser(eq(receiverId), anyString(), anyString(), anyString());
    }

    @Test
    void sendFriendRequest_throws_when_user_sends_to_self(){
        Long userId = sender.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(sender));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> friendRequestService.sendFriendRequest(userId, userId));

        assertEquals("You cannot send a friend request to yourself", exception.getMessage());

        verify(userRepository, times(2)).findById(userId);
        verify(blockedUserService).isBlocked(userId, userId);
        verify(friendRequestRepository, times(2)).existsBySenderIdAndReceiverId(userId, userId);
        verify(friendRequestRepository, never()).save(any(FriendRequest.class));
        verifyNoInteractions(notificationService);
    }

    @Test
    void sendFriendRequest_saves_request_and_notifies_receiver_successfully(){
        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
        when(userRepository.findById(receiverId)).thenReturn(Optional.of(receiver));
        when(blockedUserService.isBlocked(senderId, receiverId)).thenReturn(false);
        when(friendRequestRepository.existsBySenderIdAndReceiverId(senderId, receiverId)).thenReturn(false);
        when(friendRequestRepository.existsBySenderIdAndReceiverId(receiverId, senderId)).thenReturn(false);

        friendRequestService.sendFriendRequest(senderId, receiverId);

        verify(friendRequestRepository).save(friendRequestArgumentCaptor.capture());

        FriendRequest result = friendRequestArgumentCaptor.getValue();

        assertSame(sender, result.getSender());
        assertSame(receiver, result.getReceiver());
        assertEquals("pending", result.getStatus());
        assertNotNull(result.getCreatedAt());

        verify(userRepository).findById(senderId);
        verify(userRepository).findById(receiverId);
        verify(blockedUserService).isBlocked(senderId, receiverId);
        verify(friendRequestRepository).existsBySenderIdAndReceiverId(senderId, receiverId);
        verify(friendRequestRepository).existsBySenderIdAndReceiverId(receiverId, senderId);
        verify(notificationService).notifyUser(receiverId, "FRIEND_REQUEST_SEND", "Friend request", "You have a new friend request by " + sender.getName() + " " + sender.getSurname());
    }
}