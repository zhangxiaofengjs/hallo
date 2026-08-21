package com.hallo.api.common.enums.typehandler;

import com.hallo.api.common.enums.UserGroupType;
import com.hallo.fw.typehandler.AbstractStringEnumTypeHandler;

/**
 * UserGroupType 枚举类型处理器
 * 
 * @author zhangxiaofeng
 * @create 2025年10月02日
 */
public class UserGroupTypeTypeHandler extends AbstractStringEnumTypeHandler<UserGroupType> {

  @Override
  protected String getValue(UserGroupType enumValue) {
    return enumValue.getValue();
  }

  @Override
  protected UserGroupType fromValue(String stringValue) {
    return UserGroupType.fromValue(stringValue);
  }

}