package com.graso.anitrack.recommendation.controller;

import com.graso.anitrack.recommendation.controller.dto.RecommendationsResponse;
import com.graso.anitrack.recommendation.service.RecommendationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/recommendations")
@AllArgsConstructor
@Validated
public class RecommendationController {

    private final RecommendationService recommendationService;

    @GetMapping("")
    public ResponseEntity<RecommendationsResponse> getRecommendations(
            @CookieValue("access_token") String token,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int cant) {
        return ResponseEntity.ok(RecommendationsResponse.from(recommendationService.getRecommendations(token, cant)));
    }
}
