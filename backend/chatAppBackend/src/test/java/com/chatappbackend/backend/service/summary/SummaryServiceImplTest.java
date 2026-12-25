package com.chatappbackend.backend.service.summary;

import com.chatappbackend.backend.dto.summary.SummaryResponseDTO;
import com.chatappbackend.backend.entity.*;
import com.chatappbackend.backend.exception.*;
import com.chatappbackend.backend.mapper.SummaryMapper;
import com.chatappbackend.backend.repository.*;
import com.chatappbackend.backend.service.lock.LockService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.Duration;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class SummaryServiceImplTest {
    @Mock
    private ConversationSummaryRepository conversationSummaryRepository;
    @Mock
    private MessageRepository messageRepository;
    @Mock
    private SummaryMapper summaryMapper;
    @Mock
    private UserSummaryQuotaRepository userSummaryQuotaRepository;
    @Mock
    private LockService lockService;
    @Mock
    private ConversationRepository conversationRepository;
    @Mock
    private GeminiSummaryClient geminiSummaryClient;
    @Mock
    private ConversationParticipantRepository conversationParticipantRepository;

    @Captor
    private ArgumentCaptor<ConversationSummary> summaryCaptor;
    @Captor
    private ArgumentCaptor<String> acquireTokenCaptor;
    @Captor
    private ArgumentCaptor<String> releaseTokenCaptor;

    private SummaryServiceImpl summaryService;
    User user;
    ConversationParticipant participant;
    ConversationSummary conversationSummary;
    UserSummaryQuota quota;
    Conversation conversation;
    List<Message> messages;
    String transcript;
    SummaryResponseDTO responseDTO;
    Duration lockDuration;

    @BeforeEach
    void setUp(){
        summaryService = new SummaryServiceImpl(conversationSummaryRepository, messageRepository, summaryMapper, userSummaryQuotaRepository, lockService, conversationRepository, geminiSummaryClient, conversationParticipantRepository);

        user = new User();
        user.setId(1L);
        user.setName("UserName");
        user.setSurname("UserSurname");

        participant = mock(ConversationParticipant.class);

        conversationSummary = new ConversationSummary();
        conversationSummary.setConversationId(10L);
        conversationSummary.setSummary("Old summary");
        conversationSummary.setLastMessageId(5L);

        quota = new UserSummaryQuota();
        quota.setLastResetDate(LocalDate.now());

        conversation = new Conversation();
        conversation.setIsGroup(false);

        messages = new ArrayList<>(List.of(createMessage(7L, "new message"), createMessage(6L, "old message")));
        transcript = "UserName UserSurname: old message\nUserName UserSurname: new message\n";

        responseDTO = mock(SummaryResponseDTO.class);
        lockDuration = Duration.ofMinutes(2);
    }

    //Method: getSummary

    @Test
    void getSummary_throws_when_user_not_participant(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.empty());

        ForbiddenException exception = assertThrows(ForbiddenException.class, () -> summaryService.getSummary(userId, conversationId));

        assertEquals("User does not belong in this conversation", exception.getMessage());

        verifyNoInteractions(userSummaryQuotaRepository, lockService, conversationRepository, messageRepository, geminiSummaryClient, conversationSummaryRepository, summaryMapper);
    }

    @Test
    void getSummary_throws_when_quota_not_found_after_registration(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.empty()).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> summaryService.getSummary(userId, conversationId));

        assertEquals("Quota not found", exception.getMessage());

        verify(userSummaryQuotaRepository).insertQuotaIfAbsent(userId, LocalDate.now());
        verify(userSummaryQuotaRepository, never()).findRemainingQuota(userId);
        verifyNoInteractions(lockService, conversationRepository, messageRepository, geminiSummaryClient, summaryMapper);
    }

    @Test
    void getSummary_registers_quota_successfully_when_user_has_none(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.of(conversationSummary));
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.empty()).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5);
        when(messageRepository.countMessagesAfter(conversationId, 5L)).thenReturn(9L);
        when(summaryMapper.toSummaryResponseDTO(conversationId, "Old summary", 5)).thenReturn(responseDTO);

        SummaryResponseDTO result = summaryService.getSummary(userId, conversationId);

        assertSame(responseDTO, result);

        verify(userSummaryQuotaRepository).insertQuotaIfAbsent(userId, LocalDate.now());
        verifyNoInteractions(lockService, geminiSummaryClient);
    }

    @Test
    void getSummary_resets_quota_successfully_when_last_reset_before_today(){
        quota.setLastResetDate(LocalDate.now().minusDays(1));

        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.of(conversationSummary));
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5);
        when(messageRepository.countMessagesAfter(conversationId, 5L)).thenReturn(9L);
        when(summaryMapper.toSummaryResponseDTO(conversationId, "Old summary", 5)).thenReturn(responseDTO);

        SummaryResponseDTO result = summaryService.getSummary(userId, conversationId);

        assertSame(responseDTO, result);

        verify(userSummaryQuotaRepository).resetQuotaLimit(userId, LocalDate.now());
        verifyNoInteractions(lockService, geminiSummaryClient);
    }

    @Test
    void getSummary_throws_when_no_quota_and_no_cached_summary(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.empty());
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(0);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> summaryService.getSummary(userId, conversationId));

        assertEquals("No quota left for today", exception.getMessage());

        verifyNoInteractions(lockService, conversationRepository, messageRepository, geminiSummaryClient, summaryMapper);
    }

    @Test
    void getSummary_returns_cached_successfully_when_no_quota_left(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.of(conversationSummary));
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(0);
        when(summaryMapper.toSummaryResponseDTO(conversationId, "Old summary", 0)).thenReturn(responseDTO);

        SummaryResponseDTO result = summaryService.getSummary(userId, conversationId);

        assertSame(responseDTO, result);

        verifyNoInteractions(lockService, messageRepository, geminiSummaryClient);
    }

    @Test
    void getSummary_returns_cached_successfully_when_9_new_messages(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.of(conversationSummary));
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5);
        when(messageRepository.countMessagesAfter(conversationId, 5L)).thenReturn(9L);
        when(summaryMapper.toSummaryResponseDTO(conversationId, "Old summary", 5)).thenReturn(responseDTO);

        SummaryResponseDTO result = summaryService.getSummary(userId, conversationId);

        assertSame(responseDTO, result);

        verify(userSummaryQuotaRepository, never()).resetQuotaLimit(userId, LocalDate.now());
        verifyNoInteractions(lockService, geminiSummaryClient);
    }

    @Test
    void getSummary_summarizes_successfully_when_10_new_messages(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.of(conversationSummary));
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5).thenReturn(4);
        when(messageRepository.countMessagesAfter(conversationId, 5L)).thenReturn(10L);
        when(lockService.tryAcquire(eq(conversationId), anyString(), eq(lockDuration))).thenReturn(true);
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(messageRepository.findByConversationIdOrderByIdDesc(conversationId, PageRequest.of(0, 50))).thenReturn(messages);
        when(userSummaryQuotaRepository.subtractOneQuota(userId)).thenReturn(1);
        when(geminiSummaryClient.generateSummary(transcript)).thenReturn("New summary");
        when(summaryMapper.toSummaryResponseDTO(conversationId, "New summary", 4)).thenReturn(responseDTO);

        SummaryResponseDTO result = summaryService.getSummary(userId, conversationId);

        assertSame(responseDTO, result);

        verify(conversationSummaryRepository).save(any(ConversationSummary.class));
        verify(userSummaryQuotaRepository, never()).addOneQuota(userId);
        verify(lockService).release(eq(conversationId), anyString());
    }

    @Test
    void getSummary_summarizes_successfully_when_last_message_id_null(){
        conversationSummary.setLastMessageId(null);

        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.of(conversationSummary));
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5).thenReturn(4);
        when(lockService.tryAcquire(eq(conversationId), anyString(), eq(lockDuration))).thenReturn(true);
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(messageRepository.findByConversationIdOrderByIdDesc(conversationId, PageRequest.of(0, 50))).thenReturn(messages);
        when(userSummaryQuotaRepository.subtractOneQuota(userId)).thenReturn(1);
        when(geminiSummaryClient.generateSummary(transcript)).thenReturn("New summary");
        when(summaryMapper.toSummaryResponseDTO(conversationId, "New summary", 4)).thenReturn(responseDTO);

        SummaryResponseDTO result = summaryService.getSummary(userId, conversationId);

        assertSame(responseDTO, result);

        verify(messageRepository, never()).countMessagesAfter(anyLong(), anyLong());
        verify(conversationSummaryRepository).save(any(ConversationSummary.class));
        verify(lockService).release(eq(conversationId), anyString());
    }

    @Test
    void getSummary_throws_when_lock_not_acquired(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.empty());
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5);
        when(lockService.tryAcquire(eq(conversationId), anyString(), eq(lockDuration))).thenReturn(false);

        SummaryInProgressException exception = assertThrows(SummaryInProgressException.class, () -> summaryService.getSummary(userId, conversationId));

        assertEquals("Summary is in progress", exception.getMessage());

        verify(lockService, never()).release(eq(conversationId), anyString());
        verifyNoInteractions(conversationRepository, messageRepository, geminiSummaryClient, summaryMapper);
    }

    @Test
    void getSummary_throws_when_conversation_not_found(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.empty());
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5);
        when(lockService.tryAcquire(eq(conversationId), anyString(), eq(lockDuration))).thenReturn(true);
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> summaryService.getSummary(userId, conversationId));

        assertEquals("Conversation not found", exception.getMessage());

        verify(lockService).release(eq(conversationId), anyString());
        verify(userSummaryQuotaRepository, never()).subtractOneQuota(userId);
        verify(userSummaryQuotaRepository, never()).addOneQuota(userId);
        verifyNoInteractions(messageRepository, geminiSummaryClient, summaryMapper);
    }

    @Test
    void getSummary_throws_when_no_messages(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.empty());
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5);
        when(lockService.tryAcquire(eq(conversationId), anyString(), eq(lockDuration))).thenReturn(true);
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(messageRepository.findByConversationIdOrderByIdDesc(conversationId, PageRequest.of(0, 50))).thenReturn(new ArrayList<>());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> summaryService.getSummary(userId, conversationId));

        assertEquals("No messages in conversation", exception.getMessage());

        verify(lockService).release(eq(conversationId), anyString());
        verify(userSummaryQuotaRepository, never()).subtractOneQuota(userId);
        verify(userSummaryQuotaRepository, never()).addOneQuota(userId);
        verifyNoInteractions(geminiSummaryClient, summaryMapper);
    }

    @Test
    void getSummary_throws_when_quota_cannot_be_reserved(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.empty());
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5);
        when(lockService.tryAcquire(eq(conversationId), anyString(), eq(lockDuration))).thenReturn(true);
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(messageRepository.findByConversationIdOrderByIdDesc(conversationId, PageRequest.of(0, 50))).thenReturn(messages);
        when(userSummaryQuotaRepository.subtractOneQuota(userId)).thenReturn(0);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> summaryService.getSummary(userId, conversationId));

        assertEquals("No more quotas left", exception.getMessage());

        verify(lockService).release(eq(conversationId), anyString());
        verify(userSummaryQuotaRepository, never()).addOneQuota(userId);
        verifyNoInteractions(geminiSummaryClient, summaryMapper);
    }

    @Test
    void getSummary_throws_when_gemini_fails(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();
        SummaryGenerationException failure = new SummaryGenerationException("Failed to call Gemini", new RuntimeException());

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.empty());
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5);
        when(lockService.tryAcquire(eq(conversationId), anyString(), eq(lockDuration))).thenReturn(true);
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(messageRepository.findByConversationIdOrderByIdDesc(conversationId, PageRequest.of(0, 50))).thenReturn(messages);
        when(userSummaryQuotaRepository.subtractOneQuota(userId)).thenReturn(1);
        when(geminiSummaryClient.generateSummary(transcript)).thenThrow(failure);

        SummaryGenerationException exception = assertThrows(SummaryGenerationException.class, () -> summaryService.getSummary(userId, conversationId));

        assertSame(failure, exception);

        verify(userSummaryQuotaRepository).addOneQuota(userId);
        verify(conversationSummaryRepository, never()).save(any(ConversationSummary.class));
        verify(lockService).release(eq(conversationId), anyString());
    }

    @Test
    void getSummary_throws_when_save_fails_unexpectedly(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();
        RuntimeException failure = new RuntimeException("DB down");

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.empty());
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5);
        when(lockService.tryAcquire(eq(conversationId), anyString(), eq(lockDuration))).thenReturn(true);
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(messageRepository.findByConversationIdOrderByIdDesc(conversationId, PageRequest.of(0, 50))).thenReturn(messages);
        when(userSummaryQuotaRepository.subtractOneQuota(userId)).thenReturn(1);
        when(geminiSummaryClient.generateSummary(transcript)).thenReturn("New summary");
        when(conversationSummaryRepository.save(any(ConversationSummary.class))).thenThrow(failure);

        SummaryGenerationException exception = assertThrows(SummaryGenerationException.class, () -> summaryService.getSummary(userId, conversationId));

        assertEquals("Couldn't create summary", exception.getMessage());
        assertSame(failure, exception.getCause());

        verify(userSummaryQuotaRepository).addOneQuota(userId);
        verify(lockService).release(eq(conversationId), anyString());
        verifyNoInteractions(summaryMapper);
    }

    @Test
    void getSummary_releases_lock_when_quota_refund_fails(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();
        RuntimeException refundFailure = new RuntimeException("Refund failed");

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.empty());
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5);
        when(lockService.tryAcquire(eq(conversationId), anyString(), eq(lockDuration))).thenReturn(true);
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(messageRepository.findByConversationIdOrderByIdDesc(conversationId, PageRequest.of(0, 50))).thenReturn(messages);
        when(userSummaryQuotaRepository.subtractOneQuota(userId)).thenReturn(1);
        when(geminiSummaryClient.generateSummary(transcript)).thenThrow(new SummaryGenerationException("Failed to call Gemini", new RuntimeException()));
        doThrow(refundFailure).when(userSummaryQuotaRepository).addOneQuota(userId);

        RuntimeException exception = assertThrows(RuntimeException.class, () -> summaryService.getSummary(userId, conversationId));

        assertSame(refundFailure, exception);

        verify(lockService).release(eq(conversationId), anyString());
    }

    @Test
    void getSummary_summarizes_successfully_when_no_cached_summary(){
        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.empty());
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5).thenReturn(4);
        when(lockService.tryAcquire(eq(conversationId), anyString(), eq(lockDuration))).thenReturn(true);
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(messageRepository.findByConversationIdOrderByIdDesc(conversationId, PageRequest.of(0, 50))).thenReturn(messages);
        when(userSummaryQuotaRepository.subtractOneQuota(userId)).thenReturn(1);
        when(geminiSummaryClient.generateSummary(transcript)).thenReturn("New summary");
        when(summaryMapper.toSummaryResponseDTO(conversationId, "New summary", 4)).thenReturn(responseDTO);

        SummaryResponseDTO result = summaryService.getSummary(userId, conversationId);

        assertSame(responseDTO, result);

        verify(conversationSummaryRepository).save(summaryCaptor.capture());

        ConversationSummary saved = summaryCaptor.getValue();

        assertEquals(conversationId, saved.getConversationId());
        assertEquals("New summary", saved.getSummary());
        assertEquals(7L, saved.getLastMessageId());

        verify(lockService).tryAcquire(eq(conversationId), acquireTokenCaptor.capture(), eq(lockDuration));
        verify(lockService).release(eq(conversationId), releaseTokenCaptor.capture());

        assertEquals(acquireTokenCaptor.getValue(), releaseTokenCaptor.getValue());
    }

    @Test
    void getSummary_uses_100_messages_successfully_when_group(){
        conversation.setIsGroup(true);

        Long userId = user.getId();
        Long conversationId = conversationSummary.getConversationId();

        when(conversationParticipantRepository.findByConversationIdAndUserId(conversationId, userId)).thenReturn(Optional.of(participant));
        when(conversationSummaryRepository.findById(conversationId)).thenReturn(Optional.empty());
        when(userSummaryQuotaRepository.findById(userId)).thenReturn(Optional.of(quota));
        when(userSummaryQuotaRepository.findRemainingQuota(userId)).thenReturn(5).thenReturn(4);
        when(lockService.tryAcquire(eq(conversationId), anyString(), eq(lockDuration))).thenReturn(true);
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(messageRepository.findByConversationIdOrderByIdDesc(conversationId, PageRequest.of(0, 100))).thenReturn(messages);
        when(userSummaryQuotaRepository.subtractOneQuota(userId)).thenReturn(1);
        when(geminiSummaryClient.generateSummary(transcript)).thenReturn("New summary");
        when(summaryMapper.toSummaryResponseDTO(conversationId, "New summary", 4)).thenReturn(responseDTO);

        SummaryResponseDTO result = summaryService.getSummary(userId, conversationId);

        assertSame(responseDTO, result);

        verify(messageRepository).findByConversationIdOrderByIdDesc(conversationId, PageRequest.of(0, 100));
        verify(lockService).release(eq(conversationId), anyString());
    }

    private Message createMessage(Long id, String text){
        Message message = new Message();

        message.setId(id);
        message.setSender(user);
        message.setMessage(text);

        return message;
    }
}