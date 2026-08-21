package com.hallo.api.webhook.controller.response;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 签发 webhook 令牌响应（明文令牌仅此一次返回）
 *
 * @author zhangxiaofeng
 */
@Data
@AllArgsConstructor
public class WebhookTokenIssueResponse {

  private Long id;

  private String caller;

  /** 明文令牌，仅返回一次，由管理员分发给对接方 */
  private String token;
}
