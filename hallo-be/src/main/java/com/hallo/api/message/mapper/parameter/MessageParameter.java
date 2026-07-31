package com.hallo.api.message.mapper.parameter;

import com.hallo.api.common.enums.MessageType;
import lombok.Data;

/**
 *
 * @author zhangxiaofeng
 * @create 2025年9月28日 18:54:17
 */
@Data
public class MessageParameter {
  private Integer from;
  private Integer to;

  /**
   * 消息ID，用于精确更新某条消息（撤回等场景）
   */
  private Long id;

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
   * 消息类型过滤，null表示不过滤
   */
  private MessageType messageType;

  /**
   * 消息状态过滤（查询）/ 要更新的目标状态（更新），null表示不过滤/不更新
   */
  private Integer status;

  /**
   * 已读状态，用于标记消息已读，null表示不更新
   */
  private Integer read;

}
