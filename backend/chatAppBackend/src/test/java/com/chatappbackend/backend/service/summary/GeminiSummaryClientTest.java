package com.chatappbackend.backend.service.summary;

import com.chatappbackend.backend.dto.embedding.Content;
import com.chatappbackend.backend.dto.embedding.Part;
import com.chatappbackend.backend.dto.summary.Candidate;
import com.chatappbackend.backend.dto.summary.GeminiSummarizeRequestDTO;
import com.chatappbackend.backend.dto.summary.GeminiSummarizeResponseDTO;
import com.chatappbackend.backend.exception.SummaryGenerationException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class GeminiSummaryClientTest {
    @Mock
    private RestClient restClient;
    @Mock
    private RestClient.RequestBodyUriSpec requestBodyUriSpec;
    @Mock
    private RestClient.RequestBodySpec requestBodySpec;
    @Mock
    private RestClient.ResponseSpec responseSpec;

    @Captor
    private ArgumentCaptor<GeminiSummarizeRequestDTO> requestCaptor;

    private GeminiSummaryClient geminiSummaryClient;
    private String conversation;
    private GeminiSummarizeResponseDTO response;
    private Candidate candidate;

    @BeforeEach
    void setUp(){
        geminiSummaryClient = new GeminiSummaryClient(restClient);

        conversation = "Name Surname: message text";
        response = mock(GeminiSummarizeResponseDTO.class);
        candidate = mock(Candidate.class);

        when(restClient.post()).thenReturn(requestBodyUriSpec);
        when(requestBodyUriSpec.uri("/models/gemini-3.5-flash:generateContent")).thenReturn(requestBodySpec);
        when(requestBodySpec.body(any(GeminiSummarizeRequestDTO.class))).thenReturn(requestBodySpec);
        when(requestBodySpec.retrieve()).thenReturn(responseSpec);
    }

    //Method: generateSummary

    @Test
    void generateSummary_throws_when_gemini_call_fails(){
        RestClientException cause = new RestClientException("Gemini is down");

        when(responseSpec.body(GeminiSummarizeResponseDTO.class)).thenThrow(cause);

        SummaryGenerationException exception = assertThrows(SummaryGenerationException.class, () -> geminiSummaryClient.generateSummary(conversation));

        assertEquals("Failed to call Gemini", exception.getMessage());
        assertSame(cause, exception.getCause());
    }

    @Test
    void generateSummary_throws_when_response_null(){
        geminiReturns(null);

        assertFailsWith("Gemini returned no summary");
    }

    @Test
    void generateSummary_throws_when_candidates_null(){
        geminiReturns(response);

        when(response.getCandidates()).thenReturn(null);

        assertFailsWith("Gemini returned no summary");
    }

    @Test
    void generateSummary_throws_when_candidates_empty(){
        geminiReturns(response);

        when(response.getCandidates()).thenReturn(List.of());

        assertFailsWith("Gemini returned no summary");
    }

    @Test
    void generateSummary_throws_when_content_null(){
        geminiReturnsContent(null);

        assertFailsWith("Gemini returned an empty answer");
    }

    @Test
    void generateSummary_throws_when_parts_null(){
        geminiReturnsContent(new Content(null));

        assertFailsWith("Gemini returned an empty answer");
    }

    @Test
    void generateSummary_throws_when_parts_empty(){
        geminiReturnsContent(new Content(List.of()));

        assertFailsWith("Gemini returned an empty answer");
    }

    @Test
    void generateSummary_throws_when_text_null(){
        geminiReturnsContent(new Content(List.of(new Part(null))));

        assertFailsWith("Gemini returned a blank summary");
    }

    @Test
    void generateSummary_throws_when_text_blank(){
        geminiReturnsContent(new Content(List.of(new Part("   "))));

        assertFailsWith("Gemini returned a blank summary");
    }

    @Test
    void generateSummary_returns_text_successfully(){
        geminiReturnsContent(new Content(List.of(new Part("Ana asked about meeting tomorrow."))));

        String result = geminiSummaryClient.generateSummary(conversation);

        verify(requestBodySpec).body(requestCaptor.capture());

        GeminiSummarizeRequestDTO request = requestCaptor.getValue();

        assertEquals("Ana asked about meeting tomorrow.", result);
        assertEquals(1, request.getContents().size());
        assertEquals(conversation, request.getContents().getFirst().getParts().getFirst().getText());
        assertNotNull(request.getSystemInstruction());
    }

    private void geminiReturns(GeminiSummarizeResponseDTO dto){
        when(responseSpec.body(GeminiSummarizeResponseDTO.class)).thenReturn(dto);
    }

    private void geminiReturnsContent(Content content){
        geminiReturns(response);

        when(response.getCandidates()).thenReturn(List.of(candidate));
        when(candidate.getContent()).thenReturn(content);
    }

    private void assertFailsWith(String message){
        SummaryGenerationException exception = assertThrows(SummaryGenerationException.class, () -> geminiSummaryClient.generateSummary(conversation));

        assertEquals(message, exception.getMessage());
    }
}