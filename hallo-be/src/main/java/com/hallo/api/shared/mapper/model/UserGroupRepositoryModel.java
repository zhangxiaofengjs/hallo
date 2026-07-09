package com.hallo.api.shared.mapper.model;

import lombok.Data;

@Data
public class UserGroupRepositoryModel {
  private Integer id;
  private Integer userId;
  private Integer groupId;
  private Integer createdUserId;
  private Integer updatedUserId;
}
