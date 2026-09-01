package com.hallo.api.group.mapper.model;

import com.hallo.api.common.enums.GroupRoleType;
import com.hallo.api.common.enums.UserStatus;

import lombok.Data;

@Data
public class GroupUserModel {
  private Long id;
  private String uid;
  private String account;
  private String nickname;
  private String avatar;
  private String mail;
  private UserStatus status;
  private String personalSignature;
  private String personalStatus;
  private GroupRoleType groupRole;
}
