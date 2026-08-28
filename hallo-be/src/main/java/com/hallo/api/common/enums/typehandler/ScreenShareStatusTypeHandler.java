package com.hallo.api.common.enums.typehandler;

import com.hallo.api.common.enums.ScreenShareStatus;
import com.hallo.fw.typehandler.AbstractIntegerEnumTypeHandler;

/**
 * 屏幕分享状态类型处理器
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
public class ScreenShareStatusTypeHandler extends AbstractIntegerEnumTypeHandler<ScreenShareStatus> {

  @Override
  protected Integer getValue(ScreenShareStatus parameter) {
    return parameter == null ? null : parameter.getValue();
  }

  @Override
  protected ScreenShareStatus fromValue(Integer value) {
    return ScreenShareStatus.fromValue(value);
  }
}