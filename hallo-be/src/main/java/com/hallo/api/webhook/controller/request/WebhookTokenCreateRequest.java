package com.hallo.api.webhook.controller.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 签发 webhook 令牌请求
 *
 * @author zhangxiaofeng
 */
@Data
public class WebhookTokenCreateRequest {

  /** 对接方标识，如 internal-oa */
  @NotBlank(message = "caller 不能为空")
  private String caller;
}
