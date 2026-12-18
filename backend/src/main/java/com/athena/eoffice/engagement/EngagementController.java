package com.athena.eoffice.engagement;

import com.athena.eoffice.common.response.ApiResponse;
import com.athena.eoffice.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/surveys")
@RequiredArgsConstructor
@Tag(name = "Engagement surveys")
public class EngagementController {

    public record RespondRequest(List<EngagementService.AnswerInput> answers) { }

    private final EngagementService service;
    private final SurveyRepository surveys;
    private final SurveyQuestionRepository questions;
    private final CurrentUser currentUser;

    @PostMapping
    public ResponseEntity<ApiResponse<Survey>> create(@RequestBody EngagementService.CreateSurvey req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Survey created", service.create(req, currentUser.get())));
    }

    @GetMapping
    public ApiResponse<List<Survey>> list() { return ApiResponse.ok(surveys.findAll()); }

    @GetMapping("/{id}/questions")
    public ApiResponse<List<SurveyQuestion>> listQuestions(@PathVariable Long id) {
        return ApiResponse.ok(questions.findBySurveyIdOrderByOrderIndexAsc(id));
    }

    @PostMapping("/{id}/close")
    public ApiResponse<Survey> close(@PathVariable Long id) { return ApiResponse.ok(service.close(id, currentUser.get())); }

    @PostMapping("/{id}/responses")
    public ResponseEntity<ApiResponse<Void>> respond(@PathVariable Long id, @RequestBody RespondRequest req) {
        service.respond(id, req.answers(), currentUser.get());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Response recorded"));
    }

    /** Aggregates only; groups under the minimum size are returned as {@code suppressed:true} with no numbers. */
    @GetMapping("/{id}/results")
    public ApiResponse<List<EngagementService.GroupResult>> results(
            @PathVariable Long id, @RequestParam(defaultValue = "TEAM") EngagementService.GroupBy groupBy) {
        return ApiResponse.ok(service.results(id, groupBy, currentUser.get()));
    }
}
