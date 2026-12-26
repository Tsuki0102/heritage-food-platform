package com.heritage.food.knowledge;

import com.heritage.food.common.ApiException;
import com.heritage.food.knowledge.dto.GraphEdge;
import com.heritage.food.knowledge.dto.GraphNode;
import com.heritage.food.knowledge.dto.KnowledgeGraphResponse;
import com.heritage.food.model.Food;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class KnowledgeGraphService {
    public KnowledgeGraphResponse build(List<Food> allFoods, Long focusedFoodId) {
        if (allFoods == null || allFoods.isEmpty()) {
            return new KnowledgeGraphResponse(List.of(), List.of(), 0, focusedFoodId);
        }
        Food focused = focusedFoodId == null ? null : allFoods.stream()
                .filter(food -> focusedFoodId.equals(food.getId())).findFirst()
                .orElseThrow(() -> ApiException.notFound("美食档案不存在"));
        List<Food> selected = selectFoods(allFoods, focused);
        Map<String, GraphNode> nodes = new LinkedHashMap<>();
        Map<String, GraphEdge> edges = new LinkedHashMap<>();

        for (Food food : selected) {
            String foodNode = "food:" + food.getId();
            addNode(nodes, new GraphNode(foodNode, value(food.getName()), "food",
                    excerpt(food.getHistory(), 100), food.getId(), 16));
            if (notBlank(food.getRegion())) {
                String regionNode = "region:" + food.getRegion();
                addNode(nodes, new GraphNode(regionNode, food.getRegion(), "region", "美食发源地", null, 10));
                addEdge(edges, foodNode, regionNode, "ORIGIN", "发源于");
            }
            if (notBlank(food.getTaste())) {
                String tasteNode = "taste:" + food.getTaste();
                addNode(nodes, new GraphNode(tasteNode, food.getTaste(), "taste", "风味标签", null, 8));
                addEdge(edges, foodNode, tasteNode, "FLAVOR", "风味为");
            }
            if (notBlank(food.getHeritageLevel())) {
                String heritageNode = "heritage:" + food.getHeritageLevel();
                addNode(nodes, new GraphNode(heritageNode, food.getHeritageLevel(), "heritage", "非遗项目级别", null, 9));
                addEdge(edges, foodNode, heritageNode, "HERITAGE_LEVEL", "项目级别");
            }
        }
        if (focused != null) {
            addFocusedDetails(nodes, edges, focused);
        }
        return new KnowledgeGraphResponse(List.copyOf(nodes.values()), List.copyOf(edges.values()),
                selected.size(), focusedFoodId);
    }

    private List<Food> selectFoods(List<Food> foods, Food focused) {
        if (focused == null) {
            return foods.stream().limit(24).toList();
        }
        List<Food> selected = new ArrayList<>();
        selected.add(focused);
        foods.stream()
                .filter(food -> !food.getId().equals(focused.getId()))
                .filter(food -> food.getRegion().equals(focused.getRegion()) || food.getTaste().equals(focused.getTaste()))
                .limit(11)
                .forEach(selected::add);
        return selected;
    }

    private void addFocusedDetails(Map<String, GraphNode> nodes, Map<String, GraphEdge> edges, Food food) {
        String foodNode = "food:" + food.getId();
        List<String> ingredients = split(food.getIngredients());
        for (int i = 0; i < Math.min(ingredients.size(), 8); i++) {
            String ingredient = ingredients.get(i);
            String id = "ingredient:" + ingredient;
            addNode(nodes, new GraphNode(id, ingredient, "ingredient", food.getName() + "的食材", null, 5));
            addEdge(edges, foodNode, id, "INGREDIENT", "选用");
        }
        List<String> steps = split(food.getProcess());
        for (int i = 0; i < Math.min(steps.size(), 6); i++) {
            String id = "process:" + food.getId() + ":" + (i + 1);
            addNode(nodes, new GraphNode(id, (i + 1) + ". " + steps.get(i), "process", "传统工艺步骤", null, 5));
            addEdge(edges, foodNode, id, "PROCESS_STEP", "工序 " + (i + 1));
        }
    }

    private List<String> split(String value) {
        if (!notBlank(value)) {
            return List.of();
        }
        return java.util.Arrays.stream(value.replaceAll("\\d+[.、]", ",").split("[,，、;；\\n]+"))
                .map(String::trim).filter(item -> !item.isEmpty() && item.length() <= 30).distinct().toList();
    }

    private void addNode(Map<String, GraphNode> nodes, GraphNode node) {
        nodes.putIfAbsent(node.id(), node);
    }

    private void addEdge(Map<String, GraphEdge> edges, String source, String target, String relation, String label) {
        GraphEdge edge = new GraphEdge(source, target, relation, label);
        edges.putIfAbsent(source + target + relation, edge);
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private String value(String value) {
        return notBlank(value) ? value : "未命名档案";
    }

    private String excerpt(String value, int maxLength) {
        if (!notBlank(value)) {
            return "站内非遗美食档案";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength) + "…";
    }
}
