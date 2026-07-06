package com.hallo.api.system.user.dto.response;

import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.common.enums.UserType;

import lombok.Data;

@Data
public class SystemUserResponse {
  private Integer id;
  private String uid;
  private String account;
  private String nickname;
  private String mail;
  private String avatar;
  private UserStatus status;
  private UserType type;
  private UserRoleType role;
  private String personalSignature;
}
