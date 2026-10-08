package com.hallo.fw.util;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 事务后置动作工具。
 *
 * <p>
 * 事务提交后再做副作用（推送、回调等）：提交前客户端若已收到推送并立刻回查，
 * 仍会读到未提交的数据，导致重试拿到同样的错误结果。
 */
public final class TxUtil {

  private TxUtil() {
  }

  /**
   * 在事务提交后执行 action；无事务时直接执行。
   *
   * <p>
   * 注意：Spring 的回调顺序是 {@code afterCommit()} → {@code afterCompletion()}，
   * 故此处请求线程上的 ThreadLocal（如 {@code SpaceContext}）仍然有效，
   * 依赖它做空间限定的推送可以正常工作。
   */
  public static void runAfterCommit(Runnable action) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          action.run();
        }
      });
    } else {
      action.run();
    }
  }
}
