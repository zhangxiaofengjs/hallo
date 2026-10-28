package com.hallo.api.group.dto.request;

import lombok.Data;

/**
 * 创建群签到请求
 *
 * @author wangyuqing
 * @date 2026/10/20
 */
@Data
public class CreateGroupCheckinRequest {
  /** 标题（必填，最长 100） */
  private String title;
  /** 说明（选填，最长 200） */
  private String description;
  /** 截止时间（选填，epoch 毫秒；设置后才有自动提醒/到期自动结束） */
  private Long deadline;
}
