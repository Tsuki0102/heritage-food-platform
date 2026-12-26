package com.heritage.food.auth.dto;

import com.heritage.food.model.User;

import java.util.List;

public record AuthUserResponse(
        Long id,
        String nickname,
        String phone,
        String avatar,
        String region,
        String tasteTags,
        Integer isAdmin,
        List<String> roles
) {
    public static AuthUserResponse from(User user, List<String> roles) {
        return new AuthUserResponse(user.getId(), user.getNickname(), user.getPhone(), user.getAvatar(),
                user.getRegion(), user.getTasteTags(), user.getIsAdmin(), roles);
    }
}
