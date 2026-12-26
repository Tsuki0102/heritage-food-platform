package com.heritage.food.knowledge;

public record KnowledgeDocument(
        String id,
        Long foodId,
        String foodName,
        String section,
        String title,
        String content,
        String region,
        String taste,
        String heritageLevel,
        String coverImage
) {
    public String searchableText() {
        return String.join(" ", foodName, section, title, content, region, taste, heritageLevel);
    }
}
