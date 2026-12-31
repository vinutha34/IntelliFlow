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

    @Test
    void demoLoginIsOneClickSeedsSampleDataAndDoesNotDuplicate() throws Exception {
        // No credentials, no body: returns a JWT for the seeded demo user.
        MvcResult first = mvc.perform(post("/api/auth/demo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value("demo@intelliflow.app"))
                .andReturn();
        String token = mapper.readTree(first.getResponse().getContentAsString())
                .get("token").asText();
        assertEquals(3, token.split("\\.").length);
        String auth = "Bearer " + token;

        // Dashboard shows several tested pipelines: USGS 5 + weather 24 +
        // GitHub 10 + CSV 4 = 43 records across 4 successful executions.
        MvcResult dash = mvc.perform(get("/api/dashboard").header("Authorization", auth))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode stats = mapper.readTree(dash.getResponse().getContentAsString());
        assertTrue(stats.get("totalPipelines").asLong() >= 4);
        assertTrue(stats.get("totalRecords").asLong() >= 43);
        assertTrue(stats.get("successfulExecutions").asLong() >= 4);

        // Second click reuses the demo user and does not duplicate any seed.
        mvc.perform(post("/api/auth/demo")).andExpect(status().isOk());
        MvcResult list = mvc.perform(get("/api/pipelines").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn();
        java.util.List<String> demoNames = java.util.List.of(
                "USGS Earthquakes (demo sample)",
                "Open-Meteo Bengaluru Weather (demo sample)",
                "GitHub Spring Repositories (demo sample)",
                "Sample Sales CSV Upload (demo sample)");
        java.util.Map<String, Long> demoIds = new java.util.HashMap<>();
        for (JsonNode pipeline : mapper.readTree(list.getResponse().getContentAsString())) {
            String name = pipeline.get("name").asText();
            if (demoNames.contains(name)) {
                assertTrue(!demoIds.containsKey(name), "duplicated seed: " + name);
                demoIds.put(name, pipeline.get("id").asLong());
            }
        }
        assertEquals(4, demoIds.size());

        // Clean up the seeds so other tests' exact counts are unaffected.
        for (long demoPipelineId : demoIds.values()) {
            mvc.perform(delete("/api/pipelines/" + demoPipelineId).header("Authorization", auth))
                    .andExpect(status().isOk());
        }
    }
}
