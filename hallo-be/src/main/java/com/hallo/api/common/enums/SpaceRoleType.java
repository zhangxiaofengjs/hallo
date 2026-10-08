package com.hallo.api.common.enums;

import com.fasterxml.jackson.annotation.JsonValue;

public enum SpaceRoleType {
  MEMBER(0, "成员"),
  ADMIN(1, "管理员"),
  OWNER(2, "拥有者");

  private final Integer value;
  private final String name;

  SpaceRoleType(Integer value, String name) {
    this.value = value;
    this.name = name;
  }

  @JsonValue
  public Integer getValue() {
    return this.value;
  }

  public String getName() {
    return this.name;
  }

  public static SpaceRoleType fromValue(int value) {
    for (SpaceRoleType role : SpaceRoleType.values()) {
      if (role.getValue().equals(value)) {
        return role;
      }
    }
    throw new IllegalArgumentException("Unknown SpaceRoleType: " + value);
  }
}
