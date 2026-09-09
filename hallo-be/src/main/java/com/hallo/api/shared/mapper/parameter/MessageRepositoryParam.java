package com.hallo.api.shared.mapper.parameter;

import lombok.Data;

/**
 *
 * @author zhangxiaofeng
 * @create 2025年9月28日 18:54:17
 */
@Data
public class MessageRepositoryParam {
  private Long from;
  private Long to;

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
   * 当前登录用户ID，群聊消息查询时用于计算每条消息的已读状态（与已读游标对比）
   */
  private Long loginUserId;

  /**
   * 消息状态过滤（查询）/ 要更新的目标状态（更新），null表示不过滤/不更新
   */
  private Integer status;

  /**
   * 已读状态，用于标记消息已读，null表示不更新
   */
  private Integer read;

  /**
   * 消息列过滤：非 null 时只查该消息列的回复；null 时只查根消息（主会话口径）
   */
  private Long rootId;

  /**
   * 群聊 AI 上下文过滤：非 null 时限定为「说话人本人发言」+「机器人回复了该说话人」。
   * 配合 {@link #mentionUserUid} 使用：{@code fromId} 为说话人，或
   * {@code fromId} 为机器人且其 content 中 mention 了 {@code mentionUserUid}。
   */
  private Long botId;

  /**
   * 群聊 AI 上下文过滤用：机器人在群里的回复要定位到具体被 @ 的说话人 uid。
   */
  private String mentionUserUid;

}
