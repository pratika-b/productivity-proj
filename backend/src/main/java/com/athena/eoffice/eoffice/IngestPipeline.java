package com.athena.eoffice.eoffice;

import com.athena.eoffice.productivity.ScoreService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ingest, then (if enabled) incrementally rescore only the scores the new events can have changed. Late and
 * out-of-order events take the same path: replay is order-independent, so rescoring the affected scores equals a full
 * recompute (verified in tests and in the late-event benchmark).
 */
@Service
@RequiredArgsConstructor
public class IngestPipeline {
    private final IngestionService ingestion;
    private final ScoreService scoreService;
    private final ObjectMapper mapper;
    @Value("${app.scoring.rescore-on-ingest:true}") private boolean rescoreOnIngest;

    public Map<String, Object> ingest(List<EOfficeEventDto> batch, Long actorId, String source) {
        var outcome = ingestion.ingestDetailed(batch, actorId, source);
        Map<String, Object> out = new LinkedHashMap<>(mapper.convertValue(outcome.result(), new TypeReference<Map<String, Object>>() { }));
        if (rescoreOnIngest && !outcome.touchedWorkItems().isEmpty()) out.put("rescore", scoreService.rescoreAffected(outcome.touchedWorkItems(), actorId));
        return out;
    }
}
