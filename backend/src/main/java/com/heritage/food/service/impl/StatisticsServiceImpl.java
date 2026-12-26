package com.heritage.food.service.impl;

import com.heritage.food.dao.CommunityCommentMapper;
import com.heritage.food.dao.CommunityPostMapper;
import com.heritage.food.dao.FoodMapper;
import com.heritage.food.dao.StoreMapper;
import com.heritage.food.dao.UserCollectionMapper;
import com.heritage.food.dao.UserMapper;
import com.heritage.food.dao.UserRatingMapper;
import com.heritage.food.model.CommunityComment;
import com.heritage.food.model.CommunityPost;
import com.heritage.food.model.Food;
import com.heritage.food.model.Store;
import com.heritage.food.model.User;
import com.heritage.food.model.UserCollection;
import com.heritage.food.model.UserRating;
import com.heritage.food.service.StatisticsService;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class StatisticsServiceImpl implements StatisticsService {
    private final UserMapper userMapper;
    private final FoodMapper foodMapper;
    private final StoreMapper storeMapper;
    private final CommunityPostMapper postMapper;
    private final CommunityCommentMapper commentMapper;
    private final UserCollectionMapper collectionMapper;
    private final UserRatingMapper ratingMapper;
    private final ZoneId zoneId = ZoneId.systemDefault();

    public StatisticsServiceImpl(UserMapper userMapper, FoodMapper foodMapper, StoreMapper storeMapper,
                                 CommunityPostMapper postMapper, CommunityCommentMapper commentMapper,
                                 UserCollectionMapper collectionMapper, UserRatingMapper ratingMapper) {
        this.userMapper = userMapper;
        this.foodMapper = foodMapper;
        this.storeMapper = storeMapper;
        this.postMapper = postMapper;
        this.commentMapper = commentMapper;
        this.collectionMapper = collectionMapper;
        this.ratingMapper = ratingMapper;
    }

    @Override
    public Map<String, Object> getOverview(String startDate, String endDate) {
        Period period = Period.parse(startDate, endDate, zoneId);
        List<User> users = userMapper.selectList(null);
        List<Food> foods = foodMapper.selectList(null);
        List<Store> stores = storeMapper.selectList(null);
        List<CommunityPost> posts = postMapper.selectList(null);
        List<CommunityComment> comments = commentMapper.selectList(null);
        List<UserCollection> collections = collectionMapper.selectList(null);

        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("totalUsers", users.size());
        overview.put("totalFoods", foods.size());
        overview.put("totalStores", stores.size());
        overview.put("totalPosts", posts.size());
        overview.put("totalComments", comments.size());
        overview.put("totalCollections", collections.size());
        overview.put("userCount", users.size());
        overview.put("foodCount", foods.size());
        overview.put("storeCount", stores.size());
        overview.put("postCount", posts.size());
        overview.put("commentCount", comments.size());
        overview.put("collectionCount", collections.size());

        Map<String, Object> growth = new LinkedHashMap<>();
        growth.put("userGrowthRate", growthRate(users, User::getRegisterTime, period));
        growth.put("foodGrowthRate", growthRate(foods, Food::getCreateTime, period));
        growth.put("storeGrowthRate", growthRate(stores, Store::getCreateTime, period));
        growth.put("postGrowthRate", growthRate(posts, CommunityPost::getCreateTime, period));
        growth.put("commentGrowthRate", growthRate(comments, CommunityComment::getCreateTime, period));
        growth.put("collectionGrowthRate", growthRate(collections, UserCollection::getCollectionTime, period));
        return Map.of("overview", overview, "growthRates", growth, "success", true,
                "period", Map.of("start", period.start.toString(), "end", period.end.toString()));
    }

    @Override
    public List<Map<String, Object>> getUserTrend(String startDate, String endDate) {
        List<User> users = userMapper.selectList(null);
        YearMonth firstMonth = YearMonth.now(zoneId).minusMonths(5);
        long runningCount = users.stream().map(User::getRegisterTime).filter(java.util.Objects::nonNull)
                .filter(date -> YearMonth.from(date.toInstant().atZone(zoneId)).isBefore(firstMonth)).count();
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            YearMonth month = firstMonth.plusMonths(i);
            runningCount += users.stream().map(User::getRegisterTime).filter(java.util.Objects::nonNull)
                    .filter(date -> YearMonth.from(date.toInstant().atZone(zoneId)).equals(month)).count();
            result.add(Map.of("date", month.getMonthValue() + "月", "count", runningCount,
                    "month", month.toString()));
        }
        return result;
    }

    @Override
    public List<Map<String, Object>> getFoodCategory() {
        return foodMapper.selectList(null).stream()
                .collect(Collectors.groupingBy(food -> blankToUnknown(food.getTaste()), Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(entry -> {
                    Map<String, Object> item = new HashMap<>();
                    item.put("category", entry.getKey());
                    item.put("count", entry.getValue());
                    return item;
                }).toList();
    }

    @Override
    public List<Map<String, Object>> getUserRegion() {
        return userMapper.selectList(null).stream()
                .collect(Collectors.groupingBy(user -> blankToUnknown(user.getRegion()), Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(entry -> {
                    Map<String, Object> item = new HashMap<>();
                    item.put("region", entry.getKey());
                    item.put("count", entry.getValue());
                    return item;
                }).toList();
    }

    @Override
    public List<Map<String, Object>> getActivityData() {
        Map<Integer, Long> activity = new HashMap<>();
        postMapper.selectList(null).forEach(post -> incrementHour(activity, post.getCreateTime()));
        commentMapper.selectList(null).forEach(comment -> incrementHour(activity, comment.getCreateTime()));
        List<Map<String, Object>> result = new ArrayList<>();
        for (int hour = 0; hour < 24; hour++) {
            result.add(Map.of("hour", hour, "count", activity.getOrDefault(hour, 0L)));
        }
        return result;
    }

    @Override
    public List<Map<String, Object>> getTopFoods() {
        List<UserRating> ratings = ratingMapper.selectList(null);
        Map<Long, List<UserRating>> ratingsByFood = ratings.stream()
                .collect(Collectors.groupingBy(UserRating::getFoodId));
        return foodMapper.selectList(null).stream()
                .sorted(Comparator.comparingInt((Food food) -> safeInt(food.getCollectionCount())).reversed()
                        .thenComparing(Comparator.comparingInt((Food food) -> safeInt(food.getViewCount())).reversed()))
                .limit(5)
                .map(food -> toTopFood(food, ratingsByFood.getOrDefault(food.getId(), List.of())))
                .toList();
    }

    @Override
    public byte[] exportData(String startDate, String endDate) {
        Map<String, Object> result = getOverview(startDate, endDate);
        @SuppressWarnings("unchecked")
        Map<String, Object> overview = (Map<String, Object>) result.get("overview");
        StringBuilder csv = new StringBuilder("指标,数值\n");
        overview.forEach((key, value) -> csv.append(csv(key)).append(',').append(csv(String.valueOf(value))).append('\n'));
        csv.append("\n热门美食,风味,浏览量,收藏数,评价数\n");
        for (Map<String, Object> food : getTopFoods()) {
            csv.append(csv(String.valueOf(food.get("name")))).append(',')
                    .append(csv(String.valueOf(food.get("category")))).append(',')
                    .append(food.get("views")).append(',').append(food.get("collections")).append(',')
                    .append(food.get("comments")).append('\n');
        }
        byte[] content = csv.toString().getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[content.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(content, 0, withBom, 3, content.length);
        return withBom;
    }

    private Map<String, Object> toTopFood(Food food, List<UserRating> ratings) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", food.getName());
        item.put("category", blankToUnknown(food.getTaste()));
        item.put("views", safeInt(food.getViewCount()));
        item.put("collections", safeInt(food.getCollectionCount()));
        item.put("comments", ratings.size());
        item.put("likes", ratings.stream().filter(rating -> rating.getScore() != null && rating.getScore() >= 4).count());
        return item;
    }

    private <T> double growthRate(List<T> values, Function<T, Object> dateGetter, Period period) {
        long current = values.stream().map(dateGetter).map(this::toInstant).filter(java.util.Objects::nonNull)
                .filter(date -> !date.isBefore(period.start) && date.isBefore(period.end)).count();
        long previous = values.stream().map(dateGetter).map(this::toInstant).filter(java.util.Objects::nonNull)
                .filter(date -> !date.isBefore(period.previousStart) && date.isBefore(period.start)).count();
        if (previous == 0) return current == 0 ? 0 : 100;
        return Math.round((current - previous) * 1000.0 / previous) / 10.0;
    }

    private void incrementHour(Map<Integer, Long> activity, Object value) {
        Instant instant = toInstant(value);
        if (instant != null) {
            int hour = instant.atZone(zoneId).getHour();
            activity.merge(hour, 1L, Long::sum);
        }
    }

    private Instant toInstant(Object value) {
        if (value instanceof Date date) return date.toInstant();
        if (value instanceof LocalDateTime dateTime) return dateTime.atZone(zoneId).toInstant();
        return null;
    }

    private int safeInt(Integer value) {
        return value == null ? 0 : value;
    }

    private String blankToUnknown(String value) {
        return value == null || value.isBlank() ? "未填写" : value;
    }

    private String csv(String value) {
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    private record Period(Instant previousStart, Instant start, Instant end) {
        static Period parse(String startValue, String endValue, ZoneId zoneId) {
            Instant end = parseInstant(endValue, zoneId, Instant.now());
            Instant start = parseInstant(startValue, zoneId, end.minusSeconds(30 * 24 * 3600L));
            if (!start.isBefore(end)) {
                start = end.minusSeconds(30 * 24 * 3600L);
            }
            long duration = java.time.Duration.between(start, end).getSeconds();
            return new Period(start.minusSeconds(duration), start, end);
        }

        private static Instant parseInstant(String value, ZoneId zoneId, Instant defaultValue) {
            if (value == null || value.isBlank()) return defaultValue;
            try {
                return Instant.parse(value);
            } catch (DateTimeParseException ignored) {
                try {
                    return LocalDate.parse(value).atStartOfDay(zoneId).toInstant();
                } catch (DateTimeParseException ignoredAgain) {
                    return defaultValue;
                }
            }
        }
    }
}
