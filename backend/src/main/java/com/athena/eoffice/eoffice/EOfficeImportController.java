package com.athena.eoffice.eoffice;

import com.athena.eoffice.common.response.ApiResponse;
import com.athena.eoffice.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/eoffice/import")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "e-Office import")
public class EOfficeImportController {

    private final CsvMovementImporter importer;
    private final IngestPipeline pipeline;
    private final CurrentUser currentUser;

    /**
     * Imports a file-movement report (CSV body, header row required). The column layout is ASSUMED - see
     * docs/EOFFICE_CSV_FORMAT.md. Idempotent: re-importing the same report adds nothing. With {@code dryRun=true} nothing
     * is stored; with {@code strict=true} nothing is stored if any row is invalid.
     */
    @PostMapping(value = "/csv", consumes = {"text/csv", "text/plain"})
    public ApiResponse<Map<String, Object>> importCsv(@RequestBody String csv,
                                                      @RequestParam(defaultValue = "false") boolean dryRun,
                                                      @RequestParam(defaultValue = "false") boolean strict) {
        var parsed = importer.parse(csv);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("formatAssumed", true);
        out.put("rowsRead", parsed.rowsRead());
        out.put("eventsParsed", parsed.events().size());
        out.put("rowErrors", parsed.errors().stream().limit(200).toList());
        out.put("rowErrorCount", parsed.errors().size());
        out.put("dryRun", dryRun);
        boolean skip = dryRun || (strict && !parsed.errors().isEmpty()) || parsed.events().isEmpty();
        out.put("imported", !skip);
        if (!skip) {
            Long actor = currentUser.get().getId();
            Map<String, Object> res = new LinkedHashMap<>();
            for (int i = 0; i < parsed.events().size(); i += IngestionService.MAX_BATCH) {
                List<EOfficeEventDto> part = parsed.events().subList(i, Math.min(parsed.events().size(), i + IngestionService.MAX_BATCH));
                Map<String, Object> r = pipeline.ingest(part, actor, "csv-import");
                r.forEach((k, v) -> { if (v instanceof Integer n && res.get(k) instanceof Integer m) res.put(k, m + n); else res.put(k, v); });
            }
            out.put("ingest", res);
        }
        return ApiResponse.ok(out);
    }
}
