package com.intelliflow.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.intelliflow.entity.CollectedRecord;
import com.intelliflow.entity.DataQualityResult;
import com.intelliflow.entity.Pipeline;
import com.intelliflow.entity.PipelineExecution;
import com.intelliflow.repository.CollectedRecordRepository;
import com.intelliflow.repository.DataQualityResultRepository;
import com.intelliflow.repository.PipelineExecutionRepository;
import com.intelliflow.repository.PipelineRepository;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

/**
 * The Java data-processing engine. One run does:
 *   fetch external REST API -> validate/clean -> remove duplicates
 *   -> store new records -> save execution history + data-quality result.
 * The quality score comes from this real validation, never from Gemini.
 */
@Service
public class ProcessingEngine {

    private final PipelineRepository pipelines;
    private final PipelineExecutionRepository executions;
    private final CollectedRecordRepository records;
    private final DataQualityResultRepository quality;
    private final RestTemplate http;
    private final ObjectMapper mapper = new ObjectMapper();

    public ProcessingEngine(PipelineRepository pipelines,
                            PipelineExecutionRepository executions,
                            CollectedRecordRepository records,
                            DataQualityResultRepository quality,
                            RestTemplate http) {
        this.pipelines = pipelines;
        this.executions = executions;
        this.records = records;
        this.quality = quality;
        this.http = http;
    }

    public PipelineExecution run(Long pipelineId) {
        Pipeline pipeline = pipelines.findById(pipelineId)
                .orElseThrow(() -> new IllegalArgumentException("Pipeline not found"));

        PipelineExecution exec = new PipelineExecution();
        exec.setPipeline(pipeline);
        exec.setStatus("RUNNING");
        executions.save(exec);

        long start = System.currentTimeMillis();
        int fetched = 0, inserted = 0, skipped = 0, failed = 0;
        int invalid = 0, duplicates = 0, missing = 0;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("User-Agent", "IntelliFlow/1.0");
            if (pipeline.getHeadersJson() != null && !pipeline.getHeadersJson().isBlank()) {
                mapper.readTree(pipeline.getHeadersJson()).fields()
                        .forEachRemaining(e -> headers.set(e.getKey(), e.getValue().asText()));
            }
            HttpMethod method = "POST".equalsIgnoreCase(pipeline.getHttpMethod())
                    ? HttpMethod.POST : HttpMethod.GET;
            String body = http.exchange(pipeline.getApiUrl(), method,
                    new HttpEntity<>(pipeline.getRequestBody(), headers), String.class).getBody();

            List<JsonNode> items = extractItems(mapper.readTree(body == null ? "[]" : body));
            fetched = items.size();
            Set<String> seenInBatch = new HashSet<>();
            for (JsonNode item : items) {
                if (item == null || item.isNull() || (item.isObject() && item.size() == 0)) {
                    invalid++;
                    failed++;
                    continue;
                }
                missing += countMissing(item);
                String json = mapper.writeValueAsString(item);
                String hash = sha256(json);
                // Duplicate = same record twice in this batch, or already stored earlier.
                if (!seenInBatch.add(hash) || records.existsByPipelineIdAndRecordHash(pipelineId, hash)) {
                    duplicates++;
                    skipped++;
                    continue;
                }
                CollectedRecord record = new CollectedRecord();
                record.setPipeline(pipeline);
                record.setExecution(exec);
                record.setRecordHash(hash);
                record.setDataJson(json);
                records.save(record);
                inserted++;
            }
            exec.setStatus("SUCCESS");
        } catch (Exception e) {
            // API down, timeout, invalid JSON, etc: record the failure honestly
            // in execution history instead of pretending the run worked.
            exec.setStatus("FAILED");
            exec.setErrorMessage(String.valueOf(e.getMessage()));
            failed++;
        }

        exec.setRecordsFetched(fetched);
        exec.setRecordsInserted(inserted);
        exec.setRecordsSkipped(skipped);
        exec.setRecordsFailed(failed);
        exec.setFinishedAt(LocalDateTime.now());
        exec.setDurationMs(System.currentTimeMillis() - start);
        executions.save(exec);

        pipeline.setLastRunAt(LocalDateTime.now());
        pipelines.save(pipeline);

        saveQuality(pipeline, exec, fetched, inserted, invalid, duplicates, missing);
        return exec;
    }

    /**
     * Real APIs return different shapes; this normalises them into records:
     * top-level array (GitHub repos), wrapped array (USGS GeoJSON
     * {"features": [...]}, Open Library {"docs": [...]}, DummyJSON
     * {"products": [...]}), and Open-Meteo hourly time-series, where each
     * variable is a parallel array zipped by timestamp into one record/hour.
     */
    static List<JsonNode> extractItems(JsonNode root) {
        if (root.isArray()) {
            List<JsonNode> list = new ArrayList<>();
            root.forEach(list::add);
            return list;
        }
        for (String key : List.of("features", "docs", "results", "data", "items", "products", "posts")) {
            if (root.has(key) && root.get(key).isArray()) {
                List<JsonNode> list = new ArrayList<>();
                root.get(key).forEach(list::add);
                return list;
            }
        }
        JsonNode hourly = root.get("hourly");
        if (hourly != null && hourly.has("time") && hourly.get("time").isArray()) {
            List<JsonNode> list = new ArrayList<>();
            ObjectMapper json = new ObjectMapper();
            for (int i = 0; i < hourly.get("time").size(); i++) {
                ObjectNode record = json.createObjectNode();
                record.put("latitude", root.path("latitude").asDouble());
                record.put("longitude", root.path("longitude").asDouble());
                record.put("timezone", root.path("timezone").asText());
                int index = i;
                hourly.fields().forEachRemaining(e -> {
                    if (e.getValue().isArray() && index < e.getValue().size()) {
                        record.set(e.getKey(), e.getValue().get(index));
                    }
                });
                list.add(record);
            }
            return list;
        }
        return List.of(root);
    }

    /** Count null or blank fields in one record. */
    static int countMissing(JsonNode node) {
        int count = 0;
        if (node.isObject()) {
            var fields = node.fields();
            while (fields.hasNext()) {
                JsonNode value = fields.next().getValue();
                if (value.isNull() || (value.isTextual() && value.asText().isBlank())) {
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * Quality score 0-100: share of fetched records that were valid and new,
     * minus a small penalty for missing values (capped at 20 points).
     */
    static double qualityScore(int total, int valid, int missing) {
        if (total == 0) return 0;
        double score = Math.max(0, 100.0 * valid / total - Math.min(20, missing));
        return Math.round(score * 10) / 10.0;
    }

    private void saveQuality(Pipeline pipeline, PipelineExecution exec, int total,
                             int valid, int invalid, int duplicates, int missing) {
        DataQualityResult result = new DataQualityResult();
        result.setPipeline(pipeline);
        result.setExecution(exec);
        result.setTotalChecked(total);
        result.setValidRecords(valid);
        result.setInvalidRecords(invalid);
        result.setDuplicateRecords(duplicates);
        result.setMissingValues(missing);
        result.setQualityScore(qualityScore(total, valid, missing));
        StringBuilder suggestions = new StringBuilder();
        if (duplicates > 0) suggestions.append("Duplicates were skipped automatically. ");
        if (missing > 0) suggestions.append("Check source for missing fields.");
        if (suggestions.isEmpty()) suggestions.append("Data looks clean.");
        result.setSuggestions(suggestions.toString().trim());
        quality.save(result);
    }

    static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
