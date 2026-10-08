package com.hallo.api.space.mapper.model;

import com.hallo.api.common.enums.SpaceRoleType;

import lombok.Data;

@Data
public class SpaceMembershipModel {
  private Long userId;
  private Long spaceId;
  private String spaceUid;
  private String userUid;
  private String name;
  private String nickname;
  private String avatar;
  private SpaceRoleType role;
}
