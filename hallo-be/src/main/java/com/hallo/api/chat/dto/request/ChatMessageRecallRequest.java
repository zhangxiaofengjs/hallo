package com.hallo.api.chat.dto.request;

import com.hallo.api.common.enums.UserType;

import lombok.Data;

/**
 * 消息撤回请求
 *
 * @author caochi
 */
@Data
public class ChatMessageRecallRequest {
  /** 消息ID */
  private Long messageId;

  /** 发送者 uid */
  private String fromUid;

  /** 会话类型：user / group */
  private UserType type;

  /** 单聊为对方 uid，群聊为群 uid */
  private String peerUid;
}
