package com.hallo.api.chat.handler;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hallo.api.common.constants.HalloConstants;
import com.hallo.api.common.enums.WebhookMessageType;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.webhook.dto.WebhookEvent;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWList;

/**
 * MSG_SEND 事件 payload 解析器：解析 JSON、校验必填字段、解析群组与发送者，
 * 返回 {@link MsgSendPayload}
 *
 * <p>
 * payload 示例：
 * 
 * <pre>
 * {
 *   "type": "text",
 *   "content": "来自 XXXXX 的消息内容",
 *   "sender": "zhangxiaofeng",
 *   "mentionList": ["e0b302dc-bd34-4fb7-afdd-78eac8606db7", "zhangxiaofeng", "zhangxiaofeng@xxx.com"]
 * }
 * </pre>
 *
 * <p>
 * 目标群组由令牌 caller 决定（caller 即群组 uid），payload 不含 to；
 * sender 可选，为账号、Uid 或邮箱；
 * mentionList 可选，为被 @ 用户的账号、Uid 或邮箱数组；
 *
 * @author zhangxiaofeng
 */
@Component
public class MsgSendPayloadParser {

  private final ObjectMapper objectMapper;
  private final GroupRepository groupRepository;
  private final UserRepository userRepository;

  public MsgSendPayloadParser(ObjectMapper objectMapper, GroupRepository groupRepository,
      UserRepository userRepository) {
    this.objectMapper = objectMapper;
    this.groupRepository = groupRepository;
    this.userRepository = userRepository;
  }

  public MsgSendPayload parse(WebhookEvent event) {
    JsonNode payload;
    try {
      payload = objectMapper.readTree(event.getPayload());
    } catch (Exception e) {
      throw new BizException("消息 payload 解析失败: " + e.getMessage());
    }

    // 目标群组由令牌决定（caller 即群组 uid），payload 不再携带 to
    String groupUid = event.getCaller();
    if (groupUid == null || groupUid.isBlank()) {
      throw new BizException("令牌缺少群组 caller");
    }

    String type = payload.path("type").asText(null);
    if (type == null || type.isBlank()) {
      throw new BizException("消息缺少消息类型 type");
    }

    WebhookMessageType messageType = WebhookMessageType.fromCode(type);
    if (messageType == null) {
      throw new BizException("消息暂不支持的消息类型: " + type);
    }

    String content = payload.path("content").asText(null);
    if (content == null || content.isBlank()) {
      throw new BizException("消息内容为空");
    }

    List<String> mentionList = null;
    JsonNode mentionNode = payload.path("mentionList");
    if (mentionNode.isArray()) {
      mentionList = new ArrayList<>();
      for (JsonNode item : mentionNode) {
        String mention = item.asText(null);
        if (mention != null && !mention.isBlank()) {
          mentionList.add(mention);
        }
      }
    }

    GroupRepositoryParam param = new GroupRepositoryParam();
    param.setUid(groupUid);
    List<GroupRepositoryModel> groupList = groupRepository.getGroupList(param);
    if (FWList.isEmpty(groupList)) {
      throw new BizException("消息群组不存在: " + groupUid);
    }
    GroupRepositoryModel group = groupList.get(0);

    String senderAccount = payload.path("sender").asText(null);
    UserRepositoryModel sender = userRepository.getUserByAccount(senderAccount);
    if (sender == null) {
      sender = userRepository.getUserByUid(senderAccount);
    }
    if (sender == null) {
      sender = userRepository.getUserByMail(senderAccount);
    }
    if (sender != null) {
      // 加上发送者名字
      content = "**[" + sender.getNickname() + "@" + sender.getAccount() + "]** \n"
          + content;
    } else if (senderAccount != null && !senderAccount.isEmpty()) {
      content = "**[" + senderAccount + "]** \n" + content;
    }

    List<UserRepositoryModel> mentionedUsers = null;
    if (mentionList != null) {
      mentionedUsers = resolveMentionedUsers(mentionList);
    }

    MsgSendPayload context = new MsgSendPayload();
    context.setType(messageType);
    context.setContent(content);
    context.setMentionList(mentionList);
    context.setMentionedUsers(mentionedUsers);
    context.setSenderAccount(HalloConstants.SYSTEM_BOT_ACCOUNT);
    context.setGroup(group);
    context.setSender(sender);
    return context;
  }

  /**
   * 逐个解析被 @ 用户（账号、uid、邮箱），查不到跳过，按 uid 去重
   *
   * @param mentionList 被 @ 用户的账号、uid 或邮箱列表
   * @return 解析后查到的用户列表
   */
  private List<UserRepositoryModel> resolveMentionedUsers(List<String> mentionList) {
    List<UserRepositoryModel> users = new ArrayList<>();
    Set<String> seenUids = new LinkedHashSet<>();
    for (String mention : mentionList) {
      UserRepositoryModel mentioned = userRepository.getUserByAccount(mention);
      if (mentioned == null) {
        mentioned = userRepository.getUserByUid(mention);
      }
      if (mentioned == null) {
        mentioned = userRepository.getUserByMail(mention);
      }
      if (mentioned != null && seenUids.add(mentioned.getUid())) {
        users.add(mentioned);
      }
    }
    return users;
  }
}