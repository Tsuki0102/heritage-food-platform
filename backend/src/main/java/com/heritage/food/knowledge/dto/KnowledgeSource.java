package com.heritage.food.knowledge.dto;

public record KnowledgeSource(
        String sourceId,
        Long foodId,
        String foodName,
        String section,
        String snippet,
        String url,
        String coverImage,
        double relevance
) {
}
