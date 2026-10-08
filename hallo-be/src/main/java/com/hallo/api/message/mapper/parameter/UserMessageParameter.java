package com.hallo.api.message.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 单聊消息查询参数
 */
@Data
@Accessors(chain = true)
public class UserMessageParameter {
  /**
   * 消息ID：非 null 时按主键精确取单条（取消息列根消息用）
   */
  private Long id;

  /**
   * 当前用户ID（自己）：会话双方之一
   */
  private Long selfId;

  /**
   * 对端用户ID：会话双方之一
   */
  private Long peerId;

  /**
   * 锚点消息ID，从此ID开始向前或向后加载。为null时从最新/最旧端开始。
   */
  private Long anchorId;

  /**
   * true=向前（加载更新的消息），false=向后（加载更早的消息）
   */
  private boolean forward;

  /**
   * 每次加载的消息条数，默认10
   */
  private int limit;

  /**
   * 消息列过滤：非 null 时只查该消息列的回复；null 时只查根消息
   */
  private Long threadId;

  private Long spaceId;
}