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

import java.util.*;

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
    Set<Long> visitedFriends;
    User friendOfFriend;
    User anotherFriendOfFriend;
    User secondFriend;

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

        visitedFriends = new HashSet<>();

        friendOfFriend = new User();
        friendOfFriend.setId(3L);

        anotherFriendOfFriend = new User();
        anotherFriendOfFriend.setId(4L);

        secondFriend = new User();
        secondFriend.setId(5L);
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

    //Method: getFriends

    @Test
    void getFriends_returns_empty_list_when_no_friendships(){
        Long userId = sender.getId();

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(friendRequestList);

        List<FriendResponseDTO> response = friendRequestService.getFriends(userId);

        assertEquals(0, response.size());

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verifyNoInteractions(friendRequestMapper, blockedUserService);
    }

    @Test
    void getFriends_returns_friend_when_user_is_sender(){
        Long userId = sender.getId();

        FriendRequest friendRequest1 = new FriendRequest();
        friendRequest1.setSender(sender);
        friendRequest1.setReceiver(receiver);

        FriendResponseDTO friendResponseDTO = new FriendResponseDTO();
        friendResponseDTO.setSenderId(userId);
        friendResponseDTO.setReceiverId(receiver.getId());

        friendRequestList.add(friendRequest1);

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(friendRequestList);
        when(friendRequestMapper.toFriendResponseDTO(friendRequest1, userId)).thenReturn(friendResponseDTO);
        when(blockedUserService.isBlocked(userId, friendResponseDTO.getReceiverId())).thenReturn(false);

        List<FriendResponseDTO> response = friendRequestService.getFriends(userId);

        assertEquals(1, response.size());
        assertSame(friendResponseDTO, response.getFirst());

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verify(friendRequestMapper).toFriendResponseDTO(friendRequest1, userId);
        verify(blockedUserService).isBlocked(userId, receiver.getId());
    }

    @Test
    void getFriends_returns_friend_when_user_is_receiver(){
        Long userId = receiver.getId();

        FriendRequest friendRequest1 = new FriendRequest();
        friendRequest1.setSender(sender);
        friendRequest1.setReceiver(receiver);

        FriendResponseDTO friendResponseDTO = new FriendResponseDTO();
        friendResponseDTO.setSenderId(sender.getId());
        friendResponseDTO.setReceiverId(userId);

        friendRequestList.add(friendRequest1);

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(friendRequestList);
        when(friendRequestMapper.toFriendResponseDTO(friendRequest1, userId)).thenReturn(friendResponseDTO);
        when(blockedUserService.isBlocked(userId, friendResponseDTO.getSenderId())).thenReturn(false);

        List<FriendResponseDTO> response = friendRequestService.getFriends(userId);

        assertEquals(1, response.size());
        assertSame(friendResponseDTO, response.getFirst());

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verify(friendRequestMapper).toFriendResponseDTO(friendRequest1, userId);
        verify(blockedUserService).isBlocked(userId, sender.getId());
    }

    @Test
    void getFriends_excludes_blocked_friends(){
        Long userId = sender.getId();

        FriendRequest friendRequest1 = new FriendRequest();
        friendRequest1.setSender(sender);
        friendRequest1.setReceiver(receiver);

        FriendResponseDTO friendResponseDTO = new FriendResponseDTO();
        friendResponseDTO.setSenderId(userId);
        friendResponseDTO.setReceiverId(receiver.getId());

        friendRequestList.add(friendRequest1);

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(friendRequestList);
        when(friendRequestMapper.toFriendResponseDTO(friendRequest1, userId)).thenReturn(friendResponseDTO);
        when(blockedUserService.isBlocked(userId, friendResponseDTO.getReceiverId())).thenReturn(true);

        List<FriendResponseDTO> response = friendRequestService.getFriends(userId);

        assertEquals(0, response.size());

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verify(friendRequestMapper).toFriendResponseDTO(friendRequest1, userId);
        verify(blockedUserService).isBlocked(userId, receiver.getId());
    }

    @Test
    void getFriends_keeps_unblocked_friends_when_some_are_blocked(){
        Long userId = sender.getId();

        FriendRequest friendRequest1 = new FriendRequest();
        friendRequest1.setSender(sender);
        friendRequest1.setReceiver(receiver);

        User receiver2 = new User();
        receiver2.setId(3L);

        FriendRequest friendRequest2 = new FriendRequest();
        friendRequest2.setSender(sender);
        friendRequest2.setReceiver(receiver2);

        FriendResponseDTO friendResponseDTO1 = new FriendResponseDTO();
        friendResponseDTO1.setSenderId(userId);
        friendResponseDTO1.setReceiverId(receiver.getId());

        FriendResponseDTO friendResponseDTO2 = new FriendResponseDTO();
        friendResponseDTO2.setSenderId(userId);
        friendResponseDTO2.setReceiverId(receiver2.getId());

        friendRequestList.add(friendRequest1);
        friendRequestList.add(friendRequest2);

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(friendRequestList);
        when(friendRequestMapper.toFriendResponseDTO(friendRequest1, userId)).thenReturn(friendResponseDTO1);
        when(friendRequestMapper.toFriendResponseDTO(friendRequest2, userId)).thenReturn(friendResponseDTO2);
        when(blockedUserService.isBlocked(userId, receiver.getId())).thenReturn(false);
        when(blockedUserService.isBlocked(userId, receiver2.getId())).thenReturn(true);

        List<FriendResponseDTO> response = friendRequestService.getFriends(userId);

        assertEquals(1, response.size());
        assertSame(friendResponseDTO1, response.getFirst());
        assertFalse(response.contains(friendResponseDTO2));

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verify(friendRequestMapper).toFriendResponseDTO(friendRequest1, userId);
        verify(friendRequestMapper).toFriendResponseDTO(friendRequest2, userId);
        verify(blockedUserService).isBlocked(userId, receiver.getId());
        verify(blockedUserService).isBlocked(userId, receiver2.getId());
    }

    //Method: getSuggestedFriends

    @Test
    void getSuggestedFriends_returns_empty_list_when_no_friends_of_friends(){
        Long userId = sender.getId();

        visitedFriends.add(userId);

        List<FriendRequest> myFriendships = new ArrayList<>();
        List<FriendRequest> suggestionFriends = new ArrayList<>();
        Set<Long> suggestedIds = new HashSet<>();
        List<User> suggestedUsers = new ArrayList<>();

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(myFriendships);
        when(friendRequestRepository.findAcceptedFriendshipsForUsers(visitedFriends)).thenReturn(suggestionFriends);
        when(userRepository.findAllById(suggestedIds)).thenReturn(suggestedUsers);

        List<FriendResponseDTO> suggestedFriends = friendRequestService.getSuggestedFriends(userId);

        assertTrue(suggestedFriends.isEmpty());

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verify(friendRequestRepository).findAcceptedFriendshipsForUsers(visitedFriends);
        verify(userRepository).findAllById(suggestedIds);
        verifyNoInteractions(userMapper);
    }

    @Test
    void getSuggestedFriends_collects_friend_ids_when_user_is_sender_of_friendship(){
        Long userId = sender.getId();

        visitedFriends.addAll(List.of(userId, receiver.getId()));

        Set<Long> suggestedIds = new HashSet<>();

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of(createFriendship(sender, receiver)));
        when(friendRequestRepository.findAcceptedFriendshipsForUsers(visitedFriends)).thenReturn(new ArrayList<>());
        when(userRepository.findAllById(suggestedIds)).thenReturn(new ArrayList<>());

        List<FriendResponseDTO> suggestedFriends = friendRequestService.getSuggestedFriends(userId);

        assertTrue(suggestedFriends.isEmpty());

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verify(friendRequestRepository).findAcceptedFriendshipsForUsers(visitedFriends);
        verify(userRepository).findAllById(suggestedIds);
        verifyNoInteractions(userMapper);
    }

    @Test
    void getSuggestedFriends_collects_friend_ids_when_user_is_receiver_of_friendship(){
        Long userId = receiver.getId();

        visitedFriends.addAll(List.of(sender.getId(), userId));

        Set<Long> suggestedIds = new HashSet<>();

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of(createFriendship(sender, receiver)));
        when(friendRequestRepository.findAcceptedFriendshipsForUsers(visitedFriends)).thenReturn(new ArrayList<>());
        when(userRepository.findAllById(suggestedIds)).thenReturn(new ArrayList<>());

        List<FriendResponseDTO> suggestedFriends = friendRequestService.getSuggestedFriends(userId);

        assertTrue(suggestedFriends.isEmpty());

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verify(friendRequestRepository).findAcceptedFriendshipsForUsers(visitedFriends);
        verify(userRepository).findAllById(suggestedIds);
        verifyNoInteractions(userMapper);
    }

    @Test
    void getSuggestedFriends_suggests_sender_when_sender_not_visited(){
        Long userId = sender.getId();

        visitedFriends.addAll(List.of(userId, receiver.getId()));

        Set<Long> suggestedIds = new HashSet<>(List.of(friendOfFriend.getId()));
        FriendResponseDTO dto = new FriendResponseDTO();

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of(createFriendship(sender, receiver)));
        when(friendRequestRepository.findAcceptedFriendshipsForUsers(visitedFriends)).thenReturn(List.of(createFriendship(friendOfFriend, receiver)));
        when(userRepository.findAllById(suggestedIds)).thenReturn(List.of(friendOfFriend));
        when(userMapper.toFriendResponseDTO(friendOfFriend)).thenReturn(dto);

        List<FriendResponseDTO> suggestedFriends = friendRequestService.getSuggestedFriends(userId);

        assertEquals(1, suggestedFriends.size());
        assertSame(dto, suggestedFriends.getFirst());

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verify(friendRequestRepository).findAcceptedFriendshipsForUsers(visitedFriends);
        verify(userRepository).findAllById(suggestedIds);
        verify(userMapper).toFriendResponseDTO(friendOfFriend);
    }

    @Test
    void getSuggestedFriends_suggests_receiver_when_receiver_not_visited(){
        Long userId = sender.getId();

        visitedFriends.addAll(List.of(userId, receiver.getId()));

        List<FriendRequest> myFriendships = new ArrayList<>();
        List<FriendRequest> suggestionFriends = new ArrayList<>();
        Set<Long> suggestedIds = new HashSet<>();
        List<User> suggestedUsers = new ArrayList<>();

        myFriendships.add(createFriendship(sender, receiver));

        suggestionFriends.add(createFriendship(receiver, anotherFriendOfFriend));

        suggestedIds.add(4L);

        suggestedUsers.add(anotherFriendOfFriend);

        FriendResponseDTO dto = new FriendResponseDTO();

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(myFriendships);
        when(friendRequestRepository.findAcceptedFriendshipsForUsers(visitedFriends)).thenReturn(suggestionFriends);
        when(userRepository.findAllById(suggestedIds)).thenReturn(suggestedUsers);
        when(userMapper.toFriendResponseDTO(anotherFriendOfFriend)).thenReturn(dto);

        List<FriendResponseDTO> suggestedFriends = friendRequestService.getSuggestedFriends(userId);

        assertEquals(1, suggestedFriends.size());
        assertSame(dto, suggestedFriends.getFirst());

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verify(friendRequestRepository).findAcceptedFriendshipsForUsers(visitedFriends);
        verify(userRepository).findAllById(suggestedIds);
        verify(userMapper).toFriendResponseDTO(anotherFriendOfFriend);
    }

    @Test
    void getSuggestedFriends_skips_friendship_when_both_users_already_visited(){
        Long userId = sender.getId();

        visitedFriends.addAll(List.of(userId, receiver.getId()));

        Set<Long> suggestedIds = new HashSet<>();

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of(createFriendship(sender, receiver)));
        when(friendRequestRepository.findAcceptedFriendshipsForUsers(visitedFriends)).thenReturn(List.of(createFriendship(sender, receiver)));
        when(userRepository.findAllById(suggestedIds)).thenReturn(new ArrayList<>());

        List<FriendResponseDTO> suggestedFriends = friendRequestService.getSuggestedFriends(userId);

        assertTrue(suggestedFriends.isEmpty());

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verify(friendRequestRepository).findAcceptedFriendshipsForUsers(visitedFriends);
        verify(userRepository).findAllById(suggestedIds);
        verifyNoInteractions(userMapper);
    }

    @Test
    void getSuggestedFriends_does_not_duplicate_suggestions(){
        Long userId = sender.getId();

        visitedFriends.addAll(List.of(userId, receiver.getId(), secondFriend.getId()));

        Set<Long> suggestedIds = new HashSet<>(List.of(friendOfFriend.getId()));
        FriendResponseDTO dto = new FriendResponseDTO();

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of(createFriendship(sender, receiver), createFriendship(sender, secondFriend)));
        when(friendRequestRepository.findAcceptedFriendshipsForUsers(visitedFriends)).thenReturn(List.of(createFriendship(friendOfFriend, receiver), createFriendship(friendOfFriend, secondFriend)));
        when(userRepository.findAllById(suggestedIds)).thenReturn(List.of(friendOfFriend));
        when(userMapper.toFriendResponseDTO(friendOfFriend)).thenReturn(dto);

        List<FriendResponseDTO> suggestedFriends = friendRequestService.getSuggestedFriends(userId);

        assertEquals(1, suggestedFriends.size());
        assertSame(dto, suggestedFriends.getFirst());

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verify(friendRequestRepository).findAcceptedFriendshipsForUsers(visitedFriends);
        verify(userRepository).findAllById(suggestedIds);
        verify(userMapper).toFriendResponseDTO(friendOfFriend);
    }

    @Test
    void getSuggestedFriends_returns_mapped_DTOs_for_suggested_users(){
        Long userId = sender.getId();

        visitedFriends.addAll(List.of(userId, receiver.getId()));

        Set<Long> suggestedIds = new HashSet<>(List.of(friendOfFriend.getId(), anotherFriendOfFriend.getId()));

        FriendResponseDTO dto1 = mock(FriendResponseDTO.class);
        FriendResponseDTO dto2 = mock(FriendResponseDTO.class);

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of(createFriendship(sender, receiver)));
        when(friendRequestRepository.findAcceptedFriendshipsForUsers(visitedFriends)).thenReturn(List.of(createFriendship(friendOfFriend, receiver), createFriendship(anotherFriendOfFriend, receiver)));
        when(userRepository.findAllById(suggestedIds)).thenReturn(List.of(friendOfFriend, anotherFriendOfFriend));
        when(userMapper.toFriendResponseDTO(friendOfFriend)).thenReturn(dto1);
        when(userMapper.toFriendResponseDTO(anotherFriendOfFriend)).thenReturn(dto2);

        List<FriendResponseDTO> suggestedFriends = friendRequestService.getSuggestedFriends(userId);

        assertEquals(List.of(dto1, dto2), suggestedFriends);

        verify(friendRequestRepository).findAcceptedFriendships(userId);
        verify(friendRequestRepository).findAcceptedFriendshipsForUsers(visitedFriends);
        verify(userRepository).findAllById(suggestedIds);
        verify(userMapper).toFriendResponseDTO(friendOfFriend);
        verify(userMapper).toFriendResponseDTO(anotherFriendOfFriend);
    }

    private FriendRequest createFriendship(User friendshipSender, User friendshipReceiver){
        FriendRequest friendship = new FriendRequest();

        friendship.setSender(friendshipSender);
        friendship.setReceiver(friendshipReceiver);
        friendship.setStatus("accepted");

        return friendship;
    }

    //Method: getSentRequests

    @Test
    void getSentRequests_returns_empty_list_when_no_pending_requests(){
        Long userId = sender.getId();
        String status = "pending";

        when(friendRequestRepository.findBySenderIdAndStatus(userId, status)).thenReturn(friendRequestList);

        List<FriendResponseDTO> friendRequests = friendRequestService.getSentRequests(userId);

        assertTrue(friendRequests.isEmpty());

        verify(friendRequestRepository).findBySenderIdAndStatus(userId, status);
        verifyNoInteractions(friendRequestMapper);
    }

    @Test
    void getSentRequests_returns_mapped_DTOs_for_pending_requests(){
        Long userId = sender.getId();
        String status = "pending";

        friendRequestList.add(createFriendship(sender, receiver));
        friendRequestList.getFirst().setStatus("pending");

        FriendResponseDTO responseDTO = new FriendResponseDTO();

        responseDTO.setSenderId(userId);
        responseDTO.setReceiverId(receiver.getId());

        when(friendRequestRepository.findBySenderIdAndStatus(userId, status)).thenReturn(friendRequestList);
        when(friendRequestMapper.toFriendResponseDTO(friendRequestList.getFirst(), userId)).thenReturn(responseDTO);

        List<FriendResponseDTO> friendRequests = friendRequestService.getSentRequests(userId);

        assertEquals(1, friendRequests.size());
        assertSame(responseDTO, friendRequests.getFirst());

        verify(friendRequestRepository).findBySenderIdAndStatus(userId, status);
        verify(friendRequestMapper).toFriendResponseDTO(friendRequestList.getFirst(), userId);
    }

    //Method: removeFriend

    @Test
    void removeFriend_throws_when_friendship_not_found(){
        Long userId = sender.getId();
        Long friendId = receiver.getId();

        when(friendRequestRepository.findAcceptedFriendship(userId, friendId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> friendRequestService.removeFriend(userId, friendId));

        assertEquals("Friendship not found", exception.getMessage());

        verify(friendRequestRepository).findAcceptedFriendship(userId, friendId);
        verify(friendRequestRepository, never()).delete(any(FriendRequest.class));
    }

    @Test
    void removeFriend_deletes_friendship_successfully(){
        Long userId = sender.getId();
        Long friendId = receiver.getId();

        FriendRequest friendship = createFriendship(sender, receiver);

        when(friendRequestRepository.findAcceptedFriendship(userId, friendId)).thenReturn(Optional.of(friendship));

        friendRequestService.removeFriend(userId, friendId);

        verify(friendRequestRepository).findAcceptedFriendship(userId, friendId);
        verify(friendRequestRepository).delete(friendship);
    }
}