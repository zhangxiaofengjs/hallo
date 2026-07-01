package com.hallo.api.common.enums;

import com.fasterxml.jackson.annotation.JsonValue;

public enum UserRoleType {
    USER(0),
    ADMIN(1);

    private final Integer value;

    UserRoleType(Integer value) {
        this.value = value;
    }

    
  @JsonValue
  public Integer getValue() {
    return this.value;
  }

    public static UserRoleType fromValue(int value) {

        for (UserRoleType userRoleType : UserRoleType.values()) {
          if (userRoleType.getValue().equals(value)) {
            return userRoleType;
          }
        }
    
        // 如果没有匹配的枚举值，返回默认值或抛出异常
        throw new IllegalArgumentException("Unknown UserRoleType: " + value);
      }

}
