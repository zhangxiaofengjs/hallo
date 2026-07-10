package com.hallo.api.message.dto.request;

import com.hallo.api.common.enums.UserType;

import lombok.Data;

/**
 * 消息加载请求参数
 *
 * @author zhouzhichao
 * @create 2026年7月10日
 */
@Data
public class MessageRequest {
  private String uid;
  private UserType type;

  /**
   * 锚点消息ID，从此ID开始向前或向后加载。为null时从最新/最旧端开始。
   */
  private Integer anchorId;

  /**
   * true=向前（加载更新的消息），false=向后（加载更早的消息）
   */
  private boolean forward;

  /**
   * 每次加载的消息条数，默认10
   */
  private int limit;
}
