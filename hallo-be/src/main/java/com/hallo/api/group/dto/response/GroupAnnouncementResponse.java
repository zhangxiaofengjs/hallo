package com.hallo.api.group.dto.response;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class GroupAnnouncementResponse {
  private Integer id;
  private String content;
  private Integer pinned;
  private String createdUserUid;
  private String createdUserNickname;
  private String createdUserAvatar;
  private LocalDateTime updatedTime;
  private Integer read;
  private Integer editable;
  private Integer readCount;
  private Integer userCount;
  private Integer edited;
}
