package com.hallo.api.system.space.dto.response;

import com.hallo.api.common.enums.SpaceRoleType;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class SystemSpaceMemberResponse {
  private Long userId;
  private String userUid;
  private String account;
  private String nickname;
  private String avatar;
  private SpaceRoleType role;
}
