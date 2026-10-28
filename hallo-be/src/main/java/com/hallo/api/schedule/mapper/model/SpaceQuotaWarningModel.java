package com.hallo.api.schedule.mapper.model;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 空间配额告警：统计后用量达到告警阈值的空间
 *
 * @author zhangxiaofeng
 * @create 2026年10月28日
 */
@Data
@Accessors(chain = true)
public class SpaceQuotaWarningModel {
  private Long spaceId;
  private String spaceUid;
  private String name;
  /** 已用字节 = 文件占用 + 表占用估算 */
  private Long usedBytes;
  /** 生效配额字节：单空间配额为空/为 0 时取全局默认配额 */
  private Long quotaBytes;
  /** 用量百分比，四舍五入取整，可能超过 100 */
  private Integer usagePercent;
}
