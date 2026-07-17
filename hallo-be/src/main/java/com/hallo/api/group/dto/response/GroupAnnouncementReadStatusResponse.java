package com.hallo.api.group.dto.response;

import java.util.List;

import lombok.Data;

@Data
public class GroupAnnouncementReadStatusResponse {
  private Integer totalUsers;
  private Integer readCount;
  private Integer unreadCount;
  private List<GroupAnnouncementReadUserResponse> readUsers;
  private List<GroupAnnouncementReadUserResponse> unreadUsers;
}
