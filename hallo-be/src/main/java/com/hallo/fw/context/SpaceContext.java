package com.hallo.fw.context;

import java.util.function.Supplier;

/**
 * 空间上下文：业务 DML 中 {@code #{spaceId}} 的唯一来源
 * <p>
 * 无请求上下文（离线、异步线程）时 {@code requireSpaceId()} 抛错，不静默降级为全局
 *
 * @author zhangxiaofeng
 */
public final class SpaceContext {
  /** 当前空间 uid 的请求头：HTTP 走 header，原生 WebSocket 走同名查询参数（header 备选） */
  public static final String HEADER_SPACE_UID = "X-Space-Uid";

  private static final ThreadLocal<SpaceScope> HOLDER = new ThreadLocal<>();

  private SpaceContext() {
  }

  public static SpaceScope current() {
    return HOLDER.get();
  }

  public static Long requireSpaceId() {
    return requireScope().spaceId();
  }

  public static String requireSpaceUid() {
    return requireScope().spaceUid();
  }

  public static void set(SpaceScope scope) {
    HOLDER.set(scope);
  }

  public static void clear() {
    HOLDER.remove();
  }

  public static void runWith(SpaceScope scope, Runnable runnable) {
    SpaceScope previous = swap(scope);
    try {
      runnable.run();
    } finally {
      restore(previous);
    }
  }

  public static <T> T runWith(SpaceScope scope, Supplier<T> supplier) {
    SpaceScope previous = swap(scope);
    try {
      return supplier.get();
    } finally {
      restore(previous);
    }
  }

  private static SpaceScope requireScope() {
    SpaceScope scope = HOLDER.get();
    if (scope == null) {
      throw new IllegalStateException("SpaceContext 未设置");
    }
    return scope;
  }

  private static SpaceScope swap(SpaceScope scope) {
    SpaceScope previous = HOLDER.get();
    HOLDER.set(scope);
    return previous;
  }

  private static void restore(SpaceScope previous) {
    if (previous == null) {
      HOLDER.remove();
    } else {
      HOLDER.set(previous);
    }
  }
}
