package com.intelliflow.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.intelliflow.entity.DataQualityResult;
import com.intelliflow.entity.Pipeline;
import com.intelliflow.entity.PipelineExecution;
import com.intelliflow.repository.CollectedRecordRepository;
import com.intelliflow.repository.DataQualityResultRepository;
import com.intelliflow.repository.PipelineExecutionRepository;
import com.intelliflow.repository.PipelineRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for the processing engine. The external API is mocked with a
 * fixed JSON payload shaped like the real sample APIs, so these tests prove
 * cleaning/dedupe/quality logic without needing the internet.
 * (The real USGS run is verified separately - see README checklist.)
 */
class ProcessingEngineTest {

    private PipelineRepository pipelines;
    private PipelineExecutionRepository executions;
    private CollectedRecordRepository records;
    private DataQualityResultRepository quality;
    private RestTemplate http;
    private ProcessingEngine engine;
    private Pipeline pipeline;

    @BeforeEach
    void setUp() {
        pipelines = mock(PipelineRepository.class);
        executions = mock(PipelineExecutionRepository.class);
        records = mock(CollectedRecordRepository.class);
        quality = mock(DataQualityResultRepository.class);
        http = mock(RestTemplate.class);
        engine = new ProcessingEngine(pipelines, executions, records, quality, http);

        pipeline = new Pipeline();
        pipeline.setName("USGS Earthquakes");
        pipeline.setApiUrl("https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson");
        pipeline.setHttpMethod("GET");
        when(pipelines.findById(1L)).thenReturn(Optional.of(pipeline));
        when(records.existsByPipelineIdAndRecordHash(eq(1L), anyString())).thenReturn(false);
    }

    private void stubApiResponse(String json) {
        when(http.exchange(eq("https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson"), eq(HttpMethod.GET),
                any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok(json));
    }

    @Test
    void runInsertsValidRecordsAndComputesQuality() {
        // USGS GeoJSON shape: {"features":[...]}; 4 fetched: 2 unique
        // valid, 1 exact duplicate, 1 empty/invalid.
        stubApiResponse("""
                {"type":"FeatureCollection","features":[
                 {"id":"us1","properties":{"mag":5.1,"place":"California"}},
                 {"id":"us2","properties":{"mag":4.8,"place":"Alaska"}},
                 {"id":"us1","properties":{"mag":5.1,"place":"California"}},
                 {}]}
                """);

        PipelineExecution exec = engine.run(1L);

        assertEquals("SUCCESS", exec.getStatus());
        assertEquals(4, exec.getRecordsFetched());
        assertEquals(2, exec.getRecordsInserted());
        assertEquals(1, exec.getRecordsSkipped()); // duplicate
        assertEquals(1, exec.getRecordsFailed());  // empty object
        verify(records, times(2)).save(any());

        ArgumentCaptor<DataQualityResult> captor = ArgumentCaptor.forClass(DataQualityResult.class);
        verify(quality).save(captor.capture());
        DataQualityResult q = captor.getValue();
        assertEquals(4, q.getTotalChecked());
        assertEquals(2, q.getValidRecords());
        assertEquals(1, q.getInvalidRecords());
        assertEquals(1, q.getDuplicateRecords());
        assertEquals(50.0, q.getQualityScore()); // 2 of 4 valid, no missing values
    }

    @Test
    void runHandlesWrappedResultsArrayAndMissingValues() {
        // Wrapped shape {"results":[...]}; one record has null + blank fields.
        stubApiResponse("""
                {"results":[{"name":"Asha","email":"asha@example.com"},
                            {"name":null,"email":""}]}
                """);

        PipelineExecution exec = engine.run(1L);

        assertEquals("SUCCESS", exec.getStatus());
        assertEquals(2, exec.getRecordsFetched());
        assertEquals(2, exec.getRecordsInserted());

        ArgumentCaptor<DataQualityResult> captor = ArgumentCaptor.forClass(DataQualityResult.class);
        verify(quality).save(captor.capture());
        assertEquals(2, captor.getValue().getMissingValues());
        assertEquals(98.0, captor.getValue().getQualityScore()); // 100 - 2 missing
    }

    @Test
    void runRecordsFailureWhenApiIsDown() {
        when(http.exchange(anyString(), eq(HttpMethod.GET), any(), eq(String.class)))
                .thenThrow(new RuntimeException("Connection refused"));

        PipelineExecution exec = engine.run(1L);

        assertEquals("FAILED", exec.getStatus());
        assertTrue(exec.getErrorMessage().contains("Connection refused"));
        assertEquals(0, exec.getRecordsInserted());
    }

    @Test
    void extractItemsSupportsArrayAndWrappedShapes() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        assertEquals(2, ProcessingEngine.extractItems(
                mapper.readTree("[{\"id\":1},{\"id\":2}]")).size());
        assertEquals(1, ProcessingEngine.extractItems(
                mapper.readTree("{\"results\":[{\"id\":1}]}")).size());
        assertEquals(1, ProcessingEngine.extractItems(
                mapper.readTree("{\"id\":1}")).size());
        // USGS GeoJSON + Open Library wrapped shapes.
        assertEquals(2, ProcessingEngine.extractItems(mapper.readTree(
                "{\"features\":[{\"id\":\"a\"},{\"id\":\"b\"}]}")).size());
        assertEquals(1, ProcessingEngine.extractItems(mapper.readTree(
                "{\"docs\":[{\"title\":\"Data Engineering\"}]}")).size());
        // Open-Meteo hourly parallel arrays zip into one record per hour.
        var hourly = ProcessingEngine.extractItems(mapper.readTree(
                "{\"latitude\":12.97,\"longitude\":77.59,\"timezone\":\"Asia/Kolkata\","
                + "\"hourly\":{\"time\":[\"2026-12-31T00:00\",\"2026-12-31T01:00\"],"
                + "\"temperature_2m\":[21.5,21.0]}}"));
        assertEquals(2, hourly.size());
        assertEquals(21.5, hourly.get(0).get("temperature_2m").asDouble());
        assertEquals("2026-12-31T01:00", hourly.get(1).get("time").asText());
    }

    @Test
    void qualityScoreEdgeCases() {
        assertEquals(0, ProcessingEngine.qualityScore(0, 0, 0));
        assertEquals(100.0, ProcessingEngine.qualityScore(10, 10, 0));
        assertEquals(80.0, ProcessingEngine.qualityScore(10, 10, 50)); // missing penalty capped at 20
    }
}
