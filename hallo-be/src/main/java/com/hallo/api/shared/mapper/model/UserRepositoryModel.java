package com.hallo.api.shared.mapper.model;

import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.common.enums.UserStatus;
import lombok.Data;

@Data
public class UserRepositoryModel {
  private Integer id;
  private String uid;
  private String account;
  private String password;
  private String nickname;
  private String avatar;
  private String mail;
  private UserStatus status;
  private UserRoleType role;
  private String personalSignature;
  private String personalStatus;
  private String nicknameInitial;
  private String nicknameKey;
  private Integer createdUserId;
  private Integer updatedUserId;
}
