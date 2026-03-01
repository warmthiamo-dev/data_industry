package com.industrial.miniapp.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 用户实体 — 存储在本地 H2 数据库
 * xDM-F 不管理用户认证，由 Spring Boot 本地处理
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(nullable = false)
    private String password;

    /** 安全问题 */
    @Column(name = "security_q", length = 200)
    private String securityQ;

    /** 安全问题答案（加密存储） */
    @Column(name = "security_a")
    private String securityA;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
    }
}
