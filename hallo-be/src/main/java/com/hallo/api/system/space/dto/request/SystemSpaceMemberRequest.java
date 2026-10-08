package com.hallo.api.system.space.dto.request;

import com.hallo.api.common.enums.SpaceRoleType;

import lombok.Data;

@Data
public class SystemSpaceMemberRequest {
  private String spaceUid;
  private String userUid;
  private SpaceRoleType role;
}
