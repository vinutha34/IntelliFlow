package com.intelliflow.service;

import com.intelliflow.dto.Dtos.AiChatRequest;
import com.intelliflow.entity.AiConversation;
import com.intelliflow.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Gemini request/response handling with a mocked HTTP layer (no API key,
 * no internet). Verifies the documented REST shape:
 * POST https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent
 * with x-goog-api-key header and contents/parts body, and that the answer
 * text is read from candidates[0].content.parts[].text.
 * A live Gemini call still needs a real key - see README checklist.
 */
class AiServiceGeminiTest {

    private RestTemplate http;
    private AiService ai;

    @BeforeEach
    void setUp() {
        var conversations = mock(AiConversationRepository.class);
        when(conversations.save(any())).thenAnswer(inv -> inv.getArgument(0));
        http = mock(RestTemplate.class);
        var currentUser = mock(CurrentUser.class);
        var user = new com.intelliflow.entity.User();
        user.setEmail("demo-test@intelliflow.app");
        when(currentUser.require()).thenReturn(user);
        ai = new AiService(conversations, mock(AiMessageRepository.class),
                mock(PipelineRepository.class), mock(PipelineExecutionRepository.class),
                mock(CollectedRecordRepository.class), mock(ProcessingEngine.class), http, currentUser);
        ReflectionTestUtils.setField(ai, "apiKey", "test-key-not-real");
        ReflectionTestUtils.setField(ai, "model", "gemini-3.5-flash-lite");
    }

    @Test
    void geminiAnswerIsParsedFromAllTextParts() {
        String json = "{\"candidates\":[{\"content\":{\"parts\":["
                + "{\"text\":\"Your pipelines \"},{\"text\":\"look healthy.\"}]}}]}";
        when(http.exchange(anyString(), eq(HttpMethod.POST), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok(json));

        var result = ai.chat(new AiChatRequest(null, "Give me advice on data quality"));

        assertEquals("Your pipelines look healthy.", result.get("reply"));

        var url = ArgumentCaptor.forClass(String.class);
        var entity = ArgumentCaptor.forClass(HttpEntity.class);
        verify(http).exchange(url.capture(), eq(HttpMethod.POST), entity.capture(), eq(String.class));
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models/"
                + "gemini-3.5-flash-lite:generateContent", url.getValue());
        assertEquals("test-key-not-real",
                entity.getValue().getHeaders().getFirst("x-goog-api-key"));
        assertTrue(entity.getValue().getBody().toString().contains("contents"));
    }

    @Test
    void geminiFailureFallsBackToHelpText() {
        when(http.exchange(anyString(), eq(HttpMethod.POST), any(), eq(String.class)))
                .thenThrow(new RuntimeException("network down"));

        var result = ai.chat(new AiChatRequest(null, "Give me advice on data quality"));

        assertTrue(String.valueOf(result.get("reply")).contains("I can help with"));
    }

    @Test
    void blockedGeminiResponseFallsBack() {
        String json = "{\"promptFeedback\":{\"blockReason\":\"SAFETY\"},\"candidates\":[]}";
        when(http.exchange(anyString(), eq(HttpMethod.POST), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok(json));

        var result = ai.chat(new AiChatRequest(null, "Give me advice on data quality"));

        assertTrue(String.valueOf(result.get("reply")).contains("I can help with"));
    }
}
