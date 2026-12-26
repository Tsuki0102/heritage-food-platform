package com.heritage.food.knowledge.dto;

import java.util.List;

public record KnowledgeGraphResponse(
        List<GraphNode> nodes,
        List<GraphEdge> edges,
        int foodCount,
        Long focusedFoodId
) {
}
