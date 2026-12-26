package com.heritage.food.knowledge.dto;

import java.time.Instant;
import java.util.List;

public record KnowledgeAskResponse(
        String question,
        String answer,
        String generationMode,
        String retrievalMode,
        boolean grounded,
        String traceId,
        long latencyMs,
        Instant answeredAt,
        List<KnowledgeSource> sources
) {
}
