package com.hallo.api.auth.dto.response;

import com.hallo.api.common.enums.SpaceRoleType;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 登录响应里的空间条目：字段与 space 层的 SpaceDto 对齐，但归属 auth，
 * 登录响应不直接引用其它业务层的 dto。
 */
@Data
@Accessors(chain = true)
public class LoginSpace {
  private Long spaceId;
  private String spaceUid;
  private String name;
  private String avatar;
  private SpaceRoleType role;
  private Integer unread;
}
