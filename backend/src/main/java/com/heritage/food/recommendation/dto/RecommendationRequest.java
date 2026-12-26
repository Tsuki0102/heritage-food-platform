package com.heritage.food.recommendation.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.List;

public record RecommendationRequest(
        Long userId,
        @Size(max = 30) String region,
        @Size(max = 5) List<@Size(max = 20) String> tastes,
        @Size(max = 10) List<Long> favoriteFoodIds,
        @Min(1) @Max(12) Integer limit
) {
    public RecommendationRequest {
        tastes = tastes == null ? List.of() : List.copyOf(tastes);
        favoriteFoodIds = favoriteFoodIds == null ? List.of() : List.copyOf(favoriteFoodIds);
        limit = limit == null ? 6 : limit;
    }
}
