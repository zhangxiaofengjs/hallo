package com.hallo.api.webhook.mapper.parameter;

import lombok.Data;

/**
 * webhook 令牌查询参数
 *
 * @author zhangxiaofeng
 */
@Data
public class WebhookTokenParameter {

  private Long id;

  private String caller;

  private String tokenHash;

  /** 签发人（列表按创建者过滤用；非管理员传当前用户 id） */
  private Long createdUserId;
}
