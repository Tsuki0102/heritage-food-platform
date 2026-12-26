package com.heritage.food.knowledge;

import com.heritage.food.common.RateLimitService;
import com.heritage.food.knowledge.dto.KnowledgeAskRequest;
import com.heritage.food.knowledge.dto.KnowledgeAskResponse;
import com.heritage.food.knowledge.dto.KnowledgeGraphResponse;
import com.heritage.food.knowledge.dto.KnowledgeStatsResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/knowledge")
public class KnowledgeController {
    private final KnowledgeService knowledgeService;
    private final RateLimitService rateLimitService;

    public KnowledgeController(KnowledgeService knowledgeService, RateLimitService rateLimitService) {
        this.knowledgeService = knowledgeService;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping("/ask")
    public KnowledgeAskResponse ask(@Valid @RequestBody KnowledgeAskRequest request, HttpServletRequest servletRequest) {
        rateLimitService.checkMinuteLimit("knowledge:" + servletRequest.getRemoteAddr(), 20);
        return knowledgeService.ask(request);
    }

    @GetMapping("/graph")
    public KnowledgeGraphResponse graph(@RequestParam(required = false) Long foodId) {
        return knowledgeService.graph(foodId);
    }

    @GetMapping("/stats")
    public KnowledgeStatsResponse stats() {
        return knowledgeService.stats();
    }
}
