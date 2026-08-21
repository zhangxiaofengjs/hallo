package com.hallo.api.common.enums.typehandler;

import com.hallo.api.common.enums.WebhookEventType;
import com.hallo.fw.typehandler.AbstractStringEnumTypeHandler;

/**
 * WebhookEventType 枚举类型处理器：按 code（wire 字符串如 issue.created）读写
 *
 * @author zhangxiaofeng
 */
public class WebhookEventTypeTypeHandler extends AbstractStringEnumTypeHandler<WebhookEventType> {

  @Override
  protected String getValue(WebhookEventType enumValue) {
    return enumValue.getCode();
  }

  @Override
  protected WebhookEventType fromValue(String stringValue) {
    return WebhookEventType.fromCode(stringValue);
  }

}
