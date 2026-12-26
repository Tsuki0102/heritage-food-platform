package com.heritage.food.knowledge;

import com.heritage.food.dao.FoodMapper;
import com.heritage.food.knowledge.dto.KnowledgeAskRequest;
import com.heritage.food.knowledge.dto.KnowledgeAskResponse;
import com.heritage.food.knowledge.dto.KnowledgeGraphResponse;
import com.heritage.food.knowledge.dto.KnowledgeSource;
import com.heritage.food.knowledge.dto.KnowledgeStatsResponse;
import com.heritage.food.model.Food;
import com.heritage.food.service.llm.HeritageLlmClient;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class KnowledgeService {
    private static final Logger log = LoggerFactory.getLogger(KnowledgeService.class);
    private static final String RETRIEVAL_MODE = "HYBRID_BM25_VECTOR_RRF";
    private final FoodMapper foodMapper;
    private final HybridRetriever retriever;
    private final KnowledgeGraphService graphService;
    private final HeritageLlmClient llmClient;
    private final MeterRegistry meterRegistry;
    private volatile Corpus corpus;

    public KnowledgeService(FoodMapper foodMapper, HybridRetriever retriever, KnowledgeGraphService graphService,
                            HeritageLlmClient llmClient, MeterRegistry meterRegistry) {
        this.foodMapper = foodMapper;
        this.retriever = retriever;
        this.graphService = graphService;
        this.llmClient = llmClient;
        this.meterRegistry = meterRegistry;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        try {
            refreshIndex();
            log.info("Heritage knowledge index ready: documents={}", corpus.index.documentCount());
        } catch (Exception exception) {
            log.warn("Knowledge index warm-up deferred: {}", exception.getMessage());
        }
    }

    public synchronized Corpus refreshIndex() {
        List<Food> foods = foodMapper.selectList(null);
        List<KnowledgeDocument> documents = new ArrayList<>();
        for (Food food : foods) {
            documents.addAll(toDocuments(food));
        }
        corpus = new Corpus(retriever.buildIndex(documents), foods.size());
        meterRegistry.counter("heritage.knowledge.index.refreshes").increment();
        return corpus;
    }

    public KnowledgeAskResponse ask(KnowledgeAskRequest request) {
        long started = System.nanoTime();
        Corpus current = getCorpus();
        List<HybridRetriever.RetrievedDocument> retrieved = retriever.search(current.index, request.question().trim(), 4);
        List<KnowledgeSource> sources = retrieved.stream().map(this::toSource).toList();
        String answer;
        String mode;
        if (sources.isEmpty()) {
            answer = "站内知识库暂未找到足够相关的档案。可以尝试输入具体美食名称，或询问“起源”“食材”“制作工艺”。";
            mode = "NO_MATCH";
        } else if (llmClient.isEnabled()) {
            try {
                answer = generateGroundedAnswer(request.question(), retrieved);
                mode = "LLM_RAG";
            } catch (Exception exception) {
                log.warn("Grounded generation failed, using extractive fallback: {}", exception.getMessage());
                answer = extractiveAnswer(retrieved);
                mode = "EXTRACTIVE_RAG_FALLBACK";
            }
        } else {
            answer = extractiveAnswer(retrieved);
            mode = "EXTRACTIVE_RAG";
        }
        long latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        meterRegistry.counter("heritage.knowledge.ask", "mode", mode).increment();
        Timer.builder("heritage.knowledge.ask.latency").tag("mode", mode)
                .register(meterRegistry).record(latencyMs, TimeUnit.MILLISECONDS);
        return new KnowledgeAskResponse(request.question(), answer, mode, RETRIEVAL_MODE, !sources.isEmpty(),
                MDC.get("traceId"), latencyMs, Instant.now(), sources);
    }

    public KnowledgeGraphResponse graph(Long foodId) {
        return graphService.build(foodMapper.selectList(null), foodId);
    }

    public KnowledgeStatsResponse stats() {
        Corpus current = getCorpus();
        return new KnowledgeStatsResponse(current.foodCount, current.index.documentCount(),
                current.index.builtAt(), RETRIEVAL_MODE);
    }

    private Corpus getCorpus() {
        Corpus current = corpus;
        if (current == null) {
            synchronized (this) {
                if (corpus == null) {
                    refreshIndex();
                }
                current = corpus;
            }
        }
        return current;
    }

    private List<KnowledgeDocument> toDocuments(Food food) {
        String overview = food.getName() + "，发源于" + safe(food.getRegion()) + "，风味特点为" + safe(food.getTaste())
                + "，非遗项目级别：" + safe(food.getHeritageLevel()) + "。";
        return List.of(
                document(food, "overview", "美食档案", overview),
                document(food, "history", "起源历史", food.getHistory()),
                document(food, "ingredients", "食材组成", food.getIngredients()),
                document(food, "process", "传统工艺", food.getProcess())
        );
    }

    private KnowledgeDocument document(Food food, String section, String title, String content) {
        return new KnowledgeDocument("food-" + food.getId() + "-" + section, food.getId(), food.getName(), section,
                food.getName() + " · " + title, safe(content), safe(food.getRegion()), safe(food.getTaste()),
                safe(food.getHeritageLevel()), food.getCoverImage());
    }

    private KnowledgeSource toSource(HybridRetriever.RetrievedDocument retrieved) {
        KnowledgeDocument document = retrieved.document();
        return new KnowledgeSource(document.id(), document.foodId(), document.foodName(), document.title(),
                excerpt(document.content(), 220), "/food/" + document.foodId(), document.coverImage(), retrieved.score());
    }

    private String generateGroundedAnswer(String question, List<HybridRetriever.RetrievedDocument> documents) {
        StringBuilder context = new StringBuilder();
        for (int i = 0; i < documents.size(); i++) {
            KnowledgeDocument document = documents.get(i).document();
            context.append("[S").append(i + 1).append("] ")
                    .append(document.title()).append("：").append(document.content()).append('\n');
        }
        String system = "你是严谨的非遗美食知识助手。只能依据用户提供的站内资料回答，不得补充资料之外的历史、非遗等级或功效。" +
                "每个关键事实后用[S1][S2]标注来源；资料不足时明确说不知道。回答控制在350字内，结构清晰。";
        String user = "站内资料：\n" + context + "\n用户问题：" + question;
        return llmClient.complete(system, user);
    }

    private String extractiveAnswer(List<HybridRetriever.RetrievedDocument> documents) {
        StringBuilder answer = new StringBuilder("依据站内非遗美食档案，为你找到以下内容（检索归纳，非大模型生成）：\n");
        int count = Math.min(2, documents.size());
        for (int i = 0; i < count; i++) {
            KnowledgeDocument document = documents.get(i).document();
            answer.append("\n【").append(document.title()).append("】[S").append(i + 1).append("]\n")
                    .append(excerpt(document.content(), 260)).append('\n');
        }
        answer.append("\n你可以打开下方来源卡片，核对完整档案。");
        return answer.toString();
    }

    private String excerpt(String value, int maxLength) {
        String text = safe(value).replaceAll("\\s+", " ").trim();
        return text.length() <= maxLength ? text : text.substring(0, maxLength) + "…";
    }

    private String safe(String value) {
        return value == null || value.isBlank() ? "档案暂未收录" : value;
    }

    public record Corpus(HybridRetriever.Index index, int foodCount) { }
}
