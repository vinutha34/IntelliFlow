package com.intelliflow.service;

import com.intelliflow.entity.CollectedRecord;
import com.intelliflow.entity.DataQualityResult;
import com.intelliflow.entity.Pipeline;
import com.intelliflow.entity.PipelineExecution;
import com.intelliflow.entity.User;
import com.intelliflow.repository.CollectedRecordRepository;
import com.intelliflow.repository.DataQualityResultRepository;
import com.intelliflow.repository.PipelineExecutionRepository;
import com.intelliflow.repository.PipelineRepository;
import com.intelliflow.repository.UserRepository;
import com.intelliflow.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One-click demo login for the live demo: no sign-up, no personal credentials.
 * Creates (once) a shared demo user with a random password that is only ever
 * stored as a BCrypt hash and never exposed, seeds one labelled sample
 * pipeline with records/execution/quality so the dashboard is not blank
 * (no external fetch), and returns a normal JWT like login does.
 */
@Service
public class DemoService {

    static final String DEMO_EMAIL = "demo@intelliflow.app";
    static final String DEMO_PIPELINE = "USGS Earthquakes (demo sample)";

    private final UserRepository users;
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
                       PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.pipelines = pipelines;
        this.executions = executions;
        this.records = records;
        this.quality = quality;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    // Synchronized so two simultaneous first clicks cannot create duplicates.
    public synchronized Map<String, Object> demoLogin() {
        User demo = users.findByEmail(DEMO_EMAIL).orElseGet(() -> {
            User user = new User();
            user.setName("Demo User");
            user.setEmail(DEMO_EMAIL);
            // Random password, BCrypt-hashed, never returned or logged.
            user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
            return users.save(user);
        });
        seedSampleDataIfAbsent();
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

    private void seedSampleDataIfAbsent() {
        if (pipelines.existsByName(DEMO_PIPELINE)) return;
        Pipeline pipeline = new Pipeline();
        pipeline.setName(DEMO_PIPELINE);
        pipeline.setDescription("Seeded sample data for the one-click demo — run it to fetch live USGS earthquake events.");
        pipeline.setApiUrl("https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson");
        pipeline.setSourceType("API");
        pipeline.setHttpMethod("GET");
        pipeline.setEnabled(true);
        pipeline.setLastRunAt(LocalDateTime.now());
        pipelines.save(pipeline);

        List<String> samples = List.of(
                "{\"id\":\"demo1\",\"properties\":{\"mag\":5.1,\"place\":\"California\",\"type\":\"earthquake\"}}",
                "{\"id\":\"demo2\",\"properties\":{\"mag\":4.8,\"place\":\"Alaska\",\"type\":\"earthquake\"}}",
                "{\"id\":\"demo3\",\"properties\":{\"mag\":6.0,\"place\":\"Japan\",\"type\":\"earthquake\"}}",
                "{\"id\":\"demo4\",\"properties\":{\"mag\":4.6,\"place\":\"Chile\",\"type\":\"earthquake\"}}",
                "{\"id\":\"demo5\",\"properties\":{\"mag\":5.4,\"place\":\"Indonesia\",\"type\":\"earthquake\"}}");

        PipelineExecution exec = new PipelineExecution();
        exec.setPipeline(pipeline);
        exec.setStatus("SUCCESS");
        exec.setFinishedAt(LocalDateTime.now());
        exec.setDurationMs(120);
        exec.setRecordsFetched(samples.size());
        exec.setRecordsInserted(samples.size());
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
        result.setTotalChecked(samples.size());
        result.setValidRecords(samples.size());
        result.setQualityScore(100.0);
        result.setSuggestions("Data looks clean.");
        quality.save(result);
    }
}
