package com.hallo.api.shared.mapper.model;

import com.hallo.api.common.enums.SpaceRoleType;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class UserSpaceRepositoryModel {
  private Long id;
  private Long userId;
  private Long spaceId;
  private SpaceRoleType role;
  private Long createdUserId;
  private Long updatedUserId;
}
