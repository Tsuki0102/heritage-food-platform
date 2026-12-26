package com.heritage.food.knowledge.dto;

import java.time.Instant;

public record KnowledgeStatsResponse(
        int foodCount,
        int documentCount,
        Instant indexedAt,
        String retrievalStrategy
) {
}
