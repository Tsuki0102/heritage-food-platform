package com.heritage.food.interceptor;

import com.heritage.food.annotation.RequirePermission;
import com.heritage.food.security.AuthPrincipal;
import com.heritage.food.service.PermissionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.lang.reflect.Method;

@Component
public class PermissionInterceptor implements HandlerInterceptor {
    private final PermissionService permissionService;

    public PermissionInterceptor(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        Method method = handlerMethod.getMethod();
        RequirePermission requirePermission = method.getAnnotation(RequirePermission.class);
        if (requirePermission == null) {
            requirePermission = handlerMethod.getBeanType().getAnnotation(RequirePermission.class);
        }
        if (requirePermission == null) {
            return true;
        }

        String permissionKey = requirePermission.permissionKey().isEmpty()
                ? requirePermission.value() : requirePermission.permissionKey();
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthPrincipal principal)) {
            return reject(response, HttpServletResponse.SC_UNAUTHORIZED, "用户未登录");
        }
        if (!permissionService.hasPermission(principal.userId(), permissionKey)) {
            return reject(response, HttpServletResponse.SC_FORBIDDEN, "没有权限访问该资源");
        }
        return true;
    }

    private boolean reject(HttpServletResponse response, int status, String message) {
        try {
            response.setStatus(status);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"success\":false,\"message\":\"" + message + "\"}");
        } catch (Exception ignored) {
            // The response status is still retained if the client disconnects.
        }
        return false;
    }
}
