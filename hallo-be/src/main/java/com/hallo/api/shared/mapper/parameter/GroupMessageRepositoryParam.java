package com.hallo.api.shared.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 群消息查询参数
 *
 * @author zhangxiaofeng
 * @create 2025年9月28日 18:54:17
 */
@Data
@Accessors(chain = true)
public class GroupMessageRepositoryParam {
  private Long id;
  private Long fromId;
  private Long toId;

  /**
   * 每次加载的消息条数，默认10
   */
  private int limit;

  /**
   * 消息状态过滤（查询），null表示不过滤
   */
  private Integer status;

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

  private Long threadId;

  private Long spaceId;
}
