package com.hallo.api.group.dto.response;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class GroupAnnouncementReadUserResponse {
  private String uid;
  private String nickname;
  private String avatar;
  private LocalDateTime readTime;
}
