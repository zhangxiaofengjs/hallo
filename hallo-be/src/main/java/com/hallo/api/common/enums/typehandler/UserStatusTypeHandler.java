package com.hallo.api.common.enums.typehandler;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.fw.typehandler.AbstractIntegerEnumTypeHandler;
/**
 * UserStatus 枚举类型处理器
 * 
 * @author zhangxiaofeng
 * @create 2025年10月02日
 */
public class UserStatusTypeHandler extends AbstractIntegerEnumTypeHandler<UserStatus> {

  @Override
  protected Integer getValue(UserStatus enumValue) {
    return enumValue.getValue();
  }

  @Override
  protected UserStatus fromValue(Integer stringValue) {
    return UserStatus.fromValue(stringValue);
  }

}