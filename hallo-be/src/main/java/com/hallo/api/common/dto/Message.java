package com.hallo.api.common.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hallo.api.common.vo.MessageSegment;

import lombok.Data;

/**
 * 前后端交互的消息传输 DTO（最小结构）
 *
 * <p>发送请求仅携带 uid + from/to + content，其余字段（id/timestamp/status）由服务端
 * 生成或覆盖；回显与历史加载时由服务端补齐。from/to 使用 {@link MessageUserRef}
 * 最小用户结构，避免把冗余用户字段发给前端。
 *
 * @author zhangxiaofeng
 * @date 2025年10月02日 18:53:32
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Message {
  private Long id;

  // 客户端采集的临时ID，用于服务端回显时关联乐观占位消息（不落库）
  private String uid;

  private MessageUserRef from;
  private MessageUserRef to;
  private List<MessageSegment> content;
  private Long quoteId;
  private Integer status;
  private Integer read;

  /** 消息时间戳（epoch 毫秒） */
  private Long timestamp;
}