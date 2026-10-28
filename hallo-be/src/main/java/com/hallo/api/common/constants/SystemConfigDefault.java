package com.hallo.api.common.constants;

/**
 * 系统配置项的兜底默认值：配置缺失或非法时 {@code SystemConfigRepository.getValue} 返回这里取值。
 *
 * <p>
 * 与 {@code SystemConfigKey} 的 key 一一对应，禁止在业务代码里重复写死默认值。
 *
 * @author Hallo
 * @create 2026年10月28日 9:56:24
 */
public final class SystemConfigDefault {

  /** 空间默认分配大小（space.default-quota-bytes），默认 10GB */
  public static final long SPACE_DEFAULT_QUOTA_BYTES = 10L * 1024 * 1024 * 1024;

  /** 空间用量告警阈值（space.quota-warn-percent），默认 90% */
  public static final int SPACE_QUOTA_WARN_PERCENT = 90;

  private SystemConfigDefault() {
  }
}
