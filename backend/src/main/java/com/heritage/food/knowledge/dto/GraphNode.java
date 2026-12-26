package com.heritage.food.knowledge.dto;

public record GraphNode(
        String id,
        String label,
        String type,
        String description,
        Long foodId,
        int weight
) {
}
