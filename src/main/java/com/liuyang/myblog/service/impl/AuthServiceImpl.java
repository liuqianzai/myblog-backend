package com.liuyang.myblog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.liuyang.myblog.common.BusinessException;
import com.liuyang.myblog.common.JwtUtil;
import com.liuyang.myblog.domain.dto.ChangePasswordDTO;
import com.liuyang.myblog.domain.dto.LoginDTO;
import com.liuyang.myblog.domain.po.BlogUser;
import com.liuyang.myblog.domain.vo.LoginVO;
import com.liuyang.myblog.mapper.BlogUserMapper;
import com.liuyang.myblog.service.AuthService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

@Service
@Slf4j
/**
 * 认证与授权业务逻辑接口实现类
 */
public class AuthServiceImpl implements AuthService {
    private final BlogUserMapper blogUserMapper;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;

    // 旧版「全局固定盐 + 单次 SHA-256」的盐值，仅用于兼容历史密码并触发自动升级，
    // 新密码一律使用 BCrypt，不再读取该配置。
    @Value("${blog.auth.password-salt:}")
    private String legacyPasswordSalt;

    public AuthServiceImpl(BlogUserMapper blogUserMapper, JwtUtil jwtUtil, PasswordEncoder passwordEncoder) {
        this.blogUserMapper = blogUserMapper;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * login
     */
    @Override
    public LoginVO login(LoginDTO loginDTO) {
        if (loginDTO == null || !StringUtils.hasText(loginDTO.getUsername()) || !StringUtils.hasText(loginDTO.getPassword())) {
            throw BusinessException.badRequest("username and password are required");
        }

        BlogUser user = blogUserMapper.selectOne(new LambdaQueryWrapper<BlogUser>()
                .eq(BlogUser::getUsername, loginDTO.getUsername())
                .eq(BlogUser::getStatus, 1)
                .last("limit 1"));
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            log.warn("登录失败：账号不存在或已禁用 username={}", loginDTO.getUsername());
            throw BusinessException.unauthorized("invalid username or password");
        }

        if (!matchesAndUpgrade(loginDTO.getPassword(), user, true)) {
            log.warn("登录失败：密码错误 username={}", loginDTO.getUsername());
            throw BusinessException.unauthorized("invalid username or password");
        }

        int tokenVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        String token = jwtUtil.generateToken(user.getId(), tokenVersion);
        log.info("用户登录成功 userId={}, username={}", user.getId(), user.getUsername());
        return new LoginVO(token, user.getUsername(), user.getNickname());
    }

    /**
     * 校验令牌
     */
    @Override
    public Long verifyToken(String token) {
        return jwtUtil.verifyToken(token);
    }

    @Override
    public int extractTokenVersion(String token) {
        return jwtUtil.extractTokenVersion(token);
    }

    /**
     * 退出登录：递增该用户的 token_version，使此前签发的所有 JWT 立即失效
     */
    @Override
    public void logout(String token) {
        Long userId = jwtUtil.verifyToken(token);
        if (userId == null) {
            return;
        }
        blogUserMapper.update(null, new LambdaUpdateWrapper<BlogUser>()
                .eq(BlogUser::getId, userId)
                .setSql("token_version = COALESCE(token_version, 0) + 1"));
        log.info("用户登出并吊销历史令牌 userId={}", userId);
    }

    /**
     * 修改密码：校验旧密码后更新为 BCrypt 哈希，并递增 token_version 使所有旧令牌失效
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(Long userId, ChangePasswordDTO changePasswordDTO) {
        if (userId == null) {
            throw BusinessException.unauthorized("unauthorized");
        }
        if (changePasswordDTO == null
                || !StringUtils.hasText(changePasswordDTO.getOldPassword())
                || !StringUtils.hasText(changePasswordDTO.getNewPassword())) {
            throw BusinessException.badRequest("old password and new password are required");
        }
        if (changePasswordDTO.getNewPassword().length() < 6) {
            throw BusinessException.badRequest("new password length must be at least 6");
        }

        BlogUser user = blogUserMapper.selectById(userId);
        if (user == null) {
            throw BusinessException.unauthorized("unauthorized");
        }
        if (!matchesAndUpgrade(changePasswordDTO.getOldPassword(), user, false)) {
            log.warn("修改密码失败：旧密码校验不通过 userId={}", userId);
            throw BusinessException.unauthorized("old password is incorrect");
        }
        int nextVersion = (user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1;
        user.setPasswordHash(passwordEncoder.encode(changePasswordDTO.getNewPassword()));
        user.setTokenVersion(nextVersion);
        blogUserMapper.updateById(user);
        log.info("用户修改密码成功并刷新令牌版本 userId={}, tokenVersion={}", userId, nextVersion);
    }

    /**
     * 校验密码，并在命中旧版 SHA-256 哈希时按需升级为 BCrypt。
     *
     * @param upgradeIfLegacy 命中旧版哈希后是否顺带写库升级（登录时为 true，改密时为 false 避免重复写库）
     */
    private boolean matchesAndUpgrade(String rawPassword, BlogUser user, boolean upgradeIfLegacy) {
        String storedHash = user.getPasswordHash();
        if (!StringUtils.hasText(storedHash)) {
            return false;
        }

        if (isBcryptHash(storedHash)) {
            return passwordEncoder.matches(rawPassword, storedHash);
        }

        // ---- 以下为旧版 SHA-256 兼容逻辑，命中后按需升级 ----
        if (!StringUtils.hasText(legacyPasswordSalt)) {
            log.warn("账号 {} 使用旧版密码哈希，但 blog.auth.password-salt 未配置，无法完成校验", user.getUsername());
            return false;
        }
        String legacyHash = sha256(rawPassword + legacyPasswordSalt);
        // 恒定时间比较，避免逐字节比较带来的时序侧信道
        boolean matched = MessageDigest.isEqual(
                legacyHash.getBytes(StandardCharsets.UTF_8),
                storedHash.toLowerCase().getBytes(StandardCharsets.UTF_8));
        if (!matched) {
            return false;
        }

        if (upgradeIfLegacy) {
            user.setPasswordHash(passwordEncoder.encode(rawPassword));
            blogUserMapper.updateById(user);
            log.info("账号 {} 的密码哈希已从旧版 SHA-256 自动升级为 BCrypt", user.getUsername());
        }
        return true;
    }

    private boolean isBcryptHash(String hash) {
        return hash.startsWith("$2a$") || hash.startsWith("$2b$") || hash.startsWith("$2y$");
    }

    /**
     * sha256（仅用于兼容历史密码）
     */
    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
