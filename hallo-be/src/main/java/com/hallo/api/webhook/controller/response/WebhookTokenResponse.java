package com.hallo.api.webhook.controller.response;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * webhook 令牌列表项（不含明文令牌与哈希）
 *
 * @author zhangxiaofeng
 */
@Data
@AllArgsConstructor
public class WebhookTokenResponse {

  private Long id;

  private String caller;

  private LocalDateTime lastUsedAt;
}
