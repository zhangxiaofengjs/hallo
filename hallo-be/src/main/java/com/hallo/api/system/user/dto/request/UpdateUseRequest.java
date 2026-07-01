package com.hallo.api.system.user.dto.request;

import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.common.enums.UserStatus;

import lombok.Data;

@Data
public class UpdateUseRequest {
  private String uid;
  private String account;
  private String nickname;
  private String mail;
  private String password;
  private UserRoleType role;
  private UserStatus status;
}
