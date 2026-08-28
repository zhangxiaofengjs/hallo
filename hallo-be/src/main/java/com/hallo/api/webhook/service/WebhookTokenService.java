package com.hallo.api.webhook.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.webhook.controller.response.WebhookTokenIssueResponse;
import com.hallo.api.webhook.controller.response.WebhookTokenResponse;
import com.hallo.api.webhook.mapper.WebhookTokenMapper;
import com.hallo.api.webhook.mapper.model.WebhookTokenModel;
import com.hallo.api.webhook.mapper.parameter.WebhookTokenParameter;
import com.hallo.api.webhook.util.WebhookTokenUtil;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWList;
import com.hallo.fw.util.FWLogUtil;

/**
 * webhook 令牌管理服务：签发/列表/吊销（签发人自管，管理员兜底）
 *
 * @author zhangxiaofeng
 */
@Service
public class WebhookTokenService {

  private final WebhookTokenMapper webhookTokenMapper;
  private final GroupRepository groupRepository;

  public WebhookTokenService(WebhookTokenMapper webhookTokenMapper, GroupRepository groupRepository) {
    this.webhookTokenMapper = webhookTokenMapper;
    this.groupRepository = groupRepository;
  }

  /**
   * 签发令牌：caller 为群组 uid（令牌绑定群组，消息只能发到该群），
   * 同一群组只允许一个令牌，已存在时提示更换群组（不再旋转覆盖）
   */
  @Transactional(rollbackFor = Exception.class)
  public WebhookTokenIssueResponse issue(String caller) {
    // caller 必须是已存在的群组 uid
    GroupRepositoryParam groupParam = new GroupRepositoryParam();
    groupParam.setUid(caller);
    if (FWList.isEmpty(groupRepository.getGroupList(groupParam))) {
      throw new BizException("caller 必须是已存在的群组 uid");
    }

    // 预检：同一群组已签发直接拒绝，提示更换群组
    WebhookTokenParameter parameter = new WebhookTokenParameter();
    parameter.setCaller(caller);
    if (!webhookTokenMapper.getList(parameter).isEmpty()) {
      throw new BizException("该群组已签发令牌，请更换群组");
    }

    Long currentUserId = SecurityContext.getUserId();
    String rawToken = WebhookTokenUtil.generateToken();
    WebhookTokenModel record = new WebhookTokenModel();
    record.setCaller(caller);
    record.setTokenHash(WebhookTokenUtil.hashToken(rawToken));
    record.setCreatedUserId(currentUserId);
    record.setUpdatedUserId(currentUserId);
    Long id = webhookTokenMapper.insert(record);
    FWLogUtil.info(String.format("webhook 令牌签发完成 caller=%s", caller));
    return new WebhookTokenIssueResponse(id, caller, rawToken);
  }

  /**
   * 令牌列表：非管理员只看自己签发的令牌，管理员可见全部
   */
  public List<WebhookTokenResponse> list() {
    WebhookTokenParameter parameter = new WebhookTokenParameter();
    if (!SecurityContext.isAdmin()) {
      parameter.setCreatedUserId(SecurityContext.getUserId());
    }
    return webhookTokenMapper.getList(parameter).stream()
        .map(t -> new WebhookTokenResponse(t.getId(), t.getCaller(), t.getLastUsedAt()))
        .collect(Collectors.toList());
  }

  /**
   * 吊销令牌
   */
  @Transactional(rollbackFor = Exception.class)
  public void revoke(Long id) {
    WebhookTokenParameter parameter = new WebhookTokenParameter();
    parameter.setId(id);
    WebhookTokenModel record = webhookTokenMapper.getList(parameter).stream()
        .findFirst().orElse(null);
    if (record == null) {
      throw new BizException("令牌不存在");
    }
    // 授权校验：管理员可吊销任意令牌，普通用户只能吊销自己签发的（防止恶意枚举 id 批量吊销）
    Long currentUserId = SecurityContext.getUserId();
    if (!SecurityContext.isAdmin() && !currentUserId.equals(record.getCreatedUserId())) {
      throw new BizException("只能吊销自己签发的令牌");
    }
    webhookTokenMapper.delete(id);
    FWLogUtil.info(String.format("webhook 令牌吊销 tokenId=%s operatorId=%s", id, currentUserId));
  }
}
