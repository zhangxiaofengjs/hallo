package com.hallo.api.webhook.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.common.enums.GroupRoleType;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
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
  private final UserGroupRepository userGroupRepository;

  public WebhookTokenService(WebhookTokenMapper webhookTokenMapper, GroupRepository groupRepository,
      UserGroupRepository userGroupRepository) {
    this.webhookTokenMapper = webhookTokenMapper;
    this.groupRepository = groupRepository;
    this.userGroupRepository = userGroupRepository;
  }

  /**
   * 签发令牌：caller 为群组 uid（令牌绑定群组，消息只能发到该群），
   * 仅群主可操作；已存在则作废旧令牌后重新签发（刷新）
   */
  @Transactional(rollbackFor = Exception.class)
  public WebhookTokenIssueResponse issue(String caller) {
    checkOwner(caller);
    // 已存在则作废旧令牌（c_caller 唯一约束保证每次只保留一个）
    WebhookTokenModel existing = getByCaller(caller);
    if (existing != null) {
      webhookTokenMapper.delete(existing.getId());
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
   * 令牌列表：仅群主可查看本群令牌
   */
  public List<WebhookTokenResponse> list(String caller) {
    checkOwner(caller);
    WebhookTokenModel record = getByCaller(caller);
    if (record == null) {
      return java.util.Collections.emptyList();
    }
    return java.util.List.of(new WebhookTokenResponse(record.getId(), record.getCaller(), record.getLastUsedAt()));
  }

  /**
   * 吊销令牌：仅该令牌所属群的群主可操作
   */
  @Transactional(rollbackFor = Exception.class)
  public void revoke(Long id) {
    WebhookTokenParameter parameter = new WebhookTokenParameter();
    parameter.setId(id);
    WebhookTokenModel record = webhookTokenMapper.getList(parameter).stream().findFirst().orElse(null);
    if (record == null) {
      throw new BizException("令牌不存在");
    }
    checkOwner(record.getCaller());
    webhookTokenMapper.delete(id);
    FWLogUtil.info(String.format("webhook 令牌吊销 tokenId=%s operatorId=%s", id, SecurityContext.getUserId()));
  }

  private GroupRepositoryModel getGroupByUid(String uid) {
    GroupRepositoryParam param = new GroupRepositoryParam();
    param.setUid(uid);
    List<GroupRepositoryModel> groups = groupRepository.getGroupList(param);
    if (FWList.isEmpty(groups)) {
      BizException.throwException("指定群组不存在:{}", uid);
    }
    return groups.get(0);
  }

  private void checkOwner(String caller) {
    GroupRepositoryModel group = getGroupByUid(caller);
    GroupRoleType role = userGroupRepository.getRole(group.getId(), SecurityContext.getUserId());
    if (role != GroupRoleType.OWNER) {
      BizException.throwException("您不是该群的群主，无权操作 webhook 令牌");
    }
  }

  private WebhookTokenModel getByCaller(String caller) {
    WebhookTokenParameter parameter = new WebhookTokenParameter();
    parameter.setCaller(caller);
    return webhookTokenMapper.getList(parameter).stream().findFirst().orElse(null);
  }
}
