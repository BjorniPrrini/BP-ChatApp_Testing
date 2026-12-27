package com.chatappbackend.backend.service.conversation;

import com.chatappbackend.backend.dto.conversation.ConversationRequestDTO;
import com.chatappbackend.backend.dto.conversation.ConversationResponseDTO;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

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
}