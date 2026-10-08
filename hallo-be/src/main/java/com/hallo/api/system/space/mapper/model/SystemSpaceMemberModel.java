package com.hallo.api.system.space.mapper.model;

import com.hallo.api.common.enums.SpaceRoleType;

import lombok.Data;

@Data
public class SystemSpaceMemberModel {
  private Long userId;
  private Long spaceId;
  private String userUid;
  private String account;
  private String nickname;
  private String avatar;
  private SpaceRoleType role;
}
