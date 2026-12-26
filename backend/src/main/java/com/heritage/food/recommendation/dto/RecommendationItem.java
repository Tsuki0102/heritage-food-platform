package com.heritage.food.recommendation.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record RecommendationItem(
        Long id,
        String name,
        String region,
        String taste,
        String heritageLevel,
        String coverImage,
        BigDecimal averageScore,
        int matchScore,
        List<String> reasons,
        Map<String, Double> signals
) {
}
