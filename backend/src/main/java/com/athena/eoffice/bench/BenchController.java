package com.athena.eoffice.bench;

import com.athena.eoffice.common.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Benchmark endpoints; only registered when {@code app.bench.enabled=true}. Never enable in production. */
@RestController
@RequestMapping("/bench")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@ConditionalOnProperty(prefix = "app.bench", name = "enabled", havingValue = "true")
public class BenchController {

    private final BenchSeeder seeder;
    private final DetectionExperiment detection;
    private final LateEventExperiment lateEvents;
    private final AttributionExperiment attribution;

    @PostMapping("/seed")
    public ApiResponse<Map<String, Object>> seed(@RequestParam int employees,
                                                 @RequestParam(defaultValue = "6") int filesPerEmployee,
                                                 @RequestParam(defaultValue = "42") long seed) {
        return ApiResponse.ok(seeder.seed(employees, filesPerEmployee, seed));
    }

    @PostMapping("/detection")
    public ApiResponse<Map<String, Object>> detection(@RequestParam(defaultValue = "500") int cohortSize,
                                                      @RequestParam(defaultValue = "6") int periods,
                                                      @RequestParam(defaultValue = "0.10") double dropFraction,
                                                      @RequestParam(defaultValue = "0.10,0.20,0.30,0.40,0.50") List<Double> magnitudes,
                                                      @RequestParam(defaultValue = "1") long seed) {
        return ApiResponse.ok(detection.run(cohortSize, periods, dropFraction, magnitudes, seed));
    }

    /** Late/out-of-order events on the seeded database: incremental rescoring vs full recompute. */
    @PostMapping("/late-events")
    public ApiResponse<Map<String, Object>> lateEvents(@RequestParam(defaultValue = "1,10,100,1000") List<Integer> batches,
                                                       @RequestParam(defaultValue = "1") long seed) {
        return ApiResponse.ok(lateEvents.run(batches, seed));
    }

    /** Dwell-time attribution error: replay vs current-assignee, against simulated ground truth. */
    @PostMapping("/attribution")
    public ApiResponse<Map<String, Object>> attribution(@RequestParam(defaultValue = "300") int employees,
                                                        @RequestParam(defaultValue = "3000") int files,
                                                        @RequestParam(defaultValue = "0.1,0.3,0.5") List<Double> forwardProbs,
                                                        @RequestParam(defaultValue = "1") long seed) {
        return ApiResponse.ok(attribution.run(employees, files, forwardProbs, seed));
    }
}
