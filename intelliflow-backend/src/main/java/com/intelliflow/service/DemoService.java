package com.intelliflow.service;

import com.intelliflow.entity.CollectedRecord;
import com.intelliflow.entity.DataQualityResult;
import com.intelliflow.entity.Pipeline;
import com.intelliflow.entity.PipelineExecution;
import com.intelliflow.entity.User;
import com.intelliflow.repository.AiConversationRepository;
import com.intelliflow.repository.AiMessageRepository;
import com.intelliflow.repository.CollectedRecordRepository;
import com.intelliflow.repository.DataQualityResultRepository;
import com.intelliflow.repository.PipelineExecutionRepository;
import com.intelliflow.repository.PipelineRepository;
import com.intelliflow.repository.UserRepository;
import com.intelliflow.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * One-click demo login for the live demo: no sign-up, no personal credentials.
 * Every click creates a UNIQUE temporary demo user (demo-<uuid>@intelliflow.app)
 * with a random password stored only as a BCrypt hash and never exposed, and
 * seeds four labelled sample pipelines (USGS earthquakes, Bengaluru weather,
 * GitHub repositories and a CSV upload) owned by that user, so each visitor
 * gets a private workspace and never sees anyone else's pipelines or AI chat.
 * Demo workspaces are temporary: users/data older than 24 hours are deleted
 * by a scheduled cleanup and also whenever a new demo workspace is created
 * (the H2 live demo also resets on backend restart).
 */
@Service
public class DemoService {

    static final String DEMO_EMAIL_PREFIX = "demo-";
    static final long DEMO_TTL_HOURS = 24;
    static final String DEMO_PIPELINE = "USGS Earthquakes (demo sample)";
    static final String WEATHER_PIPELINE = "Open-Meteo Bengaluru Weather (demo sample)";
    static final String GITHUB_PIPELINE = "GitHub Spring Repositories (demo sample)";
    static final String CSV_PIPELINE = "Sample Sales CSV Upload (demo sample)";

    private final UserRepository users;
    private final AiConversationRepository conversations;
    private final AiMessageRepository messages;
    private final PipelineRepository pipelines;
    private final PipelineExecutionRepository executions;
    private final CollectedRecordRepository records;
    private final DataQualityResultRepository quality;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public DemoService(UserRepository users, PipelineRepository pipelines,
                       PipelineExecutionRepository executions,
                       CollectedRecordRepository records,
                       DataQualityResultRepository quality,
                       AiConversationRepository conversations,
                       AiMessageRepository messages,
                       PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.conversations = conversations;
        this.messages = messages;
        this.pipelines = pipelines;
        this.executions = executions;
        this.records = records;
        this.quality = quality;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public synchronized Map<String, Object> demoLogin() {
        cleanupExpiredDemoUsersInternal();
        User demo = new User();
        demo.setName("Demo User");
        demo.setEmail(DEMO_EMAIL_PREFIX + UUID.randomUUID() + "@intelliflow.app");
        // Random password, BCrypt-hashed, never returned or logged.
        demo.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        users.save(demo);
        seedSampleData(demo);
        Map<String, Object> userInfo = new HashMap<>();
        userInfo.put("id", demo.getId());
        userInfo.put("name", demo.getName());
        userInfo.put("email", demo.getEmail());
        Map<String, Object> body = new HashMap<>();
        body.put("token", jwtService.generateToken(demo.getEmail()));
        body.put("tokenType", "Bearer");
        body.put("user", userInfo);
        return body;
    }

    /** Hourly cleanup so demo data is never stored permanently. */
    @Scheduled(fixedDelay = 3_600_000)
    @Transactional
    public void cleanupExpiredDemoUsers() {
        cleanupExpiredDemoUsersInternal();
    }

    /** Delete demo users (and all their data) older than 24 hours. Returns count deleted. */
    int cleanupExpiredDemoUsersInternal() {
        LocalDateTime cutoff = LocalDateTime.now().minusHours(DEMO_TTL_HOURS);
        List<User> expired = new ArrayList<>(
                users.findByEmailStartingWithAndCreatedAtBefore(DEMO_EMAIL_PREFIX, cutoff));
        // Legacy shared demo user from before per-visitor workspaces.
        users.findByEmail("demo@intelliflow.app")
                .filter(u -> u.getCreatedAt() != null && u.getCreatedAt().isBefore(cutoff))
                .ifPresent(expired::add);
        for (User user : expired) {
            for (Pipeline pipeline : pipelines.findByOwnerIdOrderByIdAsc(user.getId())) {
                records.deleteByPipelineId(pipeline.getId());
                quality.deleteByPipelineId(pipeline.getId());
                executions.deleteByPipelineId(pipeline.getId());
                pipelines.delete(pipeline);
            }
            for (var conversation : conversations.findByOwnerId(user.getId())) {
                messages.deleteByConversationId(conversation.getId());
                conversations.delete(conversation);
            }
            users.delete(user);
        }
        return expired.size();
    }

    private void seedSampleData(User owner) {
        seedPipeline(owner, DEMO_PIPELINE,
                "Seeded sample data for the one-click demo — run it to fetch live USGS earthquake events.",
                "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson",
                "API", true, usgsSamples(), 5, 0, 0, 0, 0, 0, 120, 5);
        seedPipeline(owner, WEATHER_PIPELINE,
                "Seeded sample data for the one-click demo — run it to fetch live hourly Bengaluru weather.",
                "https://api.open-meteo.com/v1/forecast?latitude=12.97&longitude=77.59"
                        + "&hourly=temperature_2m,relative_humidity_2m,precipitation&forecast_days=1",
                "API", true, weatherSamples(), 24, 0, 0, 0, 0, 0, 240, 15);
        // 10 repositories stored, 4 of them missing a description -> quality 96.0.
        seedPipeline(owner, GITHUB_PIPELINE,
                "Seeded sample data for the one-click demo — run it to fetch live spring-projects repositories.",
                "https://api.github.com/orgs/spring-projects/repos?per_page=20&sort=updated",
                "API", true, githubSamples(), 10, 0, 0, 0, 0, 4, 310, 25);
        // Same outcome as uploading docs/sample-data.csv: 7 rows fetched,
        // 4 inserted, 1 duplicate skipped, 2 invalid, 2 missing values -> 55.1.
        seedPipeline(owner, CSV_PIPELINE,
                "Seeded sample data for the one-click demo — result of uploading docs/sample-data.csv.",
                "csv-upload://sample-data.csv",
                "CSV_UPLOAD", false, csvSamples(), 7, 1, 2, 2, 1, 2, 45, 35);
    }

    private void seedPipeline(User owner, String name, String description, String apiUrl, String sourceType,
                              boolean enabled, List<String> samples, int fetched, int skipped,
                              int failed, int invalid, int duplicates, int missing,
                              long durationMs, int minutesAgo) {
        if (pipelines.existsByOwnerIdAndName(owner.getId(), name)) return;
        LocalDateTime ranAt = LocalDateTime.now().minusMinutes(minutesAgo);

        Pipeline pipeline = new Pipeline();
        pipeline.setOwner(owner);
        pipeline.setName(name);
        pipeline.setDescription(description);
        pipeline.setApiUrl(apiUrl);
        pipeline.setSourceType(sourceType);
        pipeline.setHttpMethod("GET");
        pipeline.setEnabled(enabled);
        pipeline.setLastRunAt(ranAt);
        pipelines.save(pipeline);

        PipelineExecution exec = new PipelineExecution();
        exec.setPipeline(pipeline);
        exec.setStatus("SUCCESS");
        exec.setFinishedAt(ranAt);
        exec.setDurationMs(durationMs);
        exec.setRecordsFetched(fetched);
        exec.setRecordsInserted(samples.size());
        exec.setRecordsSkipped(skipped);
        exec.setRecordsFailed(failed);
        executions.save(exec);

        for (String json : samples) {
            CollectedRecord record = new CollectedRecord();
            record.setPipeline(pipeline);
            record.setExecution(exec);
            record.setRecordHash(ProcessingEngine.sha256(json));
            record.setDataJson(json);
            records.save(record);
        }

        DataQualityResult result = new DataQualityResult();
        result.setPipeline(pipeline);
        result.setExecution(exec);
        result.setTotalChecked(fetched);
        result.setValidRecords(samples.size());
        result.setInvalidRecords(invalid);
        result.setDuplicateRecords(duplicates);
        result.setMissingValues(missing);
        result.setQualityScore(ProcessingEngine.qualityScore(fetched, samples.size(), missing));
        result.setSuggestions(suggestions(duplicates, missing, invalid));
        quality.save(result);
    }

    private static String suggestions(int duplicates, int missing, int invalid) {
        StringBuilder text = new StringBuilder();
        if (duplicates > 0) text.append("Duplicates were skipped automatically. ");
        if (missing > 0) text.append("Check source for missing fields. ");
        if (invalid > 0) text.append("Fix invalid rows (wrong columns or bad format).");
        return text.isEmpty() ? "Data looks clean." : text.toString().trim();
    }

    private static List<String> usgsSamples() {
        return List.of(
                "{\"id\":\"demo1\",\"properties\":{\"mag\":5.1,\"place\":\"California\",\"type\":\"earthquake\"}}",
                "{\"id\":\"demo2\",\"properties\":{\"mag\":4.8,\"place\":\"Alaska\",\"type\":\"earthquake\"}}",
                "{\"id\":\"demo3\",\"properties\":{\"mag\":6.0,\"place\":\"Japan\",\"type\":\"earthquake\"}}",
                "{\"id\":\"demo4\",\"properties\":{\"mag\":4.6,\"place\":\"Chile\",\"type\":\"earthquake\"}}",
                "{\"id\":\"demo5\",\"properties\":{\"mag\":5.4,\"place\":\"Indonesia\",\"type\":\"earthquake\"}}");
    }

    /** 24 hourly Bengaluru weather records, shaped like the Open-Meteo pipeline output. */
    private static List<String> weatherSamples() {
        double[] temperature = {19.8, 19.5, 19.2, 19.0, 18.8, 18.6, 19.1, 20.3,
                21.9, 23.6, 25.1, 26.4, 27.5, 28.3, 28.9, 29.2,
                28.7, 27.9, 26.8, 25.6, 24.4, 23.3, 22.4, 21.5};
        int[] humidity = {82, 84, 85, 86, 87, 88, 85, 80, 74, 68, 62, 57,
                53, 50, 47, 45, 47, 51, 56, 62, 68, 73, 77, 80};
        List<String> samples = new ArrayList<>();
        for (int hour = 0; hour < 24; hour++) {
            samples.add(String.format(Locale.ROOT,
                    "{\"latitude\":12.97,\"longitude\":77.59,\"timezone\":\"Asia/Kolkata\","
                            + "\"time\":\"2026-12-31T%02d:00\",\"temperature_2m\":%.1f,"
                            + "\"relative_humidity_2m\":%d,\"precipitation\":0.0}",
                    hour, temperature[hour], humidity[hour]));
        }
        return samples;
    }

    /** 10 spring-projects repositories; 4 have a null description (missing values). */
    private static List<String> githubSamples() {
        return List.of(
                repo("spring-boot", "\"Spring Boot helps you create Spring-powered production-grade applications\""),
                repo("spring-framework", "\"Spring Framework\""),
                repo("spring-security", "null"),
                repo("spring-data-jpa", "\"Spring Data JPA\""),
                repo("spring-data-mongodb", "null"),
                repo("spring-batch", "\"Spring Batch\""),
                repo("spring-integration", "null"),
                repo("spring-kafka", "\"Spring for Apache Kafka\""),
                repo("spring-amqp", "null"),
                repo("spring-graphql", "\"Spring for GraphQL\""));
    }

    private static String repo(String name, String descriptionJson) {
        return "{\"name\":\"" + name + "\",\"full_name\":\"spring-projects/" + name
                + "\",\"description\":" + descriptionJson
                + ",\"language\":\"Java\",\"html_url\":\"https://github.com/spring-projects/"
                + name + "\"}";
    }

    /** The 4 valid rows stored from docs/sample-data.csv (2 with a missing field). */
    private static List<String> csvSamples() {
        return List.of(
                "{\"id\":\"1\",\"name\":\"Asha\",\"email\":\"asha@example.com\",\"amount\":\"500\"}",
                "{\"id\":\"2\",\"name\":\"Ravi, K\",\"email\":\"ravi@example.com\",\"amount\":\"750\"}",
                "{\"id\":\"3\",\"name\":\"Meena\",\"email\":\"\",\"amount\":\"300\"}",
                "{\"id\":\"6\",\"name\":\"\",\"email\":\"sana@example.com\",\"amount\":\"450\"}");
    }
}
