package com.hallo.api.space.dto;

import com.hallo.api.common.enums.SpaceRoleType;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class SpaceMemberDto {
  private Long userId;
  private String userUid;
  private String nickname;
  private String avatar;
  private SpaceRoleType role;
}
