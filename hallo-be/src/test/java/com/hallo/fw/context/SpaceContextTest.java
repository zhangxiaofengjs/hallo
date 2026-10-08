package com.hallo.fw.context;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SpaceContextTest {
  @AfterEach
  void tearDown() {
    SpaceContext.clear();
  }

  @Test
  void runWith_restoresPreviousScope() {
    SpaceScope outer = new SpaceScope(1L, "S1");
    SpaceContext.set(outer);
    SpaceContext.runWith(new SpaceScope(2L, "S2"), () -> {
      assertEquals(2L, SpaceContext.requireSpaceId());
      assertEquals("S2", SpaceContext.requireSpaceUid());
    });
    assertEquals(1L, SpaceContext.requireSpaceId());
  }

  @Test
  void runWith_removesHolderWhenPreviousWasNull() {
    SpaceContext.clear();
    SpaceContext.runWith(new SpaceScope(3L, "S3"), () -> assertEquals(3L, SpaceContext.requireSpaceId()));
    assertNull(SpaceContext.current());
  }

  @Test
  void runWith_restoresPreviousScopeOnException() {
    SpaceContext.set(new SpaceScope(1L, "S1"));
    assertThrows(IllegalStateException.class,
        () -> SpaceContext.runWith(new SpaceScope(4L, "S4"), () -> {
          throw new IllegalStateException("boom");
        }));
    assertEquals(1L, SpaceContext.requireSpaceId());
  }

  @Test
  void runWith_supplierReturnsValue() {
    SpaceContext.clear();
    String uid = SpaceContext.runWith(new SpaceScope(5L, "S5"), () -> SpaceContext.requireSpaceUid());
    assertEquals("S5", uid);
    assertNull(SpaceContext.current());
  }

  @Test
  void requireSpaceId_throwsWhenUnset() {
    SpaceContext.clear();
    assertThrows(IllegalStateException.class, SpaceContext::requireSpaceId);
  }

  @Test
  void requireSpaceUid_throwsWhenUnset() {
    SpaceContext.clear();
    assertThrows(IllegalStateException.class, SpaceContext::requireSpaceUid);
  }
}
