package com.hallo.api.common.dto;

import java.util.List;

import com.hallo.api.common.vo.MessageSegment;

import lombok.Data;

/**
 * 消息模型
 *
 * @author zhangxiaofeng
 * @date 2025年10月02日 18:53:32
 */
@Data
public class Message {
  private Long id;

  // 客户端采集的临时ID
  private String uid;

  private User from;
  private User to;
  private List<MessageSegment> content;
  private Long quoteId;
  private Integer status;
  private Integer read;

  /** 消息时间戳（epoch 毫秒） */
  private Long timestamp;
}