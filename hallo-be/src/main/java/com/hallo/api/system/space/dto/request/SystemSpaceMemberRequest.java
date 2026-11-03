package com.hallo.api.system.space.dto.request;

import com.hallo.api.common.enums.SpaceRoleType;

import lombok.Data;

@Data
public class SystemSpaceMemberRequest {
  private String spaceUid;
  private String userUid;
  /** 账号或邮箱（完全匹配）：前台添加成员时直接传，服务端解析出用户再添加 */
  private String keyword;
  private SpaceRoleType role;
}
