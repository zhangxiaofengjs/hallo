package com.hallo.api.group.dto.response;

import lombok.Data;

/**
 * 群签到（列表项）响应
 *
 * @author wangyuqing
 * @date 2026/10/20
 */
@Data
public class GroupCheckinResponse {
  private Long id;
  private String title;
  private String description;
  /** 截止时间（epoch 毫秒，可空） */
  private Long deadline;
  /** 0-进行中 1-已结束 */
  private Integer status;
  private String createdUserUid;
  private String createdUserNickname;
  private String createdUserAvatar;
  /** 已完成人数（仅统计仍在群内的成员） */
  private Integer completedCount;
  /** 群成员总数（分母，动态） */
  private Integer totalCount;
  /** 当前登录人是否已签到 */
  private Boolean joined;
  /** 当前登录人是否发起人（可结束/催办） */
  private Boolean editable;
}
