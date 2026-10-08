package com.hallo.fw.context;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 空间上下文跨线程的边界行为。
 * <p>
 * {@link SpaceContext} 是 {@link ThreadLocal}，换线程即失效。凡在异步线程里碰业务表或推送的
 * 代码（{@code @Async("aiExecutor")} / {@code @Async("webhookExecutor")}），都必须
 * <b>先在提交任务的线程里把 scope 取出来</b>，再在任务体内 {@code runWith} 回放——下面两条
 * 测试分别钉住「直接提交会丢失」和「先捕获再回放可用」，防止有人以为 {@code runWith} 会
 * 自动跨线程传播。
 */
class SpaceContextAsyncTest {

  private static final SpaceScope SCOPE = new SpaceScope(10L, "SA");

  private ExecutorService executor;

  @BeforeEach
  void setUp() {
    executor = Executors.newSingleThreadExecutor();
  }

  @AfterEach
  void tearDown() {
    executor.shutdownNow();
    SpaceContext.clear();
  }

  @Test
  void taskSubmittedFromWithinRunWith_doesNotInheritSpaceContext() throws Exception {
    AtomicReference<SpaceScope> seen = new AtomicReference<>();
    AtomicBoolean workerThrew = new AtomicBoolean();
    SpaceContext.set(SCOPE);

    Future<?> future = executor.submit(() -> {
      seen.set(SpaceContext.current());
      try {
        SpaceContext.requireSpaceId();
      } catch (IllegalStateException e) {
        workerThrew.set(true);
      }
    });
    future.get();

    // 工作线程既读不到上下文，requireSpaceId 也会 fail-closed 抛错
    assertNull(seen.get());
    assertTrue(workerThrew.get());
    // 提交方线程不受影响
    assertEquals(SCOPE, SpaceContext.current());
  }

  @Test
  void captureBeforeSubmitThenReplayInsideTask_works() throws Exception {
    SpaceContext.set(SCOPE);
    SpaceScope captured = SpaceContext.current();

    Future<Long> future = executor.submit(() -> SpaceContext.runWith(captured,
        SpaceContext::requireSpaceId));
    assertEquals(Long.valueOf(10L), future.get());

    // 回放只应影响任务所在线程，提交方线程的上下文不受污染
    assertEquals(SCOPE, SpaceContext.current());
  }

  @Test
  void replayRestoresPreviousContextOnWorkerThread() throws Exception {
    SpaceContext.set(SCOPE);
    SpaceScope captured = SpaceContext.current();

    Future<SpaceScope> future = executor.submit(() -> {
      SpaceContext.runWith(captured, () -> {
      });
      return SpaceContext.current();
    });

    assertNull(future.get());
  }
}
