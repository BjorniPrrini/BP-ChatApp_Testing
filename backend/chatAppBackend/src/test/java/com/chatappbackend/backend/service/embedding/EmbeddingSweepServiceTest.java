package com.chatappbackend.backend.service.embedding;

import com.chatappbackend.backend.entity.Message;
import com.chatappbackend.backend.entity.MessageEmbedding;
import com.chatappbackend.backend.exception.EmbeddingException;
import com.chatappbackend.backend.repository.MessageEmbeddingRepository;
import com.chatappbackend.backend.repository.MessageRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class EmbeddingSweepServiceTest {
    @Mock
    private MessageRepository messageRepository;
    @Mock
    private EmbeddingService embeddingService;
    @Mock
    private MessageEmbeddingRepository messageEmbeddingRepository;

    private EmbeddingSweepService embeddingSweepService;

    List<Message> messageList;

    @Captor
    private ArgumentCaptor<MessageEmbedding> messageEmbeddingArgumentCaptor;

    @BeforeEach
    void setUp(){
        embeddingSweepService = new EmbeddingSweepService(messageRepository, embeddingService, messageEmbeddingRepository);

        messageList = new ArrayList<>();
    }

    //Method: retryEmbeddings

    @Test
    void retryEmbeddings_no_messages_to_embed() throws EmbeddingException {
        when(messageRepository.findMessageWithNoEmbedding()).thenReturn(messageList);

        embeddingSweepService.retryEmbeddings();

        verify(messageRepository).findMessageWithNoEmbedding();
        verify(embeddingService, never()).messageToVector(anyString());
        verify(messageEmbeddingRepository, never()).save(any(MessageEmbedding.class));
    }

    @Test
    void retryEmbeddings_saves_embedding_for_every_message_successfully() throws EmbeddingException {
        Message message1 = new Message();
        message1.setMessage("Message1");

        Message message2 = new Message();
        message2.setMessage("Message2");

        Message message3 = new Message();
        message3.setMessage("Message3");

        messageList.add(message1);
        messageList.add(message2);
        messageList.add(message3);

        float[] e1 = {1.0f, 2.0f, 3.0f};
        float[] e2 = {4.0f, 5.0f, 6.0f};
        float[] e3 = {7.0f, 8.0f, 9.0f};

        when(messageRepository.findMessageWithNoEmbedding()).thenReturn(messageList);
        when(embeddingService.messageToVector(message1.getMessage())).thenReturn(e1);
        when(embeddingService.messageToVector(message2.getMessage())).thenReturn(e2);
        when(embeddingService.messageToVector(message3.getMessage())).thenReturn(e3);

        embeddingSweepService.retryEmbeddings();

        verify(messageRepository).findMessageWithNoEmbedding();
        verify(embeddingService, times(3)).messageToVector(anyString());
        verify(messageEmbeddingRepository, times(3)).save(messageEmbeddingArgumentCaptor.capture());

        List<MessageEmbedding> savedEmbeddings = messageEmbeddingArgumentCaptor.getAllValues();

        assertSame(message1, savedEmbeddings.get(0).getMessage());
        assertSame(message2, savedEmbeddings.get(1).getMessage());
        assertSame(message3, savedEmbeddings.get(2).getMessage());

        assertArrayEquals(e1, savedEmbeddings.get(0).getEmbedding());
        assertArrayEquals(e2, savedEmbeddings.get(1).getEmbedding());
        assertArrayEquals(e3, savedEmbeddings.get(2).getEmbedding());
    }

    @Test
    void retryEmbeddings_skips_message_when_embedding_fails_and_continues() throws EmbeddingException {
        Message message1 = new Message();
        message1.setMessage("Message1");

        Message message2 = new Message();
        message2.setMessage("Message2");

        Message message3 = new Message();
        message3.setMessage("Message3");

        messageList.add(message1);
        messageList.add(message2);
        messageList.add(message3);

        float[] e1 = {1.0f, 2.0f, 3.0f};
        float[] e3 = {7.0f, 8.0f, 9.0f};

        when(messageRepository.findMessageWithNoEmbedding()).thenReturn(messageList);
        when(embeddingService.messageToVector(message1.getMessage())).thenReturn(e1);
        when(embeddingService.messageToVector(message2.getMessage())).thenThrow(new EmbeddingException("Error"));
        when(embeddingService.messageToVector(message3.getMessage())).thenReturn(e3);

        embeddingSweepService.retryEmbeddings();

        verify(messageRepository).findMessageWithNoEmbedding();
        verify(embeddingService, times(3)).messageToVector(anyString());
        verify(messageEmbeddingRepository, times(2)).save(messageEmbeddingArgumentCaptor.capture());

        List<MessageEmbedding> savedEmbeddings = messageEmbeddingArgumentCaptor.getAllValues();

        assertSame(message1, savedEmbeddings.get(0).getMessage());
        assertSame(message3, savedEmbeddings.get(1).getMessage());

        assertArrayEquals(e1, savedEmbeddings.get(0).getEmbedding());
        assertArrayEquals(e3, savedEmbeddings.get(1).getEmbedding());
    }
}