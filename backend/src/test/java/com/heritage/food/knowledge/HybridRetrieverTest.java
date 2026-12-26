package com.heritage.food.knowledge;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HybridRetrieverTest {
    private final HybridRetriever retriever = new HybridRetriever();

    @Test
    void ranksRequestedFoodAndSectionFirst() {
        HybridRetriever.Index index = retriever.buildIndex(List.of(
                document("food-1-history", "北京烤鸭", "history", "北京烤鸭的起源与果木挂炉烤制历史。"),
                document("food-2-history", "四川火锅", "history", "四川火锅与码头饮食文化。"),
                document("food-1-process", "北京烤鸭", "process", "打气、烫坯、挂糖色、晾坯与果木烤制。")
        ));

        List<HybridRetriever.RetrievedDocument> results = retriever.search(index, "北京烤鸭由来", 2);

        assertFalse(results.isEmpty());
        assertEquals("food-1-history", results.getFirst().document().id());
        assertEquals(1.0, results.getFirst().score());
        assertTrue(results.getFirst().bm25() > 0);
    }

    @Test
    void handlesChineseNgramsAndEmptyQueries() {
        List<String> terms = retriever.tokenize("北京烤鸭");
        assertTrue(terms.contains("北京"));
        assertTrue(terms.contains("京烤"));
        assertTrue(terms.contains("鸭"));

        HybridRetriever.Index index = retriever.buildIndex(List.of(
                document("food-1", "北京烤鸭", "美食档案", "皮酥肉嫩")
        ));
        assertTrue(retriever.search(index, "  ", 5).isEmpty());
        assertTrue(retriever.search(index, null, 5).isEmpty());
        assertTrue(retriever.search(index, "北京", 0).isEmpty());
    }

    @Test
    void usesQuestionIntentToPrioritizeProcessKnowledge() {
        HybridRetriever.Index index = retriever.buildIndex(List.of(
                document("food-1-history", "北京烤鸭", "history", "北京烤鸭的起源与果木挂炉烤制历史。"),
                document("food-1-ingredients", "北京烤鸭", "ingredients", "鸭子、调料。"),
                document("food-1-process", "北京烤鸭", "process", "打气、烫坯、挂糖色、晾坯与果木烤制。"),
                document("food-2-process", "红豆小笼包", "process", "制皮、包豆沙馅、蒸制。")
        ));

        List<HybridRetriever.RetrievedDocument> results = retriever.search(index, "北京烤鸭怎么制作？", 4);

        assertEquals(1, results.size());
        assertEquals("process", results.getFirst().document().section());
    }

    private KnowledgeDocument document(String id, String name, String section, String content) {
        return new KnowledgeDocument(id, 1L, name, section, name + " · " + section,
                content, "北京", "咸香", "国家级", "/images/test.jpg");
    }
}
