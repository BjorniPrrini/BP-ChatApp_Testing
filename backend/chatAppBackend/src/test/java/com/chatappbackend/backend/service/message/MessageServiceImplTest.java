package com.chatappbackend.backend.service.message;

import com.chatappbackend.backend.dto.message.MessageEventDTO;
import com.chatappbackend.backend.dto.message.MessagePageDTO;
import com.chatappbackend.backend.dto.message.MessageRequestDTO;
import com.chatappbackend.backend.dto.message.MessageResponseDTO;
import com.chatappbackend.backend.entity.*;
import com.chatappbackend.backend.exception.BadRequestException;
import com.chatappbackend.backend.exception.ForbiddenException;
import com.chatappbackend.backend.exception.ResourceNotFoundException;
import com.chatappbackend.backend.mapper.MessageMapper;
import com.chatappbackend.backend.repository.*;
import com.chatappbackend.backend.service.blocked.BlockedUserService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class MessageServiceImplTest {
    @Mock
    private UserRepository userRepository;
    @Mock
    private ConversationRepository conversationRepository;
    @Mock
    private MessageRepository messageRepository;
    @Mock
    private MessageDeleteRepository messageDeleteRepository;
    @Mock
    private ConversationParticipantRepository conversationParticipantRepository;
    @Mock
    private BlockedUserService blockedUserService;
    @Mock
    private FriendRequestRepository friendRequestRepository;
    @Mock
    private SimpMessagingTemplate messagingTemplate;
    @Mock
    private MessageMapper messageMapper;
    @Mock
    private MessageDeliveryRepository messageDeliveryRepository;
    @Mock
    private MessageReadRepository messageReadRepository;
    @Mock
    private MessageEmbeddingWriter messageEmbeddingWriter;

    private MessageServiceImpl messageService;
    User user;
    User otherUser;
    Conversation conversation;
    ConversationParticipant senderParticipant;
    MessageRequestDTO request;
    User thirdUser;
    User fourthUser;
    Message savedMessage;
    MessageResponseDTO responseDTO;
    Message message;

    @Captor
    private ArgumentCaptor<Message> messageArgumentCaptor;
    @Captor
    private ArgumentCaptor<MessageEventDTO> eventArgumentCaptor;
    @Captor
    private ArgumentCaptor<MessageDelete> messageDeleteArgumentCaptor;
    @Captor
    private ArgumentCaptor<MessageRead> messageReadArgumentCaptor;
    @Captor
    private ArgumentCaptor<MessageDelivery> messageDeliveryArgumentCaptor;

    @BeforeEach
    void setUp(){
        messageService = new MessageServiceImpl(userRepository, conversationRepository, messageRepository, messageDeleteRepository, conversationParticipantRepository, blockedUserService, friendRequestRepository, messagingTemplate, messageMapper, messageDeliveryRepository, messageReadRepository, messageEmbeddingWriter);

        user = new User();
        user.setId(1L);

        otherUser = new User();
        otherUser.setId(2L);

        conversation = new Conversation();
        conversation.setId(10L);
        conversation.setIsGroup(false);

        senderParticipant = new ConversationParticipant();
        senderParticipant.setJoinedAt(LocalDateTime.of(2026, 1, 1, 0, 0));

        request = new MessageRequestDTO();
        request.setConversationId(conversation.getId());
        request.setMessage("new message");

        thirdUser = new User();
        thirdUser.setId(3L);

        fourthUser = new User();
        fourthUser.setId(4L);

        savedMessage = new Message();
        savedMessage.setId(100L);

        responseDTO = new MessageResponseDTO();
        responseDTO.setId(savedMessage.getId());

        message = new Message();
        message.setId(50L);
        message.setConversation(conversation);
        message.setSender(user);
        message.setSentAt(LocalDateTime.now());
    }

    //Method: sendMessage

    @Test
    void sendMessage_throws_when_user_not_found(){
        Long userId = user.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.sendMessage(userId, request));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(userId);
        verifyNoInteractions(conversationRepository, messageRepository, messageDeleteRepository, conversationParticipantRepository, blockedUserService, friendRequestRepository, messagingTemplate, messageMapper, messageDeliveryRepository, messageReadRepository, messageEmbeddingWriter);
    }

    @Test
    void sendMessage_throws_when_conversation_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.sendMessage(userId, request));

        assertEquals("Conversation not found", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(conversationRepository).findById(conversationId);
        verifyNoInteractions(conversationParticipantRepository, blockedUserService, friendRequestRepository, messageRepository, messagingTemplate, messageMapper, messageEmbeddingWriter);
    }

    @Test
    void sendMessage_throws_when_sender_participant_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of(otherUser));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.sendMessage(userId, request));

        assertEquals("Participant not found", exception.getMessage());

        verify(conversationParticipantRepository).findByConversationIdAndUserId(conversationId, userId);
        verify(conversationParticipantRepository, never()).restoreForUser(anyLong(), anyLong());
        verifyNoInteractions(blockedUserService, friendRequestRepository, messageRepository, messagingTemplate, messageMapper, messageEmbeddingWriter);
    }

    @Test
    void sendMessage_throws_when_sender_left_conversation(){
        senderParticipant.setLeftAt(LocalDateTime.now());

        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of(otherUser));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));

        ForbiddenException exception = assertThrows(ForbiddenException.class, () -> messageService.sendMessage(userId, request));

        assertEquals("You are not part of this conversation anymore", exception.getMessage());

        verify(conversationParticipantRepository, never()).restoreForUser(anyLong(), anyLong());
        verifyNoInteractions(blockedUserService, friendRequestRepository, messageRepository, messagingTemplate, messageMapper, messageEmbeddingWriter);
    }

    @Test
    void sendMessage_throws_when_no_other_participants(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of());
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.sendMessage(userId, request));

        assertEquals("Participant not found", exception.getMessage());

        verify(conversationParticipantRepository).findOtherParticipants(conversationId, userId);
        verify(conversationParticipantRepository, never()).restoreForUser(anyLong(), anyLong());
        verifyNoInteractions(blockedUserService, friendRequestRepository, messageRepository, messagingTemplate, messageMapper, messageEmbeddingWriter);
    }

    @Test
    void sendMessage_throws_when_users_are_blocked(){
        Long userId = user.getId();
        Long otherUserId = otherUser.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of(otherUser));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));
        when(blockedUserService.isBlocked(userId, otherUserId)).thenReturn(true);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> messageService.sendMessage(userId, request));

        assertEquals("Cannot send message to this user", exception.getMessage());

        verify(blockedUserService).isBlocked(userId, otherUserId);
        verify(conversationParticipantRepository, never()).restoreForUser(anyLong(), anyLong());
        verifyNoInteractions(friendRequestRepository, messageRepository, messagingTemplate, messageMapper, messageEmbeddingWriter);
    }

    @Test
    void sendMessage_throws_when_users_are_not_friends(){
        Long userId = user.getId();
        Long otherUserId = otherUser.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of(otherUser));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));
        when(blockedUserService.isBlocked(userId, otherUserId)).thenReturn(false);
        when(friendRequestRepository.areFriends(userId, otherUserId)).thenReturn(false);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> messageService.sendMessage(userId, request));

        assertEquals("You must be friends to message this user", exception.getMessage());

        verify(blockedUserService).isBlocked(userId, otherUserId);
        verify(friendRequestRepository).areFriends(userId, otherUserId);
        verify(conversationParticipantRepository, never()).restoreForUser(anyLong(), anyLong());
        verifyNoInteractions(messageRepository, messagingTemplate, messageMapper, messageEmbeddingWriter);
    }

    @Test
    void sendMessage_throws_when_reply_message_not_found(){
        request.setReplyToId(50L);

        Long userId = user.getId();
        Long otherUserId = otherUser.getId();
        Long conversationId = conversation.getId();
        Long replyToId = request.getReplyToId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of(otherUser));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));
        when(blockedUserService.isBlocked(userId, otherUserId)).thenReturn(false);
        when(friendRequestRepository.areFriends(userId, otherUserId)).thenReturn(true);
        when(messageRepository.findById(replyToId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.sendMessage(userId, request));

        assertEquals("Message not found", exception.getMessage());

        verify(conversationParticipantRepository).restoreForUser(conversationId, otherUserId);
        verify(messageRepository).findById(replyToId);
        verify(messageRepository, never()).save(any(Message.class));
        verifyNoInteractions(messagingTemplate, messageMapper, messageEmbeddingWriter);
    }

    @Test
    void sendMessage_throws_when_reply_belongs_to_another_conversation(){
        request.setReplyToId(50L);

        Conversation otherConversation = new Conversation();
        otherConversation.setId(11L);

        Message replyTo = new Message();
        replyTo.setConversation(otherConversation);

        Long userId = user.getId();
        Long otherUserId = otherUser.getId();
        Long conversationId = conversation.getId();
        Long replyToId = request.getReplyToId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of(otherUser));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));
        when(blockedUserService.isBlocked(userId, otherUserId)).thenReturn(false);
        when(friendRequestRepository.areFriends(userId, otherUserId)).thenReturn(true);
        when(messageRepository.findById(replyToId)).thenReturn(Optional.of(replyTo));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> messageService.sendMessage(userId, request));

        assertEquals("Reply message does not belong to this conversation", exception.getMessage());

        verify(conversationParticipantRepository).restoreForUser(conversationId, otherUserId);
        verify(messageRepository).findById(replyToId);
        verify(messageRepository, never()).save(any(Message.class));
        verifyNoInteractions(messagingTemplate, messageMapper, messageEmbeddingWriter);
    }

    @Test
    void sendMessage_sends_direct_message_successfully(){
        Long userId = user.getId();
        Long otherUserId = otherUser.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of(otherUser));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));
        when(blockedUserService.isBlocked(userId, otherUserId)).thenReturn(false);
        when(friendRequestRepository.areFriends(userId, otherUserId)).thenReturn(true);
        when(messageRepository.save(any(Message.class))).thenReturn(savedMessage);
        when(messageMapper.toMessageResponseDTO(savedMessage)).thenReturn(responseDTO);

        MessageResponseDTO response = messageService.sendMessage(userId, request);

        verify(messageRepository).save(messageArgumentCaptor.capture());

        Message result = messageArgumentCaptor.getValue();

        assertSame(responseDTO, response);
        assertEquals(request.getMessage(), result.getMessage());
        assertSame(user, result.getSender());
        assertSame(conversation, result.getConversation());
        assertEquals("sent", result.getStatus());
        assertNotNull(result.getSentAt());
        assertNull(result.getReplyTo());

        verify(messagingTemplate).convertAndSend(eq("/topic/conversation." + conversationId), eventArgumentCaptor.capture());

        MessageEventDTO event = eventArgumentCaptor.getValue();

        assertEquals("NEW", event.getType());
        assertEquals(conversationId, event.getConversationId());
        assertEquals(responseDTO.getId(), event.getMessageId());
        assertSame(responseDTO, event.getMessage());

        verify(messagingTemplate).convertAndSend(eq("/queue/user." + otherUserId), any(MessageEventDTO.class));
        verify(blockedUserService).isBlocked(userId, otherUserId);
        verify(friendRequestRepository).areFriends(userId, otherUserId);
        verify(conversationParticipantRepository).restoreForUser(conversationId, otherUserId);
        verify(messageRepository, never()).findById(anyLong());
        verify(messageEmbeddingWriter).embedMessage(savedMessage.getId());
    }

    @Test
    void sendMessage_sends_direct_reply_successfully(){
        request.setReplyToId(50L);

        Message replyTo = new Message();
        replyTo.setConversation(conversation);

        Long userId = user.getId();
        Long otherUserId = otherUser.getId();
        Long conversationId = conversation.getId();
        Long replyToId = request.getReplyToId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of(otherUser));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));
        when(blockedUserService.isBlocked(userId, otherUserId)).thenReturn(false);
        when(friendRequestRepository.areFriends(userId, otherUserId)).thenReturn(true);
        when(messageRepository.findById(replyToId)).thenReturn(Optional.of(replyTo));
        when(messageRepository.save(any(Message.class))).thenReturn(savedMessage);
        when(messageMapper.toMessageResponseDTO(savedMessage)).thenReturn(responseDTO);

        MessageResponseDTO response = messageService.sendMessage(userId, request);

        verify(messageRepository).save(messageArgumentCaptor.capture());

        Message result = messageArgumentCaptor.getValue();

        assertSame(responseDTO, response);
        assertSame(replyTo, result.getReplyTo());

        verify(messageRepository).findById(replyToId);
        verify(conversationParticipantRepository).restoreForUser(conversationId, otherUserId);
        verify(messagingTemplate).convertAndSend(eq("/topic/conversation." + conversationId), any(MessageEventDTO.class));
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + otherUserId), any(MessageEventDTO.class));
        verify(messageEmbeddingWriter).embedMessage(savedMessage.getId());
    }

    @Test
    void sendMessage_sends_group_message_successfully(){
        conversation.setIsGroup(true);

        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of(otherUser, thirdUser, fourthUser));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));
        when(messageRepository.save(any(Message.class))).thenReturn(savedMessage);
        when(messageMapper.toMessageResponseDTO(savedMessage)).thenReturn(responseDTO);

        MessageResponseDTO response = messageService.sendMessage(userId, request);

        assertSame(responseDTO, response);

        verify(conversationParticipantRepository).restoreForUser(conversationId, otherUser.getId());
        verify(conversationParticipantRepository).restoreForUser(conversationId, thirdUser.getId());
        verify(conversationParticipantRepository).restoreForUser(conversationId, fourthUser.getId());
        verify(messagingTemplate).convertAndSend(eq("/topic/conversation." + conversationId), any(MessageEventDTO.class));
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + otherUser.getId()), any(MessageEventDTO.class));
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + thirdUser.getId()), any(MessageEventDTO.class));
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + fourthUser.getId()), any(MessageEventDTO.class));
        verify(messageEmbeddingWriter).embedMessage(savedMessage.getId());
        verifyNoInteractions(blockedUserService, friendRequestRepository);
    }

    @Test
    void sendMessage_sends_group_reply_successfully(){
        conversation.setIsGroup(true);
        request.setReplyToId(50L);

        Message replyTo = new Message();
        replyTo.setConversation(conversation);

        Long userId = user.getId();
        Long conversationId = conversation.getId();
        Long replyToId = request.getReplyToId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(conversationParticipantRepository.findOtherParticipants(conversationId, userId)).thenReturn(List.of(otherUser));
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));
        when(messageRepository.findById(replyToId)).thenReturn(Optional.of(replyTo));
        when(messageRepository.save(any(Message.class))).thenReturn(savedMessage);
        when(messageMapper.toMessageResponseDTO(savedMessage)).thenReturn(responseDTO);

        MessageResponseDTO response = messageService.sendMessage(userId, request);

        verify(messageRepository).save(messageArgumentCaptor.capture());

        Message result = messageArgumentCaptor.getValue();

        assertSame(responseDTO, response);
        assertSame(replyTo, result.getReplyTo());

        verify(messageRepository).findById(replyToId);
        verify(conversationParticipantRepository).restoreForUser(conversationId, otherUser.getId());
        verify(messagingTemplate).convertAndSend(eq("/topic/conversation." + conversationId), any(MessageEventDTO.class));
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + otherUser.getId()), any(MessageEventDTO.class));
        verify(messageEmbeddingWriter).embedMessage(savedMessage.getId());
        verifyNoInteractions(blockedUserService, friendRequestRepository);
    }

    //Method: getMessages

    @Test
    void getMessages_throws_when_user_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();
        LocalDateTime before = LocalDateTime.of(2026, 6, 1, 0, 0);

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.getMessages(userId, conversationId, before));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(userId);
        verifyNoInteractions(messageRepository, conversationParticipantRepository, messageMapper);
    }

    @Test
    void getMessages_throws_when_participant_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();
        LocalDateTime before = LocalDateTime.of(2026, 6, 1, 0, 0);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findUnreadMessageIds(conversationId, userId)).thenReturn(List.of());
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.getMessages(userId, conversationId, before));

        assertEquals("Participant not found", exception.getMessage());

        verify(conversationParticipantRepository).findByConversationIdAndUserId(conversationId, userId);
        verify(messageRepository, never()).findMessages(anyLong(), anyLong(), any(), any(), any());
        verifyNoInteractions(messageMapper);
    }

    @Test
    void getMessages_returns_reversed_messages_when_clearedAt_is_null(){
        Message secondMessage = new Message();
        secondMessage.setId(101L);

        MessageResponseDTO secondResponseDTO = new MessageResponseDTO();
        secondResponseDTO.setId(secondMessage.getId());

        Long userId = user.getId();
        Long conversationId = conversation.getId();
        LocalDateTime before = LocalDateTime.of(2026, 6, 1, 0, 0);
        LocalDateTime joinedAt = senderParticipant.getJoinedAt();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findUnreadMessageIds(conversationId, userId)).thenReturn(List.of());
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));
        when(messageRepository.findMessages(userId, conversationId, before, PageRequest.of(0, 50), joinedAt)).thenReturn(List.of(savedMessage, secondMessage));
        when(messageMapper.toMessageResponseDTO(savedMessage)).thenReturn(responseDTO);
        when(messageMapper.toMessageResponseDTO(secondMessage)).thenReturn(secondResponseDTO);

        MessagePageDTO response = messageService.getMessages(userId, conversationId, before);

        assertEquals(List.of(secondResponseDTO, responseDTO), response.getMessages());
        assertFalse(response.isHasMore());

        verify(messageRepository).findMessages(userId, conversationId, before, PageRequest.of(0, 50), joinedAt);
        verify(messageMapper).toMessageResponseDTO(savedMessage);
        verify(messageMapper).toMessageResponseDTO(secondMessage);
    }

    @Test
    void getMessages_uses_clearedAt_when_it_is_after_joinedAt(){
        senderParticipant.setClearedAt(LocalDateTime.of(2026, 3, 1, 0, 0));

        Long userId = user.getId();
        Long conversationId = conversation.getId();
        LocalDateTime before = LocalDateTime.of(2026, 6, 1, 0, 0);
        LocalDateTime clearedAt = senderParticipant.getClearedAt();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findUnreadMessageIds(conversationId, userId)).thenReturn(List.of());
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));
        when(messageRepository.findMessages(userId, conversationId, before, PageRequest.of(0, 50), clearedAt)).thenReturn(List.of());

        MessagePageDTO response = messageService.getMessages(userId, conversationId, before);

        assertTrue(response.getMessages().isEmpty());
        assertFalse(response.isHasMore());

        verify(messageRepository).findMessages(userId, conversationId, before, PageRequest.of(0, 50), clearedAt);
        verifyNoInteractions(messageMapper);
    }

    @Test
    void getMessages_uses_joinedAt_when_clearedAt_is_before_it(){
        senderParticipant.setClearedAt(LocalDateTime.of(2025, 3, 1, 0, 0));

        Long userId = user.getId();
        Long conversationId = conversation.getId();
        LocalDateTime before = LocalDateTime.of(2026, 6, 1, 0, 0);
        LocalDateTime joinedAt = senderParticipant.getJoinedAt();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findUnreadMessageIds(conversationId, userId)).thenReturn(List.of());
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));
        when(messageRepository.findMessages(userId, conversationId, before, PageRequest.of(0, 50), joinedAt)).thenReturn(List.of());

        MessagePageDTO response = messageService.getMessages(userId, conversationId, before);

        assertTrue(response.getMessages().isEmpty());
        assertFalse(response.isHasMore());

        verify(messageRepository).findMessages(userId, conversationId, before, PageRequest.of(0, 50), joinedAt);
        verifyNoInteractions(messageMapper);
    }

    @Test
    void getMessages_has_more_when_page_is_full(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();
        LocalDateTime before = LocalDateTime.of(2026, 6, 1, 0, 0);
        LocalDateTime joinedAt = senderParticipant.getJoinedAt();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findUnreadMessageIds(conversationId, userId)).thenReturn(List.of());
        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(senderParticipant));
        when(messageRepository.findMessages(userId, conversationId, before, PageRequest.of(0, 50), joinedAt)).thenReturn(Collections.nCopies(50, savedMessage));
        when(messageMapper.toMessageResponseDTO(savedMessage)).thenReturn(responseDTO);

        MessagePageDTO response = messageService.getMessages(userId, conversationId, before);

        assertEquals(50, response.getMessages().size());
        assertTrue(response.isHasMore());

        verify(messageRepository).findMessages(userId, conversationId, before, PageRequest.of(0, 50), joinedAt);
        verify(messageMapper, times(50)).toMessageResponseDTO(savedMessage);
    }

    //Method: deleteMessageForMe

    @Test
    void deleteMessageForMe_throws_when_message_not_found(){
        Long userId = user.getId();
        Long messageId = message.getId();

        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.deleteMessageForMe(userId, messageId));

        assertEquals("Message not found", exception.getMessage());

        verify(messageRepository).findById(messageId);
        verifyNoInteractions(userRepository, messageDeleteRepository, conversationParticipantRepository);
    }

    @Test
    void deleteMessageForMe_throws_when_user_not_found(){
        Long userId = user.getId();
        Long messageId = message.getId();

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.deleteMessageForMe(userId, messageId));

        assertEquals("User not found", exception.getMessage());

        verify(messageRepository).findById(messageId);
        verify(userRepository).findById(userId);
        verify(messageRepository, never()).delete(any(Message.class));
        verifyNoInteractions(messageDeleteRepository, conversationParticipantRepository);
    }

    @Test
    void deleteMessageForMe_keeps_message_when_not_all_participants_deleted_it(){
        Long userId = user.getId();
        Long messageId = message.getId();
        Long conversationId = conversation.getId();

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageDeleteRepository.countByMessage(message)).thenReturn(1L);
        when(conversationParticipantRepository.countByConversationId(conversationId)).thenReturn(2L);

        messageService.deleteMessageForMe(userId, messageId);

        verify(messageDeleteRepository).save(messageDeleteArgumentCaptor.capture());

        MessageDelete result = messageDeleteArgumentCaptor.getValue();

        assertSame(message, result.getMessage());
        assertSame(user, result.getUser());
        assertNotNull(result.getDeletedAt());

        verify(messageDeleteRepository).countByMessage(message);
        verify(conversationParticipantRepository).countByConversationId(conversationId);
        verify(messageRepository, never()).delete(any(Message.class));
    }

    @Test
    void deleteMessageForMe_deletes_message_when_all_participants_deleted_it(){
        Long userId = user.getId();
        Long messageId = message.getId();
        Long conversationId = conversation.getId();

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageDeleteRepository.countByMessage(message)).thenReturn(2L);
        when(conversationParticipantRepository.countByConversationId(conversationId)).thenReturn(2L);

        messageService.deleteMessageForMe(userId, messageId);

        verify(messageDeleteRepository).save(any(MessageDelete.class));
        verify(messageDeleteRepository).countByMessage(message);
        verify(conversationParticipantRepository).countByConversationId(conversationId);
        verify(messageRepository).delete(message);
    }

    //Method: deleteMessageForEveryone

    @Test
    void deleteMessageForEveryone_throws_when_message_not_found(){
        Long userId = user.getId();
        Long messageId = message.getId();

        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.deleteMessageForEveryone(userId, messageId));

        assertEquals("Message not found", exception.getMessage());

        verify(messageRepository).findById(messageId);
        verify(messageRepository, never()).delete(any(Message.class));
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void deleteMessageForEveryone_throws_when_user_is_not_sender(){
        Long userId = otherUser.getId();
        Long messageId = message.getId();

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));

        ForbiddenException exception = assertThrows(ForbiddenException.class, () -> messageService.deleteMessageForEveryone(userId, messageId));

        assertEquals("You can only delete your own message", exception.getMessage());

        verify(messageRepository).findById(messageId);
        verify(messageRepository, never()).delete(any(Message.class));
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void deleteMessageForEveryone_throws_when_time_limit_passed(){
        message.setSentAt(LocalDateTime.now().minusMinutes(2));

        Long userId = user.getId();
        Long messageId = message.getId();

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> messageService.deleteMessageForEveryone(userId, messageId));

        assertEquals("You can't delete a message after 1 minutes", exception.getMessage());

        verify(messageRepository).findById(messageId);
        verify(messageRepository, never()).delete(any(Message.class));
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void deleteMessageForEveryone_deletes_message_successfully(){
        Long userId = user.getId();
        Long messageId = message.getId();
        Long conversationId = conversation.getId();

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));

        messageService.deleteMessageForEveryone(userId, messageId);

        verify(messagingTemplate).convertAndSend(eq("/topic/conversation." + conversationId), eventArgumentCaptor.capture());

        MessageEventDTO event = eventArgumentCaptor.getValue();

        assertEquals("DELETE", event.getType());
        assertEquals(conversationId, event.getConversationId());
        assertEquals(messageId, event.getMessageId());
        assertNull(event.getMessage());

        verify(messageRepository).findById(messageId);
        verify(messageRepository).delete(message);
    }

    //Method: editMessage

    @Test
    void editMessage_throws_when_message_not_found(){
        Long userId = user.getId();
        Long messageId = message.getId();

        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.editMessage(userId, messageId, "edited message"));

        assertEquals("Message not found", exception.getMessage());

        verify(messageRepository).findById(messageId);
        verify(messageRepository, never()).save(any(Message.class));
        verifyNoInteractions(messageMapper, messagingTemplate);
    }

    @Test
    void editMessage_throws_when_user_is_not_sender(){
        Long userId = otherUser.getId();
        Long messageId = message.getId();

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));

        ForbiddenException exception = assertThrows(ForbiddenException.class, () -> messageService.editMessage(userId, messageId, "edited message"));

        assertEquals("You are not this message sender", exception.getMessage());

        verify(messageRepository).findById(messageId);
        verify(messageRepository, never()).save(any(Message.class));
        verifyNoInteractions(messageMapper, messagingTemplate);
    }

    @Test
    void editMessage_throws_when_time_limit_passed(){
        message.setSentAt(LocalDateTime.now().minusMinutes(16));

        Long userId = user.getId();
        Long messageId = message.getId();

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> messageService.editMessage(userId, messageId, "edited message"));

        assertEquals("You can't edit a message after 15 minutes", exception.getMessage());

        verify(messageRepository).findById(messageId);
        verify(messageRepository, never()).save(any(Message.class));
        verifyNoInteractions(messageMapper, messagingTemplate);
    }

    @Test
    void editMessage_edits_message_successfully(){
        Long userId = user.getId();
        Long messageId = message.getId();
        Long conversationId = conversation.getId();
        String newMessage = "edited message";

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(messageRepository.save(message)).thenReturn(message);
        when(messageMapper.toMessageResponseDTO(message)).thenReturn(responseDTO);

        MessageResponseDTO response = messageService.editMessage(userId, messageId, newMessage);

        assertSame(responseDTO, response);
        assertEquals(newMessage, message.getMessage());
        assertNotNull(message.getEditedAt());

        verify(messagingTemplate).convertAndSend(eq("/topic/conversation." + conversationId), eventArgumentCaptor.capture());

        MessageEventDTO event = eventArgumentCaptor.getValue();

        assertEquals("EDIT", event.getType());
        assertEquals(conversationId, event.getConversationId());
        assertEquals(messageId, event.getMessageId());
        assertSame(responseDTO, event.getMessage());

        verify(messageRepository).findById(messageId);
        verify(messageRepository).save(message);
        verify(messageMapper).toMessageResponseDTO(message);
    }

    //Method: markConversationAsRead

    @Test
    void markConversationAsRead_throws_when_user_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.markConversationAsRead(userId, conversationId));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(userId);
        verifyNoInteractions(messageRepository, messageReadRepository, conversationParticipantRepository, messagingTemplate);
    }

    @Test
    void markConversationAsRead_does_nothing_when_no_unread_messages(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findUnreadMessageIds(conversationId, userId)).thenReturn(List.of());

        messageService.markConversationAsRead(userId, conversationId);

        verify(messageRepository).findUnreadMessageIds(conversationId, userId);
        verify(messageRepository, never()).findByIdForUpdate(anyLong());
        verifyNoInteractions(messageReadRepository, conversationParticipantRepository, messagingTemplate);
    }

    @Test
    void markConversationAsRead_throws_when_message_not_found(){
        Long userId = user.getId();
        Long conversationId = conversation.getId();
        Long messageId = message.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findUnreadMessageIds(conversationId, userId)).thenReturn(List.of(messageId));
        when(messageRepository.findByIdForUpdate(messageId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.markConversationAsRead(userId, conversationId));

        assertEquals("Message not found", exception.getMessage());

        verify(messageRepository).findByIdForUpdate(messageId);
        verifyNoInteractions(messageReadRepository, conversationParticipantRepository, messagingTemplate);
    }

    @Test
    void markConversationAsRead_throws_when_read_cannot_be_saved(){
        message.setSender(otherUser);

        Long userId = user.getId();
        Long conversationId = conversation.getId();
        Long messageId = message.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findUnreadMessageIds(conversationId, userId)).thenReturn(List.of(messageId));
        when(messageRepository.findByIdForUpdate(messageId)).thenReturn(Optional.of(message));
        when(messageReadRepository.save(any(MessageRead.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> messageService.markConversationAsRead(userId, conversationId));

        assertEquals("Couldn't save message", exception.getMessage());

        verify(messageReadRepository).save(any(MessageRead.class));
        verify(messageReadRepository, never()).countByMessage(any(Message.class));
        verify(messageRepository, never()).save(any(Message.class));
        verifyNoInteractions(conversationParticipantRepository, messagingTemplate);
    }

    @Test
    void markConversationAsRead_keeps_status_when_not_all_participants_read(){
        message.setSender(otherUser);
        message.setStatus("sent");

        Long userId = user.getId();
        Long conversationId = conversation.getId();
        Long messageId = message.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findUnreadMessageIds(conversationId, userId)).thenReturn(List.of(messageId));
        when(messageRepository.findByIdForUpdate(messageId)).thenReturn(Optional.of(message));
        when(conversationParticipantRepository.countActiveOtherParticipants(conversationId, otherUser.getId())).thenReturn(2L);
        when(messageReadRepository.countByMessage(message)).thenReturn(1L);

        messageService.markConversationAsRead(userId, conversationId);

        verify(messageReadRepository).save(messageReadArgumentCaptor.capture());

        MessageRead result = messageReadArgumentCaptor.getValue();

        assertSame(message, result.getMessage());
        assertSame(user, result.getUser());
        assertNotNull(result.getReadAt());
        assertEquals("sent", message.getStatus());

        verify(messageRepository, never()).save(any(Message.class));
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void markConversationAsRead_marks_message_as_read_when_all_participants_read(){
        message.setSender(otherUser);
        message.setStatus("sent");

        Long userId = user.getId();
        Long conversationId = conversation.getId();
        Long messageId = message.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findUnreadMessageIds(conversationId, userId)).thenReturn(List.of(messageId));
        when(messageRepository.findByIdForUpdate(messageId)).thenReturn(Optional.of(message));
        when(conversationParticipantRepository.countActiveOtherParticipants(conversationId, otherUser.getId())).thenReturn(1L);
        when(messageReadRepository.countByMessage(message)).thenReturn(1L);

        messageService.markConversationAsRead(userId, conversationId);

        assertEquals("read", message.getStatus());

        verify(messagingTemplate).convertAndSend(eq("/topic/conversation." + conversationId), eventArgumentCaptor.capture());

        MessageEventDTO event = eventArgumentCaptor.getValue();

        assertEquals("STATUS", event.getType());
        assertEquals("read", event.getStatus());
        assertEquals(List.of(messageId), event.getMessageIds());
        assertEquals(conversationId, event.getConversationId());

        verify(messagingTemplate).convertAndSend("/queue/user." + otherUser.getId(), event);
        verify(messageReadRepository).save(any(MessageRead.class));
        verify(messageRepository).save(message);
    }

    //Method: markMessageAsDelivered

    @Test
    void markMessageAsDelivered_throws_when_user_not_found(){
        Long userId = user.getId();
        Long messageId = message.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.markMessageAsDelivered(userId, messageId));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(userId);
        verifyNoInteractions(messageRepository, messageDeliveryRepository, conversationParticipantRepository, messagingTemplate);
    }

    @Test
    void markMessageAsDelivered_throws_when_message_not_found(){
        Long userId = user.getId();
        Long messageId = message.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findByIdForUpdate(messageId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> messageService.markMessageAsDelivered(userId, messageId));

        assertEquals("Message not found", exception.getMessage());

        verify(messageRepository).findByIdForUpdate(messageId);
        verifyNoInteractions(messageDeliveryRepository, conversationParticipantRepository, messagingTemplate);
    }

    @Test
    void markMessageAsDelivered_throws_when_delivery_cannot_be_saved(){
        message.setSender(otherUser);

        Long userId = user.getId();
        Long messageId = message.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findByIdForUpdate(messageId)).thenReturn(Optional.of(message));
        when(messageDeliveryRepository.save(any(MessageDelivery.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> messageService.markMessageAsDelivered(userId, messageId));

        assertEquals("Couldn't save message", exception.getMessage());

        verify(messageDeliveryRepository).save(any(MessageDelivery.class));
        verify(messageDeliveryRepository, never()).countByMessage(any(Message.class));
        verify(messageRepository, never()).save(any(Message.class));
        verifyNoInteractions(conversationParticipantRepository, messagingTemplate);
    }

    @Test
    void markMessageAsDelivered_keeps_status_when_not_all_participants_received(){
        message.setSender(otherUser);
        message.setStatus("sent");

        Long userId = user.getId();
        Long messageId = message.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findByIdForUpdate(messageId)).thenReturn(Optional.of(message));
        when(conversationParticipantRepository.countActiveOtherParticipants(conversationId, otherUser.getId())).thenReturn(2L);
        when(messageDeliveryRepository.countByMessage(message)).thenReturn(1L);

        messageService.markMessageAsDelivered(userId, messageId);

        verify(messageDeliveryRepository).save(messageDeliveryArgumentCaptor.capture());

        MessageDelivery result = messageDeliveryArgumentCaptor.getValue();

        assertSame(message, result.getMessage());
        assertSame(user, result.getUser());
        assertNotNull(result.getDeliveredAt());
        assertEquals("sent", message.getStatus());

        verify(messageRepository, never()).save(any(Message.class));
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void markMessageAsDelivered_keeps_status_when_message_already_read(){
        message.setSender(otherUser);
        message.setStatus("read");

        Long userId = user.getId();
        Long messageId = message.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findByIdForUpdate(messageId)).thenReturn(Optional.of(message));
        when(conversationParticipantRepository.countActiveOtherParticipants(conversationId, otherUser.getId())).thenReturn(1L);
        when(messageDeliveryRepository.countByMessage(message)).thenReturn(1L);

        messageService.markMessageAsDelivered(userId, messageId);

        assertEquals("read", message.getStatus());

        verify(messageDeliveryRepository).save(any(MessageDelivery.class));
        verify(messageRepository, never()).save(any(Message.class));
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void markMessageAsDelivered_marks_message_as_delivered_successfully(){
        message.setSender(otherUser);
        message.setStatus("sent");

        Long userId = user.getId();
        Long messageId = message.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findByIdForUpdate(messageId)).thenReturn(Optional.of(message));
        when(conversationParticipantRepository.countActiveOtherParticipants(conversationId, otherUser.getId())).thenReturn(1L);
        when(messageDeliveryRepository.countByMessage(message)).thenReturn(1L);

        messageService.markMessageAsDelivered(userId, messageId);

        assertEquals("delivered", message.getStatus());

        verify(messagingTemplate).convertAndSend(eq("/topic/conversation." + conversationId), eventArgumentCaptor.capture());

        MessageEventDTO event = eventArgumentCaptor.getValue();

        assertEquals("STATUS", event.getType());
        assertEquals("delivered", event.getStatus());
        assertEquals(List.of(messageId), event.getMessageIds());
        assertEquals(conversationId, event.getConversationId());

        verify(messagingTemplate).convertAndSend("/queue/user." + otherUser.getId(), event);
        verify(messageRepository).save(message);
    }

    @Test
    void markMessageAsDelivered_marks_message_as_delivered_when_status_is_unknown(){
        message.setSender(otherUser);
        message.setStatus("unknown");

        Long userId = user.getId();
        Long messageId = message.getId();
        Long conversationId = conversation.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findByIdForUpdate(messageId)).thenReturn(Optional.of(message));
        when(conversationParticipantRepository.countActiveOtherParticipants(conversationId, otherUser.getId())).thenReturn(1L);
        when(messageDeliveryRepository.countByMessage(message)).thenReturn(1L);

        messageService.markMessageAsDelivered(userId, messageId);

        assertEquals("delivered", message.getStatus());

        verify(messageRepository).save(message);
        verify(messagingTemplate).convertAndSend(eq("/topic/conversation." + conversationId), any(MessageEventDTO.class));
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + otherUser.getId()), any(MessageEventDTO.class));
    }

    //Method: markAllUndeliveredAsDelivered

    @Test
    void markAllUndeliveredAsDelivered_does_nothing_when_no_undelivered_messages(){
        Long userId = user.getId();

        when(messageRepository.findUndeliveredMessages(userId)).thenReturn(List.of());

        messageService.markAllUndeliveredAsDelivered(userId);

        verify(messageRepository).findUndeliveredMessages(userId);
        verify(messageRepository, never()).findByIdForUpdate(anyLong());
        verifyNoInteractions(userRepository, messageDeliveryRepository, conversationParticipantRepository, messagingTemplate);
    }

    @Test
    void markAllUndeliveredAsDelivered_marks_every_undelivered_message(){
        message.setSender(otherUser);
        message.setStatus("sent");

        Message secondMessage = new Message();
        secondMessage.setId(51L);
        secondMessage.setConversation(conversation);
        secondMessage.setSender(otherUser);
        secondMessage.setStatus("sent");

        UndeliveredMessageProjection projection1 = mock(UndeliveredMessageProjection.class);
        UndeliveredMessageProjection projection2 = mock(UndeliveredMessageProjection.class);

        Long userId = user.getId();
        Long messageId = message.getId();
        Long secondMessageId = secondMessage.getId();
        Long conversationId = conversation.getId();

        when(projection1.getMessageId()).thenReturn(messageId);
        when(projection2.getMessageId()).thenReturn(secondMessageId);
        when(messageRepository.findUndeliveredMessages(userId)).thenReturn(List.of(projection1, projection2));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findByIdForUpdate(messageId)).thenReturn(Optional.of(message));
        when(messageRepository.findByIdForUpdate(secondMessageId)).thenReturn(Optional.of(secondMessage));
        when(conversationParticipantRepository.countActiveOtherParticipants(conversationId, otherUser.getId())).thenReturn(1L);
        when(messageDeliveryRepository.countByMessage(message)).thenReturn(1L);
        when(messageDeliveryRepository.countByMessage(secondMessage)).thenReturn(1L);

        messageService.markAllUndeliveredAsDelivered(userId);

        assertEquals("delivered", message.getStatus());
        assertEquals("delivered", secondMessage.getStatus());

        verify(messageRepository).findUndeliveredMessages(userId);
        verify(userRepository, times(2)).findById(userId);
        verify(messageDeliveryRepository, times(2)).save(any(MessageDelivery.class));
        verify(messageRepository).save(message);
        verify(messageRepository).save(secondMessage);
    }
}