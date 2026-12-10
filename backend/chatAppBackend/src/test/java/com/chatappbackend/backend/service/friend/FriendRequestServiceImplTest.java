package com.chatappbackend.backend.service.friend;

import com.chatappbackend.backend.dto.friend.FriendResponseDTO;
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

import java.util.ArrayList;
import java.util.List;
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
    FriendRequest friendRequest;
    List<FriendRequest> friendRequestList;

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

        friendRequest = new FriendRequest();

        friendRequestList = new ArrayList<>();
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

    //Method: acceptFriendRequest

    @Test
    void acceptFriendRequest_throws_when_friendRequest_not_found(){
        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(friendRequestRepository.findBySenderIdAndReceiverId(senderId, receiverId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> friendRequestService.acceptFriendRequest(receiverId, senderId));

        assertEquals("Friend request not found", exception.getMessage());

        verify(friendRequestRepository).findBySenderIdAndReceiverId(senderId, receiverId);
        verify(friendRequestRepository, never()).save(any(FriendRequest.class));
        verify(notificationService, never()).notifyUser(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void acceptFriendRequest_throws_when_friendRequest_status_is_accepted(){
        friendRequest.setStatus("accepted");

        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(friendRequestRepository.findBySenderIdAndReceiverId(senderId, receiverId)).thenReturn(Optional.of(friendRequest));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> friendRequestService.acceptFriendRequest(receiverId, senderId));

        assertEquals("Already accepted", exception.getMessage());

        verify(friendRequestRepository).findBySenderIdAndReceiverId(senderId, receiverId);
        verify(friendRequestRepository, never()).save(any(FriendRequest.class));
        verify(notificationService, never()).notifyUser(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void acceptFriendRequest_throws_when_friendRequest_status_is_rejected(){
        friendRequest.setStatus("rejected");

        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(friendRequestRepository.findBySenderIdAndReceiverId(senderId, receiverId)).thenReturn(Optional.of(friendRequest));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> friendRequestService.acceptFriendRequest(receiverId, senderId));

        assertEquals("Request has been rejected", exception.getMessage());

        verify(friendRequestRepository).findBySenderIdAndReceiverId(senderId, receiverId);
        verify(friendRequestRepository, never()).save(any(FriendRequest.class));
        verify(notificationService, never()).notifyUser(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void acceptFriendRequest_accepts_request_and_notifies_sender_successfully(){
        friendRequest.setSender(sender);
        friendRequest.setReceiver(receiver);
        friendRequest.setStatus("pending");

        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(friendRequestRepository.findBySenderIdAndReceiverId(senderId, receiverId)).thenReturn(Optional.of(friendRequest));

        friendRequestService.acceptFriendRequest(receiverId, senderId);

        verify(friendRequestRepository).save(friendRequestArgumentCaptor.capture());

        FriendRequest result = friendRequestArgumentCaptor.getValue();

        verify(friendRequestRepository).findBySenderIdAndReceiverId(senderId, receiverId);
        verify(notificationService).notifyUser(senderId, "FRIEND_REQUEST_ACCEPTED", "Friend request accepted", receiver.getName() + " " + receiver.getSurname() + " accepted your friend request");

        assertSame(friendRequest, result);
        assertEquals("accepted", result.getStatus());
    }

    //Method: rejectFriendRequest

    @Test
    void rejectFriendRequest_throws_when_friendRequest_not_found(){
        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(friendRequestRepository.findBySenderIdAndReceiverId(senderId, receiverId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> friendRequestService.rejectFriendRequest(receiverId, senderId));

        assertEquals("Friend request not found", exception.getMessage());

        verify(friendRequestRepository).findBySenderIdAndReceiverId(senderId, receiverId);
        verify(friendRequestRepository, never()).delete(any(FriendRequest.class));
        verify(notificationService, never()).notifyUser(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void rejectFriendRequest_throws_when_friendRequest_status_is_accepted(){
        friendRequest.setStatus("accepted");

        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(friendRequestRepository.findBySenderIdAndReceiverId(senderId, receiverId)).thenReturn(Optional.of(friendRequest));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> friendRequestService.rejectFriendRequest(receiverId, senderId));

        assertEquals("Already accepted", exception.getMessage());

        verify(friendRequestRepository).findBySenderIdAndReceiverId(senderId, receiverId);
        verify(friendRequestRepository, never()).delete(any(FriendRequest.class));
        verify(notificationService, never()).notifyUser(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void rejectFriendRequest_deletes_request_and_notifies_sender_successfully(){
        friendRequest.setSender(sender);
        friendRequest.setReceiver(receiver);
        friendRequest.setStatus("pending");

        Long senderId = sender.getId();
        Long receiverId = receiver.getId();

        when(friendRequestRepository.findBySenderIdAndReceiverId(senderId, receiverId)).thenReturn(Optional.of(friendRequest));

        friendRequestService.rejectFriendRequest(receiverId, senderId);

        verify(friendRequestRepository).delete(friendRequest);
        verify(friendRequestRepository).findBySenderIdAndReceiverId(senderId, receiverId);
        verify(notificationService).notifyUser(senderId, "FRIEND_REQUEST_REJECTED", "Friend request rejected", receiver.getName() + " " + receiver.getSurname() + " rejected your friend request");
    }

    //Method: getFriendRequests

    @Test
    void getFriendRequests_returns_empty_list_when_no_pending_requests(){
        Long userId = sender.getId();
        String status = "pending";

        when(friendRequestRepository.findByReceiverIdAndStatus(userId, status)).thenReturn(friendRequestList);

        List<FriendResponseDTO> response = friendRequestService.getFriendRequests(userId);

        assertEquals(0, response.size());

        verify(friendRequestRepository).findByReceiverIdAndStatus(userId, status);
        verify(friendRequestMapper, never()).toFriendResponseDTO(any(FriendRequest.class), anyLong());
    }

    @Test
    void getFriendRequests_returns_mapped_DTOs_for_pending_requests(){
        Long userId = receiver.getId();
        String status = "pending";

        FriendRequest request1 = mock(FriendRequest.class);
        FriendRequest request2 = mock(FriendRequest.class);
        FriendRequest request3 = mock(FriendRequest.class);

        FriendResponseDTO dto1 = mock(FriendResponseDTO.class);
        FriendResponseDTO dto2 = mock(FriendResponseDTO.class);
        FriendResponseDTO dto3 = mock(FriendResponseDTO.class);

        when(friendRequestRepository.findByReceiverIdAndStatus(userId, status)).thenReturn(List.of(request1, request2, request3));
        when(friendRequestMapper.toFriendResponseDTO(request1, userId)).thenReturn(dto1);
        when(friendRequestMapper.toFriendResponseDTO(request2, userId)).thenReturn(dto2);
        when(friendRequestMapper.toFriendResponseDTO(request3, userId)).thenReturn(dto3);

        List<FriendResponseDTO> response = friendRequestService.getFriendRequests(userId);

        assertEquals(List.of(dto1, dto2, dto3), response);

        verify(friendRequestRepository).findByReceiverIdAndStatus(userId, status);
        verify(friendRequestMapper).toFriendResponseDTO(request1, userId);
        verify(friendRequestMapper).toFriendResponseDTO(request2, userId);
        verify(friendRequestMapper).toFriendResponseDTO(request3, userId);
    }
}