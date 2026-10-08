package com.hallo.api.space.dto;

import com.hallo.api.common.enums.SpaceRoleType;

import lombok.Data;

@Data
public class RoleUpdateRequest {
  private SpaceRoleType role;
}
