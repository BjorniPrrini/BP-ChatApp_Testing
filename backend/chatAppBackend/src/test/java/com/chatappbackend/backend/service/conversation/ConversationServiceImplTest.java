package com.chatappbackend.backend.service.conversation;

import com.chatappbackend.backend.dto.conversation.*;
import com.chatappbackend.backend.entity.Conversation;
import com.chatappbackend.backend.entity.ConversationParticipant;
import com.chatappbackend.backend.entity.Message;
import com.chatappbackend.backend.entity.User;
import com.chatappbackend.backend.exception.BadRequestException;
import com.chatappbackend.backend.exception.ForbiddenException;
import com.chatappbackend.backend.exception.ResourceNotFoundException;
import com.chatappbackend.backend.mapper.ConversationMapper;
import com.chatappbackend.backend.repository.*;
import com.chatappbackend.backend.service.blocked.BlockedUserService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ConversationServiceImplTest {
    @Mock
    private ConversationRepository conversationRepository;
    @Mock
    private ConversationParticipantRepository conversationParticipantRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private BlockedUserService blockedUserService;
    @Mock
    private FriendRequestRepository friendRequestRepository;
    @Mock
    private MessageRepository messageRepository;
    @Mock
    private ConversationMapper conversationMapper;
    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private ConversationServiceImpl conversationService;
    User user;
    User receiver;
    Conversation conversation;
    ConversationRequestDTO request;

    @Captor
    private ArgumentCaptor<Conversation> conversationCaptor;
    @Captor
    private ArgumentCaptor<ConversationParticipant> participantCaptor;
    @Captor
    private ArgumentCaptor<LocalDateTime> timeCaptor;
    @Captor
    private ArgumentCaptor<List<ConversationParticipant>> participantsCaptor;

    @TempDir
    private Path tempDir;

    @BeforeEach
    void setUp() {
        conversationService = new ConversationServiceImpl(conversationRepository, conversationParticipantRepository, userRepository, blockedUserService, friendRequestRepository, messageRepository, conversationMapper, messagingTemplate);

        user = new User();
        user.setId(1L);
        user.setName("UserName");
        user.setSurname("UserSurname");

        receiver = new User();
        receiver.setId(2L);
        receiver.setName("ReceiverName");
        receiver.setSurname("ReceiverSurname");

        conversation = new Conversation();
        conversation.setId(10L);

        request = new ConversationRequestDTO();
        request.setReceiverId(receiver.getId());
    }

    //Method: createConversation

    @Test
    void createConversation_throws_when_user_not_found(){
        Long userId = user.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.createConversation(userId, request));

        assertEquals("User not found", exception.getMessage());

        verifyNoInteractions(blockedUserService, friendRequestRepository, conversationRepository, conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createConversation_throws_when_receiver_not_found(){
        Long userId = user.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(receiver.getId())).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.createConversation(userId, request));

        assertEquals("Receiver not found", exception.getMessage());

        verifyNoInteractions(blockedUserService, friendRequestRepository, conversationRepository, conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createConversation_throws_when_user_is_blocked(){
        Long userId = user.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(receiver.getId())).thenReturn(Optional.of(receiver));
        when(blockedUserService.isBlocked(userId, receiver.getId())).thenReturn(true);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.createConversation(userId, request));

        assertEquals("This user is blocked", exception.getMessage());

        verifyNoInteractions(friendRequestRepository, conversationRepository, conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createConversation_throws_when_users_are_not_friends(){
        Long userId = user.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(receiver.getId())).thenReturn(Optional.of(receiver));
        when(friendRequestRepository.areFriends(userId, receiver.getId())).thenReturn(false);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.createConversation(userId, request));

        assertEquals("You must be friends to message this user", exception.getMessage());

        verifyNoInteractions(conversationRepository, conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createConversation_returns_existing_conversation_successfully(){
        Message lastMessage = mock(Message.class);
        ConversationResponseDTO response = mock(ConversationResponseDTO.class);

        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(userRepository.findById(receiver.getId())).thenReturn(Optional.of(receiver));
        when(friendRequestRepository.areFriends(user.getId(), receiver.getId())).thenReturn(true);
        when(conversationRepository.findDMBetweenUsers(user.getId(), receiver.getId())).thenReturn(Optional.of(conversation));
        when(messageRepository.findTopByConversationIdOrderBySentAtDesc(conversation.getId())).thenReturn(Optional.of(lastMessage));
        when(conversationMapper.toConversationResponseDTO(conversation, List.of(receiver), Optional.of(lastMessage))).thenReturn(response);

        ConversationResponseDTO result = conversationService.createConversation(user.getId(), request);

        assertSame(response, result);

        verify(conversationParticipantRepository).restoreForUser(conversation.getId(), user.getId());
        verify(conversationRepository, never()).save(any());
        verify(conversationParticipantRepository, never()).save(any());
    }

    @Test
    void createConversation_creates_new_conversation_successfully(){
        ConversationResponseDTO response = mock(ConversationResponseDTO.class);

        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(userRepository.findById(receiver.getId())).thenReturn(Optional.of(receiver));
        when(friendRequestRepository.areFriends(user.getId(), receiver.getId())).thenReturn(true);
        when(conversationRepository.findDMBetweenUsers(user.getId(), receiver.getId())).thenReturn(Optional.empty());
        when(conversationRepository.save(any(Conversation.class))).thenReturn(conversation);
        when(conversationMapper.toConversationResponseDTO(conversation, List.of(receiver), Optional.empty())).thenReturn(response);

        ConversationResponseDTO result = conversationService.createConversation(user.getId(), request);

        assertSame(response, result);

        verify(conversationRepository).save(conversationCaptor.capture());

        Conversation createdConversation = conversationCaptor.getValue();

        assertFalse(createdConversation.getIsGroup());
        assertNotNull(createdConversation.getCreatedAt());

        verify(conversationParticipantRepository, times(2)).save(participantCaptor.capture());

        List<ConversationParticipant> participants = participantCaptor.getAllValues();

        assertSame(user, participants.getFirst().getUser());
        assertSame(conversation, participants.get(0).getConversation());
        assertNotNull(participants.get(0).getJoinedAt());

        assertSame(receiver, participants.get(1).getUser());
        assertSame(conversation, participants.get(1).getConversation());
        assertNotNull(participants.get(1).getJoinedAt());

        verify(conversationParticipantRepository, never()).restoreForUser(any(), any());
        verifyNoInteractions(messageRepository);
    }

    //Method: getUserConversations

    @Test
    void getUserConversations_returns_empty_list_when_user_has_no_conversations(){
        when(conversationRepository.findConversationsByUserId(user.getId())).thenReturn(List.of());

        List<ConversationResponseDTO> result = conversationService.getUserConversations(user.getId());

        assertTrue(result.isEmpty());

        verifyNoInteractions(conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void getUserConversations_throws_when_other_participant_not_found(){
        Long userId = user.getId();

        when(conversationRepository.findConversationsByUserId(userId)).thenReturn(List.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversation.getId(), userId)).thenReturn(List.of());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.getUserConversations(userId));

        assertEquals("Participant not found", exception.getMessage());

        verifyNoInteractions(messageRepository, conversationMapper);
    }

    @Test
    void getUserConversations_returns_all_conversations_successfully(){
        Conversation secondConversation = new Conversation();
        secondConversation.setId(11L);

        Message lastMessage = mock(Message.class);
        ConversationResponseDTO firstResponse = mock(ConversationResponseDTO.class);
        ConversationResponseDTO secondResponse = mock(ConversationResponseDTO.class);

        when(conversationRepository.findConversationsByUserId(user.getId())).thenReturn(List.of(conversation, secondConversation));
        when(conversationParticipantRepository.findOtherParticipants(conversation.getId(), user.getId())).thenReturn(List.of(receiver));
        when(conversationParticipantRepository.findOtherParticipants(secondConversation.getId(), user.getId())).thenReturn(List.of(receiver));
        when(messageRepository.findTopByConversationIdOrderBySentAtDesc(conversation.getId())).thenReturn(Optional.of(lastMessage));
        when(messageRepository.findTopByConversationIdOrderBySentAtDesc(secondConversation.getId())).thenReturn(Optional.empty());
        when(conversationMapper.toConversationResponseDTO(conversation, List.of(receiver), Optional.of(lastMessage))).thenReturn(firstResponse);
        when(conversationMapper.toConversationResponseDTO(secondConversation, List.of(receiver), Optional.empty())).thenReturn(secondResponse);

        List<ConversationResponseDTO> result = conversationService.getUserConversations(user.getId());

        assertEquals(List.of(firstResponse, secondResponse), result);

        verify(conversationMapper).toConversationResponseDTO(conversation, List.of(receiver), Optional.of(lastMessage));
        verify(conversationMapper).toConversationResponseDTO(secondConversation, List.of(receiver), Optional.empty());
    }

    //Method: getConversationById

    @Test
    void getConversationById_throws_when_conversation_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(conversationRepository.findById(conversationId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.getConversationById(userId, conversationId));

        assertEquals("Conversation not found", exception.getMessage());

        verifyNoInteractions(conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void getConversationById_throws_when_caller_not_participant(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.getConversationById(userId, conversationId));

        assertEquals("Participant not found", exception.getMessage());

        verifyNoInteractions(messageRepository, conversationMapper);
    }

    @Test
    void getConversationById_throws_when_caller_has_left(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setLeftAt(LocalDateTime.now());

        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));

        ForbiddenException exception = assertThrows(ForbiddenException.class, () -> conversationService.getConversationById(userId, conversationId));

        assertEquals("You are not part of this conversation anymore", exception.getMessage());

        verifyNoInteractions(messageRepository, conversationMapper);
    }

    @Test
    void getConversationById_throws_when_other_participant_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();

        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of());
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.getConversationById(userId, conversationId));

        assertEquals("Participant not found", exception.getMessage());

        verifyNoInteractions(messageRepository, conversationMapper);
    }

    @Test
    void getConversationById_returns_conversation_successfully(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        Message lastMessage = mock(Message.class);
        ConversationResponseDTO response = mock(ConversationResponseDTO.class);

        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of(receiver));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(messageRepository.findTopByConversationIdOrderBySentAtDesc(conversationId)).thenReturn(Optional.of(lastMessage));
        when(conversationMapper.toConversationResponseDTO(conversation, List.of(receiver), Optional.of(lastMessage))).thenReturn(response);

        ConversationResponseDTO result = conversationService.getConversationById(userId, conversationId);

        assertSame(response, result);

        verify(messageRepository).findTopByConversationIdOrderBySentAtDesc(conversationId);
        verify(conversationMapper).toConversationResponseDTO(conversation, List.of(receiver), Optional.of(lastMessage));
    }

    //Method: deleteConversation

    @Test
    void deleteConversation_keeps_conversation_when_one_participant_remains(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(conversationParticipantRepository.countByConversationIdAndDeletedAtIsNotNull(conversationId)).thenReturn(1L);
        when(conversationParticipantRepository.countByConversationId(conversationId)).thenReturn(2L);

        conversationService.deleteConversation(userId, conversationId);

        verify(conversationParticipantRepository).markUserDeleteCutoff(eq(conversationId), eq(userId), timeCaptor.capture());
        verify(conversationParticipantRepository).softDeleteForUser(eq(conversationId), eq(userId), timeCaptor.capture());

        List<LocalDateTime> times = timeCaptor.getAllValues();

        assertNotNull(times.get(0));
        assertEquals(times.get(0), times.get(1));

        verify(conversationRepository, never()).deleteById(any());
    }

    @Test
    void deleteConversation_deletes_conversation_when_all_participants_deleted(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(conversationParticipantRepository.countByConversationIdAndDeletedAtIsNotNull(conversationId)).thenReturn(2L);
        when(conversationParticipantRepository.countByConversationId(conversationId)).thenReturn(2L);

        conversationService.deleteConversation(userId, conversationId);

        verify(conversationRepository).deleteById(conversationId);
    }

    @Test
    void deleteConversation_deletes_conversation_when_deleted_count_exceeds_total(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(conversationParticipantRepository.countByConversationIdAndDeletedAtIsNotNull(conversationId)).thenReturn(3L);
        when(conversationParticipantRepository.countByConversationId(conversationId)).thenReturn(2L);

        conversationService.deleteConversation(userId, conversationId);

        verify(conversationRepository).deleteById(conversationId);
    }

    //Method: createGroupConversation

    @Test
    void createGroupConversation_throws_when_group_name_exists(){
        Long userId = user.getId();
        GroupConversationRequestDTO groupRequest = groupRequest(List.of(2L, 3L));

        when(conversationRepository.existsGroupByNameForUser(userId, "GroupName")).thenReturn(true);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.createGroupConversation(userId, groupRequest));

        assertEquals("You already have a group with this name", exception.getMessage());

        verify(conversationRepository, never()).save(any());
        verifyNoInteractions(blockedUserService, friendRequestRepository, userRepository, conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createGroupConversation_throws_when_participants_null(){
        Long userId = user.getId();
        GroupConversationRequestDTO groupRequest = groupRequest(null);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.createGroupConversation(userId, groupRequest));

        assertEquals("A group conversation must have at least 3 members", exception.getMessage());

        verify(conversationRepository, never()).save(any());
        verifyNoInteractions(blockedUserService, friendRequestRepository, userRepository, conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createGroupConversation_throws_when_only_one_participant(){
        Long userId = user.getId();
        GroupConversationRequestDTO groupRequest = groupRequest(List.of(2L));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.createGroupConversation(userId, groupRequest));

        assertEquals("A group conversation must have at least 3 members", exception.getMessage());

        verify(conversationRepository, never()).save(any());
        verifyNoInteractions(blockedUserService, friendRequestRepository, userRepository, conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createGroupConversation_throws_when_creator_in_participants(){
        Long userId = user.getId();
        GroupConversationRequestDTO groupRequest = groupRequest(List.of(userId, 2L));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.createGroupConversation(userId, groupRequest));

        assertEquals("You are already included as the group creator", exception.getMessage());

        verify(conversationRepository, never()).save(any());
        verifyNoInteractions(blockedUserService, friendRequestRepository, userRepository, conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createGroupConversation_throws_when_duplicate_participants(){
        Long userId = user.getId();
        GroupConversationRequestDTO groupRequest = groupRequest(List.of(2L, 2L));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.createGroupConversation(userId, groupRequest));

        assertEquals("Duplicate participants are not allowed", exception.getMessage());

        verify(conversationRepository, never()).save(any());
        verifyNoInteractions(blockedUserService, friendRequestRepository, userRepository, conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createGroupConversation_throws_when_members_blocked(){
        Long userId = user.getId();
        GroupConversationRequestDTO groupRequest = groupRequest(List.of(2L, 3L));

        when(blockedUserService.isBlocked(2L, 3L)).thenReturn(true);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.createGroupConversation(userId, groupRequest));

        assertEquals("There is a blocking conflict between selected group members", exception.getMessage());

        verify(conversationRepository, never()).save(any());
        verifyNoInteractions(friendRequestRepository, userRepository, conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createGroupConversation_throws_when_not_friends_with_participant(){
        Long userId = user.getId();
        GroupConversationRequestDTO groupRequest = groupRequest(List.of(2L, 3L));

        when(friendRequestRepository.areFriends(userId, 2L)).thenReturn(true);
        when(friendRequestRepository.areFriends(userId, 3L)).thenReturn(false);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.createGroupConversation(userId, groupRequest));

        assertEquals("You are not friends with this user", exception.getMessage());

        verify(conversationRepository, never()).save(any());
        verifyNoInteractions(userRepository, conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createGroupConversation_throws_when_creator_not_found(){
        Long userId = user.getId();
        GroupConversationRequestDTO groupRequest = groupRequest(List.of(2L, 3L));

        when(friendRequestRepository.areFriends(userId, 2L)).thenReturn(true);
        when(friendRequestRepository.areFriends(userId, 3L)).thenReturn(true);
        when(conversationRepository.save(any(Conversation.class))).thenReturn(conversation);
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.createGroupConversation(userId, groupRequest));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository, never()).findById(2L);
        verify(userRepository, never()).findById(3L);
        verifyNoInteractions(conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createGroupConversation_throws_when_participant_not_found(){
        Long userId = user.getId();
        GroupConversationRequestDTO groupRequest = groupRequest(List.of(2L, 3L));

        when(friendRequestRepository.areFriends(userId, 2L)).thenReturn(true);
        when(friendRequestRepository.areFriends(userId, 3L)).thenReturn(true);
        when(conversationRepository.save(any(Conversation.class))).thenReturn(conversation);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(2L)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.createGroupConversation(userId, groupRequest));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository, never()).findById(3L);
        verifyNoInteractions(conversationParticipantRepository, messageRepository, conversationMapper);
    }

    @Test
    void createGroupConversation_creates_group_successfully(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();
        GroupConversationRequestDTO groupRequest = groupRequest(List.of(2L, 3L));

        User third = new User();
        third.setId(3L);

        ConversationResponseDTO response = mock(ConversationResponseDTO.class);

        when(friendRequestRepository.areFriends(userId, 2L)).thenReturn(true);
        when(friendRequestRepository.areFriends(userId, 3L)).thenReturn(true);
        when(conversationRepository.save(any(Conversation.class))).thenReturn(conversation);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.findById(2L)).thenReturn(Optional.of(receiver));
        when(userRepository.findById(3L)).thenReturn(Optional.of(third));
        when(conversationMapper.toConversationResponseDTO(conversation, List.of(receiver, third), Optional.empty())).thenReturn(response);

        ConversationResponseDTO result = conversationService.createGroupConversation(userId, groupRequest);

        assertSame(response, result);

        verify(conversationRepository).existsGroupByNameForUser(userId, "GroupName");
        verify(blockedUserService).isBlocked(2L, 3L);
        verify(blockedUserService).isBlocked(2L, userId);
        verify(blockedUserService).isBlocked(3L, userId);
        verify(friendRequestRepository).areFriends(userId, 2L);
        verify(friendRequestRepository).areFriends(userId, 3L);
        verify(userRepository).findById(userId);
        verify(userRepository).findById(2L);
        verify(userRepository).findById(3L);
        verify(messageRepository).findTopByConversationIdOrderBySentAtDesc(conversationId);
        verify(conversationMapper).toConversationResponseDTO(conversation, List.of(receiver, third), Optional.empty());

        verify(conversationRepository).save(conversationCaptor.capture());

        Conversation createdConversation = conversationCaptor.getValue();

        assertTrue(createdConversation.getIsGroup());
        assertEquals("GroupName", createdConversation.getName());
        assertEquals("uploads/groupAvatars/picture.png", createdConversation.getGroupPicture());
        assertNotNull(createdConversation.getCreatedAt());

        verify(conversationParticipantRepository).saveAll(participantsCaptor.capture());

        List<ConversationParticipant> participants = participantsCaptor.getValue();

        assertEquals(3, participants.size());
        assertSame(user, participants.get(0).getUser());
        assertTrue(participants.get(0).isAdmin());
        assertSame(receiver, participants.get(1).getUser());
        assertFalse(participants.get(1).isAdmin());
        assertSame(third, participants.get(2).getUser());
        assertFalse(participants.get(2).isAdmin());
    }

    private GroupConversationRequestDTO groupRequest(List<Long> participants){
        GroupConversationRequestDTO groupRequest = new GroupConversationRequestDTO();
        groupRequest.setGroupName("GroupName");
        groupRequest.setGroupPicture("picture.png");
        groupRequest.setParticipants(participants);

        return groupRequest;
    }

    //Method: kickParticipant

    @Test
    void kickParticipant_throws_when_caller_not_participant(){
        Long userId = user.getId();
        Long removeUserId = receiver.getId();
        Long conversationId = conversation.getId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.kickParticipant(userId, removeUserId, conversationId));

        assertEquals("Participant not found", exception.getMessage());

        verify(conversationParticipantRepository, never()).findByConversationIdAndUserId(conversationId, removeUserId);
        verify(conversationParticipantRepository, never()).save(any());
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void kickParticipant_throws_when_caller_not_admin(){
        Long userId = user.getId();
        Long removeUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(false);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));

        ForbiddenException exception = assertThrows(ForbiddenException.class, () -> conversationService.kickParticipant(userId, removeUserId, conversationId));

        assertEquals("You aren't an admin in this conversation", exception.getMessage());

        verify(conversationParticipantRepository, never()).findByConversationIdAndUserId(conversationId, removeUserId);
        verify(conversationParticipantRepository, never()).save(any());
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void kickParticipant_throws_when_participant_to_remove_not_found(){
        Long userId = user.getId();
        Long removeUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(true);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, removeUserId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.kickParticipant(userId, removeUserId, conversationId));

        assertEquals("Participant not found", exception.getMessage());

        verify(conversationParticipantRepository, never()).save(any());
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    @SuppressWarnings("DataFlowIssue")
    void kickParticipant_removes_participant_successfully(){
        Long userId = user.getId();
        Long removeUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(true);

        ConversationParticipant participantToRemove = new ConversationParticipant();
        participantToRemove.setAdmin(false);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, removeUserId)).thenReturn(Optional.of(participantToRemove));

        conversationService.kickParticipant(userId, removeUserId, conversationId);

        assertNotNull(participantToRemove.getLeftAt());

        verify(conversationParticipantRepository).findByConversationIdAndUserId(conversationId, userId);
        verify(conversationParticipantRepository).findByConversationIdAndUserId(conversationId, removeUserId);
        verify(conversationParticipantRepository).save(participantToRemove);
        verify(conversationParticipantRepository, never()).findActiveParticipants(any());
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + removeUserId), refEq(new ConversationMembershipEventDTO("KICKED", conversationId)));
    }

    //Method: leaveGroup

    @Test
    void leaveGroup_removes_user_successfully(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        participant.setAdmin(false);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));

        conversationService.leaveGroup(userId, conversationId);

        assertNotNull(participant.getLeftAt());

        verify(conversationParticipantRepository).findByConversationIdAndUserId(conversationId, userId);
        verify(conversationParticipantRepository).save(participant);
        verify(conversationParticipantRepository, never()).findActiveParticipants(any());
        verifyNoInteractions(messagingTemplate);
    }

    //Method: removeParticipant

    @Test
    void removeParticipant_throws_when_participant_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.removeParticipant(userId, conversationId));

        assertEquals("Participant not found", exception.getMessage());

        verify(conversationParticipantRepository, never()).save(any());
        verify(conversationParticipantRepository, never()).findActiveParticipants(any());
    }

    @Test
    void removeParticipant_removes_non_admin_successfully(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        participant.setAdmin(false);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));

        conversationService.removeParticipant(userId, conversationId);

        assertNotNull(participant.getLeftAt());

        verify(conversationParticipantRepository).save(participant);
        verify(conversationParticipantRepository, never()).findActiveParticipants(any());
    }

    @Test
    void removeParticipant_removes_admin_when_no_active_participants_remain(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        participant.setAdmin(true);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationParticipantRepository.findActiveParticipants(conversationId)).thenReturn(List.of());

        conversationService.removeParticipant(userId, conversationId);

        assertNotNull(participant.getLeftAt());

        verify(conversationParticipantRepository).findActiveParticipants(conversationId);
        verify(conversationParticipantRepository).save(participant);
        verify(conversationParticipantRepository, times(1)).save(any());
    }

    @Test
    void removeParticipant_removes_admin_when_another_admin_remains(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        participant.setAdmin(true);

        ConversationParticipant otherAdmin = new ConversationParticipant();
        otherAdmin.setUser(receiver);
        otherAdmin.setAdmin(true);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationParticipantRepository.findActiveParticipants(conversationId)).thenReturn(List.of(otherAdmin));

        conversationService.removeParticipant(userId, conversationId);

        assertNotNull(participant.getLeftAt());

        verify(conversationParticipantRepository).findActiveParticipants(conversationId);
        verify(conversationParticipantRepository).save(participant);
        verify(conversationParticipantRepository, times(1)).save(any());
    }

    @Test
    void removeParticipant_promotes_new_admin_when_no_admin_remains(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        participant.setUser(user);
        participant.setAdmin(true);

        ConversationParticipant firstMember = new ConversationParticipant();
        firstMember.setUser(receiver);
        firstMember.setAdmin(false);

        User third = new User();
        third.setId(3L);

        ConversationParticipant secondMember = new ConversationParticipant();
        secondMember.setUser(third);
        secondMember.setAdmin(false);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationParticipantRepository.findActiveParticipants(conversationId)).thenReturn(List.of(firstMember, secondMember));

        conversationService.removeParticipant(userId, conversationId);

        assertNotNull(participant.getLeftAt());
        assertTrue(firstMember.isAdmin() ^ secondMember.isAdmin());

        ConversationParticipant chosenAdmin = firstMember.isAdmin() ? firstMember : secondMember;

        verify(conversationParticipantRepository).findActiveParticipants(conversationId);
        verify(conversationParticipantRepository).save(participant);
        verify(conversationParticipantRepository).save(chosenAdmin);
        verify(conversationParticipantRepository, times(2)).save(any());
    }

    //Method: addParticipant

    @Test
    void addParticipant_throws_when_caller_not_participant(){
        Long userId = user.getId();
        Long addedUserId = receiver.getId();
        Long conversationId = conversation.getId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.addParticipant(userId, addedUserId, conversationId));

        assertEquals("Participant not found", exception.getMessage());

        verify(conversationParticipantRepository, never()).save(any());
        verifyNoInteractions(conversationRepository, userRepository, conversationMapper);
    }

    @Test
    void addParticipant_throws_when_conversation_not_found(){
        Long userId = user.getId();
        Long addedUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.addParticipant(userId, addedUserId, conversationId));

        assertEquals("Conversation not found", exception.getMessage());

        verify(conversationParticipantRepository, never()).save(any());
        verifyNoInteractions(userRepository, conversationMapper);
    }

    @Test
    void addParticipant_throws_when_added_user_not_found(){
        Long userId = user.getId();
        Long addedUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(userRepository.findById(addedUserId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.addParticipant(userId, addedUserId, conversationId));

        assertEquals("User not found", exception.getMessage());

        verify(conversationParticipantRepository, never()).findByConversationIdAndUserId(conversationId, addedUserId);
        verify(conversationParticipantRepository, never()).save(any());
        verifyNoInteractions(conversationMapper);
    }

    @Test
    void addParticipant_throws_when_non_admin_and_invites_not_allowed(){
        Long userId = user.getId();
        Long addedUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(false);
        conversation.setAllowParticipantsInvite(false);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(userRepository.findById(addedUserId)).thenReturn(Optional.of(receiver));

        ForbiddenException exception = assertThrows(ForbiddenException.class, () -> conversationService.addParticipant(userId, addedUserId, conversationId));

        assertEquals("You are not an admin and you don't have permission to add users", exception.getMessage());

        verify(conversationParticipantRepository, never()).findByConversationIdAndUserId(conversationId, addedUserId);
        verify(conversationParticipantRepository, never()).save(any());
        verifyNoInteractions(conversationMapper);
    }

    @Test
    void addParticipant_throws_when_user_already_participant(){
        Long userId = user.getId();
        Long addedUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(true);

        ConversationParticipant existingParticipant = new ConversationParticipant();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(userRepository.findById(addedUserId)).thenReturn(Optional.of(receiver));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, addedUserId)).thenReturn(Optional.of(existingParticipant));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.addParticipant(userId, addedUserId, conversationId));

        assertEquals("User is already a participant", exception.getMessage());

        verify(conversationParticipantRepository, never()).save(any());
        verifyNoInteractions(conversationMapper);
    }

    @Test
    void addParticipant_adds_new_participant_when_caller_is_admin(){
        Long userId = user.getId();
        Long addedUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(true);
        conversation.setAllowParticipantsInvite(false);

        ParticipantDTO response = mock(ParticipantDTO.class);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(userRepository.findById(addedUserId)).thenReturn(Optional.of(receiver));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, addedUserId)).thenReturn(Optional.empty());
        when(conversationMapper.toParticipantDTO(receiver)).thenReturn(response);

        ParticipantDTO result = conversationService.addParticipant(userId, addedUserId, conversationId);

        assertSame(response, result);

        verify(conversationParticipantRepository).save(participantCaptor.capture());
        ConversationParticipant savedParticipant = participantCaptor.getValue();

        assertSame(receiver, savedParticipant.getUser());
        assertSame(conversation, savedParticipant.getConversation());
        assertFalse(savedParticipant.isAdmin());
        assertNotNull(savedParticipant.getJoinedAt());

        verify(conversationMapper).toParticipantDTO(receiver);
    }

    @Test
    void addParticipant_adds_new_participant_when_invites_allowed(){
        Long userId = user.getId();
        Long addedUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(false);
        conversation.setAllowParticipantsInvite(true);

        ParticipantDTO response = mock(ParticipantDTO.class);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(userRepository.findById(addedUserId)).thenReturn(Optional.of(receiver));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, addedUserId)).thenReturn(Optional.empty());
        when(conversationMapper.toParticipantDTO(receiver)).thenReturn(response);

        ParticipantDTO result = conversationService.addParticipant(userId, addedUserId, conversationId);

        assertSame(response, result);

        verify(conversationParticipantRepository).save(any(ConversationParticipant.class));
        verify(conversationMapper).toParticipantDTO(receiver);
    }

    @Test
    void addParticipant_restores_participant_who_left(){
        Long userId = user.getId();
        Long addedUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(true);

        LocalDateTime oldJoinedAt = LocalDateTime.now().minusDays(2);

        ConversationParticipant existingParticipant = new ConversationParticipant();
        existingParticipant.setJoinedAt(oldJoinedAt);
        existingParticipant.setLeftAt(LocalDateTime.now().minusDays(1));

        ParticipantDTO response = mock(ParticipantDTO.class);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(userRepository.findById(addedUserId)).thenReturn(Optional.of(receiver));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, addedUserId)).thenReturn(Optional.of(existingParticipant));
        when(conversationMapper.toParticipantDTO(receiver)).thenReturn(response);

        ParticipantDTO result = conversationService.addParticipant(userId, addedUserId, conversationId);

        assertSame(response, result);
        assertNull(existingParticipant.getLeftAt());
        assertTrue(existingParticipant.getJoinedAt().isAfter(oldJoinedAt));

        verify(conversationParticipantRepository).save(existingParticipant);
        verify(conversationMapper).toParticipantDTO(receiver);
    }

    //Method: promoteUserToAdmin

    @Test
    void promoteUserToAdmin_throws_when_caller_not_participant(){
        Long userId = user.getId();
        Long promoteUserId = receiver.getId();
        Long conversationId = conversation.getId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.promoteUserToAdmin(userId, promoteUserId, conversationId));

        assertEquals("Participant not found", exception.getMessage());

        verify(conversationParticipantRepository, never()).findByConversationIdAndUserId(conversationId, promoteUserId);
        verify(conversationParticipantRepository, never()).save(any());
    }

    @Test
    void promoteUserToAdmin_throws_when_target_not_participant(){
        Long userId = user.getId();
        Long promoteUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(true);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, promoteUserId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.promoteUserToAdmin(userId, promoteUserId, conversationId));

        assertEquals("Participant not found", exception.getMessage());

        verify(conversationParticipantRepository, never()).save(any());
    }

    @Test
    void promoteUserToAdmin_throws_when_caller_not_admin(){
        Long userId = user.getId();
        Long promoteUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(false);

        ConversationParticipant target = new ConversationParticipant();
        target.setUser(receiver);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, promoteUserId)).thenReturn(Optional.of(target));

        ForbiddenException exception = assertThrows(ForbiddenException.class, () -> conversationService.promoteUserToAdmin(userId, promoteUserId, conversationId));

        assertEquals("You are not an admin", exception.getMessage());

        verify(conversationParticipantRepository, never()).save(any());
    }

    @Test
    void promoteUserToAdmin_throws_when_target_already_admin(){
        Long userId = user.getId();
        Long promoteUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(true);

        ConversationParticipant target = new ConversationParticipant();
        target.setUser(receiver);
        target.setAdmin(true);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, promoteUserId)).thenReturn(Optional.of(target));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.promoteUserToAdmin(userId, promoteUserId, conversationId));

        assertEquals("Participant is already an admin", exception.getMessage());

        verify(conversationParticipantRepository, never()).save(any());
    }

    @Test
    void promoteUserToAdmin_promotes_participant_successfully(){
        Long userId = user.getId();
        Long promoteUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(true);

        ConversationParticipant target = new ConversationParticipant();
        target.setUser(receiver);
        target.setAdmin(false);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, promoteUserId)).thenReturn(Optional.of(target));

        conversationService.promoteUserToAdmin(userId, promoteUserId, conversationId);

        assertTrue(target.isAdmin());

        verify(conversationParticipantRepository).findByConversationIdAndUserId(conversationId, userId);
        verify(conversationParticipantRepository).findByConversationIdAndUserId(conversationId, promoteUserId);
        verify(conversationParticipantRepository).save(target);
    }

    //Method: demoteAdminToUser

    @Test
    void demoteAdminToUser_throws_when_caller_not_participant(){
        Long userId = user.getId();
        Long demoteUserId = receiver.getId();
        Long conversationId = conversation.getId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.demoteAdminToUser(userId, demoteUserId, conversationId));

        assertEquals("Participant not found", exception.getMessage());

        verify(conversationParticipantRepository, never()).findByConversationIdAndUserId(conversationId, demoteUserId);
        verify(conversationParticipantRepository, never()).findActiveParticipants(any());
        verify(conversationParticipantRepository, never()).save(any());
    }

    @Test
    void demoteAdminToUser_throws_when_target_not_participant(){
        Long userId = user.getId();
        Long demoteUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(true);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, demoteUserId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.demoteAdminToUser(userId, demoteUserId, conversationId));

        assertEquals("Participant not found", exception.getMessage());

        verify(conversationParticipantRepository, never()).findActiveParticipants(any());
        verify(conversationParticipantRepository, never()).save(any());
    }

    @Test
    void demoteAdminToUser_throws_when_caller_not_admin(){
        Long userId = user.getId();
        Long demoteUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(false);

        ConversationParticipant target = new ConversationParticipant();
        target.setUser(receiver);
        target.setAdmin(true);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, demoteUserId)).thenReturn(Optional.of(target));

        ForbiddenException exception = assertThrows(ForbiddenException.class, () -> conversationService.demoteAdminToUser(userId, demoteUserId, conversationId));

        assertEquals("You are not an admin", exception.getMessage());

        verify(conversationParticipantRepository, never()).findActiveParticipants(any());
        verify(conversationParticipantRepository, never()).save(any());
    }

    @Test
    void demoteAdminToUser_throws_when_target_not_admin(){
        Long userId = user.getId();
        Long demoteUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(true);

        ConversationParticipant target = new ConversationParticipant();
        target.setUser(receiver);
        target.setAdmin(false);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, demoteUserId)).thenReturn(Optional.of(target));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.demoteAdminToUser(userId, demoteUserId, conversationId));

        assertEquals("Participant is not an admin", exception.getMessage());

        verify(conversationParticipantRepository, never()).findActiveParticipants(any());
        verify(conversationParticipantRepository, never()).save(any());
    }

    @Test
    void demoteAdminToUser_throws_when_only_one_admin_left(){
        Long userId = user.getId();
        Long demoteUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setAdmin(true);

        ConversationParticipant target = new ConversationParticipant();
        target.setUser(receiver);
        target.setAdmin(true);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, demoteUserId)).thenReturn(Optional.of(target));
        when(conversationParticipantRepository.findActiveParticipants(conversationId)).thenReturn(List.of(target));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.demoteAdminToUser(userId, demoteUserId, conversationId));

        assertEquals("There is only 1 admin left", exception.getMessage());

        verify(conversationParticipantRepository, never()).save(any());
    }

    @Test
    void demoteAdminToUser_demotes_admin_successfully(){
        Long userId = user.getId();
        Long demoteUserId = receiver.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant caller = new ConversationParticipant();
        caller.setUser(user);
        caller.setAdmin(true);

        ConversationParticipant target = new ConversationParticipant();
        target.setUser(receiver);
        target.setAdmin(true);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(caller));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, demoteUserId)).thenReturn(Optional.of(target));
        when(conversationParticipantRepository.findActiveParticipants(conversationId)).thenReturn(List.of(caller, target));

        conversationService.demoteAdminToUser(userId, demoteUserId, conversationId);

        assertFalse(target.isAdmin());
        assertTrue(caller.isAdmin());

        verify(conversationParticipantRepository).findByConversationIdAndUserId(conversationId, userId);
        verify(conversationParticipantRepository).findByConversationIdAndUserId(conversationId, demoteUserId);
        verify(conversationParticipantRepository).findActiveParticipants(conversationId);
        verify(conversationParticipantRepository).save(target);
    }

    //Method: updateGroupDetails

    @Test
    void updateGroupDetails_throws_when_participant_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.updateGroupDetails(conversationId, userId, "NewName", null));

        assertEquals("Participant not found", exception.getMessage());

        verifyNoInteractions(conversationRepository, messageRepository, conversationMapper);
    }

    @Test
    void updateGroupDetails_throws_when_conversation_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.updateGroupDetails(conversationId, userId, "NewName", null));

        assertEquals("Conversation not found", exception.getMessage());

        verify(conversationRepository, never()).save(any());
        verifyNoInteractions(messageRepository, conversationMapper);
    }

    @Test
    void updateGroupDetails_throws_when_user_has_left(){
        conversation.setName("OldName");

        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        participant.setLeftAt(LocalDateTime.now());

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));

        ForbiddenException exception = assertThrows(ForbiddenException.class, () -> conversationService.updateGroupDetails(conversationId, userId, "NewName", null));

        assertEquals("You are not part of this conversation anymore", exception.getMessage());
        assertEquals("OldName", conversation.getName());

        verify(conversationRepository, never()).save(any());
        verifyNoInteractions(messageRepository, conversationMapper);
    }

    @Test
    void updateGroupDetails_keeps_details_when_nothing_provided(){
        conversation.setName("OldName");
        conversation.setGroupPicture("uploads/groupAvatars/old.png");

        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        ConversationResponseDTO response = mock(ConversationResponseDTO.class);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationMapper.toConversationResponseDTO(conversation, List.of(), Optional.empty())).thenReturn(response);

        ConversationResponseDTO result = conversationService.updateGroupDetails(conversationId, userId, null, null);

        assertSame(response, result);
        assertEquals("OldName", conversation.getName());
        assertEquals("uploads/groupAvatars/old.png", conversation.getGroupPicture());

        verify(conversationRepository).save(conversation);
        verify(messageRepository).findTopByConversationIdOrderBySentAtDesc(conversationId);
        verify(conversationMapper).toConversationResponseDTO(conversation, List.of(), Optional.empty());
    }

    @Test
    void updateGroupDetails_updates_name_successfully(){
        conversation.setName("OldName");
        conversation.setGroupPicture("uploads/groupAvatars/old.png");

        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        ConversationResponseDTO response = mock(ConversationResponseDTO.class);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationMapper.toConversationResponseDTO(conversation, List.of(), Optional.empty())).thenReturn(response);

        ConversationResponseDTO result = conversationService.updateGroupDetails(conversationId, userId, "NewName", null);

        assertSame(response, result);
        assertEquals("NewName", conversation.getName());
        assertEquals("uploads/groupAvatars/old.png", conversation.getGroupPicture());

        verify(conversationRepository).save(conversation);
        verify(messageRepository).findTopByConversationIdOrderBySentAtDesc(conversationId);
        verify(conversationMapper).toConversationResponseDTO(conversation, List.of(), Optional.empty());
    }

    @Test
    void updateGroupDetails_saves_picture_when_directory_does_not_exist(){
        conversation.setName("OldName");

        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ReflectionTestUtils.setField(conversationService, "directoryName", tempDir + "/");

        MockMultipartFile groupPicture = new MockMultipartFile("groupPicture", "picture.png", "image/png", "content".getBytes());
        ConversationParticipant participant = new ConversationParticipant();
        ConversationResponseDTO response = mock(ConversationResponseDTO.class);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationMapper.toConversationResponseDTO(conversation, List.of(), Optional.empty())).thenReturn(response);

        ConversationResponseDTO result = conversationService.updateGroupDetails(conversationId, userId, null, groupPicture);

        assertSame(response, result);
        assertEquals("OldName", conversation.getName());
        assertTrue(conversation.getGroupPicture().startsWith("uploads/groupAvatars/"));
        assertTrue(conversation.getGroupPicture().endsWith(".png"));

        String savedName = conversation.getGroupPicture().substring("uploads/groupAvatars/".length());

        assertTrue(Files.exists(tempDir.resolve("groupAvatars").resolve(savedName)));

        verify(conversationRepository).save(conversation);
        verify(messageRepository).findTopByConversationIdOrderBySentAtDesc(conversationId);
        verify(conversationMapper).toConversationResponseDTO(conversation, List.of(), Optional.empty());
    }

    @Test
    void updateGroupDetails_saves_picture_and_name_when_directory_exists() throws IOException {
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ReflectionTestUtils.setField(conversationService, "directoryName", tempDir + "/");
        Files.createDirectories(tempDir.resolve("groupAvatars"));

        MockMultipartFile groupPicture = new MockMultipartFile("groupPicture", "picture.png", "image/png", "content".getBytes());
        ConversationParticipant participant = new ConversationParticipant();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));

        conversationService.updateGroupDetails(conversationId, userId, "NewName", groupPicture);

        assertEquals("NewName", conversation.getName());

        String savedName = conversation.getGroupPicture().substring("uploads/groupAvatars/".length());

        assertEquals("content", Files.readString(tempDir.resolve("groupAvatars").resolve(savedName)));

        verify(conversationRepository).save(conversation);
        verify(messageRepository).findTopByConversationIdOrderBySentAtDesc(conversationId);
        verify(conversationMapper).toConversationResponseDTO(conversation, List.of(), Optional.empty());
    }

    @Test
    void updateGroupDetails_removes_special_characters_from_extension(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ReflectionTestUtils.setField(conversationService, "directoryName", tempDir + "/");

        MockMultipartFile groupPicture = new MockMultipartFile("groupPicture", "picture.p$n g", "image/png", "content".getBytes());
        ConversationParticipant participant = new ConversationParticipant();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));

        conversationService.updateGroupDetails(conversationId, userId, null, groupPicture);

        assertTrue(conversation.getGroupPicture().endsWith(".png"));

        verify(conversationRepository).save(conversation);
        verify(messageRepository).findTopByConversationIdOrderBySentAtDesc(conversationId);
        verify(conversationMapper).toConversationResponseDTO(conversation, List.of(), Optional.empty());
    }

    @Test
    void updateGroupDetails_throws_when_file_save_fails() throws IOException {
        conversation.setGroupPicture("uploads/groupAvatars/old.png");

        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ReflectionTestUtils.setField(conversationService, "directoryName", tempDir + "/");

        MultipartFile groupPicture = mock(MultipartFile.class);
        ConversationParticipant participant = new ConversationParticipant();

        when(groupPicture.getOriginalFilename()).thenReturn("picture.png");
        when(groupPicture.getInputStream()).thenThrow(new IOException("read error"));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> conversationService.updateGroupDetails(conversationId, userId, "NewName", groupPicture));

        assertEquals("Failed to save file", exception.getMessage());
        assertEquals("uploads/groupAvatars/old.png", conversation.getGroupPicture());

        verify(conversationRepository, never()).save(any());
        verifyNoInteractions(messageRepository, conversationMapper);
    }

    //Method: isAdmin

    @Test
    void isAdmin_throws_when_participant_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.isAdmin(userId, conversationId));

        assertEquals("Participant not found", exception.getMessage());
    }

    @Test
    void isAdmin_returns_true_when_user_is_admin(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        participant.setAdmin(true);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));

        Boolean result = conversationService.isAdmin(userId, conversationId);

        assertTrue(result);

        verify(conversationParticipantRepository).findByConversationIdAndUserId(conversationId, userId);
    }

    @Test
    void isAdmin_returns_false_when_user_is_not_admin(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        participant.setAdmin(false);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));

        Boolean result = conversationService.isAdmin(userId, conversationId);

        assertFalse(result);

        verify(conversationParticipantRepository).findByConversationIdAndUserId(conversationId, userId);
    }

    //Method: getFriendsNotInGroup

    @Test
    void getFriendsNotInGroup_returns_empty_list_when_no_friends_available(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(friendRequestRepository.findFriendsNotInConversation(userId, conversationId)).thenReturn(List.of());

        List<ParticipantDTO> result = conversationService.getFriendsNotInGroup(userId, conversationId);

        assertTrue(result.isEmpty());

        verify(friendRequestRepository).findFriendsNotInConversation(userId, conversationId);
        verifyNoInteractions(conversationMapper);
    }

    @Test
    void getFriendsNotInGroup_returns_mapped_friends_successfully(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        User third = new User();
        third.setId(3L);

        ParticipantDTO firstResponse = mock(ParticipantDTO.class);
        ParticipantDTO secondResponse = mock(ParticipantDTO.class);

        when(friendRequestRepository.findFriendsNotInConversation(userId, conversationId)).thenReturn(List.of(receiver, third));
        when(conversationMapper.toParticipantDTO(receiver)).thenReturn(firstResponse);
        when(conversationMapper.toParticipantDTO(third)).thenReturn(secondResponse);

        List<ParticipantDTO> result = conversationService.getFriendsNotInGroup(userId, conversationId);

        assertEquals(2, result.size());
        assertSame(firstResponse, result.get(0));
        assertSame(secondResponse, result.get(1));

        verify(friendRequestRepository).findFriendsNotInConversation(userId, conversationId);
        verify(conversationMapper).toParticipantDTO(receiver);
        verify(conversationMapper).toParticipantDTO(third);
    }

    //Method: allowParticipantsInvite

    @Test
    void allowParticipantsInvite_throws_when_participant_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.allowParticipantsInvite(conversationId, userId, true));

        assertEquals("Participant not found", exception.getMessage());

        verifyNoInteractions(conversationRepository);
    }

    @Test
    void allowParticipantsInvite_throws_when_conversation_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> conversationService.allowParticipantsInvite(conversationId, userId, true));

        assertEquals("Conversation not found", exception.getMessage());

        verify(conversationRepository, never()).save(any());
    }

    @Test
    void allowParticipantsInvite_throws_when_user_not_admin(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        participant.setAdmin(false);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));

        ForbiddenException exception = assertThrows(ForbiddenException.class, () -> conversationService.allowParticipantsInvite(conversationId, userId, true));

        assertEquals("You are not an admin", exception.getMessage());

        verify(conversationRepository, never()).save(any());
    }

    @Test
    void allowParticipantsInvite_enables_invites_successfully(){
        conversation.setAllowParticipantsInvite(false);

        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        participant.setAdmin(true);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));

        conversationService.allowParticipantsInvite(conversationId, userId, true);

        assertTrue(conversation.isAllowParticipantsInvite());

        verify(conversationRepository).save(conversation);
    }

    @Test
    void allowParticipantsInvite_disables_invites_successfully(){
        conversation.setAllowParticipantsInvite(true);

        Long userId = user.getId();
        Long conversationId = conversation.getId();

        ConversationParticipant participant = new ConversationParticipant();
        participant.setAdmin(true);

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));

        conversationService.allowParticipantsInvite(conversationId, userId, false);

        assertFalse(conversation.isAllowParticipantsInvite());

        verify(conversationRepository).save(conversation);
    }
}