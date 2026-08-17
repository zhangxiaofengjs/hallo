package com.hallo.api.group.mapper.model;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class GroupAnnouncementModel {
  private Integer id;
  private Integer groupId;
  private String groupUid;
  private String content;
  private Integer pinned;
  private Integer createdUserId;
  private Integer updatedUserId;
  private LocalDateTime createdTime;
  private LocalDateTime updatedTime;
  private String createdUserUid;
  private String createdUserNickname;
  private String createdUserAvatar;
  private Integer hasRead;
  private Integer isEditable;
  private Integer readCount;
  private Integer userCount;
}
