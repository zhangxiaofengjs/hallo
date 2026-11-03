package com.hallo.api.auth.dto.response;

import com.hallo.api.common.enums.SpaceRoleType;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 登录响应里的空间条目：空间基本信息，归属 auth，
 */
@Data
@Accessors(chain = true)
public class LoginSpace {
  private Long spaceId;
  private String spaceUid;
  private String name;
  private String avatar;
  private String description;
  private SpaceRoleType role;
  private Integer unread;
}
