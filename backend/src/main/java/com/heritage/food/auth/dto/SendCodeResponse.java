package com.heritage.food.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record SendCodeResponse(int expiresInSeconds, String devCode) {
}
