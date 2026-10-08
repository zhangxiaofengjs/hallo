package com.hallo.api.common.enums.typehandler;

import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.fw.typehandler.AbstractIntegerEnumTypeHandler;

public class SpaceRoleTypeHandler extends AbstractIntegerEnumTypeHandler<SpaceRoleType> {

  @Override
  protected Integer getValue(SpaceRoleType enumValue) {
    return enumValue.getValue();
  }

  @Override
  protected SpaceRoleType fromValue(Integer value) {
    return SpaceRoleType.fromValue(value);
  }
}
