package com.hallo.api.common.enums.typehandler;

import com.hallo.api.common.enums.VoiceCallStatus;
import com.hallo.fw.typehandler.AbstractIntegerEnumTypeHandler;

/**
 * 语音通话状态类型处理器
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
public class VoiceCallStatusTypeHandler extends AbstractIntegerEnumTypeHandler<VoiceCallStatus> {

  @Override
  protected Integer getValue(VoiceCallStatus parameter) {
    return parameter == null ? null : parameter.getValue();
  }

  @Override
  protected VoiceCallStatus fromValue(Integer value) {
    return VoiceCallStatus.fromValue(value);
  }
}
