package com.heritage.food.auth;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.heritage.food.auth.dto.AuthResponse;
import com.heritage.food.auth.dto.AuthUserResponse;
import com.heritage.food.auth.dto.LoginRequest;
import com.heritage.food.auth.dto.SendCodeResponse;
import com.heritage.food.common.ApiException;
import com.heritage.food.dao.RoleMapper;
import com.heritage.food.dao.UserMapper;
import com.heritage.food.dao.UserRoleMapper;
import com.heritage.food.model.Role;
import com.heritage.food.model.User;
import com.heritage.food.model.UserRole;
import com.heritage.food.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthService {
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final VerificationCodeService verificationCodes;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final String adminPhone;

    public AuthService(UserMapper userMapper, RoleMapper roleMapper, UserRoleMapper userRoleMapper,
                       VerificationCodeService verificationCodes, JwtService jwtService,
                       RefreshTokenService refreshTokens, PasswordEncoder passwordEncoder,
                       @Value("${app.auth.admin-phone:13800138000}") String adminPhone) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.verificationCodes = verificationCodes;
        this.jwtService = jwtService;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.adminPhone = adminPhone;
    }

    public SendCodeResponse sendCode(String phone) {
        VerificationCodeService.IssuedCode issued = verificationCodes.issue(phone);
        return new SendCodeResponse(issued.expiresInSeconds(), issued.devCode());
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        verificationCodes.verify(request.phone(), request.code());
        User user = userMapper.selectOne(new QueryWrapper<User>().eq("phone", request.phone()));
        if (user == null) {
            user = register(request.phone());
        }
        if (user.getStatus() != null && user.getStatus() != 1) {
            throw ApiException.unauthorized("账号已被停用");
        }
        List<String> roles = getRoles(user);
        String accessToken = jwtService.createAccessToken(user.getId(), user.getPhone(), roles);
        String refreshToken = jwtService.createRefreshToken(user.getId());
        Jwt refreshJwt = jwtService.decode(refreshToken, "refresh");
        refreshTokens.store(user.getId(), refreshToken, refreshJwt.getExpiresAt());
        return AuthResponse.of(accessToken, refreshToken, jwtService.getAccessTtlSeconds(),
                AuthUserResponse.from(user, roles));
    }

    @Transactional
    public AuthResponse refresh(String oldRefreshToken) {
        Jwt oldJwt = jwtService.decode(oldRefreshToken, "refresh");
        Long userId = Long.valueOf(oldJwt.getSubject());
        User user = userMapper.selectById(userId);
        if (user == null || user.getStatus() == null || user.getStatus() != 1) {
            throw ApiException.unauthorized("账号状态无效，请重新登录");
        }
        List<String> roles = getRoles(user);
        String newAccessToken = jwtService.createAccessToken(userId, user.getPhone(), roles);
        String newRefreshToken = jwtService.createRefreshToken(userId);
        Jwt newRefreshJwt = jwtService.decode(newRefreshToken, "refresh");
        refreshTokens.rotate(oldRefreshToken, newRefreshToken, newRefreshJwt.getExpiresAt());
        return AuthResponse.of(newAccessToken, newRefreshToken, jwtService.getAccessTtlSeconds(),
                AuthUserResponse.from(user, roles));
    }

    public void logout(String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokens.revoke(refreshToken);
        }
    }

    public AuthUserResponse currentUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw ApiException.notFound("用户不存在");
        }
        return AuthUserResponse.from(user, getRoles(user));
    }

    private User register(String phone) {
        User user = new User();
        user.setNickname("寻味者" + phone.substring(phone.length() - 4));
        user.setPhone(phone);
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setGender(0);
        user.setRegion("");
        user.setTasteTags("");
        user.setAvatar("avatar1.jpg");
        user.setRegisterTime(new Date());
        user.setStatus(1);
        user.setIsAdmin(adminPhone.equals(phone) ? 1 : 0);
        userMapper.insert(user);

        Role defaultRole = roleMapper.selectOne(new QueryWrapper<Role>().eq("role_key", "user"));
        if (defaultRole != null) {
            UserRole userRole = new UserRole();
            userRole.setUserId(user.getId());
            userRole.setRoleId(defaultRole.getId());
            userRole.setCreateTime(new Date());
            userRoleMapper.insert(userRole);
        }
        return user;
    }

    private List<String> getRoles(User user) {
        Set<String> roles = new LinkedHashSet<>();
        List<Role> assigned = roleMapper.selectActiveRolesByUserId(user.getId());
        if (assigned != null) {
            assigned.forEach(role -> roles.add(role.getRoleKey()));
        }
        if ((user.getIsAdmin() != null && user.getIsAdmin() == 1) || adminPhone.equals(user.getPhone())) {
            roles.add("admin");
        }
        if (roles.isEmpty()) {
            roles.add("user");
        }
        return new ArrayList<>(roles);
    }
}
