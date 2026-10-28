package com.hallo.api.schedule.mapper.model;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 空间配额告警的接收人：空间拥有者/管理员 + 全局管理员
 *
 * @author zhangxiaofeng
 * @create 2026年10月28日
 */
@Data
@Accessors(chain = true)
public class SpaceNotifyUserModel {
  private Long userId;
}
