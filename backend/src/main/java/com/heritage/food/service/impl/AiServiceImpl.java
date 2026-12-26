package com.heritage.food.service.impl;

import com.heritage.food.service.AiService;
import com.heritage.food.service.llm.HeritageLlmClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class AiServiceImpl implements AiService {
    private static final Logger log = LoggerFactory.getLogger(AiServiceImpl.class);
    private final HeritageLlmClient llmClient;

    public AiServiceImpl(HeritageLlmClient llmClient) {
        this.llmClient = llmClient;
    }

    @Override
    public String explainFood(String foodName) {
        if (foodName == null || foodName.isBlank()) {
            return "请提供美食名称";
        }
        if (!llmClient.isEnabled()) {
            return "AI 讲解尚未配置模型密钥。你仍可在「寻味智境」中使用带引用的站内知识检索。";
        }
        String prompt = "你是非遗美食讲解助手。介绍【" + foodName.trim() +
                "】，按起源历史、制作工艺、文化价值、传承故事四部分组织，500字以内；" +
                "不确定的细节不要编造，并提醒用户以权威非遗档案为准。";
        try {
            return llmClient.complete("你严谨、简洁，不虚构非遗等级或历史事实。", prompt);
        } catch (Exception exception) {
            log.warn("Food explanation generation failed: {}", exception.getMessage());
            return "AI 服务暂时不可用，请稍后重试；也可使用带引用的站内知识问答。";
        }
    }
}
