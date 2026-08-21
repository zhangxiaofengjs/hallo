package com.hallo.api.webhook.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;

import com.hallo.api.webhook.WebhookConstants;
import com.hallo.api.webhook.mapper.WebhookTokenMapper;
import com.hallo.api.webhook.mapper.model.WebhookTokenModel;
import com.hallo.api.webhook.mapper.parameter.WebhookTokenParameter;
import com.hallo.api.webhook.util.WebhookTokenUtil;
import com.hallo.fw.config.WebhookConfig;
import com.hallo.fw.exception.WebhookSignatureException;
import com.hallo.fw.util.FWLogUtil;

import lombok.extern.slf4j.Slf4j;

/**
 * webhook 令牌校验器：仅服务接收链路（无登录用户、系统标记写审计）
 *
 * <p>
 * 与管理类 {@link WebhookTokenService}（签发/列表/吊销，面向令牌管理接口）分离，
 * 避免接收服务耦合管理服务的全部职责。
 *
 * @author zhangxiaofeng
 */
@Service
@Slf4j
public class WebhookTokenVerifier {

  private final WebhookTokenMapper webhookTokenMapper;
  private final com.hallo.fw.config.WebhookConfig webhookConfig;

  public WebhookTokenVerifier(WebhookTokenMapper webhookTokenMapper, WebhookConfig webhookConfig) {
    this.webhookTokenMapper = webhookTokenMapper;
    this.webhookConfig = webhookConfig;
  }

  /**
   * 校验明文令牌：哈希命中令牌则返回记录，否则返回 null
   *
   * <p>
   * 非事务方法：读校验与 last_used_at 审计更新各自独立提交。审计更新尽力而为
   * （spec 中 last_used_at 标注「可节流」），失败只记日志，不阻塞接收主流程。
   */
  public WebhookTokenModel verify(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      throw new WebhookSignatureException("缺少令牌请求头 " + webhookConfig.getTokenHeader());
    }
    String hash = WebhookTokenUtil.hashToken(rawToken);
    WebhookTokenParameter parameter = new WebhookTokenParameter();
    parameter.setTokenHash(hash);
    WebhookTokenModel record = webhookTokenMapper.getList(parameter).stream()
        .findFirst().orElse(null);
    if (record == null) {
      return null;
    }
    // 审计：更新最近使用时间（系统写入，无登录用户）；尽力而为，失败不影响校验结果
    try {
      WebhookTokenModel lastUsed = new WebhookTokenModel();
      lastUsed.setId(record.getId());
      lastUsed.setLastUsedAt(LocalDateTime.now());
      lastUsed.setUpdatedUserId(WebhookConstants.SYSTEM_USER_ID);
      webhookTokenMapper.update(lastUsed);
    } catch (Exception e) {
      FWLogUtil.warn("webhook 令牌 last_used_at 更新失败 tokenId=%s", record.getId(), e);
    }
    return record;
  }
}
