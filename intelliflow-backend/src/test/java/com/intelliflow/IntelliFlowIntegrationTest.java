package com.intelliflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;


import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Full-stack backend test on the H2 profile: security rules, JWT flow,
 * pipeline CRUD, a pipeline run against a mocked external API response
 * (USGS GeoJSON shape; Java sockets are blocked on the build VM),
 * dedupe on re-run, dashboard, quality,
 * CSV export, and the AI assistant fallback + approval flow.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class IntelliFlowIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired com.intelliflow.repository.UserRepository users;
    @Autowired com.intelliflow.service.DemoService demoService;

    // The external API HTTP call is mocked here because this build VM blocks
    // Java outbound TCP (even to localhost). Everything else - security,
    // controllers, services, JPA/H2, processing, quality - is real.
    // The real USGS socket run must be verified on a normal laptop;
    // exact steps are in README "Real external API test".
    @MockBean RestTemplate http;

    private final ObjectMapper mapper = new ObjectMapper();
    private static final String stubUrl = "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson";

    @BeforeEach
    void stubExternalApi() {
        when(http.exchange(eq(stubUrl), eq(HttpMethod.GET), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok("""
                        {"type":"FeatureCollection","features":[
                         {"id":"us1","properties":{"mag":5.1,"place":"California"}},
                         {"id":"us2","properties":{"mag":4.8,"place":"Alaska"}},
                         {"id":"us3","properties":{"mag":6.0,"place":"Japan"}}]}
                        """));
    }

    private String registerAndGetToken() throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Vinutha","email":"vinutha@example.com","password":"secret123"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = mapper.readTree(result.getResponse().getContentAsString());
        String token = json.get("token").asText();
        assertEquals(3, token.split("\\.").length); // real JWT: header.payload.signature
        return token;
    }

    @Test
    void healthIsPublicAndProtectedRoutesRequireJwt() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        // No token -> 401
        mvc.perform(get("/api/pipelines")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());

        // Garbage token -> 401
        mvc.perform(get("/api/pipelines").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fullFlowRegisterPipelineRunDedupeDashboardQualityCsvAi() throws Exception {
        String token = registerAndGetToken();
        String auth = "Bearer " + token;

        // Login with wrong password fails; correct password works.
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"vinutha@example.com\",\"password\":\"wrong\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"vinutha@example.com\",\"password\":\"secret123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"));

        // Create pipeline pointing at the stub API.
        MvcResult created = mvc.perform(post("/api/pipelines")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"USGS Earthquakes\",\"description\":\"stub\","
                                + "\"apiUrl\":\"" + stubUrl + "\",\"httpMethod\":\"GET\"}"))
                .andExpect(status().isOk())
                .andReturn();
        long pipelineId = mapper.readTree(created.getResponse().getContentAsString())
                .get("id").asLong();

        // First run: 3 fetched, 3 inserted.
        mvc.perform(post("/api/pipelines/" + pipelineId + "/run").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.recordsFetched").value(3))
                .andExpect(jsonPath("$.recordsInserted").value(3));

        // Second run: same data -> all duplicates skipped, nothing re-inserted.
        mvc.perform(post("/api/pipelines/" + pipelineId + "/run").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recordsInserted").value(0))
                .andExpect(jsonPath("$.recordsSkipped").value(3));

        // Dashboard + monitoring + quality reflect the real DB.
        mvc.perform(get("/api/dashboard").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRecords").value(3))
                .andExpect(jsonPath("$.successfulExecutions").value(2));
        mvc.perform(get("/api/executions").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/quality").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].qualityScore").value(100.0)); // first run, newest first

        // CSV export needs auth and returns CSV.
        mvc.perform(get("/api/reports/executions.csv"))
                .andExpect(status().isUnauthorized());
        MvcResult csv = mvc.perform(get("/api/reports/executions.csv")
                        .header("Authorization", auth))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(csv.getResponse().getContentAsString().contains("USGS Earthquakes"));

        // AI assistant (no Gemini key in tests -> rule-based fallback):
        // status question answers from DB; create request only proposes.
        mvc.perform(post("/api/ai/chat").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Show status of all pipelines\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("records")));
        MvcResult proposal = mvc.perform(post("/api/ai/chat").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Create a pipeline using https://api.open-meteo.com/v1/forecast?latitude=12.97&longitude=77.59&hourly=temperature_2m,relative_humidity_2m,precipitation&forecast_days=1 every day\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proposal.apiUrl")
                        .value("https://api.open-meteo.com/v1/forecast?latitude=12.97&longitude=77.59&hourly=temperature_2m,relative_humidity_2m,precipitation&forecast_days=1"))
                .andReturn();
        // Nothing created until approval:
        mvc.perform(get("/api/pipelines").header("Authorization", auth))
                .andExpect(jsonPath("$.length()").value(1));
        JsonNode proposalJson = mapper.readTree(proposal.getResponse().getContentAsString())
                .get("proposal");
        mvc.perform(post("/api/ai/approve-pipeline").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(proposalJson)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/pipelines").header("Authorization", auth))
                .andExpect(jsonPath("$.length()").value(2));

        // Toggle + delete.
        mvc.perform(post("/api/pipelines/" + pipelineId + "/toggle").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        mvc.perform(delete("/api/pipelines/" + pipelineId).header("Authorization", auth))
                .andExpect(status().isOk());
    }

    private JsonNode demoLogin() throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/demo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn();
        JsonNode json = mapper.readTree(result.getResponse().getContentAsString());
        assertEquals(3, json.get("token").asText().split("\\.").length);
        String email = json.get("user").get("email").asText();
        assertTrue(email.startsWith("demo-") && email.endsWith("@intelliflow.app"), email);
        return json;
    }

    private JsonNode dashboard(String auth) throws Exception {
        MvcResult dash = mvc.perform(get("/api/dashboard").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn();
        return mapper.readTree(dash.getResponse().getContentAsString());
    }

    @Test
    void demoLoginIsOneClickPrivateWorkspacePerVisitor() throws Exception {
        JsonNode a = demoLogin();
        JsonNode b = demoLogin();
        // Each click is a different temporary user.
        assertNotEquals(a.get("user").get("email").asText(), b.get("user").get("email").asText());
        String authA = "Bearer " + a.get("token").asText();
        String authB = "Bearer " + b.get("token").asText();

        // Both see exactly their own seeded workspace: 4 pipelines, 43 records
        // (USGS 5 + weather 24 + GitHub 10 + CSV 4), 4 successful executions.
        for (String auth : java.util.List.of(authA, authB)) {
            JsonNode stats = dashboard(auth);
            assertEquals(4, stats.get("totalPipelines").asLong());
            assertEquals(43, stats.get("totalRecords").asLong());
            assertEquals(4, stats.get("successfulExecutions").asLong());
            mvc.perform(get("/api/pipelines").header("Authorization", auth))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(4));
        }

        // A creates a pipeline and chats; B must not see either.
        MvcResult created = mvc.perform(post("/api/pipelines").header("Authorization", authA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A private pipeline\",\"apiUrl\":\"" + stubUrl + "\",\"httpMethod\":\"GET\"}"))
                .andExpect(status().isOk()).andReturn();
        long aPipelineId = mapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        assertEquals(5, dashboard(authA).get("totalPipelines").asLong());
        assertEquals(4, dashboard(authB).get("totalPipelines").asLong());
        assertEquals(43, dashboard(authB).get("totalRecords").asLong());
        // B cannot read/run/delete A's pipeline.
        mvc.perform(get("/api/pipelines/" + aPipelineId).header("Authorization", authB))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/pipelines/" + aPipelineId + "/run").header("Authorization", authB))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/pipelines/" + aPipelineId).header("Authorization", authB))
                .andExpect(status().isBadRequest());

        MvcResult chat = mvc.perform(post("/api/ai/chat").header("Authorization", authA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Show status of all pipelines\"}"))
                .andExpect(status().isOk()).andReturn();
        long conversationId = mapper.readTree(chat.getResponse().getContentAsString())
                .get("conversationId").asLong();
        mvc.perform(get("/api/ai/conversations/" + conversationId).header("Authorization", authA))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/ai/conversations/" + conversationId).header("Authorization", authB))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        // B reusing A's conversation id gets a fresh own conversation, not A's.
        MvcResult chatB = mvc.perform(post("/api/ai/chat").header("Authorization", authB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"conversationId\":" + conversationId
                                + ",\"message\":\"Show status of all pipelines\"}"))
                .andExpect(status().isOk()).andReturn();
        assertNotEquals(conversationId, mapper.readTree(chatB.getResponse().getContentAsString())
                .get("conversationId").asLong());
        // AI status counts are per-user too.
        assertTrue(mapper.readTree(chatB.getResponse().getContentAsString()).get("reply").asText()
                .contains("4 pipelines"));
    }

    @Test
    void expiredDemoWorkspaceIsCleanedUp() throws Exception {
        JsonNode demo = demoLogin();
        String email = demo.get("user").get("email").asText();
        String auth = "Bearer " + demo.get("token").asText();
        assertEquals(4, dashboard(auth).get("totalPipelines").asLong());

        // Age the demo user past the 24h TTL, then run the cleanup
        // (scheduled hourly and on every new demo creation).
        var user = users.findByEmail(email).orElseThrow();
        user.setCreatedAt(java.time.LocalDateTime.now().minusHours(25));
        users.save(user);
        demoService.cleanupExpiredDemoUsers();

        assertTrue(users.findByEmail(email).isEmpty());
        // Token still parses, but the workspace/user is gone.
        mvc.perform(get("/api/dashboard").header("Authorization", auth))
                .andExpect(status().isBadRequest());
        // A fresh demo still works and starts from its own seeded workspace.
        JsonNode fresh = demoLogin();
        assertEquals(43, dashboard("Bearer " + fresh.get("token").asText())
                .get("totalRecords").asLong());
    }
}
