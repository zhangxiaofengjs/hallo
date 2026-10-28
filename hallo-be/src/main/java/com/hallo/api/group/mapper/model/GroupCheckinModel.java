package com.hallo.api.group.mapper.model;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class GroupCheckinModel {
  private Long id;
  private Long spaceId;
  private Long groupId;
  private String title;
  private String description;
  private LocalDateTime deadline;
  private Integer status;
  private Long createdUserId;
  private Long updatedUserId;
  private String createdUserUid;
  private String createdUserNickname;
  private String createdUserAvatar;
  /** 已完成人数（仅统计仍在群内的成员） */
  private Integer completedCount;
  /** 群成员总数（分母，动态） */
  private Integer totalCount;
  /** 当前登录人是否已签到 0-否 1-是 */
  private Integer joined;
}
