package com.hallo.api.group.mapper.model;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class GroupAnnouncementReadModel {
  private String uid;
  private String nickname;
  private String avatar;
  private LocalDateTime readTime;
}
