package com.hallo.api.webhook.mapper.model;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * webhook_tokens 表 Model
 *
 * @author zhangxiaofeng
 */
@Data
public class WebhookTokenModel {

    private Long id;

    private String caller;

    /** SHA-256 哈希，不存明文 */
    private String tokenHash;

    private LocalDateTime lastUsedAt;

    private Long createdUserId;

    private Long updatedUserId;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;
}
