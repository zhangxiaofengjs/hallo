package com.hallo.api.shared.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 用户消息查询参数
 *
 * @author zhangxiaofeng
 * @create 2025年9月28日 18:54:17
 */
@Data
@Accessors(chain = true)
public class UserMessageRepositoryParam {
  private Long id;
  private Long peerId1;
  private Long peerId2;

  /**
   * 每次加载的消息条数，默认10
   */
  private int limit;

  /**
   * 消息状态过滤（查询），null表示不过滤
   */
  private Integer status;

  private Long threadId;

  private Long spaceId;
}
