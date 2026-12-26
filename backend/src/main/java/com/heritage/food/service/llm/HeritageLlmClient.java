package com.heritage.food.service.llm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;

@Service
public class HeritageLlmClient {
    private final RestClient restClient;
    private final String apiKey;
    private final String model;

    public HeritageLlmClient(@Value("${dashscope.api-key:}") String apiKey,
                             @Value("${dashscope.model:qwen-plus}") String model,
                             @Value("${dashscope.base-url:https://dashscope.aliyuncs.com/compatible-mode/v1}") String baseUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(5_000);
        requestFactory.setReadTimeout(35_000);
        this.restClient = RestClient.builder().requestFactory(requestFactory).baseUrl(baseUrl).build();
        this.apiKey = apiKey;
        this.model = model;
    }

    public boolean isEnabled() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String complete(String systemPrompt, String userPrompt) {
        if (!isEnabled()) {
            throw new IllegalStateException("DASHSCOPE_API_KEY is not configured");
        }
        ChatRequest request = new ChatRequest(model,
                List.of(new Message("system", systemPrompt), new Message("user", userPrompt)), 0.2);
        ChatResponse response = restClient.post()
                .uri("/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .body(request)
                .retrieve()
                .body(ChatResponse.class);
        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().getFirst().message() == null
                || response.choices().getFirst().message().content().isBlank()) {
            throw new IllegalStateException("The model returned an empty response");
        }
        return response.choices().getFirst().message().content().trim();
    }

    private record ChatRequest(String model, List<Message> messages, double temperature) { }
    private record Message(String role, String content) { }
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ChatResponse(List<Choice> choices) { }
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Choice(Message message) { }
}
