package com.hallo.api.shared.mapper.model;

import com.hallo.api.common.enums.GroupRoleType;

import lombok.Data;

@Data
public class UserGroupRepositoryModel {
  private Long id;
  private Long userId;
  private String userUid;
  private Long groupId;
  private GroupRoleType role;
  private Long createdUserId;
  private Long updatedUserId;
}
