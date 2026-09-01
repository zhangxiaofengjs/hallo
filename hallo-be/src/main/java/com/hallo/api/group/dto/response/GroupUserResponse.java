package com.hallo.api.group.dto.response;

import com.hallo.api.common.enums.GroupRoleType;
import com.hallo.api.common.enums.UserStatus;

import lombok.Data;

@Data
public class GroupUserResponse {
  private String uid;
  private String nickname;
  private String account;
  private String mail;
  private String avatar;
  private UserStatus status;
  private String personalSignature;
  private String personalStatus;
  private GroupRoleType groupRole;
}
