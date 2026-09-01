package com.hallo.api.chat.handler;

import java.util.List;

import com.hallo.api.common.enums.WebhookMessageType;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;

import lombok.Data;

/**
 * MSG_SEND 事件载荷：payload 中提取的字段 + 解析出的群组与发送者
 *
 * @author zhangxiaofeng
 */
@Data
public class MsgSendPayload {

  /** 消息类型（payload type，目前仅支持 TEXT） */
  private WebhookMessageType type;

  /** 消息内容（payload content） */
  private String content;

  /** 被 @ 的用户列表（payload mentionList，元素为账号、uid 或邮箱，可空） */
  private List<String> mentionList;

  /** 被 @ 的用户（mentionList 解析后查到的用户列表，已按 uid 去重，可空） */
  private List<UserRepositoryModel> mentionedUsers;

  /** 发送者账号（payload sender，可空） */
  private String senderAccount;

  /** 按 groupUid 查出的群组 */
  private GroupRepositoryModel group;

  /** 发送者（sender） */
  private UserRepositoryModel sender;
}