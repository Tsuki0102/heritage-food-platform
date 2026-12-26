package com.heritage.food.knowledge.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record KnowledgeAskRequest(
        @NotBlank(message = "问题不能为空")
        @Size(max = 200, message = "问题最多 200 个字符")
        String question
) {
}
