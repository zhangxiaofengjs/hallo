package com.hallo.api.shared.mapper.model;

import lombok.Data;

@Data
public class UserGroupRepositoryModel {
  private Long id;
  private Long userId;
  private Long groupId;
  private Long createdUserId;
  private Long updatedUserId;
}
