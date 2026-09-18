package com.hallo.api.message.dto.request;

import com.hallo.api.common.enums.UserType;

import lombok.Data;

/**
 * 消息上下文请求参数（按 id 取以该消息为中心的一段消息窗口，用于搜索结果跳转定位）
 */
@Data
public class MessageContextRequest {
  /** 目标消息 id */
  private Long id;

  /** 会话类型：user=单聊，group=群聊 */
  private UserType type;

  /** 目标消息之前取多少条，默认 10 */
  private Integer before;

  /** 目标消息之后取多少条，默认 10 */
  private Integer after;
}
