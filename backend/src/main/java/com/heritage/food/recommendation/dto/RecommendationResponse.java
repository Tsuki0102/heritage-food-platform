package com.heritage.food.recommendation.dto;

import java.util.List;

public record RecommendationResponse(
        String strategy,
        String profileSummary,
        List<RecommendationItem> items
) {
}
