package com.industrial.miniapp.controller;

import com.industrial.miniapp.common.R;
import com.industrial.miniapp.entity.UserEntity;
import com.industrial.miniapp.repository.UserRepository;
import com.industrial.miniapp.security.JwtUtil;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 认证控制器
 * 前端接口: /api/auth/*
 * 用户数据存储在本地 H2 数据库，与 xDM-F 无关
 */
@Slf4j
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    /** 登录失败计数器: username -> {count, firstFailTime} */
    private final ConcurrentHashMap<String, long[]> loginFailures = new ConcurrentHashMap<>();
    private static final int MAX_LOGIN_ATTEMPTS = 5;
    private static final long LOCKOUT_DURATION_MS = 15 * 60 * 1000; // 15分钟

    public AuthController(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          JwtUtil jwtUtil) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
    }

    // ==================== 用户注册 ====================

    @PostMapping("/register")
    public R<Void> register(@RequestBody RegisterRequest req) {
        if (req.username == null || req.username.length() < 3) {
            return R.fail("用户名至少3个字符");
        }
        if (req.password == null || req.password.length() < 6) {
            return R.fail("密码至少6个字符");
        }
        if (userRepository.existsByUsername(req.username)) {
            return R.fail("用户名已存在");
        }

        UserEntity user = new UserEntity();
        user.setUsername(req.username);
        user.setPassword(passwordEncoder.encode(req.password));
        user.setSecurityQ(req.securityQ);
        user.setSecurityA(passwordEncoder.encode(req.securityA));
        userRepository.save(user);

        log.info("用户注册成功: {}", req.username);
        return R.ok("注册成功", null);
    }

    // ==================== 用户登录 ====================

    @PostMapping("/login")
    public R<Map<String, Object>> login(@RequestBody LoginRequest req) {
        // 暴力破解保护：检查登录失败次数
        if (req.username != null) {
            long[] failure = loginFailures.get(req.username);
            if (failure != null && failure[0] >= MAX_LOGIN_ATTEMPTS) {
                long elapsed = System.currentTimeMillis() - failure[1];
                if (elapsed < LOCKOUT_DURATION_MS) {
                    long remainMin = (LOCKOUT_DURATION_MS - elapsed) / 60000 + 1;
                    return R.fail("登录失败次数过多，请" + remainMin + "分钟后再试");
                } else {
                    loginFailures.remove(req.username);
                }
            }
        }

        var userOpt = userRepository.findByUsername(req.username);
        if (userOpt.isEmpty()) {
            recordLoginFailure(req.username);
            return R.fail("用户名或密码错误");
        }

        UserEntity user = userOpt.get();
        if (!passwordEncoder.matches(req.password, user.getPassword())) {
            recordLoginFailure(req.username);
            return R.fail("用户名或密码错误");
        }

        // 登录成功，清除失败计数
        loginFailures.remove(req.username);

        String token = jwtUtil.generateToken(user.getId(), user.getUsername());

        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("user", Map.of("id", user.getId(), "username", user.getUsername()));

        log.info("用户登录成功: {}", req.username);
        return R.ok("登录成功", data);
    }

    private void recordLoginFailure(String username) {
        if (username == null) return;
        loginFailures.compute(username, (k, v) -> {
            if (v == null) return new long[]{1, System.currentTimeMillis()};
            v[0]++;
            return v;
        });
    }

    // ==================== 退出登录 ====================

    @PostMapping("/logout")
    public R<Void> logout() {
        SecurityContextHolder.clearContext();
        return R.ok("已退出登录", null);
    }

    // ==================== 查找用户（获取安全问题）====================

    @PostMapping("/find-user")
    public R<Map<String, String>> findUser(@RequestBody FindUserRequest req) {
        var userOpt = userRepository.findByUsername(req.username);
        if (userOpt.isEmpty()) {
            return R.fail("用户不存在或信息有误");
        }
        return R.ok(Map.of("securityQ", userOpt.get().getSecurityQ()));
    }

    // ==================== 重置密码 ====================

    @PostMapping("/reset-password")
    public R<Void> resetPassword(@RequestBody ResetPasswordRequest req) {
        var userOpt = userRepository.findByUsername(req.username);
        if (userOpt.isEmpty()) {
            return R.fail("用户不存在或信息有误");
        }

        UserEntity user = userOpt.get();
        if (!passwordEncoder.matches(req.securityA, user.getSecurityA())) {
            return R.fail("安全问题回答错误");
        }

        if (req.newPassword == null || req.newPassword.length() < 6) {
            return R.fail("新密码至少6个字符");
        }

        user.setPassword(passwordEncoder.encode(req.newPassword));
        userRepository.save(user);

        log.info("用户密码已重置: {}", req.username);
        return R.ok("密码重置成功，请重新登录", null);
    }

    // ==================== 获取当前用户信息 ====================

    @GetMapping("/me")
    public R<Map<String, Object>> getCurrentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getPrincipal() == null) {
            return R.unauthorized("未登录");
        }
        String username = (String) auth.getPrincipal();
        Long userId = (Long) auth.getCredentials();

        return R.ok(Map.of("id", userId, "username", username));
    }

    // ==================== 请求 DTO ====================

    @Data
    static class RegisterRequest {
        String username;
        String password;
        String securityQ;
        String securityA;
    }

    @Data
    static class LoginRequest {
        String username;
        String password;
    }

    @Data
    static class FindUserRequest {
        String username;
    }

    @Data
    static class ResetPasswordRequest {
        String username;
        String securityA;
        String newPassword;
    }
}
