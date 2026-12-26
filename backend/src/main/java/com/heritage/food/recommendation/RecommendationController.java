package com.heritage.food.recommendation;

import com.heritage.food.common.RateLimitService;
import com.heritage.food.recommendation.dto.RecommendationRequest;
import com.heritage.food.recommendation.dto.RecommendationResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/recommendations")
public class RecommendationController {
    private final RecommendationService recommendationService;
    private final RateLimitService rateLimitService;

    public RecommendationController(RecommendationService recommendationService, RateLimitService rateLimitService) {
        this.recommendationService = recommendationService;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping
    public RecommendationResponse recommend(@Valid @RequestBody RecommendationRequest request,
                                            HttpServletRequest servletRequest) {
        rateLimitService.checkMinuteLimit("recommendation:" + servletRequest.getRemoteAddr(), 30);
        return recommendationService.recommend(request);
    }
}
