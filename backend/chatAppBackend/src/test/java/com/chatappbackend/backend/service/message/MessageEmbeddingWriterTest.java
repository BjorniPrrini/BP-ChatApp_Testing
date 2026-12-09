package com.chatappbackend.backend.service.message;

import com.chatappbackend.backend.entity.Message;
import com.chatappbackend.backend.entity.MessageEmbedding;
import com.chatappbackend.backend.exception.EmbeddingException;
import com.chatappbackend.backend.exception.ResourceNotFoundException;
import com.chatappbackend.backend.repository.MessageEmbeddingRepository;
import com.chatappbackend.backend.repository.MessageRepository;
import com.chatappbackend.backend.service.embedding.EmbeddingService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class MessageEmbeddingWriterTest {
    @Mock
    private MessageRepository messageRepository;
    @Mock
    private MessageEmbeddingRepository messageEmbeddingRepository;
    @Mock
    private EmbeddingService embeddingService;

    private MessageEmbeddingWriter messageEmbeddingWriter;
    Message message;

    @Captor
    private ArgumentCaptor<MessageEmbedding> messageEmbeddingArgumentCaptor;

    @BeforeEach
    void setUp(){
        messageEmbeddingWriter = new MessageEmbeddingWriter(messageRepository, messageEmbeddingRepository, embeddingService);

        message = new Message();
        message.setId(1L);
        message.setMessage("Message");
    }

    //Method: embedMessage

    @Test
    void embedMessage_does_nothing_when_message_not_found() throws EmbeddingException {
        when(messageRepository.findById(message.getId())).thenReturn(Optional.empty());

        messageEmbeddingWriter.embedMessage(1L);

        verify(messageRepository).findById(1L);
        verify(embeddingService, never()).messageToVector(anyString());
        verify(messageEmbeddingRepository, never()).save(any(MessageEmbedding.class));
    }

    @Test
    void embedMessage_saves_embedding_when_message_found() throws EmbeddingException {
        float[] embedding = {1.0f, 2.0f, 3.0f};

        when(messageRepository.findById(message.getId())).thenReturn(Optional.of(message));
        when(embeddingService.messageToVector(message.getMessage())).thenReturn(embedding);

        messageEmbeddingWriter.embedMessage(message.getId());

        verify(messageEmbeddingRepository).save(messageEmbeddingArgumentCaptor.capture());

        MessageEmbedding result = messageEmbeddingArgumentCaptor.getValue();

        assertSame(message, result.getMessage());
        assertArrayEquals(embedding, result.getEmbedding());

        verify(messageRepository).findById(message.getId());
        verify(embeddingService).messageToVector(message.getMessage());
    }

    @Test
    void embedMessage_does_not_save_when_embedding_fails() throws EmbeddingException {
        when(messageRepository.findById(message.getId())).thenReturn(Optional.of(message));
        when(embeddingService.messageToVector(message.getMessage())).thenThrow(new EmbeddingException("Error"));

        assertDoesNotThrow(() -> messageEmbeddingWriter.embedMessage(message.getId()));

        verify(messageRepository).findById(message.getId());
        verify(embeddingService).messageToVector(message.getMessage());
        verify(messageEmbeddingRepository, never()).save(any(MessageEmbedding.class));
    }

    @Test
    void embedMessage_handles_unexpected_error_when_finding_message() throws EmbeddingException {
        when(messageRepository.findById(message.getId())).thenThrow(new ResourceNotFoundException("Error"));

        assertDoesNotThrow(() -> messageEmbeddingWriter.embedMessage(message.getId()));

        verify(messageRepository).findById(message.getId());
        verify(embeddingService, never()).messageToVector(message.getMessage());
        verify(messageEmbeddingRepository, never()).save(any(MessageEmbedding.class));
    }

    @Test
    void embedMessage_handles_unexpected_error_when_saving() throws EmbeddingException {
        float[] embedding = {1.0f, 2.0f, 3.0f};

        when(messageRepository.findById(message.getId())).thenReturn(Optional.of(message));
        when(embeddingService.messageToVector(message.getMessage())).thenReturn(embedding);
        when(messageEmbeddingRepository.save(any(MessageEmbedding.class))).thenThrow(new RuntimeException("Error"));

        assertDoesNotThrow(() -> messageEmbeddingWriter.embedMessage(message.getId()));

        verify(messageRepository).findById(message.getId());
        verify(embeddingService).messageToVector(message.getMessage());
        verify(messageEmbeddingRepository).save(any(MessageEmbedding.class));
    }
}