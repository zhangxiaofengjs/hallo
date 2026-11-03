package com.hallo.api.system.user.dto.request;

import java.util.List;

import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.common.enums.UserStatus;

import lombok.Data;

@Data
public class UpdateUseRequest {
  private String uid;
  private String account;
  private String nickname;
  private String mail;
  /** 新增用户的初始密码（仅新增生效） */
  private String password;
  private UserRoleType role;
  private UserStatus status;
  /** 新增用户时要加入的空间 uid 列表（仅新增生效） */
  private List<String> spaceUids;
}
