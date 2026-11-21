package cn.edu.sdu.assistant.user.service;

import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.JwtTokenService;
import cn.edu.sdu.assistant.user.dto.*;
import cn.edu.sdu.assistant.user.entity.RefreshToken;
import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.RefreshTokenMapper;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Service @RequiredArgsConstructor
public class AuthService {
    private final UserMapper userMapper; private final RefreshTokenMapper refreshTokens;
    private final JwtTokenService jwtTokenService; private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final SecureRandom random = new SecureRandom();
    /** 刷新令牌有效期（天），默认7天 */
    @Value("${app.security.jwt-refresh-expire-days:7}") private long refreshExpireDays;

    @Transactional
    public LoginResponse login(LoginRequest request) {
        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getStudentNo, request.studentNo()).last("LIMIT 1"));
        if (user == null || !encoder.matches(request.password(), user.getPasswordHash())) throw new BusinessException("学号或密码错误");
        requireActive(user);
        return buildSession(user);
    }

    /** 刷新令牌轮换：校验旧令牌后撤销并签发新的一对令牌 */
    @Transactional
    public LoginResponse refresh(RefreshRequest request) {
        RefreshToken stored = findValidToken(request.refreshToken());
        User user = userMapper.selectById(stored.getUserId());
        if (user == null) throw new BusinessException("账号不存在，请重新登录");
        requireActive(user);
        stored.setRevoked(true);
        refreshTokens.updateById(stored);
        return buildSession(user);
    }

    /** 退出登录：撤销刷新令牌，使其立即失效 */
    @Transactional
    public void logout(LogoutRequest request) {
        if (request == null || request.refreshToken() == null || request.refreshToken().isBlank()) return;
        RefreshToken stored = refreshTokens.selectOne(Wrappers.<RefreshToken>lambdaQuery()
                .eq(RefreshToken::getTokenHash, sha256(request.refreshToken())).last("LIMIT 1"));
        if (stored != null && !Boolean.TRUE.equals(stored.getRevoked())) {
            stored.setRevoked(true);
            refreshTokens.updateById(stored);
        }
    }

    /** 停用账号禁止登录与刷新令牌；历史数据状态为空时视为可用 */
    private void requireActive(User user) {
        if ("DISABLED".equals(user.getStatus())) throw new BusinessException("账号已停用，请联系管理员");
    }

    private LoginResponse buildSession(User user) {
        String role = user.getRole() == null ? "STUDENT" : user.getRole();
        String token = jwtTokenService.create(user.getId(), user.getStudentNo(), role);
        String refreshToken = issueRefreshToken(user.getId());
        return new LoginResponse(token, refreshToken, user.getId(), user.getStudentNo(), user.getDisplayName(), role, jwtTokenService.expiresInSeconds());
    }

    /** 生成随机刷新令牌并入库摘要，明文只返回给客户端一次 */
    private String issueRefreshToken(Long userId) {
        byte[] bytes = new byte[48];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshToken entity = new RefreshToken();
        entity.setUserId(userId);
        entity.setTokenHash(sha256(raw));
        entity.setExpiresAt(LocalDateTime.now().plusDays(refreshExpireDays));
        entity.setRevoked(false);
        entity.setCreatedAt(LocalDateTime.now());
        refreshTokens.insert(entity);
        return raw;
    }

    private RefreshToken findValidToken(String raw) {
        if (raw == null || raw.isBlank()) throw new BusinessException("缺少刷新令牌");
        RefreshToken stored = refreshTokens.selectOne(Wrappers.<RefreshToken>lambdaQuery()
                .eq(RefreshToken::getTokenHash, sha256(raw)).last("LIMIT 1"));
        if (stored == null || Boolean.TRUE.equals(stored.getRevoked())) throw new BusinessException("登录状态已失效，请重新登录");
        if (stored.getExpiresAt() != null && stored.getExpiresAt().isBefore(LocalDateTime.now())) throw new BusinessException("登录已过期，请重新登录");
        return stored;
    }

    private String sha256(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new BusinessException("刷新令牌生成失败");
        }
    }

    public String encode(String raw) { return encoder.encode(raw); }
}
