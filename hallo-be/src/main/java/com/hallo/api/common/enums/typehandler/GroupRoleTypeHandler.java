package com.hallo.api.common.enums.typehandler;

import com.hallo.api.common.enums.GroupRoleType;
import com.hallo.fw.typehandler.AbstractIntegerEnumTypeHandler;

/**
 * GroupRole 枚举类型处理器
 *
 * @author wangyuqing
 * @create 2026-08-26
 */
public class GroupRoleTypeHandler extends AbstractIntegerEnumTypeHandler<GroupRoleType> {

  @Override
  protected Integer getValue(GroupRoleType enumValue) {
    return enumValue.getValue();
  }

  @Override
  protected GroupRoleType fromValue(Integer value) {
    return GroupRoleType.fromValue(value);
  }
}
