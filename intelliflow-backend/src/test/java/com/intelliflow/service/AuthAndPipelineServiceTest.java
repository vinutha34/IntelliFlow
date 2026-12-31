package com.intelliflow.service;

import com.intelliflow.dto.Dtos.AuthRequest;
import com.intelliflow.dto.Dtos.PipelineRequest;
import com.intelliflow.entity.Pipeline;
import com.intelliflow.entity.User;
import com.intelliflow.repository.CollectedRecordRepository;
import com.intelliflow.repository.DataQualityResultRepository;
import com.intelliflow.repository.PipelineExecutionRepository;
import com.intelliflow.repository.PipelineRepository;
import com.intelliflow.repository.UserRepository;
import com.intelliflow.security.JwtService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthAndPipelineServiceTest {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final JwtService jwt = new JwtService("test-secret-for-unit-tests-only-1234567890", 60_000);

    @Test
    void registerHashesPasswordWithBCryptAndReturnsJwt() {
        UserRepository users = mock(UserRepository.class);
        when(users.findByEmail("vinutha@example.com")).thenReturn(Optional.empty());
        AuthService auth = new AuthService(users, encoder, jwt);

        Map<String, Object> result = auth.register(
                new AuthRequest("Vinutha", "vinutha@example.com", "secret123"));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(users).save(captor.capture());
        String stored = captor.getValue().getPasswordHash();
        assertNotEquals("secret123", stored);          // never plain text
        assertTrue(stored.startsWith("$2"));           // BCrypt hash format
        assertTrue(encoder.matches("secret123", stored));
        assertEquals("vinutha@example.com", jwt.extractEmail((String) result.get("token")));
    }

    @Test
    void loginRejectsWrongPasswordAndAcceptsCorrectOne() {
        UserRepository users = mock(UserRepository.class);
        User user = new User();
        user.setName("Vinutha");
        user.setEmail("vinutha@example.com");
        user.setPasswordHash(encoder.encode("secret123"));
        when(users.findByEmail("vinutha@example.com")).thenReturn(Optional.of(user));
        AuthService auth = new AuthService(users, encoder, jwt);

        assertThrows(IllegalArgumentException.class, () -> auth.login(
                new AuthRequest(null, "vinutha@example.com", "wrong-password")));
        Map<String, Object> ok = auth.login(
                new AuthRequest(null, "vinutha@example.com", "secret123"));
        assertEquals("Bearer", ok.get("tokenType"));
    }

    @Test
    void pipelineServiceCreatesTogglesAndDeletes() {
        PipelineRepository repo = mock(PipelineRepository.class);
        when(repo.save(any(Pipeline.class))).thenAnswer(inv -> inv.getArgument(0));
        CurrentUser currentUser = mock(CurrentUser.class);
        User owner = new User(); owner.setEmail("vinutha@example.com");
        when(currentUser.require()).thenReturn(owner);
        when(currentUser.id()).thenReturn(1L);
        PipelineService service = new PipelineService(repo,
                mock(CollectedRecordRepository.class),
                mock(DataQualityResultRepository.class),
                mock(PipelineExecutionRepository.class), currentUser);

        Pipeline created = service.create(new PipelineRequest(
                "USGS Earthquakes", "USGS GeoJSON feed", "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson",
                null, null, null, null, 1440));
        assertEquals("GET", created.getHttpMethod()); // default method
        assertTrue(created.isEnabled());              // enabled by default
        assertEquals(owner, created.getOwner());      // owned by creator

        when(repo.findByIdAndOwnerId(7L, 1L)).thenReturn(Optional.of(created));
        Pipeline toggled = service.toggle(7L);
        assertFalse(toggled.isEnabled());

        service.delete(7L);
        verify(repo).delete(created);
    }
}
