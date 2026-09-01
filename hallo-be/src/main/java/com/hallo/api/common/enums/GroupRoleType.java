package com.hallo.api.common.enums;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 群内角色
 *
 * @author wangyuqing
 * @create 2026-08-26
 */
public enum GroupRoleType {
  MEMBER(0),
  ADMIN(1),
  OWNER(2);

  private final Integer value;

  GroupRoleType(Integer value) {
    this.value = value;
  }

  @JsonValue
  public Integer getValue() {
    return this.value;
  }

  /**
   * 根据值获取对应枚举
   *
   * @param value
   * @return
   */
  public static GroupRoleType fromValue(int value) {
    for (GroupRoleType role : GroupRoleType.values()) {
      if (role.getValue().equals(value)) {
        return role;
      }
    }
    throw new IllegalArgumentException("Unknown GroupRoleType: " + value);
  }
}
