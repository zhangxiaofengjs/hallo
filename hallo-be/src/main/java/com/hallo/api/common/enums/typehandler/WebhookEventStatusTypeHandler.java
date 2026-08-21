package com.hallo.api.common.enums.typehandler;

import com.hallo.api.common.enums.WebhookEventStatus;
import com.hallo.fw.typehandler.AbstractStringEnumTypeHandler;

/**
 * WebhookEventStatus 枚举类型处理器：按 code（入库字符串）读写
 *
 * @author zhangxiaofeng
 */
public class WebhookEventStatusTypeHandler extends AbstractStringEnumTypeHandler<WebhookEventStatus> {

  @Override
  protected String getValue(WebhookEventStatus enumValue) {
    return enumValue.getCode();
  }

  @Override
  protected WebhookEventStatus fromValue(String stringValue) {
    return WebhookEventStatus.fromCode(stringValue);
  }

}
