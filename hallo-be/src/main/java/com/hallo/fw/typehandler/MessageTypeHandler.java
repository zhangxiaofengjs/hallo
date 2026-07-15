package com.hallo.fw.typehandler;

import com.hallo.api.common.enums.MessageType;

/**
 * MessageType 枚举类型处理器
 */
public class MessageTypeHandler extends AbstractIntegerEnumTypeHandler<MessageType> {
  @Override
  protected Integer getValue(MessageType enumValue) {
    return enumValue.getValue();
  }
  @Override
  protected MessageType fromValue(Integer value) {
    return MessageType.fromValue(value);
  }
}
