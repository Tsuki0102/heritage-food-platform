package com.heritage.food.recommendation;

import com.heritage.food.dao.FoodMapper;
import com.heritage.food.dao.UserCollectionMapper;
import com.heritage.food.dao.UserMapper;
import com.heritage.food.model.Food;
import com.heritage.food.recommendation.dto.RecommendationRequest;
import com.heritage.food.recommendation.dto.RecommendationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RecommendationServiceTest {
    private FoodMapper foodMapper;
    private RecommendationService service;

    @BeforeEach
    void setUp() {
        foodMapper = mock(FoodMapper.class);
        service = new RecommendationService(foodMapper, mock(UserMapper.class), mock(UserCollectionMapper.class));
    }

    @Test
    void prioritizesExplicitPreferenceAndExplainsEverySignal() {
        when(foodMapper.selectList(null)).thenReturn(List.of(
                food(1L, "北京烤鸭", "北京", "咸香", "4.8", 100, 20),
                food(2L, "四川火锅", "四川", "麻辣", "4.7", 60, 10),
                food(3L, "苏州糕团", "江苏", "清甜", "4.9", 5, 1)
        ));

        RecommendationResponse response = service.recommend(
                new RecommendationRequest(null, "四川", List.of("麻辣"), List.of(), 3));

        assertEquals("四川火锅", response.items().getFirst().name());
        assertEquals(3, response.items().size());
        assertEquals("PREFERENCE_CONTENT_QUALITY_POPULARITY_MMR", response.strategy());
        assertTrue(response.profileSummary().contains("四川"));
        response.items().forEach(item -> {
            assertFalse(item.reasons().isEmpty());
            assertEquals(6, item.signals().size());
            assertTrue(item.matchScore() >= 0 && item.matchScore() <= 100);
        });
    }

    @Test
    void defaultsLimitAndHandlesEmptyCorpus() {
        RecommendationRequest request = new RecommendationRequest(null, null, null, null, null);
        assertEquals(6, request.limit());
        assertTrue(request.tastes().isEmpty());
        when(foodMapper.selectList(null)).thenReturn(List.of());

        RecommendationResponse response = service.recommend(request);

        assertTrue(response.items().isEmpty());
        assertEquals("知识库正在完善", response.profileSummary());
    }

    private Food food(Long id, String name, String region, String taste, String score, int views, int collections) {
        Food food = new Food();
        food.setId(id);
        food.setName(name);
        food.setRegion(region);
        food.setTaste(taste);
        food.setHeritageLevel("国家级");
        food.setAverageScore(new BigDecimal(score));
        food.setViewCount(views);
        food.setCollectionCount(collections);
        food.setCoverImage("/images/test.jpg");
        return food;
    }
}
