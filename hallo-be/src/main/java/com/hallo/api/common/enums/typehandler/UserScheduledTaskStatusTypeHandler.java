package com.hallo.api.common.enums.typehandler;

import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.fw.typehandler.AbstractStringEnumTypeHandler;

/**
 * UserScheduledTaskStatus 枚举类型处理器：按 code（入库字符串）读写
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
public class UserScheduledTaskStatusTypeHandler
    extends AbstractStringEnumTypeHandler<UserScheduledTaskStatus> {

  @Override
  protected String getValue(UserScheduledTaskStatus enumValue) {
    return enumValue.getCode();
  }

  @Override
  protected UserScheduledTaskStatus fromValue(String stringValue) {
    return UserScheduledTaskStatus.fromCode(stringValue);
  }

}
