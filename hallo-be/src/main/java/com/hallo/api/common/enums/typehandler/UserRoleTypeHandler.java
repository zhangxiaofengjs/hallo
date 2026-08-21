package com.hallo.api.common.enums.typehandler;

import com.hallo.api.common.enums.UserRoleType;
import com.hallo.fw.typehandler.AbstractIntegerEnumTypeHandler;

/**
 * UserRoleType 枚举类型处理器
 */
public class UserRoleTypeHandler extends AbstractIntegerEnumTypeHandler<UserRoleType> {
  @Override
  protected Integer getValue(UserRoleType enumValue) {
    return enumValue.getValue();
  }
  @Override
  protected UserRoleType fromValue(Integer value) {
    return UserRoleType.fromValue(value);
  }
}
