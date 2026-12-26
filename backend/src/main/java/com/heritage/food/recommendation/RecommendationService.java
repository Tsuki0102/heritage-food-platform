package com.heritage.food.recommendation;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.heritage.food.common.ApiException;
import com.heritage.food.dao.FoodMapper;
import com.heritage.food.dao.UserCollectionMapper;
import com.heritage.food.dao.UserMapper;
import com.heritage.food.model.Food;
import com.heritage.food.model.User;
import com.heritage.food.model.UserCollection;
import com.heritage.food.recommendation.dto.RecommendationItem;
import com.heritage.food.recommendation.dto.RecommendationRequest;
import com.heritage.food.recommendation.dto.RecommendationResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class RecommendationService {
    private static final String STRATEGY = "PREFERENCE_CONTENT_QUALITY_POPULARITY_MMR";
    private final FoodMapper foodMapper;
    private final UserMapper userMapper;
    private final UserCollectionMapper collectionMapper;

    public RecommendationService(FoodMapper foodMapper, UserMapper userMapper, UserCollectionMapper collectionMapper) {
        this.foodMapper = foodMapper;
        this.userMapper = userMapper;
        this.collectionMapper = collectionMapper;
    }

    public RecommendationResponse recommend(RecommendationRequest request) {
        List<Food> foods = foodMapper.selectList(null);
        if (foods.isEmpty()) {
            return new RecommendationResponse(STRATEGY, "知识库正在完善", List.of());
        }
        Preference preference = resolvePreference(request);
        double globalMean = foods.stream().map(Food::getAverageScore)
                .filter(score -> score != null && score.doubleValue() > 0)
                .mapToDouble(BigDecimal::doubleValue).average().orElse(4.0);
        double maxPopularity = foods.stream().mapToDouble(this::popularity).max().orElse(1);

        List<Candidate> candidates = foods.stream()
                .map(food -> score(food, preference, foods, globalMean, maxPopularity))
                .sorted(Comparator.comparingDouble(Candidate::score).reversed())
                .toList();
        List<RecommendationItem> selected = diversify(candidates, request.limit());
        return new RecommendationResponse(STRATEGY, preference.summary(), selected);
    }

    private Candidate score(Food food, Preference preference, List<Food> foods, double globalMean, double maxPopularity) {
        double taste = preference.tastes.isEmpty() ? 0.5 : (preference.tastes.contains(food.getTaste()) ? 1 : 0);
        double region = preference.region.isBlank() ? 0.5 : (preference.region.equals(food.getRegion()) ? 1 : 0.15);
        double favorite = preference.favoriteFoodIds.isEmpty() ? 0.5 : favoriteSimilarity(food, preference.favoriteFoodIds, foods);
        double quality = confidenceAdjustedQuality(food, globalMean) / 5.0;
        double popularity = maxPopularity == 0 ? 0 : popularity(food) / maxPopularity;
        double exploration = 1 - popularity;
        double score = 0.28 * taste + 0.14 * region + 0.20 * favorite
                + 0.20 * quality + 0.10 * popularity + 0.08 * exploration;

        List<String> reasons = new ArrayList<>();
        if (taste == 1) reasons.add("符合你偏好的「" + food.getTaste() + "」风味");
        if (region == 1) reasons.add("来自你选择的「" + food.getRegion() + "」");
        if (favorite > 0.65) reasons.add("与你收藏的美食在地域或工艺上相近");
        if (food.getAverageScore() != null && food.getAverageScore().doubleValue() >= 4.7) reasons.add("站内高分口碑");
        if (popularity < 0.35 && quality >= 0.8) reasons.add("高潜力小众寻味选择");
        if (reasons.isEmpty()) reasons.add("用于拓展你的风味探索边界");

        Map<String, Double> signals = new java.util.LinkedHashMap<>();
        signals.put("taste", round(taste));
        signals.put("region", round(region));
        signals.put("favoriteSimilarity", round(favorite));
        signals.put("quality", round(quality));
        signals.put("popularity", round(popularity));
        signals.put("exploration", round(exploration));
        return new Candidate(food, score, reasons, signals);
    }

    private List<RecommendationItem> diversify(List<Candidate> candidates, int limit) {
        List<Candidate> remaining = new ArrayList<>(candidates);
        List<RecommendationItem> result = new ArrayList<>();
        while (!remaining.isEmpty() && result.size() < limit) {
            Candidate best = null;
            double bestAdjusted = Double.NEGATIVE_INFINITY;
            for (Candidate candidate : remaining) {
                double similarity = result.isEmpty() ? 0 : result.stream()
                        .mapToDouble(item -> featureSimilarity(candidate.food, item)).max().orElse(0);
                double adjusted = candidate.score - 0.08 * similarity;
                if (adjusted > bestAdjusted) {
                    bestAdjusted = adjusted;
                    best = candidate;
                }
            }
            if (best == null) break;
            remaining.remove(best);
            List<String> reasons = new ArrayList<>(best.reasons);
            if (bestAdjusted < best.score - 0.02) {
                reasons.add("经 MMR 多样性重排，避免推荐结果同质化");
            }
            result.add(new RecommendationItem(best.food.getId(), best.food.getName(), best.food.getRegion(),
                    best.food.getTaste(), best.food.getHeritageLevel(), best.food.getCoverImage(),
                    best.food.getAverageScore(), (int) Math.round(Math.max(0, bestAdjusted) * 100),
                    reasons.stream().limit(3).toList(), best.signals));
        }
        return result;
    }

    private double featureSimilarity(Food food, RecommendationItem selected) {
        double similarity = 0;
        if (java.util.Objects.equals(food.getRegion(), selected.region())) similarity += 0.5;
        if (java.util.Objects.equals(food.getTaste(), selected.taste())) similarity += 0.5;
        return similarity;
    }

    private double favoriteSimilarity(Food candidate, Set<Long> favoriteIds, List<Food> foods) {
        return foods.stream().filter(food -> favoriteIds.contains(food.getId()))
                .mapToDouble(favorite -> {
                    double score = 0;
                    if (java.util.Objects.equals(candidate.getRegion(), favorite.getRegion())) score += 0.45;
                    if (java.util.Objects.equals(candidate.getTaste(), favorite.getTaste())) score += 0.45;
                    if (java.util.Objects.equals(candidate.getHeritageLevel(), favorite.getHeritageLevel())) score += 0.1;
                    return score;
                }).max().orElse(0.5);
    }

    private double confidenceAdjustedQuality(Food food, double globalMean) {
        double average = food.getAverageScore() == null || food.getAverageScore().doubleValue() <= 0
                ? globalMean : food.getAverageScore().doubleValue();
        int views = food.getViewCount() == null ? 0 : Math.max(0, food.getViewCount());
        double confidence = Math.min(0.85, Math.log1p(views) / Math.log(301));
        return globalMean * (1 - confidence) + average * confidence;
    }

    private double popularity(Food food) {
        int views = food.getViewCount() == null ? 0 : Math.max(0, food.getViewCount());
        int collections = food.getCollectionCount() == null ? 0 : Math.max(0, food.getCollectionCount());
        return Math.log1p(views + collections * 4.0);
    }

    private Preference resolvePreference(RecommendationRequest request) {
        User user = null;
        if (request.userId() != null) {
            user = userMapper.selectById(request.userId());
            if (user == null) throw ApiException.notFound("用户不存在");
        }
        Set<String> tastes = new LinkedHashSet<>(request.tastes());
        if (user != null && user.getTasteTags() != null) {
            java.util.Arrays.stream(user.getTasteTags().split("[,，、]"))
                    .map(String::trim).filter(value -> !value.isEmpty()).forEach(tastes::add);
        }
        String region = request.region() == null || request.region().isBlank()
                ? (user == null || user.getRegion() == null ? "" : user.getRegion()) : request.region();
        Set<Long> favorites = new LinkedHashSet<>(request.favoriteFoodIds());
        if (user != null) {
            List<UserCollection> collections = collectionMapper.selectList(new QueryWrapper<UserCollection>()
                    .eq("user_id", user.getId()).eq("collection_type", 1)
                    .orderByDesc("collection_time").last("LIMIT 10"));
            collections.forEach(collection -> favorites.add(collection.getObjectId()));
        }
        String summary = (region.isBlank() ? "不限地域" : region) + " · "
                + (tastes.isEmpty() ? "开放风味探索" : String.join(" / ", tastes));
        return new Preference(region, tastes, favorites, summary);
    }

    private double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    private record Preference(String region, Set<String> tastes, Set<Long> favoriteFoodIds, String summary) { }
    private record Candidate(Food food, double score, List<String> reasons, Map<String, Double> signals) { }
}
